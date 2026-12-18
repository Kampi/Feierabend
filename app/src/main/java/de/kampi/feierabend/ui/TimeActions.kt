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

import android.net.Uri
import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.data.BreakInterval
import de.kampi.feierabend.data.WorkInterval
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.domain.WorkPlace
import de.kampi.feierabend.domain.WorkSettings
import java.time.LocalDate
import java.time.YearMonth

/**
 * What the screens can ask for. [AppViewModel] does the real work; the Compose previews
 * (see Previews.kt) pass [NoActions], so the screens render without a database.
 */
interface TimeActions {
    fun clockIn() {}
    fun toggleBreak() {}
    fun requestClockOut() {}
    fun saveWork(w: WorkInterval) {}
    fun deleteWork(w: WorkInterval) {}
    fun saveBreak(b: BreakInterval) {}
    fun deleteBreak(b: BreakInterval) {}
    fun setAbsences(days: Map<LocalDate, Double>, type: AbsenceType, note: String) {}
    fun deleteAbsences(list: List<Absence>) {}
    fun saveSettings(s: WorkSettings) {}
    fun exportMonthReport(uri: Uri, month: YearMonth, pdf: Boolean) {}
    fun setPlace(date: LocalDate, place: WorkPlace) {}
    fun exportPlaces(uri: Uri, year: Int) {}
}

/** Does nothing; for previews. */
object NoActions : TimeActions
