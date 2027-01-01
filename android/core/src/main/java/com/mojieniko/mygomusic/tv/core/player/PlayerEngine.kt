package com.mojieniko.mygomusic.tv.core.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.mojieniko.mygomusic.tv.core.lyrics.AudioRhythmState
import com.mojieniko.mygomusic.tv.core.lyrics.LyricLine
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.lyrics.StageMath
import com.mojieniko.mygomusic.tv.core.model.AudioQuality
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.MusicSource
import com.mojieniko.mygomusic.tv.core.model.RawLyrics
import com.mojieniko.mygomusic.tv.core.model.RepeatMode
import com.mojieniko.mygomusic.tv.core.model.SavedPlaybackSession
import com.mojieniko.mygomusic.tv.core.model.StreamInfo
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * AndroidX Media3 (ExoPlayer) 播放引擎：
 * - HTTP Range 边下边播缓存（SimpleCache LRU）
 * - 支持 FLAC / WAV / MP3 / AAC / M4A / M4S / HLS
 * - 动态注入插件 stream.headers（防盗链 / Referer / Cookie）
 * - Gapless 队列衔接 + 真实采样率/位深信号路径读取 + 零权限 FFT 律动频谱
 */
@OptIn(UnstableApi::class)
class PlayerEngine(
    private val context: Context,
    private val sessionFile: File,
    private val sourceResolver: (String?) -> MusicSource?,
    private val qualityProvider: () -> AudioQuality,
    private val cacheLimitMBProvider: () -> Int = { 2048 }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }
    private val spectrumProcessor = AudioSpectrumProcessor()
    private val headerMapLock = Any()
    private val headersByUrl = object : LinkedHashMap<String, Map<String, String>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, String>>?): Boolean = size > 64
    }
    private val headersByKey = object : LinkedHashMap<String, Map<String, String>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, String>>?): Boolean = size > 64
    }

    var onNotice: ((String) -> Unit)? = null
    var offlineFileResolver: ((Track) -> File?)? = null
    var offlineLyricsResolver: ((Track) -> RawLyrics?)? = null
    var episodePositionProvider: ((String) -> Double?)? = null
    var onEpisodeProgressUpdated: ((String, Double, Double) -> Unit)? = null
    private var lastEpisodeReportMs: Long = 0L

    private fun reportEpisodeProgressNow(track: Track? = _currentTrack.value, forceComplete: Boolean = false) {
        val cur = track ?: return
        if (!cur.isEpisode) return
        val dur = _durationSec.value.coerceAtLeast(cur.durationSeconds)
        val pos = if (forceComplete && dur > 0.0) dur else lastKnownPosSec
        lastEpisodeReportMs = System.currentTimeMillis()
        onEpisodeProgressUpdated?.invoke(cur.compositeKey, pos, dur)
    }

    private fun storeRequestHeaders(cacheKey: String?, url: String, headers: Map<String, String>?) {
        if (headers.isNullOrEmpty()) return
        synchronized(headerMapLock) {
            headersByUrl[url] = headers
            if (!cacheKey.isNullOrEmpty()) headersByKey[cacheKey] = headers
        }
    }

    private fun lookupRequestHeaders(cacheKey: String?, url: String): Map<String, String>? =
        synchronized(headerMapLock) {
            cacheKey?.let { headersByKey[it] } ?: headersByUrl[url]
        }

    private fun removeRequestHeaders(cacheKey: String?, url: String?) {
        synchronized(headerMapLock) {
            if (!url.isNullOrEmpty()) headersByUrl.remove(url)
            if (!cacheKey.isNullOrEmpty()) headersByKey.remove(cacheKey)
        }
    }

    private val cacheDir = File(context.cacheDir, "mygo_audio_cache").apply { mkdirs() }
    val simpleCache: SimpleCache by lazy {
        val limitBytes = cacheLimitMBProvider().coerceIn(128, 16384).toLong() * 1024L * 1024L
        SimpleCache(
            cacheDir,
            LeastRecentlyUsedCacheEvictor(limitBytes),
            StandaloneDatabaseProvider(context)
        )
    }

    @Volatile
    private var playerInitialized = false
    val exoPlayer: ExoPlayer by lazy {
        val okHttpFactory = OkHttpDataSource.Factory(DualOkHttpFactory.audioStreamHttpClient)
            .setContentTypePredicate { contentType ->
                !AudioFormatInspector.isAudioErrorContentType(contentType)
            }
        val resolvingFactory = ResolvingDataSource.Factory(okHttpFactory) { dataSpec ->
            val extra = lookupRequestHeaders(dataSpec.key, dataSpec.uri.toString())
            if (extra.isNullOrEmpty()) dataSpec
            else dataSpec.withAdditionalHeaders(extra)
        }
        val upstreamFactory = DefaultDataSource.Factory(context, resolvingFactory)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(simpleCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(true)
                .setAudioProcessors(arrayOf(spectrumProcessor))
                .build()
        }
            .setEnableAudioFloatOutput(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            .setEnableDecoderFallback(true)

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)

        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory, extractorsFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                addListener(playerListener)
                addAnalyticsListener(analyticsListener)
                playerInitialized = true
            }
    }

    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue: StateFlow<List<Track>> = _queue.asStateFlow()

    private val _order = MutableStateFlow<List<Int>>(emptyList())
    private val _currentOrderIndex = MutableStateFlow(0)
    val currentOrderIndex: StateFlow<Int> = _currentOrderIndex.asStateFlow()

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _currentStream = MutableStateFlow<StreamInfo?>(null)
    val currentStream: StateFlow<StreamInfo?> = _currentStream.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _positionSec = MutableStateFlow(0.0)
    val positionSec: StateFlow<Double> = _positionSec.asStateFlow()

    private val _durationSec = MutableStateFlow(0.0)
    val durationSec: StateFlow<Double> = _durationSec.asStateFlow()

    private val _shuffle = MutableStateFlow(false)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatMode.OFF)
    val repeatMode: StateFlow<RepeatMode> = _repeatMode.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _lyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val lyrics: StateFlow<List<LyricLine>> = _lyrics.asStateFlow()

    private val _lyricsLoaded = MutableStateFlow(false)
    val lyricsLoaded: StateFlow<Boolean> = _lyricsLoaded.asStateFlow()

    private val _activeSampleRateHz = MutableStateFlow(0)
    val activeSampleRateHz: StateFlow<Int> = _activeSampleRateHz.asStateFlow()
    private val _activeBitDepth = MutableStateFlow(0)
    val activeBitDepth: StateFlow<Int> = _activeBitDepth.asStateFlow()
    private val _activeCodec = MutableStateFlow("")
    val activeCodec: StateFlow<String> = _activeCodec.asStateFlow()
    private val _activeOutputSampleRateHz = MutableStateFlow(0)
    private val _activeDecoderName = MutableStateFlow("")
    private val _activeFormatBitrateBps = MutableStateFlow(0)
    @Volatile
    private var cachedOutputDevice: Pair<String, String>? = null
    private var gaplessEnabled = true
    private var loadJob: Job? = null
    private var prefetchJob: Job? = null
    private var prefetchedOrderIndex: Int = -1
    private var prefetchedTrack: Track? = null
    private var prefetchedStream: StreamInfo? = null
    private var prefetchedCacheKey: String? = null
    private var prefetchedQuality: String? = null
    private var prefetchedAtMs: Long = 0L
    private var currentCacheKey: String? = null
    private var currentRequestedQuality: String? = null
    private var pendingRestoreSeekSec: Double? = null
    private var retriedTrackKey: String? = null
    private var downgradedTrackKey: String? = null
    private var lastKnownPosSec: Double = 0.0
    private var smoothedRhythm = AudioRhythmState.idle
    private var lastRhythmNs = 0L

    val orderedQueue: List<Track>
        get() = _order.value.mapNotNull { _queue.value.getOrNull(it) }

    /**
     * 获取当前播放顺序中相对偏移 [step] 的相邻曲目（供手机端迷你条三联横滑预告）。
     * `RepeatMode.ALL` 下允许首尾环绕，其余模式越界返回 null。
     */
    fun adjacentTrack(step: Int): Track? {
        if (step == 0) return _currentTrack.value
        val ord = _order.value
        val q = _queue.value
        if (ord.isEmpty() || q.isEmpty()) return null
        val target = _currentOrderIndex.value + step
        if (target in ord.indices) return q.getOrNull(ord[target])
        if (_repeatMode.value == RepeatMode.ALL) {
            val wrapped = ((target % ord.size) + ord.size) % ord.size
            return q.getOrNull(ord[wrapped])
        }
        return null
    }

    init {
        scope.launch {
            _isPlaying.collectLatest { playing ->
                if (!playing) return@collectLatest
                while (isActive && playerInitialized) {
                    val pos = exoPlayer.currentPosition / 1000.0
                    _positionSec.value = pos
                    lastKnownPosSec = pos
                    val dur = exoPlayer.duration
                    val durSec = if (dur > 0 && dur != C.TIME_UNSET) {
                        (dur / 1000.0).also { _durationSec.value = it }
                    } else _durationSec.value
                    maybePrefetchNext(pos, durSec)
                    val curTrack = _currentTrack.value
                    if (curTrack != null && curTrack.isEpisode) {
                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEpisodeReportMs >= 5_000L) {
                            lastEpisodeReportMs = nowMs
                            onEpisodeProgressUpdated?.invoke(curTrack.compositeKey, pos, durSec)
                        }
                    }
                    delay(250)
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            _isPlaying.value = playing
            if (playing) {
                _isLoading.value = false
            }
        }

        override fun onPlaybackStateChanged(state: Int) {
            _isLoading.value = (state == Player.STATE_BUFFERING && (!playerInitialized || !exoPlayer.isPlaying))
            if (state == Player.STATE_READY) {
                val dur = exoPlayer.duration
                if (dur > 0 && dur != C.TIME_UNSET) _durationSec.value = dur / 1000.0
                _errorMessage.value = null
                retriedTrackKey = null
            } else if (state == Player.STATE_ENDED) {
                handleTrackEnded()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) return
            val nextTrack = prefetchedTrack ?: return
            val nextOrderIdx = prefetchedOrderIndex
            if (nextOrderIdx !in _order.value.indices || mediaItem?.mediaId != nextTrack.compositeKey) return

            val nextStream = prefetchedStream
            val nextCacheKey = prefetchedCacheKey
            val nextQuality = prefetchedQuality
            prefetchedOrderIndex = -1
            prefetchedTrack = null
            prefetchedStream = null
            prefetchedCacheKey = null
            prefetchedQuality = null
            prefetchedAtMs = 0L

            _currentOrderIndex.value = nextOrderIdx
            _currentTrack.value = nextTrack
            _currentStream.value = nextStream
            currentCacheKey = nextCacheKey
            currentRequestedQuality = nextQuality
            retriedTrackKey = null
            downgradedTrackKey = null
            _positionSec.value = 0.0
            _durationSec.value = nextTrack.durationSeconds
            _errorMessage.value = null
            _lyrics.value = emptyList()
            _lyricsLoaded.value = false
            _activeSampleRateHz.value = 0
            _activeBitDepth.value = 0
            _activeCodec.value = ""
            _activeFormatBitrateBps.value = 0

            // 同格式无缝切歌可能不重新触发 onAudioInputFormatChanged，主动回读当前 Format
            if (playerInitialized) {
                applyObservedAudioFormat(exoPlayer.audioFormat)
            }

            if (exoPlayer.currentMediaItemIndex > 0) {
                runCatching { exoPlayer.removeMediaItem(0) }
            }

            persistSession()
            val source = sourceResolver(nextTrack.source)
            if (source != null) {
                scope.launch {
                    val raw = runCatching { source.lyrics(nextTrack.id) }.getOrNull()
                    if (_currentTrack.value?.compositeKey == nextTrack.compositeKey) {
                        _lyrics.value = LyricsEngine.fromSource(raw)
                        _lyricsLoaded.value = true
                    }
                }
                scope.launch { runCatching { source.played(nextTrack) } }
            } else {
                _lyricsLoaded.value = true
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val cur = _currentTrack.value
            val isNetworkOrSourceError = error.errorCode in setOf(
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED
            )
            // 先清除可能被截断或错误页污染的缓存条目
            currentCacheKey?.let { key ->
                runCatching { simpleCache.removeResource(key) }
            }
            val resumePos = lastKnownPosSec.coerceAtLeast(_positionSec.value).coerceAtLeast(0.0)
            if (cur != null && isNetworkOrSourceError && retriedTrackKey != cur.compositeKey) {
                retriedTrackKey = cur.compositeKey
                removeRequestHeaders(currentCacheKey, _currentStream.value?.url)
                loadTrackAtOrderIndex(
                    _currentOrderIndex.value,
                    autoPlay = true,
                    initialSeek = resumePos,
                    qualityOverride = currentRequestedQuality
                )
                return
            }
            // 若策略 A1：无损请求重试仍失败，自动降级至 high 重试 1 次并提示
            if (cur != null &&
                currentRequestedQuality == AudioQuality.LOSSLESS.rawValue &&
                downgradedTrackKey != cur.compositeKey
            ) {
                downgradedTrackKey = cur.compositeKey
                removeRequestHeaders(currentCacheKey, _currentStream.value?.url)
                onNotice?.invoke(I18n.t("Lossless unavailable, switched to High quality"))
                loadTrackAtOrderIndex(
                    _currentOrderIndex.value,
                    autoPlay = true,
                    initialSeek = resumePos,
                    qualityOverride = AudioQuality.HIGH.rawValue
                )
                return
            }
            _isLoading.value = false
            _isPlaying.value = false
            _errorMessage.value = error.message ?: I18n.t("Couldn't play this song")
        }
    }

    private fun applyObservedAudioFormat(format: Format?) {
        if (format == null) return
        val parsedSpec = AudioFormatInspector.extractAudioSpecFromInitData(
            format.sampleMimeType,
            format.initializationData
        )
        val observedSr = parsedSpec?.sampleRateHz ?: format.sampleRate
        if (observedSr > 0) _activeSampleRateHz.value = observedSr
        val observedBits = parsedSpec?.bitDepth ?: when (format.pcmEncoding) {
            C.ENCODING_PCM_8BIT -> 8
            C.ENCODING_PCM_16BIT -> 16
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
            else -> 0
        }
        if (observedBits > 0) _activeBitDepth.value = observedBits
        if (format.averageBitrate > 0) _activeFormatBitrateBps.value = format.averageBitrate

        val mime = format.sampleMimeType?.lowercase().orEmpty()
        _activeCodec.value = when {
            mime.contains("flac") -> "FLAC"
            mime.contains("alac") -> "ALAC"
            mime.contains("wav") || mime.contains("pcm") || mime.contains("raw") -> "WAV (PCM)"
            mime.contains("mp4a") || mime.contains("aac") -> "AAC"
            mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
            mime.contains("opus") -> "OPUS"
            mime.contains("vorbis") -> "OGG"
            mime.contains("ac3") || mime.contains("eac3") -> "AC-3"
            else -> _currentStream.value?.type?.uppercase().orEmpty()
        }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?
        ) {
            applyObservedAudioFormat(format)
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            if (decoderName.isNotBlank()) _activeDecoderName.value = decoderName
        }

        override fun onAudioTrackInitialized(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig
        ) {
            if (audioTrackConfig.sampleRate > 0) {
                _activeOutputSampleRateHz.value = audioTrackConfig.sampleRate
            }
        }
    }

    fun updateGapless(enabled: Boolean) {
        gaplessEnabled = enabled
        if (!enabled) cancelPrefetch()
    }

    fun invalidatePrefetch() {
        cancelPrefetch()
    }

    private fun cancelPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
        prefetchedOrderIndex = -1
        prefetchedTrack = null
        prefetchedStream = null
        prefetchedCacheKey = null
        prefetchedQuality = null
        prefetchedAtMs = 0L
        runCatching {
            if (playerInitialized && exoPlayer.mediaItemCount > 1) {
                val cur = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
                if (exoPlayer.mediaItemCount > cur + 1) {
                    exoPlayer.removeMediaItems(cur + 1, exoPlayer.mediaItemCount)
                }
            }
        }
    }

    private fun maybePrefetchNext(posSec: Double, durSec: Double) {
        if (!gaplessEnabled || _repeatMode.value == RepeatMode.ONE || durSec <= 2.0) return
        val quality = qualityProvider().rawValue
        // 预取超过 120s 或音质变化时自动失效，避免拿到过期签名 URL
        if (prefetchedOrderIndex >= 0 &&
            (prefetchedQuality != quality || (System.currentTimeMillis() - prefetchedAtMs) > 120_000L)
        ) {
            cancelPrefetch()
        }
        val remaining = durSec - posSec
        val shouldPrefetch = remaining in 0.5..25.0 || (durSec < 30.0 && posSec > durSec * 0.4)
        if (!shouldPrefetch) return

        val ord = _order.value
        if (ord.size <= 1) return
        val curIdx = _currentOrderIndex.value
        val nextIdx = when {
            curIdx + 1 < ord.size -> curIdx + 1
            _repeatMode.value == RepeatMode.ALL -> 0
            else -> return
        }
        if (nextIdx == prefetchedOrderIndex || prefetchJob?.isActive == true) return
        val nextQIdx = ord.getOrNull(nextIdx) ?: return
        val nextTrack = _queue.value.getOrNull(nextQIdx) ?: return
        val source = sourceResolver(nextTrack.source) ?: return

        prefetchJob = scope.launch {
            val stream = runCatching { source.stream(nextTrack.id, quality) }.getOrNull() ?: return@launch
            if (stream.url.isBlank() || AudioFormatInspector.detectUnsupportedAudioFormat(stream.url, stream.type) != null) {
                return@launch
            }
            // 校验预取完成期间队列/当前曲/音质未发生变化
            if (!gaplessEnabled || _currentOrderIndex.value != curIdx || _order.value.getOrNull(nextIdx) != nextQIdx || qualityProvider().rawValue != quality) {
                return@launch
            }
            val nextKey = cacheKey(nextTrack.source ?: "local", nextTrack.id, quality)
            storeRequestHeaders(nextKey, stream.url, stream.headers)
            val nextItem = MediaItem.Builder()
                .setUri(stream.url)
                .setMediaId(nextTrack.compositeKey)
                .setCustomCacheKey(nextKey)
                .apply {
                    if (AudioFormatInspector.isHlsStream(stream.url, stream.type)) {
                        setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                }
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(nextTrack.name)
                        .setArtist(nextTrack.artistNames)
                        .setAlbumTitle(nextTrack.album.name)
                        .apply {
                            nextTrack.album.imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                runCatching { Uri.parse(url) }.getOrNull()?.let { setArtworkUri(it) }
                            }
                        }
                        .build()
                )
                .build()
            if (exoPlayer.mediaItemCount > 1) {
                val curMediaIdx = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
                if (exoPlayer.mediaItemCount > curMediaIdx + 1) {
                    exoPlayer.removeMediaItems(curMediaIdx + 1, exoPlayer.mediaItemCount)
                }
            }
            exoPlayer.addMediaItem(nextItem)
            prefetchedOrderIndex = nextIdx
            prefetchedTrack = nextTrack
            prefetchedStream = stream
            prefetchedCacheKey = nextKey
            prefetchedQuality = quality
            prefetchedAtMs = System.currentTimeMillis()
        }
    }

    fun setStageAnalysisEnabled(enabled: Boolean) {
        spectrumProcessor.analysisEnabled = enabled
    }

    fun playQueue(tracks: List<Track>, start: Int = 0) {
        if (tracks.isEmpty()) return
        _queue.value = tracks
        val safeStart = start.coerceIn(0, tracks.lastIndex)
        _order.value = if (_shuffle.value) buildShuffledOrder(tracks.size, safeStart) else tracks.indices.toList()
        val orderIdx = if (_shuffle.value) 0 else safeStart
        _currentOrderIndex.value = orderIdx
        loadTrackAtOrderIndex(orderIdx, autoPlay = true)
    }

    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        _shuffle.value = true
        val start = tracks.indices.random()
        playQueue(tracks, start)
    }

    fun jumpToOrderIndex(orderIdx: Int) {
        if (orderIdx !in _order.value.indices) return
        _currentOrderIndex.value = orderIdx
        loadTrackAtOrderIndex(orderIdx, autoPlay = true)
    }

    fun playNext(track: Track) {
        cancelPrefetch()
        val list = _queue.value.toMutableList()
        val insertIdx = list.size
        list.add(track)
        _queue.value = list
        val ord = _order.value.toMutableList()
        val pos = (_currentOrderIndex.value + 1).coerceAtMost(ord.size)
        ord.add(pos, insertIdx)
        _order.value = ord
        persistSession()
    }

    fun enqueue(track: Track) {
        val list = _queue.value.toMutableList()
        val insertIdx = list.size
        list.add(track)
        _queue.value = list
        _order.value = _order.value + insertIdx
        persistSession()
    }

    fun removeFromQueue(orderIdx: Int) {
        val ord = _order.value.toMutableList()
        if (orderIdx !in ord.indices || orderIdx == _currentOrderIndex.value) return
        if (orderIdx == prefetchedOrderIndex) cancelPrefetch()
        ord.removeAt(orderIdx)
        if (orderIdx < _currentOrderIndex.value) _currentOrderIndex.value--
        if (orderIdx < prefetchedOrderIndex) prefetchedOrderIndex--
        _order.value = ord
        persistSession()
    }

    /**
     * 在当前播放顺序中将 [fromOrderIndex] 处曲目移动到 [toOrderIndex]，同步修正当前与预取指针。
     */
    fun moveInQueue(fromOrderIndex: Int, toOrderIndex: Int) {
        val ord = _order.value.toMutableList()
        if (fromOrderIndex == toOrderIndex || fromOrderIndex !in ord.indices || toOrderIndex !in ord.indices) return
        val moved = ord.removeAt(fromOrderIndex)
        ord.add(toOrderIndex, moved)
        _order.value = ord
        fun shift(idx: Int): Int = when {
            idx < 0 -> idx
            idx == fromOrderIndex -> toOrderIndex
            fromOrderIndex < idx && toOrderIndex >= idx -> idx - 1
            fromOrderIndex > idx && toOrderIndex <= idx -> idx + 1
            else -> idx
        }
        _currentOrderIndex.value = shift(_currentOrderIndex.value)
        if (prefetchedOrderIndex >= 0) prefetchedOrderIndex = shift(prefetchedOrderIndex)
        persistSession()
    }

    fun clearQueueKeepingCurrent() {
        cancelPrefetch()
        val cur = _currentTrack.value ?: return
        _queue.value = listOf(cur)
        _order.value = listOf(0)
        _currentOrderIndex.value = 0
        persistSession()
    }

    fun togglePlay() {
        val cur = _currentTrack.value
        val pendingSeek = pendingRestoreSeekSec
        if (playerInitialized && exoPlayer.isPlaying) {
            reportEpisodeProgressNow()
            exoPlayer.pause()
        } else if (cur != null && (pendingSeek != null || !playerInitialized || exoPlayer.playbackState == Player.STATE_IDLE)) {
            pendingRestoreSeekSec = null
            loadTrackAtOrderIndex(_currentOrderIndex.value, autoPlay = true, initialSeek = pendingSeek ?: _positionSec.value)
        } else if (playerInitialized) {
            exoPlayer.play()
        }
    }

    fun next() {
        val ord = _order.value
        if (ord.isEmpty()) return
        val nextIdx = _currentOrderIndex.value + 1
        if (nextIdx < ord.size) {
            jumpToOrderIndex(nextIdx)
        } else if (_repeatMode.value == RepeatMode.ALL) {
            jumpToOrderIndex(0)
        }
    }

    fun previous() {
        if (livePlaybackPosition() > 3.0) {
            seek(0.0)
            return
        }
        val ord = _order.value
        if (ord.isEmpty()) return
        val prevIdx = _currentOrderIndex.value - 1
        if (prevIdx >= 0) {
            jumpToOrderIndex(prevIdx)
        } else if (_repeatMode.value == RepeatMode.ALL) {
            jumpToOrderIndex(ord.lastIndex)
        } else {
            seek(0.0)
        }
    }

    fun seek(seconds: Double) {
        val clamped = seconds.coerceAtLeast(0.0)
        if (playerInitialized) {
            exoPlayer.seekTo((clamped * 1000.0).toLong())
        } else {
            pendingRestoreSeekSec = clamped
        }
        _positionSec.value = clamped
        lastKnownPosSec = clamped
    }

    fun toggleShuffle() {
        cancelPrefetch()
        val next = !_shuffle.value
        _shuffle.value = next
        val curQueueIdx = _order.value.getOrNull(_currentOrderIndex.value) ?: 0
        if (next) {
            _order.value = buildShuffledOrder(_queue.value.size, curQueueIdx)
            _currentOrderIndex.value = 0
        } else {
            _order.value = _queue.value.indices.toList()
            _currentOrderIndex.value = curQueueIdx.coerceIn(0, (_queue.value.size - 1).coerceAtLeast(0))
        }
    }

    fun cycleRepeat() {
        cancelPrefetch()
        _repeatMode.value = _repeatMode.value.next
    }

    fun retryCurrentTrack() {
        loadTrackAtOrderIndex(_currentOrderIndex.value, autoPlay = true)
    }

    fun livePlaybackPosition(): Double =
        if (playerInitialized && (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.isPlaying)) {
            (exoPlayer.currentPosition / 1000.0).coerceAtLeast(0.0)
        } else {
            _positionSec.value
        }

    fun sampleAudioRhythm(pos: Double, isPlaying: Boolean): AudioRhythmState {
        val now = System.nanoTime()
        val dt = if (lastRhythmNs > 0) ((now - lastRhythmNs) / 1_000_000_000.0).coerceIn(1.0 / 240.0, 0.12) else 1.0 / 60.0
        lastRhythmNs = now
        val target = if (!isPlaying) {
            AudioRhythmState.idle
        } else {
            spectrumProcessor.latestRhythm ?: StageMath.lyricRhythm(pos, _lyrics.value, true)
        }
        smoothedRhythm = target.smoothed(smoothedRhythm, dt)
        return smoothedRhythm
    }

    private fun handleTrackEnded() {
        reportEpisodeProgressNow(forceComplete = true)
        if (_sleepAfterCurrentTrack.value) {
            _sleepAfterCurrentTrack.value = false
            cancelSleepTimer()
            if (playerInitialized) exoPlayer.pause()
            _isPlaying.value = false
            return
        }
        when (_repeatMode.value) {
            RepeatMode.ONE -> {
                seek(0.0)
                exoPlayer.play()
            }
            RepeatMode.ALL -> {
                val next = (_currentOrderIndex.value + 1) % _order.value.size.coerceAtLeast(1)
                jumpToOrderIndex(next)
            }
            RepeatMode.OFF -> {
                if (_currentOrderIndex.value + 1 < _order.value.size) {
                    jumpToOrderIndex(_currentOrderIndex.value + 1)
                }
            }
        }
    }

    private fun loadTrackAtOrderIndex(
        orderIdx: Int,
        autoPlay: Boolean,
        initialSeek: Double = 0.0,
        qualityOverride: String? = null
    ) {
        val qIdx = _order.value.getOrNull(orderIdx) ?: return
        val track = _queue.value.getOrNull(qIdx) ?: return
        reportEpisodeProgressNow()
        val effectiveInitialSeek = if (initialSeek > 0.0) initialSeek
        else if (track.isEpisode) episodePositionProvider?.invoke(track.compositeKey)?.takeIf { it > 1.0 } ?: 0.0
        else 0.0
        cancelPrefetch()
        loadJob?.cancel()
        pendingRestoreSeekSec = null
        if (qualityOverride == null) {
            retriedTrackKey = null
            downgradedTrackKey = null
        }
        _currentTrack.value = track
        _currentStream.value = null
        _errorMessage.value = null
        _isLoading.value = true
        _lyrics.value = emptyList()
        _lyricsLoaded.value = false
        _durationSec.value = track.durationSeconds
        _positionSec.value = effectiveInitialSeek
        lastKnownPosSec = effectiveInitialSeek
        _activeSampleRateHz.value = 0
        _activeBitDepth.value = 0
        _activeCodec.value = ""
        _activeFormatBitrateBps.value = 0

        loadJob = scope.launch {
            val offlineFile = offlineFileResolver?.invoke(track)?.takeIf { it.isFile && it.length() > 0L }
            val source = sourceResolver(track.source)
            if (source == null && offlineFile == null) {
                _isLoading.value = false
                _lyricsLoaded.value = true
                _errorMessage.value = I18n.t("This song isn't available")
                return@launch
            }
            // 并行拉取歌词（优先读取本地离线歌词）
            launch {
                val offlineRaw = offlineLyricsResolver?.invoke(track)
                var parsed = LyricsEngine.fromSource(offlineRaw)
                if (parsed.isEmpty() && source != null && !track.isEpisode) {
                    val raw = runCatching { source.lyrics(track.id) }.getOrNull()
                    parsed = LyricsEngine.fromSource(raw)
                }
                if (_currentTrack.value?.compositeKey == track.compositeKey) {
                    _lyrics.value = parsed
                    _lyricsLoaded.value = true
                }
            }
            if (offlineFile != null) {
                val ext = offlineFile.extension.lowercase()
                val isLossless = ext in setOf("flac", "wav", "aiff", "aif", "alac")
                val offlineStream = StreamInfo(
                    url = offlineFile.toURI().toString(),
                    type = ext,
                    quality = if (isLossless) AudioQuality.LOSSLESS.rawValue else AudioQuality.HIGH.rawValue,
                    size = offlineFile.length()
                )
                val key = cacheKey(track.source ?: "local", track.id, "offline")
                currentCacheKey = key
                currentRequestedQuality = offlineStream.quality
                _currentStream.value = offlineStream

                val item = MediaItem.Builder()
                    .setUri(offlineStream.url)
                    .setMediaId(track.compositeKey)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.name)
                            .setArtist(track.artistNames)
                            .setAlbumTitle(track.album.name)
                            .apply {
                                track.album.imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                    runCatching { Uri.parse(url) }.getOrNull()?.let { setArtworkUri(it) }
                                }
                            }
                            .build()
                    )
                    .build()

                exoPlayer.setMediaItem(item, (effectiveInitialSeek * 1000.0).toLong())
                exoPlayer.prepare()
                exoPlayer.playWhenReady = autoPlay
                persistSession()
                return@launch
            }
            val activeSource = source ?: return@launch
            try {
                var requestedQuality = qualityOverride ?: qualityProvider().rawValue
                var stream = try {
                    activeSource.stream(track.id, requestedQuality)
                } catch (e: Exception) {
                    // 策略 A1：无损取流失败时自动降级请求 high 重试 1 次
                    if (requestedQuality == AudioQuality.LOSSLESS.rawValue && downgradedTrackKey != track.compositeKey) {
                        downgradedTrackKey = track.compositeKey
                        requestedQuality = AudioQuality.HIGH.rawValue
                        onNotice?.invoke(I18n.t("Lossless unavailable, switched to High quality"))
                        activeSource.stream(track.id, requestedQuality)
                    } else {
                        throw e
                    }
                }
                if (_currentTrack.value?.compositeKey != track.compositeKey) return@launch

                // 检测加密或不支持的格式，若为 lossless 且尚未降级则自动回退 high
                var unsupported = AudioFormatInspector.detectUnsupportedAudioFormat(stream.url, stream.type)
                if (unsupported != null &&
                    requestedQuality == AudioQuality.LOSSLESS.rawValue &&
                    downgradedTrackKey != track.compositeKey
                ) {
                    downgradedTrackKey = track.compositeKey
                    requestedQuality = AudioQuality.HIGH.rawValue
                    onNotice?.invoke(I18n.t("Lossless unavailable, switched to High quality"))
                    stream = activeSource.stream(track.id, requestedQuality)
                    if (_currentTrack.value?.compositeKey != track.compositeKey) return@launch
                    unsupported = AudioFormatInspector.detectUnsupportedAudioFormat(stream.url, stream.type)
                }
                if (stream.url.isBlank()) {
                    throw IllegalStateException(I18n.t("This song isn't available"))
                }
                if (unsupported != null) {
                    val msg = if (unsupported == "Encrypted Audio") {
                        I18n.t("Unsupported encrypted audio format")
                    } else {
                        "暂不支持播放 $unsupported 格式"
                    }
                    throw IllegalStateException(msg)
                }

                val key = cacheKey(track.source ?: "local", track.id, requestedQuality)
                currentCacheKey = key
                currentRequestedQuality = requestedQuality
                _currentStream.value = stream
                storeRequestHeaders(key, stream.url, stream.headers)

                val item = MediaItem.Builder()
                    .setUri(stream.url)
                    .setMediaId(track.compositeKey)
                    .setCustomCacheKey(key)
                    .apply {
                        if (AudioFormatInspector.isHlsStream(stream.url, stream.type)) {
                            setMimeType(MimeTypes.APPLICATION_M3U8)
                        }
                    }
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.name)
                            .setArtist(track.artistNames)
                            .setAlbumTitle(track.album.name)
                            .apply {
                                track.album.imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                    runCatching { Uri.parse(url) }.getOrNull()?.let { setArtworkUri(it) }
                                }
                            }
                            .build()
                    )
                    .build()

                exoPlayer.setMediaItem(item, (effectiveInitialSeek * 1000.0).toLong())
                exoPlayer.prepare()
                exoPlayer.playWhenReady = autoPlay
                persistSession()
                launch { runCatching { activeSource.played(track) } }
            } catch (e: Exception) {
                _isLoading.value = false
                _isPlaying.value = false
                _errorMessage.value = e.message ?: I18n.t("Couldn't play this song")
            }
        }
    }

    fun currentAudioSignalPath(sourceName: String, refreshOutput: Boolean = false): AudioSignalPathInfo {
        val st = _currentStream.value
        val codec = _activeCodec.value.ifEmpty { st?.type?.uppercase().orEmpty() }
        val lossless = isLosslessFormat(codec, st)
        val hiRes = lossless && _activeSampleRateHz.value > 48_000
        val tier = when {
            hiRes -> I18n.t("Hi-Res Lossless")
            lossless -> I18n.t("Lossless")
            st?.quality?.equals("standard", true) == true -> I18n.t("Standard")
            else -> I18n.t("High")
        }
        val (outName, outType) = queryOutputDevice(refreshOutput)
        val isWirelessBt = (outType == "Bluetooth")
        val durSec = _durationSec.value
        val estKbps = st?.bitRate?.let { raw -> if (raw > 10_000) raw / 1000 else raw }?.takeIf { it > 0 }
            ?: (_activeFormatBitrateBps.value / 1000).takeIf { it > 0 }
            ?: if (st?.size != null && st.size > 0L && durSec > 1.0) {
                ((st.size * 8.0) / durSec / 1000.0).toInt().takeIf { it in 16..20_000 } ?: 0
            } else 0
        val curTrack = _currentTrack.value
        val isOfflineLocal = st?.url?.startsWith("file:") == true && curTrack != null && offlineFileResolver?.invoke(curTrack) != null
        return AudioSignalPathInfo(
            sourceName = sourceName,
            deliveryMode = when {
                isOfflineLocal -> I18n.t("Offline Downloaded")
                st?.url?.startsWith("file:") == true -> "Local"
                else -> "HTTP Range + Cache"
            },
            codecFormat = codec.ifEmpty { "Audio" },
            qualityTier = tier,
            isLossless = lossless,
            sampleRateHz = _activeSampleRateHz.value,
            bitDepth = _activeBitDepth.value,
            transitionMode = if (gaplessEnabled) I18n.t("Gapless Playback") else I18n.t("Off"),
            outputDeviceName = outName,
            outputPortType = outType,
            outputSampleRateHz = _activeOutputSampleRateHz.value,
            isWirelessCompressedOutput = isWirelessBt,
            decoderName = _activeDecoderName.value,
            estimatedBitrateKbps = estKbps
        )
    }

    private fun queryOutputDevice(forceRefresh: Boolean = false): Pair<String, String> {
        if (!forceRefresh) {
            cachedOutputDevice?.let { return it }
        }
        val result = try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val candidates = devices.map {
                AudioOutputCandidate(
                    type = it.type,
                    productName = it.productName?.toString().orEmpty()
                )
            }
            @Suppress("DEPRECATION")
            val btActive = runCatching { am.isBluetoothA2dpOn }.getOrDefault(false)
            selectPreferredOutputDevice(candidates, isBluetoothA2dpActive = btActive)
        } catch (_: Throwable) {
            (Build.MODEL?.takeIf { it.isNotBlank() } ?: "Built-in Speaker") to "Speaker"
        }
        cachedOutputDevice = result
        return result
    }

    private fun isLosslessFormat(codecOrMime: String?, stream: StreamInfo?): Boolean =
        detectLosslessAudioFormat(codecOrMime, stream?.type, stream?.quality)

    fun usedCacheBytes(): Long = try {
        cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    } catch (_: Exception) { 0L }

    fun clearCache() {
        runCatching {
            simpleCache.keys.toList().forEach { simpleCache.removeResource(it) }
        }
    }

    fun exportSession(): SavedPlaybackSession? {
        val q = _queue.value
        if (q.isEmpty()) return null
        return SavedPlaybackSession(
            queue = q,
            currentIndex = _order.value.getOrNull(_currentOrderIndex.value) ?: 0,
            positionSeconds = livePlaybackPosition(),
            shuffle = _shuffle.value,
            order = _order.value,
            repeatMode = _repeatMode.value
        )
    }

    fun restoreSession(session: SavedPlaybackSession, fetchLyricsImmediately: Boolean = true) {
        if (session.queue.isEmpty()) return
        _queue.value = session.queue
        _shuffle.value = session.shuffle
        _repeatMode.value = session.repeatMode
        _order.value = session.order?.takeIf { it.size == session.queue.size } ?: session.queue.indices.toList()
        val orderIdx = _order.value.indexOf(session.currentIndex).coerceAtLeast(0)
        _currentOrderIndex.value = orderIdx
        val qIdx = _order.value.getOrNull(orderIdx) ?: return
        val track = _queue.value.getOrNull(qIdx) ?: return
        // 延迟加载：冷启动只恢复元数据，避免与首页请求抢占 QuickJS 单线程
        _currentTrack.value = track
        _currentStream.value = null
        _errorMessage.value = null
        _isLoading.value = false
        _isPlaying.value = false
        _durationSec.value = track.durationSeconds
        val safePos = session.positionSeconds.coerceAtLeast(0.0)
        _positionSec.value = safePos
        lastKnownPosSec = safePos
        pendingRestoreSeekSec = safePos
        _lyrics.value = emptyList()
        _lyricsLoaded.value = false
        if (fetchLyricsImmediately) {
            refreshCurrentTrackLyricsIfNeeded()
        }
    }

    fun refreshCurrentTrackLyricsIfNeeded() {
        val track = _currentTrack.value ?: return
        if (_lyricsLoaded.value) return
        val source = sourceResolver(track.source)
        if (source == null) {
            _lyricsLoaded.value = true
            return
        }
        scope.launch {
            val raw = runCatching { source.lyrics(track.id) }.getOrNull()
            if (_currentTrack.value?.compositeKey == track.compositeKey) {
                _lyrics.value = LyricsEngine.fromSource(raw)
                _lyricsLoaded.value = true
            }
        }
    }

    private fun persistSession() {
        val snap = exportSession() ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                sessionFile.parentFile?.mkdirs()
                sessionFile.writeText(json.encodeToString(snap), Charsets.UTF_8)
            }
        }
    }

    private fun buildShuffledOrder(size: Int, start: Int): List<Int> {
        val rest = (0 until size).filter { it != start }.shuffled()
        return listOf(start) + rest
    }

    private fun cacheKey(sourceId: String, trackId: String, quality: String): String {
        val raw = "$sourceId|$trackId|$quality"
        return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    private val _sleepTimerRemainingSec = MutableStateFlow<Int?>(null)
    val sleepTimerRemainingSec: StateFlow<Int?> = _sleepTimerRemainingSec.asStateFlow()

    private val _sleepAfterCurrentTrack = MutableStateFlow(false)
    val sleepAfterCurrentTrack: StateFlow<Boolean> = _sleepAfterCurrentTrack.asStateFlow()

    private var sleepTimerJob: Job? = null

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        _sleepAfterCurrentTrack.value = false
        if (minutes <= 0) {
            _sleepTimerRemainingSec.value = null
            return
        }
        var remaining = minutes * 60
        _sleepTimerRemainingSec.value = remaining
        sleepTimerJob = scope.launch {
            while (remaining > 0 && isActive) {
                delay(1_000L)
                remaining -= 1
                _sleepTimerRemainingSec.value = remaining
            }
            if (isActive && remaining <= 0) {
                _sleepTimerRemainingSec.value = null
                if (playerInitialized) exoPlayer.pause()
                _isPlaying.value = false
            }
        }
    }

    fun setSleepAfterCurrentTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerRemainingSec.value = null
        _sleepAfterCurrentTrack.value = true
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerRemainingSec.value = null
        _sleepAfterCurrentTrack.value = false
    }

    fun release() {
        cancelSleepTimer()
        cancelPrefetch()
        loadJob?.cancel()
        scope.cancel()
        if (playerInitialized) {
            runCatching { exoPlayer.release() }
            runCatching { simpleCache.release() }
        }
    }
}

data class AudioOutputCandidate(val type: Int, val productName: String)

/**
 * 判定实际音频流是否为真无损：若探测到的编码或容器明确为 MP3/AAC/OGG/Opus 等有损格式，
 * 即使请求档位标注为 lossless 也一律按有损展示，杜绝「无损 · MP3」误标。
 */
fun detectLosslessAudioFormat(
    codecOrMime: String?,
    streamType: String?,
    streamQuality: String?
): Boolean = AudioFormatInspector.detectLosslessAudioFormat(codecOrMime, streamType, streamQuality)

/**
 * 按真实听音优先级选择音频输出设备（避免常驻 HDMI 抢占活跃蓝牙音箱 / USB DAC 识别）。
 */
fun selectPreferredOutputDevice(
    candidates: List<AudioOutputCandidate>,
    isBluetoothA2dpActive: Boolean
): Pair<String, String> {
    if (candidates.isEmpty()) {
        val fallback = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Built-in Speaker"
        return fallback to "Speaker"
    }
    val btTypes = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* TYPE_BLE_HEADSET */, 27 /* TYPE_BLE_SPEAKER */)
    val usbTypes = setOf(AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE)
    val wiredTypes = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET)
    val hdmiTypes = setOf(29 /* TYPE_HDMI_EARC */, AudioDeviceInfo.TYPE_HDMI_ARC, AudioDeviceInfo.TYPE_HDMI)

    val bt = candidates.firstOrNull { it.type in btTypes }
    val chosen = when {
        bt != null && isBluetoothA2dpActive -> bt
        bt != null -> bt
        else -> candidates.firstOrNull { it.type in usbTypes }
            ?: candidates.firstOrNull { it.type in wiredTypes }
            ?: candidates.firstOrNull { it.type == 29 }
            ?: candidates.firstOrNull { it.type == AudioDeviceInfo.TYPE_HDMI_ARC }
            ?: candidates.firstOrNull { it.type in hdmiTypes }
            ?: candidates.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?: candidates.first()
    }
    val label = when (chosen.type) {
        in btTypes -> "Bluetooth"
        in usbTypes -> "USB Audio"
        in wiredTypes -> "Headphones"
        in hdmiTypes -> "HDMI"
        else -> "Speaker"
    }
    val name = chosen.productName.trim().ifEmpty { Build.MODEL?.takeIf { it.isNotBlank() } ?: "Built-in Speaker" }
    return name to label
}
