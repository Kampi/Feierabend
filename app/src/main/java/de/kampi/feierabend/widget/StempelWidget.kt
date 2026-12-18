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

package de.kampi.feierabend.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.components.CircleIconButton
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import de.kampi.feierabend.Graph
import de.kampi.feierabend.R
import de.kampi.feierabend.data.ClockState
import de.kampi.feierabend.data.TimeData
import de.kampi.feierabend.domain.WorkSettings
import de.kampi.feierabend.domain.Holidays
import de.kampi.feierabend.domain.TimeCalculator
import de.kampi.feierabend.domain.WorkRules
import de.kampi.feierabend.ui.MainActivity
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatSigned
import de.kampi.feierabend.ui.formatTime
import java.time.LocalDate

class StempelWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialSettings = Graph.settings.current()
        val initialData = Graph.time.snapshot()

        provideContent {
            // Observe the data: a Glance session stays alive after a click, and values read once
            // before provideContent would keep showing the old state (and the wrong enabled buttons).
            val settings by Graph.settings.workSettings.collectAsState(initialSettings)
            val data by Graph.time.data.collectAsState(initialData)
            WidgetContent(settings, data)
        }
    }
}

@Composable
private fun WidgetContent(settings: WorkSettings, data: TimeData) {
    val now = System.currentTimeMillis()
    val today = LocalDate.now()
    val key = today.toEpochDay()
    val calc = TimeCalculator(settings)
    val day = calc.summarizeDay(
        today,
        Holidays.forRange(today, today, settings.holidayOptions)[today],
        data.work.filter { it.date == key },
        data.breaks.filter { it.date == key },
        data.absences.filter { it.date == key },
        now,
    )
    val balance = calc.balance(today, data.work, data.breaks, data.absences, now)
    val openSince = data.work.lastOrNull { it.end == null }?.start
    val activeBreak = data.breaks.lastOrNull { (it.end == null || it.end > now) && it.start <= now }
    // Same rule as TimeRepository.state()
    val state = when {
        openSince == null -> ClockState.OFF
        activeBreak != null -> ClockState.ON_BREAK
        else -> ClockState.WORKING
    }

    val left = WorkRules.minutesUntilTarget(day, calc)
    val konto = "Konto ${formatSigned(balance)}"
    // Two short lines next to the buttons, so the widget fits into one row of the home screen
    val (line1, line2) = when (state) {
        ClockState.OFF ->
            if (day.grossMinutes > 0) "Feierabend ✓ ${formatHm(day.netWorkMinutes)} h" to konto
            else "Nicht eingestempelt" to konto
        ClockState.WORKING -> "Seit ${openSince?.let(::formatTime) ?: "–"} · ${formatHm(day.netWorkMinutes)} h" to when (left) {
            null -> konto
            0 -> "Soll erreicht ✓ · $konto"
            else -> "Feierabend ${formatTime(now + left * 60_000L)} · $konto"
        }
        ClockState.ON_BREAK -> (
            "Pause " + (activeBreak?.end?.let { "bis ${formatTime(it)}" } ?: "seit ${activeBreak?.start?.let(::formatTime)}")
            ) to "${formatHm(day.netWorkMinutes)} / ${formatHm(day.targetMinutes)} h · $konto"
    }

    GlanceTheme {
        Row(
            modifier = GlanceModifier.fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                Text(
                    line1,
                    style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, color = GlanceTheme.colors.onSurface),
                    maxLines = 1,
                )
                Text(
                    line2,
                    style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant),
                    maxLines = 1,
                )
            }
            CircleIconButton(
                imageProvider = ImageProvider(R.drawable.ic_widget_clock_in),
                contentDescription = "Kommen",
                onClick = actionRunCallback<ClockInAction>(),
                enabled = state == ClockState.OFF,
                backgroundColor = GlanceTheme.colors.primary,
                contentColor = GlanceTheme.colors.onPrimary,
            )
            Spacer(GlanceModifier.width(6.dp))
            CircleIconButton(
                imageProvider = ImageProvider(
                    if (state == ClockState.ON_BREAK) R.drawable.ic_widget_resume else R.drawable.ic_widget_break,
                ),
                contentDescription = if (state == ClockState.ON_BREAK) "Weiter" else "Pause",
                onClick = actionRunCallback<BreakAction>(),
                enabled = state != ClockState.OFF,
                backgroundColor = GlanceTheme.colors.secondaryContainer,
                contentColor = GlanceTheme.colors.onSecondaryContainer,
            )
            Spacer(GlanceModifier.width(6.dp))
            CircleIconButton(
                imageProvider = ImageProvider(R.drawable.ic_widget_clock_out),
                contentDescription = "Gehen",
                // Opens the app's clock-out dialog, where a break can still be entered
                onClick = actionStartActivity<MainActivity>(actionParametersOf(clockOutKey to true)),
                enabled = state != ClockState.OFF,
                backgroundColor = GlanceTheme.colors.tertiaryContainer,
                contentColor = GlanceTheme.colors.onTertiaryContainer,
            )
        }
    }
}

class ClockInAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Graph.time.clockIn()
        StempelWidget().updateAll(context)
    }
}

private val clockOutKey = ActionParameters.Key<Boolean>(MainActivity.EXTRA_CLOCK_OUT)

class BreakAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Graph.time.toggleBreak()
        StempelWidget().updateAll(context)
    }
}

class StempelWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StempelWidget()
}
