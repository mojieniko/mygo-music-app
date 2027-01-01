package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.companion.TVCompanionSyncClient
import com.mojieniko.mygomusic.tv.companion.TVCompanionSyncOptions
import com.mojieniko.mygomusic.tv.core.local.EpisodeProgressStore
import com.mojieniko.mygomusic.tv.core.local.LocalMusicSource
import com.mojieniko.mygomusic.tv.core.local.OfflineDownloadStore
import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.Artist
import com.mojieniko.mygomusic.tv.core.model.AudioQuality
import com.mojieniko.mygomusic.tv.core.model.RawLyricLine
import com.mojieniko.mygomusic.tv.core.model.RawLyrics
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.player.PlayerEngine
import com.mojieniko.mygomusic.tv.core.state.AppState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class M2CoreFeaturesTest {

    @OptIn(ExperimentalCoroutinesApi::class)
    @org.junit.After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `offlineDownloadStore persists audio lyrics cover and clears cleanly`() {
        val dir = Files.createTempDirectory("mygo-offline-test").toFile()
        try {
            val store = OfflineDownloadStore(dir)
            val tmpAudio = File(dir, "tmp_song.flac").apply { writeBytes(ByteArray(256) { 0x1A }) }
            val track = Track(
                id = "t1",
                source = "kugou-lite",
                name = "测试无损曲",
                artists = listOf(Artist(id = "a1", name = "测试歌手")),
                album = Album(id = "alb1", name = "测试专辑"),
                duration = 210_000L
            )
            val (lrc, tr) = OfflineDownloadStore.serializeRawLyrics(
                RawLyrics(
                    lines = listOf(
                        RawLyricLine(start = 1500L, text = "你好世界", translation = "Hello World"),
                        RawLyricLine(start = 62_340L, text = "第二句", translation = "Second line")
                    )
                )
            )
            assertTrue(lrc!!.contains("[00:01.50]你好世界"))
            assertTrue(tr!!.contains("[01:02.34]Second line"))

            val rec = store.saveDownloadedTrack(
                track = track,
                tempAudioFile = tmpAudio,
                fileExt = "flac",
                lrcText = lrc,
                translationLrc = tr,
                coverBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
            )
            assertTrue(store.isDownloaded(track.compositeKey))
            assertTrue(store.totalBytes() >= 259L)
            assertEquals(rec.compositeKey, store.allRecords().first().compositeKey)

            // 模拟重启后从磁盘重新加载索引
            val reloaded = OfflineDownloadStore(dir)
            assertTrue(reloaded.isDownloaded(track.compositeKey))
            assertNotNull(reloaded.audioFile(track.compositeKey))
            assertNotNull(reloaded.coverFile(track.compositeKey))
            val loadedLyrics = reloaded.lyrics(track.compositeKey)
            assertTrue(loadedLyrics?.lrc?.contains("你好世界") == true)
            assertTrue(loadedLyrics?.translation?.contains("Hello World") == true)

            assertTrue(reloaded.delete(track.compositeKey))
            assertFalse(reloaded.isDownloaded(track.compositeKey))
            assertNull(reloaded.audioFile(track.compositeKey))

            reloaded.saveDownloadedTrack(track, tmpAudio, "mp3")
            assertEquals(1, reloaded.allRecords().size)
            reloaded.clearAll()
            assertEquals(0, reloaded.allRecords().size)
            assertEquals(0L, reloaded.totalBytes())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `preferredAudioExt maps mime types and urls accurately`() {
        assertEquals("flac", OfflineDownloadStore.preferredAudioExt("flac", null, "https://x/a"))
        assertEquals("mp3", OfflineDownloadStore.preferredAudioExt(null, "audio/mpeg", "https://x/a"))
        assertEquals("wav", OfflineDownloadStore.preferredAudioExt(null, null, "https://x/file.wav?token=1"))
        assertEquals("m4a", OfflineDownloadStore.preferredAudioExt(null, null, "https://x/noext"))
    }

    @Test
    fun `episodeProgressStore ignores short starts persists resume and clears near end`() {
        val dir = Files.createTempDirectory("mygo-ep-test").toFile()
        try {
            val file = File(dir, "episode_progress.json")
            val store = EpisodeProgressStore(file)
            // < 5s 忽略
            store.saveProgress("ep:1", 3.0, 600.0)
            assertNull(store.resumePosition("ep:1"))

            // 正常进度持久化
            store.saveProgress("ep:1", 125.5, 600.0)
            assertEquals(125.5, store.resumePosition("ep:1")!!, 0.01)

            val reloaded = EpisodeProgressStore(file)
            assertEquals(125.5, reloaded.resumePosition("ep:1")!!, 0.01)

            // >= 97% 自动清除
            reloaded.saveProgress("ep:1", 590.0, 600.0)
            assertNull(reloaded.resumePosition("ep:1"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `extractCompanionEndpoint parses deep link http and bare endpoints`() {
        assertEquals(
            "http://192.168.31.190:8790/abc12345",
            TVCompanionSyncClient.extractCompanionEndpoint(
                "mygo-music://tv-sync?url=http%3A%2F%2F192.168.31.190%3A8790%2Fabc12345"
            )
        )
        assertEquals(
            "http://192.168.31.200:8790/tok99",
            TVCompanionSyncClient.extractCompanionEndpoint("http://192.168.31.200:8790/tok99/api/status")
        )
        assertEquals(
            "http://192.168.31.100:8790/xyz1",
            TVCompanionSyncClient.extractCompanionEndpoint("192.168.31.100:8790/xyz1")
        )
        assertNull(TVCompanionSyncClient.extractCompanionEndpoint("http://192.168.31.100:8790/"))
        assertNull(TVCompanionSyncClient.extractCompanionEndpoint("   "))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `companionSyncClient completes handshake payload push and remote control`() = runTest {
        val server = MockWebServer()
        server.start()
        val tempDir = Files.createTempDirectory("mygo-sync-client-test").toFile()
        val testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        var playerEngine: PlayerEngine? = null
        try {
            val base = server.url("/pair1234").toString()
            val client = OkHttpClient()

            // 1. fetchStatus
            server.enqueue(
                MockResponse().setBody(
                    """{"deviceName":"Redmi TV","activeSourceName":"酷狗概念版","plugins":[{"name":"酷狗概念版"}],"supportsAppSync":true,"nowPlaying":{"name":"稻香"}}"""
                )
            )
            val status = TVCompanionSyncClient.fetchStatus(base, client).getOrThrow()
            assertEquals("Redmi TV", status.deviceName)
            assertTrue(status.supportsAppSync)
            assertEquals("稻香", status.nowPlayingTitle)

            // 2. buildPayload + pushSyncPayload
            val localSource = LocalMusicSource(File(tempDir, "local"))
            playerEngine = PlayerEngine(
                context = android.app.Application(),
                sessionFile = File(tempDir, "session.json"),
                sourceResolver = { localSource },
                qualityProvider = { AudioQuality.LOSSLESS }
            )
            val appState = AppState(
                baseDataDir = tempDir,
                localSource = localSource,
                player = playerEngine,
                allowWebSignInWithQR = true,
                defaultDeviceName = "Test Phone"
            )
            val payload = TVCompanionSyncClient.buildPayload(
                appState = appState,
                options = TVCompanionSyncOptions(includePlugins = false, includePluginCredentials = false, includeSettings = true),
                deviceName = "Test Phone"
            )
            assertEquals("Test Phone", payload.sourceDeviceName)
            assertNotNull(payload.portableSettings)

            server.enqueue(
                MockResponse().setBody(
                    """{"ok":true,"sourceDeviceName":"Test Phone","syncedPluginIDs":["kugou-lite"],"syncedCredentialIDs":[],"appliedSettings":true,"restoredPlaybackSession":false}"""
                )
            )
            val report = TVCompanionSyncClient.pushSyncPayload(payload, base, client).getOrThrow()
            assertTrue(report.ok)
            assertEquals(listOf("kugou-lite"), report.syncedPluginIDs)

            // 3. sendPlayerControl
            server.enqueue(MockResponse().setBody("""{"ok":true,"isPlaying":true}"""))
            val playing = TVCompanionSyncClient.sendPlayerControl(base, "toggle", client).getOrThrow()
            assertTrue(playing)
        } finally {
            playerEngine?.release()
            server.shutdown()
            tempDir.deleteRecursively()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `playerEngine adjacentTrack handles empty bounds and repeat all wrap`() = runTest {
        val tempDir = Files.createTempDirectory("mygo-adj-test").toFile()
        val testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        var engine: PlayerEngine? = null
        try {
            val localSource = LocalMusicSource(File(tempDir, "local"))
            engine = PlayerEngine(
                context = android.app.Application(),
                sessionFile = File(tempDir, "session.json"),
                sourceResolver = { localSource },
                qualityProvider = { AudioQuality.LOSSLESS }
            )
            // 空队列
            assertNull(engine.adjacentTrack(-1))
            assertNull(engine.adjacentTrack(1))

            val t1 = Track(id = "1", source = "local", name = "A", album = Album(id = "a", name = "A"))
            val t2 = Track(id = "2", source = "local", name = "B", album = Album(id = "a", name = "A"))
            val t3 = Track(id = "3", source = "local", name = "C", album = Album(id = "a", name = "A"))
            engine.restoreSession(
                com.mojieniko.mygomusic.tv.core.model.SavedPlaybackSession(
                    queue = listOf(t1, t2, t3),
                    currentIndex = 0,
                    positionSeconds = 0.0,
                    shuffle = false,
                    repeatMode = com.mojieniko.mygomusic.tv.core.model.RepeatMode.OFF
                ),
                fetchLyricsImmediately = false
            )
            // 队列首：无上一首，有下一首
            assertNull(engine.adjacentTrack(-1))
            assertEquals("1", engine.adjacentTrack(0)?.id)
            assertEquals("2", engine.adjacentTrack(1)?.id)

            // 切到 RepeatMode.ALL：首尾环绕
            engine.cycleRepeat()
            assertEquals("3", engine.adjacentTrack(-1)?.id)
            assertEquals("2", engine.adjacentTrack(1)?.id)

            // 验证 moveInQueue 同步修正当前播放指针
            engine.moveInQueue(2, 0) // 将 C 移到队列首位，当前曲 A 从 0 顺移到 1
            assertEquals("1", engine.adjacentTrack(0)?.id)
            assertEquals("3", engine.adjacentTrack(-1)?.id)
            engine.moveInQueue(1, 2) // 直接把当前曲 A 从 1 移到 2
            assertEquals("1", engine.adjacentTrack(0)?.id)
            assertEquals(2, engine.currentOrderIndex.value)
        } finally {
            engine?.release()
            tempDir.deleteRecursively()
        }
    }
}
