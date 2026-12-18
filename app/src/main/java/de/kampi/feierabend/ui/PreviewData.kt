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

import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.data.BreakInterval
import de.kampi.feierabend.data.DayPlace
import de.kampi.feierabend.data.TimeData
import de.kampi.feierabend.data.WorkInterval
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.domain.Employer
import de.kampi.feierabend.domain.FederalState
import de.kampi.feierabend.domain.HolidayOptions
import de.kampi.feierabend.domain.WorkPlace
import de.kampi.feierabend.domain.WorkSettings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/**
 * Made-up data for the Compose previews (Previews.kt) and the widget preview: about three
 * months of work up to today, clocked in since 07:02, some vacation, a sick day and a flex day.
 * Everything is relative to today, so the previews never run out of data.
 */
object PreviewData {
    private val zone: ZoneId = ZoneId.systemDefault()
    val today: LocalDate = LocalDate.now()

    /** "Now" is fixed at 13:05 today, so the previews look the same all day. */
    val now: Long = at(today, 13 * 60 + 5)

    val settings = WorkSettings(
        holidayOptions = HolidayOptions(FederalState.BY),
        trackingStart = today.minusMonths(3).withDayOfMonth(1),
        employers = listOf(Employer("Muster GmbH", LocalDate.of(2023, 4, 1))),
        initialBalanceMinutes = 150,
        flexUpperLimitMinutes = 16 * 60,
        flexLowerLimitMinutes = 10 * 60,
        vacationCarryOverDays = 2.0,
    )

    val data: TimeData = build()

    fun state(): AppState = AppState(settings, data, now)

    private fun at(date: LocalDate, minutes: Int): Long =
        date.atStartOfDay(zone).plusMinutes(minutes.toLong()).toInstant().toEpochMilli()

    private fun build(): TimeData {
        val work = ArrayList<WorkInterval>()
        val breaks = ArrayList<BreakInterval>()
        val absences = ArrayList<Absence>()
        val vacation = (21L..25L).map { today.minusDays(it) }.toSet()
        val sick = today.minusDays(40)
        val flex = today.minusDays(12)
        var d = settings.trackingStart
        var i = 0
        while (!d.isAfter(today.plusDays(30))) {
            val key = d.toEpochDay()
            val weekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
            when {
                weekend -> Unit
                d in vacation -> absences += Absence(absences.size + 1L, key, AbsenceType.VACATION, note = "Urlaub")
                d == sick -> absences += Absence(absences.size + 1L, key, AbsenceType.SICK)
                d == flex -> absences += Absence(absences.size + 1L, key, AbsenceType.FLEX_DAY)
                // Planned vacation in two weeks
                d.isAfter(today.plusDays(13)) && d.isBefore(today.plusDays(19)) ->
                    absences += Absence(absences.size + 1L, key, AbsenceType.VACATION)
                d == today -> work += WorkInterval(work.size + 1L, key, at(d, 7 * 60 + 2), null)
                d.isBefore(today) -> {
                    // A pseudo-random but stable day: start 6:50–7:35, 30 or 45 min break, ±25 min
                    val start = 410 + (i * 37) % 45
                    val pause = if (i % 3 == 0) 45 else 30
                    val length = 480 + pause + ((i * 53) % 51) - 25
                    work += WorkInterval(work.size + 1L, key, at(d, start), at(d, start + length))
                    val b = 11 * 60 + 45 + (i * 7) % 15
                    breaks += BreakInterval(breaks.size + 1L, key, at(d, b), at(d, b + pause))
                    i++
                }
            }
            d = d.plusDays(1)
        }
        // Wednesdays in home office, so the place chips and counts have something to show
        val places = work.map { LocalDate.ofEpochDay(it.date) }.filter { it.dayOfWeek == DayOfWeek.WEDNESDAY }
            .map { DayPlace(it.toEpochDay(), WorkPlace.HOME) }
        return TimeData(work, breaks, absences, places)
    }
}
