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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HolidaysTest {

    private fun dates(state: FederalState, year: Int) =
        Holidays.forYear(year, HolidayOptions(state, halfDayChristmasEve = false, halfDayNewYearsEve = false)).map { it.date }.toSet() // statutory holidays only

    @Test
    fun easterSundayKnownDates() {
        assertEquals(LocalDate.of(2024, 3, 31), Holidays.easterSunday(2024))
        assertEquals(LocalDate.of(2025, 4, 20), Holidays.easterSunday(2025))
        assertEquals(LocalDate.of(2026, 4, 5), Holidays.easterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), Holidays.easterSunday(2027))
    }

    @Test
    fun repentanceDay() {
        assertEquals(LocalDate.of(2025, 11, 19), Holidays.repentanceDay(2025))
        assertEquals(LocalDate.of(2026, 11, 18), Holidays.repentanceDay(2026))
    }

    @Test
    fun stateSpecificHolidays() {
        assertTrue(LocalDate.of(2026, 6, 4) in dates(FederalState.NW, 2026)) // Corpus Christi
        assertFalse(LocalDate.of(2026, 6, 4) in dates(FederalState.NI, 2026))
        assertTrue(LocalDate.of(2026, 10, 31) in dates(FederalState.NI, 2026)) // Reformation Day
        assertTrue(LocalDate.of(2026, 11, 18) in dates(FederalState.SN, 2026)) // Repentance Day
        assertTrue(LocalDate.of(2026, 3, 8) in dates(FederalState.BE, 2026))
        assertTrue(LocalDate.of(2026, 9, 20) in dates(FederalState.TH, 2026))
        assertTrue(LocalDate.of(2026, 8, 15) in dates(FederalState.SL, 2026))
        assertFalse(LocalDate.of(2026, 8, 15) in dates(FederalState.BY, 2026))
    }

    @Test
    fun holidayCounts2026() {
        assertEquals(10, dates(FederalState.HB, 2026).size) // 9 nationwide + Reformation Day
        assertEquals(12, dates(FederalState.BY, 2026).size) // + Epiphany, Corpus Christi, All Saints
    }
}
