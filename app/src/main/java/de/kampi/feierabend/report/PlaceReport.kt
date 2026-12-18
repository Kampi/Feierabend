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

package de.kampi.feierabend.report

import de.kampi.feierabend.R
import de.kampi.feierabend.Texts
import de.kampi.feierabend.domain.PlaceDay
import de.kampi.feierabend.domain.WorkPlace
import de.kampi.feierabend.ui.formatDate
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.weekdayLong

/**
 * Every working day of a year with its work place, for the tax return: one line per day,
 * then the number of office and home office days. [worked] gives the minutes worked per day.
 */
class PlaceReport(
    private val days: List<PlaceDay>,
    private val worked: (PlaceDay) -> Int,
    private val texts: Texts,
) {
    /** Semicolon-separated with a BOM, like [MonthReport.csv]. */
    fun csv(): String = buildString {
        append('\uFEFF')
        appendLine(listOf(R.string.csv_date, R.string.csv_weekday, R.string.place_title, R.string.csv_worked).joinToString(";") { texts.get(it) })
        days.forEach { d ->
            appendLine(listOf(formatDate(d.date), weekdayLong(d.date), texts.get(d.place.label), formatHm(worked(d))).joinToString(";"))
        }
        appendLine()
        WorkPlace.entries.forEach { p -> appendLine("${texts.get(p.label)};${days.count { it.place == p }}") }
    }
}
