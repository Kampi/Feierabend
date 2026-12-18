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

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.OutlinedButton
import de.kampi.feierabend.domain.WorkPlace
import de.kampi.feierabend.domain.WorkPlaces
import androidx.compose.ui.res.stringResource
import de.kampi.feierabend.R
import de.kampi.feierabend.ui.formatDate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.ui.AppState
import de.kampi.feierabend.ui.AppViewModel
import de.kampi.feierabend.ui.TimeActions
import de.kampi.feierabend.ui.LabelValue
import de.kampi.feierabend.ui.SectionCard
import de.kampi.feierabend.ui.formatDays
import de.kampi.feierabend.ui.formatShortDate
import java.time.LocalDate

/** Consecutive identical absences, grouped for display. */
private data class AbsenceGroup(val type: AbsenceType, val fraction: Double, val note: String, val entries: List<Absence>) {
    val from: LocalDate get() = LocalDate.ofEpochDay(entries.first().date)
    val to: LocalDate get() = LocalDate.ofEpochDay(entries.last().date)
}

private fun group(state: AppState, list: List<Absence>): List<AbsenceGroup> {
    val result = mutableListOf<AbsenceGroup>()
    for (a in list.sortedBy { it.date }) {
        val last = result.lastOrNull()
        val contiguous = last != null &&
            last.type == a.type && last.fraction == a.fraction && last.note == a.note &&
            state.calc.workdaysBetween(last.to.plusDays(1), LocalDate.ofEpochDay(a.date).minusDays(1)).isEmpty()
        if (contiguous) result[result.lastIndex] = last!!.copy(entries = last.entries + a)
        else result += AbsenceGroup(a.type, a.fraction, a.note, listOf(a))
    }
    return result
}

@Composable
fun AbsenceScreen(vm: AppViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    AbsenceContent(state, vm)
}

/** Content of the screen without the view model, so previews can show it. */
@Composable
fun AbsenceContent(state: AppState?, vm: TimeActions) {
    var year by rememberSaveable { mutableIntStateOf(LocalDate.now().year) }
    var showDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<AbsenceGroup?>(null) }
    val placesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { vm.exportPlaces(it, year) }
    }

    val s = state ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val account = s.calc.vacationAccount(year, s.data.absences, s.today)
    val yearAbsences = s.data.absences.filter { LocalDate.ofEpochDay(it.date).year == year }
    val groups = group(s, yearAbsences).sortedByDescending { it.from }
    val countByType = yearAbsences.groupBy { it.type }.mapValues { (_, v) -> v.sumOf { it.fraction } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = { year-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_year)) }
                    Text("$year", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { year++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_year)) }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionCard(stringResource(R.string.vacation_account_year, year)) {
                        LabelValue(stringResource(R.string.vacation_entitlement), formatDays(account.entitlement))
                        LabelValue(stringResource(R.string.vacation_carry_over), formatDays(account.carryOver))
                        LabelValue(stringResource(R.string.vacation_taken), formatDays(account.taken))
                        LabelValue(stringResource(R.string.vacation_planned), formatDays(account.planned))
                        HorizontalDivider()
                        LabelValue(stringResource(R.string.vacation_remaining), formatDays(account.remaining))
                    }
                    SectionCard(stringResource(R.string.days_in_year, year)) {
                        AbsenceType.entries.forEach { t ->
                            LabelValue(stringResource(t.label), formatDays(countByType[t] ?: 0.0))
                        }
                    }
                    if (s.settings.trackWorkPlace) {
                        val places = WorkPlaces.count(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), s.data, s.settings)
                        val fileName = stringResource(R.string.place_export_file, year)
                        SectionCard(stringResource(R.string.place_days_title, year)) {
                            WorkPlace.entries.forEach { p -> LabelValue(stringResource(p.label), places.getValue(p).toString()) }
                            Text(stringResource(R.string.place_days_hint), style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { placesLauncher.launch(fileName) }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.place_export))
                            }
                        }
                    }
                    Text(stringResource(R.string.entries), style = MaterialTheme.typography.titleMedium)
                }
            }
            if (groups.isEmpty()) {
                item { Text(stringResource(R.string.no_absences_in_year, year), Modifier.padding(16.dp)) }
            }
            items(groups, key = { it.entries.first().id }) { g ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(g.type.label) + if (g.fraction < 1.0) " (½)" else "", style = MaterialTheme.typography.bodyLarge)
                        val range = if (g.from == g.to) formatDate(g.from) else "${formatDate(g.from)} – ${formatDate(g.to)}"
                        Text(
                            "$range · " + stringResource(R.string.days_count, formatDays(g.entries.sumOf { it.fraction })) +
                                if (g.note.isNotBlank()) " · ${g.note}" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = { confirmDelete = g }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                }
                HorizontalDivider()
            }
            item { Box(Modifier.padding(48.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { showDialog = true },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text(stringResource(R.string.add)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (showDialog) {
        AbsenceDialog(s, initialFrom = s.today, onDismiss = { showDialog = false }) { days, type, note ->
            showDialog = false
            vm.setAbsences(days, type, note)
        }
    }
    confirmDelete?.let { g ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.delete_entry_question)) },
            text = { Text(stringResource(R.string.delete_entry_text, stringResource(g.type.label), g.entries.size)) },
            confirmButton = { TextButton(onClick = { vm.deleteAbsences(g.entries); confirmDelete = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
