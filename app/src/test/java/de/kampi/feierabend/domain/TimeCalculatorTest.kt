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

import org.junit.Assert.assertEquals
import org.junit.Test
import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.data.BreakInterval
import de.kampi.feierabend.data.WorkInterval
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class TimeCalculatorTest {
    private val zone = ZoneOffset.UTC

    /** Part time: Mon–Thu 8 h, Fri 5 h. */
    private val settings = WorkSettings(
        dailyTargetMinutes = DayOfWeek.entries.associateWith {
            when (it) {
                DayOfWeek.FRIDAY -> 300
                DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> 0
                else -> 480
            }
        },
        holidayOptions = HolidayOptions(FederalState.NW, halfDayChristmasEve = true),
        autoBreakMode = AutoBreakMode.LEGAL,
        trackingStart = LocalDate.of(2026, 1, 1),
    )
    private val calc = TimeCalculator(settings, zone)
    private val farFuture = LocalDate.of(2030, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(LocalTime.of(h, m)).toInstant(zone).toEpochMilli()

    private fun day(d: LocalDate, work: List<WorkInterval> = emptyList(), breaks: List<BreakInterval> = emptyList(), abs: List<Absence> = emptyList()) =
        calc.summarize(d, d, work, breaks, abs, farFuture).single()

    @Test
    fun flexDayDeductsExactlyTheDaysTarget() {
        val monday = LocalDate.of(2026, 3, 2)
        val friday = LocalDate.of(2026, 3, 6)
        val m = day(monday, abs = listOf(Absence(1, monday.toEpochDay(), AbsenceType.FLEX_DAY)))
        val f = day(friday, abs = listOf(Absence(2, friday.toEpochDay(), AbsenceType.FLEX_DAY)))
        assertEquals(-480, m.balanceMinutes)
        assertEquals(-300, f.balanceMinutes) // not a flat 8 h!
        assertEquals(-480, calc.flexDayDeduction(monday, 1.0))
        assertEquals(-300, calc.flexDayDeduction(friday, 1.0))
        assertEquals(-150, calc.flexDayDeduction(friday, 0.5))
    }

    @Test
    fun flexDayOnHolidayDeductsNothing() {
        val goodFriday = LocalDate.of(2026, 4, 3)
        assertEquals(0, calc.flexDayDeduction(goodFriday, 1.0))
    }

    @Test
    fun halfFlexDayWithWork() {
        val d = LocalDate.of(2026, 3, 3) // Tuesday, 8 h target
        val s = day(
            d,
            work = listOf(WorkInterval(1, d.toEpochDay(), at(d, 8), at(d, 12))),
            abs = listOf(Absence(1, d.toEpochDay(), AbsenceType.FLEX_DAY, 0.5)),
        )
        assertEquals(240, s.netWorkMinutes)
        assertEquals(-240, s.balanceMinutes)
    }

    @Test
    fun vacationIsBalanceNeutral() {
        val d = LocalDate.of(2026, 3, 6)
        val s = day(d, abs = listOf(Absence(1, d.toEpochDay(), AbsenceType.VACATION)))
        assertEquals(0, s.balanceMinutes)
        assertEquals(1.0, s.vacationDaysUsed, 0.0)
    }

    @Test
    fun halfVacationPlusHalfDayWork() {
        val d = LocalDate.of(2026, 3, 3)
        val s = day(
            d,
            work = listOf(WorkInterval(1, d.toEpochDay(), at(d, 8), at(d, 12))),
            abs = listOf(Absence(1, d.toEpochDay(), AbsenceType.VACATION, 0.5)),
        )
        assertEquals(0, s.balanceMinutes)
        assertEquals(0.5, s.vacationDaysUsed, 0.0)
    }

    @Test
    fun christmasEveHalfDay() {
        val d = LocalDate.of(2026, 12, 24) // Thursday
        val s = day(d)
        assertEquals(240, s.targetMinutes)
        assertEquals(-240, calc.flexDayDeduction(d, 1.0))
    }

    @Test
    fun legalBreakIsFilledUp() {
        val d = LocalDate.of(2026, 3, 3)
        val s = day(
            d,
            work = listOf(WorkInterval(1, d.toEpochDay(), at(d, 8), at(d, 17))),
            breaks = listOf(BreakInterval(1, d.toEpochDay(), at(d, 12), at(d, 12, 15))),
        )
        assertEquals(540, s.grossMinutes)
        assertEquals(15, s.stampedBreakMinutes)
        assertEquals(30, s.effectiveBreakMinutes)
        assertEquals(510, s.netWorkMinutes)
    }

    @Test
    fun legalBreakDoesNotPushBelowSixHours() {
        assertEquals(0, calc.autoBreakFor(360))
        assertEquals(10, calc.autoBreakFor(370))
        assertEquals(30, calc.autoBreakFor(570))
        assertEquals(40, calc.autoBreakFor(580))
        assertEquals(45, calc.autoBreakFor(700))
    }

    @Test
    fun businessTripWithoutStampsCreditsTarget() {
        val d = LocalDate.of(2026, 3, 3)
        val s = day(d, abs = listOf(Absence(1, d.toEpochDay(), AbsenceType.BUSINESS_TRIP)))
        assertEquals(0, s.balanceMinutes)
    }

    @Test
    fun vacationAccountCarriesOver() {
        val s = settings.copy(vacationDaysPerYear = 30.0, vacationCarryOverDays = 5.0)
        val c = TimeCalculator(s, zone)
        val abs = listOf(Absence(1, LocalDate.of(2026, 3, 3).toEpochDay(), AbsenceType.VACATION))
        val y2026 = c.vacationAccount(2026, abs, LocalDate.of(2026, 12, 31))
        assertEquals(34.0, y2026.remaining, 0.0)
        val y2027 = c.vacationAccount(2027, abs, LocalDate.of(2026, 12, 31))
        assertEquals(34.0, y2027.carryOver, 0.0)
        assertEquals(64.0, y2027.remaining, 0.0)
    }

    @Test
    fun daysBeforeTrackingStartHaveNoTarget() {
        val c = TimeCalculator(settings.copy(trackingStart = LocalDate.of(2026, 12, 18)), zone) // a Friday
        val week = c.summarize(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 18), emptyList(), emptyList(), emptyList(), farFuture)
        assertEquals(listOf(0, 0, 0, 0, 300), week.map { it.targetMinutes })
        assertEquals(-300, week.sumOf { it.balanceMinutes })
        assertEquals(-300, c.balance(LocalDate.of(2026, 12, 18), emptyList(), emptyList(), emptyList(), farFuture))
    }

    @Test
    fun flexDayBeforeTrackingStartStillCounts() {
        val c = TimeCalculator(settings.copy(trackingStart = LocalDate.of(2026, 12, 18)), zone)
        val flex = LocalDate.of(2026, 12, 2) // Wednesday, 8 h
        val abs = listOf(Absence(1, flex.toEpochDay(), AbsenceType.FLEX_DAY))
        val d = c.summarize(flex, flex, emptyList(), emptyList(), abs, farFuture).single()
        assertEquals(480, d.flexDayMinutes)
        assertEquals(-480, d.balanceMinutes)
        // Empty days between the flex day and tracking start stay neutral
        assertEquals(-480 - 300, c.balance(LocalDate.of(2026, 12, 18), emptyList(), emptyList(), abs, farFuture))
    }
}
