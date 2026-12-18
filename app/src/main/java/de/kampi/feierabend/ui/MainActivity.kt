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

import de.kampi.feierabend.ui.screens.SettingsPage
import de.kampi.feierabend.ui.screens.SettingsPageScreen
import androidx.compose.ui.res.stringResource
import de.kampi.feierabend.R
import androidx.annotation.StringRes
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import de.kampi.feierabend.Graph
import kotlinx.coroutines.launch
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import de.kampi.feierabend.ui.screens.AbsenceScreen
import de.kampi.feierabend.ui.screens.AboutScreen
import de.kampi.feierabend.ui.screens.BackupScreen
import de.kampi.feierabend.ui.screens.CalendarScreen
import de.kampi.feierabend.ui.screens.LicenseScreen
import de.kampi.feierabend.ui.screens.ClockOutDialog
import de.kampi.feierabend.ui.screens.DayScreen
import de.kampi.feierabend.ui.screens.MonthScreen
import de.kampi.feierabend.ui.screens.SettingsScreen
import de.kampi.feierabend.ui.screens.TodayScreen
import de.kampi.feierabend.ui.theme.FeierabendTheme
import java.time.LocalDate

/** Sub-screen of the settings. */
private const val BACKUP_ROUTE = "settings/backup"
private const val ABOUT_ROUTE = "settings/about"
private const val FLEX_ROUTE = "settings/flex"
private const val REMINDERS_ROUTE = "settings/reminders"
private const val CALENDAR_ROUTE = "settings/calendar"
private const val LICENSE_ROUTE = "settings/about/license"

private enum class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    TODAY("today", R.string.tab_today, Icons.Filled.Schedule),
    MONTH("month", R.string.tab_month, Icons.Filled.CalendarMonth),
    ABSENCE("absence", R.string.tab_absence, Icons.Filled.BeachAccess),
    SETTINGS("settings", R.string.tab_settings, Icons.Filled.Settings),
}

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        askForNotifications()
        setContent { FeierabendTheme { AppRoot(vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Reminders need the notification permission on Android 13+; the system asks at most twice. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        lifecycleScope.launch {
            if (Graph.settings.current().reminders.any) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** The widget's and the tile's "Gehen" open the app with the clock-out dialog. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_CLOCK_OUT, false) == true) {
            intent.removeExtra(EXTRA_CLOCK_OUT)
            vm.requestClockOut()
        }
    }

    companion object {
        const val EXTRA_CLOCK_OUT = "clock_out"
    }
}

@Composable
private fun AppRoot(vm: AppViewModel = viewModel()) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val state by vm.state.collectAsState()
    val clockOutAt by vm.clockOutAt.collectAsState()
    val s = state
    val at = clockOutAt
    if (s != null && at != null) {
        // Not clocked in (any more), e.g. widget tapped twice: nothing to clock out
        if (s.openWork == null) LaunchedEffect(at) { vm.cancelClockOut() }
        else ClockOutDialog(s, at, onDismiss = vm::cancelClockOut, onConfirm = vm::confirmClockOut)
    }

    val openDay: (LocalDate) -> Unit = { nav.navigate("day/${it.toEpochDay()}") }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route || (tab == Tab.SETTINGS && currentRoute?.startsWith("settings/") == true),
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        // One line also with a larger display size; "Einstellungen" would wrap otherwise
                        label = { Text(stringResource(tab.label), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.TODAY.route, modifier = Modifier.padding(padding)) {
            composable(Tab.TODAY.route) { TodayScreen(vm, openDay) }
            composable(Tab.MONTH.route) { MonthScreen(vm, openDay) }
            composable(Tab.ABSENCE.route) { AbsenceScreen(vm) }
            composable(Tab.SETTINGS.route) {
                SettingsScreen(
                    vm,
                    openBackup = { nav.navigate(BACKUP_ROUTE) },
                    openAbout = { nav.navigate(ABOUT_ROUTE) },
                    openFlex = { nav.navigate(FLEX_ROUTE) },
                    openReminders = { nav.navigate(REMINDERS_ROUTE) },
                    openCalendar = { nav.navigate(CALENDAR_ROUTE) },
                )
            }
            composable(ABOUT_ROUTE) { AboutScreen(onBack = { nav.popBackStack() }, openLicense = { nav.navigate(LICENSE_ROUTE) }) }
            composable(LICENSE_ROUTE) { LicenseScreen(onBack = { nav.popBackStack() }) }
            composable(FLEX_ROUTE) { SettingsPageScreen(vm, SettingsPage.FLEX, onBack = { nav.popBackStack() }) }
            composable(REMINDERS_ROUTE) { SettingsPageScreen(vm, SettingsPage.REMINDERS, onBack = { nav.popBackStack() }) }
            composable(BACKUP_ROUTE) { BackupScreen(vm, onBack = { nav.popBackStack() }) }
            composable(CALENDAR_ROUTE) { CalendarScreen(vm, onBack = { nav.popBackStack() }) }
            composable(
                "day/{epochDay}",
                arguments = listOf(navArgument("epochDay") { type = NavType.LongType }),
            ) { entry ->
                val day = LocalDate.ofEpochDay(entry.arguments?.getLong("epochDay") ?: LocalDate.now().toEpochDay())
                DayScreen(vm, day, onBack = { nav.popBackStack() })
            }
        }
    }
}
