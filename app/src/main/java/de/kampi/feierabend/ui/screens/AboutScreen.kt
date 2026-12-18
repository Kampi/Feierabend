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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.kampi.feierabend.R
import de.kampi.feierabend.ui.SectionCard

private const val REPO_URL = "https://github.com/Kampi/Feierabend"

/** Libraries shipped in the APK, with their licenses (Apache 2.0 asks for attribution). */
private val LIBRARIES = listOf(
    "AndroidX (Compose, Room, WorkManager, Glance, DataStore …)" to "Apache 2.0",
    "Kotlin & kotlinx.serialization" to "Apache 2.0",
    "OkHttp" to "Apache 2.0",
    "Material Icons (Icons & App-Icon)" to "Apache 2.0",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit, openLicense: () -> Unit) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Über Feierabend") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Text("Feierabend", style = MaterialTheme.typography.headlineSmall)
                Text("Zeiterfassung & Gleitzeit · Version $version", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Deine Stempeluhr für Kommen, Pause und Gehen – mit Gleitzeitkonto, Urlaub und Feiertagen. " +
                        "Ohne Werbung, ohne Tracking, ohne Konto. Deine Daten bleiben auf deinem Handy " +
                        "oder auf deinem eigenen WebDAV-Server.",
                )
                Text("© 2026 Daniel Kampert", style = MaterialTheme.typography.bodySmall)
            }

            SectionCard("Quellcode") {
                Text("Feierabend ist Open Source. Den Code, alle Versionen und den Changelog findest du auf GitHub.")
                LinkRow(Icons.Outlined.Code, "Projekt auf GitHub", REPO_URL.removePrefix("https://")) {
                    uri.openUri(REPO_URL)
                }
                LinkRow(Icons.Outlined.BugReport, "Fehler melden oder Idee vorschlagen", "GitHub Issues") {
                    uri.openUri("$REPO_URL/issues")
                }
                LinkRow(Icons.Outlined.FavoriteBorder, "Projekt unterstützen", "GitHub Sponsors") {
                    uri.openUri("https://github.com/sponsors/Kampi")
                }
            }

            SectionCard("Lizenz") {
                Text(
                    "Feierabend ist freie Software unter der GNU General Public License, Version 3 oder später. " +
                        "Du darfst die App nutzen, weitergeben und verändern. Wenn du eine veränderte Version " +
                        "weitergibst, muss sie ebenfalls unter der GPL stehen. Die App kommt ohne jede Garantie.",
                )
                LinkRow(Icons.Outlined.Gavel, "Lizenztext lesen", "GNU GPL v3", external = false, onClick = openLicense)
            }

            SectionCard("Verwendete Bibliotheken") {
                LIBRARIES.forEachIndexed { i, (name, license) ->
                    if (i > 0) HorizontalDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(name, Modifier.weight(1f))
                        Text(license, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, external: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, color = MaterialTheme.colorScheme.primary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            if (external) Icons.AutoMirrored.Filled.OpenInNew else Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = if (external) "Öffnet im Browser" else null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicenseScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val text = remember {
        context.resources.openRawResource(R.raw.license).bufferedReader().use { it.readText() }
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Lizenz") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") } },
        )
        SelectionContainer {
            Text(
                text,
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
