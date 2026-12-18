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

package de.kampi.feierabend.report

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import de.kampi.feierabend.domain.AbsenceType
import de.kampi.feierabend.domain.DaySummary
import de.kampi.feierabend.domain.WorkPlace
import de.kampi.feierabend.R
import de.kampi.feierabend.Texts
import de.kampi.feierabend.ui.monthName
import de.kampi.feierabend.ui.formatDays
import de.kampi.feierabend.ui.formatHm
import de.kampi.feierabend.ui.formatShortDate
import de.kampi.feierabend.ui.formatSigned
import de.kampi.feierabend.ui.weekdayShort
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Monthly time sheet (Arbeitszeitnachweis) as CSV or PDF. */
class MonthReport(
    val month: YearMonth,
    days: List<DaySummary>,
    /** Flextime balance at the end of the month (or today, for the current month). */
    val balanceAtEnd: Int,
    private val texts: Texts,
    /** Employer in this month, printed below the title. */
    private val employer: String? = null,
    /** Office or home office per worked day; null when work places are not tracked. */
    private val places: Map<LocalDate, WorkPlace>? = null,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    class Row(
        val date: String,
        val weekday: String,
        val from: String,
        val to: String,
        val pause: String,
        val worked: String,
        val target: String,
        val balance: String,
        val note: String,
        val isFree: Boolean,
    )

    private val time = DateTimeFormatter.ofPattern("HH:mm")
    private fun clock(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).format(time)

    val title = texts.get(R.string.report_title, monthName(month.month), month.year)

    val rows: List<Row> = days.map { d ->
        val stamped = d.grossMinutes > 0
        Row(
            date = formatShortDate(d.date),
            weekday = weekdayShort(d.date),
            from = d.workIntervals.minOfOrNull { it.start }?.let(::clock) ?: "",
            to = d.workIntervals.mapNotNull { it.end }.maxOrNull()?.let(::clock) ?: "",
            pause = if (stamped) formatHm(d.effectiveBreakMinutes) else "",
            worked = if (d.creditedMinutes > 0) formatHm(d.creditedMinutes) else "",
            target = if (d.targetMinutes > 0) formatHm(d.targetMinutes) else "",
            balance = if (d.targetMinutes > 0 || d.creditedMinutes > 0) formatSigned(d.balanceMinutes) else "",
            note = buildList<String> {
                places?.get(d.date)?.let { add(texts.get(it.label)) }
                d.holiday?.let { add(texts.get(it.name)) }
                d.absences.forEach { a ->
                    add(texts.get(a.type.label) + (if (a.fraction < 1.0) " ½" else "") + (if (a.note.isNotBlank()) " (${a.note})" else ""))
                }
            }.joinToString(", "),
            isFree = d.targetMinutes == 0 && !stamped,
        )
    }

    /** Label → value, shown below the table. */
    val totals: List<Pair<String, String>> = listOf(
        texts.get(R.string.target_time) to formatHm(days.sumOf { it.targetMinutes }),
        texts.get(R.string.worked_incl_absences) to formatHm(days.sumOf { it.creditedMinutes }),
        texts.get(R.string.report_balance_month) to formatSigned(days.sumOf { it.balanceMinutes }),
        texts.get(R.string.report_balance_end) to formatSigned(balanceAtEnd),
        texts.get(R.string.report_vacation_days) to formatDays(days.sumOf { it.vacationDaysUsed }),
        texts.get(R.string.report_flex_days) to formatDays(days.sumOf { d -> d.absences.filter { it.type == AbsenceType.FLEX_DAY }.sumOf { it.fraction } }),
    ) + (places?.values?.let { p ->
        WorkPlace.entries.map { place -> texts.get(place.label) to p.count { it == place }.toString() }
    } ?: emptyList())

    private val columns = listOf(
        R.string.report_col_date, R.string.report_col_day, R.string.clock_in, R.string.clock_out, R.string.break_label,
        R.string.worked, R.string.report_col_target, R.string.balance, R.string.report_col_note,
    ).map { texts.get(it) }

    /** Semicolon-separated with a BOM, so Excel and LibreOffice open it correctly in German. */
    fun csv(): String = buildString {
        append('\uFEFF')
        appendLine(columns.joinToString(";"))
        rows.forEach { r ->
            appendLine(listOf(r.date, r.weekday, r.from, r.to, r.pause, r.worked, r.target, r.balance, quote(r.note)).joinToString(";"))
        }
        appendLine()
        employer?.let { appendLine("${texts.get(R.string.employers)};${quote(it)}") }
        totals.forEach { (k, v) -> appendLine("$k;$v") }
    }

    private fun quote(s: String) = if (s.any { it == ';' || it == '"' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** One A4 page: title, daily table, totals. */
    fun pdf(): ByteArray {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = page.canvas
        val text = Paint().apply { textSize = 9f; isAntiAlias = true }
        val muted = Paint(text).apply { color = Color.GRAY }
        val bold = Paint(text).apply { typeface = Typeface.DEFAULT_BOLD }
        val heading = Paint(bold).apply { textSize = 15f }

        var y = 50f
        c.drawText("Feierabend – $title", 36f, y, heading)
        if (employer != null) {
            y += 16f
            c.drawText(texts.get(R.string.report_employer, employer), 36f, y, muted)
        }
        y += 28f
        val x = floatArrayOf(36f, 76f, 104f, 144f, 184f, 224f, 274f, 314f, 360f)
        columns.forEachIndexed { i, h -> c.drawText(h, x[i], y, bold) }
        y += 4f
        c.drawLine(36f, y, 559f, y, muted)
        y += 13f
        rows.forEach { r ->
            val p = if (r.isFree) muted else text
            listOf(r.date, r.weekday, r.from, r.to, r.pause, r.worked, r.target, r.balance, r.note.take(38))
                .forEachIndexed { i, v -> c.drawText(v, x[i], y, p) }
            y += 16f
        }
        y += 8f
        c.drawLine(36f, y, 559f, y, muted)
        y += 18f
        totals.forEach { (k, v) ->
            c.drawText(k, 36f, y, text)
            c.drawText(v, 220f, y, bold)
            y += 15f
        }
        doc.finishPage(page)
        return ByteArrayOutputStream().use { out -> doc.writeTo(out); doc.close(); out.toByteArray() }
    }
}
