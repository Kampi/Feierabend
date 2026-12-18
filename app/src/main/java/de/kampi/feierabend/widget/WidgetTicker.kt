/*
 * Feierabend – Zeiterfassung & Gleitzeit
 * Copyright (C) 2026 Daniel Kampert
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package de.kampi.feierabend.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.glance.appwidget.updateAll
import de.kampi.feierabend.Graph
import kotlinx.coroutines.launch

/**
 * Refreshes the widget once a minute while you are clocked in, so the worked time and the
 * balance keep running. The alarm does not wake the phone: while the screen is off it waits
 * until the phone is in use again, so it costs next to no battery.
 */
object WidgetTicker {
    private const val INTERVAL = 60_000L

    private fun pendingIntent(context: Context, flags: Int): PendingIntent? = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, WidgetTickReceiver::class.java),
        flags or PendingIntent.FLAG_IMMUTABLE,
    )

    fun start(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(context, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        // First tick at the next full minute, so the widget changes together with the clock.
        // Repeating alarms are inexact: Android may deliver a tick up to about 45 s late. Exact
        // alarms would need SCHEDULE_EXACT_ALARM, which Android 14 denies by default.
        val toNextMinute = INTERVAL - System.currentTimeMillis() % INTERVAL
        alarms.setRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + toNextMinute, INTERVAL, pi)
    }

    fun stop(context: Context) {
        val pi = pendingIntent(context, PendingIntent.FLAG_NO_CREATE) ?: return
        context.getSystemService(AlarmManager::class.java)?.cancel(pi)
        pi.cancel()
    }
}

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Graph.appScope.launch {
            try {
                StempelWidget().updateAll(context)
            } finally {
                pending.finish()
            }
        }
    }
}
