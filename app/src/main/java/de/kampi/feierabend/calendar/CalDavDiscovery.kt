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

import de.kampi.feierabend.backup.WebDavClient
import de.kampi.feierabend.backup.WebDavException
import okhttp3.HttpUrl
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URLDecoder
import javax.xml.parsers.DocumentBuilderFactory

/** A calendar on a CalDAV server, with its own URL and the name the user sees. */
data class DavCalendar(val url: String, val name: String)

/**
 * Finds the calendars of an account, so the user only needs the server address (RFC 4791/6764):
 * address → current-user-principal → calendar-home-set → calendars in it.
 * Works with Nextcloud, Synology, Radicale, Baïkal, iCloud and others.
 */
object CalDavDiscovery {
    private const val DAV = "DAV:"
    private const val CALDAV = "urn:ietf:params:xml:ns:caldav"

    private const val PROPS = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:prop>
<d:resourcetype/><d:displayname/><d:current-user-principal/><c:calendar-home-set/><c:supported-calendar-component-set/>
</d:prop></d:propfind>"""

    /** One <response> of a multistatus, reduced to what discovery needs. */
    internal data class Entry(
        val href: String,
        val isCalendar: Boolean,
        val name: String?,
        val principal: String?,
        val home: String?,
        val components: Set<String>,
    )

    /** Calendars that can hold events, sorted by name. The address itself counts when it is a calendar. */
    fun find(client: WebDavClient): List<DavCalendar> {
        var start = client.resolve("", directory = true)
        val first = try {
            parse(client.propfind(start, 0, PROPS)).firstOrNull()
        } catch (e: WebDavException) {
            // Some servers only answer below /.well-known/caldav (which redirects to the real place)
            if (e.code == 401) throw e
            start = start.resolve("/.well-known/caldav")!!
            parse(client.propfind(start, 0, PROPS)).firstOrNull()
        }
        if (first?.isCalendar == true) return listOf(DavCalendar(start.toString(), first.name ?: lastSegment(start.encodedPath)))
        val home = first?.home
            ?: first?.principal?.let { p -> parse(client.propfind(start.resolve(p)!!, 0, PROPS)).firstOrNull()?.home }
        val homeUrl = home?.let { start.resolve(it) } ?: start
        return calendarsIn(homeUrl, parse(client.propfind(homeUrl, 1, PROPS)))
    }

    internal fun calendarsIn(base: HttpUrl, entries: List<Entry>): List<DavCalendar> =
        entries.filter { it.isCalendar && (it.components.isEmpty() || "VEVENT" in it.components) }
            .mapNotNull { e -> base.resolve(e.href)?.let { DavCalendar(it.toString(), e.name ?: lastSegment(e.href)) } }
            .distinctBy { it.url }
            .sortedBy { it.name.lowercase() }

    private fun lastSegment(path: String) = URLDecoder.decode(path.trimEnd('/').substringAfterLast('/'), "UTF-8")

    internal fun parse(xml: String): List<Entry> {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true; isExpandEntityReferences = false }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val responses = doc.getElementsByTagNameNS(DAV, "response")
        return (0 until responses.length).mapNotNull { i ->
            val r = responses.item(i) as Element
            val href = r.childElements(DAV, "href").firstOrNull()?.textContent?.trim() ?: return@mapNotNull null
            Entry(
                href = href,
                isCalendar = r.all(DAV, "resourcetype").any { it.all(CALDAV, "calendar").isNotEmpty() },
                name = r.all(DAV, "displayname").firstOrNull()?.textContent?.trim()?.ifEmpty { null },
                principal = r.all(DAV, "current-user-principal").firstNotNullOfOrNull { it.hrefInside() },
                home = r.all(CALDAV, "calendar-home-set").firstNotNullOfOrNull { it.hrefInside() },
                components = r.all(CALDAV, "comp").mapNotNull { it.getAttribute("name").ifEmpty { null }?.uppercase() }.toSet(),
            )
        }
    }

    private fun Element.all(ns: String, name: String): List<Element> =
        getElementsByTagNameNS(ns, name).let { l -> (0 until l.length).map { l.item(it) as Element } }

    private fun Element.childElements(ns: String, name: String): List<Element> =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>()
            .filter { it.namespaceURI == ns && it.localName == name }

    private fun Element.hrefInside(): String? = all(DAV, "href").firstOrNull()?.textContent?.trim()?.ifEmpty { null }
}
