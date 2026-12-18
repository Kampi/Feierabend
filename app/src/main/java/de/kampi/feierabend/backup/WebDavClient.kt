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

package de.kampi.feierabend.backup

import de.kampi.feierabend.Graph
import de.kampi.feierabend.R
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.io.StringReader
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

class WebDavException(message: String, val code: Int = 0) : IOException(message)

data class RemoteFile(val name: String, val href: String)

/**
 * Minimal WebDAV client (PROPFIND, MKCOL, PUT, GET, DELETE) with basic auth.
 * Works with Nextcloud, ownCloud, Synology, Apache mod_dav, nginx-dav, rclone serve webdav, …
 */
class WebDavClient(
    baseUrl: String,
    private val username: String,
    private val password: String,
    private val client: OkHttpClient = defaultClient,
) {
    private val base: HttpUrl = baseUrl.trim().let { if (it.endsWith("/")) it else "$it/" }.toHttpUrl()

    private fun request(url: HttpUrl): Request.Builder = Request.Builder().url(url).apply {
        if (username.isNotEmpty()) header("Authorization", Credentials.basic(username, password, Charsets.UTF_8))
    }

    /** URL for a relative path; segments are encoded properly. */
    fun resolve(path: String, directory: Boolean = false): HttpUrl {
        val b = base.newBuilder()
        // drop the empty trailing segment of the base URL ("…/")
        if (base.pathSegments.lastOrNull() == "") b.removePathSegment(base.pathSegments.size - 1)
        path.split('/').filter { it.isNotEmpty() }.forEach { b.addPathSegment(it) }
        if (directory) b.addPathSegment("")
        return b.build()
    }

    private fun execute(req: Request, vararg okCodes: Int): String =
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code !in okCodes) {
                val msg = when (resp.code) {
                    401 -> Graph.texts.get(R.string.webdav_401)
                    403 -> Graph.texts.get(R.string.webdav_403)
                    404 -> Graph.texts.get(R.string.webdav_404)
                    else -> "HTTP ${resp.code} ${resp.message}"
                }
                throw WebDavException(msg, resp.code)
            }
            resp.body?.string().orEmpty()
        }

    /** Checks reachability and credentials. */
    fun test() {
        execute(propfind(resolve("", directory = true), depth = 0))
    }

    /** True when the base URL is a CalDAV calendar (its resource type contains cal:calendar). */
    fun isCalendar(): Boolean {
        val xml = execute(propfind(resolve("", directory = true), depth = 0))
        val p = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        p.setInput(StringReader(xml))
        var inType = false
        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                if (p.name == "resourcetype") inType = true
                else if (inType && p.name == "calendar" && p.namespace == "urn:ietf:params:xml:ns:caldav") return true
            } else if (event == XmlPullParser.END_TAG && p.name == "resourcetype") {
                inType = false
            }
            event = p.next()
        }
        return false
    }

    /** Creates a folder including parents; existing folders are not an error. */
    fun mkdirs(path: String) {
        var current = ""
        for (seg in path.split('/').filter { it.isNotEmpty() }) {
            current = if (current.isEmpty()) seg else "$current/$seg"
            val req = request(resolve(current, directory = true)).method("MKCOL", null).build()
            execute(req, 405, 301) // 405 = already exists
        }
    }

    fun put(path: String, bytes: ByteArray, contentType: String = "application/json") {
        val req = request(resolve(path)).put(bytes.toRequestBody(contentType.toMediaType())).build()
        execute(req)
    }

    fun get(path: String): ByteArray =
        client.newCall(request(resolve(path)).get().build()).execute().use { resp ->
            if (!resp.isSuccessful) throw WebDavException(Graph.texts.get(R.string.webdav_download_failed, resp.code), resp.code)
            resp.body?.bytes() ?: ByteArray(0)
        }

    fun delete(path: String) {
        execute(request(resolve(path)).delete().build(), 404)
    }

    /** Lists the files (not folders) directly inside [dir]. */
    fun list(dir: String): List<RemoteFile> {
        val xml = execute(propfind(resolve(dir, directory = true), depth = 1))
        return parseMultiStatus(xml)
    }

    /** Sends a PROPFIND with your own [body] and returns the raw multistatus XML. */
    fun propfind(url: HttpUrl, depth: Int, body: String): String =
        execute(
            request(url).method("PROPFIND", body.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                .header("Depth", depth.toString()).build(),
        )

    private fun propfind(url: HttpUrl, depth: Int): Request {
        val body = """<?xml version="1.0" encoding="utf-8"?>
            |<d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getlastmodified/></d:prop></d:propfind>
            """.trimMargin().toRequestBody("application/xml; charset=utf-8".toMediaType())
        return request(url).method("PROPFIND", body).header("Depth", depth.toString()).build()
    }

    companion object {
        val defaultClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        /** Parses a WebDAV multistatus response and returns all non-collections. */
        fun parseMultiStatus(xml: String): List<RemoteFile> {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
            val p = factory.newPullParser()
            p.setInput(StringReader(xml))
            val files = mutableListOf<RemoteFile>()
            var href: String? = null
            var isCollection = false
            var inHref = false
            var event = p.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (p.name) {
                        "response" -> { href = null; isCollection = false }
                        "href" -> inHref = true
                        "collection" -> isCollection = true
                    }
                    XmlPullParser.TEXT -> if (inHref) href = (href ?: "") + p.text.trim()
                    XmlPullParser.END_TAG -> when (p.name) {
                        "href" -> inHref = false
                        "response" -> {
                            val h = href
                            if (h != null && !isCollection) {
                                val name = URLDecoder.decode(h.trimEnd('/').substringAfterLast('/'), "UTF-8")
                                files += RemoteFile(name, h)
                            }
                        }
                    }
                }
                event = p.next()
            }
            return files
        }
    }
}
