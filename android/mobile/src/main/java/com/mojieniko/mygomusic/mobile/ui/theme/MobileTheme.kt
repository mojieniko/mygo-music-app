package com.mojieniko.mygomusic.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import com.mojieniko.mygomusic.core.R as CoreR
import com.mojieniko.mygomusic.tv.core.model.AccentColorPreset

/**
 * 手机端语义色板（1:1 对齐 Apple iOS 26 `MyGoThemeTokens`：
 * 深色 OLED 纯黑 `#000000` + `#1C1C1E` 二级卡片 + `#252528` 胶囊；
 * 浅色纯白 `#FFFFFF` + `#F2F2F7` 分组卡片）。
 */
@Immutable
data class MobileColors(
    val isDark: Boolean,
    val accent: Color,
    val accentSoft: Color,
    val background: Color,
    val elevatedSurface: Color,
    val cardSurface: Color,
    val glassSurface: Color,
    val glassStrongSurface: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val artworkBorder: Color,
    val currentTrackFill: Color,
    val placeholderFill: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val divider: Color,
    val losslessGold: Color,
    val danger: Color,
    val pillUnselected: Color
)

fun mobilePalette(isDark: Boolean, accentPreset: AccentColorPreset): MobileColors {
    val (r, g, b) = accentPreset.rgb()
    val accent = Color(r, g, b)
    return if (isDark) {
        MobileColors(
            isDark = true,
            accent = accent,
            accentSoft = accent.copy(alpha = 0.18f),
            background = Color(0xFF000000),
            elevatedSurface = Color(0xFF1C1C1E),
            cardSurface = Color(0xFF1C1C1E),
            glassSurface = Color(0xFF1A1A1D).copy(alpha = 0.92f),
            glassStrongSurface = Color(0xFF141416).copy(alpha = 0.94f),
            glassBorder = Color.White.copy(alpha = 0.09f),
            glassHighlight = Color.White.copy(alpha = 0.14f),
            artworkBorder = Color.White.copy(alpha = 0.11f),
            currentTrackFill = Color.White.copy(alpha = 0.095f),
            placeholderFill = Color(0xFF1C1C1E),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color.White.copy(alpha = 0.60f),
            textTertiary = Color.White.copy(alpha = 0.40f),
            divider = Color.White.copy(alpha = 0.09f),
            losslessGold = Color(0xFFFAD980),
            danger = Color(0xFFFF453A),
            pillUnselected = Color(0xFF252528)
        )
    } else {
        MobileColors(
            isDark = false,
            accent = accent,
            accentSoft = accent.copy(alpha = 0.12f),
            background = Color(0xFFFFFFFF),
            elevatedSurface = Color(0xFFF2F2F7),
            cardSurface = Color(0xFFF2F2F7),
            glassSurface = Color(0xFFF7F7FA).copy(alpha = 0.92f),
            glassStrongSurface = Color(0xFFFBFBFD).copy(alpha = 0.96f),
            glassBorder = Color.Black.copy(alpha = 0.06f),
            glassHighlight = Color.White.copy(alpha = 0.92f),
            artworkBorder = Color.Black.copy(alpha = 0.07f),
            currentTrackFill = accent.copy(alpha = 0.075f),
            placeholderFill = Color.Black.copy(alpha = 0.065f),
            textPrimary = Color(0xFF000000),
            textSecondary = Color.Black.copy(alpha = 0.56f),
            textTertiary = Color.Black.copy(alpha = 0.38f),
            divider = Color.Black.copy(alpha = 0.08f),
            losslessGold = Color(0xFFB88200),
            danger = Color(0xFFFF3B30),
            pillUnselected = Color.Black.copy(alpha = 0.068f)
        )
    }
}

val LocalMobileColors = staticCompositionLocalOf {
    mobilePalette(isDark = true, accentPreset = AccentColorPreset.CRIMSON)
}

object MobileDesign {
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
}

@Composable
fun MobileTheme(
    darkTheme: Boolean,
    accentPreset: AccentColorPreset,
    content: @Composable () -> Unit
) {
    val palette = mobilePalette(darkTheme, accentPreset)
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            background = palette.background,
            surface = palette.elevatedSurface,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            background = palette.background,
            surface = palette.elevatedSurface,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider
        )
    }

    CompositionLocalProvider(LocalMobileColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MobileDesign.AppTypography,
            content = content
        )
    }
}
