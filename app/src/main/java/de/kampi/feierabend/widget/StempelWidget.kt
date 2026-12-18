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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Box
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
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
internal fun WidgetContent(settings: WorkSettings, data: TimeData, now: Long = System.currentTimeMillis()) {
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
    val context = LocalContext.current
    fun t(id: Int, vararg args: Any) = context.getString(id, *args)
    val konto = t(R.string.widget_balance, formatSigned(balance))
    // Two short lines next to the buttons, so the widget fits into one row of the home screen
    // Each line holds about 25 characters next to the buttons on a 4-column widget
    val (line1, line2) = when (state) {
        ClockState.OFF ->
            if (day.grossMinutes > 0) t(R.string.widget_done, formatHm(day.netWorkMinutes)) to konto
            else t(R.string.widget_not_clocked_in) to konto
        ClockState.WORKING -> "${formatHm(day.netWorkMinutes)} h · $konto" to (
            t(R.string.widget_since, openSince?.let(::formatTime) ?: "–") + " · " + when (left) {
                null -> t(R.string.widget_running)
                0 -> t(R.string.widget_target_reached)
                else -> t(R.string.widget_until, formatTime(now + left * 60_000L))
            }
            )
        ClockState.ON_BREAK -> (
            activeBreak?.end?.let { t(R.string.status_break_until, formatTime(it)) } ?: t(R.string.status_break_since, activeBreak?.start?.let(::formatTime) ?: "–")
            ) to "${formatHm(day.netWorkMinutes)} h · $konto"
    }

    // Keep the worked time and balance running while clocked in
    val clockedIn = state != ClockState.OFF
    LaunchedEffect(clockedIn) {
        if (clockedIn) WidgetTicker.start(context) else WidgetTicker.stop(context)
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
            Spacer(GlanceModifier.width(8.dp))
            WidgetButton(
                icon = R.drawable.ic_widget_clock_in,
                description = t(R.string.clock_in),
                onClick = actionRunCallback<ClockInAction>(),
                enabled = state == ClockState.OFF,
                background = clockInGreen,
                content = onStrongColor,
            )
            Spacer(GlanceModifier.width(4.dp))
            WidgetButton(
                icon = if (state == ClockState.ON_BREAK) R.drawable.ic_widget_resume else R.drawable.ic_widget_break,
                description = t(if (state == ClockState.ON_BREAK) R.string.resume else R.string.break_label),
                onClick = actionRunCallback<BreakAction>(),
                enabled = state != ClockState.OFF,
                background = GlanceTheme.colors.secondaryContainer,
                content = GlanceTheme.colors.onSecondaryContainer,
            )
            Spacer(GlanceModifier.width(4.dp))
            WidgetButton(
                icon = R.drawable.ic_widget_clock_out,
                description = t(R.string.clock_out),
                // Opens the app's clock-out dialog, where a break can still be entered
                onClick = actionStartActivity<MainActivity>(actionParametersOf(clockOutKey to true)),
                enabled = state != ClockState.OFF,
                background = clockOutRed,
                content = onStrongColor,
            )
        }
    }
}

// Kommen green and Gehen red, so the two are easy to tell apart at a glance
private val clockInGreen = ColorProvider(day = Color(0xFF2E7D32), night = Color(0xFF66BB6A))
private val clockOutRed = ColorProvider(day = Color(0xFFC62828), night = Color(0xFFEF5350))
private val onStrongColor = ColorProvider(day = Color.White, night = Color(0xFF10141A))

/**
 * Round icon button. Glance's CircleIconButton is 52 dp wide and keeps its colour when disabled;
 * this one is smaller, so the texts fit, and turns grey when it cannot be used.
 */
@Composable
private fun WidgetButton(
    icon: Int,
    description: String,
    onClick: Action,
    enabled: Boolean,
    background: ColorProvider,
    content: ColorProvider,
) {
    var modifier = GlanceModifier.size(40.dp)
        .cornerRadius(20.dp)
        .background(if (enabled) background else GlanceTheme.colors.surfaceVariant)
    if (enabled) modifier = modifier.clickable(onClick)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = description,
            modifier = GlanceModifier.size(20.dp),
            colorFilter = ColorFilter.tint(if (enabled) content else GlanceTheme.colors.outline),
        )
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

    // Last widget removed: nothing left to refresh
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetTicker.stop(context)
    }
}
