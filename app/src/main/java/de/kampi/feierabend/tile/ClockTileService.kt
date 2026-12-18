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

package de.kampi.feierabend.tile

import de.kampi.feierabend.R
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import de.kampi.feierabend.Graph
import de.kampi.feierabend.data.ClockState
import de.kampi.feierabend.ui.MainActivity
import de.kampi.feierabend.ui.formatTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Quick settings tile: "Kommen" clocks in right away, "Gehen" opens the app's clock-out dialog
 * (where a break can still be entered).
 */
class ClockTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartListening() {
        refresh()
    }

    override fun onClick() {
        scope.launch {
            if (Graph.time.state() == ClockState.OFF) {
                Graph.time.clockIn()
                Graph.refreshWidgets()
                refresh()
            } else {
                openClockOutDialog()
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refresh() {
        scope.launch {
            val tile = qsTile ?: return@launch
            val open = Graph.time.snapshot().work.lastOrNull { it.end == null }
            tile.state = if (open != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = getString(if (open != null) R.string.clock_out else R.string.clock_in)
            if (Build.VERSION.SDK_INT >= 29) {
                tile.subtitle = open?.let { getString(R.string.tile_since, formatTime(it.start)) } ?: getString(R.string.status_done)
            }
            tile.updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openClockOutDialog() {
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_CLOCK_OUT, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                // Own request code: PendingIntents are shared by request code + target, and the
                // reminder notification uses 0 for the same activity without the clock-out extra.
                PendingIntent.getActivity(this, REQUEST_CLOCK_OUT, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        private const val REQUEST_CLOCK_OUT = 1001

        /** Asks the system to redraw the tile after clocking in or out elsewhere (app, widget). */
        fun requestUpdate(context: Context) {
            requestListeningState(context, ComponentName(context, ClockTileService::class.java))
        }
    }
}
