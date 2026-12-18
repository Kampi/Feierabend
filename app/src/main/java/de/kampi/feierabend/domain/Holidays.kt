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
import java.time.Month
import java.time.temporal.TemporalAdjusters

/** The 16 German federal states (codes per ISO 3166-2:DE). */
enum class FederalState(@StringRes val displayName: Int) {
    BW(R.string.state_bw),
    BY(R.string.state_by),
    BE(R.string.state_be),
    BB(R.string.state_bb),
    HB(R.string.state_hb),
    HH(R.string.state_hh),
    HE(R.string.state_he),
    MV(R.string.state_mv),
    NI(R.string.state_ni),
    NW(R.string.state_nw),
    RP(R.string.state_rp),
    SL(R.string.state_sl),
    SN(R.string.state_sn),
    ST(R.string.state_st),
    SH(R.string.state_sh),
    TH(R.string.state_th),
}

/**
 * A public holiday. [fraction] is 1.0 for a full holiday and 0.5 for half days
 * (Christmas Eve / New Year's Eve, if enabled in the settings).
 */
data class Holiday(val date: LocalDate, @StringRes val name: Int, val fraction: Double = 1.0)

data class HolidayOptions(
    val state: FederalState,
    /** Christmas Eve as a half day off. */
    val halfDayChristmasEve: Boolean = true,
    /** New Year's Eve as a half day off. */
    val halfDayNewYearsEve: Boolean = true,
    /** Assumption Day in Bavaria (only in municipalities with a predominantly Catholic population). */
    val assumptionBavaria: Boolean = false,
    /** Corpus Christi in Saxony/Thuringia (only in some municipalities). */
    val corpusChristiRegional: Boolean = false,
    /** Augsburg Peace Festival (city of Augsburg only). */
    val augsburgPeaceFestival: Boolean = false,
)

object Holidays {

    /** Easter Sunday via the anonymous Gregorian algorithm (Meeus/Jones/Butcher). */
    fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    /** Repentance Day (Buß- und Bettag): the Wednesday before November 23. */
    fun repentanceDay(year: Int): LocalDate =
        LocalDate.of(year, Month.NOVEMBER, 22).with(TemporalAdjusters.previousOrSame(DayOfWeek.WEDNESDAY))

    fun forYear(year: Int, options: HolidayOptions): List<Holiday> {
        val s = options.state
        val easter = easterSunday(year)
        val list = mutableListOf<Holiday>()
        fun add(date: LocalDate, @StringRes name: Int, fraction: Double = 1.0) = list.add(Holiday(date, name, fraction))

        // Nationwide
        add(LocalDate.of(year, 1, 1), R.string.holiday_new_year)
        add(easter.minusDays(2), R.string.holiday_good_friday)
        add(easter.plusDays(1), R.string.holiday_easter_monday)
        add(LocalDate.of(year, 5, 1), R.string.holiday_labour_day)
        add(easter.plusDays(39), R.string.holiday_ascension)
        add(easter.plusDays(50), R.string.holiday_whit_monday)
        add(LocalDate.of(year, 10, 3), R.string.holiday_unity_day)
        add(LocalDate.of(year, 12, 25), R.string.holiday_christmas_day)
        add(LocalDate.of(year, 12, 26), R.string.holiday_boxing_day)

        // State-specific
        if (s in setOf(FederalState.BW, FederalState.BY, FederalState.ST)) {
            add(LocalDate.of(year, 1, 6), R.string.holiday_epiphany)
        }
        if (s == FederalState.BE && year >= 2019) add(LocalDate.of(year, 3, 8), R.string.holiday_womens_day)
        if (s == FederalState.MV && year >= 2023) add(LocalDate.of(year, 3, 8), R.string.holiday_womens_day)
        if (s == FederalState.BE && (year == 2020 || year == 2025)) {
            add(LocalDate.of(year, 5, 8), R.string.holiday_liberation_day)
        }
        if (s == FederalState.BB) {
            add(easter, R.string.holiday_easter_sunday)
            add(easter.plusDays(49), R.string.holiday_whit_sunday)
        }
        val corpusChristi = setOf(FederalState.BW, FederalState.BY, FederalState.HE, FederalState.NW, FederalState.RP, FederalState.SL)
        if (s in corpusChristi || (options.corpusChristiRegional && s in setOf(FederalState.SN, FederalState.TH))) {
            add(easter.plusDays(60), R.string.holiday_corpus_christi)
        }
        if (s == FederalState.BY && options.augsburgPeaceFestival) add(LocalDate.of(year, 8, 8), R.string.holiday_augsburg_peace)
        if (s == FederalState.SL || (s == FederalState.BY && options.assumptionBavaria)) {
            add(LocalDate.of(year, 8, 15), R.string.holiday_assumption)
        }
        if (s == FederalState.TH && year >= 2019) add(LocalDate.of(year, 9, 20), R.string.holiday_childrens_day)

        val reformationAlways = setOf(FederalState.BB, FederalState.MV, FederalState.SN, FederalState.ST, FederalState.TH)
        val reformationSince2018 = setOf(FederalState.HB, FederalState.HH, FederalState.NI, FederalState.SH)
        if (s in reformationAlways || (s in reformationSince2018 && year >= 2018) || year == 2017) {
            add(LocalDate.of(year, 10, 31), R.string.holiday_reformation_day)
        }
        if (s in setOf(FederalState.BW, FederalState.BY, FederalState.NW, FederalState.RP, FederalState.SL)) {
            add(LocalDate.of(year, 11, 1), R.string.holiday_all_saints)
        }
        if (s == FederalState.SN) add(repentanceDay(year), R.string.holiday_repentance_day)

        if (options.halfDayChristmasEve) add(LocalDate.of(year, 12, 24), R.string.holiday_christmas_eve, 0.5)
        if (options.halfDayNewYearsEve) add(LocalDate.of(year, 12, 31), R.string.holiday_new_years_eve, 0.5)

        return list.sortedBy { it.date }
    }

    /** Returns a map date → holiday for every year in the range (inclusive). */
    fun forRange(from: LocalDate, to: LocalDate, options: HolidayOptions): Map<LocalDate, Holiday> =
        (from.year..to.year).flatMap { forYear(it, options) }
            .filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
            .associateBy { it.date }
}
