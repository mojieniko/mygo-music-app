package com.mojieniko.mygomusic.tv

import com.mojieniko.mygomusic.tv.core.plugin.PluginCrypto
import com.mojieniko.mygomusic.tv.core.plugin.PluginHTTPUtilities
import com.mojieniko.mygomusic.tv.core.plugin.PluginInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginCryptoAndUtilsTest {
    @Test
    fun md5AndAesEcbMatchStandardVectors() {
        assertEquals("5d41402abc4b2a76b9719d911017c592", PluginCrypto.md5Hex("hello"))
        val enc = PluginCrypto.aesEcbEncryptHex("1234567890123456", "hello")
        assertEquals(32, enc.length)
        assertTrue(PluginCrypto.sha256Hex("hello").startsWith("2cf24dba"))
        assertTrue(PluginCrypto.hmacSha256Hex("key", "msg").length == 64)
    }

    @Test
    fun splitSetCookiePreservesExpiresComma() {
        val header = "a=1; Expires=Wed, 12-Nov-2026 00:00:00 GMT; Path=/, b=2; HttpOnly"
        val parts = PluginHTTPUtilities.splitSetCookieHeader(header)
        assertEquals(2, parts.size)
        assertTrue(parts[0].startsWith("a=1"))
        assertTrue(parts[1].startsWith("b=2"))
    }

    @Test
    fun gbkDecodingWorks() {
        val bytes = "你好".toByteArray(java.nio.charset.Charset.forName("GB18030"))
        assertEquals("你好", PluginHTTPUtilities.decodeWithLabel(bytes, "gbk", false))
    }

    @Test
    fun parseRepoAndVersionCompare() {
        assertEquals("owner/repo", PluginInstaller.parseRepo("https://github.com/owner/repo/tree/main"))
        assertEquals("owner/repo", PluginInstaller.parseRepo("git@github.com:owner/repo.git"))
        assertTrue(PluginInstaller.isNewerVersion("0.2.0", "0.1.9"))
        assertFalse(PluginInstaller.isNewerVersion("0.1.2", "0.1.2"))
    }
}
