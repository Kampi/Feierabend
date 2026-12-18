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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.domain.Holidays
import de.kampi.feierabend.ui.AppState
import de.kampi.feierabend.ui.DateButton
import de.kampi.feierabend.ui.formatDays
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatSigned
import java.time.LocalDate

@Composable
fun AbsenceDialog(
    state: AppState,
    initialFrom: LocalDate,
    initialType: AbsenceType = AbsenceType.VACATION,
    onDismiss: () -> Unit,
    onSave: (days: List<LocalDate>, type: AbsenceType, fraction: Double, note: String) -> Unit,
) {
    var type by remember { mutableStateOf(initialType) }
    var from by remember { mutableStateOf(initialFrom) }
    var to by remember { mutableStateOf(initialFrom) }
    var half by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    val fraction = if (half && type.allowsHalfDay) 0.5 else 1.0
    val days = state.calc.workdaysBetween(from, to)
    val holidays = Holidays.forRange(from, to, state.settings.holidayOptions)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Abwesenheit eintragen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AbsenceType.entries.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = t == type, onClick = { type = t }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = t == type, onClick = { type = t })
                        Text(t.label)
                    }
                }
                DateButton("Von", from, Modifier.fillMaxWidth()) {
                    from = it
                    if (to.isBefore(it)) to = it
                }
                DateButton("Bis", to, Modifier.fillMaxWidth()) {
                    to = if (it.isBefore(from)) from else it
                }
                if (type.allowsHalfDay) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = half, onCheckedChange = { half = it })
                        Text("  Halber Tag")
                    }
                }
                OutlinedTextField(note, { note = it }, label = { Text("Notiz (optional)") }, singleLine = true)

                // Preview
                Text("${formatDays(days.size.toDouble())} Arbeitstag(e) im Zeitraum", fontWeight = FontWeight.Bold)
                when (type) {
                    AbsenceType.FLEX_DAY -> {
                        // Correct preset: exactly the target time of the affected days
                        val deduction = days.sumOf { state.calc.flexDayDeduction(it, fraction) }
                        Text("Geht vom Gleitzeitkonto ab: ${formatSigned(deduction)} h")
                        days.take(7).forEach { d ->
                            Text(
                                "  ${d.dayOfMonth}.${d.monthValue}.: ${formatHm(-state.calc.flexDayDeduction(d, fraction))} h",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (days.size > 7) Text("  …", style = MaterialTheme.typography.bodySmall)
                    }
                    AbsenceType.VACATION -> {
                        val used = days.sumOf { fraction * (1.0 - (holidays[it]?.fraction ?: 0.0)) }
                        val account = state.calc.vacationAccount(from.year, state.data.absences, state.today)
                        Text("Kostet ${formatDays(used)} Urlaubstag(e) · für ${from.year} hast du gerade noch ${formatDays(account.remaining)} übrig")
                    }
                    AbsenceType.BUSINESS_TRIP ->
                        Text(
                            if (state.settings.businessTripCreditsTarget) "Gestempelte Zeit zählt. Stempelst du nicht, bekommst du die Sollzeit gutgeschrieben."
                            else "Es zählt nur, was du stempelst.",
                        )
                    else -> {
                        val credit = days.sumOf { state.settings.baseTarget(it) * (1.0 - (holidays[it]?.fraction ?: 0.0)) * fraction }
                        Text("${formatHm(credit.toInt())} h werden gutgeschrieben, dein Konto bleibt gleich")
                    }
                }
                Text(
                    "Was an diesen Tagen schon eingetragen ist, wird überschrieben.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(days, type, fraction, note.trim()) }, enabled = days.isNotEmpty()) {
                Text("Speichern")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
