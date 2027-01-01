package com.mojieniko.mygomusic.tv.core.local

import android.media.MediaMetadataRetriever
import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.AlbumPage
import com.mojieniko.mygomusic.tv.core.model.Artist
import com.mojieniko.mygomusic.tv.core.model.ArtistPage
import com.mojieniko.mygomusic.tv.core.model.Browse
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.MusicSection
import com.mojieniko.mygomusic.tv.core.model.MusicSource
import com.mojieniko.mygomusic.tv.core.model.PlaybackMode
import com.mojieniko.mygomusic.tv.core.model.RawLyrics
import com.mojieniko.mygomusic.tv.core.model.SearchKind
import com.mojieniko.mygomusic.tv.core.model.SearchResult
import com.mojieniko.mygomusic.tv.core.model.SourceError
import com.mojieniko.mygomusic.tv.core.model.SourceInfo
import com.mojieniko.mygomusic.tv.core.model.StreamInfo
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.model.TrackPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest

data class FlacMetadata(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val lyrics: String? = null,
    val artworkData: ByteArray? = null,
    val artworkExt: String = "jpg",
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val durationMs: Long = 0L
)

/**
 * 内置本地音乐源（扫描伴侣上传的音频与同名 .lrc 歌词）：
 * - 支持 mp3 / flac / wav / m4a / aac / mp4 / ogg / opus / aiff / aif
 * - 原生解析 FLAC STREAMINFO / VORBIS_COMMENT（含内嵌歌词）/ PICTURE 封面
 * - 区分 ALAC 无损 .m4a 与有损 AAC .m4a
 * - 自动修复老旧 MP3 ID3 标签 GB18030 被误读为 Latin-1 的中文乱码
 */
class LocalMusicSource(val dataDir: File) : MusicSource {
    val musicDir: File = File(dataDir, "MusicFiles").apply { mkdirs() }
    private val coversDir: File = File(dataDir, "covers").apply { mkdirs() }
    private val supportedExts = setOf("mp3", "flac", "wav", "m4a", "aac", "mp4", "ogg", "opus", "aiff", "aif")

    @Volatile
    private var tracks: List<Track> = emptyList()

    @Volatile
    private var fileMap: Map<String, File> = emptyMap()

    suspend fun rescan() = withContext(Dispatchers.IO) {
        rescanSync()
    }

    fun trackCount(): Int = tracks.size

    fun rescanSync() {
        val nextTracks = mutableListOf<Track>()
        val nextFiles = LinkedHashMap<String, File>()
        val files = musicDir.listFiles()?.filter { it.isFile && it.extension.lowercase() in supportedExts }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()

        for (file in files) {
            val id = file.name
            val ext = file.extension.lowercase()
            var title = file.nameWithoutExtension
            var artist = ""
            var album = ""
            var durationMs = 0L
            var coverUrl: String? = null

            val flacMeta = if (ext == "flac") parseFlacMetadata(file) else null
            if (flacMeta != null) {
                flacMeta.title?.takeIf { it.isNotBlank() }?.let { title = it }
                flacMeta.artist?.takeIf { it.isNotBlank() }?.let { artist = it }
                flacMeta.album?.takeIf { it.isNotBlank() }?.let { album = it }
                if (flacMeta.durationMs > 0L) durationMs = flacMeta.durationMs
                flacMeta.artworkData?.takeIf { it.isNotEmpty() }?.let { img ->
                    runCatching {
                        coversDir.mkdirs()
                        val hash = sha256Hex(file.name)
                        val coverFile = File(coversDir, "$hash.${flacMeta.artworkExt}")
                        if (!coverFile.isFile || coverFile.length() != img.size.toLong()) {
                            coverFile.writeBytes(img)
                        }
                        coverUrl = coverFile.toURI().toString()
                    }
                }
            }

            if (durationMs <= 0L || artist.isBlank() || title == file.nameWithoutExtension) {
                runCatching {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(file.absolutePath)
                        if (title == file.nameWithoutExtension) {
                            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                                ?.takeIf { it.isNotBlank() }
                                ?.let { title = repairMojibakeTag(it) }
                        }
                        if (artist.isBlank()) {
                            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                                ?.takeIf { it.isNotBlank() }
                                ?.let { artist = repairMojibakeTag(it) }
                        }
                        if (album.isBlank()) {
                            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                                ?.takeIf { it.isNotBlank() }
                                ?.let { album = repairMojibakeTag(it) }
                        }
                        if (durationMs <= 0L) {
                            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                ?.toLongOrNull()
                                ?.let { durationMs = it }
                        }
                    } finally {
                        mmr.release()
                    }
                }
            }

            val track = Track(
                id = id,
                source = SOURCE_ID,
                name = title,
                artists = if (artist.isNotBlank()) listOf(Artist(id = artist, name = artist)) else null,
                album = Album(id = album.ifBlank { id }, name = album, imageUrl = coverUrl),
                duration = durationMs,
                url = file.toURI().toString()
            )
            nextTracks.add(track)
            nextFiles[id] = file
        }
        tracks = nextTracks
        fileMap = nextFiles
    }

    fun importAudioFile(bytes: ByteArray, fileName: String): File {
        val safeName = File(fileName).name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "track.mp3" }
        val ext = File(safeName).extension.lowercase()
        require(ext in supportedExts || ext == "lrc") { "不支持的文件格式: .$ext" }
        val dest = File(musicDir, safeName)
        dest.writeBytes(bytes)
        if (ext in supportedExts) rescanSync()
        return dest
    }

    override fun info(): SourceInfo = SourceInfo(
        id = SOURCE_ID,
        name = I18n.t("Local Files"),
        version = "1.0",
        playback = PlaybackMode.STREAM
    )

    override fun can(capability: String): Boolean = capability in setOf(
        "home", "search", "recent", "liked", "lyrics", "stream", "album", "artist"
    )

    override fun setting(key: String): String = ""
    override fun setSetting(key: String, value: String) {}

    override suspend fun home(): Browse = Browse(
        title = I18n.t("Local Files"),
        sections = if (tracks.isEmpty()) emptyList() else listOf(
            MusicSection(title = I18n.t("Local Files"), tracks = tracks)
        )
    )

    override suspend fun search(query: String, kind: SearchKind, offset: Int): SearchResult {
        val q = query.trim().lowercase()
        val matched = if (q.isEmpty()) tracks else tracks.filter {
            it.name.lowercase().contains(q) || it.artistNames.lowercase().contains(q) || it.album.name.lowercase().contains(q)
        }
        return if (kind == SearchKind.TRACKS) SearchResult(tracks = matched) else SearchResult()
    }

    override suspend fun recent(): List<Track> = tracks
    override suspend fun liked(offset: Int): TrackPage = TrackPage(tracks = emptyList())

    override suspend fun album(id: String): AlbumPage {
        val matched = tracks.filter { it.album.id == id }
        val album = matched.firstOrNull()?.album ?: Album(id = id, name = id)
        return AlbumPage(album = album, tracks = matched)
    }

    override suspend fun artist(id: String): ArtistPage {
        val matched = tracks.filter { it.artists.orEmpty().any { a -> a.id == id || a.name == id } }
        return ArtistPage(artist = Artist(id = id, name = id), tracks = matched)
    }

    override suspend fun lyrics(id: String): RawLyrics = withContext(Dispatchers.IO) {
        val audioFile = fileMap[id] ?: return@withContext RawLyrics()
        val lrcFile = File(musicDir, "${audioFile.nameWithoutExtension}.lrc")
        if (lrcFile.isFile) return@withContext RawLyrics(lrc = lrcFile.readText(Charsets.UTF_8))
        if (audioFile.extension.equals("flac", ignoreCase = true)) {
            val embedded = parseFlacMetadata(audioFile)?.lyrics
            if (!embedded.isNullOrBlank()) return@withContext RawLyrics(lrc = embedded)
        }
        RawLyrics()
    }

    override suspend fun stream(id: String, quality: String): StreamInfo {
        val file = fileMap[id] ?: throw SourceError.Unavailable("找不到本地文件: $id")
        val ext = file.extension.lowercase()
        val isAlac = (ext == "m4a" || ext == "mp4") && detectM4aIsAlac(file)
        val isLossless = isAlac || ext in setOf("flac", "wav", "aiff", "aif")
        return StreamInfo(
            url = file.toURI().toString(),
            type = if (isAlac) "alac" else ext,
            quality = if (isLossless) "lossless" else "high",
            size = file.length()
        )
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val SOURCE_ID = "local"
        private const val MAX_FLAC_BLOCK_BYTES = 16 * 1024 * 1024

        /**
         * 原生解析 FLAC STREAMINFO / VORBIS_COMMENT（标题/歌手/专辑/内嵌歌词）/ PICTURE 封面。
         */
        fun parseFlacMetadata(file: File): FlacMetadata? {
            if (!file.isFile) return null
            return runCatching {
                RandomAccessFile(file, "r").use { raf ->
                    var offset = 0L
                    if (raf.length() >= 10) {
                        val prefix = ByteArray(10)
                        raf.readFully(prefix)
                        if (prefix[0] == 'I'.code.toByte() &&
                            prefix[1] == 'D'.code.toByte() &&
                            prefix[2] == '3'.code.toByte()
                        ) {
                            val tagSize = ((prefix[6].toInt() and 0x7F) shl 21) or
                                ((prefix[7].toInt() and 0x7F) shl 14) or
                                ((prefix[8].toInt() and 0x7F) shl 7) or
                                (prefix[9].toInt() and 0x7F)
                            val footer = if ((prefix[5].toInt() and 0x10) != 0) 10 else 0
                            offset = 10L + tagSize + footer
                        }
                    }
                    if (offset + 4 > raf.length()) return null
                    raf.seek(offset)
                    val magic = ByteArray(4)
                    raf.readFully(magic)
                    if (magic[0] != 'f'.code.toByte() || magic[1] != 'L'.code.toByte() ||
                        magic[2] != 'a'.code.toByte() || magic[3] != 'C'.code.toByte()
                    ) {
                        return null
                    }

                    var title: String? = null
                    var artist: String? = null
                    var album: String? = null
                    var lyrics: String? = null
                    var artworkData: ByteArray? = null
                    var artworkExt = "jpg"
                    var sampleRate = 0
                    var bitDepth = 0
                    var durationMs = 0L

                    for (ignored in 0 until 64) {
                        if (raf.filePointer + 4 > raf.length()) break
                        val blkHeader = ByteArray(4)
                        raf.readFully(blkHeader)
                        val isLast = (blkHeader[0].toInt() and 0x80) != 0
                        val blkType = blkHeader[0].toInt() and 0x7F
                        val blkLen = ((blkHeader[1].toInt() and 0xFF) shl 16) or
                            ((blkHeader[2].toInt() and 0xFF) shl 8) or
                            (blkHeader[3].toInt() and 0xFF)
                        val nextPos = raf.filePointer + blkLen
                        if (nextPos > raf.length()) break

                        if (blkType == 0 && blkLen >= 34) {
                            val info = ByteArray(34)
                            raf.readFully(info)
                            val b10 = info[10].toInt() and 0xFF
                            val b11 = info[11].toInt() and 0xFF
                            val b12 = info[12].toInt() and 0xFF
                            val b13 = info[13].toInt() and 0xFF
                            sampleRate = (b10 shl 12) or (b11 shl 4) or ((b12 ushr 4) and 0x0F)
                            bitDepth = (((b12 and 0x01) shl 4) or ((b13 ushr 4) and 0x0F)) + 1
                            val totalSamples = ((info[13].toLong() and 0x0F) shl 32) or
                                ((info[14].toLong() and 0xFF) shl 24) or
                                ((info[15].toLong() and 0xFF) shl 16) or
                                ((info[16].toLong() and 0xFF) shl 8) or
                                (info[17].toLong() and 0xFF)
                            if (sampleRate > 0 && totalSamples > 0) {
                                durationMs = (totalSamples * 1000L) / sampleRate
                            }
                        } else if (blkType == 4 && blkLen in 8..MAX_FLAC_BLOCK_BYTES) {
                            val payload = ByteArray(blkLen)
                            raf.readFully(payload)
                            var pos = 0
                            val vendorLen = readIntLE(payload, pos)
                            if (vendorLen != null && pos + 4 + vendorLen <= payload.size) {
                                pos += 4 + vendorLen
                                val count = readIntLE(payload, pos) ?: 0
                                pos += 4
                                for (i in 0 until minOf(count, 256)) {
                                    val len = readIntLE(payload, pos) ?: break
                                    if (len < 0 || pos + 4 + len > payload.size) break
                                    val line = String(payload, pos + 4, len, Charsets.UTF_8)
                                    pos += 4 + len
                                    val eq = line.indexOf('=')
                                    if (eq <= 0) continue
                                    val k = line.substring(0, eq).trim().uppercase()
                                    val v = line.substring(eq + 1).trim()
                                    if (v.isEmpty()) continue
                                    when (k) {
                                        "TITLE" -> if (title == null) title = v
                                        "ARTIST" -> if (artist == null) artist = v
                                        "ALBUM" -> if (album == null) album = v
                                        "LYRICS", "UNSYNCEDLYRICS" -> if (lyrics == null) lyrics = v
                                    }
                                }
                            }
                        } else if (blkType == 6 && artworkData == null && blkLen in 32..MAX_FLAC_BLOCK_BYTES) {
                            val payload = ByteArray(blkLen)
                            raf.readFully(payload)
                            var pos = 4 // picture type
                            val mimeLen = readIntBE(payload, pos)
                            if (mimeLen != null && mimeLen >= 0 && pos + 4 + mimeLen <= payload.size) {
                                val mime = String(payload, pos + 4, mimeLen, Charsets.US_ASCII).lowercase()
                                pos += 4 + mimeLen
                                val descLen = readIntBE(payload, pos)
                                if (descLen != null && descLen >= 0 && pos + 4 + descLen + 20 <= payload.size) {
                                    pos += 4 + descLen + 16 // width, height, depth, colors
                                    val imgLen = readIntBE(payload, pos)
                                    if (imgLen != null && imgLen > 0 && pos + 4 + imgLen <= payload.size) {
                                        artworkData = payload.copyOfRange(pos + 4, pos + 4 + imgLen)
                                        artworkExt = when {
                                            mime.contains("png") -> "png"
                                            mime.contains("webp") -> "webp"
                                            else -> "jpg"
                                        }
                                    }
                                }
                            }
                        }

                        raf.seek(nextPos)
                        if (isLast) break
                    }

                    FlacMetadata(
                        title = title,
                        artist = artist,
                        album = album,
                        lyrics = lyrics,
                        artworkData = artworkData,
                        artworkExt = artworkExt,
                        sampleRateHz = sampleRate,
                        bitDepth = bitDepth,
                        durationMs = durationMs
                    )
                }
            }.getOrNull()
        }

        /**
         * 轻量检测 MP4/M4A 容器内是否携带 ALAC 无损编码轨道（扫描前 256 KB 中的 `alac` sample entry 4CC）。
         */
        fun detectM4aIsAlac(file: File): Boolean {
            if (!file.isFile) return false
            return runCatching {
                val maxRead = minOf(file.length().toInt(), 256 * 1024)
                if (maxRead < 16) return false
                val buf = ByteArray(maxRead)
                file.inputStream().use { ins ->
                    var readTotal = 0
                    while (readTotal < maxRead) {
                        val n = ins.read(buf, readTotal, maxRead - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                }
                val target = byteArrayOf('a'.code.toByte(), 'l'.code.toByte(), 'a'.code.toByte(), 'c'.code.toByte())
                for (i in 4..(buf.size - 8)) {
                    if (buf[i] == target[0] && buf[i + 1] == target[1] &&
                        buf[i + 2] == target[2] && buf[i + 3] == target[3]
                    ) {
                        val size = ((buf[i - 4].toInt() and 0xFF) shl 24) or
                            ((buf[i - 3].toInt() and 0xFF) shl 16) or
                            ((buf[i - 2].toInt() and 0xFF) shl 8) or
                            (buf[i - 1].toInt() and 0xFF)
                        if (size in 28..256) return true
                    }
                }
                false
            }.getOrDefault(false)
        }

        /**
         * 修复老旧 MP3 ID3 标签中 GB18030 中文被误读为 ISO-8859-1 的乱码。
         */
        fun repairMojibakeTag(raw: String): String {
            if (raw.isEmpty()) return raw
            var hasHighLatin1 = false
            for (ch in raw) {
                val code = ch.code
                if (code > 0xFF) return raw // 已经包含真实 CJK/Unicode 字符
                if (code in 0x80..0xFF) hasHighLatin1 = true
            }
            if (!hasHighLatin1) return raw
            return runCatching {
                val rawBytes = raw.toByteArray(Charsets.ISO_8859_1)
                val decoder = Charset.forName("GB18030").newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                val decoded = decoder.decode(ByteBuffer.wrap(rawBytes)).toString()
                val hasCjk = decoded.any { it.code in 0x4E00..0x9FFF }
                if (hasCjk) decoded else raw
            }.getOrDefault(raw)
        }

        private fun readIntLE(b: ByteArray, offset: Int): Int? {
            if (offset < 0 || offset + 4 > b.size) return null
            val v = (b[offset].toInt() and 0xFF) or
                ((b[offset + 1].toInt() and 0xFF) shl 8) or
                ((b[offset + 2].toInt() and 0xFF) shl 16) or
                ((b[offset + 3].toInt() and 0xFF) shl 24)
            return if (v < 0) null else v
        }

        private fun readIntBE(b: ByteArray, offset: Int): Int? {
            if (offset < 0 || offset + 4 > b.size) return null
            val v = ((b[offset].toInt() and 0xFF) shl 24) or
                ((b[offset + 1].toInt() and 0xFF) shl 16) or
                ((b[offset + 2].toInt() and 0xFF) shl 8) or
                (b[offset + 3].toInt() and 0xFF)
            return if (v < 0) null else v
        }
    }
}
