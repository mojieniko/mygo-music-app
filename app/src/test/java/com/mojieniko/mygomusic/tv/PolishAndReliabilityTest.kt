package com.mojieniko.mygomusic.tv

import android.media.AudioDeviceInfo
import com.mojieniko.mygomusic.tv.core.model.Base64ByteArraySerializer
import com.mojieniko.mygomusic.tv.core.player.AudioOutputCandidate
import com.mojieniko.mygomusic.tv.core.player.selectPreferredOutputDevice
import com.mojieniko.mygomusic.tv.ui.components.decodeQRCodeDataUri
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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
}
