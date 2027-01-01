package com.mojieniko.mygomusic.mobile.ui.nowplaying

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.BlurMaskFilter
import android.graphics.Typeface
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.mojieniko.mygomusic.core.R as CoreR
import com.mojieniko.mygomusic.mobile.ui.components.MobileArtworkImage
import com.mojieniko.mygomusic.mobile.ui.components.MobileCapsuleSlider
import com.mojieniko.mygomusic.mobile.ui.components.MobileNowPlayingAudioBadge
import com.mojieniko.mygomusic.mobile.ui.components.MobileTrackRow
import com.mojieniko.mygomusic.mobile.ui.components.formatDuration
import com.mojieniko.mygomusic.mobile.ui.detail.MobileDetailRoute
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.mobile.ui.theme.MobileDesign
import com.mojieniko.mygomusic.mobile.ui.theme.mobilePalette
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.local.LocalMusicSource
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropFogMath
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropRGBColor
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.RepeatMode
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class NowPlayingMode(val labelKey: String) {
    COVER("Cover"),
    LYRICS("Lyrics"),
    STAGE("Stage"),
    QUEUE("Up Next"),
    WALL("Wall"),
    COMMENTS("Comments")
}

/**
 * 手机端全屏播放页（1:1 复刻 ios26-player.jpg / ios26-lyrics.jpg / ios26-stage.jpg）：
 * - BackdropFogMath 双色柔光漫射背景 + 28% 模糊封面；
 * - 封面态：仅顶部抓手条 + 86% 超大封面 + 歌名/可点歌手/♡/••• + 居中 〰 音质徽章 + 无底大三键 + Tri-Bar；
 * - 非封面态：顶部 ⌄ | 封面 [歌词] 律动 待播清单 选歌 [评论] | 流光∨ | ••• + 5 键玻璃圆底播控 + 右下投屏图标。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MobileNowPlayingSheet(
    appState: AppState,
    initialMode: NowPlayingMode = NowPlayingMode.COVER,
    onOpenDetail: (MobileDetailRoute) -> Unit = {},
    onOpenTVSync: () -> Unit = {},
    onKeepScreenOnChanged: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    val settings by appState.settings.collectAsState()
    val playerPalette = remember(settings.accentPreset) {
        mobilePalette(isDark = true, accentPreset = settings.accentPreset)
    }
    CompositionLocalProvider(LocalMobileColors provides playerPalette) {
        val colors = LocalMobileColors.current
        val context = LocalContext.current
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()
        val player = appState.player

        val track by player.currentTrack.collectAsState()
        val isPlaying by player.isPlaying.collectAsState()
        val isLoading by player.isLoading.collectAsState()
        val positionSec by player.positionSec.collectAsState()
        val durationSec by player.durationSec.collectAsState()
        val shuffle by player.shuffle.collectAsState()
        val repeatMode by player.repeatMode.collectAsState()
        val sleepSec by player.sleepTimerRemainingSec.collectAsState()
        val sleepAfterTrack by player.sleepAfterCurrentTrack.collectAsState()
        val lyrics by player.lyrics.collectAsState()
        val lyricsLoaded by player.lyricsLoaded.collectAsState()
        val comments by appState.comments.collectAsState()
        val commentTotal by appState.commentTotal.collectAsState()
        val commentsHasMore by appState.commentsHasMore.collectAsState()
        val isLoadingComments by appState.isLoadingComments.collectAsState()
        val activeSampleRateHz by player.activeSampleRateHz.collectAsState()
        val activeBitDepth by player.activeBitDepth.collectAsState()
        val activeCodec by player.activeCodec.collectAsState()
        val currentStream by player.currentStream.collectAsState()
        val playbackError by player.errorMessage.collectAsState()
        val likedMap by appState.likedMap.collectAsState()
        val downloadedKeys by appState.downloadedTrackKeys.collectAsState()
        val downloadingKeys by appState.downloadingTrackKeys.collectAsState()
        val rgbVersion by ArtworkLoader.rgbVersion.collectAsState()

        var mode by remember(initialMode) { mutableStateOf(initialMode) }
        var showSignalPath by remember { mutableStateOf(false) }
        var showOutputPicker by remember { mutableStateOf(false) }
        var isSeeking by remember { mutableStateOf(false) }
        var seekFraction by remember { mutableFloatStateOf(0f) }

        var rawDragY by remember { mutableFloatStateOf(0f) }
        val dismissThresholdPx = with(density) { 140.dp.toPx() }
        val animatedDragY by animateFloatAsState(
            targetValue = rawDragY,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
            label = "npDragY"
        )
        val coverScale by animateFloatAsState(
            targetValue = if (isPlaying) 1.0f else 0.78f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 320f),
            label = "coverScale"
        )
        val coverDragX = remember { Animatable(0f) }

        val audioManager = remember(context) {
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }
        val maxVolume = remember(audioManager) {
            (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
        }
        var volumeFraction by remember(audioManager) {
            val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
            mutableFloatStateOf(current.toFloat() / maxVolume.toFloat())
        }
        var preMuteVolume by remember { mutableFloatStateOf(0.5f) }
        var lastUserVolumeWriteMs by remember { mutableLongStateOf(0L) }
        var lastWrittenVolumeInt by remember { mutableStateOf<Int?>(null) }

        val lifecycleOwner = LocalLifecycleOwner.current
        // 物理音量键 / 系统路由变化 / 回到前台 双向实时同步
        DisposableEffect(context, audioManager, lifecycleOwner, maxVolume) {
            fun syncFromSystem(force: Boolean = false) {
                if (audioManager == null) return
                if (!force && SystemClock.uptimeMillis() - lastUserVolumeWriteMs < 280L) return
                val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                lastWrittenVolumeInt = cur
                volumeFraction = (cur.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
            }
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = syncFromSystem()
            }
            runCatching {
                context.contentResolver.registerContentObserver(
                    Settings.System.CONTENT_URI,
                    true,
                    observer
                )
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    when (intent?.action) {
                        "android.media.VOLUME_CHANGED_ACTION" -> {
                            val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                            if (streamType == -1 || streamType == AudioManager.STREAM_MUSIC) {
                                syncFromSystem()
                            }
                        }
                        AudioManager.ACTION_AUDIO_BECOMING_NOISY -> syncFromSystem(force = true)
                    }
                }
            }
            val filter = IntentFilter().apply {
                addAction("android.media.VOLUME_CHANGED_ACTION")
                addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            }
            runCatching {
                ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            }
            val lcObserver = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) syncFromSystem(force = true)
            }
            lifecycleOwner.lifecycle.addObserver(lcObserver)
            syncFromSystem(force = true)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(lcObserver)
                runCatching { context.contentResolver.unregisterContentObserver(observer) }
                runCatching { context.unregisterReceiver(receiver) }
            }
        }

        // 歌词态 / 律动态播放时开启屏幕常亮，暂停或离开立即释放
        LaunchedEffect(mode, isPlaying) {
            onKeepScreenOnChanged(isPlaying && (mode == NowPlayingMode.LYRICS || mode == NowPlayingMode.STAGE))
        }
        DisposableEffect(Unit) {
            onDispose { onKeepScreenOnChanged(false) }
        }

        val currentTrack = track
        if (currentTrack == null) {
            LaunchedEffect(Unit) { onDismiss() }
            return@CompositionLocalProvider
        }

        val isCoverMode = mode == NowPlayingMode.COVER
        val timerActive = sleepAfterTrack || (sleepSec ?: 0) > 0

        val sourceForTrack = remember(currentTrack.source) {
            appState.sourceForId(currentTrack.source ?: appState.activeSourceId.value)
        }
        val canComment = remember(sourceForTrack) {
            sourceForTrack?.can("comments") == true
        }
        val availableModes = remember(currentTrack.isEpisode, canComment) {
            buildList {
                if (currentTrack.isEpisode) {
                    add(NowPlayingMode.COVER)
                    add(NowPlayingMode.QUEUE)
                } else {
                    add(NowPlayingMode.COVER)
                    add(NowPlayingMode.LYRICS)
                    add(NowPlayingMode.STAGE)
                    add(NowPlayingMode.QUEUE)
                    add(NowPlayingMode.WALL)
                }
                if (canComment) add(NowPlayingMode.COMMENTS)
            }
        }
        LaunchedEffect(availableModes) {
            if (mode !in availableModes) mode = NowPlayingMode.COVER
        }

        LaunchedEffect(currentTrack.album.imageUrl) {
            ArtworkLoader.ensureBackdrop(context, currentTrack.album.imageUrl)
        }

        val backdropBmp = remember(currentTrack.album.imageUrl, rgbVersion) {
            ArtworkLoader.cachedBlurredBackdrop(currentTrack.album.imageUrl)
        }
        val dominantRgb = remember(currentTrack.album.imageUrl, rgbVersion) {
            ArtworkLoader.cachedRGB(currentTrack.album.imageUrl)
        }
        val (topRgb, footRgb) = remember(dominantRgb) {
            BackdropFogMath.backdropColors(dominantRgb ?: BackdropRGBColor.defaultTint)
        }
        val backdropTop = Color(topRgb.safeR.toFloat(), topRgb.safeG.toFloat(), topRgb.safeB.toFloat())
        val backdropFoot = Color(footRgb.safeR.toFloat(), footRgb.safeG.toFloat(), footRgb.safeB.toFloat())
        val ambientAccent = remember(dominantRgb, colors.accent) {
            if (dominantRgb != null) Color(
                dominantRgb.safeR.toFloat(),
                dominantRgb.safeG.toFloat(),
                dominantRgb.safeB.toFloat()
            ) else colors.accent
        }

        val currentLang = I18n.languageCode()
        val signalPath: AudioSignalPathInfo = remember(
            currentTrack.compositeKey,
            durationSec,
            isPlaying,
            activeSampleRateHz,
            activeBitDepth,
            activeCodec,
            currentStream,
            showSignalPath,
            showOutputPicker,
            currentLang
        ) {
            val sourceName = sourceForTrack?.info()?.name ?: I18n.t("Local Music")
            player.currentAudioSignalPath(sourceName, refreshOutput = showSignalPath || showOutputPicker)
        }
        val currentOutputDevice = remember(context, showOutputPicker, signalPath.outputDeviceName, volumeFraction) {
            detectAudioOutputSummary(context)
        }

        LaunchedEffect(currentTrack.compositeKey) {
            appState.syncLikedState(currentTrack)
        }

        var loadedCommentsTrackKey by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(mode, currentTrack.compositeKey) {
            if ((mode == NowPlayingMode.COMMENTS || mode == NowPlayingMode.STAGE) &&
                loadedCommentsTrackKey != currentTrack.compositeKey
            ) {
                loadedCommentsTrackKey = currentTrack.compositeKey
                appState.loadComments(currentTrack)
            }
        }

        val safeDuration = durationSec.coerceAtLeast(1.0)
        val displayFraction = if (isSeeking) seekFraction else (positionSec / safeDuration).toFloat().coerceIn(0f, 1f)
        val isLiked = likedMap[currentTrack.compositeKey] == true
        val isDownloaded = currentTrack.compositeKey in downloadedKeys
        val isDownloading = currentTrack.compositeKey in downloadingKeys
        val isLocal = currentTrack.source == LocalMusicSource.SOURCE_ID

        val openMoreMenuActions: @Composable () -> Unit = {
            NowPlayingMoreMenuButton(
                track = currentTrack,
                availableModes = availableModes,
                activeMode = mode,
                isLiked = isLiked,
                shuffle = shuffle,
                repeatMode = repeatMode,
                sleepSec = sleepSec,
                sleepAfterTrack = sleepAfterTrack,
                isLocal = isLocal,
                isDownloaded = isDownloaded,
                isDownloading = isDownloading,
                onSelectMode = { mode = it },
                onToggleShuffle = { player.toggleShuffle() },
                onCycleRepeat = { player.cycleRepeat() },
                onSetSleepMinutes = { mins ->
                    if (mins <= 0) {
                        player.cancelSleepTimer()
                        appState.showToast(I18n.t("Sleep timer turned off"))
                    } else {
                        player.setSleepTimer(mins)
                        appState.showToast("${I18n.t("Sleep Timer")}: $mins ${I18n.t("min")}")
                    }
                },
                onSetSleepAfterTrack = {
                    player.setSleepAfterCurrentTrack()
                    appState.showToast(I18n.t("After Current Track"))
                },
                onToggleDownload = {
                    if (!isDownloaded && !isDownloading) {
                        scope.launch { appState.downloadTrackForOffline(currentTrack) }
                    } else if (isDownloaded) {
                        appState.removeOfflineDownload(currentTrack.compositeKey)
                    }
                },
                onToggleLike = { scope.launch { appState.toggleLike(currentTrack) } },
                onOpenAlbum = {
                    if (currentTrack.album.id.isNotBlank()) {
                        onOpenDetail(MobileDetailRoute.AlbumDetail(currentTrack.album, sourceId = currentTrack.source))
                    }
                },
                onOpenArtist = {
                    val firstArtist = currentTrack.resolvedArtistsForNavigation.firstOrNull()
                    if (firstArtist != null) {
                        onOpenDetail(MobileDetailRoute.ArtistDetail(firstArtist, sourceId = currentTrack.source))
                    }
                },
                onShare = {
                    val text = listOfNotNull(
                        currentTrack.name.takeIf { it.isNotBlank() },
                        currentTrack.artistNames.takeIf { it.isNotBlank() }
                    ).joinToString(" - ")
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, I18n.t("Share Track"))) }
                },
                timerActive = timerActive
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = animatedDragY.coerceAtLeast(0f) }
                .background(backdropFoot)
        ) {
            // 1:1 复刻 NowPlayingBackdropView：BackdropFogMath 双色柔光底 + 28% 模糊封面漫射
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(backdropTop, backdropFoot)))
            )
            if (backdropBmp != null && !backdropBmp.isRecycled) {
                Image(
                    bitmap = backdropBmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (isCoverMode) 0.28f else 0.20f }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = if (isCoverMode) 0.08f else 0.18f),
                            0.60f to Color.Black.copy(alpha = if (isCoverMode) 0.16f else 0.28f),
                            1.0f to Color.Black.copy(alpha = if (isCoverMode) 0.30f else 0.42f)
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(bottom = if (isCoverMode) 14.dp else 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 顶部抓手条（点击或向下拖拽关闭播放页）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onVerticalDrag = { _, dragAmount ->
                                    rawDragY = (rawDragY + dragAmount).coerceAtLeast(0f)
                                },
                                onDragEnd = {
                                    if (rawDragY > dismissThresholdPx) onDismiss()
                                    rawDragY = 0f
                                },
                                onDragCancel = { rawDragY = 0f }
                            )
                        }
                        .padding(top = 6.dp, bottom = if (isCoverMode) 10.dp else 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.28f))
                            .clickable(onClick = onDismiss)
                    )
                }

                // 非封面态顶部面板切换栏（1:1 复刻 ios26-lyrics.jpg / ios26-stage.jpg）
                if (!isCoverMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = TVIcons.ChevronDown,
                                contentDescription = I18n.t("Dismiss Now Playing"),
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            0.0f to Color.Black,
                                            0.88f to Color.Black,
                                            1.0f to Color.Transparent
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            availableModes.forEach { pane ->
                                val selected = mode == pane
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                                        .clickable { mode = pane }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = I18n.t(pane.labelKey),
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.55f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    if (pane == NowPlayingMode.COMMENTS && (commentTotal > 0 || comments.isNotEmpty())) {
                                        Text(
                                            text = (if (commentTotal > 0) commentTotal else comments.size).toString(),
                                            color = Color.White.copy(alpha = 0.90f),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.18f))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                        }

                        if (mode == NowPlayingMode.STAGE) {
                            StageStyleDropdownButton(
                                selectedStyle = settings.stageStyle,
                                sparksEnabled = settings.stageSparks,
                                onSelectStyle = { st -> appState.updateSettings { it.copy(stageStyle = st) } },
                                onToggleSparks = { appState.updateSettings { it.copy(stageSparks = !it.stageSparks) } }
                            )
                        }

                        openMoreMenuActions()
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // 中间主视区（六态）
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = mode,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "npMode"
                    ) { targetMode ->
                        when (targetMode) {
                            NowPlayingMode.COVER -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(currentTrack.compositeKey) {
                                            detectHorizontalDragGestures(
                                                onHorizontalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    scope.launch {
                                                        coverDragX.snapTo((coverDragX.value + dragAmount).coerceIn(-220f, 220f))
                                                    }
                                                },
                                                onDragEnd = {
                                                    val threshold = with(density) { 84.dp.toPx() }
                                                    val cur = coverDragX.value
                                                    scope.launch {
                                                        when {
                                                            cur < -threshold -> player.next()
                                                            cur > threshold -> player.previous()
                                                        }
                                                        coverDragX.animateTo(0f, spring(dampingRatio = 0.78f))
                                                    }
                                                },
                                                onDragCancel = {
                                                    scope.launch { coverDragX.animateTo(0f, spring(dampingRatio = 0.82f)) }
                                                }
                                            )
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Spacer(Modifier.weight(1f))
                                    MobileArtworkImage(
                                        url = currentTrack.album.imageUrl,
                                        contentDescription = currentTrack.name,
                                        shape = RoundedCornerShape(14.dp),
                                        sizeHintPx = 1080,
                                        modifier = Modifier
                                            .fillMaxWidth(0.87f)
                                            .aspectRatio(1f)
                                            .graphicsLayer {
                                                translationX = coverDragX.value
                                                scaleX = coverScale
                                                scaleY = coverScale
                                            }
                                            .shadow(
                                                elevation = if (isPlaying) 28.dp else 14.dp,
                                                shape = RoundedCornerShape(14.dp),
                                                ambientColor = Color.Black.copy(alpha = 0.45f),
                                                spotColor = Color.Black.copy(alpha = 0.35f)
                                            )
                                    )
                                    Spacer(Modifier.weight(1f))

                                    // 左对齐歌名/歌手 + 右侧圆形 ♡ 和 ••• 按钮（1:1 复刻 ios26-player.jpg）
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 28.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = currentTrack.name,
                                                color = Color.White,
                                                fontSize = 19.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            val firstArtist = currentTrack.artists?.firstOrNull()
                                            Text(
                                                text = currentTrack.artistNames.ifBlank { currentTrack.album.name },
                                                color = Color.White.copy(alpha = 0.68f),
                                                fontSize = 17.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                modifier = Modifier
                                                    .basicMarquee(iterations = Int.MAX_VALUE)
                                                    .clickable(enabled = firstArtist != null) {
                                                        if (firstArtist != null) {
                                                            onOpenDetail(MobileDetailRoute.ArtistDetail(firstArtist, sourceId = currentTrack.source))
                                                        }
                                                    }
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.14f))
                                                .clickable { scope.launch { appState.toggleLike(currentTrack) } },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isLiked) TVIcons.HeartFill else TVIcons.Heart,
                                                contentDescription = I18n.t(if (isLiked) "Unlike" else "Like"),
                                                tint = if (isLiked) colors.accent else Color.White.copy(alpha = 0.88f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        openMoreMenuActions()
                                    }
                                    Spacer(Modifier.height(22.dp))
                                }
                            }

                            NowPlayingMode.LYRICS -> {
                                val coverTiltX = remember { Animatable(0f) }
                                Column(modifier = Modifier.fillMaxSize()) {
                                    // 紧凑封面头（1:1 复刻 NowPlayingCoverHeaderView：88dp / 14dp 圆角 + 支持左右轻滑切歌）
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 22.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        MobileArtworkImage(
                                            url = currentTrack.album.imageUrl,
                                            contentDescription = currentTrack.name,
                                            shape = RoundedCornerShape(14.dp),
                                            sizeHintPx = 360,
                                            modifier = Modifier
                                                .size(88.dp)
                                                .graphicsLayer {
                                                    rotationY = (coverTiltX.value / 10f).coerceIn(-16f, 16f)
                                                    cameraDistance = 12f * density.density
                                                }
                                                .shadow(16.dp, RoundedCornerShape(14.dp))
                                                .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                                .pointerInput(currentTrack.compositeKey) {
                                                    detectHorizontalDragGestures(
                                                        onHorizontalDrag = { change, dragAmount ->
                                                            change.consume()
                                                            scope.launch {
                                                                coverTiltX.snapTo((coverTiltX.value + dragAmount).coerceIn(-160f, 160f))
                                                            }
                                                        },
                                                        onDragEnd = {
                                                            val dx = coverTiltX.value
                                                            scope.launch {
                                                                if (dx < -65f) player.next()
                                                                else if (dx > 65f) player.previous()
                                                                coverTiltX.animateTo(0f, spring(dampingRatio = 0.74f))
                                                            }
                                                        },
                                                        onDragCancel = {
                                                            scope.launch { coverTiltX.animateTo(0f, spring(dampingRatio = 0.78f)) }
                                                        }
                                                    )
                                                }
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = currentTrack.name,
                                                color = Color.White,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            val firstArtist = currentTrack.artists?.firstOrNull()
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.clickable(enabled = firstArtist != null) {
                                                    if (firstArtist != null) {
                                                        onOpenDetail(MobileDetailRoute.ArtistDetail(firstArtist, sourceId = currentTrack.source))
                                                    }
                                                }
                                            ) {
                                                Text(
                                                    text = currentTrack.artistNames.ifBlank { currentTrack.album.name },
                                                    color = Color.White.copy(alpha = 0.70f),
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (firstArtist != null) {
                                                    Icon(
                                                        imageVector = TVIcons.ChevronRight,
                                                        contentDescription = null,
                                                        tint = Color.White.copy(alpha = 0.55f),
                                                        modifier = Modifier
                                                            .padding(start = 2.dp)
                                                            .size(12.dp)
                                                    )
                                                }
                                            }
                                        }
                                        IconButton(
                                            onClick = { scope.launch { appState.toggleLike(currentTrack) } },
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isLiked) TVIcons.HeartFill else TVIcons.Heart,
                                                contentDescription = null,
                                                tint = if (isLiked) colors.accent else Color.White.copy(alpha = 0.80f),
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    }

                                    MobileLyricsScrollPane(
                                        player = player,
                                        lyrics = lyrics,
                                        lyricsLoaded = lyricsLoaded,
                                        isPlaying = isPlaying,
                                        seekPreviewSec = if (isSeeking) seekFraction * safeDuration else null,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp)
                                    )
                                }
                            }

                            NowPlayingMode.STAGE -> {
                                MobileStageVisualizerView(
                                    appState = appState,
                                    stageAccent = ambientAccent,
                                    seekPreviewSec = if (isSeeking) seekFraction * safeDuration else null,
                                    onOpenComments = { mode = NowPlayingMode.COMMENTS }
                                )
                            }

                            NowPlayingMode.QUEUE -> {
                                val queue = player.orderedQueue
                                val currentIdx by player.currentOrderIndex.collectAsState()
                                val queueListState = rememberLazyListState()
                                LaunchedEffect(mode) {
                                    if (mode == NowPlayingMode.QUEUE && queue.isNotEmpty()) {
                                        queueListState.scrollToItem(currentIdx.coerceIn(0, queue.lastIndex))
                                    }
                                }
                                Column(modifier = Modifier.fillMaxSize()) {
                                    // 待播清单顶部工具栏（对照 Apple queuePaneView）
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 22.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${queue.size} ${I18n.t("tracks")}",
                                            color = Color.White.copy(alpha = 0.72f),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (queue.isNotEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.14f))
                                                    .border(0.6.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                                    .clickable {
                                                        scope.launch {
                                                            queueListState.animateScrollToItem(currentIdx.coerceIn(0, queue.lastIndex))
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = TVIcons.Scope,
                                                    contentDescription = I18n.t("Locate Current"),
                                                    tint = Color.White.copy(alpha = 0.92f),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                        if (queue.size > 1) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.12f))
                                                    .border(0.6.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                                    .clickable {
                                                        player.clearQueueKeepingCurrent()
                                                        appState.showToast(I18n.t("Queue Cleared"))
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = TVIcons.Trash,
                                                    contentDescription = I18n.t("Clear Queue"),
                                                    tint = Color.White.copy(alpha = 0.88f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (queue.isEmpty()) {
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = I18n.t("Queue is empty"),
                                                color = Color.White.copy(alpha = 0.60f),
                                                fontSize = 15.sp
                                            )
                                        }
                                    } else {
                                        LazyColumn(
                                            state = queueListState,
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            itemsIndexed(queue, key = { idx, t -> "${t.compositeKey}_$idx" }) { idx, item ->
                                                val isCur = idx == currentIdx
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (isCur) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                                                        .clickable { player.jumpToOrderIndex(idx) }
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    MobileArtworkImage(
                                                        url = item.album.imageUrl,
                                                        contentDescription = item.name,
                                                        shape = RoundedCornerShape(8.dp),
                                                        sizeHintPx = 140,
                                                        modifier = Modifier.size(42.dp)
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = item.name,
                                                            color = if (isCur) colors.accent else Color.White,
                                                            fontSize = 14.5.sp,
                                                            fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = item.artistNames.ifBlank { item.album.name },
                                                            color = Color.White.copy(alpha = 0.56f),
                                                            fontSize = 12.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (isCur) {
                                                        com.mojieniko.mygomusic.mobile.ui.components.MobileEqualizerBars(
                                                            isPlaying = isPlaying,
                                                            color = colors.accent,
                                                            modifier = Modifier.padding(horizontal = 6.dp)
                                                        )
                                                    }
                                                    if (queue.size > 1) {
                                                        IconButton(
                                                            onClick = { player.moveInQueue(idx, (idx - 1).coerceAtLeast(0)) },
                                                            enabled = idx > 0,
                                                            modifier = Modifier.size(26.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = TVIcons.ChevronUp,
                                                                contentDescription = null,
                                                                tint = if (idx > 0) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.2f),
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                        }
                                                        IconButton(
                                                            onClick = { player.moveInQueue(idx, (idx + 1).coerceAtMost(queue.lastIndex)) },
                                                            enabled = idx < queue.lastIndex,
                                                            modifier = Modifier.size(26.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = TVIcons.ChevronDown,
                                                                contentDescription = null,
                                                                tint = if (idx < queue.lastIndex) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.2f),
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                        }
                                                        if (!isCur) {
                                                            IconButton(
                                                                onClick = { player.removeFromQueue(idx) },
                                                                modifier = Modifier.size(26.dp)
                                                            ) {
                                                                Icon(
                                                                    imageVector = TVIcons.Xmark,
                                                                    contentDescription = null,
                                                                    tint = Color.White.copy(alpha = 0.45f),
                                                                    modifier = Modifier.size(12.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            NowPlayingMode.WALL -> {
                                val queue = player.orderedQueue
                                val currentIdx by player.currentOrderIndex.collectAsState()
                                MobileCoverWallPane(
                                    queue = queue,
                                    currentOrderIndex = currentIdx,
                                    accent = colors.accent,
                                    onSelect = { idx -> player.jumpToOrderIndex(idx) }
                                )
                            }

                            NowPlayingMode.COMMENTS -> {
                                if (isLoadingComments && comments.isEmpty()) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                                } else if (comments.isEmpty()) {
                                    Text(
                                        text = I18n.t("No comments yet"),
                                        color = Color.White.copy(alpha = 0.60f),
                                        fontSize = 15.sp
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        itemsIndexed(comments, key = { idx, c -> "${c.id}_$idx" }) { _, comment ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color.White.copy(alpha = 0.08f))
                                                    .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                                    .padding(14.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                if (!comment.avatarUrl.isNullOrBlank()) {
                                                    MobileArtworkImage(
                                                        url = comment.avatarUrl,
                                                        contentDescription = comment.author,
                                                        shape = CircleShape,
                                                        sizeHintPx = 120,
                                                        modifier = Modifier.size(32.dp)
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = comment.author,
                                                            color = Color.White,
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        val likesCount = comment.likes ?: 0
                                                        val isCommentLiked = comment.liked == true
                                                        Row(
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .clickable {
                                                                    scope.launch { appState.toggleLikeComment(comment) }
                                                                }
                                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = if (isCommentLiked) TVIcons.HeartFill else TVIcons.Heart,
                                                                contentDescription = null,
                                                                tint = if (isCommentLiked) colors.accent else Color.White.copy(alpha = 0.55f),
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                            if (likesCount > 0) {
                                                                Text(
                                                                    text = likesCount.toString(),
                                                                    color = if (isCommentLiked) colors.accent else Color.White.copy(alpha = 0.55f),
                                                                    fontSize = 11.5.sp
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(Modifier.height(5.dp))
                                                    Text(
                                                        text = comment.text,
                                                        color = Color.White.copy(alpha = 0.85f),
                                                        fontSize = 13.5.sp,
                                                        lineHeight = 20.sp
                                                    )
                                                    val commentTimeText = remember(comment.time) {
                                                        val raw = comment.time ?: return@remember ""
                                                        if (raw <= 0L) return@remember ""
                                                        val millis = if (raw < 10_000_000_000L) raw * 1000L else raw
                                                        runCatching {
                                                            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
                                                                .format(java.util.Date(millis))
                                                        }.getOrDefault("")
                                                    }
                                                    if (commentTimeText.isNotBlank()) {
                                                        Spacer(Modifier.height(5.dp))
                                                        Text(
                                                            text = commentTimeText,
                                                            color = Color.White.copy(alpha = 0.42f),
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (commentsHasMore) {
                                            item(key = "load_more_comments") {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 8.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isLoadingComments) {
                                                        CircularProgressIndicator(
                                                            color = Color.White,
                                                            strokeWidth = 2.dp,
                                                            modifier = Modifier.size(22.dp)
                                                        )
                                                    } else {
                                                        Text(
                                                            text = I18n.t("Load More"),
                                                            color = Color.White.copy(alpha = 0.85f),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .background(Color.White.copy(alpha = 0.14f))
                                                                .clickable {
                                                                    scope.launch { appState.loadMoreComments() }
                                                                }
                                                                .padding(horizontal = 20.dp, vertical = 8.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 底部播控区（1:1 复刻 NowPlayingBottomControlsView）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isCoverMode) 28.dp else 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!playbackError.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x33FF9F0A))
                                .border(0.6.dp, Color(0x66FF9F0A), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = playbackError.orEmpty(),
                                color = Color(0xFFFFD60A),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = I18n.t("Retry"),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x55FF9F0A))
                                    .clickable {
                                        val idx = player.currentOrderIndex.value
                                        player.jumpToOrderIndex(idx)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 进度条 + 左右时间 + 居中 〰 音质徽章
                    MobileCapsuleSlider(
                        value = displayFraction,
                        onValueChange = {
                            isSeeking = true
                            seekFraction = it
                        },
                        onValueChangeFinished = {
                            player.seek(seekFraction * safeDuration)
                            isSeeking = false
                        },
                        activeColor = Color.White.copy(alpha = 0.90f),
                        trackColor = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                    ) {
                        Text(
                            text = formatDuration(displayFraction * safeDuration),
                            style = MobileDesign.TabularTextStyle,
                            color = if (isSeeking) Color.White else Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                        MobileNowPlayingAudioBadge(
                            signalPath = signalPath,
                            onClick = { showSignalPath = true },
                            modifier = Modifier.align(Alignment.Center)
                        )
                        val rightLabel = if (isLoading) {
                            I18n.t("Buffering…")
                        } else {
                            "-${formatDuration((safeDuration - displayFraction * safeDuration).coerceAtLeast(0.0))}"
                        }
                        Text(
                            text = rightLabel,
                            style = MobileDesign.TabularTextStyle,
                            color = if (isSeeking) Color.White else Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }

                    Spacer(Modifier.height(if (isCoverMode) 24.dp else 14.dp))

                    // 双形态主控按钮组：封面态超大无底三键 / 非封面态 5 键（居中 white 16% 玻璃圆底）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isCoverMode) {
                            IconButton(
                                onClick = {
                                    if (currentTrack.isEpisode) player.seek((positionSec - 15.0).coerceAtLeast(0.0))
                                    else player.toggleShuffle()
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (currentTrack.isEpisode) TVIcons.GoBackward15 else TVIcons.Shuffle,
                                    contentDescription = null,
                                    tint = if (!currentTrack.isEpisode && shuffle) colors.accent else Color.White.copy(alpha = 0.58f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(18.dp))
                        }

                        IconButton(
                            onClick = { player.previous() },
                            modifier = Modifier.size(if (isCoverMode) 52.dp else 44.dp)
                        ) {
                            Icon(
                                imageVector = TVIcons.BackwardFill,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(if (isCoverMode) 31.dp else 26.dp)
                            )
                        }

                        Spacer(Modifier.width(if (isCoverMode) 48.dp else 24.dp))

                        Box(
                            modifier = Modifier
                                .size(if (isCoverMode) 56.dp else 62.dp)
                                .clip(CircleShape)
                                .background(if (isCoverMode) Color.Transparent else Color.White.copy(alpha = 0.16f))
                                .clickable { player.togglePlay() },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) TVIcons.PauseFill else TVIcons.PlayFill,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(if (isCoverMode) 42.dp else 28.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(if (isCoverMode) 48.dp else 24.dp))

                        IconButton(
                            onClick = { player.next() },
                            modifier = Modifier.size(if (isCoverMode) 52.dp else 44.dp)
                        ) {
                            Icon(
                                imageVector = TVIcons.ForwardFill,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(if (isCoverMode) 31.dp else 26.dp)
                            )
                        }

                        if (!isCoverMode) {
                            Spacer(Modifier.width(18.dp))
                            IconButton(
                                onClick = {
                                    if (currentTrack.isEpisode) player.seek((positionSec + 30.0).coerceAtMost(safeDuration))
                                    else player.cycleRepeat()
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        currentTrack.isEpisode -> TVIcons.GoForward30
                                        repeatMode == RepeatMode.ONE -> TVIcons.Repeat1
                                        else -> TVIcons.Repeat
                                    },
                                    contentDescription = null,
                                    tint = if (!currentTrack.isEpisode && repeatMode != RepeatMode.OFF) colors.accent
                                    else Color.White.copy(alpha = 0.58f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(if (isCoverMode) 26.dp else 14.dp))

                    // 纤细音量滑条（左小喇叭可静音，非封面态右端紧跟 AirPlay 输出按钮）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (volumeFraction <= 0.005f) TVIcons.SpeakerSlashFill else TVIcons.SpeakerFill,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = if (volumeFraction <= 0.005f) 0.85f else 0.56f),
                            modifier = Modifier
                                .size(16.dp)
                                .clickable {
                                    val target = if (volumeFraction <= 0.005f) {
                                        preMuteVolume.coerceAtLeast(0.25f)
                                    } else {
                                        preMuteVolume = volumeFraction
                                        0f
                                    }
                                    val targetInt = (target * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                    lastUserVolumeWriteMs = SystemClock.uptimeMillis()
                                    lastWrittenVolumeInt = targetInt
                                    volumeFraction = target
                                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetInt, 0)
                                }
                        )
                        MobileCapsuleSlider(
                            value = volumeFraction,
                            onValueChange = { f ->
                                volumeFraction = f
                                val targetInt = (f * maxVolume).roundToInt().coerceIn(0, maxVolume)
                                if (targetInt != lastWrittenVolumeInt) {
                                    lastUserVolumeWriteMs = SystemClock.uptimeMillis()
                                    lastWrittenVolumeInt = targetInt
                                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetInt, 0)
                                }
                            },
                            activeColor = Color.White.copy(alpha = 0.90f),
                            trackColor = Color.White.copy(alpha = 0.22f),
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = when {
                                isCoverMode -> TVIcons.SpeakerWave3Fill
                                volumeFraction <= 0.005f -> TVIcons.SpeakerFill
                                volumeFraction < 0.35f -> TVIcons.SpeakerFill
                                volumeFraction < 0.70f -> TVIcons.SpeakerWave1Fill
                                else -> TVIcons.SpeakerWave3Fill
                            },
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.56f),
                            modifier = Modifier.size(18.dp)
                        )
                        if (!isCoverMode) {
                            IconButton(
                                onClick = { showOutputPicker = true },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = TVIcons.AirPlayAudio,
                                    contentDescription = I18n.t("Audio Output"),
                                    tint = if (currentOutputDevice.isExternal) colors.accent else Color.White.copy(alpha = 0.82f),
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }

                    // 封面态专属极简底部 Tri-Bar：歌词气泡 · 音频输出设备 · 待播清单（带模式角标）
                    if (isCoverMode) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (!currentTrack.isEpisode) mode = NowPlayingMode.LYRICS },
                                enabled = !currentTrack.isEpisode,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = TVIcons.QuoteBubbleOutline,
                                    contentDescription = I18n.t("Lyrics"),
                                    tint = Color.White.copy(alpha = if (currentTrack.isEpisode) 0.30f else 0.78f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            // 音频输出按钮：外接设备时图标强调色 + 下方显示极小号设备名（对齐 Apple Music）
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showOutputPicker = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = TVIcons.AirPlayAudio,
                                    contentDescription = I18n.t("Audio Output"),
                                    tint = if (currentOutputDevice.isExternal) colors.accent else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(22.dp)
                                )
                                if (currentOutputDevice.isExternal) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = currentOutputDevice.name,
                                        color = colors.accent,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 120.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable { mode = NowPlayingMode.QUEUE },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = TVIcons.ListBullet,
                                    contentDescription = I18n.t("Up Next"),
                                    tint = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(22.dp)
                                )
                                if (repeatMode != RepeatMode.OFF || shuffle) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 5.dp, end = 4.dp)
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                repeatMode == RepeatMode.ONE -> TVIcons.Repeat1
                                                repeatMode == RepeatMode.ALL -> TVIcons.Repeat
                                                else -> TVIcons.Shuffle
                                            },
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(9.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showSignalPath) {
            MobileSignalPathSheet(
                trackTitle = currentTrack.name,
                artistNames = currentTrack.artistNames,
                signalPath = signalPath,
                onDismiss = { showSignalPath = false }
            )
        }

        if (showOutputPicker) {
            MobileAudioOutputPickerSheet(
                context = context,
                currentSummary = currentOutputDevice,
                onSyncToTV = {
                    showOutputPicker = false
                    onOpenTVSync()
                },
                onDismiss = { showOutputPicker = false }
            )
        }
    }
}

/**
 * 60fps 连续羽化逐字扫光 + 真·DragInteraction 远行景深柔焦滚动歌词（1:1 复刻 ios26-lyrics.jpg）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileLyricsScrollPane(
    player: com.mojieniko.mygomusic.tv.core.player.PlayerEngine,
    lyrics: List<com.mojieniko.mygomusic.tv.core.lyrics.LyricLine>,
    lyricsLoaded: Boolean,
    isPlaying: Boolean,
    seekPreviewSec: Double? = null,
    modifier: Modifier = Modifier
) {
    var livePos by remember { mutableDoubleStateOf(player.livePlaybackPosition()) }
    val trackedPos by player.positionSec.collectAsState()
    LaunchedEffect(isPlaying, lyrics, trackedPos, seekPreviewSec) {
        livePos = seekPreviewSec ?: player.livePlaybackPosition()
        if (!isPlaying || seekPreviewSec != null) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                livePos = player.livePlaybackPosition()
            }
        }
    }

    val effectivePos = seekPreviewSec ?: livePos
    val activeIndex = remember(lyrics, effectivePos) { LyricsEngine.index(lyrics, effectivePos) }
    val interlude = remember(lyrics, effectivePos, activeIndex) {
        LyricsEngine.activeInterlude(lyrics, effectivePos, activeIndex)
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var isUserBrowsing by remember { mutableStateOf(false) }

    // 仅监听真实手指拖拽（DragInteraction），彻底杜绝程序自动滚屏误关远行景深模糊
    LaunchedEffect(listState.interactionSource) {
        var resetJob: kotlinx.coroutines.Job? = null
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    resetJob?.cancel()
                    isUserBrowsing = true
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    resetJob?.cancel()
                    resetJob = launch {
                        delay(2_500L)
                        isUserBrowsing = false
                    }
                }
            }
        }
    }

    LaunchedEffect(activeIndex, isUserBrowsing) {
        if (!isUserBrowsing && activeIndex >= 0 && activeIndex < lyrics.size) {
            listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when {
            !lyricsLoaded -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
            lyrics.isEmpty() -> Text(
                text = I18n.t("No Lyrics"),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.06f to Color.Black,
                                    0.86f to Color.Black,
                                    1.0f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        },
                    contentPadding = PaddingValues(top = 28.dp, bottom = 220.dp)
                ) {
                    // 前奏三圆点呼吸气泡
                    val firstAt = lyrics.firstOrNull()?.at ?: 0.0
                    if (firstAt >= 2.2) {
                        item(key = "interlude_intro") {
                            if (interlude?.insertAfterLineIndex == -1) {
                                LyricsInterludeDotsRow(
                                    progress = ((effectivePos - interlude.from) / (interlude.to - interlude.from).coerceAtLeast(0.1)).coerceIn(0.0, 1.0)
                                )
                            }
                        }
                    }

                    itemsIndexed(lyrics, key = { idx, line -> "${idx}_${line.id}" }) { idx, line ->
                        val active = idx == activeIndex
                        val isCredit = LyricsEngine.isCredit(line.text)
                        val dist = if (activeIndex >= 0) abs(idx - activeIndex) else idx.coerceAtMost(4)
                        val targetScale = if (isUserBrowsing || active) 1.0f else when (dist) {
                            1 -> 0.92f
                            2 -> 0.89f
                            else -> 0.86f
                        }
                        val rowScale by animateFloatAsState(
                            targetValue = targetScale,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                            label = "lyricRowScale"
                        )
                        // 严格对齐 iOS：当前行未唱字 0.56f > 紧邻未激活行 0.44f > 远行 0.30f/0.20f，绝不发灰倒挂
                        val rowAlpha = if (isUserBrowsing || active) {
                            if (isCredit && !active) 0.65f else 1f
                        } else when {
                            isCredit -> 0.24f
                            dist == 1 -> 0.44f
                            dist == 2 -> 0.30f
                            else -> 0.20f
                        }
                        val nativeBlurDp: Dp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isUserBrowsing && !active && dist <= 3) {
                            when (dist) {
                                1 -> 1.05.dp
                                2 -> 1.45.dp
                                else -> 2.1.dp
                            }
                        } else 0.dp

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    isUserBrowsing = false
                                    player.seek(line.at)
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp)
                                .graphicsLayer {
                                    scaleX = rowScale
                                    scaleY = rowScale
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                    alpha = 1f
                                }
                        ) {
                            if (active) {
                                val words = remember(line.id, line.text) { LyricsEngine.displayWords(line) }
                                val dimWordColor = Color.White.copy(alpha = 0.56f)
                                FlowRow(
                                    horizontalArrangement = Arrangement.Start,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    words.forEach { w ->
                                        val motion = LyricsEngine.wordMotion(w, effectivePos + 0.08)
                                        val wp = motion.wipeProgress.toFloat().coerceIn(0f, 1f)
                                        val feather = 0.20f
                                        val lead = (wp * (1f + feather) - feather).coerceIn(0f, 1f)
                                        val tail = (lead + feather).coerceIn(lead, 1f)
                                        val baseStyle = TextStyle(
                                            fontFamily = MobileDesign.AppFontFamily,
                                            fontSize = 24.sp,
                                            fontWeight = if (isCredit) FontWeight.SemiBold else FontWeight.ExtraBold,
                                            lineHeight = 32.sp,
                                            platformStyle = MobileDesign.CleanPlatformTextStyle
                                        )
                                        val liftPx = with(LocalDensity.current) { (motion.liftY * 0.8).dp.toPx() }
                                        Box(
                                            modifier = Modifier.graphicsLayer {
                                                translationY = liftPx
                                                alpha = 1f
                                            }
                                        ) {
                                            when {
                                                wp <= 0.001f -> Text(
                                                    text = w.text,
                                                    style = baseStyle.copy(color = dimWordColor)
                                                )
                                                wp >= 0.999f -> Text(
                                                    text = w.text,
                                                    style = baseStyle.copy(color = Color.White)
                                                )
                                                else -> {
                                                    // 双层干净扫光：底层 0.56f 半白 + 顶层纯白水平渐变蒙版
                                                    Text(
                                                        text = w.text,
                                                        style = baseStyle.copy(color = dimWordColor)
                                                    )
                                                    Text(
                                                        text = w.text,
                                                        style = baseStyle.copy(
                                                            brush = Brush.horizontalGradient(
                                                                0.0f to Color.White,
                                                                lead to Color.White,
                                                                tail to Color.Transparent,
                                                                1.0f to Color.Transparent
                                                            )
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (line.translation.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = line.translation,
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 20.sp,
                                        style = TextStyle(
                                            fontFamily = MobileDesign.AppFontFamily,
                                            platformStyle = MobileDesign.CleanPlatformTextStyle
                                        )
                                    )
                                }
                            } else {
                                Text(
                                    text = line.text,
                                    color = Color.White.copy(alpha = rowAlpha),
                                    style = TextStyle(
                                        fontFamily = MobileDesign.AppFontFamily,
                                        fontSize = 24.sp,
                                        fontWeight = if (isCredit) FontWeight.SemiBold else FontWeight.Bold,
                                        lineHeight = 32.sp,
                                        platformStyle = MobileDesign.CleanPlatformTextStyle
                                    ),
                                    modifier = if (nativeBlurDp > 0.1.dp) Modifier.blur(nativeBlurDp) else Modifier
                                )
                                if (line.translation.isNotBlank()) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = line.translation,
                                        color = Color.White.copy(alpha = rowAlpha * 0.82f),
                                        style = TextStyle(
                                            fontFamily = MobileDesign.AppFontFamily,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = 20.sp,
                                            platformStyle = MobileDesign.CleanPlatformTextStyle
                                        ),
                                        modifier = if (nativeBlurDp > 0.1.dp) Modifier.blur(nativeBlurDp * 0.8f) else Modifier
                                    )
                                }
                            }

                            // 句间长间奏三圆点呼吸气泡
                            if (interlude?.insertAfterLineIndex == idx) {
                                Spacer(Modifier.height(10.dp))
                                LyricsInterludeDotsRow(
                                    progress = ((effectivePos - interlude.from) / (interlude.to - interlude.from).coerceAtLeast(0.1)).coerceIn(0.0, 1.0)
                                )
                            }
                        }
                    }
                }

                // 用户手滑浏览时右下角优雅浮现液态玻璃「回位」胶囊
                if (isUserBrowsing) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 14.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .clickable {
                                isUserBrowsing = false
                                scope.launch {
                                    if (activeIndex >= 0 && activeIndex < lyrics.size) {
                                        listState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
                                    }
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(TVIcons.Scope, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Text(I18n.t("Recenter"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsInterludeDotsRow(progress: Double) {
    Row(
        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { idx ->
            val lit = (progress * 3.0 - idx).coerceIn(0.0, 1.0).toFloat()
            Box(
                modifier = Modifier
                    .size((8f + 3f * lit).dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f + 0.68f * lit))
            )
        }
    }
}

/**
 * 兼容 Android 8–15 的远行歌词景深柔焦文本：
 * - Android 12+ 使用原生 GPU `Modifier.blur()`；
 * - Android 8–11（如 MI 8 Lite API 29）使用 `BlurMaskFilter` + `StaticLayout` 离屏绘制模糊文字，异常自动退回清晰文本。
 */
@Composable
private fun DepthBlurredLyricText(
    text: String,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    color: Color,
    blurRadius: Dp,
    modifier: Modifier = Modifier
) {
    if (blurRadius <= 0.1.dp || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Text(
            text = text,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            lineHeight = (fontSize.value * 1.32f).sp,
            modifier = modifier.then(if (blurRadius > 0.1.dp) Modifier.blur(blurRadius) else Modifier)
        )
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val typeface = remember(fontWeight) {
        val resId = if (fontWeight >= FontWeight.Bold) CoreR.font.harmonyos_sans_sc_bold else CoreR.font.harmonyos_sans_sc_medium
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    }
    val textSizePx = with(density) { fontSize.toPx() }
    val blurPx = with(density) { blurRadius.toPx() }.coerceIn(1f, 16f)
    val approxLines = ((text.length * textSizePx) / (with(density) { 300.dp.toPx() }).coerceAtLeast(1f)).toInt().coerceIn(1, 3)
    val estHeight = with(density) { (fontSize.value * 1.36f * approxLines).dp }

    val renderOk = remember(text, blurPx) {
        runCatching {
            val paint = TextPaint().apply {
                isAntiAlias = true
                this.color = color.toArgb()
                this.textSize = textSizePx
                this.typeface = typeface
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
            paint.measureText("A") > 0f
        }.getOrDefault(false)
    }

    if (!renderOk) {
        Text(
            text = text,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            lineHeight = (fontSize.value * 1.32f).sp,
            modifier = modifier
        )
        return
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(estHeight)
    ) {
        val paint = TextPaint().apply {
            isAntiAlias = true
            this.color = color.toArgb()
            this.textSize = textSizePx
            this.typeface = typeface
            maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
        }
        val width = size.width.toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setLineSpacing(0f, 1.18f)
            .build()
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.save()
            layout.draw(canvas.nativeCanvas)
            canvas.nativeCanvas.restore()
        }
    }
}

/**
 * 选歌墙面板（1:1 复刻 CoverWallPaneView）。
 */
@Composable
private fun MobileCoverWallPane(
    queue: List<Track>,
    currentOrderIndex: Int,
    accent: Color,
    onSelect: (Int) -> Unit
) {
    if (queue.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = I18n.t("Queue is empty"),
                color = Color.White.copy(alpha = 0.60f),
                fontSize = 15.sp
            )
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(queue, key = { idx, t -> "${t.compositeKey}_$idx" }) { idx, tr ->
            val isCurrent = idx == currentOrderIndex
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(idx) },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MobileArtworkImage(
                    url = tr.album.imageUrl,
                    contentDescription = tr.name,
                    shape = RoundedCornerShape(12.dp),
                    sizeHintPx = 300,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .border(
                            width = if (isCurrent) 2.5.dp else 0.5.dp,
                            color = if (isCurrent) accent else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp)
                        )
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = tr.name,
                    color = if (isCurrent) accent else Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun StageStyleDropdownButton(
    selectedStyle: StageStyle,
    sparksEnabled: Boolean,
    onSelectStyle: (StageStyle) -> Unit,
    onToggleSparks: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = I18n.t(selectedStyle.labelKey),
                color = Color.White.copy(alpha = 0.86f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Icon(
                imageVector = TVIcons.ChevronDown,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.82f),
                modifier = Modifier.size(11.dp)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color(0xFF1C1C1E)
        ) {
            StageStyle.entries.forEach { st ->
                DropdownMenuItem(
                    text = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = I18n.t(st.labelKey),
                                color = if (st == selectedStyle) LocalMobileColors.current.accent else Color.White
                            )
                            if (st == selectedStyle) {
                                Icon(
                                    TVIcons.Checkmark,
                                    contentDescription = null,
                                    tint = LocalMobileColors.current.accent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectStyle(st)
                    }
                )
            }
            DropdownMenuItem(
                text = {
                    Text(
                        text = "${I18n.t("Sparks")}：${if (sparksEnabled) "开" else "关"}",
                        color = if (sparksEnabled) LocalMobileColors.current.accent else Color.White.copy(alpha = 0.72f)
                    )
                },
                onClick = {
                    expanded = false
                    onToggleSparks()
                }
            )
        }
    }
}

@Composable
private fun NowPlayingMoreMenuButton(
    track: Track,
    availableModes: List<NowPlayingMode>,
    activeMode: NowPlayingMode,
    isLiked: Boolean,
    shuffle: Boolean,
    repeatMode: RepeatMode,
    sleepSec: Int?,
    sleepAfterTrack: Boolean,
    isLocal: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    timerActive: Boolean,
    onSelectMode: (NowPlayingMode) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSetSleepMinutes: (Int) -> Unit,
    onSetSleepAfterTrack: () -> Unit,
    onToggleDownload: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onShare: () -> Unit
) {
    val accent = LocalMobileColors.current.accent
    var expanded by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
                .clickable { expanded = true }
                .padding(horizontal = if (timerActive && sleepSec != null) 9.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (timerActive) TVIcons.MoonZzzFill else TVIcons.Ellipsis,
                contentDescription = I18n.t("More Actions"),
                tint = if (timerActive) accent else Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(16.dp)
            )
            if (timerActive && sleepSec != null && sleepSec > 0) {
                Text(
                    text = formatDuration(sleepSec.toDouble()),
                    style = MobileDesign.TabularTextStyle,
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color(0xFF1C1C1E)
        ) {
            availableModes.forEach { m ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = I18n.t(m.labelKey),
                            color = if (m == activeMode) accent else Color.White
                        )
                    },
                    onClick = { expanded = false; onSelectMode(m) }
                )
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
            DropdownMenuItem(
                text = { Text("${I18n.t("Toggle Shuffle")} · ${if (shuffle) I18n.t("On") else I18n.t("Off")}", color = Color.White) },
                onClick = { expanded = false; onToggleShuffle() }
            )
            DropdownMenuItem(
                text = {
                    val repeatLabel = when (repeatMode) {
                        RepeatMode.OFF -> I18n.t("Off")
                        RepeatMode.ALL -> I18n.t("Repeat All")
                        RepeatMode.ONE -> I18n.t("Repeat One")
                    }
                    Text("${I18n.t("Cycle Repeat Mode")} · $repeatLabel", color = Color.White)
                },
                onClick = { expanded = false; onCycleRepeat() }
            )
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
            if (!isLocal) {
                DropdownMenuItem(
                    text = { Text(I18n.t(if (isLiked) "Unlike" else "Like"), color = Color.White) },
                    onClick = { expanded = false; onToggleLike() }
                )
            }
            if (!isLocal && track.unavailable != true) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = when {
                                isDownloading -> I18n.t("Downloading...")
                                isDownloaded -> I18n.t("Remove Offline Download")
                                else -> I18n.t("Download for Offline")
                            },
                            color = Color.White
                        )
                    },
                    onClick = { expanded = false; onToggleDownload() }
                )
            }
            if (track.album.id.isNotBlank()) {
                DropdownMenuItem(
                    text = { Text(I18n.t("Go to Album"), color = Color.White) },
                    onClick = { expanded = false; onOpenAlbum() }
                )
            }
            if (!track.artists.isNullOrEmpty()) {
                DropdownMenuItem(
                    text = { Text(I18n.t("Go to Artist"), color = Color.White) },
                    onClick = { expanded = false; onOpenArtist() }
                )
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 4.dp))
            if (timerActive) {
                val remainLabel = if (sleepAfterTrack) {
                    I18n.t("After Current Track")
                } else {
                    val s = (sleepSec ?: 0).coerceAtLeast(0)
                    "%02d:%02d".format(s / 60, s % 60)
                }
                DropdownMenuItem(
                    text = {
                        Text("${I18n.t("Turn Off Timer")} ($remainLabel)", color = accent)
                    },
                    onClick = { expanded = false; onSetSleepMinutes(0) }
                )
            } else {
                listOf(15, 30, 45, 60).forEach { mins ->
                    DropdownMenuItem(
                        text = { Text("${I18n.t("Sleep Timer")} · $mins ${I18n.t("min")}", color = Color.White) },
                        onClick = { expanded = false; onSetSleepMinutes(mins) }
                    )
                }
                DropdownMenuItem(
                    text = { Text(I18n.t("After Current Track"), color = Color.White) },
                    onClick = { expanded = false; onSetSleepAfterTrack() }
                )
            }
            DropdownMenuItem(
                text = { Text(I18n.t("Share Track"), color = Color.White) },
                onClick = { expanded = false; onShare() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MobileSignalPathSheet(
    trackTitle: String,
    artistNames: String,
    signalPath: AudioSignalPathInfo,
    onDismiss: () -> Unit
) {
    val colors = LocalMobileColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusTint = if (signalPath.isLossless) colors.losslessGold else Color(0xFF64D2FF)
    val headline = when {
        signalPath.isLossless && signalPath.isWirelessCompressedOutput -> I18n.t("Lossless Source · Bluetooth Audio")
        signalPath.isHiResLossless -> I18n.t("Hi-Res Lossless")
        signalPath.isLossless -> I18n.t("Bit-Perfect Lossless")
        else -> I18n.t("Standard Audio")
    }
    val specParts = buildList {
        if (signalPath.bitDepth > 0) add("${signalPath.bitDepth}-bit")
        if (signalPath.sampleRateHz > 0) add("${"%.1f".format(signalPath.sampleRateHz / 1000.0).removeSuffix(".0")} kHz")
        if (signalPath.estimatedBitrateKbps > 0) add("${signalPath.estimatedBitrateKbps} kbps")
    }
    val formatSummary = specParts.joinToString(" / ").ifBlank { I18n.t("Detecting…") }
    val trackSubtitle = listOfNotNull(
        trackTitle.takeIf { it.isNotBlank() },
        artistNames.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF101014)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = I18n.t("Signal Path"),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 14.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.8.dp, statusTint.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(statusTint.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (signalPath.isLossless) TVIcons.LosslessWaves else TVIcons.Waveform,
                        contentDescription = null,
                        tint = statusTint,
                        modifier = if (signalPath.isLossless) Modifier.size(width = 22.dp, height = 12.dp) else Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(headline, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        trackSubtitle.ifBlank { signalPath.sourceName },
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            SignalStageCard(
                index = 1,
                icon = TVIcons.OpticalDisc,
                tint = statusTint,
                title = I18n.t("Source & Decoding"),
                rows = listOf(
                    I18n.t("Delivery Mode") to "${signalPath.sourceName} · ${signalPath.deliveryMode}",
                    I18n.t("Container Format") to "${signalPath.codecFormat.ifBlank { I18n.t("Detecting…") }} (${signalPath.qualityTier.ifBlank { "—" }})",
                    I18n.t("Sample Rate & Bit Depth") to formatSummary
                )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 26.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .width(1.5.dp)
                            .height(12.dp)
                            .background(Color.White.copy(alpha = 0.24f))
                    )
                    Icon(
                        imageVector = TVIcons.ChevronDown,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(10.dp)
                    )
                }
            }

            SignalStageCard(
                index = 2,
                icon = TVIcons.SpeakerWave3Fill,
                tint = Color(0xFF30D158),
                title = I18n.t("Hardware Output"),
                rows = listOf(
                    I18n.t("Output Device Name") to signalPath.outputDeviceName.ifBlank { I18n.t("Built-in Speaker") },
                    I18n.t("Transition") to signalPath.transitionMode.ifBlank { "—" },
                    I18n.t("Output Port") to buildString {
                        append(signalPath.localizedOutputPortLabel)
                        if (signalPath.outputSampleRateHz > 0) {
                            append(" · %.1f kHz".format(signalPath.outputSampleRateHz / 1000.0))
                        }
                    }
                )
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}

private data class AudioOutputSummary(
    val name: String,
    val typeLabel: String,
    val isExternal: Boolean,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private fun detectAudioOutputSummary(context: Context): AudioOutputSummary {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ?: return AudioOutputSummary(I18n.t("Built-in Speaker"), I18n.t("Built-in"), false, TVIcons.SpeakerWave3Fill)
    val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val bt = devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == 26 || it.type == 27
    }
    val usb = devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE
    }
    val wired = devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
    }
    return when {
        bt != null -> AudioOutputSummary(
            name = bt.productName?.toString()?.takeIf { it.isNotBlank() } ?: "蓝牙音频",
            typeLabel = "蓝牙音频",
            isExternal = true,
            icon = TVIcons.Headphones
        )
        usb != null -> AudioOutputSummary(
            name = usb.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB DAC",
            typeLabel = "USB 音频",
            isExternal = true,
            icon = TVIcons.Headphones
        )
        wired != null -> AudioOutputSummary(
            name = "有线耳机",
            typeLabel = "有线输出",
            isExternal = true,
            icon = TVIcons.Headphones
        )
        else -> AudioOutputSummary(
            name = I18n.t("Built-in Speaker"),
            typeLabel = I18n.t("Built-in"),
            isExternal = false,
            icon = TVIcons.SpeakerWave3Fill
        )
    }
}

private fun listAvailableAudioOutputs(context: Context, current: AudioOutputSummary): List<AudioOutputSummary> {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return listOf(current)
    val result = mutableListOf<AudioOutputSummary>()
    val seen = mutableSetOf<String>()
    am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).forEach { d ->
        val item = when (d.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26, 27 -> AudioOutputSummary(
                name = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "蓝牙音频",
                typeLabel = "蓝牙音频",
                isExternal = true,
                icon = TVIcons.Headphones
            )
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> AudioOutputSummary(
                name = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB DAC",
                typeLabel = "USB 音频",
                isExternal = true,
                icon = TVIcons.Headphones
            )
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> AudioOutputSummary(
                name = "有线耳机",
                typeLabel = "有线输出",
                isExternal = true,
                icon = TVIcons.Headphones
            )
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputSummary(
                name = I18n.t("Built-in Speaker"),
                typeLabel = I18n.t("Built-in"),
                isExternal = false,
                icon = TVIcons.SpeakerWave3Fill
            )
            else -> null
        } ?: return@forEach
        if (seen.add(item.name)) result.add(item)
    }
    if (result.isEmpty()) result.add(current)
    return result
}

/**
 * 专属「音频输出」设备选择面板（与「信号路径」彻底拆分）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MobileAudioOutputPickerSheet(
    context: Context,
    currentSummary: AudioOutputSummary,
    onSyncToTV: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMobileColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val available = remember(context, currentSummary) { listAvailableAudioOutputs(context, currentSummary) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF101014)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = I18n.t("Audio Output"),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 14.dp)
            )

            // 当前正在播放设备高亮卡
            Text(
                text = I18n.t("Playing On"),
                color = Color.White.copy(alpha = 0.50f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.accent.copy(alpha = 0.16f))
                    .border(0.8.dp, colors.accent.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = currentSummary.icon,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentSummary.name,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentSummary.typeLabel,
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.5.sp
                    )
                }
                Icon(
                    imageVector = TVIcons.CheckmarkCircleFill,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = I18n.t("Available Outputs"),
                color = Color.White.copy(alpha = 0.50f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            ) {
                available.forEachIndexed { idx, device ->
                    val isCurrent = device.name == currentSummary.name
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!isCurrent) {
                                    openSystemAudioOutputPicker(context)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = device.icon,
                            contentDescription = null,
                            tint = if (isCurrent) colors.accent else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.name,
                                color = if (isCurrent) colors.accent else Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium
                            )
                            Text(
                                text = device.typeLabel,
                                color = Color.White.copy(alpha = 0.50f),
                                fontSize = 11.5.sp
                            )
                        }
                        if (isCurrent) {
                            Icon(
                                imageVector = TVIcons.Checkmark,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (idx < available.lastIndex) {
                        HorizontalDivider(
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.padding(start = 44.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable { openSystemAudioOutputPicker(context) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = I18n.t("Switch Output Device"),
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(colors.accent)
                        .clickable(onClick = onSyncToTV)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = I18n.t("Cast to Living Room TV"),
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun openSystemAudioOutputPicker(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val opened = runCatching {
            val intent = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                .setPackage("com.android.systemui")
                .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)
            context.startActivity(intent)
        }.isSuccess
        if (opened) return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val opened = runCatching { context.startActivity(Intent(Settings.Panel.ACTION_VOLUME)) }.isSuccess
        if (opened) return
    }
    val btOk = runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }.isSuccess
    if (!btOk) {
        runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
    }
}

@Composable
private fun SignalStageCard(
    index: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    rows: List<Pair<String, String>>
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tint.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            }
            Text("$index. $title", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.10f))
        )
        Spacer(Modifier.height(6.dp))
        rows.forEach { (label, value) -> SignalPathRow(label, value) }
    }
}

private fun detectCurrentAudioOutput(context: Context): String {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return "本机扬声器"
    val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val preferred = devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
    }
    return when (preferred?.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> preferred.productName?.toString()?.takeIf { it.isNotBlank() } ?: "蓝牙音频"
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> preferred.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB DAC"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "有线耳机"
        else -> "本机扬声器"
    }
}

@Composable
private fun SignalPathRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color.White.copy(alpha = 0.56f), fontSize = 13.5.sp)
        Text(
            text = value,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}
