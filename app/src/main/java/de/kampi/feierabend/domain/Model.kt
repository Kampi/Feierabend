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

import java.time.DayOfWeek
import java.time.LocalDate

/** Kinds of absences / special days. */
enum class AbsenceType(val label: String, val allowsHalfDay: Boolean) {
    /** Vacation: target time is credited, uses up vacation entitlement. */
    VACATION("Urlaub", true),

    /** Sick leave: target time is credited. */
    SICK("Krank", true),

    /**
     * Flex day (time off in lieu): NO time is credited. The day's target time stays
     * in place and is therefore deducted from the flextime balance.
     */
    FLEX_DAY("Gleittag", true),

    /** Business trip: stamped time counts; without stamps, optionally the target time. */
    BUSINESS_TRIP("Dienstreise", false),

    /** Other paid absence (special leave, doctor, authorities, …): target time is credited. */
    OTHER("Sonstige Fehlzeit", true),
}

enum class AutoBreakMode(val label: String) {
    OFF("Keine automatische Pause"),
    FIXED("Feste Pause ab Schwellwert"),
    LEGAL("Gesetzliche Mindestpause (ArbZG §4)"),
}

data class WorkSettings(
    /** Daily target time in minutes per weekday. */
    val dailyTargetMinutes: Map<DayOfWeek, Int> = DEFAULT_TARGETS,
    val holidayOptions: HolidayOptions = HolidayOptions(FederalState.NW),
    val autoBreakMode: AutoBreakMode = AutoBreakMode.LEGAL,
    val autoBreakMinutes: Int = 30,
    val autoBreakThresholdMinutes: Int = 360,
    /** Break lengths (minutes, at most [MAX_BREAK_PRESETS]) offered when clocking out. */
    val breakPresets: List<Int> = DEFAULT_BREAK_PRESETS,
    val businessTripCreditsTarget: Boolean = true,
    val vacationDaysPerYear: Double = 30.0,
    /** Remaining vacation carried into the first tracked year. */
    val vacationCarryOverDays: Double = 0.0,
    val autoCarryOverVacation: Boolean = true,
    val trackingStart: LocalDate = LocalDate.now(),
    /** Flextime carry-over at tracking start (minutes, may be negative). */
    val initialBalanceMinutes: Int = 0,
    /** Warn above this flextime balance (minutes, positive); null = no limit. */
    val flexUpperLimitMinutes: Int? = null,
    /** Warn below minus this flextime balance (minutes, positive); null = no limit. */
    val flexLowerLimitMinutes: Int? = null,
    val reminders: Reminders = Reminders(),
) {
    fun baseTarget(date: LocalDate): Int = dailyTargetMinutes[date.dayOfWeek] ?: 0

    companion object {
        const val MAX_BREAK_PRESETS = 3
        val DEFAULT_BREAK_PRESETS = listOf(15, 30, 45)

        /** Keeps valid lengths only: positive, at most 12 h, no duplicates, at most three. */
        fun cleanBreakPresets(list: List<Int>): List<Int> =
            list.filter { it in 1..720 }.distinct().take(MAX_BREAK_PRESETS)

        val DEFAULT_TARGETS: Map<DayOfWeek, Int> = workweek(480)

        /** The same target time Monday to Friday, weekends off. */
        fun workweek(dailyMinutes: Int): Map<DayOfWeek, Int> = DayOfWeek.entries.associateWith {
            if (it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY) 0 else dailyMinutes
        }
    }
}

/** Which reminder notifications are on. */
data class Reminders(
    /** After 6 hours of work without the legal break. */
    val breakDue: Boolean = true,
    /** Shortly before the legal maximum of 10 hours of work. */
    val maxHours: Boolean = true,
    /** Still clocked in in the evening (from [STILL_CLOCKED_IN_HOUR] o'clock). */
    val stillClockedIn: Boolean = true,
) {
    val any: Boolean get() = breakDue || maxHours || stillClockedIn

    companion object {
        const val STILL_CLOCKED_IN_HOUR = 20
    }
}
