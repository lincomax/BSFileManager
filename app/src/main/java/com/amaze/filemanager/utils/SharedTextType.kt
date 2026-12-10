/*
 * Copyright (C) 2014-2023 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
 * Emmanuel Messulam<emmanuelbendavid@gmail.com>, Raymond Lai <airwave209gt at gmail.com> and Contributors.
 *
 * This file is part of Amaze File Manager.
 *
 * Amaze File Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.amaze.filemanager.utils

import android.webkit.MimeTypeMap
import org.json.JSONArray
import org.json.JSONObject

/** BS Files: picks a file extension for text shared from another app */
object SharedTextType {
    const val TXT = "txt"

    /** Extension for [text] shared with MIME [type], without the dot */
    @JvmStatic
    fun extensionFor(
        text: String,
        type: String?,
    ): String {
        if (type != null && type != "text/plain" && type != "*/*") {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(type)?.let { return it }
        }
        return sniff(text)
    }

    @JvmStatic
    fun sniff(text: String): String {
        val t = text.trimStart('﻿', ' ', '\t', '\r', '\n')
        val head = t.take(512).lowercase()
        val firstLine = head.substringBefore('\n').trim()
        return when {
            head.startsWith("<!doctype html") || head.startsWith("<html") -> "html"
            head.startsWith("<svg") -> "svg"
            head.startsWith("<?xml") -> if ("<svg" in head) "svg" else "xml"
            (head.startsWith("{") || head.startsWith("[")) && isJson(t) -> "json"
            head.startsWith("#!") ->
                when {
                    "python" in firstLine -> "py"
                    "node" in firstLine -> "js"
                    else -> "sh"
                }
            head.startsWith("begin:vcard") -> "vcf"
            head.startsWith("begin:vcalendar") -> "ics"
            head.startsWith("#extm3u") -> "m3u"
            head.startsWith("webvtt") -> "vtt"
            head.startsWith("-----begin pgp") -> "asc"
            isSrt(head) -> "srt"
            else -> TXT
        }
    }

    private fun isJson(t: String): Boolean {
        val s = t.trim()
        return try {
            if (s.startsWith("{")) JSONObject(s) else JSONArray(s)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun isSrt(head: String): Boolean {
        val lines = head.lines().map { it.trim() }
        return lines.size > 1 && lines[0].toIntOrNull() != null && "-->" in lines[1]
    }
}
