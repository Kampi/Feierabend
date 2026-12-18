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

package de.kampi.feierabend.calendar

import de.kampi.feierabend.data.Absence
import de.kampi.feierabend.domain.AbsenceType
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * One all-day calendar entry: a run of absence days of the same kind. Days off in between
 * (weekends, holidays) do not split a run, so two weeks of vacation become one entry.
 *
 * [summary] is the title as shown in the calendar. It is part of [uid], so a changed title
 * (e.g. another app language) replaces the entry instead of leaving an old one behind.
 */
data class CalendarEvent(
    val type: AbsenceType,
    val first: LocalDate,
    val last: LocalDate,
    val half: Boolean,
    val note: String,
    val summary: String,
) {
    /** Stable id from the content; also the file name on the server (with ".ics"). */
    val uid: String by lazy {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(listOf(type.name, first, last, half, note, summary).joinToString("\u0000").toByteArray())
            .take(6).joinToString("") { "%02x".format(it) }
        "$PREFIX$first-${type.name.lowercase()}-$hash"
    }

    val fileName: String get() = "$uid.ics"

    companion object {
        /** Every file Feierabend writes starts with this; other entries in the calendar are never touched. */
        const val PREFIX = "feierabend-"
    }
}

object CalendarEvents {

    /**
     * Groups [absences] of the chosen [types] into calendar entries. [isWorkday] tells which
     * days need an absence at all; only those may break a run. [title] gives the entry's title.
     */
    fun build(
        absences: List<Absence>,
        types: Set<AbsenceType>,
        isWorkday: (LocalDate) -> Boolean,
        title: (AbsenceType, half: Boolean) -> String,
    ): List<CalendarEvent> {
        data class Key(val type: AbsenceType, val half: Boolean, val note: String)

        val result = ArrayList<CalendarEvent>()
        absences.filter { it.type in types }
            .map { Key(it.type, it.fraction < 1.0, it.note.trim()) to LocalDate.ofEpochDay(it.date) }
            .groupBy({ it.first }, { it.second })
            .forEach { (key, dates) ->
                val sorted = dates.distinct().sorted()
                var first = sorted.first()
                var last = first
                for (d in sorted.drop(1)) {
                    val gapHasWorkday = generateSequence(last.plusDays(1)) { it.plusDays(1) }
                        .takeWhile { it.isBefore(d) }
                        .any(isWorkday)
                    if (gapHasWorkday) {
                        result += CalendarEvent(key.type, first, last, key.half, key.note, title(key.type, key.half))
                        first = d
                    }
                    last = d
                }
                result += CalendarEvent(key.type, first, last, key.half, key.note, title(key.type, key.half))
            }
        return result.sortedWith(compareBy({ it.first }, { it.type }))
    }

    private val dateFmt = DateTimeFormatter.BASIC_ISO_DATE
    private val stampFmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    /** The entry as an iCalendar file (RFC 5545): one all-day VEVENT, CRLF line endings. */
    fun ics(e: CalendarEvent, stamp: Instant = Instant.now()): String {
        val lines = buildList {
            add("BEGIN:VCALENDAR")
            add("VERSION:2.0")
            add("PRODID:-//Feierabend//Zeiterfassung//DE")
            add("BEGIN:VEVENT")
            add("UID:${e.uid}")
            add("DTSTAMP:${stampFmt.format(stamp)}")
            add("DTSTART;VALUE=DATE:${e.first.format(dateFmt)}")
            // DTEND of an all-day event is the day after the last one
            add("DTEND;VALUE=DATE:${e.last.plusDays(1).format(dateFmt)}")
            add("SUMMARY:${escape(e.summary)}")
            if (e.note.isNotEmpty()) add("DESCRIPTION:${escape(e.note)}")
            add("CATEGORIES:Feierabend")
            add("TRANSP:OPAQUE")
            add("END:VEVENT")
            add("END:VCALENDAR")
        }
        return lines.joinToString("") { fold(it) + "\r\n" }
    }

    /** Escapes text values (RFC 5545 3.3.11). */
    internal fun escape(text: String): String = text
        .replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
        .replace("\r\n", "\\n").replace("\n", "\\n").replace("\r", "")

    /** Folds lines longer than 75 octets (RFC 5545 3.1), without splitting UTF-8 characters. */
    internal fun fold(line: String): String {
        val out = StringBuilder()
        var octets = 0
        var limit = 75
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val chars = Character.charCount(cp)
            val size = String(Character.toChars(cp)).toByteArray().size
            if (octets + size > limit) {
                out.append("\r\n ")
                octets = 0
                limit = 74 // the leading space counts
            }
            out.append(line, i, i + chars)
            octets += size
            i += chars
        }
        return out.toString()
    }

    /** What to upload and what to delete so the calendar holds exactly [wanted]. */
    fun plan(existing: Set<String>, wanted: Collection<CalendarEvent>): Pair<List<CalendarEvent>, List<String>> {
        val ours = existing.filter { it.startsWith(CalendarEvent.PREFIX) && it.endsWith(".ics") }.toSet()
        val wantedNames = wanted.associateBy { it.fileName }
        return wanted.filter { it.fileName !in ours } to ours.filter { it !in wantedNames }.sorted()
    }
}
