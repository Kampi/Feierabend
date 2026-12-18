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
import java.time.Month
import java.time.temporal.TemporalAdjusters

/** The 16 German federal states (codes per ISO 3166-2:DE). */
enum class FederalState(val displayName: String) {
    BW("Baden-Württemberg"),
    BY("Bayern"),
    BE("Berlin"),
    BB("Brandenburg"),
    HB("Bremen"),
    HH("Hamburg"),
    HE("Hessen"),
    MV("Mecklenburg-Vorpommern"),
    NI("Niedersachsen"),
    NW("Nordrhein-Westfalen"),
    RP("Rheinland-Pfalz"),
    SL("Saarland"),
    SN("Sachsen"),
    ST("Sachsen-Anhalt"),
    SH("Schleswig-Holstein"),
    TH("Thüringen"),
}

/**
 * A public holiday. [fraction] is 1.0 for a full holiday and 0.5 for half days
 * (Christmas Eve / New Year's Eve, if enabled in the settings).
 */
data class Holiday(val date: LocalDate, val name: String, val fraction: Double = 1.0)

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
        fun add(date: LocalDate, name: String, fraction: Double = 1.0) = list.add(Holiday(date, name, fraction))

        // Nationwide
        add(LocalDate.of(year, 1, 1), "Neujahr")
        add(easter.minusDays(2), "Karfreitag")
        add(easter.plusDays(1), "Ostermontag")
        add(LocalDate.of(year, 5, 1), "Tag der Arbeit")
        add(easter.plusDays(39), "Christi Himmelfahrt")
        add(easter.plusDays(50), "Pfingstmontag")
        add(LocalDate.of(year, 10, 3), "Tag der Deutschen Einheit")
        add(LocalDate.of(year, 12, 25), "1. Weihnachtstag")
        add(LocalDate.of(year, 12, 26), "2. Weihnachtstag")

        // State-specific
        if (s in setOf(FederalState.BW, FederalState.BY, FederalState.ST)) {
            add(LocalDate.of(year, 1, 6), "Heilige Drei Könige")
        }
        if (s == FederalState.BE && year >= 2019) add(LocalDate.of(year, 3, 8), "Internationaler Frauentag")
        if (s == FederalState.MV && year >= 2023) add(LocalDate.of(year, 3, 8), "Internationaler Frauentag")
        if (s == FederalState.BE && (year == 2020 || year == 2025)) {
            add(LocalDate.of(year, 5, 8), "Tag der Befreiung")
        }
        if (s == FederalState.BB) {
            add(easter, "Ostersonntag")
            add(easter.plusDays(49), "Pfingstsonntag")
        }
        val corpusChristi = setOf(FederalState.BW, FederalState.BY, FederalState.HE, FederalState.NW, FederalState.RP, FederalState.SL)
        if (s in corpusChristi || (options.corpusChristiRegional && s in setOf(FederalState.SN, FederalState.TH))) {
            add(easter.plusDays(60), "Fronleichnam")
        }
        if (s == FederalState.BY && options.augsburgPeaceFestival) add(LocalDate.of(year, 8, 8), "Augsburger Friedensfest")
        if (s == FederalState.SL || (s == FederalState.BY && options.assumptionBavaria)) {
            add(LocalDate.of(year, 8, 15), "Mariä Himmelfahrt")
        }
        if (s == FederalState.TH && year >= 2019) add(LocalDate.of(year, 9, 20), "Weltkindertag")

        val reformationAlways = setOf(FederalState.BB, FederalState.MV, FederalState.SN, FederalState.ST, FederalState.TH)
        val reformationSince2018 = setOf(FederalState.HB, FederalState.HH, FederalState.NI, FederalState.SH)
        if (s in reformationAlways || (s in reformationSince2018 && year >= 2018) || year == 2017) {
            add(LocalDate.of(year, 10, 31), "Reformationstag")
        }
        if (s in setOf(FederalState.BW, FederalState.BY, FederalState.NW, FederalState.RP, FederalState.SL)) {
            add(LocalDate.of(year, 11, 1), "Allerheiligen")
        }
        if (s == FederalState.SN) add(repentanceDay(year), "Buß- und Bettag")

        if (options.halfDayChristmasEve) add(LocalDate.of(year, 12, 24), "Heiligabend (halber Tag)", 0.5)
        if (options.halfDayNewYearsEve) add(LocalDate.of(year, 12, 31), "Silvester (halber Tag)", 0.5)

        return list.sortedBy { it.date }
    }

    /** Returns a map date → holiday for every year in the range (inclusive). */
    fun forRange(from: LocalDate, to: LocalDate, options: HolidayOptions): Map<LocalDate, Holiday> =
        (from.year..to.year).flatMap { forYear(it, options) }
            .filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
            .associateBy { it.date }
}
