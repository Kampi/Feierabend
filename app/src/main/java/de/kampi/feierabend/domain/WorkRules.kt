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

import de.kampi.feierabend.data.WorkInterval
import kotlin.math.max

/** Rules around the working day: end-of-day forecast, legal limits (ArbZG), flextime limits. */
object WorkRules {
    /** ArbZG §3: at most 10 hours of work a day. */
    const val MAX_WORK_MINUTES = 600

    /** ArbZG §5: at least 11 hours of rest between two working days. */
    const val MIN_REST_MINUTES = 660

    /** ArbZG §4: a break is due after 6 hours of work. */
    const val BREAK_DUE_AFTER_MINUTES = 360

    /**
     * Attendance minutes still needed until the day's target is reached, counting the automatic
     * break that kicks in on the way (e.g. the legal 30 min after 6 h). 0 = target reached,
     * null = the day has no target.
     */
    fun minutesUntilTarget(day: DaySummary, calc: TimeCalculator): Int? {
        val needed = day.targetMinutes - day.absenceCreditMinutes
        if (day.targetMinutes <= 0 || needed <= 0) return null
        if (day.netWorkMinutes >= needed) return 0
        var gross = day.grossMinutes
        while (gross < 24 * 60) {
            gross++
            if (gross - max(day.stampedBreakMinutes, calc.autoBreakFor(gross)) >= needed) return gross - day.grossMinutes
        }
        return null
    }

    /** Rest in minutes between the last clock-out before [start] and [start], or null if there is none. */
    fun restBefore(work: List<WorkInterval>, start: Long): Int? {
        val lastEnd = work.mapNotNull { it.end }.filter { it <= start }.maxOrNull() ?: return null
        return ((start - lastEnd) / 60_000L).toInt()
    }

    /** Rest before the first clock-in on day [date], if it is shorter than the legal 11 hours. */
    fun shortRestOn(work: List<WorkInterval>, date: Long): Int? {
        val firstStart = work.filter { it.date == date }.minOfOrNull { it.start } ?: return null
        return restBefore(work, firstStart)?.takeIf { it < MIN_REST_MINUTES }
    }

    /** Which flextime limit [balance] has crossed, or null if none (or no limits are set). */
    fun crossedFlexLimit(balance: Int, settings: WorkSettings): FlexLimit? = when {
        settings.flexUpperLimitMinutes?.let { balance > it } == true -> FlexLimit.UPPER
        settings.flexLowerLimitMinutes?.let { balance < -it } == true -> FlexLimit.LOWER
        else -> null
    }

    enum class FlexLimit { UPPER, LOWER }
}
