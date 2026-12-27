package com.mojieniko.mygomusic.tv.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mojieniko.mygomusic.tv.R
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropRGBColor
import com.mojieniko.mygomusic.tv.core.model.AccentColorPreset
import kotlin.math.max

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
     * 内置 MiSans 三字重无衬线字体（免费可商用，全设备统一苹方级清晰细腻观感）。
     * 使用 by lazy 防止纯 JVM 单元测试触发 Android R.font 初始化异常。
     */
    val AppFontFamily: FontFamily by lazy {
        FontFamily(
            Font(R.font.misans_regular, FontWeight.Light),
            Font(R.font.misans_regular, FontWeight.Normal),
            Font(R.font.misans_regular, FontWeight.Medium),
            Font(R.font.misans_semibold, FontWeight.SemiBold),
            Font(R.font.misans_bold, FontWeight.Bold),
            Font(R.font.misans_bold, FontWeight.ExtraBold),
            Font(R.font.misans_bold, FontWeight.Black)
        )
    }

    val TabularTextStyle: TextStyle by lazy {
        TextStyle(fontFamily = AppFontFamily, fontFeatureSettings = "tnum")
    }

    val AppTypography: Typography by lazy {
        val base = Typography()
        Typography(
            displayLarge = base.displayLarge.copy(fontFamily = AppFontFamily),
            displayMedium = base.displayMedium.copy(fontFamily = AppFontFamily),
            displaySmall = base.displaySmall.copy(fontFamily = AppFontFamily),
            headlineLarge = base.headlineLarge.copy(fontFamily = AppFontFamily),
            headlineMedium = base.headlineMedium.copy(fontFamily = AppFontFamily),
            headlineSmall = base.headlineSmall.copy(fontFamily = AppFontFamily),
            titleLarge = base.titleLarge.copy(fontFamily = AppFontFamily),
            titleMedium = base.titleMedium.copy(fontFamily = AppFontFamily),
            titleSmall = base.titleSmall.copy(fontFamily = AppFontFamily),
            bodyLarge = base.bodyLarge.copy(fontFamily = AppFontFamily),
            bodyMedium = base.bodyMedium.copy(fontFamily = AppFontFamily),
            bodySmall = base.bodySmall.copy(fontFamily = AppFontFamily),
            labelLarge = base.labelLarge.copy(fontFamily = AppFontFamily),
            labelMedium = base.labelMedium.copy(fontFamily = AppFontFamily),
            labelSmall = base.labelSmall.copy(fontFamily = AppFontFamily)
        )
    }

    val HorizontalInset = 40.dp
    val TopInset = 20.dp
    val BottomInset = 36.dp
    val SectionSpacing = 26.dp
    val ShelfItemSpacing = 20.dp
    val CardCornerRadius = 12.dp
    val HeroCornerRadius = 16.dp
    val AlbumCardSize = 136.dp
    val ArtistCardSize = 122.dp
    val GridCardSize = 148.dp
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
