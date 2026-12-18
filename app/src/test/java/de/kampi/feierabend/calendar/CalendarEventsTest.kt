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

import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.domain.AbsenceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class CalendarEventsTest {
    private val all = AbsenceType.entries.toSet()
    private val christmas = setOf(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 26))
    private val workday = { d: LocalDate -> d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY && d !in christmas }
    private val title = { t: AbsenceType, half: Boolean -> t.name + if (half) " ½" else "" }

    private fun abs(date: LocalDate, type: AbsenceType = AbsenceType.VACATION, fraction: Double = 1.0, note: String = "") =
        Absence(0, date.toEpochDay(), type, fraction, note)

    private fun days(from: LocalDate, to: LocalDate, type: AbsenceType = AbsenceType.VACATION) =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.filter(workday).map { abs(it, type) }.toList()

    @Test
    fun weekendsAndHolidaysDoNotSplitAPeriod() {
        // 21.12.–31.12.2026: Christmas and the weekend in between
        val events = CalendarEvents.build(days(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 31)), all, workday, title)
        assertEquals(1, events.size)
        assertEquals(LocalDate.of(2026, 12, 21), events[0].first)
        assertEquals(LocalDate.of(2026, 12, 31), events[0].last)
    }

    @Test
    fun aWorkdayInBetweenSplitsAndTypesAreSeparate() {
        val list = listOf(
            abs(LocalDate.of(2026, 3, 2)), abs(LocalDate.of(2026, 3, 3)),
            abs(LocalDate.of(2026, 3, 5)), // Wednesday 4th is a workday
            abs(LocalDate.of(2026, 3, 6), AbsenceType.SICK),
        )
        val events = CalendarEvents.build(list, all, workday, title)
        assertEquals(listOf("2026-03-02..2026-03-03 VACATION", "2026-03-05..2026-03-05 VACATION", "2026-03-06..2026-03-06 SICK"),
            events.map { "${it.first}..${it.last} ${it.type}" })
    }

    @Test
    fun onlyChosenTypesAndHalfDaysStandAlone() {
        val list = listOf(
            abs(LocalDate.of(2026, 3, 2)), abs(LocalDate.of(2026, 3, 3), fraction = 0.5),
            abs(LocalDate.of(2026, 3, 4), AbsenceType.BUSINESS_TRIP),
        )
        val events = CalendarEvents.build(list, setOf(AbsenceType.VACATION), workday, title)
        assertEquals(2, events.size)
        assertEquals("VACATION ½", events[1].summary)
        assertTrue(events[1].half)
    }

    @Test
    fun uidIsStableAndFollowsTheContent() {
        val a = CalendarEvents.build(listOf(abs(LocalDate.of(2026, 3, 2))), all, workday, title).single()
        val b = CalendarEvents.build(listOf(abs(LocalDate.of(2026, 3, 2))), all, workday, title).single()
        val c = CalendarEvents.build(listOf(abs(LocalDate.of(2026, 3, 2), note = "Ski")), all, workday, title).single()
        assertEquals(a.uid, b.uid)
        assertNotEquals(a.uid, c.uid)
        assertTrue(a.fileName.startsWith("feierabend-2026-03-02-vacation-") && a.fileName.endsWith(".ics"))
    }

    @Test
    fun icsIsAnAllDayEventWithExclusiveEnd() {
        val e = CalendarEvent(AbsenceType.VACATION, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 31), false, "Ski; Berge, Schnee", "Urlaub")
        val ics = CalendarEvents.ics(e, Instant.parse("2026-12-18T12:00:00Z"))
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20261221\r\n"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20270101\r\n"))
        assertTrue(ics.contains("DTSTAMP:20261218T120000Z\r\n"))
        assertTrue(ics.contains("SUMMARY:Urlaub\r\n"))
        assertTrue(ics.contains("DESCRIPTION:Ski\\; Berge\\, Schnee\r\n"))
        assertTrue(ics.contains("UID:${e.uid}\r\n"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))
        assertFalse(ics.replace("\r\n", "").contains("\n"))
    }

    @Test
    fun longLinesAreFoldedAt75Octets() {
        val line = "DESCRIPTION:" + "ä".repeat(60)
        val folded = CalendarEvents.fold(line)
        folded.split("\r\n").forEach { assertTrue(it.toByteArray().size <= 75) }
        assertEquals(line, folded.replace("\r\n ", ""))
    }

    @Test
    fun planOnlyTouchesOwnFiles() {
        val keep = CalendarEvent(AbsenceType.VACATION, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 2), false, "", "Urlaub")
        val add = CalendarEvent(AbsenceType.SICK, LocalDate.of(2026, 3, 9), LocalDate.of(2026, 3, 9), false, "", "Krank")
        val existing = setOf(keep.fileName, "feierabend-2026-01-01-vacation-abcdef.ics", "birthday.ics")
        val (upload, delete) = CalendarEvents.plan(existing, listOf(keep, add))
        assertEquals(listOf(add), upload)
        assertEquals(listOf("feierabend-2026-01-01-vacation-abcdef.ics"), delete)
    }
}
