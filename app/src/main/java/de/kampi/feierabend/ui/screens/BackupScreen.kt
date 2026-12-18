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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kampi.feierabend.data.AutoBackupInterval
import de.kampi.feierabend.data.WebDavConfig
import de.kampi.feierabend.ui.AppViewModel
import de.kampi.feierabend.ui.SectionCard

/**
 * Backup & restore, reached from the settings. Each backup target is its own section card,
 * so further targets (or options such as encryption) can be added as new sections.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(vm: AppViewModel, onBack: () -> Unit) {
    val dav by vm.webDav.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Backup & Wiederherstellung") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackupSections(dav, vm)
        }
    }
}

@Composable
private fun BackupSections(saved: WebDavConfig, vm: AppViewModel) {
    var draft by remember(saved) { mutableStateOf(saved) }
    var keepText by remember(saved) { mutableStateOf(saved.keepCount.toString()) }
    // The stored password is never loaded into the UI; this field only holds a NEW password.
    var newPassword by remember(saved) { mutableStateOf("") }
    var backups by remember { mutableStateOf<List<String>?>(null) }
    var confirmRestore by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf<android.net.Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::exportLocal)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        confirmImport = uri
    }

    val effective = draft.copy(keepCount = keepText.toIntOrNull() ?: saved.keepCount)
    val dirty = effective != saved || newPassword.isNotEmpty()

    SectionCard("Backup via WebDAV") {
        OutlinedTextField(
            draft.url, { draft = draft.copy(url = it) },
            label = { Text("WebDAV-URL") },
            placeholder = { Text("https://cloud.example.org/remote.php/dav/files/benutzer/") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        if (draft.url.trim().startsWith("http://")) {
            Text(
                "⚠ Unverschlüsselte Verbindung – Passwort und Daten werden im Klartext übertragen. Nur im eigenen Netz verwenden.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
            )
        }
        OutlinedTextField(draft.username, { draft = draft.copy(username = it) }, label = { Text("Benutzername") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            newPassword, { newPassword = it },
            label = { Text(if (saved.hasPassword) "Neues Passwort (leer = beibehalten)" else "Passwort / App-Passwort") },
            placeholder = { if (saved.hasPassword) Text("•••••••• gespeichert") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        )
        if (saved.hasPassword) {
            TextButton(onClick = { vm.saveWebDav(saved, newPassword = "") }) { Text("Gespeichertes Passwort entfernen") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(draft.folder, { draft = draft.copy(folder = it) }, label = { Text("Ordner") }, singleLine = true, modifier = Modifier.weight(2f))
            OutlinedTextField(
                keepText, { keepText = it }, label = { Text("Behalten") }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        Text("Automatisches Backup", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AutoBackupInterval.entries.forEach { i ->
                FilterChip(selected = draft.interval == i, onClick = { draft = draft.copy(interval = i) }, label = { Text(i.label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { vm.saveWebDav(effective, newPassword.ifEmpty { null }) },
                enabled = dirty, modifier = Modifier.weight(1f),
            ) { Text("Speichern") }
            OutlinedButton(onClick = { vm.testWebDav(effective, newPassword) }, enabled = effective.isConfigured, modifier = Modifier.weight(1f)) { Text("Testen") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = vm::backupNow, enabled = saved.isConfigured && !dirty, modifier = Modifier.weight(1f)) { Text("Jetzt sichern") }
            OutlinedButton(
                onClick = { vm.listBackups { backups = it } },
                enabled = saved.isConfigured && !dirty,
                modifier = Modifier.weight(1f),
            ) { Text("Wiederherstellen") }
        }
        Text(
            "Das Passwort wird mit einem Schlüssel aus dem Android-Keystore verschlüsselt gespeichert, " +
                "nie angezeigt und ist nicht Teil der Sicherung. " +
                "Bei Nextcloud am besten ein App-Passwort verwenden.",
            style = MaterialTheme.typography.bodySmall,
        )
    }

    SectionCard("Lokale Sicherung") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exportLauncher.launch("feierabend-backup.json") }, modifier = Modifier.weight(1f)) { Text("Exportieren") }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }, modifier = Modifier.weight(1f)) { Text("Importieren") }
        }
    }

    backups?.let { list ->
        AlertDialog(
            onDismissRequest = { backups = null },
            title = { Text("Sicherung wählen") },
            text = {
                if (list.isEmpty()) Text("Keine Sicherungen gefunden.")
                else LazyColumn {
                    items(list) { name ->
                        Text(
                            name.substringAfter('-').removeSuffix(".json"),
                            Modifier.fillMaxWidth().clickable { confirmRestore = name; backups = null }.padding(vertical = 12.dp),
                        )
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { backups = null }) { Text("Schließen") } },
        )
    }
    confirmRestore?.let { name ->
        ConfirmReplaceDialog(name, onDismiss = { confirmRestore = null }) { vm.restore(name); confirmRestore = null }
    }
    confirmImport?.let { uri ->
        ConfirmReplaceDialog("die gewählte Datei", onDismiss = { confirmImport = null }) { vm.importLocal(uri); confirmImport = null }
    }
}

@Composable
private fun ConfirmReplaceDialog(what: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daten ersetzen?") },
        text = { Text("Alle Buchungen, Abwesenheiten und Einstellungen werden durch $what ersetzt. Das kann nicht rückgängig gemacht werden.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Ersetzen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

