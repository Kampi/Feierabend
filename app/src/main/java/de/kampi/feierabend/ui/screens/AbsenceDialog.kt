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

import androidx.compose.ui.res.stringResource
import de.kampi.feierabend.R
import androidx.compose.ui.res.pluralStringResource
import de.kampi.feierabend.ui.formatShortDate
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
    onSave: (days: Map<LocalDate, Double>, type: AbsenceType, note: String) -> Unit,
) {
    var type by remember { mutableStateOf(initialType) }
    var from by remember { mutableStateOf(initialFrom) }
    var to by remember { mutableStateOf(initialFrom) }
    var half by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    val days = state.calc.workdaysBetween(from, to)
    val holidays = Holidays.forRange(from, to, state.settings.holidayOptions)
    // Christmas Eve / New Year's Eve are already half off: an absence there always covers the
    // remaining half, so "half day" only applies to normal workdays
    val halfHolidays = days.filter { (holidays[it]?.fraction ?: 0.0) > 0.0 }
    val onlyHalfHolidays = days.isNotEmpty() && halfHolidays.size == days.size
    val fraction = if (half && type.allowsHalfDay && !onlyHalfHolidays) 0.5 else 1.0
    fun fractionOn(d: LocalDate) = if (d in halfHolidays) 1.0 else fraction
    val fractions = days.associateWith(::fractionOn)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.absence_add)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AbsenceType.entries.forEach { t ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = t == type, onClick = { type = t }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = t == type, onClick = { type = t })
                        Text(stringResource(t.label))
                    }
                }
                DateButton(stringResource(R.string.from), from, Modifier.fillMaxWidth()) {
                    from = it
                    if (to.isBefore(it)) to = it
                }
                DateButton(stringResource(R.string.to), to, Modifier.fillMaxWidth()) {
                    to = if (it.isBefore(from)) from else it
                }
                if (type.allowsHalfDay && !onlyHalfHolidays) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = half, onCheckedChange = { half = it })
                        Text("  " + stringResource(R.string.half_day))
                    }
                }
                if (halfHolidays.isNotEmpty()) {
                    val names = halfHolidays.map { d -> holidays[d]?.let { stringResource(it.name) } + " " + formatShortDate(d) }
                    Text(
                        pluralStringResource(R.plurals.absence_half_holiday_hint, names.size, names.joinToString(", ")),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.note_optional)) }, singleLine = true)

                // Preview
                Text(pluralStringResource(R.plurals.absence_workdays_in_range, days.size, days.size), fontWeight = FontWeight.Bold)
                when (type) {
                    AbsenceType.FLEX_DAY -> {
                        // Correct preset: exactly the target time of the affected days
                        val deduction = days.sumOf { state.calc.flexDayDeduction(it, fractionOn(it)) }
                        Text(stringResource(R.string.absence_flex_deduction, formatSigned(deduction)))
                        days.take(7).forEach { d ->
                            Text(
                                "  ${formatShortDate(d)}: ${formatHm(-state.calc.flexDayDeduction(d, fractionOn(d)))} h",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (days.size > 7) Text("  …", style = MaterialTheme.typography.bodySmall)
                    }
                    AbsenceType.VACATION -> {
                        val used = days.sumOf { fractionOn(it) * (1.0 - (holidays[it]?.fraction ?: 0.0)) }
                        val account = state.calc.vacationAccount(from.year, state.data.absences, state.today)
                        Text(stringResource(R.string.absence_vacation_cost, formatDays(used), from.year, formatDays(account.remaining)))
                    }
                    AbsenceType.BUSINESS_TRIP ->
                        Text(
                            stringResource(
                                if (state.settings.businessTripCreditsTarget) R.string.absence_trip_credits_target else R.string.absence_trip_stamped_only,
                            ),
                        )
                    else -> {
                        val credit = days.sumOf { state.settings.baseTarget(it) * (1.0 - (holidays[it]?.fraction ?: 0.0)) * fractionOn(it) }
                        Text(stringResource(R.string.absence_credit, formatHm(credit.toInt())))
                    }
                }
                Text(
                    stringResource(R.string.absence_overwrites),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(fractions, type, note.trim()) }, enabled = days.isNotEmpty()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
