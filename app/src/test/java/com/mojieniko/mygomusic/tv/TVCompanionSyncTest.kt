package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.companion.TVCompanionSyncPayload
import com.mojieniko.mygomusic.tv.companion.TVCompanionSyncService
import com.mojieniko.mygomusic.tv.core.model.AccentColorPreset
import com.mojieniko.mygomusic.tv.core.model.AppLanguage
import com.mojieniko.mygomusic.tv.core.model.AppSettings
import com.mojieniko.mygomusic.tv.core.model.AudioQuality
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64

class TVCompanionSyncTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun sanitizeRelativePathBlocksTraversal() {
        assertNull(TVCompanionSyncService.sanitizedRelativePath("../evil.js"))
        assertNull(TVCompanionSyncService.sanitizedRelativePath("a/../../b.js"))
        assertNull(TVCompanionSyncService.sanitizedRelativePath(".DS_Store"))
        assertEquals("src/index.js", TVCompanionSyncService.sanitizedRelativePath("src\\index.js"))
    }

    @Test
    fun applyPayloadMatchesSwiftJsonEncoderFormat() {
        val manifestBytes = """{"id":"kugou-lite","name":"Kugou Lite","version":"1.0.0","main":"index.js"}""".toByteArray()
        val indexBytes = """export function home() { return { title: "Hi", sections: [] }; }""".toByteArray()
        val storageBytes = """{"cookie":"abc=123"}""".toByteArray()

        // 模拟 Apple 端 JSONEncoder 输出（Base64 Data、秒级浮点 exportedAt、stageStyle 空串 ""）
        val swiftPayloadJson = """
            {
              "version": 1,
              "sourceDeviceName": "iPhone 16 Pro",
              "exportedAt": 1766750000.5,
              "options": {
                "includePlugins": true,
                "includePluginCredentials": true,
                "includeSettings": true,
                "includePlaybackSession": false
              },
              "plugins": [
                {
                  "id": "kugou-lite",
                  "name": "Kugou Lite",
                  "version": "1.0.0",
                  "files": [
                    { "relativePath": "plugin.json", "data": "${Base64.getEncoder().encodeToString(manifestBytes)}" },
                    { "relativePath": "index.js", "data": "${Base64.getEncoder().encodeToString(indexBytes)}" }
                  ]
                }
              ],
              "pluginData": {
                "kugou-lite": {
                  "storageJSON": "${Base64.getEncoder().encodeToString(storageBytes)}"
                }
              },
              "portableSettings": {
                "activeSourceID": "kugou-lite",
                "disabledPlugins": [],
                "wifiQuality": "lossless",
                "gaplessPlayback": true,
                "accentPreset": "amberGold",
                "stageStyle": "",
                "stageSparks": true,
                "hotComments": true,
                "language": "zh-CN"
              }
            }
        """.trimIndent()

        val payload = json.decodeFromString<TVCompanionSyncPayload>(swiftPayloadJson)
        val tmpRoot = createTempDir("mygo-sync-test")
        try {
            val pluginsDir = File(tmpRoot, "plugins")
            val dataDir = File(tmpRoot, "plugin-data")
            val sessionFile = File(tmpRoot, "session.json")
            var updatedSettings: AppSettings? = null
            var reloaded = false
            var switched: String? = null

            val report = TVCompanionSyncService.applyPayload(
                payload = payload,
                pluginsDir = pluginsDir,
                pluginDataDir = dataDir,
                sessionFile = sessionFile,
                currentSettings = AppSettings(),
                onSettingsUpdated = { updatedSettings = it },
                onReloadPlugins = { reloaded = true },
                onSwitchSource = { switched = it; true },
                onRestoreSession = {}
            )

            assertTrue(report.ok)
            assertEquals(listOf("kugou-lite"), report.syncedPluginIDs)
            assertEquals(listOf("kugou-lite"), report.syncedCredentialIDs)
            assertTrue(reloaded)
            assertEquals("kugou-lite", switched)
            assertTrue(File(pluginsDir, "kugou-lite/plugin.json").isFile)
            assertEquals("""{"cookie":"abc=123"}""", File(dataDir, "kugou-lite/storage.json").readText())
            assertEquals(AudioQuality.LOSSLESS, updatedSettings?.wifiQuality)
            assertEquals(AccentColorPreset.AMBER_GOLD, updatedSettings?.accentPreset)
            assertEquals(StageStyle.FLOW, updatedSettings?.stageStyle)
            assertEquals(AppLanguage.CHINESE, updatedSettings?.language)
        } finally {
            tmpRoot.deleteRecursively()
        }
    }
}
