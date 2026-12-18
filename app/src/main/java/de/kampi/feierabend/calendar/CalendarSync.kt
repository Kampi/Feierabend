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

package de.kampi.feierabend.calendar

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.kampi.feierabend.Graph
import de.kampi.feierabend.R
import de.kampi.feierabend.backup.WebDavClient
import de.kampi.feierabend.backup.WebDavException
import de.kampi.feierabend.data.CalDavConfig
import de.kampi.feierabend.domain.Holidays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * One-way sync of the absences into a CalDAV calendar. Feierabend is the source: each run
 * uploads missing entries and deletes its own entries that no longer match. Entries that
 * Feierabend did not write (file name without [CalendarEvent.PREFIX]) are never touched.
 */
object CalendarSync {

    /** Checks that [config] points to a calendar the credentials can read. */
    suspend fun test(config: CalDavConfig) = withContext(Dispatchers.IO) {
        if (!client(config).isCalendar()) throw WebDavException(Graph.texts.get(R.string.calendar_not_a_calendar))
    }

    /** Brings the calendar up to date; returns the number of Feierabend entries in it. */
    suspend fun run(config: CalDavConfig): Int = withContext(Dispatchers.IO) {
        val settings = Graph.settings.current()
        val absences = Graph.time.snapshot().absences
        val dates = absences.map { LocalDate.ofEpochDay(it.date) }
        val holidays = if (dates.isEmpty()) emptyMap()
        else Holidays.forRange(dates.min(), dates.max(), settings.holidayOptions)
        val texts = Graph.texts
        val events = CalendarEvents.build(
            absences,
            config.types,
            isWorkday = { d -> settings.baseTarget(d) > 0 && (holidays[d]?.fraction ?: 0.0) < 1.0 },
            title = { type, half ->
                val title = texts.get(type.label).let { if (half) texts.get(R.string.calendar_half_day, it) else it }
                if (config.name.isBlank()) title else texts.get(R.string.calendar_title_with_name, config.name.trim(), title)
            },
        )
        val client = client(config)
        val (upload, delete) = CalendarEvents.plan(client.list("").map { it.name }.toSet(), events)
        upload.forEach { client.put(it.fileName, CalendarEvents.ics(it).toByteArray(), "text/calendar; charset=utf-8") }
        delete.forEach { client.delete(it) }
        events.size
    }

    /** Runs [run] and stores the result for the settings screen. */
    suspend fun runAndRecord(config: CalDavConfig): Int = try {
        run(config).also { Graph.settings.saveCalDavStatus(System.currentTimeMillis(), it, null) }
    } catch (e: Exception) {
        Graph.settings.saveCalDavStatus(System.currentTimeMillis(), 0, e.message ?: e.javaClass.simpleName)
        throw e
    }

    /** The calendars of the account behind [config] – the URL may be just the server address. */
    suspend fun find(config: CalDavConfig): List<DavCalendar> = withContext(Dispatchers.IO) { CalDavDiscovery.find(client(config)) }

    private fun client(c: CalDavConfig) = WebDavClient(c.url, c.username, c.password)
}

/** Runs the calendar sync in the background, with network and retries. */
class CalendarSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val config = Graph.settings.currentCalDav()
        if (!config.isConfigured) return Result.success()
        return try {
            CalendarSync.runAndRecord(config)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val NOW = "caldav-sync"
        private const val DAILY = "caldav-sync-daily"
        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        /** Syncs soon, e.g. after an absence changed. A newer request replaces a waiting one. */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<CalendarSyncWorker>()
                .setConstraints(network)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
        }

        /** A daily run catches anything missed (no network, app killed); off without a calendar. */
        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(DAILY)
                return
            }
            val request = PeriodicWorkRequestBuilder<CalendarSyncWorker>(1, TimeUnit.DAYS).setConstraints(network).build()
            wm.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
