package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.core.model.MusicSection
import com.mojieniko.mygomusic.tv.core.model.PluginManifest
import com.mojieniko.mygomusic.tv.core.model.StreamInfo
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.model.canonicalArtworkPixelSize
import com.mojieniko.mygomusic.tv.core.model.upgradedHighResArtworkURL
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicModelsAndArtworkTest {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun lossyDecodingSupportsMixedJsonTypes() {
        val raw = """
            {
              "id": 123456,
              "name": "Test Song",
              "duration": "245000.4",
              "unavailable": 1,
              "album": { "id": 99, "name": "Demo Album", "saved": "true" }
            }
        """.trimIndent()
        val track = json.decodeFromString<Track>(raw)
        assertEquals("123456", track.id)
        assertEquals(245000L, track.duration)
        assertEquals(true, track.unavailable)
        assertEquals("99", track.album.id)
        assertEquals(true, track.album.saved)
    }

    @Test
    fun streamHeadersLossyDecoding() {
        val raw = """{"url":"https://a.com/1.flac","type":"flac","bitRate":"999000","headers":{"X-Num":42,"Referer":"https://example.com"}}"""
        val st = json.decodeFromString<StreamInfo>(raw)
        assertEquals(999000, st.bitRate)
        assertEquals("42", st.headers?.get("X-Num"))
        assertEquals("https://example.com", st.headers?.get("Referer"))
    }

    @Test
    fun pluginManifestProcessBoolCompat() {
        val raw = """{"id":"kugou-lite","name":"Kugou","permissions":{"network":["*.kugou.com"],"process":true}}"""
        val manifest = json.decodeFromString<PluginManifest>(raw)
        assertEquals(listOf("*"), manifest.permissions?.process)
        assertTrue(manifest.permissions!!.reaches("m.kugou.com"))
    }

    @Test
    fun artworkHighResWhitelistUpgrade() {
        assertEquals(240, canonicalArtworkPixelSize(180))
        assertEquals(800, canonicalArtworkPixelSize(720))
        assertEquals(1080, canonicalArtworkPixelSize(1200))

        val kg = "https://imge.kugou.com/stdmusic/400/20240101/abc.jpg"
        assertEquals(
            "https://imge.kugou.com/stdmusic/800/20240101/abc.jpg",
            upgradedHighResArtworkURL(kg, 800)
        )
        assertEquals(
            "https://imge.kugou.com/stdmusic/1080/20240101/abc.jpg",
            upgradedHighResArtworkURL(kg, 1080)
        )
        val ne = "https://p2.music.126.net/abc/123.jpg?param=200y200"
        assertEquals(
            "https://p2.music.126.net/abc/123.jpg?param=800y800",
            upgradedHighResArtworkURL(ne, 800)
        )
        val qq = "https://y.gtimg.cn/music/photo_new/T002R300x300M000001.jpg"
        assertEquals(
            "https://y.gtimg.cn/music/photo_new/T002R800x800M000001.jpg",
            upgradedHighResArtworkURL(qq, 800)
        )
        assertNull(upgradedHighResArtworkURL("https://other.cdn.com/400/a.jpg", 800))
        assertNotNull(MusicSection(title = "Hi"))
    }
}
