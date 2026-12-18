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

import androidx.annotation.StringRes
import de.kampi.feierabend.R
import java.time.DayOfWeek
import java.time.LocalDate

/** Kinds of absences / special days. */
enum class AbsenceType(@StringRes val label: Int, val allowsHalfDay: Boolean) {
    /** Vacation: target time is credited, uses up vacation entitlement. */
    VACATION(R.string.absence_vacation, true),

    /** Sick leave: target time is credited. */
    SICK(R.string.absence_sick, true),

    /**
     * Flex day (time off in lieu): NO time is credited. The day's target time stays
     * in place and is therefore deducted from the flextime balance.
     */
    FLEX_DAY(R.string.absence_flex_day, true),

    /** Business trip: stamped time counts; without stamps, optionally the target time. */
    BUSINESS_TRIP(R.string.absence_business_trip, false),

    /** Other paid absence (special leave, doctor, authorities, …): target time is credited. */
    OTHER(R.string.absence_other, true),
}

/** Where a working day was spent; counted per year for the tax return (Homeoffice and commuter allowance). */
enum class WorkPlace(@StringRes val label: Int) {
    OFFICE(R.string.place_office),
    HOME(R.string.place_home),
}

enum class AutoBreakMode(@StringRes val label: Int) {
    OFF(R.string.auto_break_off),
    FIXED(R.string.auto_break_fixed),
    LEGAL(R.string.auto_break_legal),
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
    /** Employers with their first working day, in any order. */
    val employers: List<Employer> = emptyList(),
    /** Flextime carry-over at tracking start (minutes, may be negative). */
    val initialBalanceMinutes: Int = 0,
    /** Warn above this flextime balance (minutes, positive); null = no limit. */
    val flexUpperLimitMinutes: Int? = null,
    /** Warn below minus this flextime balance (minutes, positive); null = no limit. */
    val flexLowerLimitMinutes: Int? = null,
    /** At the end of each month, flextime above [flexUpperLimitMinutes] is cut off, like many employers do. */
    val capAtUpperLimit: Boolean = false,
    val reminders: Reminders = Reminders(),
    /** Ask for office or home office on each working day and count them per year. */
    val trackWorkPlace: Boolean = true,
    /** Weekdays that are home office unless a day says otherwise; all others are office days. */
    val homeOfficeDays: Set<DayOfWeek> = emptySet(),
) {
    fun baseTarget(date: LocalDate): Int = dailyTargetMinutes[date.dayOfWeek] ?: 0

    /** Where [date] was spent: the day's own choice, else the default for its weekday. */
    fun placeOn(date: LocalDate, chosen: WorkPlace?): WorkPlace =
        chosen ?: if (date.dayOfWeek in homeOfficeDays) WorkPlace.HOME else WorkPlace.OFFICE

    /** The employer on [date], if any is set up. */
    fun employerOn(date: LocalDate): Employer? = employers.filter { !it.start.isAfter(date) }.maxByOrNull { it.start }

    /**
     * First day of the employer on [date], if it is on or after [trackingStart]. From that day the
     * flextime balance starts over: earlier entries belong to the old employer and
     * [initialBalanceMinutes] applies on that day. Null when that employer started before
     * tracking began. An employer that starts after [date] does not count yet.
     */
    fun employmentStartOn(date: LocalDate): LocalDate? =
        employerOn(date)?.start?.takeIf { !it.isBefore(trackingStart) }

    /** First day that counts for the balance on [date]. */
    fun countsFromOn(date: LocalDate): LocalDate = employmentStartOn(date) ?: trackingStart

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
data class Employer(val name: String, val start: LocalDate)

data class Reminders(
    /** After 6 hours of work without the legal break. */
    val breakDue: Boolean = true,
    /** Shortly before the legal maximum of 10 hours of work. */
    val maxHours: Boolean = true,
    /** Still clocked in in the evening (from [STILL_CLOCKED_IN_HOUR] o'clock). */
    val stillClockedIn: Boolean = true,
    /** Today's target is reached: time to go home. Off by default. */
    val targetReached: Boolean = false,
    /** The flextime balance reached its upper limit. Off by default. */
    val upperLimit: Boolean = false,
) {
    val any: Boolean get() = breakDue || maxHours || stillClockedIn || targetReached || upperLimit

    companion object {
        const val STILL_CLOCKED_IN_HOUR = 20
    }
}
