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

package de.kampi.feierabend.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.domain.BreakPlacement
import de.kampi.feierabend.domain.WorkPlace
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class ClockState { OFF, WORKING, ON_BREAK }

/** Absences that mean "not working that day"; stamping on such a day deletes them. */
private val DAYS_OFF = setOf(AbsenceType.VACATION, AbsenceType.FLEX_DAY)

data class TimeData(
    val work: List<WorkInterval>,
    val breaks: List<BreakInterval>,
    val absences: List<Absence>,
    val places: List<DayPlace> = emptyList(),
) {
    /** The chosen work place per day (epoch day). */
    val placeByDay: Map<Long, WorkPlace> by lazy { places.associate { it.date to it.place } }
}

/** Single entry point for all clocking and absence actions (app and widget). */
class TimeRepository(
    private val db: AppDatabase,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val dao = db.timeDao()

    val data: Flow<TimeData> =
        combine(dao.observeWork(), dao.observeBreaks(), dao.observeAbsences(), dao.observePlaces()) { w, b, a, p ->
            TimeData(w, b, a, p)
        }

    suspend fun snapshot(): TimeData = TimeData(dao.allWork(), dao.allBreaks(), dao.allAbsences(), dao.allPlaces())

    /** Office or home office on [day]. */
    suspend fun setPlace(day: LocalDate, place: WorkPlace) = dao.upsertPlace(DayPlace(day.toEpochDay(), place))

    private fun dayOf(millis: Long): Long = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()

    suspend fun state(now: Long = System.currentTimeMillis()): ClockState {
        if (dao.openWork() == null) return ClockState.OFF
        val br = dao.activeBreak(now)
        return if (br != null && br.start <= now) ClockState.ON_BREAK else ClockState.WORKING
    }

    /** Clock in. If already clocked in, nothing happens (except ending a running break). */
    suspend fun clockIn(now: Long = System.currentTimeMillis()): List<Absence> = db.withTransaction {
        if (dao.openWork() == null) {
            dao.insertWork(WorkInterval(date = dayOf(now), start = now, end = null))
            clearDaysOff(dayOf(now))
        } else {
            endBreak(now)
            emptyList()
        }
    }

    /**
     * A stamped day is a working day: full-day vacation and flex days on [day] are deleted.
     * Half days stay, since working the other half is normal. Returns what was deleted.
     */
    private suspend fun clearDaysOff(day: Long): List<Absence> {
        val off = dao.allAbsences().filter { it.date == day && it.fraction >= 1.0 && it.type in DAYS_OFF }
        off.forEach { dao.deleteAbsence(it) }
        return off
    }

    /**
     * Clock out: ends a running break and the work interval. [extraBreakMinutes] adds a break
     * entered after the fact, placed by [BreakPlacement] so it does not overlap stamped breaks.
     */
    suspend fun clockOut(now: Long = System.currentTimeMillis(), extraBreakMinutes: Int = 0) = db.withTransaction {
        endBreak(now)
        val work = dao.openWork() ?: return@withTransaction
        dao.updateWork(work.copy(end = now))
        val taken = dao.allBreaks().map { it.start to (it.end ?: now) }
        BreakPlacement.place(work.start, now, taken, extraBreakMinutes)?.let { (start, end) ->
            dao.insertBreak(BreakInterval(date = dayOf(start), start = start, end = end))
        }
    }

    /** Break stopwatch: starts or ends a break. Only while clocked in. */
    suspend fun toggleBreak(now: Long = System.currentTimeMillis()) = db.withTransaction {
        if (dao.openWork() == null) return@withTransaction
        val active = dao.activeBreak(now)
        if (active != null && active.start <= now) {
            dao.updateBreak(active.copy(end = now))
        } else {
            dao.insertBreak(BreakInterval(date = dayOf(now), start = now, end = null))
        }
    }

    private suspend fun endBreak(now: Long) {
        val active = dao.activeBreak(now) ?: return
        if (active.start > now) dao.deleteBreak(active) else dao.updateBreak(active.copy(end = now))
    }

    // --- Editing ---
    /** Saves a work interval; like [clockIn], it deletes full days off on that day and returns them. */
    suspend fun saveWork(w: WorkInterval): List<Absence> = db.withTransaction {
        val fixed = w.copy(date = dayOf(w.start))
        if (fixed.id == 0L) dao.insertWork(fixed) else dao.updateWork(fixed)
        clearDaysOff(fixed.date)
    }

    suspend fun deleteWork(w: WorkInterval) = dao.deleteWork(w)

    suspend fun saveBreak(b: BreakInterval) {
        val fixed = b.copy(date = dayOf(b.start))
        if (fixed.id == 0L) dao.insertBreak(fixed) else dao.updateBreak(fixed)
    }

    suspend fun deleteBreak(b: BreakInterval) = dao.deleteBreak(b)

    /**
     * Creates absences for the given days. Existing absences on those days are
     * replaced to avoid double bookings.
     */
    /** Stores one absence per day; [days] maps each day to its fraction of the day's target. */
    suspend fun setAbsences(days: Map<LocalDate, Double>, type: AbsenceType, note: String) =
        db.withTransaction {
            days.keys.forEach { dao.deleteAbsencesOn(it.toEpochDay()) }
            dao.insertAbsences(days.map { (d, f) -> Absence(date = d.toEpochDay(), type = type, fraction = f, note = note) })
        }

    suspend fun deleteAbsence(a: Absence) = dao.deleteAbsence(a)

    suspend fun clearAbsencesOn(day: LocalDate) = dao.deleteAbsencesOn(day.toEpochDay())

    /** Replaces the entire data set (restore from backup). */
    suspend fun replaceAll(data: TimeData) = db.withTransaction {
        dao.clearWork(); dao.clearBreaks(); dao.clearAbsences(); dao.clearPlaces()
        dao.insertAllPlaces(data.places)
        dao.insertAllWork(data.work)
        dao.insertAllBreaks(data.breaks)
        dao.insertAbsences(data.absences)
        removeDaysOffOnWorkedDays()
    }

    /**
     * Enforces the [clearDaysOff] rule on existing data (stamped before the rule existed, or
     * restored from an older backup). Returns what was deleted.
     */
    suspend fun removeDaysOffOnWorkedDays(): List<Absence> = db.withTransaction {
        dao.allWork().map { it.date }.distinct().flatMap { clearDaysOff(it) }
    }
}
