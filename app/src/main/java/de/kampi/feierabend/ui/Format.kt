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

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

/** German dates (18.12.2026) in German, ISO-like dates (2026-12-18) in every other language. */
private val isGerman: Boolean get() = Locale.getDefault().language == "de"
private val dateFmt get() = DateTimeFormatter.ofPattern(if (isGerman) "dd.MM.yyyy" else "yyyy-MM-dd")
private val shortDateFmt get() = DateTimeFormatter.ofPattern(if (isGerman) "dd.MM." else "MM-dd")

/** 450 → "7:30" */
fun formatHm(minutes: Int): String {
    val m = abs(minutes)
    return (if (minutes < 0) "−" else "") + "%d:%02d".format(m / 60, m % 60)
}

/** 75 → "+1:15", -30 → "−0:30" */
/** "+1:30", "−0:45", and plain "0:00" without a sign. */
fun formatSigned(minutes: Int): String = if (minutes > 0) "+" + formatHm(minutes) else formatHm(minutes)

fun formatTime(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFmt)
fun formatDate(d: LocalDate): String = d.format(dateFmt)
fun formatShortDate(d: LocalDate): String = d.format(shortDateFmt)
fun weekdayShort(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).removeSuffix(".")
fun weekdayLong(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
fun monthName(m: java.time.Month): String = m.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
fun formatDays(days: Double): String = if (days % 1.0 == 0.0) days.toInt().toString() else "%.1f".format(Locale.getDefault(), days)

/** Parses "7:30", "7.5", "7,5" or "450m" into minutes. A leading "-" makes the value negative. */
fun parseHm(text: String): Int? {
    val t = text.trim().replace('−', '-')
    if (t.isEmpty()) return null
    val neg = t.startsWith("-")
    val body = t.removePrefix("-").removePrefix("+").trim()
    val minutes = when {
        body.endsWith("m") -> body.dropLast(1).trim().toIntOrNull()
        ':' in body -> {
            val (h, m) = body.split(':', limit = 2)
            val hh = h.toIntOrNull() ?: return null
            val mm = m.toIntOrNull() ?: return null
            if (mm !in 0..59) return null
            hh * 60 + mm
        }
        else -> body.replace(',', '.').toDoubleOrNull()?.let { (it * 60).toInt() }
    } ?: return null
    return if (neg) -minutes else minutes
}

fun millisAt(date: LocalDate, time: LocalTime): Long =
    date.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun localTimeOf(millis: Long): LocalTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
