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

/** Finds where a break entered after the fact (when clocking out) goes in the work day. */
object BreakPlacement {
    private const val MINUTE = 60_000L

    /**
     * Returns a slot of [minutes] inside [workStart, workEnd] that does not overlap [taken]
     * (existing breaks as start/end millis). The slot sits in the middle of the largest free
     * gap, starting on a full minute where possible. If that gap is too short, the break is
     * shortened to fit it. Returns null if there is no room at all.
     */
    fun place(workStart: Long, workEnd: Long, taken: List<Pair<Long, Long>>, minutes: Int): Pair<Long, Long>? {
        if (minutes <= 0 || workEnd <= workStart) return null
        var gapStart = 0L
        var gapEnd = 0L
        var cursor = workStart
        val clipped = taken
            .map { (s, e) -> maxOf(s, workStart) to minOf(e, workEnd) }
            .filter { (s, e) -> e > s }
            .sortedBy { it.first }
        for ((s, e) in clipped + (workEnd to workEnd)) {
            if (s - cursor > gapEnd - gapStart) {
                gapStart = cursor
                gapEnd = s
            }
            cursor = maxOf(cursor, e)
        }
        val gap = gapEnd - gapStart
        if (gap <= 0) return null
        val length = minOf(minutes * MINUTE, gap)
        val centered = gapStart + (gap - length) / 2
        val rounded = (centered + MINUTE - 1) / MINUTE * MINUTE
        val start = if (rounded + length <= gapEnd) rounded else centered
        return start to start + length
    }
}
