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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kampi.feierabend.data.ClockState
import de.kampi.feierabend.domain.WorkRules
import de.kampi.feierabend.ui.AppViewModel
import de.kampi.feierabend.ui.AppState
import de.kampi.feierabend.ui.TimeActions
import de.kampi.feierabend.ui.BalanceText
import de.kampi.feierabend.ui.DayFigures
import de.kampi.feierabend.ui.LabelBalance
import de.kampi.feierabend.ui.LabelValue
import de.kampi.feierabend.ui.SectionCard
import de.kampi.feierabend.ui.formatDate
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatShortDate
import de.kampi.feierabend.ui.formatTime
import de.kampi.feierabend.ui.weekdayShort
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

@Composable
fun TodayScreen(vm: AppViewModel, openDay: (LocalDate) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    TodayContent(state, vm, openDay)
}

/** Content of the screen without the view model, so previews can show it. */
@Composable
fun TodayContent(state: AppState?, vm: TimeActions, openDay: (LocalDate) -> Unit) {
    val s = state ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val today = s.today
    val day = s.day(today)
    val clock = s.clockState
    val balance = s.balanceUntil(today)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("${weekdayShort(today)}, ${formatDate(today)}", style = MaterialTheme.typography.titleLarge)

        // Warning for forgotten clock-outs
        s.openPastDays().forEach { d ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth().clickable { openDay(d) },
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null)
                    Text(stringResource(R.string.today_missing_clock_out, formatDate(d)), Modifier.padding(start = 12.dp))
                }
            }
        }

        // Legal and flextime warnings
        val shortRestText = stringResource(R.string.today_warning_short_rest)
        val tooLongText = stringResource(R.string.today_warning_over_10h)
        val aboveText = stringResource(R.string.today_warning_flex_upper)
        val belowText = stringResource(R.string.today_warning_flex_lower)
        val warnings = buildList<String> {
            WorkRules.shortRestOn(s.data.work, today.toEpochDay())?.let {
                add(shortRestText.format(formatHm(it)))
            }
            if (day.netWorkMinutes > WorkRules.MAX_WORK_MINUTES) {
                add(tooLongText)
            }
            when (WorkRules.crossedFlexLimit(balance, s.settings)) {
                WorkRules.FlexLimit.UPPER -> add(aboveText.format(formatHm(s.settings.flexUpperLimitMinutes!!)))
                WorkRules.FlexLimit.LOWER -> add(belowText.format(formatHm(s.settings.flexLowerLimitMinutes!!)))
                null -> Unit
            }
        }
        warnings.forEach { w ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null)
                    Text(w, Modifier.padding(start = 12.dp))
                }
            }
        }

        // Status
        SectionCard {
            val statusText = when (clock) {
                ClockState.OFF -> stringResource(if (day.grossMinutes > 0) R.string.status_done else R.string.status_not_clocked_in)
                ClockState.WORKING -> stringResource(R.string.status_working_since, s.openWork?.start?.let(::formatTime) ?: "–")
                ClockState.ON_BREAK -> {
                    val b = s.activeBreak
                    if (b?.end != null) stringResource(R.string.status_break_until, formatTime(b.end))
                    else stringResource(R.string.status_break_since, b?.start?.let(::formatTime) ?: "–")
                }
            }
            Text(statusText, style = MaterialTheme.typography.titleMedium)
            Text(
                formatHm(day.netWorkMinutes),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Light,
            )
            Text(stringResource(R.string.today_of_target_worked, formatHm(day.targetMinutes)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (clock != ClockState.OFF) {
                when (val left = WorkRules.minutesUntilTarget(day, s.calc)) {
                    null -> Unit
                    0 -> Text(stringResource(R.string.today_target_reached), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    else -> Text(
                        stringResource(
                            if (clock == ClockState.ON_BREAK) R.string.today_done_at_after_break else R.string.today_done_at,
                            formatTime(s.now + left * 60_000L),
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            day.holiday?.let { Text("🎉 " + stringResource(it.name)) }
            day.absences.forEach { a ->
                Text("• " + stringResource(a.type.label) + if (a.fraction < 1.0) " " + stringResource(R.string.half_day_suffix) else "")
            }
        }

        // Clock buttons
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = vm::clockIn,
                enabled = clock == ClockState.OFF,
                modifier = Modifier.weight(1f).height(64.dp),
                contentPadding = ClockButtonPadding,
            ) {
                ClockButtonContent(Icons.AutoMirrored.Filled.Login, stringResource(R.string.clock_in))
            }
            FilledTonalButton(
                onClick = vm::toggleBreak,
                enabled = clock != ClockState.OFF,
                modifier = Modifier.weight(1f).height(64.dp),
                contentPadding = ClockButtonPadding,
            ) {
                if (clock == ClockState.ON_BREAK) {
                    ClockButtonContent(Icons.Filled.PlayArrow, stringResource(R.string.resume))
                } else {
                    ClockButtonContent(Icons.Filled.Coffee, stringResource(R.string.break_label))
                }
            }
            Button(
                onClick = vm::requestClockOut,
                enabled = clock != ClockState.OFF,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                modifier = Modifier.weight(1f).height(64.dp),
                contentPadding = ClockButtonPadding,
            ) {
                ClockButtonContent(Icons.AutoMirrored.Filled.Logout, stringResource(R.string.clock_out))
            }
        }

        SectionCard(stringResource(R.string.tab_today)) {
            DayFigures(day, balanceLabel = stringResource(R.string.balance_today), balance = balance)
            if (s.settings.trackWorkPlace && day.workIntervals.isNotEmpty()) {
                PlacePicker(s.settings.placeOn(today, s.data.placeByDay[today.toEpochDay()])) { vm.setPlace(today, it) }
            }
        }

        // Week overview
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val week = s.days(monday, monday.plusDays(6))
        SectionCard(stringResource(R.string.this_week)) {
            week.forEach { d ->
                Row(
                    Modifier.fillMaxWidth().clickable { openDay(d.date) }.padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "${weekdayShort(d.date)} ${formatShortDate(d.date)}",
                        fontWeight = if (d.date == today) FontWeight.Bold else null,
                    )
                    Text("${formatHm(d.creditedMinutes)} / ${formatHm(d.targetMinutes)}")
                    BalanceText(d.balanceMinutes)
                }
            }
            HorizontalDivider()
            LabelBalance(stringResource(R.string.balance_this_week), week.sumOf { it.balanceMinutes }, bold = true)
        }
        OutlinedButton(onClick = { openDay(today) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.edit_today))
        }
    }
}

/** Three buttons share one row, so the default 24 dp side padding would clip the labels. */
private val ClockButtonPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)

@Composable
private fun ClockButtonContent(icon: ImageVector, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null)
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
