package com.mojieniko.mygomusic.tv.core.local

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class EpisodeProgressRecord(
    val positionSec: Double,
    val durationSec: Double,
    val updatedAtMs: Long
)

/**
 * 播客单集断点续播存储（对齐 Apple 端逻辑）：
 * - < 5s 忽略写入；
 * - 剩余 < 15s 或进度 >= 97%（且时长 > 30s）自动清除视为已播完；
 * - 最多保留最近 200 条记录。
 */
class EpisodeProgressStore(private val storageFile: File) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val lock = Any()
    private val entries = LinkedHashMap<String, EpisodeProgressRecord>()

    init {
        storageFile.parentFile?.mkdirs()
        load()
    }

    private fun load() = synchronized(lock) {
        entries.clear()
        if (!storageFile.isFile) return
        val decoded = runCatching {
            json.decodeFromString<Map<String, EpisodeProgressRecord>>(storageFile.readText(Charsets.UTF_8))
        }.getOrDefault(emptyMap())
        entries.putAll(decoded)
    }

    private fun persistLocked() {
        if (entries.size > MAX_ENTRIES) {
            val toKeep = entries.entries
                .sortedByDescending { it.value.updatedAtMs }
                .take(MAX_ENTRIES)
                .map { it.key to it.value }
            entries.clear()
            toKeep.forEach { (k, v) -> entries[k] = v }
        }
        val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
        val content = json.encodeToString(entries.toMap())
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(storageFile)) {
            storageFile.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun saveProgress(compositeKey: String, positionSec: Double, durationSec: Double) {
        if (compositeKey.isBlank() || !positionSec.isFinite() || !durationSec.isFinite()) return
        synchronized(lock) {
            val completed = durationSec > 30.0 && (
                (durationSec - positionSec) < 15.0 || (positionSec / durationSec) >= 0.97
                )
            if (completed) {
                if (entries.remove(compositeKey) != null) persistLocked()
                return
            }
            if (positionSec < 5.0) return
            entries[compositeKey] = EpisodeProgressRecord(
                positionSec = positionSec,
                durationSec = durationSec,
                updatedAtMs = System.currentTimeMillis()
            )
            persistLocked()
        }
    }

    fun resumePosition(compositeKey: String): Double? = synchronized(lock) {
        entries[compositeKey]?.positionSec?.takeIf { it > 1.0 }
    }

    fun clear(compositeKey: String) = synchronized(lock) {
        if (entries.remove(compositeKey) != null) persistLocked()
    }

    fun allEntries(): Map<String, EpisodeProgressRecord> = synchronized(lock) {
        entries.toMap()
    }

    companion object {
        private const val MAX_ENTRIES = 200
    }
}
