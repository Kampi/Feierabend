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

package de.kampi.feierabend

import android.app.Application
import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import de.kampi.feierabend.calendar.CalendarSyncWorker
import de.kampi.feierabend.backup.BackupManager
import de.kampi.feierabend.data.AppDatabase
import de.kampi.feierabend.data.SettingsRepository
import de.kampi.feierabend.data.TimeRepository
import de.kampi.feierabend.notify.ReminderWorker
import de.kampi.feierabend.tile.ClockTileService
import de.kampi.feierabend.widget.StempelWidget

/** Simple manual dependency injection. */
object Graph {
    lateinit var appContext: Context
        private set
    lateinit var db: AppDatabase
        private set
    lateinit var time: TimeRepository
        private set
    lateinit var settings: SettingsRepository
        private set
    lateinit var backup: BackupManager
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Translated texts for code outside of Compose. */
    val texts: Texts get() = AndroidTexts(appContext)

    fun init(context: Context) {
        appContext = context.applicationContext
        db = AppDatabase.create(appContext)
        time = TimeRepository(db)
        settings = SettingsRepository(appContext)
        backup = BackupManager(time, settings)
    }

    /** Redraws everything that shows the clock state outside the app: widget and quick settings tile. */
    suspend fun refreshWidgets() {
        StempelWidget().updateAll(appContext)
        ClockTileService.requestUpdate(appContext)
    }
}

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        Graph.appScope.launch { Graph.settings.ensureInitialized() }
        Graph.appScope.launch { Graph.time.removeDaysOffOnWorkedDays() }
        // Every change of the absences (app, widget, tile, import) goes to the calendar
        Graph.appScope.launch {
            Graph.time.data.map { it.absences }.distinctUntilChanged().drop(1).collect {
                if (Graph.settings.calDav.first().isConfigured) CalendarSyncWorker.enqueue(this@App)
            }
        }
        Graph.appScope.launch { CalendarSyncWorker.schedule(this@App, Graph.settings.calDav.first().isConfigured) }
        // Plan the "target reached" / "upper limit" check for the right moment after every change
        Graph.appScope.launch {
            combine(Graph.time.data, Graph.settings.workSettings) { d, s -> d to s }.collectLatest {
                ReminderWorker.planNext(this@App)
            }
        }
        ReminderWorker.ensureChannel(this)
        Graph.appScope.launch { ReminderWorker.schedule(this@App, Graph.settings.current().reminders.any) }
    }
}
