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
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Test

class CalDavDiscoveryTest {
    private fun ms(vararg responses: String) =
        """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">${responses.joinToString("")}</d:multistatus>"""

    private fun resp(href: String, props: String) =
        "<d:response><d:href>$href</d:href><d:propstat><d:prop>$props</d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"

    private val calendarType = "<d:resourcetype><d:collection/><c:calendar/></d:resourcetype>"

    /** Laid out like Synology: /caldav/ → principal /caldav/max/ → home /caldav/max/ with two calendars and a task list. */
    private fun server() = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = when (request.path to request.getHeader("Depth")) {
                    "/caldav/" to "0" -> ms(resp("/caldav/", "<d:resourcetype><d:collection/></d:resourcetype><d:current-user-principal><d:href>/caldav/max/</d:href></d:current-user-principal>"))
                    "/caldav/max/" to "0" -> ms(resp("/caldav/max/", "<c:calendar-home-set><d:href>/caldav/max/</d:href></c:calendar-home-set>"))
                    "/caldav/max/" to "1" -> ms(
                        resp("/caldav/max/", "<d:resourcetype><d:collection/></d:resourcetype>"),
                        resp("/caldav/max/home/", "$calendarType<d:displayname>Privat</d:displayname>"),
                        resp("/caldav/max/k3x9q/", "$calendarType<d:displayname>Urlaub</d:displayname><c:supported-calendar-component-set><c:comp name=\"VEVENT\"/></c:supported-calendar-component-set>"),
                        resp("/caldav/max/tasks/", "$calendarType<d:displayname>Aufgaben</d:displayname><c:supported-calendar-component-set><c:comp name=\"VTODO\"/></c:supported-calendar-component-set>"),
                    )
                    "/caldav/max/k3x9q/" to "0" -> ms(resp("/caldav/max/k3x9q/", "$calendarType<d:displayname>Urlaub</d:displayname>"))
                    else -> return MockResponse().setResponseCode(404)
                }
                return MockResponse().setResponseCode(207).setBody(body)
            }
        }
        start()
    }

    @Test
    fun findsEventCalendarsFromTheServerAddress() {
        server().use { s ->
            val found = CalDavDiscovery.find(WebDavClient(s.url("/caldav/").toString(), "max", "pw"))
            // The task list is left out; sorted by name
            assertEquals(listOf("Privat", "Urlaub"), found.map { it.name })
            assertEquals(s.url("/caldav/max/k3x9q/").toString(), found[1].url)
        }
    }

    @Test
    fun aCalendarAddressIsReturnedAsItIs() {
        server().use { s ->
            val found = CalDavDiscovery.find(WebDavClient(s.url("/caldav/max/k3x9q/").toString(), "max", "pw"))
            assertEquals(listOf("Urlaub"), found.map { it.name })
        }
    }
}
