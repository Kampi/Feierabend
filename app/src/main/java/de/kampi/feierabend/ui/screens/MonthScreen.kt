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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.domain.DaySummary
import de.kampi.feierabend.ui.AppViewModel
import de.kampi.feierabend.ui.BalanceText
import de.kampi.feierabend.ui.GERMAN
import de.kampi.feierabend.ui.LabelBalance
import de.kampi.feierabend.ui.LabelValue
import de.kampi.feierabend.ui.SectionCard
import de.kampi.feierabend.ui.formatDays
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatShortDate
import de.kampi.feierabend.ui.weekdayShort
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
fun MonthScreen(vm: AppViewModel, openDay: (LocalDate) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var monthIndex by rememberSaveable { mutableStateOf(YearMonth.now().let { it.year * 12 + it.monthValue - 1 }) }
    val month = YearMonth.of(monthIndex / 12, monthIndex % 12 + 1)
    val s = state ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val days = s.days(month.atDay(1), month.atEndOfMonth())
    var exportMenu by remember { mutableStateOf(false) }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let { vm.exportMonthReport(it, month, pdf = true) }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { vm.exportMonthReport(it, month, pdf = false) }
    }
    val pastDays = days.filter { !it.date.isAfter(s.today) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = { monthIndex-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Vorheriger Monat") }
            Text(
                "${month.month.getDisplayName(TextStyle.FULL_STANDALONE, GERMAN)} ${month.year}",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.clickable { monthIndex = YearMonth.now().let { it.year * 12 + it.monthValue - 1 } },
            )
            Row {
                IconButton(onClick = { monthIndex++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Nächster Monat") }
                Box {
                    IconButton(onClick = { exportMenu = true }) { Icon(Icons.Filled.Description, "Monatsbericht") }
                    DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Monatsbericht als PDF") },
                            onClick = { exportMenu = false; pdfLauncher.launch("Feierabend-$month.pdf") },
                        )
                        DropdownMenuItem(
                            text = { Text("Monatsbericht als CSV (Excel)") },
                            onClick = { exportMenu = false; csvLauncher.launch("Feierabend-$month.csv") },
                        )
                    }
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                SectionCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    LabelValue("Sollzeit im Monat", formatHm(days.sumOf { it.targetMinutes }))
                    LabelValue("Sollzeit bis heute", formatHm(pastDays.sumOf { it.targetMinutes }))
                    LabelValue("Gearbeitet (mit Urlaub & Co.)", formatHm(days.sumOf { it.creditedMinutes }))
                    val flexDays = days.sumOf { d -> d.absences.filter { it.type == AbsenceType.FLEX_DAY }.sumOf { it.fraction } }
                    if (flexDays > 0) {
                        LabelBalance("Gleittage (${formatDays(flexDays)})", -days.sumOf { it.flexDayMinutes })
                    }
                    HorizontalDivider()
                    LabelBalance("Saldo bis heute", pastDays.sumOf { it.balanceMinutes })
                    val end = minOf(month.atEndOfMonth(), s.today)
                    if (!end.isBefore(month.atDay(1))) {
                        LabelBalance("Gleitzeitkonto am ${formatShortDate(end)}", s.balanceUntil(end), bold = true)
                    }
                }
            }
            item {
                val account = s.calc.vacationAccount(month.year, s.data.absences, s.today)
                SectionCard("Urlaub", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    LabelValue("Urlaub in diesem Monat", "${formatDays(days.sumOf { it.vacationDaysUsed })} Tage")
                    HorizontalDivider()
                    LabelValue("Urlaubstage ${month.year} insgesamt", formatDays(account.total))
                    LabelValue("Schon genommen", formatDays(account.taken))
                    if (account.planned > 0) LabelValue("Schon eingeplant", formatDays(account.planned))
                    LabelValue("Noch übrig", formatDays(account.remaining))
                }
            }
            items(days, key = { it.date.toEpochDay() }) { d ->
                DayRow(d, isToday = d.date == s.today, isFuture = d.date.isAfter(s.today), onClick = { openDay(d.date) })
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun DayRow(d: DaySummary, isToday: Boolean, isFuture: Boolean, onClick: () -> Unit) {
    val free = d.baseTargetMinutes == 0 || (d.holiday?.fraction ?: 0.0) >= 1.0
    val bg = when {
        isToday -> MaterialTheme.colorScheme.primaryContainer
        free -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.surface
    }
    Row(
        Modifier.fillMaxWidth().background(bg).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(72.dp)) {
            Text(weekdayShort(d.date), fontWeight = FontWeight.Bold)
            Text(formatShortDate(d.date), style = MaterialTheme.typography.bodySmall)
        }
        Column(Modifier.weight(1f)) {
            val labels = buildList {
                d.holiday?.let { add(it.name) }
                d.absences.forEach { add(it.type.label + if (it.fraction < 1.0) " ½" else "") }
                if (isFuture && d.flexDayMinutes > 0) add("−${formatHm(d.flexDayMinutes)} h") // no balance shown for future days
                if (d.hasOpenPastInterval) add("⚠ nicht ausgestempelt")
            }
            if (labels.isNotEmpty()) Text(labels.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            if (d.grossMinutes > 0 || d.targetMinutes > 0) {
                Text("${formatHm(d.creditedMinutes)} / ${formatHm(d.targetMinutes)}")
            }
        }
        if (!isFuture && (d.targetMinutes > 0 || d.creditedMinutes > 0)) BalanceText(d.balanceMinutes)
    }
}
