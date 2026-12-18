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

package de.kampi.feierabend.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.kampi.feierabend.data.CalDavConfig
import de.kampi.feierabend.data.WebDavConfig
import de.kampi.feierabend.ui.screens.CalendarContent
import de.kampi.feierabend.ui.screens.AboutScreen
import de.kampi.feierabend.ui.screens.AbsenceContent
import de.kampi.feierabend.ui.screens.ClockOutDialog
import de.kampi.feierabend.ui.screens.DayContent
import de.kampi.feierabend.ui.screens.MonthContent
import de.kampi.feierabend.ui.screens.SettingsContent
import de.kampi.feierabend.ui.screens.SettingsPage
import de.kampi.feierabend.ui.screens.SettingsPageContent
import de.kampi.feierabend.ui.screens.TodayContent
import de.kampi.feierabend.ui.theme.FeierabendTheme

/*
 * Compose previews of all screens with the made-up data from [PreviewData]. Android Studio shows
 * them in the split or design view of this file, in German and English; nothing here runs in
 * the app. The widget has its own preview in widget/WidgetPreview.kt.
 */

/** Every preview in German and English, on a phone-sized canvas. */
@Preview(name = "Deutsch", locale = "de", showBackground = true, showSystemUi = true, device = "id:pixel_7")
@Preview(name = "English", locale = "en", showBackground = true, showSystemUi = true, device = "id:pixel_7")
annotation class ScreenPreviews

@Composable
private fun PreviewFrame(content: @Composable () -> Unit) {
    FeierabendTheme { Surface { content() } }
}

@ScreenPreviews
@Composable
private fun TodayPreview() = PreviewFrame { TodayContent(PreviewData.state(), NoActions, openDay = {}) }

@ScreenPreviews
@Composable
private fun ClockOutPreview() = PreviewFrame {
    TodayContent(PreviewData.state(), NoActions, openDay = {})
    ClockOutDialog(PreviewData.state(), PreviewData.now, onDismiss = {}, onConfirm = {})
}

@ScreenPreviews
@Composable
private fun MonthPreview() = PreviewFrame { MonthContent(PreviewData.state(), NoActions, openDay = {}) }

@ScreenPreviews
@Composable
private fun DayPreview() = PreviewFrame {
    DayContent(PreviewData.state(), NoActions, PreviewData.today.minusDays(1).let {
        // The last workday before today
        var d = it
        while (d.dayOfWeek.value > 5) d = d.minusDays(1)
        d
    }, onBack = {})
}

@ScreenPreviews
@Composable
private fun AbsencePreview() = PreviewFrame { AbsenceContent(PreviewData.state(), NoActions) }

@ScreenPreviews
@Composable
private fun SettingsPreview() = PreviewFrame {
    SettingsContent(
        PreviewData.state(), WebDavConfig(), CalDavConfig(url = "https://cloud.example.org/remote.php/dav/calendars/me/absences/"), NoActions,
        openBackup = {}, openAbout = {}, openFlex = {}, openReminders = {}, openCalendar = {},
    )
}

@ScreenPreviews
@Composable
private fun FlexSettingsPreview() = PreviewFrame { SettingsPageContent(PreviewData.state(), NoActions, SettingsPage.FLEX, onBack = {}) }

@ScreenPreviews
@Composable
private fun ReminderSettingsPreview() = PreviewFrame { SettingsPageContent(PreviewData.state(), NoActions, SettingsPage.REMINDERS, onBack = {}) }

@ScreenPreviews
@Composable
private fun CalendarPreview() = PreviewFrame {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CalendarContent(
            CalDavConfig(
                url = "https://cloud.example.org/remote.php/dav/calendars/me/absences/",
                username = "me", hasPassword = true, lastSync = PreviewData.now, lastCount = 7,
            ),
            onSave = { _, _ -> }, onTest = { _, _ -> }, onSyncNow = {},
        )
    }
}

@ScreenPreviews
@Composable
private fun AboutPreview() = PreviewFrame { AboutScreen(onBack = {}, openLicense = {}) }
