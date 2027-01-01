package com.mojieniko.mygomusic.tv.core.plugin

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 对应 Apple 端 `PluginCrypto`（MD5 / SHA1 / SHA256 / HMAC-SHA256 / AES-ECB / AES-CBC，均为小写 hex）。
 */
object PluginCrypto {
    fun md5Hex(text: String): String = digestHex("MD5", text)
    fun sha1Hex(text: String): String = digestHex("SHA-1", text)
    fun sha256Hex(text: String): String = digestHex("SHA-256", text)

    fun hmacSha256Hex(key: String, text: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(text.toByteArray(Charsets.UTF_8)).toHex()
    }

    fun aesEcbEncryptHex(key: String, text: String): String {
        val keyBytes = key.toByteArray(Charsets.UTF_8)
        require(keyBytes.size == 16 || keyBytes.size == 24 || keyBytes.size == 32) {
            "crypto/aes: invalid key size ${keyBytes.size}"
        }
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"))
        return cipher.doFinal(text.toByteArray(Charsets.UTF_8)).toHex()
    }

    fun aesCbcEncryptHex(key: String, iv: String, text: String): String {
        val keyBytes = key.toByteArray(Charsets.UTF_8)
        val ivBytes = iv.toByteArray(Charsets.UTF_8)
        require(keyBytes.size == 16 || keyBytes.size == 24 || keyBytes.size == 32) {
            "crypto/aes: invalid key size ${keyBytes.size}"
        }
        require(ivBytes.size == 16) {
            "crypto/aes: invalid iv size ${ivBytes.size}"
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        return cipher.doFinal(text.toByteArray(Charsets.UTF_8)).toHex()
    }

    private fun digestHex(algorithm: String, text: String): String =
        MessageDigest.getInstance(algorithm).digest(text.toByteArray(Charsets.UTF_8)).toHex()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
