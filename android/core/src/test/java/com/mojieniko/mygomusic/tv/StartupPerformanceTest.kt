package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.Browse
import com.mojieniko.mygomusic.tv.core.model.MusicSection
import com.mojieniko.mygomusic.tv.core.model.Playlist
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StartupPerformanceTest {

    @Test
    fun homeSnapshotRoundTripsAndToleratesUnknownFields() {
        val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
        val snap = AppState.HomeSnapshot(
            sourceId = "kugou-lite",
            homeBrowse = Browse(
                title = "Home",
                sections = listOf(
                    MusicSection(
                        title = "Daily Picks",
                        tracks = listOf(Track(id = "t1", source = "kugou-lite", name = "Song A", album = Album(id = "a1", name = "Alb")))
                    )
                )
            ),
            myPlaylists = listOf(Playlist(id = "p1", name = "Favorites")),
            savedAtMs = 1_798_640_000_000L
        )
        val encoded = json.encodeToString(snap)
        val decoded = json.decodeFromString<AppState.HomeSnapshot>(encoded)
        assertEquals("kugou-lite", decoded.sourceId)
        assertEquals("Song A", decoded.homeBrowse?.sections?.firstOrNull()?.tracks?.firstOrNull()?.name)
        assertEquals("Favorites", decoded.myPlaylists.firstOrNull()?.name)

        // 容错未知字段
        val withExtra = encoded.dropLast(1) + ",\"futureField\":123}"
        val parsedExtra = json.decodeFromString<AppState.HomeSnapshot>(withExtra)
        assertNotNull(parsedExtra.homeBrowse)
        assertEquals("kugou-lite", parsedExtra.sourceId)
    }

    @Test
    fun artworkInterceptorDoesNotTriggerGlobalRgbBlurPerThumbnail() {
        val loaderFile = File("src/main/java/com/mojieniko/mygomusic/tv/core/artwork/ArtworkLoader.kt")
        assertTrue("Expected ArtworkLoader.kt at ${loaderFile.absolutePath}", loaderFile.isFile)
        val content = loaderFile.readText(Charsets.UTF_8)
        val interceptorIdx = content.indexOf("class HighResArtworkInterceptor")
        assertTrue("HighResArtworkInterceptor not found", interceptorIdx >= 0)
        val interceptorBody = content.substring(interceptorIdx)
        assertFalse(
            "HighResArtworkInterceptor must not run sampleAndCacheDominantRGB for every thumbnail",
            interceptorBody.contains("sampleAndCacheDominantRGB")
        )
    }
}
