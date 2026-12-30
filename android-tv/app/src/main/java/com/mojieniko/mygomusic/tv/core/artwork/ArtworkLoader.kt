package com.mojieniko.mygomusic.tv.core.artwork

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import okio.Path.Companion.toOkioPath
import java.io.File
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropRGBColor
import com.mojieniko.mygomusic.tv.core.model.canonicalArtworkPixelSize
import com.mojieniko.mygomusic.tv.core.model.sizedImageURL
import com.mojieniko.mygomusic.tv.core.model.upgradedHighResArtworkURL
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * 封面加载器与主色 / 模糊氛围底图缓存：
 * - 白名单 CDN 高清升级（kugou 800/1080、music.126.net ?param=、y.gtimg.cn T00[12]R800x800）
 * - 首位高清快速回退，统一注入插件图片 requestHeaders
 * - 同步提供主色 RGB 与 40×40 纯 Kotlin BoxBlur 模糊底图（零 RenderScript/API 31 依赖，兼容 Android 7.1.2 与 Android 9）
 */
object ArtworkLoader {
    @Volatile
    var headersProvider: (String) -> Map<String, String> = { emptyMap() }

    private val rgbCache = LruCache<String, BackdropRGBColor>(400)
    private val blurredBackdropCache = LruCache<String, Bitmap>(24)

    private val _rgbVersion = MutableStateFlow(0L)
    val rgbVersion: StateFlow<Long> = _rgbVersion.asStateFlow()

    @Volatile
    private var loader: ImageLoader? = null

    fun cachedRGB(rawUrl: String?): BackdropRGBColor? {
        if (rawUrl.isNullOrBlank()) return null
        return rgbCache.get(rawUrl.trim())
    }

    fun cachedBlurredBackdrop(rawUrl: String?): Bitmap? {
        if (rawUrl.isNullOrBlank()) return null
        return blurredBackdropCache.get(rawUrl.trim())?.takeIf { !it.isRecycled }
    }

    fun sampleAndCacheDominantRGB(rawUrl: String, bitmap: Bitmap): BackdropRGBColor? {
        val key = rawUrl.trim()
        if (key.isEmpty()) return null
        var changed = false

        val rgb = rgbCache.get(key) ?: run {
            val extracted = extractDominantRGB(bitmap)
            if (extracted != null) {
                rgbCache.put(key, extracted)
                changed = true
            }
            extracted
        }

        if (blurredBackdropCache.get(key)?.takeIf { !it.isRecycled } == null) {
            createBlurredBackdrop(bitmap)?.let { blurred ->
                blurredBackdropCache.put(key, blurred)
                changed = true
            }
        }

        if (changed) {
            _rgbVersion.value = _rgbVersion.value + 1L
        }
        return rgb
    }

    /**
     * 主动确保指定封面的主色与模糊氛围底图已生成（使用 allowHardware(false) 避免硬件位图 getPixels 崩溃）。
     */
    suspend fun ensureBackdrop(context: Context, rawUrl: String?) {
        val key = rawUrl?.trim().orEmpty()
        if (key.isEmpty()) return
        if (cachedRGB(key) != null && cachedBlurredBackdrop(key) != null) return

        withContext(Dispatchers.IO) {
            try {
                val req = ImageRequest.Builder(context.applicationContext)
                    .data(key)
                    .size(160)
                    .allowHardware(false)
                    .build()
                val res = get(context.applicationContext).execute(req)
                if (res is SuccessResult) {
                    val bmp = res.image.toBitmap()
                    sampleAndCacheDominantRGB(key, bmp)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun extractDominantRGB(bitmap: Bitmap): BackdropRGBColor? {
        val soft = ensureReadableSoftwareBitmap(bitmap) ?: return null
        val w = 24
        val h = 24
        val small = Bitmap.createScaledBitmap(soft, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== soft && small !== bitmap) small.recycle()
        if (soft !== bitmap) soft.recycle()

        var rSum = 0.0; var gSum = 0.0; var bSum = 0.0; var wSum = 0.0
        for (argb in pixels) {
            val r = ((argb shr 16) and 0xFF) / 255.0
            val g = ((argb shr 8) and 0xFF) / 255.0
            val b = (argb and 0xFF) / 255.0
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val sat = if (mx > 0.001) (mx - mn) / mx else 0.0
            val lum = 0.299 * r + 0.587 * g + 0.114 * b
            if (lum < 0.06 || lum > 0.94) continue
            val weight = 0.25 + sat * 2.2
            rSum += r * weight; gSum += g * weight; bSum += b * weight; wSum += weight
        }
        return if (wSum > 0.01) BackdropRGBColor(rSum / wSum, gSum / wSum, bSum / wSum) else null
    }

    /**
     * 下采样到 40×40 后做 3 遍可分离整数 BoxBlur（近似高斯模糊），耗时 < 2ms、内存仅 ~6KB。
     */
    private fun createBlurredBackdrop(bitmap: Bitmap): Bitmap? {
        return try {
            val soft = ensureReadableSoftwareBitmap(bitmap) ?: return null
            val size = 40
            val scaled = Bitmap.createScaledBitmap(soft, size, size, true)
            val src = IntArray(size * size)
            val tmp = IntArray(size * size)
            scaled.getPixels(src, 0, size, 0, 0, size, size)
            if (scaled !== soft && scaled !== bitmap) scaled.recycle()
            if (soft !== bitmap) soft.recycle()

            val radius = 3
            repeat(3) {
                boxBlurHorizontal(src, tmp, size, size, radius)
                boxBlurVertical(tmp, src, size, size, radius)
            }
            // 轻微提饱和避免模糊后发灰，呈现 Apple Music 级通透氛围光雾
            for (i in src.indices) {
                val c = src[i]
                var r = (c shr 16) and 0xFF
                var g = (c shr 8) and 0xFF
                var b = c and 0xFF
                val gray = (0.299f * r + 0.587f * g + 0.114f * b)
                r = (gray + (r - gray) * 1.24f).toInt().coerceIn(0, 255)
                g = (gray + (g - gray) * 1.24f).toInt().coerceIn(0, 255)
                b = (gray + (b - gray) * 1.24f).toInt().coerceIn(0, 255)
                src[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            Bitmap.createBitmap(src, size, size, Bitmap.Config.ARGB_8888)
        } catch (_: Throwable) {
            null
        }
    }

    private fun ensureReadableSoftwareBitmap(bitmap: Bitmap): Bitmap? {
        if (bitmap.isRecycled) return null
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        }
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val window = r * 2 + 1
        for (y in 0 until h) {
            val rowOffset = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (dx in -r..r) {
                val c = src[rowOffset + dx.coerceIn(0, w - 1)]
                rSum += (c shr 16) and 0xFF
                gSum += (c shr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (x in 0 until w) {
                dst[rowOffset + x] = (0xFF shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)
                val outC = src[rowOffset + (x - r).coerceIn(0, w - 1)]
                val inC = src[rowOffset + (x + r + 1).coerceIn(0, w - 1)]
                rSum += ((inC shr 16) and 0xFF) - ((outC shr 16) and 0xFF)
                gSum += ((inC shr 8) and 0xFF) - ((outC shr 8) and 0xFF)
                bSum += (inC and 0xFF) - (outC and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val window = r * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (dy in -r..r) {
                val c = src[dy.coerceIn(0, h - 1) * w + x]
                rSum += (c shr 16) and 0xFF
                gSum += (c shr 8) and 0xFF
                bSum += c and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)
                val outC = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inC = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                rSum += ((inC shr 16) and 0xFF) - ((outC shr 16) and 0xFF)
                gSum += ((inC shr 8) and 0xFF) - ((outC shr 8) and 0xFF)
                bSum += (inC and 0xFF) - (outC and 0xFF)
            }
        }
    }

    fun get(context: Context): ImageLoader {
        loader?.let { return it }
        return synchronized(this) {
            loader ?: build(context.applicationContext).also { loader = it }
        }
    }

    private fun build(context: Context): ImageLoader {
        val artworkClient: OkHttpClient = DualOkHttpFactory.externalFollowRedirectClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val rawUrl = req.url.toString()
                val extra = headersProvider(rawUrl)
                val b = req.newBuilder()
                extra.forEach { (k, v) -> b.header(k, v) }
                chain.proceed(b.build())
            }
            .build()

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = (am?.isLowRamDevice == true) || Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, if (isLowRam) 0.15 else 0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "mygo_artwork_cache").toOkioPath())
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(HighResArtworkInterceptor())
                add(OkHttpNetworkFetcherFactory(callFactory = { artworkClient }))
            }
            .build()
    }

    /**
     * 生成候选 URL 列表：白名单高清升级首位、原始 URL 次位兜底，若有 `{size}` 占位符再附 400 / 240 降级候选。
     */
    fun resolveCandidates(rawUrl: String?, requestedPx: Int): List<String> {
        var norm = rawUrl?.trim().orEmpty()
        if (norm.isEmpty()) return emptyList()
        if (norm.startsWith("//")) norm = "https:$norm"

        val px = canonicalArtworkPixelSize(requestedPx)
        val hasSize = norm.contains("{size}", ignoreCase = true) || norm.contains("%7Bsize%7D", ignoreCase = true)
        val resolved = sizedImageURL(norm, px) ?: return emptyList()

        val out = mutableListOf<String>()
        upgradedHighResArtworkURL(resolved, px)?.let { out.add(it) }
        if (resolved !in out) out.add(resolved)
        if (hasSize) {
            for (fbPx in listOf(400, 240)) {
                if (fbPx < px) {
                    sizedImageURL(norm, fbPx)?.let { if (it !in out) out.add(it) }
                }
            }
        }
        return out
    }

    private class HighResArtworkInterceptor : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            val original = chain.request
            val rawUrl = original.data as? String ?: return chain.proceed()
            if (!rawUrl.startsWith("http") && !rawUrl.startsWith("//")) {
                return chain.proceed()
            }
            val sizePx = max(
                (original.sizeResolver.size().width as? coil3.size.Dimension.Pixels)?.px ?: 640,
                (original.sizeResolver.size().height as? coil3.size.Dimension.Pixels)?.px ?: 640
            )
            val candidates = resolveCandidates(rawUrl, sizePx)
            if (candidates.isEmpty()) return chain.proceed()

            var lastResult: ImageResult? = null
            for ((idx, cand) in candidates.withIndex()) {
                val res = if (candidates.size > 1 && idx == 0) {
                    // 首位白名单高清候选设 3.5s 快速超时，回源慢立即降级原图
                    withTimeoutOrNull(3_500L) {
                        chain.withRequest(original.newBuilder().data(cand).build()).proceed()
                    }
                } else {
                    chain.withRequest(original.newBuilder().data(cand).build()).proceed()
                }
                if (res is SuccessResult) {
                    if (cachedRGB(rawUrl) == null || cachedBlurredBackdrop(rawUrl) == null) {
                        try {
                            sampleAndCacheDominantRGB(rawUrl, res.image.toBitmap())
                        } catch (_: Throwable) {
                        }
                    }
                    return res
                }
                if (res != null) lastResult = res
            }
            return lastResult ?: chain.proceed()
        }
    }
}
