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

import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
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
import de.kampi.feierabend.data.WebDavConfig
import de.kampi.feierabend.domain.AutoBreakMode
import de.kampi.feierabend.domain.FederalState
import de.kampi.feierabend.domain.Reminders
import de.kampi.feierabend.domain.WorkSettings
import de.kampi.feierabend.ui.AppViewModel
import de.kampi.feierabend.ui.DateButton
import de.kampi.feierabend.ui.SectionCard
import de.kampi.feierabend.ui.formatDays
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatSigned
import de.kampi.feierabend.ui.parseHm

@Composable
fun SettingsScreen(vm: AppViewModel, openBackup: () -> Unit, openAbout: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val dav by vm.webDav.collectAsStateWithLifecycle()
    val s = state ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WorkSettingsEditor(s.settings, onSave = vm::saveSettings)
        SubMenuCard(
            Icons.Outlined.Backup,
            "Backup & Wiederherstellung",
            backupSummary(dav),
            onClick = openBackup,
        )
        SubMenuCard(Icons.Outlined.Info, "Über Feierabend", "Version, Lizenz und Quellcode", onClick = openAbout)
    }
}

/** One line on the settings screen: where the backups go and how often. */
private fun backupSummary(dav: WebDavConfig): String {
    if (!dav.isConfigured) return "Noch nicht eingerichtet – sichere deine Daten auf deinem Server oder als Datei"
    val server = runCatching { java.net.URI(dav.url.trim()).host }.getOrNull()?.removePrefix("www.") ?: "deinem Server"
    return when (dav.interval) {
        AutoBackupInterval.OFF -> "Auf $server · nur wenn du es startest"
        AutoBackupInterval.DAILY -> "Jeden Tag automatisch auf $server"
        AutoBackupInterval.WEEKLY -> "Jede Woche automatisch auf $server"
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
}

@Composable
private fun WorkSettingsEditor(saved: WorkSettings, onSave: (WorkSettings) -> Unit) {
    var draft by remember(saved) { mutableStateOf(saved) }
    val texts = remember(saved) {
        mutableStateMapOf<String, String>().apply {
            put(F.DAILY_TARGET, formatHm(saved.dailyTargetMinutes.values.firstOrNull { it > 0 } ?: 0))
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
        val daily = parseHm(texts[F.DAILY_TARGET] ?: "")?.takeIf { it in 0..24 * 60 } ?: return@run null
        draft.copy(
            dailyTargetMinutes = WorkSettings.workweek(daily),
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

    SectionCard("Arbeitszeit") {
        field(F.DAILY_TARGET, "Stunden pro Tag (h:mm)", Modifier.fillMaxWidth())
        val weekly = result?.dailyTargetMinutes?.values?.sum()
        Text(
            "Gilt für Montag bis Freitag, ohne Pause gerechnet – macht ${weekly?.let(::formatHm) ?: "–"} h pro Woche. " +
                "Ein Gleittag zieht genau diese Zeit vom Gleitzeitkonto ab.",
            style = MaterialTheme.typography.bodySmall,
        )
    }

    SectionCard("Feiertage") {
        var expanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Bundesland: ${draft.holidayOptions.state.displayName}")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                FederalState.entries.forEach { st ->
                    DropdownMenuItem(
                        text = { Text(st.displayName) },
                        onClick = {
                            draft = draft.copy(holidayOptions = draft.holidayOptions.copy(state = st))
                            expanded = false
                        },
                    )
                }
            }
        }
        val h = draft.holidayOptions
        SwitchRow("Heiligabend als halber Tag", h.halfDayChristmasEve) {
            draft = draft.copy(holidayOptions = h.copy(halfDayChristmasEve = it))
        }
        SwitchRow("Silvester als halber Tag", h.halfDayNewYearsEve) {
            draft = draft.copy(holidayOptions = h.copy(halfDayNewYearsEve = it))
        }
        if (h.state == FederalState.BY) {
            SwitchRow("Mariä Himmelfahrt (kath. Gemeinde)", h.assumptionBavaria) {
                draft = draft.copy(holidayOptions = h.copy(assumptionBavaria = it))
            }
            SwitchRow("Augsburger Friedensfest", h.augsburgPeaceFestival) {
                draft = draft.copy(holidayOptions = h.copy(augsburgPeaceFestival = it))
            }
        }
        if (h.state == FederalState.SN || h.state == FederalState.TH) {
            SwitchRow("Fronleichnam (regional)", h.corpusChristiRegional) {
                draft = draft.copy(holidayOptions = h.copy(corpusChristiRegional = it))
            }
        }
    }

    SectionCard("Pausen") {
        Text("Pause automatisch abziehen", style = MaterialTheme.typography.labelLarge)
        AutoBreakMode.entries.forEach { m ->
            RadioRow(m.label, draft.autoBreakMode == m) { draft = draft.copy(autoBreakMode = m) }
        }
        if (draft.autoBreakMode == AutoBreakMode.FIXED) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                field(F.AUTO_BREAK_MIN, "Pause (min)", Modifier.weight(1f), KeyboardType.Number)
                field(F.AUTO_BREAK_THRESHOLD, "ab Arbeitszeit (h:mm)", Modifier.weight(1f))
            }
        }
        Text(
            when (draft.autoBreakMode) {
                AutoBreakMode.OFF ->
                    "Es wird nur die Pause abgezogen, die du stempelst oder beim Gehen auswählst."
                AutoBreakMode.FIXED ->
                    "Ab der eingestellten Anwesenheit wird immer mindestens diese Pause abgezogen – " +
                        "auch wenn du weniger oder gar keine Pause gestempelt hast."
                AutoBreakMode.LEGAL ->
                    "Gesetzlich gilt: Ab 6 Stunden sind 30 min Pause Pflicht, ab 9 Stunden 45 min. " +
                        "Hast du weniger Pause gestempelt, zieht die App trotzdem die Pflichtpause ab. " +
                        "Beispiel: 7 Stunden da, 15 min Pause gestempelt → es werden 30 min abgezogen."
            },
            style = MaterialTheme.typography.bodySmall,
        )
        HorizontalDivider()
        Text("Pausen-Auswahl beim Gehen (Minuten)", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(WorkSettings.MAX_BREAK_PRESETS) { i ->
                field(F.breakPreset(i), "Auswahl ${i + 1}", Modifier.weight(1f), KeyboardType.Number)
            }
        }
        Text(
            "Die kannst du beim Ausstempeln antippen. Leere Felder fallen weg.",
            style = MaterialTheme.typography.bodySmall,
        )
    }

    SectionCard("Dienstreisen") {
        SwitchRow("Ohne Stempeln trotzdem Sollzeit gutschreiben", draft.businessTripCreditsTarget) {
            draft = draft.copy(businessTripCreditsTarget = it)
        }
    }

    SectionCard("Urlaub") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            field(F.VACATION_DAYS, "Urlaubstage pro Jahr", Modifier.weight(1f), KeyboardType.Decimal)
            field(F.VACATION_CARRY, "Rest im ersten Jahr", Modifier.weight(1f), KeyboardType.Decimal)
        }
        SwitchRow("Resturlaub ins nächste Jahr mitnehmen", draft.autoCarryOverVacation) {
            draft = draft.copy(autoCarryOverVacation = it)
        }
    }

    SectionCard("Gleitzeitkonto") {
        DateButton("Zeiterfassung ab", draft.trackingStart, Modifier.fillMaxWidth()) {
            draft = draft.copy(trackingStart = it)
        }
        field(F.INITIAL_BALANCE, "Stand zum Start (z. B. +12:30 oder -3:00)", Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            field(F.FLEX_UPPER, "Höchstens + (h:mm)", Modifier.weight(1f))
            field(F.FLEX_LOWER, "Höchstens − (h:mm)", Modifier.weight(1f))
        }
        Text(
            "Gehst du über diese Grenzen, warnt dich die App. Leer lassen, wenn es bei dir keine Grenzen gibt.",
            style = MaterialTheme.typography.bodySmall,
        )
    }

    SectionCard("Erinnerungen") {
        val r = draft.reminders
        SwitchRow("Pause fällig (nach 6 Stunden ohne Pause)", r.breakDue) {
            draft = draft.copy(reminders = r.copy(breakDue = it))
        }
        SwitchRow("Gleich 10 Stunden gearbeitet", r.maxHours) {
            draft = draft.copy(reminders = r.copy(maxHours = it))
        }
        SwitchRow("Abends noch eingestempelt (ab ${Reminders.STILL_CLOCKED_IN_HOUR} Uhr)", r.stillClockedIn) {
            draft = draft.copy(reminders = r.copy(stillClockedIn = it))
        }
        Text(
            "Die App schaut etwa alle 15 Minuten nach. Eine Erinnerung kann also ein paar Minuten später kommen.",
            style = MaterialTheme.typography.bodySmall,
        )
    }

    Button(
        onClick = { result?.let(onSave) },
        enabled = dirty && result != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (result == null) "Da stimmt eine Eingabe nicht" else if (dirty) "Einstellungen speichern" else "Gespeichert")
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
