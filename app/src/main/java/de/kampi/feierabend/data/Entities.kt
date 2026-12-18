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

package de.kampi.feierabend.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.domain.WorkPlace

/**
 * A work interval (clock in → clock out). [date] is the epoch day of the start,
 * [start]/[end] are epoch milliseconds. [end] == null means: still clocked in.
 */
@Serializable
@Entity(tableName = "work_intervals", indices = [Index("date")])
data class WorkInterval(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val start: Long,
    val end: Long?,
)

/** A break. May end in the future if it was booked with a preset length. */
@Serializable
@Entity(tableName = "break_intervals", indices = [Index("date")])
data class BreakInterval(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val start: Long,
    val end: Long?,
)

/** An absence on one day; [fraction] 1.0 = full day, 0.5 = half day. */
@Serializable
@Entity(tableName = "absences", indices = [Index("date")])
data class Absence(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val type: AbsenceType,
    val fraction: Double = 1.0,
    val note: String = "",
)

/** The work place chosen for a day; days without an entry use the weekday default. */
@Serializable
@Entity(tableName = "work_places")
data class DayPlace(
    @PrimaryKey val date: Long,
    val place: WorkPlace,
)
