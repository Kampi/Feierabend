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

package de.kampi.feierabend.domain

import de.kampi.feierabend.XmlTexts
import de.kampi.feierabend.backup.BackupSettings
import de.kampi.feierabend.data.DayPlace
import de.kampi.feierabend.data.TimeData
import de.kampi.feierabend.data.WorkInterval
import de.kampi.feierabend.report.PlaceReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class WorkPlacesTest {
    init {
        java.util.Locale.setDefault(java.util.Locale.GERMANY)
    }

    private val zone = ZoneOffset.UTC
    private fun at(d: LocalDate, h: Int) = d.atTime(LocalTime.of(h, 0)).toInstant(zone).toEpochMilli()
    private val monday = LocalDate.of(2026, 3, 2)

    /** Monday to Friday worked; Friday is home office by default; Tuesday was switched to home office. */
    private val settings = WorkSettings(homeOfficeDays = setOf(DayOfWeek.FRIDAY))
    private val data = TimeData(
        work = (0L..4L).map { i -> monday.plusDays(i).let { WorkInterval(i + 1, it.toEpochDay(), at(it, 8), at(it, 16)) } },
        breaks = emptyList(),
        absences = emptyList(),
        places = listOf(DayPlace(monday.plusDays(1).toEpochDay(), WorkPlace.HOME), DayPlace(monday.plusDays(6).toEpochDay(), WorkPlace.HOME)),
    )

    @Test
    fun countsWorkedDaysAtTheirPlace() {
        val counts = WorkPlaces.count(monday, monday.plusDays(6), data, settings)
        // Sunday has a chosen place but no work: it does not count
        assertEquals(mapOf(WorkPlace.OFFICE to 3, WorkPlace.HOME to 2), counts)
        val days = WorkPlaces.days(monday, monday.plusDays(6), data, settings)
        assertEquals(listOf(false, true, false, false, false), days.map { it.chosen })
        assertEquals(WorkPlace.HOME, days.last().place) // Friday from the weekday default
    }

    @Test
    fun aChosenPlaceBeatsTheWeekdayDefault() {
        val friday = monday.plusDays(4)
        assertEquals(WorkPlace.OFFICE, settings.placeOn(friday, WorkPlace.OFFICE))
        assertEquals(WorkPlace.HOME, settings.placeOn(friday, null))
        assertEquals(WorkPlace.OFFICE, settings.placeOn(monday, null))
    }

    @Test
    fun taxCsvListsEveryDayAndTheTotals() {
        val days = WorkPlaces.days(monday, monday.plusDays(6), data, settings)
        val csv = PlaceReport(days, { 480 }, XmlTexts("de")).csv()
        val lines = csv.removePrefix("\uFEFF").lines()
        assertEquals("Datum;Wochentag;Arbeitsort;Gearbeitet", lines[0])
        assertEquals("03.03.2026;Dienstag;Homeoffice;8:00", lines[2])
        assertTrue(lines.contains("Büro;3"))
        assertTrue(lines.contains("Homeoffice;2"))
    }

    @Test
    fun backupKeepsTheNewSettings() {
        val s = WorkSettings(
            homeOfficeDays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            trackWorkPlace = false,
            reminders = Reminders(targetReached = true, upperLimit = true),
            trackingStart = monday,
        )
        val back = BackupSettings.from(s).toWorkSettings()
        assertEquals(s.homeOfficeDays, back.homeOfficeDays)
        assertEquals(false, back.trackWorkPlace)
        assertEquals(s.reminders, back.reminders)
    }

    @Test
    fun newRemindersAreOffByDefault() {
        val r = Reminders()
        assertEquals(false, r.targetReached)
        assertEquals(false, r.upperLimit)
    }
}
