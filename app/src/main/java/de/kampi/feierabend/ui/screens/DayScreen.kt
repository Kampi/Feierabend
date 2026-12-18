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

import de.kampi.feierabend.ui.PlacePicker
import androidx.compose.ui.res.stringResource
import de.kampi.feierabend.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kampi.feierabend.data.BreakInterval
import de.kampi.feierabend.data.WorkInterval
import de.kampi.feierabend.ui.AppViewModel
import de.kampi.feierabend.ui.AppState
import de.kampi.feierabend.ui.TimeActions
import de.kampi.feierabend.ui.DayFigures
import de.kampi.feierabend.ui.SectionCard
import de.kampi.feierabend.ui.TimePickerDialog
import de.kampi.feierabend.ui.formatDate
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatTime
import de.kampi.feierabend.ui.localTimeOf
import de.kampi.feierabend.ui.millisAt
import de.kampi.feierabend.ui.weekdayShort
import java.time.LocalDate
import java.time.LocalTime

/** Edit state for an interval (work or break). */
private data class IntervalEdit(val isBreak: Boolean, val id: Long, val start: Long?, val end: Long?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayScreen(vm: AppViewModel, date: LocalDate, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    DayContent(state, vm, date, onBack)
}

/** Content of the screen without the view model, so previews can show it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayContent(state: AppState?, vm: TimeActions, date: LocalDate, onBack: () -> Unit) {
    var edit by remember { mutableStateOf<IntervalEdit?>(null) }
    var absenceDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("${weekdayShort(date)}, ${formatDate(date)}") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        val s = state ?: run {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        val day = s.day(date)

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard(stringResource(R.string.day_overview)) {
                day.holiday?.let { Text(stringResource(R.string.day_holiday, stringResource(it.name))) }
                DayFigures(day, balanceLabel = stringResource(R.string.balance), showTarget = true)
                if (s.settings.trackWorkPlace && day.workIntervals.isNotEmpty()) {
                    PlacePicker(s.settings.placeOn(date, s.data.placeByDay[date.toEpochDay()])) { vm.setPlace(date, it) }
                }
            }

            SectionCard(stringResource(R.string.day_work_times)) {
                if (day.workIntervals.isEmpty()) Text(stringResource(R.string.day_nothing_stamped), color = MaterialTheme.colorScheme.onSurfaceVariant)
                day.workIntervals.forEach { w ->
                    IntervalRow(
                        text = "${formatTime(w.start)} – ${w.end?.let(::formatTime) ?: stringResource(R.string.open_end)}",
                        onEdit = { edit = IntervalEdit(false, w.id, w.start, w.end) },
                        onDelete = { vm.deleteWork(w) },
                    )
                }
                OutlinedButton(onClick = { edit = IntervalEdit(false, 0, null, null) }) {
                    Icon(Icons.Filled.Add, null); Text(" " + stringResource(R.string.day_add_work))
                }
            }

            SectionCard(stringResource(R.string.day_breaks)) {
                if (day.breakIntervals.isEmpty()) Text(stringResource(R.string.day_no_break), color = MaterialTheme.colorScheme.onSurfaceVariant)
                day.breakIntervals.forEach { b ->
                    IntervalRow(
                        text = "${formatTime(b.start)} – ${b.end?.let(::formatTime) ?: stringResource(R.string.open_end)}",
                        onEdit = { edit = IntervalEdit(true, b.id, b.start, b.end) },
                        onDelete = { vm.deleteBreak(b) },
                    )
                }
                OutlinedButton(onClick = { edit = IntervalEdit(true, 0, null, null) }) {
                    Icon(Icons.Filled.Add, null); Text(" " + stringResource(R.string.day_add_break))
                }
            }

            SectionCard(stringResource(R.string.day_absence)) {
                if (day.absences.isEmpty()) Text(stringResource(R.string.none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                day.absences.forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(a.type.label) + (if (a.fraction < 1.0) " " + stringResource(R.string.half_day_suffix) else "") +
                                (if (a.note.isNotBlank()) " – ${a.note}" else ""),
                            Modifier.weight(1f),
                        )
                        IconButton(onClick = { vm.deleteAbsences(listOf(a)) }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                    }
                }
                OutlinedButton(onClick = { absenceDialog = true }) {
                    Icon(Icons.Filled.Add, null); Text(" " + stringResource(R.string.absence_add))
                }
            }
        }

        if (absenceDialog) {
            AbsenceDialog(s, initialFrom = date, onDismiss = { absenceDialog = false }) { days, type, note ->
                absenceDialog = false
                vm.setAbsences(days, type, note)
            }
        }

        edit?.let { e ->
            IntervalDialog(
                date = date,
                edit = e,
                onDismiss = { edit = null },
                onSave = { start, end ->
                    edit = null
                    if (e.isBreak) vm.saveBreak(BreakInterval(id = e.id, date = date.toEpochDay(), start = start, end = end))
                    else vm.saveWork(WorkInterval(id = e.id, date = date.toEpochDay(), start = start, end = end))
                },
            )
        }
    }
}

@Composable
private fun IntervalRow(text: String, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, stringResource(R.string.edit)) }
        IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
    }
    HorizontalDivider()
}

@Composable
private fun IntervalDialog(
    date: LocalDate,
    edit: IntervalEdit,
    onDismiss: () -> Unit,
    onSave: (start: Long, end: Long?) -> Unit,
) {
    var start by remember { mutableStateOf(edit.start?.let(::localTimeOf) ?: LocalTime.of(8, 0)) }
    var end by remember {
        mutableStateOf(edit.end?.let(::localTimeOf) ?: if (edit.start == null) LocalTime.of(if (edit.isBreak) 12 else 16, if (edit.isBreak) 30 else 30) else null)
    }
    var picking by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (edit.isBreak) R.string.break_label else R.string.work_time)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picking = "start" }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.start_at, "%02d:%02d".format(start.hour, start.minute)))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = end != null, onCheckedChange = { end = if (it) start.plusHours(1) else null })
                    Text("  " + stringResource(R.string.end_set))
                }
                end?.let { e ->
                    OutlinedButton(onClick = { picking = "end" }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.end_at, "%02d:%02d".format(e.hour, e.minute)) + if (e.isBefore(start)) " " + stringResource(R.string.next_day_suffix) else "")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val s = millisAt(date, start)
                val e = end?.let { t -> millisAt(if (t.isBefore(start)) date.plusDays(1) else date, t) }
                onSave(s, e)
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )

    when (picking) {
        "start" -> TimePickerDialog(stringResource(R.string.start), start, onDismiss = { picking = null }) { start = it; picking = null }
        "end" -> TimePickerDialog(stringResource(R.string.end), end ?: start, onDismiss = { picking = null }) { end = it; picking = null }
    }
}
