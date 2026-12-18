/*
 * Feierabend – Zeiterfassung & Gleitzeit
 * Copyright (C) 2026 Daniel Kampert
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of
 * the GNU General Public License as published by the Free Software Foundation, either
 * version 3 of the License, or (at your option) any later version. See LICENSE for details.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package de.kampi.feierabend.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.kampi.feierabend.Graph
import de.kampi.feierabend.R
import de.kampi.feierabend.domain.Reminders
import de.kampi.feierabend.domain.TimeCalculator
import de.kampi.feierabend.domain.WorkRules
import de.kampi.feierabend.ui.MainActivity
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatSigned
import de.kampi.feierabend.ui.formatTime
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Checks about every 15 minutes whether a reminder is due (break, 10-hour limit, still clocked
 * in) and shows it at most once per day each.
 */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private enum class Kind(val id: Int) { BREAK(1), MAX_HOURS(2), STILL_CLOCKED_IN(3), TARGET(4), UPPER_LIMIT(5) }

    override suspend fun doWork(): Result {
        val settings = Graph.settings.current()
        val r = settings.reminders
        val data = Graph.time.snapshot()
        val open = data.work.lastOrNull { it.end == null } ?: return Result.success()
        val now = System.currentTimeMillis()
        val date = LocalDate.ofEpochDay(open.date)
        val day = TimeCalculator(settings).summarize(date, date, data.work, data.breaks, data.absences, now).single()
        val onBreak = data.breaks.any { it.start <= now && (it.end == null || it.end > now) }

        if (r.breakDue && !onBreak && day.grossMinutes >= WorkRules.BREAK_DUE_AFTER_MINUTES && day.stampedBreakMinutes < 30) {
            notifyOnce(
                Kind.BREAK, applicationContext.getString(R.string.reminder_break_title),
                applicationContext.getString(R.string.reminder_break_text),
            )
        }
        if (r.maxHours && day.netWorkMinutes >= WorkRules.MAX_WORK_MINUTES - 15) {
            notifyOnce(
                Kind.MAX_HOURS, applicationContext.getString(R.string.reminder_max_title),
                applicationContext.getString(R.string.reminder_max_text, formatHm(day.netWorkMinutes)),
            )
        }
        val calc = TimeCalculator(settings)
        if (r.targetReached && open.date == LocalDate.now().toEpochDay() && WorkRules.minutesUntilTarget(day, calc) == 0) {
            notifyOnce(
                Kind.TARGET, applicationContext.getString(R.string.reminder_target_title),
                applicationContext.getString(R.string.reminder_target_text, formatHm(day.targetMinutes)),
            )
        }
        val limit = settings.flexUpperLimitMinutes
        if (r.upperLimit && limit != null) {
            val balance = calc.balance(LocalDate.now(), data.work, data.breaks, data.absences, now)
            if (balance >= limit) {
                val text = applicationContext.getString(R.string.reminder_limit_text, formatSigned(balance)) +
                    if (settings.capAtUpperLimit) " " + applicationContext.getString(R.string.reminder_limit_cap) else ""
                notifyOnce(Kind.UPPER_LIMIT, applicationContext.getString(R.string.reminder_limit_title), text)
            }
        }
        val evening = LocalTime.now().hour >= Reminders.STILL_CLOCKED_IN_HOUR || open.date < LocalDate.now().toEpochDay()
        if (r.stillClockedIn && evening) {
            notifyOnce(
                Kind.STILL_CLOCKED_IN, applicationContext.getString(R.string.reminder_still_in_title),
                applicationContext.getString(R.string.reminder_still_in_text, formatTime(open.start)),
            )
        }
        planNext(applicationContext)
        return Result.success()
    }

    /** Shows the reminder unless it was already shown today. */
    private fun notifyOnce(kind: Kind, title: String, text: String) {
        val ctx = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now().toEpochDay()
        if (prefs.getLong(kind.name, -1) == today) return
        prefs.edit().putLong(kind.name, today).apply()

        ensureChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_feierabend)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(kind.id, notification)
    }

    companion object {
        private const val NAME = "reminders"
        private const val AT = "reminders-at"
        private const val CHANNEL = "reminders"
        private const val PREFS = "reminders_shown"

        fun ensureChannel(ctx: Context) {
            val channel = NotificationChannel(CHANNEL, ctx.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = ctx.getString(R.string.reminder_channel_description)
            }
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        /**
         * The 15-minute check can be up to 15 minutes late. For "target reached" and "upper limit
         * reached" the moment is known in advance, so one extra check is planned right then. Called
         * whenever the data changes; a newer plan replaces the older one.
         */
        suspend fun planNext(context: Context) {
            val wm = WorkManager.getInstance(context)
            val settings = Graph.settings.current()
            val r = settings.reminders
            val data = Graph.time.snapshot()
            val now = System.currentTimeMillis()
            val open = data.work.lastOrNull { it.end == null }
            val onBreak = data.breaks.any { it.start <= now && (it.end == null || it.end > now) }
            if (open == null || onBreak || !(r.targetReached || r.upperLimit)) {
                wm.cancelUniqueWork(AT)
                return
            }
            val today = LocalDate.now()
            val calc = TimeCalculator(settings)
            val day = calc.summarize(today, today, data.work, data.breaks, data.absences, now).single()
            val minutes = listOfNotNull(
                WorkRules.minutesUntilTarget(day, calc)?.takeIf { r.targetReached && it > 0 },
                settings.flexUpperLimitMinutes?.takeIf { r.upperLimit }
                    ?.let { it - calc.balance(today, data.work, data.breaks, data.absences, now) }?.takeIf { it > 0 },
            ).minOrNull()
            if (minutes == null) {
                wm.cancelUniqueWork(AT)
                return
            }
            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(minutes * 60_000L + 30_000L, TimeUnit.MILLISECONDS)
                .build()
            wm.enqueueUniqueWork(AT, ExistingWorkPolicy.REPLACE, request)
        }

        /** Runs the check every 15 minutes (the shortest interval Android allows) while any reminder is on. */
        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(15, TimeUnit.MINUTES).build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            // Also check right away, so a reminder that is already due does not wait for the next period
            wm.enqueueUniqueWork("$NAME-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ReminderWorker>().build())
        }
    }
}
