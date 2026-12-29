@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class, kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.mojieniko.mygomusic.tv.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.io.encoding.Base64
import kotlin.math.roundToLong

/**
 * Go 风格宽容字符串序列化器：兼容 JSON string / number / bool / null。
 */
object LossyStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        val element = jsonDecoder.decodeJsonElement()
        return element.toLossyString() ?: ""
    }

    override fun serialize(encoder: Encoder, value: String) {
        encoder.encodeString(value)
    }
}

object LossyNullableStringSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyNullableString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String? {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        val element = jsonDecoder.decodeJsonElement()
        return element.toLossyString()
    }

    override fun serialize(encoder: Encoder, value: String?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value)
    }
}

object LossyLongSerializer : KSerializer<Long> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyLong", PrimitiveKind.LONG)

    override fun deserialize(decoder: Decoder): Long {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeLong()
        return jsonDecoder.decodeJsonElement().toLossyLong() ?: 0L
    }

    override fun serialize(encoder: Encoder, value: Long) {
        encoder.encodeLong(value)
    }
}

object LossyNullableLongSerializer : KSerializer<Long?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyNullableLong", PrimitiveKind.LONG)

    override fun deserialize(decoder: Decoder): Long? {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeLong()
        return jsonDecoder.decodeJsonElement().toLossyLong()
    }

    override fun serialize(encoder: Encoder, value: Long?) {
        if (value == null) encoder.encodeNull() else encoder.encodeLong(value)
    }
}

object LossyNullableIntSerializer : KSerializer<Int?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyNullableInt", PrimitiveKind.INT)

    override fun deserialize(decoder: Decoder): Int? {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeInt()
        val l = jsonDecoder.decodeJsonElement().toLossyLong() ?: return null
        return l.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
    }

    override fun serialize(encoder: Encoder, value: Int?) {
        if (value == null) encoder.encodeNull() else encoder.encodeInt(value)
    }
}

object LossyIntSerializer : KSerializer<Int> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyInt", PrimitiveKind.INT)

    override fun deserialize(decoder: Decoder): Int {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeInt()
        val l = jsonDecoder.decodeJsonElement().toLossyLong() ?: 0L
        return l.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
    }

    override fun serialize(encoder: Encoder, value: Int) {
        encoder.encodeInt(value)
    }
}

object LossyNullableDoubleSerializer : KSerializer<Double?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyNullableDouble", PrimitiveKind.DOUBLE)

    override fun deserialize(decoder: Decoder): Double? {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeDouble()
        return jsonDecoder.decodeJsonElement().toLossyDouble()
    }

    override fun serialize(encoder: Encoder, value: Double?) {
        if (value == null) encoder.encodeNull() else encoder.encodeDouble(value)
    }
}

object LossyBooleanSerializer : KSerializer<Boolean> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyBoolean", PrimitiveKind.BOOLEAN)

    override fun deserialize(decoder: Decoder): Boolean {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeBoolean()
        return jsonDecoder.decodeJsonElement().toLossyBoolean() ?: false
    }

    override fun serialize(encoder: Encoder, value: Boolean) {
        encoder.encodeBoolean(value)
    }
}

object LossyNullableBooleanSerializer : KSerializer<Boolean?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyNullableBoolean", PrimitiveKind.BOOLEAN)

    override fun deserialize(decoder: Decoder): Boolean? {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeBoolean()
        return jsonDecoder.decodeJsonElement().toLossyBoolean()
    }

    override fun serialize(encoder: Encoder, value: Boolean?) {
        if (value == null) encoder.encodeNull() else encoder.encodeBoolean(value)
    }
}

/**
 * 兼容 Swift `JSONEncoder` 默认 `Data` 编码（Base64 字符串）。
 */
object Base64ByteArraySerializer : KSerializer<ByteArray> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("Base64ByteArray", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): ByteArray {
        val raw = decoder.decodeString().replace(Regex("\\s+"), "")
        if (raw.isEmpty()) return ByteArray(0)
        return Base64.Default.decode(raw)
    }

    override fun serialize(encoder: Encoder, value: ByteArray) {
        encoder.encodeString(Base64.Default.encode(value))
    }
}

object Base64NullableByteArraySerializer : KSerializer<ByteArray?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("Base64NullableByteArray", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): ByteArray? {
        val jsonDecoder = decoder as? JsonDecoder
        if (jsonDecoder != null) {
            val el = jsonDecoder.decodeJsonElement()
            if (el is JsonNull) return null
            val raw = (el as? JsonPrimitive)?.content?.replace(Regex("\\s+"), "") ?: return null
            if (raw.isEmpty()) return ByteArray(0)
            return Base64.Default.decode(raw)
        }
        val raw = decoder.decodeString().replace(Regex("\\s+"), "")
        if (raw.isEmpty()) return ByteArray(0)
        return Base64.Default.decode(raw)
    }

    override fun serialize(encoder: Encoder, value: ByteArray?) {
        if (value == null) encoder.encodeNull()
        else encoder.encodeString(Base64.Default.encode(value))
    }
}

/**
 * 兼容插件 manifest.permissions.process（既可为 boolean，也可为 string[]）。
 */
object ProcessPermissionsSerializer : KSerializer<List<String>?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ProcessPermissions", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): List<String>? {
        val jsonDecoder = decoder as? JsonDecoder ?: return null
        return when (val el = jsonDecoder.decodeJsonElement()) {
            is JsonNull -> null
            is JsonPrimitive -> {
                if (el.booleanOrNull == true) listOf("*") else null
            }
            is JsonArray -> el.mapNotNull { it.toLossyString() }
            else -> null
        }
    }

    override fun serialize(encoder: Encoder, value: List<String>?) {
        if (value == null) {
            encoder.encodeNull()
            return
        }
        val jsonEncoder = encoder as? kotlinx.serialization.json.JsonEncoder ?: return
        jsonEncoder.encodeJsonElement(JsonArray(value.map { JsonPrimitive(it) }))
    }
}

/**
 * 将值类型多样的 HTTP Header 字典安全解码为 Map<String, String>。
 */
object LossyStringMapSerializer : KSerializer<Map<String, String>?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LossyStringMap", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): Map<String, String>? {
        val jsonDecoder = decoder as? JsonDecoder ?: return null
        val obj = jsonDecoder.decodeJsonElement() as? JsonObject ?: return null
        val out = LinkedHashMap<String, String>()
        for ((k, v) in obj) {
            val s = v.toLossyString()
            if (!s.isNullOrEmpty()) out[k] = s
        }
        return out.ifEmpty { null }
    }

    override fun serialize(encoder: Encoder, value: Map<String, String>?) {
        if (value == null) {
            encoder.encodeNull()
            return
        }
        val jsonEncoder = encoder as? kotlinx.serialization.json.JsonEncoder ?: return
        jsonEncoder.encodeJsonElement(JsonObject(value.mapValues { JsonPrimitive(it.value) }))
    }
}

private fun JsonElement.toLossyString(): String? {
    if (this is JsonNull) return null
    val p = this as? JsonPrimitive ?: return null
    if (p.isString) return p.content
    p.booleanOrNull?.let { return if (it) "true" else "false" }
    p.longOrNull?.let { return it.toString() }
    p.doubleOrNull?.let { d ->
        if (!d.isFinite()) return null
        return if (d == Math.rint(d) && Math.abs(d) < Long.MAX_VALUE.toDouble()) {
            d.toLong().toString()
        } else {
            d.toString()
        }
    }
    return p.content
}

private fun JsonElement.toLossyLong(): Long? {
    if (this is JsonNull) return null
    val p = this as? JsonPrimitive ?: return null
    p.longOrNull?.let { return it }
    p.doubleOrNull?.let { if (it.isFinite()) return it.roundToLong() }
    val trimmed = p.content.trim()
    trimmed.toLongOrNull()?.let { return it }
    trimmed.toDoubleOrNull()?.let { if (it.isFinite()) return it.roundToLong() }
    return null
}

private fun JsonElement.toLossyDouble(): Double? {
    if (this is JsonNull) return null
    val p = this as? JsonPrimitive ?: return null
    p.doubleOrNull?.let { if (it.isFinite()) return it }
    p.longOrNull?.let { return it.toDouble() }
    p.content.trim().toDoubleOrNull()?.let { if (it.isFinite()) return it }
    return null
}

private fun JsonElement.toLossyBoolean(): Boolean? {
    if (this is JsonNull) return null
    val p = this as? JsonPrimitive ?: return null
    p.booleanOrNull?.let { return it }
    p.intOrNull?.let { return it != 0 }
    return when (p.content.trim().lowercase()) {
        "true", "1", "yes" -> true
        "false", "0", "no" -> false
        else -> null
    }
}
