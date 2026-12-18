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

import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * [Texts] for plain unit tests: reads the app's real string resources of one language, so tests
 * check the texts users actually see.
 */
class XmlTexts(language: String = "de") : Texts {
    private val locale = Locale.forLanguageTag(language)
    private val strings: Map<String, String>

    init {
        val dir = if (language == "en") "values" else "values-$language"
        val file = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        strings = (0 until nodes.length).map { nodes.item(it) as Element }
            .associate { it.getAttribute("name") to unescape(it.textContent) }
    }

    private val names: Map<Int, String> = R.string::class.java.fields.associate { it.getInt(null) to it.name }

    override fun get(id: Int, vararg args: Any): String {
        val name = names[id] ?: error("Unknown string id $id")
        val text = strings[name] ?: error("No text for $name")
        return if (args.isEmpty()) text else String.format(locale, text, *args)
    }

    private fun unescape(s: String) = s.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n").replace("\\@", "@").replace("\\?", "?")
}
