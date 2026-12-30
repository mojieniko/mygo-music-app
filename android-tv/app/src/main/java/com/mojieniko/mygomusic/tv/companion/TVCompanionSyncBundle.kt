package com.mojieniko.mygomusic.tv.companion

import com.mojieniko.mygomusic.tv.core.model.AccentColorPreset
import com.mojieniko.mygomusic.tv.core.model.AppLanguage
import com.mojieniko.mygomusic.tv.core.model.AppSettings
import com.mojieniko.mygomusic.tv.core.model.AudioQuality
import com.mojieniko.mygomusic.tv.core.model.Base64ByteArraySerializer
import com.mojieniko.mygomusic.tv.core.model.Base64NullableByteArraySerializer
import com.mojieniko.mygomusic.tv.core.model.PluginOrigin
import com.mojieniko.mygomusic.tv.core.model.SavedPlaybackSession
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import com.mojieniko.mygomusic.tv.core.plugin.PluginInstaller
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * 与 Apple 端 `TVCompanionSyncBundle.swift` 100% 互通的同步模型与安全原子落盘导入器。
 */

@Serializable
data class TVCompanionSyncOptions(
    val includePlugins: Boolean = true,
    val includePluginCredentials: Boolean = true,
    val includeSettings: Boolean = true,
    val includePlaybackSession: Boolean = false
)

@Serializable
data class TVCompanionSyncedFile(
    val relativePath: String,
    @Serializable(with = Base64ByteArraySerializer::class)
    val data: ByteArray
)

@Serializable
data class TVCompanionSyncedPluginArchive(
    val id: String,
    val name: String,
    val version: String? = null,
    val origin: PluginOrigin? = null,
    val files: List<TVCompanionSyncedFile> = emptyList()
)

@Serializable
data class TVCompanionSyncedPluginData(
    @Serializable(with = Base64NullableByteArraySerializer::class)
    val settingsJSON: ByteArray? = null,
    @Serializable(with = Base64NullableByteArraySerializer::class)
    val grantedJSON: ByteArray? = null,
    @Serializable(with = Base64NullableByteArraySerializer::class)
    val storageJSON: ByteArray? = null
)

@Serializable
data class TVCompanionPortableSettings(
    val activeSourceID: String = "",
    val disabledPlugins: List<String> = emptyList(),
    val wifiQuality: String = "lossless",
    val gaplessPlayback: Boolean = true,
    val accentPreset: String = "crimson",
    val stageStyle: String = "",
    val stageSparks: Boolean = true,
    val hotComments: Boolean = true,
    val language: String = "system",
    val githubToken: String? = null
)

@Serializable
data class TVCompanionSyncPayload(
    val version: Int = 1,
    val sourceDeviceName: String = "",
    val exportedAt: Double = 0.0, // Unix epoch 秒（浮点），与 Swift TimeInterval 一致
    val options: TVCompanionSyncOptions = TVCompanionSyncOptions(),
    val plugins: List<TVCompanionSyncedPluginArchive> = emptyList(),
    val pluginData: Map<String, TVCompanionSyncedPluginData> = emptyMap(),
    val portableSettings: TVCompanionPortableSettings? = null,
    @Serializable(with = Base64NullableByteArraySerializer::class)
    val playbackSessionJSON: ByteArray? = null
)

@Serializable
data class TVCompanionSyncApplyReport(
    val ok: Boolean = true,
    val sourceDeviceName: String = "",
    val syncedPluginIDs: List<String> = emptyList(),
    val syncedCredentialIDs: List<String> = emptyList(),
    val appliedSettings: Boolean = false,
    val switchedSourceID: String? = null,
    val restoredPlaybackSession: Boolean = false
)

object TVCompanionSyncService {
    const val MAX_PAYLOAD_BYTES = 32 * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun sanitizedRelativePath(raw: String): String? {
        val replaced = raw.replace('\\', '/')
        val trimmed = replaced.trim('/', ' ')
        if (trimmed.isEmpty() || trimmed.startsWith("/")) return null
        val parts = trimmed.split('/')
        if (parts.isEmpty()) return null
        for (p in parts) {
            if (p.isEmpty() || p == "." || p == "..") return null
        }
        val cleaned = parts.joinToString("/")
        if (cleaned.contains(".DS_Store") || cleaned.endsWith(".transpiled-cache-v2.json")) {
            return null
        }
        return cleaned
    }

    /**
     * 安全校验并原子合并来自 iPhone 的同步包，保留电视端独有插件与专属偏好。
     */
    fun applyPayload(
        payload: TVCompanionSyncPayload,
        pluginsDir: File,
        pluginDataDir: File,
        sessionFile: File,
        currentSettings: AppSettings,
        onSettingsUpdated: (AppSettings) -> Unit,
        onReloadPlugins: () -> Unit,
        onSwitchSource: (String) -> Boolean,
        onRestoreSession: (SavedPlaybackSession) -> Unit
    ): TVCompanionSyncApplyReport {
        pluginsDir.mkdirs()
        pluginDataDir.mkdirs()

        val syncedPluginIDs = mutableListOf<String>()
        val syncedCredentialIDs = mutableListOf<String>()

        // 1. 原子落盘插件目录
        if (payload.options.includePlugins) {
            for (archive in payload.plugins) {
                val pid = archive.id.trim()
                require(pid != "demo" && PluginInstaller.isValidPluginID(pid)) { "Invalid plugin id: $pid" }
                require(archive.files.any { sanitizedRelativePath(it.relativePath) == "plugin.json" }) {
                    "Missing plugin.json in $pid"
                }

                val staging = File(pluginsDir, ".sync-${UUID.randomUUID()}").apply { mkdirs() }
                val target = File(pluginsDir, pid)
                val backup = File(pluginsDir, ".sync-bak-${UUID.randomUUID()}")
                try {
                    val stdStaging = staging.canonicalPath + File.separator
                    for (file in archive.files) {
                        val safeRel = sanitizedRelativePath(file.relativePath)
                            ?: throw IllegalArgumentException("Unsafe relative path in $pid: ${file.relativePath}")
                        val dest = File(staging, safeRel)
                        if (!dest.canonicalPath.startsWith(stdStaging)) {
                            throw IllegalArgumentException("Path traversal blocked in $pid")
                        }
                        dest.parentFile?.mkdirs()
                        dest.writeBytes(file.data)
                    }

                    archive.origin?.let { origin ->
                        val originFile = File(staging, ".origin.json")
                        if (!originFile.exists()) {
                            originFile.writeText(json.encodeToString(PluginOrigin.serializer(), origin), Charsets.UTF_8)
                        }
                    }

                    if (target.exists()) target.renameTo(backup)
                    if (!staging.renameTo(target)) {
                        staging.copyRecursively(target, overwrite = true)
                    }
                    syncedPluginIDs.add(pid)
                } catch (e: Exception) {
                    if (backup.exists() && !target.exists()) backup.renameTo(target)
                    throw e
                } finally {
                    staging.deleteRecursively()
                    backup.deleteRecursively()
                }
            }
        }

        // 2. 落盘各插件配置、授权与登录凭据
        if (payload.options.includePluginCredentials) {
            for ((rawPid, entry) in payload.pluginData) {
                val pid = rawPid.trim()
                if (pid == "demo" || !PluginInstaller.isValidPluginID(pid)) continue
                val dir = File(pluginDataDir, pid).apply { mkdirs() }
                var touched = false
                entry.settingsJSON?.let { File(dir, "settings.json").writeBytes(it); touched = true }
                entry.grantedJSON?.let { File(dir, "granted.json").writeBytes(it); touched = true }
                entry.storageJSON?.let { File(dir, "storage.json").writeBytes(it); touched = true }
                File(dir, ".transpiled-cache-v2.json").delete()
                if (touched) syncedCredentialIDs.add(pid)
            }
            syncedCredentialIDs.sort()
        }

        // 3. 合并跨端通用偏好
        var appliedSettings = false
        var desiredSourceId: String? = null
        val portable = payload.portableSettings
        if (payload.options.includeSettings && portable != null) {
            val syncedIdsSet = (syncedPluginIDs + syncedCredentialIDs).toSet()
            val mergedDisabled = (currentSettings.disabledPlugins.toSet() - syncedIdsSet) + portable.disabledPlugins
            val quality = AudioQuality.fromRaw(portable.wifiQuality)
            val next = currentSettings.copy(
                wifiQuality = quality,
                quality = quality,
                gaplessPlayback = portable.gaplessPlayback,
                accentPreset = AccentColorPreset.fromRaw(portable.accentPreset),
                stageStyle = StageStyle.fromRaw(portable.stageStyle),
                stageSparks = portable.stageSparks,
                hotComments = portable.hotComments,
                language = AppLanguage.fromRaw(portable.language),
                githubToken = portable.githubToken?.takeIf { it.isNotEmpty() } ?: currentSettings.githubToken,
                disabledPlugins = mergedDisabled.sorted(),
                source = portable.activeSourceID.ifEmpty { currentSettings.source }
            )
            onSettingsUpdated(next)
            appliedSettings = true
            desiredSourceId = portable.activeSourceID.takeIf { it.isNotEmpty() }
        }

        // 4. 热重载插件与音源
        if (syncedPluginIDs.isNotEmpty() || syncedCredentialIDs.isNotEmpty()) {
            onReloadPlugins()
        }
        val switchedSource = if (desiredSourceId != null && onSwitchSource(desiredSourceId)) desiredSourceId else null

        // 5. 可选播放会话接力
        var restored = false
        if (payload.options.includePlaybackSession) {
            val raw = payload.playbackSessionJSON
            if (raw != null && raw.isNotEmpty()) {
                runCatching {
                    val session = json.decodeFromString<SavedPlaybackSession>(raw.toString(Charsets.UTF_8))
                    if (session.queue.isNotEmpty()) {
                        sessionFile.parentFile?.mkdirs()
                        sessionFile.writeBytes(raw)
                        onRestoreSession(session)
                        restored = true
                    }
                }
            }
        }

        return TVCompanionSyncApplyReport(
            ok = true,
            sourceDeviceName = payload.sourceDeviceName,
            syncedPluginIDs = syncedPluginIDs.sorted(),
            syncedCredentialIDs = syncedCredentialIDs,
            appliedSettings = appliedSettings,
            switchedSourceID = switchedSource,
            restoredPlaybackSession = restored
        )
    }
}
