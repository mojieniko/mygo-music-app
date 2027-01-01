package com.mojieniko.mygomusic.tv.core.model

import android.os.Build
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 与 Apple 端 `AppSettings` / `TVCompanionPortableSettings` rawValue 100% 对齐。
 */

@Serializable
enum class AppLanguage(val rawValue: String) {
    @SerialName("system") SYSTEM("system"),
    @SerialName("en") ENGLISH("en"),
    @SerialName("zh-CN") CHINESE("zh-CN");

    val displayName: String
        get() = when (this) {
            SYSTEM -> I18n.t("Follow System")
            ENGLISH -> "English"
            CHINESE -> "简体中文"
        }

    companion object {
        fun fromRaw(raw: String?): AppLanguage =
            entries.firstOrNull { it.rawValue == raw } ?: SYSTEM
    }
}

@Serializable
enum class AudioQuality(val rawValue: String, val labelKey: String) {
    @SerialName("standard") STANDARD("standard", "Standard"),
    @SerialName("high") HIGH("high", "High"),
    @SerialName("lossless") LOSSLESS("lossless", "Lossless");

    companion object {
        fun fromRaw(raw: String?): AudioQuality =
            entries.firstOrNull { it.rawValue == raw } ?: HIGH
    }
}

@Serializable
enum class AccentColorPreset(val rawValue: String, val labelKey: String) {
    @SerialName("crimson") CRIMSON("crimson", "Crimson"),
    @SerialName("amberGold") AMBER_GOLD("amberGold", "Amber Gold"),
    @SerialName("glacierBlue") GLACIER_BLUE("glacierBlue", "Glacier Blue"),
    @SerialName("dreamPurple") DREAM_PURPLE("dreamPurple", "Dream Purple"),
    @SerialName("emeraldGreen") EMERALD_GREEN("emeraldGreen", "Emerald Green");

    fun rgb(): Triple<Float, Float, Float> = when (this) {
        CRIMSON -> Triple(1.0f, 0.216f, 0.373f)
        AMBER_GOLD -> Triple(1.0f, 0.720f, 0.220f)
        GLACIER_BLUE -> Triple(0.240f, 0.660f, 1.0f)
        DREAM_PURPLE -> Triple(0.760f, 0.440f, 1.0f)
        EMERALD_GREEN -> Triple(0.220f, 0.860f, 0.560f)
    }

    companion object {
        fun fromRaw(raw: String?): AccentColorPreset =
            entries.firstOrNull { it.rawValue == raw } ?: CRIMSON
    }
}

/**
 * 律动视觉风格：注意 Apple 端 `.flow` 的 rawValue 为空字符串 `""`。
 */
@Serializable
enum class StageStyle(val rawValue: String, val labelKey: String) {
    @SerialName("") FLOW("", "Flow"),
    @SerialName("partita") PARTITA("partita", "Steps"),
    @SerialName("tilt") TILT("tilt", "Tilt");

    companion object {
        fun fromRaw(raw: String?): StageStyle =
            entries.firstOrNull { it.rawValue == raw } ?: FLOW
    }
}

@Serializable
enum class RepeatMode(val value: Int) {
    OFF(0), ALL(1), ONE(2);

    val next: RepeatMode
        get() = when (this) {
            OFF -> ALL
            ALL -> ONE
            ONE -> OFF
        }
}

@Serializable
data class SavedPlaybackSession(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = 0,
    val positionSeconds: Double = 0.0,
    val shuffle: Boolean = false,
    val order: List<Int>? = null,
    val repeatMode: RepeatMode = RepeatMode.OFF
)

@Serializable
enum class AppThemeMode(val rawValue: String, val labelKey: String) {
    @SerialName("system") SYSTEM("system", "Follow System"),
    @SerialName("light") LIGHT("light", "Light"),
    @SerialName("dark") DARK("dark", "Dark");

    companion object {
        fun fromRaw(raw: String?): AppThemeMode =
            entries.firstOrNull { it.rawValue == raw } ?: SYSTEM
    }
}

@Serializable
data class AppSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val source: String = "kugou-lite",
    val disabledPlugins: List<String> = emptyList(),
    val quality: AudioQuality = AudioQuality.LOSSLESS,
    val wifiQuality: AudioQuality = AudioQuality.LOSSLESS,
    val cellularQuality: AudioQuality = AudioQuality.HIGH,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val accentPreset: AccentColorPreset = AccentColorPreset.CRIMSON,
    val stageStyle: StageStyle = StageStyle.FLOW,
    val stageSparks: Boolean = true,
    val hotComments: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val cacheMB: Int = 2048,
    val searchHistory: List<String> = emptyList(),
    val githubToken: String = "",
    val pluginUpdates: Map<String, String> = emptyMap(),
    val reducedEffects: Boolean = false
) {
    companion object {
        fun isLegacyLowEndDevice(): Boolean =
            try {
                Build.VERSION.SDK_INT in 1..25
            } catch (_: Throwable) {
                false
            }
    }
}

/**
 * 音频信号路径信息。
 */
data class AudioSignalPathInfo(
    val sourceName: String,
    val deliveryMode: String,
    val codecFormat: String,
    val qualityTier: String,
    val isLossless: Boolean,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val transitionMode: String,
    val outputDeviceName: String,
    val outputPortType: String,
    val outputSampleRateHz: Int = 0,
    val isWirelessCompressedOutput: Boolean = false,
    val decoderName: String = "",
    val estimatedBitrateKbps: Int = 0
) {
    /**
     * 严格对齐 Apple Music / 行业标准：无损容器且采样率严格高于 48 kHz 才是高解析度无损；
     * 24-bit / 44.1–48 kHz 归类为标准无损。
     */
    val isHiResLossless: Boolean
        get() = isLossless && sampleRateHz > 48_000

    val localizedOutputPortLabel: String
        get() = when (outputPortType) {
            "Bluetooth" -> I18n.t("Bluetooth Audio")
            "USB Audio" -> I18n.t("USB Audio")
            "Headphones" -> I18n.t("Headphones")
            "Speaker" -> I18n.t("Built-in Speaker")
            "HDMI" -> "HDMI"
            else -> outputPortType
        }

    val sampleSpecLabel: String
        get() {
            if (sampleRateHz <= 0) return ""
            val khz = sampleRateHz / 1000.0
            val khzText = if (kotlin.math.abs(Math.rint(khz) - khz) < 0.05) {
                "${khz.toInt()} kHz"
            } else {
                String.format("%.1f kHz", khz)
            }
            return if (bitDepth > 0) "$bitDepth-bit / $khzText" else khzText
        }
}
