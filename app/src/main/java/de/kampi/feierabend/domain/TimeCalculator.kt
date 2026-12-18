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

import java.time.Instant
import java.time.YearMonth
import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.data.BreakInterval
import de.kampi.feierabend.data.WorkInterval
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class DaySummary(
    val date: LocalDate,
    /** Target time from the weekly schedule, before holidays. */
    val baseTargetMinutes: Int,
    /** Effective target time (holidays applied). */
    val targetMinutes: Int,
    val grossMinutes: Int,
    val stampedBreakMinutes: Int,
    val effectiveBreakMinutes: Int,
    val netWorkMinutes: Int,
    /** Credit from absences (vacation, sick, other, possibly business trip). */
    val absenceCreditMinutes: Int,
    /** Target time a flex day takes off the balance (positive; already part of [balanceMinutes]). */
    val flexDayMinutes: Int,
    val holiday: Holiday?,
    val absences: List<Absence>,
    val vacationDaysUsed: Double,
    val workIntervals: List<WorkInterval>,
    val breakIntervals: List<BreakInterval>,
    /** True if an interval on a past day was never closed. */
    val hasOpenPastInterval: Boolean,
) {
    val creditedMinutes: Int get() = netWorkMinutes + absenceCreditMinutes
    val balanceMinutes: Int get() = creditedMinutes - targetMinutes
    val isWorkday: Boolean get() = targetMinutes > 0
}

data class VacationAccount(
    val year: Int,
    val entitlement: Double,
    val carryOver: Double,
    /** Taken up to and including today. */
    val taken: Double,
    /** Planned (after today). */
    val planned: Double,
) {
    val total: Double get() = entitlement + carryOver
    val remaining: Double get() = total - taken - planned
}

/**
 * Pure calculation logic without Android dependencies.
 *
 * Rules per day:
 *  - Target = the weekday's target from the weekly schedule; holiday → 0, half holiday → half.
 *  - Net work = gross − max(stamped break, automatic break).
 *  - Vacation / sick / other: credit = target × fraction (balance-neutral).
 *  - Flex day: NO credit. The balance drops by exactly this day's target time
 *    (× fraction for a half flex day). This keeps the preset correct for part time,
 *    different targets per weekday and half holidays.
 *  - Business trip: stamped time counts; without stamps, optionally the target time.
 */
class TimeCalculator(
    private val settings: WorkSettings,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {

    fun summarize(
        from: LocalDate,
        to: LocalDate,
        work: List<WorkInterval>,
        breaks: List<BreakInterval>,
        absences: List<Absence>,
        now: Long = System.currentTimeMillis(),
    ): List<DaySummary> {
        if (to.isBefore(from)) return emptyList()
        val holidays = Holidays.forRange(from, to, settings.holidayOptions)
        val workByDay = work.groupBy { it.date }
        val breaksByDay = breaks.groupBy { it.date }
        val absByDay = absences.groupBy { it.date }
        val result = ArrayList<DaySummary>()
        var d = from
        while (!d.isAfter(to)) {
            val key = d.toEpochDay()
            result += summarizeDay(
                d, holidays[d],
                workByDay[key].orEmpty(), breaksByDay[key].orEmpty(), absByDay[key].orEmpty(), now,
            )
            d = d.plusDays(1)
        }
        return result
    }

    fun summarizeDay(
        date: LocalDate,
        holiday: Holiday?,
        work: List<WorkInterval>,
        breaks: List<BreakInterval>,
        absences: List<Absence>,
        now: Long = System.currentTimeMillis(),
    ): DaySummary {
        val base = settings.baseTarget(date)
        val holidayFraction = holiday?.fraction ?: 0.0
        // Days before tracking start count only once something is booked on them. Days of an
        // earlier employer keep their target: only the balance run starts over (see balanceRun).
        val tracked = !date.isBefore(settings.trackingStart) || work.isNotEmpty() || absences.isNotEmpty()
        val target = if (tracked) (base * (1.0 - holidayFraction)).roundToInt() else 0

        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val cap = min(now, dayEnd)
        var openPast = false

        // Resolve work intervals (open intervals run until now or the end of the day)
        val workRanges = work.mapNotNull { w ->
            val end = w.end ?: run {
                if (now > dayEnd) openPast = true
                cap
            }
            if (end > w.start) w.start to end else null
        }
        val grossMs = workRanges.sumOf { it.second - it.first }

        // Breaks: only the part inside work intervals; cut off anything in the future
        val breakMs = breaks.sumOf { b ->
            val bEnd = min(b.end ?: now, now)
            workRanges.sumOf { (ws, we) -> max(0L, min(we, bEnd) - max(ws, b.start)) }
        }
        if (breaks.any { it.end == null } && now > dayEnd) openPast = true

        val gross = (grossMs / 60_000L).toInt()
        val stampedBreak = (breakMs / 60_000L).toInt()
        val autoBreak = autoBreakFor(gross)
        val effectiveBreak = min(gross, max(stampedBreak, autoBreak))
        val net = max(0, gross - effectiveBreak)

        // Absences (sum of fractions capped at 1.0)
        var remainingFraction = 1.0
        var credit = 0.0
        var vacationUsed = 0.0
        var flexDay = 0.0
        for (a in absences.sortedBy { it.id }) {
            val f = min(a.fraction, remainingFraction)
            if (f <= 0.0) break
            remainingFraction -= f
            when (a.type) {
                AbsenceType.VACATION -> {
                    credit += target * f
                    if (base > 0) vacationUsed += f * (1.0 - holidayFraction)
                }
                AbsenceType.SICK, AbsenceType.OTHER -> credit += target * f
                AbsenceType.FLEX_DAY -> flexDay += target * f // no credit: the target time stays and is deducted
                AbsenceType.BUSINESS_TRIP ->
                    if (gross == 0 && settings.businessTripCreditsTarget) credit += target * f
            }
        }

        return DaySummary(
            date = date,
            baseTargetMinutes = base,
            targetMinutes = target,
            grossMinutes = gross,
            stampedBreakMinutes = stampedBreak,
            effectiveBreakMinutes = effectiveBreak,
            netWorkMinutes = net,
            absenceCreditMinutes = credit.roundToInt(),
            flexDayMinutes = flexDay.roundToInt(),
            holiday = holiday,
            absences = absences,
            vacationDaysUsed = vacationUsed,
            workIntervals = work.sortedBy { it.start },
            breakIntervals = breaks.sortedBy { it.start },
            hasOpenPastInterval = openPast,
        )
    }

    /** Automatic break in minutes for a given gross working time. */
    fun autoBreakFor(grossMinutes: Int): Int = when (settings.autoBreakMode) {
        AutoBreakMode.OFF -> 0
        AutoBreakMode.FIXED ->
            if (grossMinutes >= settings.autoBreakThresholdMinutes) settings.autoBreakMinutes else 0
        AutoBreakMode.LEGAL -> {
            // ArbZG §4: >6 h work → 30 min, >9 h work → 45 min.
            // Ramped so that net time never drops below the threshold.
            var r = 0
            if (grossMinutes > 360) r = min(30, grossMinutes - 360)
            if (grossMinutes > 570) r = 30 + min(15, grossMinutes - 570)
            r
        }
    }

    /**
     * Balance impact of a flex day on [date] in minutes (negative).
     * Used as the correct preset shown in the UI.
     */
    fun flexDayDeduction(date: LocalDate, fraction: Double): Int {
        val holiday = Holidays.forRange(date, date, settings.holidayOptions)[date]
        val target = settings.baseTarget(date) * (1.0 - (holiday?.fraction ?: 0.0))
        return -(target * fraction).roundToInt()
    }

    /**
     * Flextime balance up to and including [until], with the initial carry-over. Starts at the
     * tracking start, or earlier if something is booked before it (see [summarizeDay]).
     */
    fun balance(
        until: LocalDate,
        work: List<WorkInterval>,
        breaks: List<BreakInterval>,
        absences: List<Absence>,
        now: Long = System.currentTimeMillis(),
    ): Int {
        return balanceRun(until, work, breaks, absences, now).first
    }

    /** Minutes cut off at the end of [month] because the balance was above the upper limit. */
    fun cappedMinutes(
        month: YearMonth,
        work: List<WorkInterval>,
        breaks: List<BreakInterval>,
        absences: List<Absence>,
        now: Long = System.currentTimeMillis(),
    ): Int = balanceRun(month.atEndOfMonth(), work, breaks, absences, now).second[month] ?: 0

    /** Balance at the end of [until] and the minutes capped per month on the way there. */
    private fun balanceRun(
        until: LocalDate,
        work: List<WorkInterval>,
        breaks: List<BreakInterval>,
        absences: List<Absence>,
        now: Long,
    ): Pair<Int, Map<YearMonth, Int>> {
        val from = settings.employmentStartOn(until) ?: run {
            val earliest = listOfNotNull(work.minOfOrNull { it.date }, absences.minOfOrNull { it.date }).minOrNull()
            earliest?.let { minOf(LocalDate.ofEpochDay(it), settings.trackingStart) } ?: settings.trackingStart
        }
        val days = summarize(from, until, work, breaks, absences, now)
        val limit = settings.flexUpperLimitMinutes?.takeIf { settings.capAtUpperLimit }
        if (limit == null) return (settings.initialBalanceMinutes + days.sumOf { it.balanceMinutes }) to emptyMap()

        // Cap at the end of every month that is over, like the employer's time system does
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val capped = HashMap<YearMonth, Int>()
        var balance = settings.initialBalanceMinutes
        for (d in days) {
            balance += d.balanceMinutes
            val monthEnd = d.date.lengthOfMonth() == d.date.dayOfMonth
            if (monthEnd && d.date.isBefore(today) && balance > limit) {
                capped[YearMonth.from(d.date)] = balance - limit
                balance = limit
            }
        }
        return balance to capped
    }

    fun vacationAccount(
        year: Int,
        absences: List<Absence>,
        today: LocalDate = LocalDate.now(zone),
    ): VacationAccount {
        // The employer at the end of the year decides: with a new one, its first year is pro rata
        // and earlier years no longer count, even if tracking started later
        val start = settings.employerOn(LocalDate.of(year, 12, 31))?.start
        val startYear = maxOf(settings.trackingStart.year, start?.year ?: Int.MIN_VALUE)
        if (year < startYear) {
            val (taken, planned) = vacationUsage(year, absences, today, null)
            return VacationAccount(year, 0.0, 0.0, taken, planned)
        }
        var carry = settings.vacationCarryOverDays
        var y = startYear
        while (true) {
            val (taken, planned) = vacationUsage(y, absences, today, start)
            val account = VacationAccount(
                year = y,
                entitlement = entitlement(y, start),
                carryOver = if (y == startYear || settings.autoCarryOverVacation) carry else 0.0,
                taken = taken,
                planned = planned,
            )
            if (y >= year) return account
            carry = if (settings.autoCarryOverVacation) max(0.0, account.remaining) else 0.0
            y++
        }
    }

    /**
     * Vacation entitlement of [year]. With a new employer, the first year counts only the full
     * months from the start (German BUrlG §5): starting on 1 September gives 4/12.
     */
    private fun entitlement(year: Int, start: LocalDate?): Double {
        if (start == null || year != start.year) return settings.vacationDaysPerYear
        val firstFullMonth = if (start.dayOfMonth == 1) start.monthValue else start.monthValue + 1
        val months = (13 - firstFullMonth).coerceIn(0, 12)
        return Math.round(settings.vacationDaysPerYear * months / 12.0 * 100) / 100.0
    }

    private fun vacationUsage(year: Int, absences: List<Absence>, today: LocalDate, employedFrom: LocalDate?): Pair<Double, Double> {
        val from = LocalDate.of(year, 1, 1)
        val to = LocalDate.of(year, 12, 31)
        val holidays = Holidays.forRange(from, to, settings.holidayOptions)
        var taken = 0.0
        var planned = 0.0
        absences.filter { it.type == AbsenceType.VACATION }
            .forEach { a ->
                val d = LocalDate.ofEpochDay(a.date)
                if (d.year != year || settings.baseTarget(d) == 0) return@forEach
                if (employedFrom != null && d.isBefore(employedFrom)) return@forEach
                val used = a.fraction * (1.0 - (holidays[d]?.fraction ?: 0.0))
                if (d.isAfter(today)) planned += used else taken += used
            }
        return taken to planned
    }

    /**
     * Workdays in the range where an absence makes sense (target > 0, not a full
     * holiday). Used when creating absences for a date range.
     */
    fun workdaysBetween(from: LocalDate, to: LocalDate): List<LocalDate> {
        val holidays = Holidays.forRange(from, to, settings.holidayOptions)
        return generateSequence(from) { it.plusDays(1) }
            .takeWhile { !it.isAfter(to) }
            .filter { settings.baseTarget(it) > 0 && (holidays[it]?.fraction ?: 0.0) < 1.0 }
            .toList()
    }
}
