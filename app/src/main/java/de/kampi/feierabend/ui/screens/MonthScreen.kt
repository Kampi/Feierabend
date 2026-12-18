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

import de.kampi.feierabend.domain.WorkPlace
import de.kampi.feierabend.domain.WorkPlaces
import androidx.compose.ui.res.stringResource
import de.kampi.feierabend.R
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
import de.kampi.feierabend.ui.AppState
import de.kampi.feierabend.ui.TimeActions
import de.kampi.feierabend.ui.BalanceText
import de.kampi.feierabend.ui.monthName
import de.kampi.feierabend.ui.LabelBalance
import de.kampi.feierabend.ui.LabelValue
import de.kampi.feierabend.ui.SectionCard
import de.kampi.feierabend.ui.formatDays
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatShortDate
import de.kampi.feierabend.ui.weekdayShort
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun MonthScreen(vm: AppViewModel, openDay: (LocalDate) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    MonthContent(state, vm, openDay)
}

/** Content of the screen without the view model, so previews can show it. */
@Composable
fun MonthContent(state: AppState?, vm: TimeActions, openDay: (LocalDate) -> Unit) {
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
            IconButton(onClick = { monthIndex-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_month)) }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { monthIndex = YearMonth.now().let { it.year * 12 + it.monthValue - 1 } },
            ) {
                Text("${monthName(month.month)} ${month.year}", style = MaterialTheme.typography.titleLarge)
                s.settings.employerOn(month.atEndOfMonth())?.let {
                    Text(it.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row {
                IconButton(onClick = { monthIndex++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_month)) }
                Box {
                    IconButton(onClick = { exportMenu = true }) { Icon(Icons.Filled.Description, stringResource(R.string.month_report)) }
                    DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.month_report_pdf)) },
                            onClick = { exportMenu = false; pdfLauncher.launch("Feierabend-$month.pdf") },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.month_report_csv)) },
                            onClick = { exportMenu = false; csvLauncher.launch("Feierabend-$month.csv") },
                        )
                    }
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                SectionCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    LabelValue(stringResource(R.string.month_target), formatHm(days.sumOf { it.targetMinutes }))
                    LabelValue(stringResource(R.string.month_target_until_today), formatHm(pastDays.sumOf { it.targetMinutes }))
                    LabelValue(stringResource(R.string.worked_incl_absences), formatHm(days.sumOf { it.creditedMinutes }))
                    val flexDays = days.sumOf { d -> d.absences.filter { it.type == AbsenceType.FLEX_DAY }.sumOf { it.fraction } }
                    if (flexDays > 0) {
                        LabelBalance(stringResource(R.string.month_flex_days, formatDays(flexDays)), -days.sumOf { it.flexDayMinutes })
                    }
                    if (s.settings.trackWorkPlace) {
                        val places = WorkPlaces.count(month.atDay(1), month.atEndOfMonth(), s.data, s.settings)
                        val labels = WorkPlace.entries.associateWith { stringResource(it.label) }
                        LabelValue(stringResource(R.string.place_title), WorkPlace.entries.joinToString(" · ") { "${places[it]} × ${labels[it]}" })
                    }
                    HorizontalDivider()
                    LabelBalance(stringResource(R.string.balance_until_today), pastDays.sumOf { it.balanceMinutes })
                    val end = minOf(month.atEndOfMonth(), s.today)
                    if (!end.isBefore(month.atDay(1))) {
                        val capped = s.calc.cappedMinutes(month, s.data.work, s.data.breaks, s.data.absences, s.now)
                        if (capped > 0) LabelBalance(stringResource(R.string.month_capped), -capped)
                        LabelBalance(stringResource(R.string.flex_balance_on, formatShortDate(end)), s.balanceUntil(end), bold = true)
                    }
                }
            }
            item {
                val account = s.calc.vacationAccount(month.year, s.data.absences, s.today)
                SectionCard(stringResource(R.string.absence_vacation), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    LabelValue(stringResource(R.string.month_vacation_this_month), stringResource(R.string.days_count, formatDays(days.sumOf { it.vacationDaysUsed })))
                    HorizontalDivider()
                    LabelValue(stringResource(R.string.month_vacation_total, month.year), formatDays(account.total))
                    LabelValue(stringResource(R.string.month_vacation_taken), formatDays(account.taken))
                    if (account.planned > 0) LabelValue(stringResource(R.string.month_vacation_planned), formatDays(account.planned))
                    LabelValue(stringResource(R.string.vacation_remaining), formatDays(account.remaining))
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
            val labels = buildList<String> {
                d.holiday?.let { add(stringResource(it.name)) }
                d.absences.forEach { add(stringResource(it.type.label) + if (it.fraction < 1.0) " ½" else "") }
                if (isFuture && d.flexDayMinutes > 0) add("−${formatHm(d.flexDayMinutes)} h") // no balance shown for future days
                if (d.hasOpenPastInterval) add("⚠ " + stringResource(R.string.month_not_clocked_out))
            }
            if (labels.isNotEmpty()) Text(labels.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            if (d.grossMinutes > 0 || d.targetMinutes > 0) {
                Text("${formatHm(d.creditedMinutes)} / ${formatHm(d.targetMinutes)}")
            }
        }
        if (!isFuture && (d.targetMinutes > 0 || d.creditedMinutes > 0)) BalanceText(d.balanceMinutes)
    }
}
