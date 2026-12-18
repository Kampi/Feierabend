/*
 * Feierabend – Zeiterfassung & Gleitzeit
 * Copyright (C) 2026 Daniel Kampert
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package de.kampi.feierabend

import android.content.Context
import androidx.annotation.StringRes

/**
 * Looks up translated texts outside of Compose, e.g. for the PDF report, notifications and
 * messages. Code that has to run in plain unit tests receives this instead of a Context.
 */
fun interface Texts {
    fun get(@StringRes id: Int, vararg args: Any): String
}

class AndroidTexts(private val context: Context) : Texts {
    override fun get(id: Int, vararg args: Any): String = context.getString(id, *args)
}
