package com.mojieniko.mygomusic.tv

import android.media.AudioDeviceInfo
import com.mojieniko.mygomusic.tv.core.model.AppLanguage
import com.mojieniko.mygomusic.tv.core.model.AppSettings
import com.mojieniko.mygomusic.tv.core.model.Base64ByteArraySerializer
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.player.AudioOutputCandidate
import com.mojieniko.mygomusic.tv.core.player.selectPreferredOutputDevice
import com.mojieniko.mygomusic.tv.ui.components.decodeQRCodeDataUri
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

        assertEquals("TOP", chart.tag)
        assertEquals("ROCK", rock.tag)
        assertEquals("HIP-HOP", hiphop.tag)
        assertEquals("CHILL", sleep.tag)
        assertEquals("RUN", workout.tag)
        assertEquals("JAZZ", jazz.tag)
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
        assertEquals("ROCK", normal.tag)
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
}
