package com.mojieniko.mygomusic.tv.core.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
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
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.mojieniko.mygomusic.tv.core.lyrics.AudioRhythmState
import com.mojieniko.mygomusic.tv.core.lyrics.LyricLine
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.lyrics.StageMath
import com.mojieniko.mygomusic.tv.core.model.AudioQuality
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.MusicSource
import com.mojieniko.mygomusic.tv.core.model.RepeatMode
import com.mojieniko.mygomusic.tv.core.model.SavedPlaybackSession
import com.mojieniko.mygomusic.tv.core.model.StreamInfo
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val qualityProvider: () -> AudioQuality
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }
    private val spectrumProcessor = AudioSpectrumProcessor()
    private val headersByUrl = ConcurrentHashMap<String, Map<String, String>>()

    private val cacheDir = File(context.cacheDir, "mygo_audio_cache").apply { mkdirs() }
    val simpleCache: SimpleCache by lazy {
        SimpleCache(
            cacheDir,
            LeastRecentlyUsedCacheEvictor(2048L * 1024L * 1024L),
            StandaloneDatabaseProvider(context)
        )
    }

    val exoPlayer: ExoPlayer by lazy {
        val okHttpFactory = OkHttpDataSource.Factory(DualOkHttpFactory.externalFollowRedirectClient)
        val resolvingFactory = ResolvingDataSource.Factory(okHttpFactory) { dataSpec ->
            val extra = headersByUrl[dataSpec.uri.toString()]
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
                .setEnableFloatOutput(enableFloatOutput)
                .setAudioProcessors(arrayOf(spectrumProcessor))
                .build()
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory))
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
    @Volatile
    private var cachedOutputDevice: Pair<String, String>? = null
    private var gaplessEnabled = true
    private var loadJob: Job? = null
    private var prefetchJob: Job? = null
    private var prefetchedOrderIndex: Int = -1
    private var prefetchedTrack: Track? = null
    private var prefetchedStream: StreamInfo? = null
    private var smoothedRhythm = AudioRhythmState.idle
    private var lastRhythmNs = 0L

    val orderedQueue: List<Track>
        get() = _order.value.mapNotNull { _queue.value.getOrNull(it) }

    init {
        scope.launch {
            while (true) {
                // 延迟后再读取 exoPlayer，确保所有监听器属性初始化完成且不阻塞冷启动
                delay(250)
                val state = exoPlayer.playbackState
                val playing = exoPlayer.isPlaying
                if (_isPlaying.value != playing) {
                    _isPlaying.value = playing
                }
                if (playing || state == Player.STATE_READY || state == Player.STATE_ENDED || state == Player.STATE_IDLE) {
                    if (_isLoading.value) _isLoading.value = false
                }
                if (playing) {
                    val pos = exoPlayer.currentPosition / 1000.0
                    _positionSec.value = pos
                    val dur = exoPlayer.duration
                    val durSec = if (dur > 0 && dur != C.TIME_UNSET) {
                        (dur / 1000.0).also { _durationSec.value = it }
                    } else _durationSec.value
                    maybePrefetchNext(pos, durSec)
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
            _isLoading.value = (state == Player.STATE_BUFFERING && !exoPlayer.isPlaying)
            if (state == Player.STATE_READY) {
                val dur = exoPlayer.duration
                if (dur > 0 && dur != C.TIME_UNSET) _durationSec.value = dur / 1000.0
                _errorMessage.value = null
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
            prefetchedOrderIndex = -1
            prefetchedTrack = null
            prefetchedStream = null

            _currentOrderIndex.value = nextOrderIdx
            _currentTrack.value = nextTrack
            _currentStream.value = nextStream
            _positionSec.value = 0.0
            _durationSec.value = nextTrack.durationSeconds
            _errorMessage.value = null
            _lyrics.value = emptyList()
            _lyricsLoaded.value = false
            _activeSampleRateHz.value = 0
            _activeBitDepth.value = 0
            _activeCodec.value = ""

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
            _isLoading.value = false
            _isPlaying.value = false
            _errorMessage.value = error.message ?: I18n.t("Couldn't play this song")
        }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?
        ) {
            if (format.sampleRate > 0) _activeSampleRateHz.value = format.sampleRate
            _activeBitDepth.value = when (format.pcmEncoding) {
                C.ENCODING_PCM_8BIT -> 8
                C.ENCODING_PCM_16BIT -> 16
                C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
                C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
                else -> if (isLosslessFormat(format.sampleMimeType, _currentStream.value)) 16 else 0
            }
            val mime = format.sampleMimeType?.lowercase().orEmpty()
            _activeCodec.value = when {
                mime.contains("flac") -> "FLAC"
                mime.contains("alac") -> "ALAC"
                mime.contains("wav") || mime.contains("pcm") -> "WAV (PCM)"
                mime.contains("mp4a") || mime.contains("aac") -> "AAC / M4A"
                mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
                mime.contains("opus") -> "OPUS"
                mime.contains("vorbis") -> "OGG"
                else -> _currentStream.value?.type?.uppercase().orEmpty()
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
        runCatching {
            if (exoPlayer.mediaItemCount > 1) {
                val cur = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
                if (exoPlayer.mediaItemCount > cur + 1) {
                    exoPlayer.removeMediaItems(cur + 1, exoPlayer.mediaItemCount)
                }
            }
        }
    }

    private fun maybePrefetchNext(posSec: Double, durSec: Double) {
        if (!gaplessEnabled || _repeatMode.value == RepeatMode.ONE || durSec <= 2.0) return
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
        val quality = qualityProvider().rawValue

        prefetchJob = scope.launch {
            val stream = runCatching { source.stream(nextTrack.id, quality) }.getOrNull() ?: return@launch
            // 校验预取完成期间队列/当前曲未发生变化
            if (!gaplessEnabled || _currentOrderIndex.value != curIdx || _order.value.getOrNull(nextIdx) != nextQIdx) {
                return@launch
            }
            stream.headers?.takeIf { it.isNotEmpty() }?.let { headersByUrl[stream.url] = it }
            val nextItem = MediaItem.Builder()
                .setUri(stream.url)
                .setMediaId(nextTrack.compositeKey)
                .setCustomCacheKey(cacheKey(nextTrack.source ?: "local", nextTrack.id, quality))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(nextTrack.name)
                        .setArtist(nextTrack.artistNames)
                        .setAlbumTitle(nextTrack.album.name)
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

    fun clearQueueKeepingCurrent() {
        cancelPrefetch()
        val cur = _currentTrack.value ?: return
        _queue.value = listOf(cur)
        _order.value = listOf(0)
        _currentOrderIndex.value = 0
        persistSession()
    }

    fun togglePlay() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else if (exoPlayer.playbackState == Player.STATE_IDLE && _currentTrack.value != null) {
            loadTrackAtOrderIndex(_currentOrderIndex.value, autoPlay = true, initialSeek = _positionSec.value)
        } else {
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
        if (exoPlayer.currentPosition > 3_000) {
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
        exoPlayer.seekTo((clamped * 1000.0).toLong())
        _positionSec.value = clamped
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
        if (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.isPlaying) {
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

    private fun loadTrackAtOrderIndex(orderIdx: Int, autoPlay: Boolean, initialSeek: Double = 0.0) {
        val qIdx = _order.value.getOrNull(orderIdx) ?: return
        val track = _queue.value.getOrNull(qIdx) ?: return
        cancelPrefetch()
        loadJob?.cancel()
        _currentTrack.value = track
        _currentStream.value = null
        _errorMessage.value = null
        _isLoading.value = true
        _lyrics.value = emptyList()
        _lyricsLoaded.value = false
        _durationSec.value = track.durationSeconds
        _positionSec.value = initialSeek
        _activeSampleRateHz.value = 0
        _activeBitDepth.value = 0
        _activeCodec.value = ""

        loadJob = scope.launch {
            val source = sourceResolver(track.source)
            if (source == null) {
                _isLoading.value = false
                _lyricsLoaded.value = true
                _errorMessage.value = I18n.t("This song isn't available")
                return@launch
            }
            // 并行拉取歌词
            launch {
                val raw = runCatching { source.lyrics(track.id) }.getOrNull()
                if (_currentTrack.value?.compositeKey == track.compositeKey) {
                    _lyrics.value = LyricsEngine.fromSource(raw)
                    _lyricsLoaded.value = true
                }
            }
            try {
                val q = qualityProvider().rawValue
                val stream = source.stream(track.id, q)
                if (_currentTrack.value?.compositeKey != track.compositeKey) return@launch
                _currentStream.value = stream
                stream.headers?.takeIf { it.isNotEmpty() }?.let { headersByUrl[stream.url] = it }

                val item = MediaItem.Builder()
                    .setUri(stream.url)
                    .setMediaId(track.compositeKey)
                    .setCustomCacheKey(cacheKey(track.source ?: "local", track.id, q))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.name)
                            .setArtist(track.artistNames)
                            .setAlbumTitle(track.album.name)
                            .build()
                    )
                    .build()

                exoPlayer.setMediaItem(item, (initialSeek * 1000.0).toLong())
                exoPlayer.prepare()
                exoPlayer.playWhenReady = autoPlay
                persistSession()
                launch { runCatching { source.played(track) } }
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
        val hiRes = lossless && (_activeSampleRateHz.value > 48_000 || _activeBitDepth.value >= 24)
        val tier = when {
            hiRes -> I18n.t("Hi-Res Lossless")
            lossless -> I18n.t("Lossless")
            st?.quality?.equals("standard", true) == true -> I18n.t("Standard")
            else -> I18n.t("High")
        }
        val (outName, outType) = queryOutputDevice(refreshOutput)
        return AudioSignalPathInfo(
            sourceName = sourceName,
            deliveryMode = if (st?.url?.startsWith("file:") == true) "Local" else "HTTP Range + Cache",
            codecFormat = codec.ifEmpty { "Audio" },
            qualityTier = tier,
            isLossless = lossless,
            sampleRateHz = _activeSampleRateHz.value,
            bitDepth = _activeBitDepth.value,
            transitionMode = if (gaplessEnabled) I18n.t("Gapless Playback") else I18n.t("Off"),
            outputDeviceName = outName,
            outputPortType = outType
        )
    }

    private fun queryOutputDevice(forceRefresh: Boolean = false): Pair<String, String> {
        if (!forceRefresh) {
            cachedOutputDevice?.let { return it }
        }
        val result = try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val preferred = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_HDMI ||
                    it.type == AudioDeviceInfo.TYPE_HDMI_ARC ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_USB_DEVICE
            } ?: devices.firstOrNull()
            val label = when (preferred?.type) {
                AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI"
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
                AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio"
                else -> "Speaker"
            }
            val name = preferred?.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Android TV Output"
            name to label
        } catch (_: Throwable) {
            "Android TV Output" to "HDMI"
        }
        cachedOutputDevice = result
        return result
    }

    private fun isLosslessFormat(codecOrMime: String?, stream: StreamInfo?): Boolean {
        val c = codecOrMime.orEmpty().uppercase()
        val t = stream?.type.orEmpty().uppercase()
        val q = stream?.quality.orEmpty().lowercase()
        return q == "lossless" || c.contains("FLAC") || c.contains("ALAC") || c.contains("WAV") ||
            c.contains("PCM") || t.contains("FLAC") || t.contains("WAV") || t.contains("LOSSLESS")
    }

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

    fun restoreSession(session: SavedPlaybackSession) {
        if (session.queue.isEmpty()) return
        _queue.value = session.queue
        _shuffle.value = session.shuffle
        _repeatMode.value = session.repeatMode
        _order.value = session.order?.takeIf { it.size == session.queue.size } ?: session.queue.indices.toList()
        val orderIdx = _order.value.indexOf(session.currentIndex).coerceAtLeast(0)
        _currentOrderIndex.value = orderIdx
        loadTrackAtOrderIndex(orderIdx, autoPlay = false, initialSeek = session.positionSeconds)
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

    fun release() {
        cancelPrefetch()
        loadJob?.cancel()
        runCatching { exoPlayer.release() }
        runCatching { simpleCache.release() }
    }
}
