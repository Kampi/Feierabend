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

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TimeDao {
    // --- Work intervals ---
    @Query("SELECT * FROM work_intervals ORDER BY start")
    fun observeWork(): Flow<List<WorkInterval>>

    @Query("SELECT * FROM work_intervals ORDER BY start")
    suspend fun allWork(): List<WorkInterval>

    @Query("SELECT * FROM work_intervals WHERE `end` IS NULL ORDER BY start DESC LIMIT 1")
    suspend fun openWork(): WorkInterval?

    @Insert suspend fun insertWork(w: WorkInterval)
    @Update suspend fun updateWork(w: WorkInterval)
    @Delete suspend fun deleteWork(w: WorkInterval)

    // --- Breaks ---
    @Query("SELECT * FROM break_intervals ORDER BY start")
    fun observeBreaks(): Flow<List<BreakInterval>>

    @Query("SELECT * FROM break_intervals ORDER BY start")
    suspend fun allBreaks(): List<BreakInterval>

    @Query("SELECT * FROM break_intervals WHERE `end` IS NULL OR `end` > :now ORDER BY start DESC LIMIT 1")
    suspend fun activeBreak(now: Long): BreakInterval?

    @Insert suspend fun insertBreak(b: BreakInterval)
    @Update suspend fun updateBreak(b: BreakInterval)
    @Delete suspend fun deleteBreak(b: BreakInterval)

    // --- Absences ---
    @Query("SELECT * FROM absences ORDER BY date")
    fun observeAbsences(): Flow<List<Absence>>

    @Query("SELECT * FROM absences ORDER BY date")
    suspend fun allAbsences(): List<Absence>

    @Insert suspend fun insertAbsences(a: List<Absence>)
    @Delete suspend fun deleteAbsence(a: Absence)

    @Query("DELETE FROM absences WHERE date = :date")
    suspend fun deleteAbsencesOn(date: Long)

    // --- Work places ---
    @Query("SELECT * FROM work_places ORDER BY date")
    fun observePlaces(): Flow<List<DayPlace>>

    @Query("SELECT * FROM work_places ORDER BY date")
    suspend fun allPlaces(): List<DayPlace>

    @Upsert suspend fun upsertPlace(p: DayPlace)

    // --- Restore ---
    @Query("DELETE FROM work_intervals") suspend fun clearWork()
    @Query("DELETE FROM break_intervals") suspend fun clearBreaks()
    @Query("DELETE FROM absences") suspend fun clearAbsences()
    @Query("DELETE FROM work_places") suspend fun clearPlaces()
    @Insert suspend fun insertAllPlaces(p: List<DayPlace>)
    @Insert suspend fun insertAllWork(w: List<WorkInterval>)
    @Insert suspend fun insertAllBreaks(b: List<BreakInterval>)
}
