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

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import de.kampi.feierabend.domain.Employer
import de.kampi.feierabend.ui.formatDate
import java.time.LocalDate
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.stringResource
import de.kampi.feierabend.R
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kampi.feierabend.data.AutoBackupInterval
import de.kampi.feierabend.data.CalDavConfig
import de.kampi.feierabend.data.WebDavConfig
import de.kampi.feierabend.domain.AutoBreakMode
import de.kampi.feierabend.domain.FederalState
import de.kampi.feierabend.domain.Reminders
import de.kampi.feierabend.domain.WorkSettings
import de.kampi.feierabend.ui.AppViewModel
import de.kampi.feierabend.ui.AppState
import de.kampi.feierabend.ui.TimeActions
import de.kampi.feierabend.ui.DateButton
import de.kampi.feierabend.ui.SectionCard
import de.kampi.feierabend.ui.formatDays
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatSigned
import de.kampi.feierabend.ui.parseHm
import androidx.compose.foundation.layout.Spacer
import java.time.DayOfWeek
import java.util.Locale

enum class SettingsPage { MAIN, FLEX, REMINDERS }

/** A part of the settings on its own screen, with its own save button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPageScreen(vm: AppViewModel, page: SettingsPage, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    SettingsPageContent(state, vm, page, onBack)
}

/** Content of the screen without the view model, so previews can show it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPageContent(state: AppState?, vm: TimeActions, page: SettingsPage, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(if (page == SettingsPage.FLEX) R.string.flex_balance else R.string.reminder_channel)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        val s = state ?: return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WorkSettingsEditor(s.settings, page, onSave = vm::saveSettings)
        }
    }
}

/** One line on the settings screen: current employer and balance limits. */
@Composable
private fun flexSummary(w: WorkSettings): String {
    val today = java.time.LocalDate.now()
    val employer = w.employerOn(today)
    val start = stringResource(R.string.flex_summary_since, formatDate(w.countsFromOn(today)))
    return if (employer != null) "${employer.name} · $start" else start
}

/** One line on the settings screen: which server the calendar is on. */
@Composable
private fun calendarSummary(c: CalDavConfig): String {
    val host = runCatching { java.net.URI(c.url.trim()).host }.getOrNull()
    return if (c.isConfigured && host != null) stringResource(R.string.calendar_summary_on, host)
    else stringResource(R.string.calendar_summary_off)
}

/** One line on the settings screen: which reminders are on. */
@Composable
private fun reminderSummary(r: Reminders): String {
    val on = listOfNotNull(
        stringResource(R.string.reminder_summary_break).takeIf { r.breakDue },
        stringResource(R.string.reminder_summary_max).takeIf { r.maxHours },
        stringResource(R.string.reminder_summary_still_in).takeIf { r.stillClockedIn },
    )
    return if (on.isEmpty()) stringResource(R.string.reminder_summary_off) else on.joinToString(" · ")
}

@Composable
fun SettingsScreen(
    vm: AppViewModel,
    openBackup: () -> Unit,
    openAbout: () -> Unit,
    openFlex: () -> Unit,
    openReminders: () -> Unit,
    openCalendar: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val dav by vm.webDav.collectAsStateWithLifecycle()
    val cal by vm.calDav.collectAsStateWithLifecycle()
    SettingsContent(state, dav, cal, vm, openBackup, openAbout, openFlex, openReminders, openCalendar)
}

/** Content of the screen without the view model, so previews can show it. */
@Composable
fun SettingsContent(
    state: AppState?,
    dav: WebDavConfig,
    cal: CalDavConfig,
    vm: TimeActions,
    openBackup: () -> Unit,
    openAbout: () -> Unit,
    openFlex: () -> Unit,
    openReminders: () -> Unit,
    openCalendar: () -> Unit,
) {
    val s = state ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WorkSettingsEditor(s.settings, SettingsPage.MAIN, onSave = vm::saveSettings)
        SubMenuCard(
            Icons.Outlined.AccountBalanceWallet,
            stringResource(R.string.flex_balance),
            flexSummary(s.settings),
            onClick = openFlex,
        )
        SubMenuCard(
            Icons.Outlined.NotificationsActive,
            stringResource(R.string.reminder_channel),
            reminderSummary(s.settings.reminders),
            onClick = openReminders,
        )
        SubMenuCard(
            Icons.Outlined.CalendarMonth,
            stringResource(R.string.calendar_title),
            calendarSummary(cal),
            onClick = openCalendar,
        )
        SubMenuCard(
            Icons.Outlined.Backup,
            stringResource(R.string.backup_title),
            backupSummary(dav),
            onClick = openBackup,
        )
        SubMenuCard(Icons.Outlined.Info, stringResource(R.string.about_title), stringResource(R.string.about_summary), onClick = openAbout)
    }
}

/** One line on the settings screen: where the backups go and how often. */
@Composable
private fun backupSummary(dav: WebDavConfig): String {
    if (!dav.isConfigured) return stringResource(R.string.backup_summary_not_set_up)
    val server = runCatching { java.net.URI(dav.url.trim()).host }.getOrNull()?.removePrefix("www.")
        ?: stringResource(R.string.backup_summary_your_server)
    return when (dav.interval) {
        AutoBackupInterval.OFF -> stringResource(R.string.backup_summary_manual, server)
        AutoBackupInterval.DAILY -> stringResource(R.string.backup_summary_daily, server)
        AutoBackupInterval.WEEKLY -> stringResource(R.string.backup_summary_weekly, server)
    }
}

/** Employers with their first day; the newest one decides from when balance and vacation count. */
@Composable
private fun EmployersCard(employers: List<Employer>, onChange: (List<Employer>) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    SectionCard(stringResource(R.string.employers)) {
        if (employers.isEmpty()) {
            Text(stringResource(R.string.employers_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        employers.sortedByDescending { it.start }.forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.employer_since, formatDate(e.start)), style = MaterialTheme.typography.bodySmall)
                }
                IconButton(onClick = { onChange(employers - e) }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
            }
        }
        OutlinedButton(onClick = { adding = true }) {
            Icon(Icons.Filled.Add, null); Text(" " + stringResource(R.string.employer_add))
        }
        Text(stringResource(R.string.employers_hint), style = MaterialTheme.typography.bodySmall)
    }
    if (adding) {
        var name by remember { mutableStateOf("") }
        var start by remember { mutableStateOf(LocalDate.now()) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.employer_add)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.employer_name)) }, singleLine = true)
                    DateButton(stringResource(R.string.employer_first_day), start, Modifier.fillMaxWidth()) { start = it }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onChange(employers + Employer(name.trim(), start)); adding = false },
                    enabled = name.isNotBlank(),
                ) { Text(stringResource(R.string.add)) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** A settings entry that opens its own screen. */
@Composable
private fun SubMenuCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    SectionCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

private object F {
    const val AUTO_BREAK_MIN = "autoBreakMin"
    const val AUTO_BREAK_THRESHOLD = "autoBreakThreshold"
    const val VACATION_DAYS = "vacationDays"
    const val VACATION_CARRY = "vacationCarry"
    const val INITIAL_BALANCE = "initialBalance"
    const val FLEX_UPPER = "flexUpper"
    const val FLEX_LOWER = "flexLower"
    fun breakPreset(i: Int) = "breakPreset_$i"
    const val DAILY_TARGET = "dailyTarget"
    fun dayTarget(d: DayOfWeek) = "target_${d.name}"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkSettingsEditor(saved: WorkSettings, page: SettingsPage, onSave: (WorkSettings) -> Unit) {
    var draft by remember(saved) { mutableStateOf(saved) }
    // Separate target per weekday, e.g. a shorter Friday or a four-day week
    val savedDaily = saved.dailyTargetMinutes.values.firstOrNull { it > 0 } ?: 0
    var perDay by remember(saved) { mutableStateOf(saved.dailyTargetMinutes != WorkSettings.workweek(savedDaily)) }
    val texts = remember(saved) {
        mutableStateMapOf<String, String>().apply {
            put(F.DAILY_TARGET, formatHm(savedDaily))
            DayOfWeek.entries.forEach { d -> put(F.dayTarget(d), saved.dailyTargetMinutes[d]?.takeIf { it > 0 }?.let(::formatHm) ?: "") }
            put(F.AUTO_BREAK_MIN, saved.autoBreakMinutes.toString())
            put(F.AUTO_BREAK_THRESHOLD, formatHm(saved.autoBreakThresholdMinutes))
            put(F.VACATION_DAYS, formatDays(saved.vacationDaysPerYear))
            put(F.VACATION_CARRY, formatDays(saved.vacationCarryOverDays))
            put(F.INITIAL_BALANCE, formatSigned(saved.initialBalanceMinutes))
            put(F.FLEX_UPPER, saved.flexUpperLimitMinutes?.let(::formatHm) ?: "")
            put(F.FLEX_LOWER, saved.flexLowerLimitMinutes?.let(::formatHm) ?: "")
            repeat(WorkSettings.MAX_BREAK_PRESETS) { i -> put(F.breakPreset(i), saved.breakPresets.getOrNull(i)?.toString() ?: "") }
        }
    }
    fun dbl(key: String) = texts[key]?.trim()?.replace(',', '.')?.toDoubleOrNull()

    /** Flextime limit field: empty = no limit (Result with null), invalid = null. A sign is ignored. */
    fun limit(key: String): Result<Int?>? {
        val t = texts[key]?.trim().orEmpty().trimStart('+', '-', '−')
        if (t.isEmpty()) return Result.success(null)
        return parseHm(t)?.takeIf { it > 0 }?.let { Result.success(it) }
    }

    // Build the result from text fields + draft (null = invalid input)
    val result: WorkSettings? = run {
        fun target(key: String): Int? {
            val t = texts[key]?.trim().orEmpty()
            return if (t.isEmpty()) 0 else parseHm(t)?.takeIf { it in 0..24 * 60 }
        }
        val targets = if (perDay) {
            DayOfWeek.entries.associateWith { target(F.dayTarget(it)) ?: return@run null }
        } else {
            WorkSettings.workweek(parseHm(texts[F.DAILY_TARGET] ?: "")?.takeIf { it in 0..24 * 60 } ?: return@run null)
        }
        draft.copy(
            dailyTargetMinutes = targets,
            autoBreakMinutes = texts[F.AUTO_BREAK_MIN]?.trim()?.toIntOrNull() ?: return@run null,
            autoBreakThresholdMinutes = parseHm(texts[F.AUTO_BREAK_THRESHOLD] ?: "") ?: return@run null,
            vacationDaysPerYear = dbl(F.VACATION_DAYS) ?: return@run null,
            vacationCarryOverDays = dbl(F.VACATION_CARRY) ?: return@run null,
            initialBalanceMinutes = parseHm(texts[F.INITIAL_BALANCE] ?: "") ?: return@run null,
            flexUpperLimitMinutes = (limit(F.FLEX_UPPER) ?: return@run null).getOrNull(),
            flexLowerLimitMinutes = (limit(F.FLEX_LOWER) ?: return@run null).getOrNull(),
            breakPresets = List(WorkSettings.MAX_BREAK_PRESETS) { i -> texts[F.breakPreset(i)]?.trim().orEmpty() }
                .filter { it.isNotEmpty() }
                .map { t -> t.toIntOrNull()?.takeIf { it in 1..720 } ?: return@run null }
                .let(WorkSettings::cleanBreakPresets),
        )
    }
    val dirty = result != saved

    @Composable
    fun field(key: String, label: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text) {
        OutlinedTextField(
            value = texts[key] ?: "",
            onValueChange = { texts[key] = it },
            label = { Text(label) },
            singleLine = true,
            modifier = modifier,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        )
    }

    if (page == SettingsPage.MAIN) {
        SectionCard(stringResource(R.string.work_time)) {
            SwitchRow(stringResource(R.string.settings_target_per_day), perDay) { on ->
                if (on) {
                    // Start from the common value, so only the different days need changing
                    val common = texts[F.DAILY_TARGET].orEmpty()
                    DayOfWeek.entries.forEach { d ->
                        texts[F.dayTarget(d)] = if (d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY) "" else common
                    }
                } else {
                    texts[F.DAILY_TARGET] = DayOfWeek.entries.firstNotNullOfOrNull { d -> texts[F.dayTarget(d)]?.takeIf { it.isNotBlank() } } ?: ""
                }
                perDay = on
            }
            if (perDay) {
                DayOfWeek.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { d -> field(F.dayTarget(d), d.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()), Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                field(F.DAILY_TARGET, stringResource(R.string.settings_hours_per_day), Modifier.fillMaxWidth())
            }
            val weekly = result?.dailyTargetMinutes?.values?.sum()
            Text(
                stringResource(
                    if (perDay) R.string.settings_target_hint_per_day else R.string.settings_target_hint_workweek,
                    weekly?.let(::formatHm) ?: "–",
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        SectionCard(stringResource(R.string.settings_holidays)) {
            var expanded by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.settings_state, stringResource(draft.holidayOptions.state.displayName)))
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    FederalState.entries.forEach { st ->
                        DropdownMenuItem(
                            text = { Text(stringResource(st.displayName)) },
                            onClick = {
                                draft = draft.copy(holidayOptions = draft.holidayOptions.copy(state = st))
                                expanded = false
                            },
                        )
                    }
                }
            }
            val h = draft.holidayOptions
            SwitchRow(stringResource(R.string.settings_half_christmas_eve), h.halfDayChristmasEve) {
                draft = draft.copy(holidayOptions = h.copy(halfDayChristmasEve = it))
            }
            SwitchRow(stringResource(R.string.settings_half_new_years_eve), h.halfDayNewYearsEve) {
                draft = draft.copy(holidayOptions = h.copy(halfDayNewYearsEve = it))
            }
            if (h.state == FederalState.BY) {
                SwitchRow(stringResource(R.string.settings_assumption), h.assumptionBavaria) {
                    draft = draft.copy(holidayOptions = h.copy(assumptionBavaria = it))
                }
                SwitchRow(stringResource(R.string.holiday_augsburg_peace), h.augsburgPeaceFestival) {
                    draft = draft.copy(holidayOptions = h.copy(augsburgPeaceFestival = it))
                }
            }
            if (h.state == FederalState.SN || h.state == FederalState.TH) {
                SwitchRow(stringResource(R.string.settings_corpus_christi_regional), h.corpusChristiRegional) {
                    draft = draft.copy(holidayOptions = h.copy(corpusChristiRegional = it))
                }
            }
        }

        SectionCard(stringResource(R.string.day_breaks)) {
            Text(stringResource(R.string.settings_auto_break), style = MaterialTheme.typography.labelLarge)
            AutoBreakMode.entries.forEach { m ->
                RadioRow(stringResource(m.label), draft.autoBreakMode == m) { draft = draft.copy(autoBreakMode = m) }
            }
            if (draft.autoBreakMode == AutoBreakMode.FIXED) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    field(F.AUTO_BREAK_MIN, stringResource(R.string.settings_break_min), Modifier.weight(1f), KeyboardType.Number)
                    field(F.AUTO_BREAK_THRESHOLD, stringResource(R.string.settings_break_threshold), Modifier.weight(1f))
                }
            }
            Text(
                when (draft.autoBreakMode) {
                    AutoBreakMode.OFF -> stringResource(R.string.settings_auto_break_off_hint)
                    AutoBreakMode.FIXED -> stringResource(R.string.settings_auto_break_fixed_hint)
                    AutoBreakMode.LEGAL -> stringResource(R.string.settings_auto_break_legal_hint)
                },
                style = MaterialTheme.typography.bodySmall,
            )
            HorizontalDivider()
            Text(stringResource(R.string.settings_break_presets), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(WorkSettings.MAX_BREAK_PRESETS) { i ->
                    field(F.breakPreset(i), stringResource(R.string.settings_break_preset_n, i + 1), Modifier.weight(1f), KeyboardType.Number)
                }
            }
            Text(
                stringResource(R.string.settings_break_presets_hint),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        SectionCard(stringResource(R.string.settings_business_trips)) {
            SwitchRow(stringResource(R.string.settings_trip_credits_target), draft.businessTripCreditsTarget) {
                draft = draft.copy(businessTripCreditsTarget = it)
            }
        }

        SectionCard(stringResource(R.string.place_title)) {
            SwitchRow(stringResource(R.string.settings_place_track), draft.trackWorkPlace) { draft = draft.copy(trackWorkPlace = it) }
            if (draft.trackWorkPlace) {
                Text(stringResource(R.string.settings_place_home_days), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayOfWeek.entries
                        .filter { (draft.dailyTargetMinutes[it] ?: 0) > 0 || it in draft.homeOfficeDays }
                        .forEach { d ->
                            FilterChip(
                                selected = d in draft.homeOfficeDays,
                                onClick = {
                                    draft = draft.copy(homeOfficeDays = if (d in draft.homeOfficeDays) draft.homeOfficeDays - d else draft.homeOfficeDays + d)
                                },
                                label = { Text(d.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())) },
                            )
                        }
                }
                Text(stringResource(R.string.settings_place_hint), style = MaterialTheme.typography.bodySmall)
            }
        }

        SectionCard(stringResource(R.string.absence_vacation)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field(F.VACATION_DAYS, stringResource(R.string.settings_vacation_days), Modifier.weight(1f), KeyboardType.Decimal)
                field(F.VACATION_CARRY, stringResource(R.string.settings_vacation_carry), Modifier.weight(1f), KeyboardType.Decimal)
            }
            SwitchRow(stringResource(R.string.settings_vacation_auto_carry), draft.autoCarryOverVacation) {
                draft = draft.copy(autoCarryOverVacation = it)
            }
        }
    }

    if (page == SettingsPage.FLEX) {
        EmployersCard(draft.employers) { draft = draft.copy(employers = it.sortedBy { e -> e.start }) }

        SectionCard(stringResource(R.string.flex_card)) {
            DateButton(stringResource(R.string.settings_tracking_start), draft.trackingStart, Modifier.fillMaxWidth()) {
                draft = draft.copy(trackingStart = it)
            }
            field(F.INITIAL_BALANCE, stringResource(R.string.settings_initial_balance), Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field(F.FLEX_UPPER, stringResource(R.string.settings_flex_upper), Modifier.weight(1f))
                field(F.FLEX_LOWER, stringResource(R.string.settings_flex_lower), Modifier.weight(1f))
            }
            Text(
                stringResource(R.string.settings_flex_limits_hint),
                style = MaterialTheme.typography.bodySmall,
            )
            if (result?.flexUpperLimitMinutes != null) {
                SwitchRow(stringResource(R.string.settings_flex_cap), draft.capAtUpperLimit) { draft = draft.copy(capAtUpperLimit = it) }
            }
        }
    }

    if (page == SettingsPage.REMINDERS) {
        SectionCard {
            val r = draft.reminders
            Text(stringResource(R.string.settings_reminder_intro) + " …", style = MaterialTheme.typography.labelLarge)
            SwitchRow(stringResource(R.string.settings_reminder_break), r.breakDue) {
                draft = draft.copy(reminders = r.copy(breakDue = it))
            }
            SwitchRow(stringResource(R.string.settings_reminder_max), r.maxHours) {
                draft = draft.copy(reminders = r.copy(maxHours = it))
            }
            SwitchRow(stringResource(R.string.settings_reminder_still_in, Reminders.STILL_CLOCKED_IN_HOUR), r.stillClockedIn) {
                draft = draft.copy(reminders = r.copy(stillClockedIn = it))
            }
            SwitchRow(stringResource(R.string.settings_reminder_target), r.targetReached) {
                draft = draft.copy(reminders = r.copy(targetReached = it))
            }
            SwitchRow(stringResource(R.string.settings_reminder_limit), r.upperLimit) {
                draft = draft.copy(reminders = r.copy(upperLimit = it))
            }
            if (r.upperLimit && draft.flexUpperLimitMinutes == null) {
                Text(stringResource(R.string.settings_reminder_limit_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Text(
                stringResource(R.string.settings_reminder_hint),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    Button(
        onClick = { result?.let(onSave) },
        enabled = dirty && result != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(if (result == null) R.string.settings_invalid else if (dirty) R.string.settings_save else R.string.settings_saved))
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Box(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}
