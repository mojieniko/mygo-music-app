package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.core.local.LocalMusicSource
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import com.mojieniko.mygomusic.tv.core.player.AudioFormatInspector
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class AudioLosslessAndPlaybackAuditTest {

    private fun makeFlacStreamInfo34(sampleRate: Int, bitDepth: Int, channels: Int = 2, totalSamples: Long = 0L): ByteArray {
        val s = ByteArray(34)
        val bpsMinus1 = bitDepth - 1
        val chMinus1 = channels - 1
        s[10] = ((sampleRate ushr 12) and 0xFF).toByte()
        s[11] = ((sampleRate ushr 4) and 0xFF).toByte()
        s[12] = (((sampleRate and 0x0F) shl 4) or ((chMinus1 and 0x07) shl 1) or ((bpsMinus1 ushr 4) and 0x01)).toByte()
        s[13] = (((bpsMinus1 and 0x0F) shl 4) or ((totalSamples ushr 32) and 0x0F).toInt()).toByte()
        s[14] = ((totalSamples ushr 24) and 0xFF).toByte()
        s[15] = ((totalSamples ushr 16) and 0xFF).toByte()
        s[16] = ((totalSamples ushr 8) and 0xFF).toByte()
        s[17] = (totalSamples and 0xFF).toByte()
        return s
    }

    private fun writeIntLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun writeIntBE(out: ByteArrayOutputStream, v: Int) {
        out.write((v ushr 24) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }

    @Test
    fun parseFlacStreamInfoHandlesRawId3v2AndDfLa() {
        val raw96 = makeFlacStreamInfo34(sampleRate = 96_000, bitDepth = 24, channels = 2)
        val parsedRaw = AudioFormatInspector.parseFlacStreamInfo(raw96)
        assertNotNull(parsedRaw)
        assertEquals(96_000, parsedRaw!!.sampleRateHz)
        assertEquals(24, parsedRaw.bitDepth)
        assertEquals(2, parsedRaw.channels)

        // ID3v2 (16 bytes payload) + fLaC + block header + 34B STREAMINFO
        val withId3 = ByteArrayOutputStream().apply {
            write(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0, 0, 0, 0, 16))
            write(ByteArray(16))
            write("fLaC".toByteArray(Charsets.US_ASCII))
            write(byteArrayOf(0x80.toByte(), 0, 0, 34))
            write(raw96)
        }.toByteArray()
        val parsedId3 = AudioFormatInspector.parseFlacStreamInfo(withId3)
        assertNotNull(parsedId3)
        assertEquals(96_000, parsedId3!!.sampleRateHz)
        assertEquals(24, parsedId3.bitDepth)

        // fMP4 dfLa payload: 4B version/flags + 4B block header + 34B STREAMINFO
        val dfLa = ByteArrayOutputStream().apply {
            write(ByteArray(4))
            write(byteArrayOf(0x80.toByte(), 0, 0, 34))
            write(makeFlacStreamInfo34(sampleRate = 48_000, bitDepth = 24, channels = 2))
        }.toByteArray()
        val parsedDfLa = AudioFormatInspector.parseFlacStreamInfo(dfLa)
        assertNotNull(parsedDfLa)
        assertEquals(48_000, parsedDfLa!!.sampleRateHz)
        assertEquals(24, parsedDfLa.bitDepth)
    }

    @Test
    fun parseAlacMagicCookieReads16And24Bit() {
        fun makeAlacCookie(bitDepth: Int, channels: Int, sampleRate: Int): ByteArray {
            val out = ByteArrayOutputStream()
            writeIntBE(out, 36)
            out.write("alac".toByteArray(Charsets.US_ASCII))
            writeIntBE(out, 0) // version + flags
            val cfg = ByteArray(24)
            cfg[5] = bitDepth.toByte()
            cfg[9] = channels.toByte()
            cfg[20] = ((sampleRate ushr 24) and 0xFF).toByte()
            cfg[21] = ((sampleRate ushr 16) and 0xFF).toByte()
            cfg[22] = ((sampleRate ushr 8) and 0xFF).toByte()
            cfg[23] = (sampleRate and 0xFF).toByte()
            out.write(cfg)
            return out.toByteArray()
        }

        val c24 = AudioFormatInspector.parseAlacMagicCookie(makeAlacCookie(24, 2, 44_100))
        assertNotNull(c24)
        assertEquals(24, c24!!.bitDepth)
        assertEquals(44_100, c24.sampleRateHz)

        val c16 = AudioFormatInspector.parseAlacMagicCookie(makeAlacCookie(16, 2, 48_000))
        assertNotNull(c16)
        assertEquals(16, c16!!.bitDepth)
        assertEquals(48_000, c16.sampleRateHz)
    }

    @Test
    fun losslessAndHiResClassificationMatchesIndustryStandard() {
        assertTrue(AudioFormatInspector.detectLosslessAudioFormat("ALAC", "m4a", "lossless"))
        assertFalse(AudioFormatInspector.detectLosslessAudioFormat("AAC", "m4a", "lossless"))
        assertFalse(AudioFormatInspector.detectLosslessAudioFormat("MP3", "mp3", "lossless"))
        assertTrue(AudioFormatInspector.detectLosslessAudioFormat("FLAC", "m4s", "lossless"))
        assertFalse(AudioFormatInspector.detectLosslessAudioFormat("", "m4a", "lossless"))

        val std24 = AudioSignalPathInfo(
            sourceName = "Test", deliveryMode = "Streaming", codecFormat = "FLAC",
            qualityTier = "Lossless", isLossless = true, sampleRateHz = 44_100, bitDepth = 24,
            transitionMode = "Gapless", outputDeviceName = "TV", outputPortType = "HDMI"
        )
        assertFalse("24-bit / 44.1 kHz should be standard Lossless, not Hi-Res", std24.isHiResLossless)

        val hiRes96 = std24.copy(sampleRateHz = 96_000)
        assertTrue(hiRes96.isHiResLossless)
    }

    @Test
    fun unsupportedFormatsAndErrorContentTypesAreBlocked() {
        assertEquals("Encrypted Audio", AudioFormatInspector.detectUnsupportedAudioFormat("https://cdn.example.com/a.mflac", null))
        assertEquals("Encrypted Audio", AudioFormatInspector.detectUnsupportedAudioFormat("https://cdn.example.com/a.ncm", null))
        assertEquals("Encrypted Audio", AudioFormatInspector.detectUnsupportedAudioFormat("https://cdn.example.com/a.kgm", null))
        assertEquals("APE", AudioFormatInspector.detectUnsupportedAudioFormat("https://cdn.example.com/a.ape", null))
        assertEquals("DSD", AudioFormatInspector.detectUnsupportedAudioFormat("https://cdn.example.com/a.dsf", null))
        assertEquals("WMA", AudioFormatInspector.detectUnsupportedAudioFormat("https://cdn.example.com/a.wma", null))
        assertNull(AudioFormatInspector.detectUnsupportedAudioFormat("https://cdn.example.com/a.flac", "flac"))

        assertTrue(AudioFormatInspector.isAudioErrorContentType("text/html; charset=utf-8"))
        assertTrue(AudioFormatInspector.isAudioErrorContentType("application/json"))
        assertTrue(AudioFormatInspector.isAudioErrorContentType("application/xml"))
        assertTrue(AudioFormatInspector.isAudioErrorContentType("text/plain"))
        assertFalse(AudioFormatInspector.isAudioErrorContentType("audio/flac"))
        assertFalse(AudioFormatInspector.isAudioErrorContentType("application/octet-stream"))
        assertFalse(AudioFormatInspector.isAudioErrorContentType("application/vnd.apple.mpegurl"))
    }

    @Test
    fun headersMergeCaseInsensitiveAndUrlEncodingPreservesEscapes() {
        val merged = AudioFormatInspector.mergeHttpHeadersCaseInsensitive(
            base = mapOf("Referer" to "https://base.example.com", "User-Agent" to "BaseUA"),
            override = mapOf("referer" to "https://override.example.com", "X-Token" to "abc")
        )
        assertEquals(3, merged.size)
        assertEquals("https://override.example.com", merged["referer"])
        assertNull(merged["Referer"])

        val encoded = AudioFormatInspector.encodeUrlPreservingExistingEscapes("https://cdn.example.com/a%20b/歌词.flac")
        assertTrue(encoded.contains("%20"))
        assertFalse(encoded.contains("%2520"))
    }

    @Test
    fun audioStreamHttpClientPreservesHeadersSameHostAndStripsSecretsCrossOrigin() {
        val serverA = MockWebServer()
        val serverB = MockWebServer()
        try {
            serverA.start()
            serverB.start()
            // 1. 跨域跳转（明确 127.0.0.1 -> localhost，剥离 Cookie/Authorization，保留 Referer）
            val startUrlA = "http://127.0.0.1:${serverA.port}/start.flac"
            val finalUrlB = "http://localhost:${serverB.port}/final.flac"
            serverA.enqueue(
                MockResponse().setResponseCode(302)
                    .setHeader("Location", finalUrlB)
            )
            serverB.enqueue(MockResponse().setResponseCode(200).setBody("OK"))

            val req = Request.Builder()
                .url(startUrlA)
                .header("Referer", "https://origin.example.com")
                .header("Cookie", "sid=secret")
                .header("Authorization", "Bearer topsecret")
                .build()

            DualOkHttpFactory.audioStreamHttpClient.newCall(req).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("OK", resp.body?.string())
            }
            val redirectedReq = serverB.takeRequest()
            assertEquals("https://origin.example.com", redirectedReq.getHeader("Referer"))
            assertNull("Cross-origin redirect must strip Cookie", redirectedReq.getHeader("Cookie"))
            assertNull("Cross-origin redirect must strip Authorization", redirectedReq.getHeader("Authorization"))

            // 2. 同域跳转（127.0.0.1 -> 127.0.0.1，保留 Referer 与 Cookie）
            val sameDest = "http://127.0.0.1:${serverA.port}/same-final.flac"
            serverA.enqueue(MockResponse().setResponseCode(302).setHeader("Location", sameDest))
            serverA.enqueue(MockResponse().setResponseCode(200).setBody("SAME"))
            val sameReq = Request.Builder()
                .url("http://127.0.0.1:${serverA.port}/same-start.flac")
                .header("Referer", "https://origin.example.com")
                .header("Cookie", "sid=secret")
                .build()
            DualOkHttpFactory.audioStreamHttpClient.newCall(sameReq).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("SAME", resp.body?.string())
            }
            serverA.takeRequest() // consume initial cross-origin start
            serverA.takeRequest() // consume same-start
            val sameRedirected = serverA.takeRequest()
            assertEquals("https://origin.example.com", sameRedirected.getHeader("Referer"))
            assertEquals("sid=secret", sameRedirected.getHeader("Cookie"))
        } finally {
            runCatching { serverA.shutdown() }
            runCatching { serverB.shutdown() }
        }
    }

    @Test
    fun localFlacMetadataAlacDetectionAndGb18030Repair() {
        val dir = Files.createTempDirectory("mygo-local-audit").toFile()
        try {
            val flacOut = ByteArrayOutputStream()
            flacOut.write("fLaC".toByteArray(Charsets.US_ASCII))
            // Block 0: STREAMINFO (44100 Hz, 16-bit, 10 seconds)
            flacOut.write(byteArrayOf(0x00, 0x00, 0x00, 34))
            flacOut.write(makeFlacStreamInfo34(sampleRate = 44_100, bitDepth = 16, totalSamples = 441_000L))
            // Block 1: VORBIS_COMMENT
            val vc = ByteArrayOutputStream()
            val vendor = "mygo".toByteArray(Charsets.UTF_8)
            writeIntLE(vc, vendor.size); vc.write(vendor)
            val comments = listOf("TITLE=春日影", "ARTIST=MyGO!!!!!", "ALBUM=迷星叫", "LYRICS=[00:01.00]春日影")
            writeIntLE(vc, comments.size)
            for (c in comments) {
                val cb = c.toByteArray(Charsets.UTF_8)
                writeIntLE(vc, cb.size); vc.write(cb)
            }
            val vcBytes = vc.toByteArray()
            flacOut.write(0x04)
            flacOut.write((vcBytes.size ushr 16) and 0xFF)
            flacOut.write((vcBytes.size ushr 8) and 0xFF)
            flacOut.write(vcBytes.size and 0xFF)
            flacOut.write(vcBytes)
            // Block 2: PICTURE (last)
            val pic = ByteArrayOutputStream()
            writeIntBE(pic, 3)
            val mime = "image/png".toByteArray(Charsets.US_ASCII)
            writeIntBE(pic, mime.size); pic.write(mime)
            writeIntBE(pic, 0)
            pic.write(ByteArray(16))
            val imgBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            writeIntBE(pic, imgBytes.size); pic.write(imgBytes)
            val picBytes = pic.toByteArray()
            flacOut.write(0x86)
            flacOut.write((picBytes.size ushr 16) and 0xFF)
            flacOut.write((picBytes.size ushr 8) and 0xFF)
            flacOut.write(picBytes.size and 0xFF)
            flacOut.write(picBytes)

            val flacFile = File(dir, "sample.flac")
            flacFile.writeBytes(flacOut.toByteArray())

            val meta = LocalMusicSource.parseFlacMetadata(flacFile)
            assertNotNull(meta)
            assertEquals("春日影", meta!!.title)
            assertEquals("MyGO!!!!!", meta.artist)
            assertEquals("迷星叫", meta.album)
            assertEquals("[00:01.00]春日影", meta.lyrics)
            assertEquals("png", meta.artworkExt)
            assertArrayEquals(imgBytes, meta.artworkData)
            assertEquals(44_100, meta.sampleRateHz)
            assertEquals(16, meta.bitDepth)
            assertEquals(10_000L, meta.durationMs)

            // 验证 ALAC atom 检测
            val m4aAlac = ByteArrayOutputStream().apply {
                write(ByteArray(16))
                writeIntBE(this, 36)
                write("alac".toByteArray(Charsets.US_ASCII))
                write(ByteArray(28))
            }.toByteArray()
            val alacFile = File(dir, "sample.m4a").apply { writeBytes(m4aAlac) }
            assertTrue(LocalMusicSource.detectM4aIsAlac(alacFile))

            // 验证 GB18030 被误读为 Latin-1 的中文标签修复
            val gbk = byteArrayOf(0xC4.toByte(), 0xE3.toByte(), 0xBA.toByte(), 0xC3.toByte()) // "你好"
            val mojibake = String(gbk, Charsets.ISO_8859_1)
            assertEquals("你好", LocalMusicSource.repairMojibakeTag(mojibake))
        } finally {
            dir.deleteRecursively()
        }
    }
}
