@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.mojieniko.mygomusic.tv.core.plugin

import okhttp3.Response
import java.nio.charset.Charset
import kotlin.io.encoding.Base64

/**
 * HTTP Set-Cookie 精确拆分与载荷判断（对照 Apple 端 `PluginHTTPUtilities`）。
 */
object PluginHTTPUtilities {
    private val COOKIE_NAME_CHARS =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!#$%&'*+-.^_`|~".toSet()

    fun splitSetCookieHeader(combined: String): List<String> {
        val trimmed = combined.trim()
        if (trimmed.isEmpty()) return emptyList()
        val cookies = mutableListOf<String>()
        var start = 0
        var inQuotes = false
        var escaped = false
        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            if (escaped) { escaped = false; i++; continue }
            if (ch == '\\' && inQuotes) { escaped = true; i++; continue }
            if (ch == '"') { inQuotes = !inQuotes; i++; continue }
            if (!inQuotes && ch == ',' && looksLikeCookieStart(trimmed, i + 1)) {
                val piece = trimmed.substring(start, i).trim()
                if (piece.isNotEmpty()) cookies.add(piece)
                start = i + 1
            }
            i++
        }
        val tail = trimmed.substring(start).trim()
        if (tail.isNotEmpty()) cookies.add(tail)
        return cookies
    }

    private fun looksLikeCookieStart(text: String, from: Int): Boolean {
        var j = from
        while (j < text.length && (text[j] == ' ' || text[j] == '\t')) j++
        val nameStart = j
        while (j < text.length) {
            val c = text[j]
            if (c == '=') {
                if (j <= nameStart) return false
                for (k in nameStart until j) {
                    if (text[k] !in COOKIE_NAME_CHARS) return false
                }
                return true
            }
            if (c == ';' || c == ',' || c == ' ' || c == '\t') return false
            j++
        }
        return false
    }

    fun isLikelyTextPayload(contentType: String?, bytes: ByteArray): Boolean {
        if (contentType.isNullOrBlank()) return false
        val mime = contentType.lowercase().substringBefore(';').trim()
        val textMatch = mime.startsWith("text/") ||
            mime.contains("json") ||
            mime.contains("javascript") ||
            mime.contains("ecmascript") ||
            mime.contains("xml") ||
            mime == "application/x-www-form-urlencoded"
        if (!textMatch) return false
        if (bytes.any { it.toInt() == 0 }) return false
        return try {
            Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun decodeWithLabel(bytes: ByteArray, encodingLabel: String, fatal: Boolean): String {
        val norm = encodingLabel.trim().lowercase()
        val charset: Charset = when (norm) {
            "", "utf-8", "utf8", "unicode-1-1-utf-8" -> Charsets.UTF_8
            "latin1", "iso-8859-1", "iso8859-1", "windows-1252" -> Charsets.ISO_8859_1
            "ascii", "us-ascii" -> Charsets.US_ASCII
            "utf-16le", "utf-16" -> Charsets.UTF_16LE
            "utf-16be" -> Charsets.UTF_16BE
            "gbk", "gb2312", "gb18030", "chinese", "csgb2312" -> Charset.forName("GB18030")
            else -> Charsets.UTF_8
        }
        if (fatal) {
            return charset.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        }
        return String(bytes, charset)
    }

    fun buildFetchResponseJson(originalUrl: String, response: Response, rawBytes: ByteArray): Map<String, Any?> {
        val status = response.code
        val contentType = response.header("Content-Type")
        val headerEntries = mutableListOf<List<String>>()
        val setCookies = mutableListOf<String>()

        for (i in 0 until response.headers.size) {
            val name = response.headers.name(i)
            val value = response.headers.value(i)
            if (name.equals("set-cookie", ignoreCase = true)) {
                setCookies.add(value)
                headerEntries.add(listOf("set-cookie", value))
            } else {
                headerEntries.add(listOf(name, value))
            }
        }

        val isText = isLikelyTextPayload(contentType, rawBytes)
        val text = try {
            String(rawBytes, Charsets.UTF_8)
        } catch (_: Exception) {
            String(rawBytes, Charsets.ISO_8859_1)
        }
        val finalUrl = response.request.url.toString()
        val map = LinkedHashMap<String, Any?>()
        map["status"] = status
        map["statusText"] = response.message
        map["ok"] = status in 200..299
        map["url"] = finalUrl
        map["redirected"] = finalUrl != originalUrl
        map["text"] = text
        map["headerEntries"] = headerEntries
        map["setCookies"] = setCookies
        if (!isText) {
            map["base64"] = Base64.Default.encode(rawBytes)
        }
        return map
    }
}
