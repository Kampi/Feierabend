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

package de.kampi.feierabend.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import de.kampi.feierabend.ui.AppState
import de.kampi.feierabend.ui.DayFigures

/**
 * Shown when pressing "Gehen": lets the user add a break, then sums up the day as it will be
 * booked. Nothing is stored until the user confirms.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClockOutDialog(s: AppState, at: Long, onDismiss: () -> Unit, onConfirm: (extraBreakMinutes: Int) -> Unit) {
    var extra by remember(at) { mutableIntStateOf(0) }
    val p = s.clockOutPreview(at, extra) ?: return

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Feierabend!") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.settings.breakPresets.isNotEmpty()) {
                    Text("Wie lange hattest du Pause?", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = extra == 0, onClick = { extra = 0 }, label = { Text("Keine") })
                        s.settings.breakPresets.forEach { m ->
                            // A break longer than the time present cannot be booked
                            val fits = s.clockOutPreview(at, m)?.extraMinutes == m
                            FilterChip(selected = extra == m, onClick = { extra = m }, enabled = fits, label = { Text("$m min") })
                        }
                    }
                    HorizontalDivider()
                }
                DayFigures(p.day, balanceLabel = "Saldo heute", from = p.start, to = p.end, balance = p.balance)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(extra) }) { Text("Ausstempeln") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Doch nicht") } },
    )
}
