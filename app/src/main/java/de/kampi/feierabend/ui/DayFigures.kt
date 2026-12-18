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

import androidx.compose.ui.res.stringResource
import de.kampi.feierabend.R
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
    if (from != null) LabelValue(stringResource(R.string.clock_in), formatTime(from))
    if (to != null) LabelValue(stringResource(R.string.clock_out), formatTime(to))
    if (showTarget) LabelValue(stringResource(R.string.target_time), formatHm(d.targetMinutes))
    LabelValue(stringResource(R.string.present), formatHm(d.grossMinutes))
    LabelValue(stringResource(R.string.break_label), breakText(d))
    LabelValue(stringResource(R.string.worked), formatHm(d.netWorkMinutes))
    if (d.flexDayMinutes > 0) LabelBalance(stringResource(R.string.absence_flex_day), -d.flexDayMinutes)
    if (d.absenceCreditMinutes > 0) LabelValue(stringResource(R.string.credited), formatHm(d.absenceCreditMinutes))
    HorizontalDivider()
    LabelBalance(balanceLabel, d.balanceMinutes)
    if (balance != null) LabelBalance(stringResource(R.string.flex_balance), balance, bold = true)
}

/** Stamped break, plus what the automatic break adds on top, e.g. "0:15 + 0:15 autom.". */
@Composable
fun breakText(d: DaySummary): String {
    val auto = d.effectiveBreakMinutes - d.stampedBreakMinutes
    return when {
        auto <= 0 -> formatHm(d.stampedBreakMinutes)
        d.stampedBreakMinutes == 0 -> stringResource(R.string.break_auto_only, formatHm(auto))
        else -> stringResource(R.string.break_stamped_plus_auto, formatHm(d.stampedBreakMinutes), formatHm(auto))
    }
}
