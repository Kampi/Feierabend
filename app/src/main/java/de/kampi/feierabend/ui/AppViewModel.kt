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

package de.kampi.feierabend.ui

import androidx.annotation.StringRes
import de.kampi.feierabend.R
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import de.kampi.feierabend.Graph
import de.kampi.feierabend.backup.BackupWorker
import de.kampi.feierabend.calendar.CalendarSync
import de.kampi.feierabend.calendar.DavCalendar
import de.kampi.feierabend.calendar.CalendarSyncWorker
import de.kampi.feierabend.data.CalDavConfig
import kotlinx.coroutines.flow.first
import de.kampi.feierabend.notify.ReminderWorker
import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.data.BreakInterval
import de.kampi.feierabend.data.ClockState
import de.kampi.feierabend.data.TimeData
import de.kampi.feierabend.data.WebDavConfig
import de.kampi.feierabend.data.WorkInterval
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.domain.BreakPlacement
import de.kampi.feierabend.domain.DaySummary
import de.kampi.feierabend.domain.TimeCalculator
import de.kampi.feierabend.domain.WorkRules
import de.kampi.feierabend.domain.WorkSettings
import de.kampi.feierabend.report.MonthReport
import de.kampi.feierabend.report.PlaceReport
import de.kampi.feierabend.domain.WorkPlace
import de.kampi.feierabend.domain.WorkPlaces
import java.time.LocalDate
import java.time.YearMonth

/** Snapshot of all data plus calculations. */
class AppState(val settings: WorkSettings, val data: TimeData, val now: Long) {
    val calc = TimeCalculator(settings)
    val today: LocalDate = LocalDate.now()

    val clockState: ClockState
        get() = when {
            openWork == null -> ClockState.OFF
            activeBreak != null -> ClockState.ON_BREAK
            else -> ClockState.WORKING
        }
    val openWork: WorkInterval? get() = data.work.lastOrNull { it.end == null }
    val activeBreak: BreakInterval?
        get() = data.breaks.lastOrNull { b -> b.start <= now && (b.end == null || b.end > now) }

    fun days(from: LocalDate, to: LocalDate): List<DaySummary> =
        calc.summarize(from, to, data.work, data.breaks, data.absences, now)

    fun day(date: LocalDate): DaySummary = days(date, date).first()

    fun balanceUntil(date: LocalDate): Int = calc.balance(date, data.work, data.breaks, data.absences, now)

    /**
     * What the day would look like after clocking out at [at] with [extraBreakMinutes] entered
     * in the clock-out dialog. Uses the same placement as [de.kampi.feierabend.data.TimeRepository.clockOut].
     */
    fun clockOutPreview(at: Long, extraBreakMinutes: Int): ClockOutPreview? {
        val open = openWork ?: return null
        val breaks = data.breaks.mapNotNull { b ->
            when {
                b.start >= at -> null // a break that has not started yet is dropped on clock-out
                b.end == null || b.end > at -> b.copy(end = at)
                else -> b
            }
        }
        val slot = BreakPlacement.place(open.start, at, breaks.map { it.start to it.end!! }, extraBreakMinutes)
        val extra = slot?.let { (start, end) -> BreakInterval(date = dayOf(start), start = start, end = end) }
        val work = data.work.map { if (it.id == open.id) it.copy(end = at) else it }
        val allBreaks = breaks + listOfNotNull(extra)
        val date = LocalDate.ofEpochDay(open.date)
        val day = calc.summarize(date, date, work, allBreaks, data.absences, at).single()
        return ClockOutPreview(
            start = open.start,
            end = at,
            day = day,
            balance = calc.balance(today, work, allBreaks, data.absences, at),
            extraMinutes = slot?.let { (start, end) -> ((end - start) / 60_000L).toInt() } ?: 0,
        )
    }

    private fun dayOf(millis: Long): Long =
        java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()

    /** Past days where clocking out was forgotten. */
    fun openPastDays(): List<LocalDate> {
        val todayKey = today.toEpochDay()
        return (data.work.filter { it.end == null && it.date < todayKey }.map { it.date } +
            data.breaks.filter { it.end == null && it.date < todayKey }.map { it.date })
            .distinct().sorted().map(LocalDate::ofEpochDay)
    }
}

class ClockOutPreview(
    val start: Long,
    val end: Long,
    val day: DaySummary,
    val balance: Int,
    /** Length of the break entered in the dialog as it fits into the day (may be shorter than asked). */
    val extraMinutes: Int,
)

class AppViewModel : ViewModel(), TimeActions {

    private val ticker = flow {
        while (true) {
            emit(Unit)
            delay(20_000)
        }
    }

    val state: StateFlow<AppState?> =
        combine(Graph.settings.workSettings, Graph.time.data, ticker) { s, d, _ ->
            AppState(s, d, System.currentTimeMillis())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val webDav: StateFlow<WebDavConfig> =
        Graph.settings.webDav.stateIn(viewModelScope, SharingStarted.Eagerly, WebDavConfig())

    val calDav: StateFlow<CalDavConfig> =
        Graph.settings.calDav.stateIn(viewModelScope, SharingStarted.Eagerly, CalDavConfig())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private val _busy = kotlinx.coroutines.flow.MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private fun t(@StringRes id: Int, vararg args: Any): String = Graph.texts.get(id, *args)

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                _messages.tryEmit(t(R.string.error_message, e.message ?: e.javaClass.simpleName))
            }
            Graph.refreshWidgets()
        }
    }

    private fun io(successMessage: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            try {
                withContext(Dispatchers.IO) { block() }
                successMessage?.let { _messages.tryEmit(it) }
            } catch (e: Exception) {
                _messages.tryEmit(t(R.string.error_message, e.message ?: e.javaClass.simpleName))
            } finally {
                _busy.value = false
            }
            Graph.refreshWidgets()
        }
    }

    // --- Clocking ---
    override fun clockIn() = act {
        reportRemoved(Graph.time.clockIn())
        val work = Graph.time.snapshot().work
        val open = work.lastOrNull { it.end == null } ?: return@act
        WorkRules.restBefore(work, open.start)?.takeIf { it < WorkRules.MIN_REST_MINUTES }?.let {
            _messages.tryEmit(t(R.string.msg_short_rest, formatHm(it)))
        }
    }

    private fun reportRemoved(removed: List<Absence>) {
        if (removed.isEmpty()) return
        val what = removed.map { t(it.type.label) }.distinct().joinToString(t(R.string.list_and))
        val days = removed.map { formatShortDate(LocalDate.ofEpochDay(it.date)) }.distinct().joinToString(", ")
        _messages.tryEmit(t(R.string.msg_days_off_removed, what, days))
    }
    override fun toggleBreak() = act { Graph.time.toggleBreak() }

    private val _clockOutAt = MutableStateFlow<Long?>(null)

    /** Time the "Gehen" button was pressed while the clock-out dialog is open, else null. */
    val clockOutAt: StateFlow<Long?> = _clockOutAt

    /** Opens the clock-out dialog; the time of the button press is what gets booked. */
    override fun requestClockOut() {
        _clockOutAt.value = System.currentTimeMillis()
    }

    fun cancelClockOut() {
        _clockOutAt.value = null
    }

    fun confirmClockOut(extraBreakMinutes: Int) {
        val at = _clockOutAt.value ?: return
        _clockOutAt.value = null
        act { Graph.time.clockOut(at, extraBreakMinutes) }
    }

    // --- Editing ---
    override fun saveWork(w: WorkInterval) = act { reportRemoved(Graph.time.saveWork(w)) }
    override fun deleteWork(w: WorkInterval) = act { Graph.time.deleteWork(w) }
    override fun saveBreak(b: BreakInterval) = act { Graph.time.saveBreak(b) }
    override fun deleteBreak(b: BreakInterval) = act { Graph.time.deleteBreak(b) }

    override fun setAbsences(days: Map<LocalDate, Double>, type: AbsenceType, note: String) = act {
        if (days.isEmpty()) {
            _messages.tryEmit(t(R.string.msg_no_workdays))
        } else {
            Graph.time.setAbsences(days, type, note)
            _messages.tryEmit(t(R.string.msg_absence_added, t(type.label), days.size))
        }
    }
    override fun deleteAbsences(list: List<Absence>) = act { list.forEach { Graph.time.deleteAbsence(it) } }

    // --- Settings ---
    override fun saveSettings(s: WorkSettings) = act {
        Graph.settings.saveWorkSettings(s)
        ReminderWorker.schedule(Graph.appContext, s.reminders.any)
    }

    /** [newPassword]: null = keep stored password, "" = remove it, otherwise replace it. */
    fun saveWebDav(c: WebDavConfig, newPassword: String?) = viewModelScope.launch {
        Graph.settings.saveWebDav(c, newPassword)
        BackupWorker.schedule(Graph.appContext, c.interval)
    }

    /** Tests the entered settings; an empty [newPassword] falls back to the stored one. */
    fun testWebDav(c: WebDavConfig, newPassword: String) = io(t(R.string.msg_connection_ok)) {
        val password = newPassword.ifEmpty { Graph.settings.storedPassword() }
        Graph.backup.testWebDav(c.copy(password = password))
    }

    // --- Calendar (CalDAV) ---

    /** Saves the calendar settings and brings the calendar up to date right away. */
    fun saveCalDav(c: CalDavConfig, newPassword: String?) = viewModelScope.launch {
        Graph.settings.saveCalDav(c, newPassword)
        val configured = Graph.settings.calDav.first().isConfigured
        CalendarSyncWorker.schedule(Graph.appContext, configured)
        if (configured) CalendarSyncWorker.enqueue(Graph.appContext)
    }

    /** Tests the entered settings; an empty [newPassword] falls back to the stored one. */
    fun testCalDav(c: CalDavConfig, newPassword: String) = io(t(R.string.calendar_test_ok)) {
        val password = newPassword.ifEmpty { Graph.settings.currentCalDav().password }
        CalendarSync.test(c.copy(password = password))
    }

    /** Looks up the calendars of the account; [onResult] runs on the main thread. */
    fun findCalendars(c: CalDavConfig, newPassword: String, onResult: (List<DavCalendar>) -> Unit) = io {
        val password = newPassword.ifEmpty { Graph.settings.currentCalDav().password }
        val list = CalendarSync.find(c.copy(password = password))
        if (list.isEmpty()) error(t(R.string.calendar_none_found))
        withContext(Dispatchers.Main) { onResult(list) }
    }

    fun syncCalendarNow() = io {
        val count = CalendarSync.runAndRecord(Graph.settings.currentCalDav())
        _messages.tryEmit(Graph.appContext.resources.getQuantityString(R.plurals.calendar_synced, count, count))
    }

    fun backupNow() = io {
        val name = Graph.backup.uploadToWebDav()
        _messages.tryEmit(t(R.string.msg_backed_up, name))
    }

    fun listBackups(onResult: (List<String>) -> Unit) = io {
        val list = Graph.backup.listWebDavBackups()
        withContext(Dispatchers.Main) { onResult(list) }
    }

    fun restore(name: String) = io(t(R.string.msg_restored, name)) { Graph.backup.restoreFromWebDav(name) }

    /** Saves the time sheet of [month] as PDF or CSV to [uri]. */
    override fun exportMonthReport(uri: Uri, month: YearMonth, pdf: Boolean) = io(t(R.string.msg_report_saved)) {
        val s = state.value ?: error(t(R.string.error_not_loaded))
        val end = minOf(month.atEndOfMonth(), s.today)
        val report = MonthReport(
            month, s.days(month.atDay(1), month.atEndOfMonth()), s.balanceUntil(end), Graph.texts,
            employer = s.settings.employerOn(month.atEndOfMonth())?.name,
            places = if (s.settings.trackWorkPlace) {
                WorkPlaces.days(month.atDay(1), month.atEndOfMonth(), s.data, s.settings).associate { it.date to it.place }
            } else null,
        )
        val bytes = if (pdf) report.pdf() else report.csv().toByteArray(Charsets.UTF_8)
        Graph.appContext.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: error(t(R.string.error_file_open))
    }

    /** Office and home office days of [year] as CSV, for the tax return. */
    override fun exportPlaces(uri: Uri, year: Int) = io(t(R.string.msg_places_saved)) {
        val s = state.value ?: error(t(R.string.error_not_loaded))
        val days = WorkPlaces.days(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), s.data, s.settings)
        val csv = PlaceReport(days, { d -> s.day(d.date).netWorkMinutes }, Graph.texts).csv()
        Graph.appContext.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            ?: error(t(R.string.error_file_open))
    }

    override fun setPlace(date: LocalDate, place: WorkPlace) = act { Graph.time.setPlace(date, place) }

    fun exportLocal(uri: Uri) = io(t(R.string.msg_export_saved)) {
        val bytes = Graph.backup.export()
        Graph.appContext.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: error(t(R.string.error_file_open))
    }

    fun importLocal(uri: Uri) = io(t(R.string.msg_import_done)) {
        val bytes = Graph.appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error(t(R.string.error_file_read))
        Graph.backup.import(bytes)
    }
}
