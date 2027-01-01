package com.mojieniko.mygomusic.tv.core.local

import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.RawLyrics
import com.mojieniko.mygomusic.tv.core.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import kotlin.math.floor

@Serializable
data class OfflineTrackRecord(
    val compositeKey: String,
    val track: Track,
    val audioFileName: String,
    val lrcFileName: String? = null,
    val translationFileName: String? = null,
    val coverFileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val downloadedAtMs: Long = 0L
)

/**
 * 永久离线下载存储引擎：管理音频文件、双语 LRC 歌词与高清封面的原子落盘与索引持久化。
 */
class OfflineDownloadStore(val rootDir: File) {
    private val manifestFile = File(rootDir, "manifest.json")
    private val audioDir = File(rootDir, "audio")
    private val lyricsDir = File(rootDir, "lyrics")
    private val coversDir = File(rootDir, "covers")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val lock = Any()
    private val records = LinkedHashMap<String, OfflineTrackRecord>()

    init {
        rootDir.mkdirs()
        audioDir.mkdirs()
        lyricsDir.mkdirs()
        coversDir.mkdirs()
        loadManifest()
    }

    private fun loadManifest() = synchronized(lock) {
        records.clear()
        if (!manifestFile.isFile) return
        val list = runCatching {
            json.decodeFromString<List<OfflineTrackRecord>>(manifestFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
        for (rec in list) {
            val f = File(audioDir, rec.audioFileName)
            if (f.isFile && f.length() > 0L) {
                records[rec.compositeKey] = rec
            }
        }
    }

    private fun persistManifestLocked() {
        val tmp = File(rootDir, "manifest.json.tmp")
        val content = json.encodeToString(records.values.toList())
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(manifestFile)) {
            manifestFile.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun allRecords(): List<OfflineTrackRecord> = synchronized(lock) {
        records.values.sortedByDescending { it.downloadedAtMs }
    }

    fun downloadedKeys(): Set<String> = synchronized(lock) {
        records.keys.toSet()
    }

    fun isDownloaded(compositeKey: String): Boolean = synchronized(lock) {
        val rec = records[compositeKey] ?: return false
        File(audioDir, rec.audioFileName).let { it.isFile && it.length() > 0L }
    }

    fun audioFile(compositeKey: String): File? = synchronized(lock) {
        val rec = records[compositeKey] ?: return null
        File(audioDir, rec.audioFileName).takeIf { it.isFile && it.length() > 0L }
    }

    fun coverFile(compositeKey: String): File? = synchronized(lock) {
        val name = records[compositeKey]?.coverFileName ?: return null
        File(coversDir, name).takeIf { it.isFile && it.length() > 0L }
    }

    fun lyrics(compositeKey: String): RawLyrics? = synchronized(lock) {
        val rec = records[compositeKey] ?: return null
        val lrc = rec.lrcFileName?.let { File(lyricsDir, it) }
            ?.takeIf { it.isFile }
            ?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }
        val tr = rec.translationFileName?.let { File(lyricsDir, it) }
            ?.takeIf { it.isFile }
            ?.let { runCatching { it.readText(Charsets.UTF_8) }.getOrNull() }
        if (lrc.isNullOrBlank() && tr.isNullOrBlank()) null else RawLyrics(lrc = lrc, translation = tr)
    }

    fun totalBytes(): Long = synchronized(lock) {
        records.values.sumOf { it.fileSizeBytes }
    }

    fun saveDownloadedTrack(
        track: Track,
        tempAudioFile: File,
        fileExt: String,
        lrcText: String? = null,
        translationLrc: String? = null,
        coverBytes: ByteArray? = null
    ): OfflineTrackRecord {
        require(tempAudioFile.isFile && tempAudioFile.length() > 0L) { "Empty offline audio file" }
        val hash = sha256Hex(track.compositeKey)
        val cleanExt = fileExt.trim().trimStart('.').lowercase()
            .takeIf { it.matches(Regex("[a-z0-9]{2,5}")) } ?: "m4a"
        val audioName = "$hash.$cleanExt"
        val targetAudio = File(audioDir, audioName)
        audioDir.mkdirs()

        val tmpCopy = File(audioDir, "$audioName.tmp")
        tempAudioFile.copyTo(tmpCopy, overwrite = true)
        if (!tmpCopy.renameTo(targetAudio)) {
            tmpCopy.copyTo(targetAudio, overwrite = true)
            tmpCopy.delete()
        }

        var lrcName: String? = null
        if (!lrcText.isNullOrBlank()) {
            lyricsDir.mkdirs()
            val f = File(lyricsDir, "$hash.lrc")
            f.writeText(lrcText, Charsets.UTF_8)
            lrcName = f.name
        }
        var trName: String? = null
        if (!translationLrc.isNullOrBlank()) {
            lyricsDir.mkdirs()
            val f = File(lyricsDir, "$hash.tr.lrc")
            f.writeText(translationLrc, Charsets.UTF_8)
            trName = f.name
        }
        var coverName: String? = null
        var coverUri: String? = track.album.imageUrl
        if (coverBytes != null && coverBytes.isNotEmpty()) {
            coversDir.mkdirs()
            val f = File(coversDir, "$hash.jpg")
            f.writeBytes(coverBytes)
            coverName = f.name
            coverUri = f.toURI().toString()
        }

        val storedTrack = track.copy(
            album = Album(
                id = track.album.id,
                name = track.album.name,
                imageUrl = coverUri,
                artists = track.album.artists,
                released = track.album.released,
                saved = track.album.saved
            )
        )
        val totalSize = targetAudio.length() + (coverBytes?.size?.toLong() ?: 0L)
        val record = OfflineTrackRecord(
            compositeKey = track.compositeKey,
            track = storedTrack,
            audioFileName = audioName,
            lrcFileName = lrcName,
            translationFileName = trName,
            coverFileName = coverName,
            fileSizeBytes = totalSize,
            downloadedAtMs = System.currentTimeMillis()
        )
        synchronized(lock) {
            records[track.compositeKey]?.let { prev ->
                if (prev.audioFileName != audioName) File(audioDir, prev.audioFileName).delete()
            }
            records[track.compositeKey] = record
            persistManifestLocked()
        }
        return record
    }

    fun delete(compositeKey: String): Boolean = synchronized(lock) {
        val removed = records.remove(compositeKey) ?: return false
        File(audioDir, removed.audioFileName).delete()
        removed.lrcFileName?.let { File(lyricsDir, it).delete() }
        removed.translationFileName?.let { File(lyricsDir, it).delete() }
        removed.coverFileName?.let { File(coversDir, it).delete() }
        persistManifestLocked()
        true
    }

    fun clearAll() = synchronized(lock) {
        records.clear()
        audioDir.listFiles()?.forEach { it.delete() }
        lyricsDir.listFiles()?.forEach { it.delete() }
        coversDir.listFiles()?.forEach { it.delete() }
        persistManifestLocked()
    }

    companion object {
        private fun sha256Hex(raw: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(raw.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(32)

        /**
         * 将 `RawLyrics` 序列化为标准 LRC 原文与译文对。
         */
        fun serializeRawLyrics(raw: RawLyrics?): Pair<String?, String?> {
            if (raw == null) return null to null
            if (!raw.lrc.isNullOrBlank()) return raw.lrc to raw.translation?.takeIf { it.isNotBlank() }
            val lines = raw.lines.orEmpty()
            if (lines.isEmpty()) return null to null

            fun fmtTag(ms: Long): String {
                val safe = ms.coerceAtLeast(0L)
                val secTotal = safe / 1000.0
                val min = floor(secTotal / 60.0).toInt()
                val sec = (secTotal - min * 60.0)
                val secInt = floor(sec).toInt()
                val centi = ((sec - secInt) * 100.0).toInt().coerceIn(0, 99)
                return "[%02d:%02d.%02d]".format(min, secInt, centi)
            }

            val origBuilder = StringBuilder()
            val trBuilder = StringBuilder()
            for (line in lines) {
                val tag = fmtTag(line.start)
                val txt = line.text.orEmpty().trim()
                if (txt.isNotEmpty()) origBuilder.append(tag).append(txt).append('\n')
                val tr = line.translation.orEmpty().trim()
                if (tr.isNotEmpty()) trBuilder.append(tag).append(tr).append('\n')
            }
            return origBuilder.toString().takeIf { it.isNotBlank() } to
                trBuilder.toString().takeIf { it.isNotBlank() }
        }

        /**
         * 依据流类型 / MIME / URL 推断离线音频文件扩展名。
         */
        fun preferredAudioExt(streamType: String?, mimeType: String?, url: String): String {
            val combined = listOfNotNull(streamType, mimeType).joinToString(" ").lowercase()
            return when {
                combined.contains("flac") -> "flac"
                combined.contains("wav") -> "wav"
                combined.contains("opus") -> "opus"
                combined.contains("ogg") || combined.contains("vorbis") -> "ogg"
                combined.contains("mpeg") || combined.contains("mp3") -> "mp3"
                combined.contains("aac") -> "aac"
                combined.contains("alac") || combined.contains("mp4") || combined.contains("m4a") -> "m4a"
                else -> {
                    val pathExt = url.substringBefore('?').substringBefore('#')
                        .substringAfterLast('/', "")
                        .substringAfterLast('.', "")
                        .lowercase()
                    when (pathExt) {
                        "flac", "wav", "mp3", "m4a", "aac", "ogg", "opus" -> pathExt
                        else -> "m4a"
                    }
                }
            }
        }
    }
}
