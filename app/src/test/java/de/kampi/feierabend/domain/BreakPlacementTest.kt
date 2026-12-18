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
import org.junit.Assert.assertNull
import org.junit.Test

class BreakPlacementTest {
    private fun t(h: Int, m: Int = 0) = (h * 60L + m) * 60_000L

    @Test
    fun breakSitsInTheMiddleOfTheDay() {
        assertEquals(t(11, 45) to t(12, 15), BreakPlacement.place(t(8), t(16), emptyList(), 30))
    }

    @Test
    fun breakStartsOnAFullMinute() {
        // 7:50–16:31 → middle 12:10:30, rounded up to 11:56 start
        val (start, end) = BreakPlacement.place(t(7, 50), t(16, 31), emptyList(), 30)!!
        assertEquals(0L, start % 60_000L)
        assertEquals(30 * 60_000L, end - start)
    }

    @Test
    fun breakAvoidsStampedBreaks() {
        // Stamped break 9:00–9:15; largest free gap is 9:15–16:00
        val slot = BreakPlacement.place(t(8), t(16), listOf(t(9) to t(9, 15)), 30)!!
        assertEquals(t(12, 23) to t(12, 53), slot)
    }

    @Test
    fun breakIsShortenedWhenTheDayIsTooShort() {
        assertEquals(t(8) to t(8, 20), BreakPlacement.place(t(8), t(8, 20), emptyList(), 30))
    }

    @Test
    fun noRoomReturnsNull() {
        assertNull(BreakPlacement.place(t(8), t(9), listOf(t(7) to t(10)), 15))
        assertNull(BreakPlacement.place(t(8), t(16), emptyList(), 0))
    }
}
