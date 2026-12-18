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

import androidx.compose.foundation.layout.heightIn
import de.kampi.feierabend.ui.PasswordField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import de.kampi.feierabend.calendar.DavCalendar
import androidx.compose.material3.ListItem
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kampi.feierabend.R
import de.kampi.feierabend.data.CalDavConfig
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.ui.AppViewModel
import de.kampi.feierabend.ui.SectionCard
import de.kampi.feierabend.ui.formatDate
import de.kampi.feierabend.ui.formatTime
import java.time.Instant
import java.time.ZoneId

/** CalDAV calendar that receives the absences, reached from the settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(vm: AppViewModel, onBack: () -> Unit) {
    val saved by vm.calDav.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.calendar_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CalendarContent(
                saved,
                onSave = vm::saveCalDav,
                onTest = vm::testCalDav,
                onFind = vm::findCalendars,
                onSyncNow = vm::syncCalendarNow,
            )
        }
    }
}

/** The calendar settings without the view model, so previews can show them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarContent(
    saved: CalDavConfig,
    onSave: (CalDavConfig, newPassword: String?) -> Unit,
    onTest: (CalDavConfig, newPassword: String) -> Unit,
    onSyncNow: () -> Unit,
    onFind: (CalDavConfig, newPassword: String, onResult: (List<DavCalendar>) -> Unit) -> Unit = { _, _, _ -> },
) {
    var found by remember { mutableStateOf<List<DavCalendar>?>(null) }
    val settings = saved.withoutStatus()
    var draft by remember(settings) { mutableStateOf(settings) }
    // The stored password is never loaded into the UI; this field only holds a NEW password.
    var newPassword by remember(settings) { mutableStateOf("") }
    val dirty = draft != settings || newPassword.isNotEmpty()

    SectionCard(stringResource(R.string.calendar_section)) {
        OutlinedTextField(
            draft.url, { draft = draft.copy(url = it) },
            label = { Text(stringResource(R.string.calendar_url)) },
            placeholder = { Text(stringResource(R.string.calendar_url_placeholder)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        if (draft.url.trim().startsWith("http://")) {
            Text("⚠ " + stringResource(R.string.backup_http_warning), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Text(stringResource(R.string.calendar_url_hint), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            draft.username, { draft = draft.copy(username = it) },
            label = { Text(stringResource(R.string.backup_username)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        PasswordField(
            newPassword, { newPassword = it },
            label = stringResource(if (saved.hasPassword) R.string.backup_new_password else R.string.backup_password),
            placeholder = if (saved.hasPassword) "•••••••• " + stringResource(R.string.backup_password_saved) else null,
        )
        if (saved.hasPassword) {
            TextButton(onClick = { onSave(settings, "") }) { Text(stringResource(R.string.backup_remove_password)) }
        }
        OutlinedButton(
            onClick = { onFind(draft, newPassword) { found = it } },
            enabled = draft.url.isNotBlank() && draft.username.isNotBlank() && (saved.hasPassword || newPassword.isNotEmpty()),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.calendar_find))
        }

        Text(stringResource(R.string.calendar_types), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AbsenceType.entries.forEach { type ->
                FilterChip(
                    selected = type in draft.types,
                    onClick = { draft = draft.copy(types = if (type in draft.types) draft.types - type else draft.types + type) },
                    label = { Text(stringResource(type.label)) },
                )
            }
        }
        Text(stringResource(R.string.calendar_types_hint), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            draft.name, { draft = draft.copy(name = it) },
            label = { Text(stringResource(R.string.calendar_name)) },
            placeholder = { Text(stringResource(R.string.calendar_name_placeholder)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.calendar_name_hint, calendarTitle(draft.name, stringResource(AbsenceType.VACATION.label))),
            style = MaterialTheme.typography.bodySmall,
        )
        if (AbsenceType.SICK in draft.types) {
            Text(stringResource(R.string.calendar_sick_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onSave(draft, newPassword.ifEmpty { null }) }, enabled = dirty, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.save))
            }
            OutlinedButton(onClick = { onTest(draft, newPassword) }, enabled = draft.url.isNotBlank(), modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.backup_test))
            }
        }
        OutlinedButton(onClick = onSyncNow, enabled = saved.isConfigured && !dirty, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.calendar_sync_now))
        }
        CalendarStatus(saved)
    }

    found?.let { list ->
        AlertDialog(
            onDismissRequest = { found = null },
            title = { Text(stringResource(R.string.calendar_pick_title)) },
            text = {
                // Accounts can have many calendars: the list scrolls inside the dialog
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    list.forEach { cal ->
                        ListItem(
                            headlineContent = { Text(cal.name) },
                            supportingContent = { Text(cal.url, style = MaterialTheme.typography.bodySmall) },
                            modifier = Modifier.clickable { draft = draft.copy(url = cal.url); found = null },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { found = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun CalendarStatus(c: CalDavConfig) {
    val style = MaterialTheme.typography.bodySmall
    c.lastError?.let {
        Text(stringResource(R.string.calendar_last_error, it), style = style, color = MaterialTheme.colorScheme.error)
    }
    val last = c.lastSync
    if (last != null) {
        val date = Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate()
        val text = "${formatDate(date)} ${formatTime(last)} · " + pluralStringResource(R.plurals.calendar_entries, c.lastCount, c.lastCount)
        Text(stringResource(R.string.calendar_last_sync, text), style = style)
    } else if (c.lastError == null && c.isConfigured) {
        Text(stringResource(R.string.calendar_never), style = style)
    }
}

/** The title an entry gets in the calendar, for the example under the name field. */
@Composable
private fun calendarTitle(name: String, title: String) =
    if (name.isBlank()) title else stringResource(R.string.calendar_title_with_name, name.trim(), title)
