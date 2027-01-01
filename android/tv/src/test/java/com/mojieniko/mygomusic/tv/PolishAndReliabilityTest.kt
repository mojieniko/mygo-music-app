package com.mojieniko.mygomusic.tv

import android.media.AudioDeviceInfo
import androidx.compose.ui.input.key.Key
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.model.AppLanguage
import com.mojieniko.mygomusic.tv.core.model.AppSettings
import com.mojieniko.mygomusic.tv.core.model.Base64ByteArraySerializer
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.player.AudioOutputCandidate
import com.mojieniko.mygomusic.tv.core.player.detectLosslessAudioFormat
import com.mojieniko.mygomusic.tv.core.player.selectPreferredOutputDevice
import com.mojieniko.mygomusic.tv.ui.components.decodeQRCodeDataUri
import com.mojieniko.mygomusic.tv.ui.nowplaying.shouldConsumeStageWakeKey
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class)
class PolishAndReliabilityTest {
    @Test
    fun outputDevicePrefersBluetoothAndUsbOverHdmi() {
        val hdmiAndBt = listOf(
            AudioOutputCandidate(AudioDeviceInfo.TYPE_HDMI, "HDMI Output"),
            AudioOutputCandidate(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "小爱触屏音箱-4258")
        )
        assertEquals(
            "小爱触屏音箱-4258" to "Bluetooth",
            selectPreferredOutputDevice(hdmiAndBt, isBluetoothA2dpActive = true)
        )
        assertEquals(
            "小爱触屏音箱-4258" to "Bluetooth",
            selectPreferredOutputDevice(hdmiAndBt, isBluetoothA2dpActive = false)
        )

        val hdmiAndUsb = listOf(
            AudioOutputCandidate(AudioDeviceInfo.TYPE_HDMI, "HDMI Output"),
            AudioOutputCandidate(AudioDeviceInfo.TYPE_USB_DEVICE, "Topping DAC")
        )
        assertEquals(
            "Topping DAC" to "USB Audio",
            selectPreferredOutputDevice(hdmiAndUsb, isBluetoothA2dpActive = false)
        )

        val hdmiOnly = listOf(AudioOutputCandidate(AudioDeviceInfo.TYPE_HDMI, "Redmi TV"))
        assertEquals(
            "Redmi TV" to "HDMI",
            selectPreferredOutputDevice(hdmiOnly, isBluetoothA2dpActive = false)
        )
    }

    @Test
    fun resolveThemeArtworkMapsChineseAndEnglishGenres() {
        val chart = TVIcons.resolveThemeArtwork("飙升榜")
        val rock = TVIcons.resolveThemeArtwork("摇滚精选")
        val hiphop = TVIcons.resolveThemeArtwork("中文说唱")
        val sleep = TVIcons.resolveThemeArtwork("助眠轻音乐")
        val workout = TVIcons.resolveThemeArtwork("跑步健身")
        val jazz = TVIcons.resolveThemeArtwork("Coffee Jazz")
        val radio = TVIcons.resolveThemeArtwork("深夜电台 FM")
        val vip = TVIcons.resolveThemeArtwork("黑胶 VIP")

        assertEquals("TOP", chart.tag)
        assertEquals("FM", radio.tag)
        assertEquals("VIP", vip.tag)
        assertEquals("", rock.tag)
        assertEquals("", hiphop.tag)
        assertEquals("", sleep.tag)
        assertEquals("", workout.tag)
        assertEquals("", jazz.tag)
        assertTrue(setOf(chart.paletteIndex, rock.paletteIndex, sleep.paletteIndex, jazz.paletteIndex).size >= 3)
    }

    @Test
    fun kotlinBase64DecodesMultilineDataUriAndSerializesBytes() {
        val raw = "mygo-qr-test-bytes-123".toByteArray(Charsets.UTF_8)
        val encoded = Base64.Default.encode(raw)
        val wrapped = encoded.chunked(6).joinToString("\n")
        val decoded = decodeQRCodeDataUri("data:image/png;base64,$wrapped")
        assertNotNull(decoded)
        assertArrayEquals(raw, decoded)

        @Serializable
        data class Wrapper(@Serializable(with = Base64ByteArraySerializer::class) val data: ByteArray)
        val json = Json
        val serialized = json.encodeToString(Wrapper.serializer(), Wrapper(raw))
        val parsed = json.decodeFromString(Wrapper.serializer(), serialized)
        assertArrayEquals(raw, parsed.data)
    }

    @Test
    fun defaultSettingsKeepFullVisualEffectsOnLegacyDevices() {
        assertFalse(AppSettings().reducedEffects)
    }

    @Test
    fun playlistFallbackArtworkDetectsLikedAndRegularPlaylists() {
        val likedZh = TVIcons.resolvePlaylistFallbackArtwork("我喜欢的音乐")
        val likedEn = TVIcons.resolvePlaylistFallbackArtwork("My Liked Songs")
        val normal = TVIcons.resolvePlaylistFallbackArtwork("夜间摇滚精选")

        assertEquals("FAV", likedZh.tag)
        assertEquals(0, likedZh.paletteIndex)
        assertEquals("FAV", likedEn.tag)
        assertEquals(0, likedEn.paletteIndex)
        assertEquals("", normal.tag)
        assertEquals(TVIcons.Waveform, normal.icon)
    }

    @Test
    fun formatCommentDateHandlesSecondsAndMilliseconds() {
        assertEquals("", TVDesign.formatCommentDate(null))
        assertEquals("", TVDesign.formatCommentDate(0L))
        assertEquals("", TVDesign.formatCommentDate(-100L))
        val secFormatted = TVDesign.formatCommentDate(1_700_000_000L)
        val msFormatted = TVDesign.formatCommentDate(1_700_000_000_000L)
        assertTrue(secFormatted.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
        assertEquals(secFormatted, msFormatted)
    }

    @Test
    fun i18nLanguageSwitchUpdatesImmediately() {
        try {
            I18n.setLanguage(AppLanguage.ENGLISH)
            assertEquals("Home", I18n.t("Home"))
            assertEquals("◀ -10s · +10s ▶", I18n.t("◀ -10s · +10s ▶"))

            I18n.setLanguage(AppLanguage.CHINESE)
            assertEquals("首页", I18n.t("Home"))
            assertEquals("◀ 快退 10s · 快进 10s ▶", I18n.t("◀ -10s · +10s ▶"))
        } finally {
            I18n.setLanguage(AppLanguage.SYSTEM)
        }
    }

    @Test
    fun noContainerLevelDirectionalFocusPropertiesInUiSources() {
        val uiRoot = java.io.File("src/main/java/com/mojieniko/mygomusic/tv/ui")
        assertTrue("Expected ui source root at ${uiRoot.absolutePath}", uiRoot.isDirectory)
        val containerRegex = Regex("""^\s*(Column|Row|Box)\s*\(""")
        val dirRegex = Regex("""\b(left|right|up|down)\s*=""")
        val clickableRegex = Regex("""\.(clickable|combinedClickable)\b""")
        val violations = mutableListOf<String>()

        uiRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.forEach { file ->
            val lines = file.readLines()
            lines.forEachIndexed { idx, line ->
                if (!containerRegex.containsMatchIn(line)) return@forEachIndexed
                // 仅收集当前容器自身调用的 (...) 参数体，避免误扫子组件
                val parenOpen = line.indexOf('(')
                if (parenOpen < 0) return@forEachIndexed
                var depth = 0
                var endLine = idx
                var endCol = line.length
                var foundClose = false
                for (l in idx until minOf(lines.size, idx + 40)) {
                    val text = lines[l]
                    val startC = if (l == idx) parenOpen else 0
                    for (c in startC until text.length) {
                        when (text[c]) {
                            '(' -> depth++
                            ')' -> {
                                depth--
                                if (depth == 0) {
                                    endLine = l
                                    endCol = c + 1
                                    foundClose = true
                                    break
                                }
                            }
                        }
                    }
                    if (foundClose) break
                }
                if (!foundClose) return@forEachIndexed
                val header = buildString {
                    for (l in idx..endLine) {
                        val t = lines[l]
                        append(if (l == endLine) t.substring(0, endCol) else t)
                        append('\n')
                    }
                }
                if (!header.contains(".focusProperties")) return@forEachIndexed
                if (clickableRegex.containsMatchIn(header)) return@forEachIndexed
                if (header.contains("if (!editing") || header.contains("if (!isEditing")) return@forEachIndexed
                val fpIdx = header.indexOf(".focusProperties")
                val fpSlice = header.substring(fpIdx)
                val braceOpen = fpSlice.indexOf('{')
                val braceClose = fpSlice.indexOf('}')
                if (braceOpen >= 0 && braceClose > braceOpen) {
                    val body = fpSlice.substring(braceOpen + 1, braceClose)
                    if (dirRegex.containsMatchIn(body)) {
                        violations.add("${file.name}:${idx + 1}: ${body.trim().replace("\n", " ")}")
                    }
                }
            }
        }
        assertTrue(
            "Forbidden directional focusProperties on non-clickable container(s):\n" + violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

    @Test
    fun detectLosslessAudioFormatRejectsLossyCodecsEvenWhenRequestedLossless() {
        assertFalse(detectLosslessAudioFormat("MP3", "mp3", "lossless"))
        assertFalse(detectLosslessAudioFormat("audio/mpeg", "mp3", "lossless"))
        assertFalse(detectLosslessAudioFormat("AAC", "m4a", "lossless"))
        assertFalse(detectLosslessAudioFormat("OGG", "ogg", "lossless"))
        assertFalse(detectLosslessAudioFormat("MP3", "", "high"))

        assertTrue(detectLosslessAudioFormat("FLAC", "flac", "lossless"))
        assertTrue(detectLosslessAudioFormat("WAV", "", "high"))
        assertTrue(detectLosslessAudioFormat("", "", "lossless"))
    }

    @Test
    fun allDialogsDisablePlatformDefaultWidth() {
        val uiRoot = java.io.File("src/main/java/com/mojieniko/mygomusic/tv/ui")
        assertTrue("Expected ui source root at ${uiRoot.absolutePath}", uiRoot.isDirectory)
        val dialogCallRegex = Regex("""(?<!\w)Dialog\s*\(""")
        val violations = mutableListOf<String>()

        uiRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.path }.forEach { file ->
            val lines = file.readLines()
            lines.forEachIndexed { idx, line ->
                if (!dialogCallRegex.containsMatchIn(line)) return@forEachIndexed
                val window = lines.subList(idx, minOf(lines.size, idx + 12)).joinToString(" ")
                if (!window.contains("usePlatformDefaultWidth = false")) {
                    violations.add("${file.name}:${idx + 1}: ${line.trim()}")
                }
            }
        }
        assertTrue(
            "Dialog call(s) missing DialogProperties(usePlatformDefaultWidth = false):\n" + violations.joinToString("\n"),
            violations.isEmpty()
        )
    }

    @Test
    fun lyricsLinePresentationIncludesBlurAndAsymmetricOpacity() {
        val current = LyricsEngine.linePresentation(index = 4, currentIndex = 4)
        val nearNext = LyricsEngine.linePresentation(index = 5, currentIndex = 4)
        val nearPrev = LyricsEngine.linePresentation(index = 3, currentIndex = 4)
        val far = LyricsEngine.linePresentation(index = 8, currentIndex = 4)

        assertEquals(0.0, current.blurRadius, 0.001)
        assertTrue(nearNext.blurRadius > 0.0 && nearNext.blurRadius < far.blurRadius)
        assertTrue(nearPrev.blurRadius > nearNext.blurRadius)
        assertTrue(current.primaryOpacity > nearNext.primaryOpacity)
        assertTrue(nearNext.primaryOpacity > far.primaryOpacity)
    }

    @Test
    fun stageWakeKeyFilterAllowsVolumeAndBack() {
        assertTrue(shouldConsumeStageWakeKey(Key.DirectionUp))
        assertTrue(shouldConsumeStageWakeKey(Key.DirectionDown))
        assertTrue(shouldConsumeStageWakeKey(Key.DirectionLeft))
        assertTrue(shouldConsumeStageWakeKey(Key.DirectionRight))
        assertTrue(shouldConsumeStageWakeKey(Key.DirectionCenter))
        assertTrue(shouldConsumeStageWakeKey(Key.Enter))

        assertFalse(shouldConsumeStageWakeKey(Key.Back))
        assertFalse(shouldConsumeStageWakeKey(Key.Escape))
        assertFalse(shouldConsumeStageWakeKey(Key.VolumeUp))
        assertFalse(shouldConsumeStageWakeKey(Key.VolumeDown))
        assertFalse(shouldConsumeStageWakeKey(Key.MediaPlayPause))
    }
}
