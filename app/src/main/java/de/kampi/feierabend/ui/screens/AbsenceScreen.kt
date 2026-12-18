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
    var year by rememberSaveable { mutableIntStateOf(LocalDate.now().year) }
    var showDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<AbsenceGroup?>(null) }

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
                    IconButton(onClick = { year-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Vorjahr") }
                    Text("$year", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { year++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Folgejahr") }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionCard("Urlaubskonto $year") {
                        LabelValue("Anspruch", formatDays(account.entitlement))
                        LabelValue("Rest aus dem Vorjahr", formatDays(account.carryOver))
                        LabelValue("Genommen", formatDays(account.taken))
                        LabelValue("Geplant", formatDays(account.planned))
                        HorizontalDivider()
                        LabelValue("Noch übrig", formatDays(account.remaining))
                    }
                    SectionCard("Tage $year") {
                        AbsenceType.entries.forEach { t ->
                            LabelValue(t.label, formatDays(countByType[t] ?: 0.0))
                        }
                    }
                    Text("Einträge", style = MaterialTheme.typography.titleMedium)
                }
            }
            if (groups.isEmpty()) {
                item { Text("Keine Abwesenheiten in $year", Modifier.padding(16.dp)) }
            }
            items(groups, key = { it.entries.first().id }) { g ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(g.type.label + if (g.fraction < 1.0) " (½)" else "", style = MaterialTheme.typography.bodyLarge)
                        val range = if (g.from == g.to) formatShortDate(g.from) + g.from.year
                        else "${formatShortDate(g.from)} – ${formatShortDate(g.to)}${g.to.year}"
                        Text(
                            "$range · ${formatDays(g.entries.sumOf { it.fraction })} Tag(e)" +
                                if (g.note.isNotBlank()) " · ${g.note}" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = { confirmDelete = g }) { Icon(Icons.Filled.Delete, "Löschen") }
                }
                HorizontalDivider()
            }
            item { Box(Modifier.padding(48.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { showDialog = true },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("Eintragen") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (showDialog) {
        AbsenceDialog(s, initialFrom = s.today, onDismiss = { showDialog = false }) { days, type, fraction, note ->
            showDialog = false
            vm.setAbsences(days, type, fraction, note)
        }
    }
    confirmDelete?.let { g ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Eintrag löschen?") },
            text = { Text("${g.type.label}, ${g.entries.size} Tag(e) werden gelöscht.") },
            confirmButton = { TextButton(onClick = { vm.deleteAbsences(g.entries); confirmDelete = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Abbrechen") } },
        )
    }
}
