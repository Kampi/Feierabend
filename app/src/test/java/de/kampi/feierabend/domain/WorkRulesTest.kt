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

import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.data.BreakInterval
import de.kampi.feierabend.data.WorkInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class WorkRulesTest {
    private val zone = ZoneOffset.UTC
    private val settings = WorkSettings(
        dailyTargetMinutes = WorkSettings.workweek(480),
        autoBreakMode = AutoBreakMode.LEGAL,
        trackingStart = LocalDate.of(2026, 1, 1),
    )
    private val calc = TimeCalculator(settings, zone)
    private val monday = LocalDate.of(2026, 3, 2)
    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(LocalTime.of(h, m)).toInstant(zone).toEpochMilli()

    private fun day(work: List<WorkInterval>, breaks: List<BreakInterval> = emptyList(), abs: List<Absence> = emptyList(), now: Long) =
        calc.summarize(monday, monday, work, breaks, abs, now).single()

    @Test
    fun targetIncludesTheLegalBreak() {
        // 8 h target, clocked in at 7:00, now 9:00: 6 h net left + 30 min legal break → 6:30 h more
        val d = day(listOf(WorkInterval(1, monday.toEpochDay(), at(monday, 7), null)), now = at(monday, 9))
        assertEquals(390, WorkRules.minutesUntilTarget(d, calc))
    }

    @Test
    fun stampedBreakIsNotAddedTwice() {
        // 30 min already stamped: no further break needed → 8 h net = 8:30 h attendance → 4:30 h left at 11:00
        val d = day(
            listOf(WorkInterval(1, monday.toEpochDay(), at(monday, 7), null)),
            listOf(BreakInterval(1, monday.toEpochDay(), at(monday, 9), at(monday, 9, 30))),
            now = at(monday, 11),
        )
        assertEquals(270, WorkRules.minutesUntilTarget(d, calc))
    }

    @Test
    fun targetReachedAndNoTarget() {
        val done = day(listOf(WorkInterval(1, monday.toEpochDay(), at(monday, 7), at(monday, 16))), now = at(monday, 17))
        assertEquals(0, WorkRules.minutesUntilTarget(done, calc))
        val vacation = day(emptyList(), abs = listOf(Absence(1, monday.toEpochDay(), AbsenceType.VACATION)), now = at(monday, 9))
        assertNull(WorkRules.minutesUntilTarget(vacation, calc))
    }

    @Test
    fun shortRestIsDetected() {
        val tuesday = monday.plusDays(1)
        val work = listOf(
            WorkInterval(1, monday.toEpochDay(), at(monday, 12), at(monday, 22)),
            WorkInterval(2, tuesday.toEpochDay(), at(tuesday, 7), null),
        )
        assertEquals(540, WorkRules.shortRestOn(work, tuesday.toEpochDay())) // 22:00 → 7:00 = 9 h
        val rested = work.map { if (it.id == 2L) it.copy(start = at(tuesday, 9)) else it }
        assertNull(WorkRules.shortRestOn(rested, tuesday.toEpochDay())) // 11 h exactly is fine
    }

    @Test
    fun flexLimits() {
        val s = settings.copy(flexUpperLimitMinutes = 40 * 60, flexLowerLimitMinutes = 20 * 60)
        assertEquals(WorkRules.FlexLimit.UPPER, WorkRules.crossedFlexLimit(40 * 60 + 1, s))
        assertEquals(WorkRules.FlexLimit.LOWER, WorkRules.crossedFlexLimit(-20 * 60 - 1, s))
        assertNull(WorkRules.crossedFlexLimit(-20 * 60, s))
        assertNull(WorkRules.crossedFlexLimit(100 * 60, settings)) // no limits set
    }
}
