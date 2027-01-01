package com.mojieniko.mygomusic.tv.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import com.mojieniko.mygomusic.core.R as CoreR
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropRGBColor
import com.mojieniko.mygomusic.tv.core.model.AccentColorPreset
import kotlin.math.max

/**
 * 低端设备减负动效开关，从 `TVMainRootScreen` 向下透传给背景模糊、离屏遮罩、黑胶旋转、动态音柱与律动粒子。
 */
val LocalReducedEffects = compositionLocalOf { false }

/**
 * 10-Foot 客厅设计常量（Android TV 960×540 dp 基准，对照 Apple tvOS `TVDesign` 1920×1080 pt）。
 */
object TVDesign {
    val DeepBackground = Color(0xFF0A0C12)
    val GlassSurface = Color(0x20161922)
    val GlassCapsuleFill = Color(0x46151821)
    val GlassCardFill = Color(0x28181B24)
    val GlassBorder = Color(0x28FFFFFF)
    val GlassTopHighlightBorder = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.08f)
        )
    )
    val LosslessGold = Color(0xFFFAD980)

    /**
     * 内置华为 HarmonyOS Sans SC 三字重无衬线字体（免费可商用，全设备统一温润接近苹方的观感）。
     * 使用 by lazy 防止纯 JVM 单元测试触发 Android R.font 初始化异常。
     */
    val AppFontFamily: FontFamily by lazy {
        FontFamily(
            Font(CoreR.font.harmonyos_sans_sc_regular, FontWeight.Light),
            Font(CoreR.font.harmonyos_sans_sc_regular, FontWeight.Normal),
            Font(CoreR.font.harmonyos_sans_sc_medium, FontWeight.Medium),
            Font(CoreR.font.harmonyos_sans_sc_medium, FontWeight.SemiBold),
            Font(CoreR.font.harmonyos_sans_sc_bold, FontWeight.Bold),
            Font(CoreR.font.harmonyos_sans_sc_bold, FontWeight.ExtraBold),
            Font(CoreR.font.harmonyos_sans_sc_bold, FontWeight.Black)
        )
    }

    @Suppress("DEPRECATION")
    val CleanPlatformTextStyle: PlatformTextStyle by lazy {
        PlatformTextStyle(includeFontPadding = false)
    }

    val CleanLineHeightStyle: LineHeightStyle by lazy {
        LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both
        )
    }

    val TabularTextStyle: TextStyle by lazy {
        TextStyle(
            fontFamily = AppFontFamily,
            fontFeatureSettings = "tnum",
            platformStyle = CleanPlatformTextStyle,
            lineHeightStyle = CleanLineHeightStyle
        )
    }

    /**
     * 统一安全构造带阴影/字重/行高的文本样式，强制保留 HarmonyOS 字体与行高基线，
     * 杜绝裸写 `TextStyle(shadow = ...)` / `TextStyle.Default` 造成的双层重影与字宽突变。
     */
    fun cleanTextStyle(
        base: TextStyle,
        fontSize: androidx.compose.ui.unit.TextUnit = base.fontSize,
        fontWeight: FontWeight? = base.fontWeight,
        fontStyle: androidx.compose.ui.text.font.FontStyle? = base.fontStyle,
        lineHeight: androidx.compose.ui.unit.TextUnit = base.lineHeight,
        shadow: androidx.compose.ui.graphics.Shadow? = base.shadow,
        brush: Brush? = null
    ): TextStyle = if (brush != null) {
        base.copy(
            fontFamily = AppFontFamily,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            lineHeight = lineHeight,
            shadow = shadow,
            brush = brush,
            platformStyle = CleanPlatformTextStyle,
            lineHeightStyle = CleanLineHeightStyle
        )
    } else {
        base.copy(
            fontFamily = AppFontFamily,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            lineHeight = lineHeight,
            shadow = shadow,
            platformStyle = CleanPlatformTextStyle,
            lineHeightStyle = CleanLineHeightStyle
        )
    }

    val AppTypography: Typography by lazy {
        val base = Typography()
        fun TextStyle.clean(): TextStyle = copy(
            fontFamily = AppFontFamily,
            platformStyle = CleanPlatformTextStyle,
            lineHeightStyle = CleanLineHeightStyle
        )
        Typography(
            displayLarge = base.displayLarge.clean(),
            displayMedium = base.displayMedium.clean(),
            displaySmall = base.displaySmall.clean(),
            headlineLarge = base.headlineLarge.clean(),
            headlineMedium = base.headlineMedium.clean(),
            headlineSmall = base.headlineSmall.clean(),
            titleLarge = base.titleLarge.clean(),
            titleMedium = base.titleMedium.clean(),
            titleSmall = base.titleSmall.clean(),
            bodyLarge = base.bodyLarge.clean(),
            bodyMedium = base.bodyMedium.clean(),
            bodySmall = base.bodySmall.clean(),
            labelLarge = base.labelLarge.clean(),
            labelMedium = base.labelMedium.clean(),
            labelSmall = base.labelSmall.clean()
        )
    }

    val HorizontalInset = 40.dp
    val TopInset = 20.dp
    val BottomInset = 36.dp
    val SectionSpacing = 22.dp
    val ShelfItemSpacing = 20.dp
    val CardCornerRadius = 12.dp
    val HeroCornerRadius = 16.dp
    val AlbumCardSize = 136.dp
    val ArtistCardSize = 122.dp
    val GridCardSize = 146.dp
    val SidebarWidth = 186.dp
    val SidebarSpacing = 24.dp
    val DetailCoverSize = 190.dp

    fun accentColor(preset: AccentColorPreset): Color {
        val (r, g, b) = preset.rgb()
        return Color(r, g, b)
    }

    fun stageGlowColor(accent: Color, alpha: Float): Color =
        accent.copy(alpha = alpha.coerceIn(0f, 1f))

    fun brightenedStageAccent(rgb: BackdropRGBColor?, fallback: Color): Color {
        if (rgb == null) return fallback
        val mx = max(rgb.r, max(rgb.g, rgb.b))
        val boost = if (mx < 0.45) 0.68 / max(0.18, mx) else 1.15
        return Color(
            red = (rgb.r * boost).coerceIn(0.28, 1.0).toFloat(),
            green = (rgb.g * boost).coerceIn(0.28, 1.0).toFloat(),
            blue = (rgb.b * boost).coerceIn(0.28, 1.0).toFloat()
        )
    }

    fun formatDuration(seconds: Double): String {
        if (!seconds.isFinite() || seconds < 0.0) return "0:00"
        val total = seconds.toLong()
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    fun formatCommentDate(rawTimestamp: Long?): String {
        if (rawTimestamp == null || rawTimestamp <= 0L) return ""
        val millis = if (rawTimestamp > 10_000_000_000L) rawTimestamp else rawTimestamp * 1000L
        return runCatching {
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                .format(java.util.Date(millis))
        }.getOrDefault("")
    }

    val ThemePalettes: List<Pair<Color, Color>> = listOf(
        Color(0xFFD63D5C) to Color(0xFF7A1A3D),
        Color(0xFF386BDB) to Color(0xFF1F338A),
        Color(0xFF24998F) to Color(0xFF125261),
        Color(0xFFD6852E) to Color(0xFF803D14),
        Color(0xFF7A4CD1) to Color(0xFF42248A),
        Color(0xFFDB5C3D) to Color(0xFF852924),
        Color(0xFF2E8AC7) to Color(0xFF17427A),
        Color(0xFFC23D85) to Color(0xFF6B1A57),
        Color(0xFF339461) to Color(0xFF1A5238),
        Color(0xFFAD7042) to Color(0xFF613824),
        Color(0xFFA842BD) to Color(0xFF5C1F7A),
        Color(0xFF299EB8) to Color(0xFF144D70)
    )

    fun stablePaletteIndex(seed: String): Int {
        var hash = 14695981039346656037uL
        for (b in seed.trim().lowercase().toByteArray(Charsets.UTF_8)) {
            hash = hash xor (b.toUByte().toULong())
            hash *= 1099511628211uL
        }
        return (hash % ThemePalettes.size.toULong()).toInt()
    }
}
