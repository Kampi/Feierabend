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

import de.kampi.feierabend.data.ClockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The preview data must be usable: clocked in today, a balance within the limits, vacation left. */
class PreviewDataTest {
    @Test
    fun previewStateIsPlausible() {
        val s = PreviewData.state()
        assertEquals(ClockState.WORKING, s.clockState)
        assertNotNull(s.openWork)
        assertTrue(s.days(s.today.withDayOfMonth(1), s.today).isNotEmpty())
        val balance = s.balanceUntil(s.today)
        assertTrue("balance $balance", abs(balance) < 16 * 60)
        val vacation = s.calc.vacationAccount(s.today.year, s.data.absences, s.today)
        assertTrue(vacation.remaining > 0)
        assertTrue(s.openPastDays().isEmpty())
    }
}
