package com.mojieniko.mygomusic.tv.core.artwork

import android.graphics.Bitmap
import android.media.FaceDetector
import android.util.LruCache
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropRGBColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

enum class TVArtistHeroLayoutMode {
    CINEMATIC_WIDE,
    EDITORIAL_PORTRAIT,
    VINYL_COLLAGE,
    MONOGRAM_STAGE
}

data class TVArtistHeroAnalysis(
    val aspectRatio: Float,
    val focusX: Float,
    val focusY: Float,
    val hasDetectedFace: Boolean,
    val averageLuminance: Double,
    val borderLuminance: Double,
    val averageSaturation: Double = 0.30,
    val leftEdgeTopRGB: BackdropRGBColor? = null,
    val leftEdgeMidRGB: BackdropRGBColor? = null,
    val leftEdgeBottomRGB: BackdropRGBColor? = null
) {
    val isDarkStudioPortrait: Boolean
        get() = borderLuminance < 0.16 || averageLuminance < 0.18

    val isBrightStudioPortrait: Boolean
        get() = borderLuminance > 0.58

    val isLowSaturationPortrait: Boolean
        get() = averageSaturation < 0.14

    companion object {
        fun resolveLayoutMode(
            hasArtistPortrait: Boolean,
            artistAspectRatio: Float?,
            albumArtworkCount: Int
        ): TVArtistHeroLayoutMode {
            if (hasArtistPortrait) {
                if (artistAspectRatio != null && artistAspectRatio >= 1.50f) {
                    return TVArtistHeroLayoutMode.CINEMATIC_WIDE
                }
                return TVArtistHeroLayoutMode.EDITORIAL_PORTRAIT
            }
            if (albumArtworkCount > 0) return TVArtistHeroLayoutMode.VINYL_COLLAGE
            return TVArtistHeroLayoutMode.MONOGRAM_STAGE
        }

        fun clampExtensionRGB(r: Double, g: Double, b: Double): BackdropRGBColor {
            val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
            return if (lum > 0.42) {
                val k = 0.36 / lum
                BackdropRGBColor(r * k, g * k, b * k)
            } else {
                BackdropRGBColor(r, g, b)
            }
        }
    }
}

/**
 * 1:1 对照 Apple 端 `TVArtistArtworkAnalyzer.swift`：
 * - 32×32 感知亮度 / 边框亮度 / 饱和度 / 左边缘上中下三段色采样
 * - 零 GMS 依赖的 Android 原生 `FaceDetector` 人脸锚点（失败回退黄金位 y=0.24 / 0.36）
 */
object ArtistArtworkAnalyzer {
    private val cache = LruCache<String, TVArtistHeroAnalysis>(120)

    fun cached(cacheKey: String): TVArtistHeroAnalysis? {
        if (cacheKey.isEmpty()) return null
        return cache.get(cacheKey)
    }

    /**
     * 毫秒级（<2ms）左边缘三段色/亮度/饱和度快速采样，不含人脸检测，用于首帧即刻融景。
     */
    fun analyzeColorFast(bitmap: Bitmap): TVArtistHeroAnalysis {
        val ratio = if (bitmap.height > 0) bitmap.width.toFloat() / bitmap.height.toFloat() else 1f
        val grid = 32
        val small = Bitmap.createScaledBitmap(bitmap, grid, grid, true)
        val pixels = IntArray(grid * grid)
        small.getPixels(pixels, 0, grid, 0, 0, grid, grid)
        if (small !== bitmap) small.recycle()
        return analyzePixels(pixels, grid, grid, ratio)
    }

    /**
     * 后台异步跑人脸锚点微调并写入缓存。
     */
    suspend fun refineWithFace(
        bitmap: Bitmap,
        base: TVArtistHeroAnalysis,
        cacheKey: String
    ): TVArtistHeroAnalysis {
        val refined = withContext(Dispatchers.Default) {
            val faceFocus = detectPrimaryFaceFocus(bitmap)
            if (faceFocus != null) {
                base.copy(focusX = faceFocus.first, focusY = faceFocus.second, hasDetectedFace = true)
            } else {
                base
            }
        }
        if (cacheKey.isNotEmpty()) {
            cache.put(cacheKey, refined)
        }
        return refined
    }

    suspend fun analyze(bitmap: Bitmap, cacheKey: String): TVArtistHeroAnalysis {
        if (cacheKey.isNotEmpty()) {
            cache.get(cacheKey)?.let { return it }
        }
        val result = withContext(Dispatchers.Default) {
            analyzeBitmapSync(bitmap)
        }
        if (cacheKey.isNotEmpty()) {
            cache.put(cacheKey, result)
        }
        return result
    }

    fun analyzePixels(pixels: IntArray, width: Int, height: Int, aspectRatio: Float): TVArtistHeroAnalysis {
        var totalLum = 0.0
        var totalSat = 0.0
        var borderLum = 0.0
        var borderCount = 0
        val edgeMargin = 5

        var topR = 0.0; var topG = 0.0; var topB = 0.0; var topC = 0
        var midR = 0.0; var midG = 0.0; var midB = 0.0; var midC = 0
        var botR = 0.0; var botG = 0.0; var botB = 0.0; var botC = 0

        for (y in 0 until height) {
            for (x in 0 until width) {
                val argb = pixels[y * width + x]
                val r = ((argb shr 16) and 0xFF) / 255.0
                val g = ((argb shr 8) and 0xFF) / 255.0
                val b = (argb and 0xFF) / 255.0
                val mx = max(r, max(g, b))
                val mn = min(r, min(g, b))
                val sat = if (mx > 0.01) (mx - mn) / mx else 0.0
                val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b

                totalLum += lum
                totalSat += sat

                if (x < edgeMargin || x >= width - edgeMargin || y < edgeMargin || y >= height - edgeMargin) {
                    borderLum += lum
                    borderCount++
                }
                if (x < max(1, (width * 0.15).toInt())) {
                    when {
                        y < height / 3 -> { topR += r; topG += g; topB += b; topC++ }
                        y < (height * 2) / 3 -> { midR += r; midG += g; midB += b; midC++ }
                        else -> { botR += r; botG += g; botB += b; botC++ }
                    }
                }
            }
        }

        val total = (width * height).coerceAtLeast(1).toDouble()
        val avgLum = totalLum / total
        val avgSat = totalSat / total
        val bLum = if (borderCount > 0) borderLum / borderCount else avgLum

        val leftTop = if (topC > 0) TVArtistHeroAnalysis.clampExtensionRGB(topR / topC, topG / topC, topB / topC) else null
        val leftMid = if (midC > 0) TVArtistHeroAnalysis.clampExtensionRGB(midR / midC, midG / midC, midB / midC) else null
        val leftBot = if (botC > 0) TVArtistHeroAnalysis.clampExtensionRGB(botR / botC, botG / botC, botB / botC) else null

        val fallbackY = if (aspectRatio >= 1.50f) 0.36f else 0.24f
        return TVArtistHeroAnalysis(
            aspectRatio = aspectRatio,
            focusX = 0.5f,
            focusY = fallbackY,
            hasDetectedFace = false,
            averageLuminance = avgLum,
            borderLuminance = bLum,
            averageSaturation = avgSat,
            leftEdgeTopRGB = leftTop,
            leftEdgeMidRGB = leftMid,
            leftEdgeBottomRGB = leftBot
        )
    }

    private fun analyzeBitmapSync(bitmap: Bitmap): TVArtistHeroAnalysis {
        val ratio = if (bitmap.height > 0) bitmap.width.toFloat() / bitmap.height.toFloat() else 1f
        val grid = 32
        val small = Bitmap.createScaledBitmap(bitmap, grid, grid, true)
        val pixels = IntArray(grid * grid)
        small.getPixels(pixels, 0, grid, 0, 0, grid, grid)
        if (small !== bitmap) small.recycle()

        val base = analyzePixels(pixels, grid, grid, ratio)
        val faceFocus = detectPrimaryFaceFocus(bitmap)
        return if (faceFocus != null) {
            base.copy(focusX = faceFocus.first, focusY = faceFocus.second, hasDetectedFace = true)
        } else {
            base
        }
    }

    private fun detectPrimaryFaceFocus(bitmap: Bitmap): Pair<Float, Float>? {
        return try {
            // Android FaceDetector 仅支持偶数宽度的 RGB_565
            val maxDim = 320f
            val scale = min(1f, maxDim / max(bitmap.width, bitmap.height).coerceAtLeast(1))
            var w = (bitmap.width * scale).toInt().coerceAtLeast(2)
            val h = (bitmap.height * scale).toInt().coerceAtLeast(2)
            if (w % 2 != 0) w -= 1
            val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
            val rgb565 = scaled.copy(Bitmap.Config.RGB_565, false)
            if (scaled !== bitmap) scaled.recycle()

            val detector = FaceDetector(rgb565.width, rgb565.height, 1)
            val faces = arrayOfNulls<FaceDetector.Face>(1)
            val count = detector.findFaces(rgb565, faces)
            rgb565.recycle()
            val face = faces.firstOrNull()
            if (count > 0 && face != null && face.confidence() >= 0.4f) {
                val mid = android.graphics.PointF()
                face.getMidPoint(mid)
                val cx = (mid.x / w).coerceIn(0.18f, 0.82f)
                val cy = (mid.y / h).coerceIn(0.14f, 0.72f)
                cx to cy
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
