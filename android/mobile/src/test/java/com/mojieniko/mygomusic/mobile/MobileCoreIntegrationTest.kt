package com.mojieniko.mygomusic.mobile

import com.mojieniko.mygomusic.mobile.ui.components.formatDuration
import com.mojieniko.mygomusic.mobile.ui.components.formatMobileAudioBadge
import com.mojieniko.mygomusic.mobile.ui.settings.isCommunityPluginInstalled
import com.mojieniko.mygomusic.mobile.ui.signin.decodeQRCodeDataUri
import com.mojieniko.mygomusic.mobile.ui.signin.isDirectQRImageUrl
import com.mojieniko.mygomusic.mobile.ui.signin.matchesWebSignInUntil
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.local.LocalMusicSource
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.model.AppSettings
import com.mojieniko.mygomusic.tv.core.model.AppThemeMode
import com.mojieniko.mygomusic.tv.core.model.AudioQuality
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.RawLyricLine
import com.mojieniko.mygomusic.tv.core.model.RawLyricWord
import com.mojieniko.mygomusic.tv.core.model.RawLyrics
import com.mojieniko.mygomusic.tv.core.player.AudioOutputCandidate
import com.mojieniko.mygomusic.tv.core.player.selectPreferredOutputDevice
import com.mojieniko.mygomusic.tv.core.state.AppState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MobileCoreIntegrationTest {

    @Test
    fun `matchesWebSignInUntil requires every cookie key to be non-empty`() {
        assertTrue(matchesWebSignInUntil(listOf("SESSDATA"), "bili_jct=abc; SESSDATA=xyz123"))
        assertTrue(matchesWebSignInUntil(listOf("SESSDATA", "bili_jct"), "bili_jct=abc; SESSDATA=xyz123"))
        assertFalse(matchesWebSignInUntil(listOf("SESSDATA", "bili_jct"), "SESSDATA=xyz123"))
        assertFalse(matchesWebSignInUntil(listOf("SESSDATA"), "SESSDATA=; bili_jct=abc"))
        assertFalse(matchesWebSignInUntil(emptyList(), "SESSDATA=xyz123"))
    }

    @Test
    fun `isDirectQRImageUrl distinguishes image files from kugou and bilibili qr pages`() {
        assertFalse(isDirectQRImageUrl("https://h5.kugou.com/apps/loginQRCode/html/index.html?qrcode=abc"))
        assertFalse(isDirectQRImageUrl("https://passport.bilibili.com/h5-app/passport/login/scan?navhide=1&qrcode_key=xyz"))
        assertFalse(isDirectQRImageUrl("https://music.163.com/login?codekey=abcdef"))
        assertTrue(isDirectQRImageUrl("https://cdn.example.com/qr/login.png"))
        assertTrue(isDirectQRImageUrl("https://cdn.example.com/code.JPG?token=1#top"))
    }

    @Test
    fun `decodeQRCodeDataUri decodes valid image data uri and rejects non data uri`() {
        val sample = java.util.Base64.getEncoder().encodeToString("png-bytes".toByteArray())
        val decoded = decodeQRCodeDataUri("data:image/png;base64,$sample")
        assertNotNull(decoded)
        assertEquals("png-bytes", String(decoded!!))
        assertNull(decodeQRCodeDataUri("https://h5.kugou.com/apps/loginQRCode/html/index.html?qrcode=abc"))
        assertNull(decodeQRCodeDataUri("data:image/png;base64,"))
    }

    @Test
    fun `appSettings keeps backward-compatible defaults for themeMode and cellularQuality`() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacyJson = """{"source":"kugou-lite","wifiQuality":"lossless"}"""
        val decoded = json.decodeFromString<AppSettings>(legacyJson)
        assertEquals(AudioQuality.LOSSLESS, decoded.wifiQuality)
        assertEquals(AudioQuality.HIGH, decoded.cellularQuality)
        assertEquals(AppThemeMode.SYSTEM, decoded.themeMode)

        assertEquals(AppThemeMode.DARK, AppThemeMode.fromRaw("dark"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromRaw("light"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromRaw("unknown"))
    }

    @Test
    fun `formatDuration renders clean mm ss`() {
        assertEquals("0:00", formatDuration(0.0))
        assertEquals("0:00", formatDuration(-5.0))
        assertEquals("0:09", formatDuration(9.4))
        assertEquals("3:45", formatDuration(225.0))
    }

    @Test
    fun `formatMobileAudioBadge distinguishes hi-res lossless and lossy`() {
        val hiRes = AudioSignalPathInfo(
            sourceName = "Test",
            deliveryMode = "Stream",
            codecFormat = "FLAC",
            qualityTier = "Lossless",
            isLossless = true,
            sampleRateHz = 96_000,
            bitDepth = 24,
            transitionMode = "Gapless",
            outputDeviceName = "Speaker",
            outputPortType = "Speaker"
        )
        assertEquals(I18n.t("Hi-Res Lossless"), formatMobileAudioBadge(hiRes))

        val lossy = hiRes.copy(
            codecFormat = "audio/mp3",
            isLossless = false,
            sampleRateHz = 44_100,
            bitDepth = 16
        )
        assertEquals("MP3", formatMobileAudioBadge(lossy))

        val fallbackAudio = hiRes.copy(
            codecFormat = "Audio",
            isLossless = false,
            qualityTier = "Standard"
        )
        assertEquals("Standard", formatMobileAudioBadge(fallbackAudio))
    }

    @Test
    fun `lyrics fromSource merges independent translation lrc`() {
        val raw = RawLyrics(
            lines = listOf(
                RawLyricLine(
                    start = 1_000L,
                    end = 4_000L,
                    text = "Hello world",
                    words = listOf(RawLyricWord(1_000L, 2_000L, "Hello "), RawLyricWord(2_000L, 4_000L, "world"))
                )
            ),
            translation = "[00:01.00]你好世界"
        )
        val built = LyricsEngine.fromSource(raw)
        assertEquals(1, built.size)
        assertEquals("你好世界", built.first().translation)
    }

    @Test
    fun `extractDominantColorFromPixels picks vivid hue instead of muddy gray`() {
        // 80% 灰白背景 + 20% 鲜明深蓝色
        val gray = 0xFFCCCCCC.toInt()
        val blue = 0xFF1A4FD6.toInt()
        val pixels = IntArray(100) { i -> if (i < 20) blue else gray }
        val rgb = ArtworkLoader.extractDominantColorFromPixels(pixels)
        assertNotNull(rgb)
        assertTrue("Expected dominant blue > red", rgb!!.safeB > rgb.safeR + 0.35)
    }

    @Test
    fun `isCommunityPluginInstalled matches repo exactly ignoring case`() {
        val installed = setOf("mojieniko/kugou-lite", "example/netease")
        assertTrue(isCommunityPluginInstalled("MoJieNiko/Kugou-Lite", installed))
        assertFalse(isCommunityPluginInstalled("mojieniko/kugou", installed))
        assertFalse(isCommunityPluginInstalled("other/kugou-lite", installed))
    }

    @Test
    fun `selectPreferredOutputDevice prefers builtin speaker over earpiece and external audio over speaker`() {
        val builtinOnly = listOf(
            AudioOutputCandidate(type = android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, productName = "Earpiece"),
            AudioOutputCandidate(type = android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, productName = "Speaker")
        )
        val (name1, label1) = selectPreferredOutputDevice(builtinOnly, isBluetoothA2dpActive = false)
        assertEquals("Speaker", name1)
        assertEquals("Speaker", label1)

        val withBt = builtinOnly + AudioOutputCandidate(
            type = android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            productName = "AirPods Pro"
        )
        val (name2, label2) = selectPreferredOutputDevice(withBt, isBluetoothA2dpActive = true)
        assertEquals("AirPods Pro", name2)
        assertEquals("Bluetooth", label2)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `network type update switches quality and freezes while offline`() {
        val tempDir: File = Files.createTempDirectory("mygo-mobile-test").toFile()
        val testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        var playerEngine: com.mojieniko.mygomusic.tv.core.player.PlayerEngine? = null
        try {
            val localSource = LocalMusicSource(File(tempDir, "local"))
            playerEngine = com.mojieniko.mygomusic.tv.core.player.PlayerEngine(
                context = android.app.Application(),
                sessionFile = File(tempDir, "session.json"),
                sourceResolver = { localSource },
                qualityProvider = { AudioQuality.LOSSLESS }
            )
            val state = AppState(
                baseDataDir = tempDir,
                localSource = localSource,
                player = playerEngine,
                allowWebSignInWithQR = true,
                defaultDeviceName = "Android Phone"
            )
            state.updateSettings {
                it.copy(
                    wifiQuality = AudioQuality.LOSSLESS,
                    cellularQuality = AudioQuality.STANDARD
                )
            }

            state.updateNetworkType(isConnected = true, isCellular = false)
            assertFalse(state.isOnCellularNetwork.value)
            assertEquals(AudioQuality.LOSSLESS, state.resolveEffectiveStreamingQuality())

            state.updateNetworkType(isConnected = true, isCellular = true)
            assertTrue(state.isOnCellularNetwork.value)
            assertEquals(AudioQuality.STANDARD, state.resolveEffectiveStreamingQuality())

            // 离线时冻结当前状态，防止缓存键漂移
            state.updateNetworkType(isConnected = false, isCellular = false)
            assertTrue(state.isOnCellularNetwork.value)
            assertEquals(AudioQuality.STANDARD, state.resolveEffectiveStreamingQuality())
        } finally {
            playerEngine?.release()
            Dispatchers.resetMain()
            tempDir.deleteRecursively()
        }
    }
}
