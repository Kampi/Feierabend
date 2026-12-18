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

package de.kampi.feierabend.report

import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.data.WorkInterval
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.domain.AutoBreakMode
import de.kampi.feierabend.domain.TimeCalculator
import de.kampi.feierabend.domain.WorkSettings
import de.kampi.feierabend.XmlTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset

class MonthReportTest {
    init {
        // Dates and weekdays follow the device language; the expectations below are German
        java.util.Locale.setDefault(java.util.Locale.GERMANY)
    }

    private val zone = ZoneOffset.UTC
    private val month = YearMonth.of(2026, 3)
    private val calc = TimeCalculator(
        WorkSettings(dailyTargetMinutes = WorkSettings.workweek(480), autoBreakMode = AutoBreakMode.LEGAL, trackingStart = month.atDay(1)),
        zone,
    )
    private fun at(d: LocalDate, h: Int) = d.atTime(LocalTime.of(h, 0)).toInstant(zone).toEpochMilli()

    private val monday = LocalDate.of(2026, 3, 2)
    private val report = MonthReport(
        month,
        calc.summarize(
            month.atDay(1), month.atEndOfMonth(),
            listOf(WorkInterval(1, monday.toEpochDay(), at(monday, 7), at(monday, 16))),
            emptyList(),
            listOf(Absence(1, monday.plusDays(1).toEpochDay(), AbsenceType.VACATION, note = "Ostsee; Strand")),
            at(month.atEndOfMonth(), 23),
        ),
        balanceAtEnd = -600,
        texts = XmlTexts("de"),
        zone = zone,
    )

    @Test
    fun oneRowPerDayWithTimes() {
        assertEquals(31, report.rows.size)
        val mon = report.rows[1]
        assertEquals("07:00", mon.from)
        assertEquals("16:00", mon.to)
        assertEquals("0:30", mon.pause) // legal break after 6 h
        assertEquals("8:30", mon.worked)
        assertEquals("+0:30", mon.balance)
        assertTrue(report.rows[0].isFree) // Sunday
    }

    @Test
    fun csvIsSemicolonSeparatedWithTotals() {
        val lines = report.csv().removePrefix("\uFEFF").lines()
        assertEquals("Datum;Tag;Kommen;Gehen;Pause;Gearbeitet;Soll;Saldo;Bemerkung", lines[0])
        assertTrue(lines[2].startsWith("02.03.;Mo;07:00;16:00;0:30;8:30;8:00;+0:30;"))
        assertTrue(lines[3].endsWith(";\"Urlaub (Ostsee; Strand)\"")) // a note with ; is quoted
        assertTrue(lines.any { it == "Urlaubstage;1" })
        assertTrue(lines.any { it == "Gleitzeitkonto am Monatsende;−10:00" })
    }

    @Test
    fun workPlacesShowInNotesAndTotals() {
        val withPlaces = MonthReport(
            month,
            calc.summarize(month.atDay(1), month.atEndOfMonth(), listOf(WorkInterval(1, monday.toEpochDay(), at(monday, 7), at(monday, 16))), emptyList(), emptyList(), at(month.atEndOfMonth(), 23)),
            balanceAtEnd = 0, texts = XmlTexts("de"),
            places = mapOf(monday to de.kampi.feierabend.domain.WorkPlace.HOME), zone = zone,
        )
        assertEquals("Homeoffice", withPlaces.rows[1].note)
        assertTrue(withPlaces.totals.contains("Homeoffice" to "1"))
        assertTrue(withPlaces.totals.contains("Büro" to "0"))
        // Without tracking, nothing changes
        assertTrue(report.totals.none { it.first == "Büro" })
    }
}
