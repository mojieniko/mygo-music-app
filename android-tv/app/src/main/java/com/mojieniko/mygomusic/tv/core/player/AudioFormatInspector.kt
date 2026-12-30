package com.mojieniko.mygomusic.tv.core.player

/**
 * 音频格式探测与 HTTP 安全工具（纯 Kotlin，可完整单测）：
 * - FLAC STREAMINFO（裸 fLaC / ID3v2 前置头 / fMP4 dfLa / 裸 34B）
 * - ALAC magic cookie（24B / 28B / 36B alac atom）
 * - 不支持/加密格式识别
 * - 无损/有损准确判定（兼容 ALAC .m4a 与 B 站 .m4s fMP4 FLAC）
 * - HTTP 错误响应 Content-Type 过滤、大小写不敏感头合并、同域/根域判定与安全 URL 编码
 */
data class ParsedAudioSpec(
    val sampleRateHz: Int,
    val bitDepth: Int,
    val channels: Int
)

object AudioFormatInspector {
    private val ENCRYPTED_EXTS = setOf(
        "mflac", "mgg", "qmc0", "qmc3", "qmcflac", "ncm", "kgm", "kwm"
    )
    private val LOSSY_CODEC_TOKENS = listOf(
        "MP3", "MPEG", "AAC", "MP4A", "OGG", "VORBIS", "OPUS", "WMA"
    )
    private val LOSSLESS_CODEC_TOKENS = listOf(
        "FLAC", "ALAC", "WAV", "PCM", "APE", "DSD", "AIFF", "LOSSLESS"
    )
    private val SAFE_URL_CHARS: BooleanArray = BooleanArray(128).apply {
        for (c in 'A'..'Z') this[c.code] = true
        for (c in 'a'..'z') this[c.code] = true
        for (c in '0'..'9') this[c.code] = true
        "-._~:/?#[]@!$&'()*+,;=%".forEach { this[it.code] = true }
    }

    /**
     * 解析 FLAC STREAMINFO（34 字节核心块）。
     * 支持：
     * 1. 裸 `fLaC` 文件头（自动跳过可选 ID3v2 前置标签）；
     * 2. fMP4 `dfLa` box（可选 4B size + `dfLa` 包装，及 4B version/flags + 4B blockHeader + 34B）；
     * 3. 裸 34 字节 `STREAMINFO`。
     */
    fun parseFlacStreamInfo(bytes: ByteArray): ParsedAudioSpec? {
        if (bytes.size < 34) return null
        val start = locateFlacStreamInfoOffset(bytes) ?: return null
        if (start + 34 > bytes.size) return null

        val b10 = bytes[start + 10].toInt() and 0xFF
        val b11 = bytes[start + 11].toInt() and 0xFF
        val b12 = bytes[start + 12].toInt() and 0xFF
        val b13 = bytes[start + 13].toInt() and 0xFF

        val sampleRate = (b10 shl 12) or (b11 shl 4) or ((b12 ushr 4) and 0x0F)
        val channels = ((b12 ushr 1) and 0x07) + 1
        val bitDepth = (((b12 and 0x01) shl 4) or ((b13 ushr 4) and 0x0F)) + 1

        if (sampleRate !in 8_000..768_000 || bitDepth !in 4..32 || channels !in 1..8) {
            return null
        }
        return ParsedAudioSpec(sampleRate, bitDepth, channels)
    }

    private fun locateFlacStreamInfoOffset(bytes: ByteArray): Int? {
        // 跳过可选 ID3v2 标签
        var offset = 0
        if (bytes.size >= 10 &&
            bytes[0] == 'I'.code.toByte() &&
            bytes[1] == 'D'.code.toByte() &&
            bytes[2] == '3'.code.toByte()
        ) {
            val tagSize = ((bytes[6].toInt() and 0x7F) shl 21) or
                ((bytes[7].toInt() and 0x7F) shl 14) or
                ((bytes[8].toInt() and 0x7F) shl 7) or
                (bytes[9].toInt() and 0x7F)
            val footer = if ((bytes[5].toInt() and 0x10) != 0) 10 else 0
            offset = 10 + tagSize + footer
            if (offset + 34 > bytes.size) return null
        }

        // 1. fLaC + 4B metadata block header + 34B STREAMINFO
        if (offset + 42 <= bytes.size &&
            bytes[offset] == 'f'.code.toByte() &&
            bytes[offset + 1] == 'L'.code.toByte() &&
            bytes[offset + 2] == 'a'.code.toByte() &&
            bytes[offset + 3] == 'C'.code.toByte()
        ) {
            val blkType = bytes[offset + 4].toInt() and 0x7F
            val blkLen = ((bytes[offset + 5].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 6].toInt() and 0xFF) shl 8) or
                (bytes[offset + 7].toInt() and 0xFF)
            if (blkType == 0 && blkLen >= 34) return offset + 8
        }

        // 2. dfLa full box（含可选 size + 'dfLa' 8 字节包装）
        if (offset + 50 <= bytes.size &&
            bytes[offset + 4] == 'd'.code.toByte() &&
            bytes[offset + 5] == 'f'.code.toByte() &&
            bytes[offset + 6] == 'L'.code.toByte() &&
            bytes[offset + 7] == 'a'.code.toByte()
        ) {
            val hdr = offset + 12
            val blkType = bytes[hdr].toInt() and 0x7F
            val blkLen = ((bytes[hdr + 1].toInt() and 0xFF) shl 16) or
                ((bytes[hdr + 2].toInt() and 0xFF) shl 8) or
                (bytes[hdr + 3].toInt() and 0xFF)
            if (blkType == 0 && blkLen >= 34) return hdr + 4
        }

        // 3. dfLa payload：4B version/flags + 4B block header + 34B STREAMINFO
        if (offset + 42 <= bytes.size &&
            bytes[offset] == 0.toByte() &&
            bytes[offset + 1] == 0.toByte() &&
            bytes[offset + 2] == 0.toByte() &&
            bytes[offset + 3] == 0.toByte()
        ) {
            val hdr = offset + 4
            val blkType = bytes[hdr].toInt() and 0x7F
            val blkLen = ((bytes[hdr + 1].toInt() and 0xFF) shl 16) or
                ((bytes[hdr + 2].toInt() and 0xFF) shl 8) or
                (bytes[hdr + 3].toInt() and 0xFF)
            if (blkType == 0 && blkLen >= 34) return hdr + 4
        }

        // 4. 裸 34B STREAMINFO
        if (offset == 0 && bytes.size == 34) return 0

        // 5. 裸 block header + 34B STREAMINFO
        if (offset + 38 <= bytes.size &&
            (bytes[offset].toInt() and 0x7F) == 0 &&
            (((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                (bytes[offset + 3].toInt() and 0xFF)) == 34
        ) {
            return offset + 4
        }

        return null
    }

    /**
     * 解析 ALAC magic cookie（兼容 24B 裸 ALACSpecificConfig / 28B FullBox / 36B alac atom）。
     */
    fun parseAlacMagicCookie(bytes: ByteArray): ParsedAudioSpec? {
        if (bytes.size < 24) return null
        val base = when {
            bytes.size >= 36 &&
                bytes[4] == 'a'.code.toByte() &&
                bytes[5] == 'l'.code.toByte() &&
                bytes[6] == 'a'.code.toByte() &&
                bytes[7] == 'c'.code.toByte() -> 12
            bytes.size >= 28 &&
                bytes[0] == 0.toByte() &&
                bytes[1] == 0.toByte() &&
                bytes[2] == 0.toByte() &&
                bytes[3] == 0.toByte() &&
                (bytes[4].toInt() and 0xFF) in setOf(0, 1) -> if (bytes.size == 28) 4 else 0
            else -> 0
        }
        if (base + 24 > bytes.size) return null

        val bitDepth = bytes[base + 5].toInt() and 0xFF
        val channels = bytes[base + 9].toInt() and 0xFF
        val sampleRate = ((bytes[base + 20].toInt() and 0xFF) shl 24) or
            ((bytes[base + 21].toInt() and 0xFF) shl 16) or
            ((bytes[base + 22].toInt() and 0xFF) shl 8) or
            (bytes[base + 23].toInt() and 0xFF)

        if (bitDepth !in setOf(16, 20, 24, 32) || channels !in 1..8 || sampleRate !in 8_000..768_000) {
            return null
        }
        return ParsedAudioSpec(sampleRate, bitDepth, channels)
    }

    fun extractAudioSpecFromInitData(mimeType: String?, initData: List<ByteArray>): ParsedAudioSpec? {
        if (initData.isEmpty()) return null
        val mime = mimeType.orEmpty().lowercase()
        return when {
            mime.contains("flac") -> initData.firstNotNullOfOrNull { parseFlacStreamInfo(it) }
            mime.contains("alac") -> initData.firstNotNullOfOrNull { parseAlacMagicCookie(it) }
            else -> null
        }
    }

    /**
     * 拦截国内平台加密音频容器及当前解码器明确不支持的格式。
     */
    fun detectUnsupportedAudioFormat(url: String, streamType: String?): String? {
        val ext = extractPathExtension(url)
        if (ext in ENCRYPTED_EXTS) return "Encrypted Audio"

        val typeMain = streamType.orEmpty().trim().lowercase()
        if (ext == "ape" || typeMain == "ape" || typeMain.contains("monkeys-audio") || typeMain.contains("x-ape")) {
            return "APE"
        }
        if (ext == "wma" || typeMain == "wma" || typeMain.contains("x-ms-wma")) {
            return "WMA"
        }
        if (ext == "wv" || typeMain.contains("wavpack")) {
            return "WavPack"
        }
        if (ext == "dsf" || ext == "dff" || typeMain == "dsd" || typeMain.contains("audio/dsf")) {
            return "DSD"
        }
        return null
    }

    /**
     * 过滤 CDN 返回的 HTTP 200 错误页（HTML/XML/JSON/JS/纯文本），防止写入 SimpleCache 导致曲目永久损坏。
     * 注意放行 HLS 清单（application/vnd.apple.mpegurl / application/x-mpegurl）。
     */
    fun isAudioErrorContentType(contentType: String?): Boolean {
        val raw = contentType?.trim()?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        if (raw.isEmpty()) return false
        if (raw.contains("mpegurl")) return false
        if (raw.startsWith("audio/") || raw.startsWith("video/") || raw == "application/octet-stream") {
            return false
        }
        return raw == "text/html" ||
            raw == "text/plain" ||
            raw == "text/xml" ||
            raw == "application/xml" ||
            raw == "application/json" ||
            raw == "application/javascript" ||
            raw == "text/javascript" ||
            raw.endsWith("+json") ||
            raw.endsWith("+xml")
    }

    /**
     * 判定实测/声明的音频流是否为真无损：
     * - 优先信赖实测编码（ALAC/FLAC/WAV/PCM 不会被外层 .m4a / .m4s 容器否决）；
     * - 实测或声明明确为 MP3/AAC/OGG/OPUS/WMA 等有损格式时一律返回 false。
     */
    fun detectLosslessAudioFormat(
        codecOrMime: String?,
        streamType: String?,
        streamQuality: String?
    ): Boolean {
        val c = codecOrMime.orEmpty().uppercase().trim()
        val t = streamType.orEmpty().uppercase().trim()
        val q = streamQuality.orEmpty().lowercase().trim()

        if (c.isNotEmpty() && c != "AUDIO" && c != "MP4" && c != "M4A") {
            if (LOSSLESS_CODEC_TOKENS.any { c.contains(it) }) return true
            if (LOSSY_CODEC_TOKENS.any { c.contains(it) }) return false
        }
        if (t.isNotEmpty()) {
            if (LOSSLESS_CODEC_TOKENS.any { t.contains(it) }) return true
            if (LOSSY_CODEC_TOKENS.any { t.contains(it) }) return false
            // 未探测到实测编码前的裸 m4a 容器暂不提前标无损（避免 AAC .m4a 首帧误标）
            if (t.contains("M4A")) return false
        }
        return q == "lossless"
    }

    fun isHlsStream(url: String, streamType: String?): Boolean {
        val t = streamType.orEmpty().lowercase()
        if (t.contains("mpegurl") || t == "hls") return true
        return extractPathExtension(url) == "m3u8"
    }

    fun isSameOrSiblingDomain(hostA: String?, hostB: String?): Boolean {
        val a = hostA?.trim()?.lowercase()?.trimEnd('.').orEmpty()
        val b = hostB?.trim()?.lowercase()?.trimEnd('.').orEmpty()
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        if (isIpLiteral(a) || isIpLiteral(b)) return false

        val partsA = a.split('.')
        val partsB = b.split('.')
        if (partsA.size < 2 || partsB.size < 2) return false
        val last2A = "${partsA[partsA.size - 2]}.${partsA[partsA.size - 1]}"
        val last2B = "${partsB[partsB.size - 2]}.${partsB[partsB.size - 1]}"
        if (last2A == last2B && last2A !in setOf("com.cn", "net.cn", "org.cn", "co.uk", "co.jp")) {
            return true
        }
        if (partsA.size >= 3 && partsB.size >= 3) {
            val last3A = partsA.takeLast(3).joinToString(".")
            val last3B = partsB.takeLast(3).joinToString(".")
            return last3A == last3B
        }
        return false
    }

    fun mergeHttpHeadersCaseInsensitive(
        base: Map<String, String>,
        override: Map<String, String>?
    ): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val keyByLower = HashMap<String, String>()
        fun putAllFrom(src: Map<String, String>?) {
            if (src.isNullOrEmpty()) return
            for ((rawK, v) in src) {
                val k = rawK.trim()
                if (k.isEmpty()) continue
                val lower = k.lowercase()
                keyByLower[lower]?.let { oldKey -> result.remove(oldKey) }
                keyByLower[lower] = k
                result[k] = v
            }
        }
        putAllFrom(base)
        putAllFrom(override)
        return result
    }

    /**
     * 安全 URL 编码：保留既有的 `%XX` 十六进制转义序列，避免 `%20` 被二次转义为 `%2520`。
     */
    fun encodeUrlPreservingExistingEscapes(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return trimmed
        val sb = StringBuilder(trimmed.length + 16)
        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            if (ch == '%' && i + 2 < trimmed.length &&
                isHexDigit(trimmed[i + 1]) && isHexDigit(trimmed[i + 2])
            ) {
                sb.append(ch).append(trimmed[i + 1]).append(trimmed[i + 2])
                i += 3
                continue
            }
            if (ch.code < 128 && SAFE_URL_CHARS[ch.code] && ch != '%') {
                sb.append(ch)
                i++
                continue
            }
            val cp = trimmed.codePointAt(i)
            val bytes = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8)
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                sb.append('%')
                sb.append(HEX_CHARS[v ushr 4])
                sb.append(HEX_CHARS[v and 0x0F])
            }
            i += Character.charCount(cp)
        }
        return sb.toString()
    }

    private val HEX_CHARS = "0123456789ABCDEF".toCharArray()

    private fun isHexDigit(c: Char): Boolean =
        c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    private fun isIpLiteral(host: String): Boolean {
        if (host.contains(':')) return true
        val parts = host.split('.')
        return parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.all { it.isDigit() } }
    }

    fun extractPathExtension(url: String): String {
        val noQuery = url.trim().substringBefore('#').substringBefore('?')
        val lastSeg = noQuery.substringAfterLast('/')
        val dot = lastSeg.lastIndexOf('.')
        if (dot <= 0 || dot == lastSeg.lastIndex) return ""
        return lastSeg.substring(dot + 1).lowercase()
    }
}
