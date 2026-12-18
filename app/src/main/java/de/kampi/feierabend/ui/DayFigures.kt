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

import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import de.kampi.feierabend.domain.DaySummary

/**
 * The figures of one day in the same order and wording everywhere (today card, clock-out
 * dialog, day view). [from]/[to] add the clock-in and clock-out time, [showTarget] the target
 * time, [balance] the flextime balance after the day.
 */
@Composable
fun DayFigures(
    d: DaySummary,
    balanceLabel: String,
    from: Long? = null,
    to: Long? = null,
    showTarget: Boolean = false,
    balance: Int? = null,
) {
    if (from != null) LabelValue("Kommen", formatTime(from))
    if (to != null) LabelValue("Gehen", formatTime(to))
    if (showTarget) LabelValue("Sollzeit", formatHm(d.targetMinutes))
    LabelValue("Anwesend", formatHm(d.grossMinutes))
    LabelValue("Pause", breakText(d))
    LabelValue("Gearbeitet", formatHm(d.netWorkMinutes))
    if (d.flexDayMinutes > 0) LabelBalance("Gleittag", -d.flexDayMinutes)
    if (d.absenceCreditMinutes > 0) LabelValue("Gutgeschrieben", formatHm(d.absenceCreditMinutes))
    HorizontalDivider()
    LabelBalance(balanceLabel, d.balanceMinutes)
    if (balance != null) LabelBalance("Gleitzeitkonto", balance, bold = true)
}

/** Stamped break, plus what the automatic break adds on top, e.g. "0:15 + 0:15 autom.". */
fun breakText(d: DaySummary): String {
    val auto = d.effectiveBreakMinutes - d.stampedBreakMinutes
    return when {
        auto <= 0 -> formatHm(d.stampedBreakMinutes)
        d.stampedBreakMinutes == 0 -> "${formatHm(auto)} (autom.)"
        else -> "${formatHm(d.stampedBreakMinutes)} + ${formatHm(auto)} autom."
    }
}
