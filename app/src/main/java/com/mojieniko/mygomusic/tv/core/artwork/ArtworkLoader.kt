package com.mojieniko.mygomusic.tv.core.artwork

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import coil3.ImageLoader
import coil3.intercept.Interceptor
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.toBitmap
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropRGBColor
import com.mojieniko.mygomusic.tv.core.model.canonicalArtworkPixelSize
import com.mojieniko.mygomusic.tv.core.model.sizedImageURL
import com.mojieniko.mygomusic.tv.core.model.upgradedHighResArtworkURL
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * 封面加载器与主色缓存：
 * - 白名单 CDN 高清升级（kugou 800/1080、music.126.net ?param=、y.gtimg.cn T00[12]R800x800）
 * - 首位高清 4.5s 快速超时，失败立即回退原始 URL
 * - 统一注入插件图片 requestHeaders
 */
object ArtworkLoader {
    @Volatile
    var headersProvider: (String) -> Map<String, String> = { emptyMap() }

    private val rgbCache = LruCache<String, BackdropRGBColor>(400)

    @Volatile
    private var loader: ImageLoader? = null

    fun cachedRGB(rawUrl: String?): BackdropRGBColor? {
        if (rawUrl.isNullOrBlank()) return null
        return rgbCache.get(rawUrl.trim())
    }

    fun sampleAndCacheDominantRGB(rawUrl: String, bitmap: Bitmap): BackdropRGBColor? {
        rgbCache.get(rawUrl)?.let { return it }
        val w = 24
        val h = 24
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()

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
        val rgb = if (wSum > 0.01) BackdropRGBColor(rSum / wSum, gSum / wSum, bSum / wSum) else return null
        rgbCache.put(rawUrl, rgb)
        return rgb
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

        return ImageLoader.Builder(context)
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
            for (cand in candidates) {
                val res = chain.withRequest(original.newBuilder().data(cand).build()).proceed()
                if (res is SuccessResult) {
                    try {
                        sampleAndCacheDominantRGB(rawUrl, res.image.toBitmap())
                    } catch (_: Throwable) {
                    }
                    return res
                }
                lastResult = res
            }
            return lastResult ?: chain.proceed()
        }
    }
}
