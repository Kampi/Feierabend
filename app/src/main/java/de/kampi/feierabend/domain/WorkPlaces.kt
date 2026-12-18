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

package de.kampi.feierabend.domain

import de.kampi.feierabend.data.TimeData
import java.time.LocalDate

/** A day with stamped work and where it was spent. */
data class PlaceDay(val date: LocalDate, val place: WorkPlace, val chosen: Boolean)

/**
 * Office and home office days for the tax return: every day with stamped work counts once,
 * at the place chosen for it or the default of its weekday ([WorkSettings.placeOn]).
 */
object WorkPlaces {
    fun days(from: LocalDate, to: LocalDate, data: TimeData, settings: WorkSettings): List<PlaceDay> =
        data.work.asSequence()
            .filter { it.end == null || it.end > it.start }
            .map { it.date }.distinct().sorted()
            .map { LocalDate.ofEpochDay(it) }
            .filter { !it.isBefore(from) && !it.isAfter(to) }
            .map { d -> data.placeByDay[d.toEpochDay()].let { PlaceDay(d, settings.placeOn(d, it), it != null) } }
            .toList()

    fun count(from: LocalDate, to: LocalDate, data: TimeData, settings: WorkSettings): Map<WorkPlace, Int> {
        val counts = days(from, to, data, settings).groupingBy { it.place }.eachCount()
        return WorkPlace.entries.associateWith { counts[it] ?: 0 }
    }
}
