package com.mojieniko.mygomusic.tv.ui.nowplaying

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mojieniko.mygomusic.tv.core.lyrics.LyricHighlightTier
import com.mojieniko.mygomusic.tv.core.lyrics.LyricInterludeWindow
import com.mojieniko.mygomusic.tv.core.lyrics.LyricLine
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.model.Artist
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.RepeatMode
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import com.mojieniko.mygomusic.tv.core.model.StreamInfo
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.components.TVActionPillButton
import com.mojieniko.mygomusic.tv.ui.components.TVArtworkImage
import com.mojieniko.mygomusic.tv.ui.components.TVAudioFormatBadge
import com.mojieniko.mygomusic.tv.ui.components.TVConfirmDialog
import com.mojieniko.mygomusic.tv.ui.components.TVEmptyStateCard
import com.mojieniko.mygomusic.tv.ui.components.TVGlassPillTab
import com.mojieniko.mygomusic.tv.ui.components.TVLosslessGlyph
import com.mojieniko.mygomusic.tv.ui.components.TVMetadataLinkPill
import com.mojieniko.mygomusic.tv.ui.components.TVMultiArtistPickerDialog
import com.mojieniko.mygomusic.tv.ui.components.TVTrackActionDialog
import com.mojieniko.mygomusic.tv.ui.components.TVTrackRow
import com.mojieniko.mygomusic.tv.ui.components.fadingVerticalEdges
import com.mojieniko.mygomusic.tv.ui.home.TVRoute
import com.mojieniko.mygomusic.tv.ui.theme.LocalReducedEffects
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

enum class NowPlayingPane(val labelKey: String, val icon: ImageVector) {
    COVER("Cover", TVIcons.SquareFill),
    LYRICS("Lyrics", TVIcons.QuoteBubbleFill),
    STAGE("Stage", TVIcons.Sparkles),
    QUEUE("Up Next", TVIcons.ListBullet),
    COMMENTS("Comments", TVIcons.TextBubbleFill)
}

/**
 * 律动舞台自动隐退后按键过滤白名单：
 * 仅拦截方向键与确认键用于唤醒底栏；音量+/音量-/静音、媒体键与 Back 键严格放行给系统。
 */
fun shouldConsumeStageWakeKey(key: Key): Boolean = when (key) {
    Key.DirectionUp,
    Key.DirectionDown,
    Key.DirectionLeft,
    Key.DirectionRight,
    Key.DirectionCenter,
    Key.Enter,
    Key.NumPadEnter -> true
    else -> false
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun NowPlayingScreen(
    appState: AppState,
    selectedPane: NowPlayingPane,
    isImmersive: Boolean = false,
    primaryPlayFocus: FocusRequester = remember { FocusRequester() },
    onToggleImmersive: () -> Unit = {},
    onChromeHiddenChanged: (Boolean) -> Unit = {},
    onSelectPane: (NowPlayingPane) -> Unit,
    onGoHome: () -> Unit,
    onNavigate: (TVRoute) -> Unit
) {
    val track by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val settings by appState.settings.collectAsState()
    // 对标 Apple tvOS：播放页播控/胶囊/进度/心形/底栏统一锁定用户选择的主题强调色，封面主色仅限律动舞台与背景氛围
    val accent = TVDesign.accentColor(settings.accentPreset)
    var showSignalPath by remember { mutableStateOf(false) }
    var artistPickerState by remember { mutableStateOf<Pair<List<Artist>, String?>?>(null) }
    var stageQuietCommentVisible by remember { mutableStateOf(false) }
    var swallowingWakeKey by remember { mutableStateOf<Key?>(null) }

    val openTrackArtists: (Track) -> Unit = { targetTrack ->
        val artists = targetTrack.resolvedArtistsForNavigation
        when {
            artists.size > 1 -> artistPickerState = artists to targetTrack.source
            artists.size == 1 -> onNavigate(TVRoute.ArtistDetail(artists.first(), targetTrack.source))
        }
    }

    val paneFocusRequesters = remember { NowPlayingPane.entries.associateWith { FocusRequester() } }
    val immersiveBtnFocus = remember { FocusRequester() }
    val stageStyleFocus = remember { FocusRequester() }
    var prevPane by remember { mutableStateOf(selectedPane) }

    // 仅在律动舞台视图开启 PCM FFT 频谱分析，避免其余页面占用音频线程 CPU
    DisposableEffect(selectedPane) {
        appState.player.setStageAnalysisEnabled(selectedPane == NowPlayingPane.STAGE)
        onDispose { appState.player.setStageAnalysisEnabled(false) }
    }

    // 切入律动舞台聚焦底栏「律动」；从律动舞台切回封面时安全归焦主播放键防失焦
    LaunchedEffect(selectedPane) {
        withFrameNanos { }
        if (selectedPane == NowPlayingPane.STAGE) {
            runCatching { paneFocusRequesters[NowPlayingPane.STAGE]?.requestFocus() }
        } else if (prevPane == NowPlayingPane.STAGE && selectedPane == NowPlayingPane.COVER) {
            runCatching { primaryPlayFocus.requestFocus() }
        }
        prevPane = selectedPane
    }

    // 严格对标 Apple TVNowPlayingChromePolicy：仅在「全屏沉浸态 + 律动舞台 + 播放中 + 无弹窗」时启用 6 秒自动隐退
    val canAutoHideChrome = isImmersive && selectedPane == NowPlayingPane.STAGE && isPlaying &&
        !showSignalPath && artistPickerState == null
    var lastActivityMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var chromeHidden by remember { mutableStateOf(false) }
    LaunchedEffect(canAutoHideChrome, lastActivityMs) {
        if (canAutoHideChrome) {
            chromeHidden = false
            delay(6_000L)
            chromeHidden = true
        } else {
            chromeHidden = false
        }
    }
    LaunchedEffect(chromeHidden) {
        onChromeHiddenChanged(chromeHidden)
    }
    DisposableEffect(Unit) {
        onDispose { onChromeHiddenChanged(false) }
    }

    val cur = track
    var pendingFocusPlayAfterStart by remember { mutableStateOf(false) }
    LaunchedEffect(cur != null, pendingFocusPlayAfterStart) {
        if (cur != null && pendingFocusPlayAfterStart) {
            pendingFocusPlayAfterStart = false
            withFrameNanos { }
            runCatching { primaryPlayFocus.requestFocus() }
        }
    }
    if (cur == null) {
        val homeBrowse by appState.homeBrowse.collectAsState()
        val recentTracks by appState.recentTracks.collectAsState()
        val likedTracks by appState.likedTracks.collectAsState()
        val canQuickStart = remember(homeBrowse, recentTracks, likedTracks) {
            homeBrowse?.sections?.any { !it.tracks.isNullOrEmpty() } == true ||
                recentTracks.isNotEmpty() || likedTracks.isNotEmpty()
        }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TVEmptyStateCard(
                    icon = TVIcons.MusicNote,
                    title = I18n.t("Nothing Playing"),
                    subtitle = I18n.t("Pick a song from Home, Search or Library to start listening on Android TV"),
                    accent = accent,
                    modifier = Modifier.width(520.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (canQuickStart) {
                        TVActionPillButton(I18n.t("Start Listening"), TVIcons.PlayFill, prominent = true, accent = accent) {
                            pendingFocusPlayAfterStart = true
                            appState.quickStartPlayback()
                        }
                    }
                    TVActionPillButton(I18n.t("Home"), TVIcons.HouseFill, prominent = !canQuickStart, accent = accent, onClick = onGoHome)
                }
            }
        }
        return
    }

    LaunchedEffect(cur.compositeKey) {
        appState.loadComments(cur)
    }
    LaunchedEffect(cur.compositeKey) {
        appState.syncLikedState(cur)
    }

    val chromeAlpha by animateFloatAsState(if (chromeHidden) 0f else 1f, tween(280), label = "chromeAlpha")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyUp && swallowingWakeKey == ev.key) {
                    swallowingWakeKey = null
                    return@onPreviewKeyEvent true
                }
                if (ev.type == KeyEventType.KeyDown) {
                    lastActivityMs = System.currentTimeMillis()
                    if (chromeHidden && shouldConsumeStageWakeKey(ev.key)) {
                        swallowingWakeKey = ev.key
                        chromeHidden = false
                        runCatching { paneFocusRequesters[selectedPane]?.requestFocus() }
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        if (selectedPane == NowPlayingPane.STAGE) {
            StageVisualizerCanvas(
                appState = appState,
                track = cur,
                bottomBarFocus = paneFocusRequesters.getValue(NowPlayingPane.STAGE),
                onQuietCommentVisibleChanged = { stageQuietCommentVisible = it },
                onOpenComments = { onSelectPane(NowPlayingPane.COMMENTS) }
            )
        }

        val comments by appState.comments.collectAsState()
        val queue by appState.player.queue.collectAsState()
        val lyrics by appState.player.lyrics.collectAsState()
        val hasStageFocusableCard = selectedPane == NowPlayingPane.STAGE && stageQuietCommentVisible
        val hasRightListContent = (selectedPane == NowPlayingPane.LYRICS && lyrics.isNotEmpty()) ||
            (selectedPane == NowPlayingPane.QUEUE && queue.isNotEmpty()) ||
            (selectedPane == NowPlayingPane.COMMENTS && comments.isNotEmpty())
        val episodeBackFocus = remember { FocusRequester() }
        val splitHeartFocus = remember { FocusRequester() }
        val immersiveUpTarget: FocusRequester? = when {
            selectedPane == NowPlayingPane.COVER && cur.isEpisode -> episodeBackFocus
            selectedPane == NowPlayingPane.STAGE -> if (hasStageFocusableCard) null else if (isImmersive) FocusRequester.Cancel else null
            else -> primaryPlayFocus
        }
        val bottomActiveFocus = paneFocusRequesters.getValue(selectedPane)
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedPane) {
                    NowPlayingPane.COVER -> CoverHeroPane(
                        appState = appState,
                        track = cur,
                        accent = accent,
                        isImmersive = isImmersive,
                        playBtnFocus = primaryPlayFocus,
                        bottomBarFocus = bottomActiveFocus,
                        episodeBackFocus = episodeBackFocus,
                        onShowSignal = { showSignalPath = true },
                        onOpenArtists = openTrackArtists,
                        onNavigate = onNavigate
                    )
                    NowPlayingPane.LYRICS -> SplitAnchorPane(
                        appState = appState,
                        track = cur,
                        accent = accent,
                        isImmersive = isImmersive,
                        hasRightListContent = hasRightListContent,
                        playBtnFocus = primaryPlayFocus,
                        bottomBarFocus = bottomActiveFocus,
                        heartFocus = splitHeartFocus,
                        onShowSignal = { showSignalPath = true },
                        onOpenArtists = openTrackArtists,
                        onNavigate = onNavigate
                    ) {
                        SynchronizedLyricsPane(appState, cur.compositeKey, accent, isImmersive = isImmersive, onLeftFocus = primaryPlayFocus)
                    }
                    NowPlayingPane.STAGE -> Unit
                    NowPlayingPane.QUEUE -> SplitAnchorPane(
                        appState = appState,
                        track = cur,
                        accent = accent,
                        isImmersive = isImmersive,
                        hasRightListContent = hasRightListContent,
                        playBtnFocus = primaryPlayFocus,
                        bottomBarFocus = bottomActiveFocus,
                        heartFocus = splitHeartFocus,
                        onShowSignal = { showSignalPath = true },
                        onOpenArtists = openTrackArtists,
                        onNavigate = onNavigate
                    ) {
                        QueuePane(appState, accent, isImmersive = isImmersive, onLeftFocus = primaryPlayFocus, clearLeftFocus = splitHeartFocus, onNavigate = onNavigate)
                    }
                    NowPlayingPane.COMMENTS -> SplitAnchorPane(
                        appState = appState,
                        track = cur,
                        accent = accent,
                        isImmersive = isImmersive,
                        hasRightListContent = hasRightListContent,
                        playBtnFocus = primaryPlayFocus,
                        bottomBarFocus = bottomActiveFocus,
                        heartFocus = splitHeartFocus,
                        onShowSignal = { showSignalPath = true },
                        onOpenArtists = openTrackArtists,
                        onNavigate = onNavigate
                    ) {
                        CommentsPane(appState, accent, isImmersive = isImmersive, onLeftFocus = primaryPlayFocus)
                    }
                }
            }

            // 底部居中悬浮液态玻璃模式栏（无框套框；律动页同样保留左侧全屏沉浸切换钮）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TVDesign.HorizontalInset, vertical = 8.dp)
                    .alpha(chromeAlpha)
            ) {
                CircleIconBtn(
                    icon = if (isImmersive) TVIcons.CollapseArrows else TVIcons.ExpandArrows,
                    active = isImmersive,
                    accent = accent,
                    size = 32.dp,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .focusRequester(immersiveBtnFocus)
                        .focusProperties {
                            left = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            right = paneFocusRequesters.getValue(NowPlayingPane.COVER)
                            if (immersiveUpTarget != null) up = immersiveUpTarget
                        },
                    onClick = onToggleImmersive
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .focusProperties {
                            enter = { paneFocusRequesters[selectedPane] ?: FocusRequester.Default }
                        }
                        .focusGroup()
                        .clip(CircleShape)
                        .background(TVDesign.GlassCapsuleFill)
                        .border(0.6.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        .padding(3.5.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    NowPlayingPane.entries.forEach { pane ->
                        TVGlassPillTab(
                            title = I18n.t(pane.labelKey),
                            icon = pane.icon,
                            selected = (pane == selectedPane),
                            accent = accent,
                            modifier = Modifier
                                .focusRequester(paneFocusRequesters.getValue(pane))
                                .focusProperties {
                                    down = FocusRequester.Cancel
                                    val paneUpTarget: FocusRequester? = when (selectedPane) {
                                        NowPlayingPane.COVER -> if (cur.isEpisode) episodeBackFocus else primaryPlayFocus
                                        NowPlayingPane.LYRICS, NowPlayingPane.QUEUE, NowPlayingPane.COMMENTS -> when {
                                            pane == NowPlayingPane.COVER || pane == NowPlayingPane.LYRICS -> primaryPlayFocus
                                            hasRightListContent -> null
                                            else -> primaryPlayFocus
                                        }
                                        NowPlayingPane.STAGE -> if (isImmersive && !hasStageFocusableCard) FocusRequester.Cancel else null
                                    }
                                    if (paneUpTarget != null) {
                                        up = paneUpTarget
                                    }
                                    if (pane == NowPlayingPane.entries.first()) {
                                        left = immersiveBtnFocus
                                    }
                                    if (pane == NowPlayingPane.entries.last()) {
                                        right = if (selectedPane == NowPlayingPane.STAGE) stageStyleFocus else FocusRequester.Cancel
                                    }
                                },
                            onClick = { onSelectPane(pane) }
                        )
                    }
                }
                if (selectedPane == NowPlayingPane.STAGE) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .clip(CircleShape)
                            .background(TVDesign.GlassCapsuleFill)
                            .border(0.6.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                            .padding(3.dp)
                    ) {
                        TVGlassPillTab(
                            title = I18n.t(settings.stageStyle.labelKey),
                            icon = TVIcons.WandAndStars,
                            selected = false,
                            accent = accent,
                            modifier = Modifier
                                .focusRequester(stageStyleFocus)
                                .focusProperties {
                                    left = paneFocusRequesters.getValue(NowPlayingPane.COMMENTS)
                                    right = FocusRequester.Cancel
                                    down = FocusRequester.Cancel
                                    if (isImmersive && !hasStageFocusableCard) up = FocusRequester.Cancel
                                }
                        ) {
                            val all = StageStyle.entries
                            val next = all[(all.indexOf(settings.stageStyle) + 1) % all.size]
                            appState.updateSettings { it.copy(stageStyle = next) }
                        }
                    }
                }
            }
        }
    }

    if (showSignalPath) {
        val sourceName = appState.sourceForId(cur.source)?.info()?.name ?: appState.activeSource.info().name
        val curStream by appState.player.currentStream.collectAsState()
        SignalPathDialog(
            info = appState.player.currentAudioSignalPath(sourceName, refreshOutput = true),
            stream = curStream,
            track = cur,
            accent = accent,
            onDismiss = { showSignalPath = false }
        )
    }

    artistPickerState?.let { (artists, srcId) ->
        TVMultiArtistPickerDialog(
            artists = artists,
            accent = accent,
            onSelect = { ar -> onNavigate(TVRoute.ArtistDetail(ar, srcId)) },
            onDismiss = { artistPickerState = null }
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CoverHeroPane(
    appState: AppState,
    track: Track,
    accent: Color,
    isImmersive: Boolean = false,
    playBtnFocus: FocusRequester,
    bottomBarFocus: FocusRequester,
    episodeBackFocus: FocusRequester,
    onShowSignal: () -> Unit,
    onOpenArtists: (Track) -> Unit,
    onNavigate: (TVRoute) -> Unit
) {
    val isPlaying by appState.player.isPlaying.collectAsState()
    val isLoading by appState.player.isLoading.collectAsState()
    val shuffle by appState.player.shuffle.collectAsState()
    val repeat by appState.player.repeatMode.collectAsState()
    val errMsg by appState.player.errorMessage.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val isLiked = likedMap[track.compositeKey] == true
    val coverScale by animateFloatAsState(
        if (isPlaying) 1f else 0.92f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "coverScale"
    )
    val glowAlpha by animateFloatAsState(if (isPlaying) 0.34f else 0.12f, tween(500), label = "coverGlow")
    val scope = rememberCoroutineScope()
    val progressFocus = remember { FocusRequester() }
    val badgeFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val artistFocus = remember { FocusRequester() }
    val albumFocus = remember { FocusRequester() }
    val heartFocus = remember { FocusRequester() }
    val shuffleFocus = remember { FocusRequester() }
    val prevFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val repeatFocus = remember { FocusRequester() }
    val episodeFwdFocus = remember { FocusRequester() }
    val hasArtists = track.resolvedArtistsForNavigation.isNotEmpty()
    val hasAlbumLink = track.album.name.isNotBlank() && track.album.id.isNotBlank()
    val hasError = !errMsg.isNullOrBlank()
    val topDownTarget = if (hasError) retryFocus else progressFocus
    val transportDownTarget = if (track.isEpisode) episodeBackFocus else bottomBarFocus

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TVDesign.HorizontalInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(48.dp)
    ) {
        val coverSize = if (isImmersive) 288.dp else 264.dp
        val glowBoxSize = if (isImmersive) 326.dp else 300.dp
        // 左侧带主色呼吸光晕的影院级大封面
        Box(
            modifier = Modifier.size(glowBoxSize),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.52f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = glowAlpha), accent.copy(alpha = glowAlpha * 0.25f), Color.Transparent),
                        center = center,
                        radius = r
                    ),
                    radius = r,
                    center = center
                )
            }
            TVArtworkImage(
                track.album.imageUrl,
                size = coverSize,
                cornerRadius = 20.dp,
                modifier = Modifier
                    .scale(coverScale)
                    .shadow(28.dp, RoundedCornerShape(20.dp))
                    .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    track.name,
                    color = Color.White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    lineHeight = 33.sp,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val artists = track.resolvedArtistsForNavigation
                    val artistLabel = track.artistNames.ifBlank {
                        appState.sourceForId(track.source)?.info()?.name ?: appState.activeSource.info().name
                    }
                    if (hasArtists) {
                        TVMetadataLinkPill(
                            title = artistLabel,
                            icon = TVIcons.PersonFill,
                            tint = accent,
                            modifier = Modifier
                                .widthIn(max = 220.dp)
                                .focusRequester(artistFocus)
                                .focusProperties {
                                    left = FocusRequester.Cancel
                                    right = if (hasAlbumLink) albumFocus else heartFocus
                                    down = topDownTarget
                                    if (isImmersive) up = FocusRequester.Cancel
                                }
                        ) {
                            onOpenArtists(track)
                        }
                    } else {
                        Text(artistLabel, color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                    }
                    if (track.album.name.isNotBlank()) {
                        if (hasAlbumLink) {
                            TVMetadataLinkPill(
                                title = track.album.name,
                                icon = TVIcons.OpticalDisc,
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier
                                    .widthIn(max = 240.dp)
                                    .focusRequester(albumFocus)
                                    .focusProperties {
                                        left = if (hasArtists) artistFocus else FocusRequester.Cancel
                                        right = heartFocus
                                        down = topDownTarget
                                        if (isImmersive) up = FocusRequester.Cancel
                                    }
                            ) {
                                onNavigate(TVRoute.AlbumDetail(track.album, track.source))
                            }
                        } else {
                            Text(
                                track.album.name,
                                color = Color.White.copy(alpha = 0.54f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 240.dp)
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    CircleIconBtn(
                        if (isLiked) TVIcons.HeartFill else TVIcons.Heart,
                        isLiked,
                        accent,
                        38.dp,
                        modifier = Modifier
                            .focusRequester(heartFocus)
                            .focusProperties {
                                left = when {
                                    hasAlbumLink -> albumFocus
                                    hasArtists -> artistFocus
                                    else -> FocusRequester.Cancel
                                }
                                right = FocusRequester.Cancel
                                down = topDownTarget
                                if (isImmersive) up = FocusRequester.Cancel
                            }
                    ) {
                        scope.launch { appState.toggleLike(track) }
                    }
                }
            }

            if (!errMsg.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x33F55B3D))
                        .border(1.dp, Color(0x55F55B3D), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(TVIcons.Warning, contentDescription = null, tint = Color(0xFFFFBC42), modifier = Modifier.size(18.dp))
                    Text(errMsg.orEmpty(), color = Color.White.copy(alpha = 0.94f), fontSize = 12.sp, maxLines = 2, modifier = Modifier.weight(1f))
                    TVActionPillButton(
                        I18n.t("Retry"),
                        prominent = true,
                        accent = accent,
                        modifier = Modifier
                            .focusRequester(retryFocus)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                up = if (hasAlbumLink) albumFocus else if (hasArtists) artistFocus else heartFocus
                                if (appState.player.orderedQueue.size <= 1) right = FocusRequester.Cancel
                                down = progressFocus
                            }
                    ) {
                        appState.player.retryCurrentTrack()
                    }
                    if (appState.player.orderedQueue.size > 1) {
                        TVActionPillButton(
                            I18n.t("Next"),
                            prominent = false,
                            accent = accent,
                            modifier = Modifier.focusProperties {
                                right = FocusRequester.Cancel
                                up = if (hasAlbumLink) albumFocus else if (hasArtists) artistFocus else heartFocus
                                down = progressFocus
                            }
                        ) {
                            appState.player.next()
                        }
                    }
                }
            }

            InteractiveProgressBar(
                appState = appState,
                track = track,
                accent = accent,
                onShowSignal = onShowSignal,
                compact = false,
                badgeDownFocus = playBtnFocus,
                progressFocus = progressFocus,
                badgeFocus = badgeFocus,
                progressUpFocus = when {
                    hasError -> retryFocus
                    hasArtists -> artistFocus
                    hasAlbumLink -> albumFocus
                    else -> heartFocus
                }
            )

            // 严格 5 键镜像对称播控（显式双向串联，按上键精准落无损徽标）
            Row(
                modifier = Modifier.fillMaxWidth().focusGroup(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleIconBtn(
                        TVIcons.Shuffle, shuffle, accent, 42.dp,
                        modifier = Modifier
                            .focusRequester(shuffleFocus)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = prevFocus
                                up = badgeFocus
                                down = transportDownTarget
                            }
                    ) { appState.player.toggleShuffle() }
                    CircleIconBtn(
                        TVIcons.BackwardFill, false, accent, 42.dp,
                        modifier = Modifier
                            .focusRequester(prevFocus)
                            .focusProperties {
                                left = shuffleFocus
                                right = playBtnFocus
                                up = badgeFocus
                                down = transportDownTarget
                            }
                    ) { appState.player.previous() }
                    PrimaryPlayBtn(
                        isPlaying = isPlaying,
                        isLoading = isLoading,
                        accent = accent,
                        size = 56.dp,
                        modifier = Modifier
                            .focusRequester(playBtnFocus)
                            .focusProperties {
                                left = prevFocus
                                right = nextFocus
                                up = badgeFocus
                                down = transportDownTarget
                            }
                    ) { appState.player.togglePlay() }
                    CircleIconBtn(
                        TVIcons.ForwardFill, false, accent, 42.dp,
                        modifier = Modifier
                            .focusRequester(nextFocus)
                            .focusProperties {
                                left = playBtnFocus
                                right = repeatFocus
                                up = badgeFocus
                                down = transportDownTarget
                            }
                    ) { appState.player.next() }
                    CircleIconBtn(
                        if (repeat == RepeatMode.ONE) TVIcons.Repeat1 else TVIcons.Repeat,
                        repeat != RepeatMode.OFF,
                        accent,
                        42.dp,
                        modifier = Modifier
                            .focusRequester(repeatFocus)
                            .focusProperties {
                                left = nextFocus
                                right = FocusRequester.Cancel
                                up = badgeFocus
                                down = transportDownTarget
                            }
                    ) { appState.player.cycleRepeat() }
                }
            }

            if (track.isEpisode) {
                val dur = appState.player.durationSec.collectAsState().value.let { if (it > 0) it else track.durationSeconds }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                ) {
                    TVActionPillButton(
                        "-15s",
                        TVIcons.GoBackward15,
                        prominent = false,
                        accent = accent,
                        modifier = Modifier
                            .focusRequester(episodeBackFocus)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = episodeFwdFocus
                                up = playBtnFocus
                                down = bottomBarFocus
                            }
                    ) {
                        appState.player.seek((appState.player.livePlaybackPosition() - 15.0).coerceAtLeast(0.0))
                    }
                    TVActionPillButton(
                        "+30s",
                        TVIcons.GoForward30,
                        prominent = false,
                        accent = accent,
                        modifier = Modifier
                            .focusRequester(episodeFwdFocus)
                            .focusProperties {
                                left = episodeBackFocus
                                right = FocusRequester.Cancel
                                up = playBtnFocus
                                down = bottomBarFocus
                            }
                    ) {
                        appState.player.seek((appState.player.livePlaybackPosition() + 30.0).coerceAtMost(dur))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SplitAnchorPane(
    appState: AppState,
    track: Track,
    accent: Color,
    isImmersive: Boolean = false,
    hasRightListContent: Boolean = true,
    playBtnFocus: FocusRequester,
    bottomBarFocus: FocusRequester,
    heartFocus: FocusRequester = remember { FocusRequester() },
    onShowSignal: () -> Unit,
    onOpenArtists: (Track) -> Unit,
    onNavigate: (TVRoute) -> Unit,
    content: @Composable () -> Unit
) {
    val isPlaying by appState.player.isPlaying.collectAsState()
    val isLoading by appState.player.isLoading.collectAsState()
    val errMsg by appState.player.errorMessage.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val isLiked = likedMap[track.compositeKey] == true
    val coverScale by animateFloatAsState(if (isPlaying) 1f else 0.94f, spring(dampingRatio = 0.8f), label = "splitCoverScale")
    val scope = rememberCoroutineScope()
    val progressFocus = remember { FocusRequester() }
    val badgeFocus = remember { FocusRequester() }
    val prevFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val artistFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val hasArtists = track.resolvedArtistsForNavigation.isNotEmpty()
    val hasError = !errMsg.isNullOrBlank()
    val topRowDownTarget = if (hasError) retryFocus else progressFocus

    val anchorWidth = if (isImmersive) 220.dp else 202.dp
    val colWidth = if (isImmersive) 246.dp else 228.dp

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = TVDesign.HorizontalInset,
                end = TVDesign.HorizontalInset,
                top = if (isImmersive) 14.dp else 8.dp,
                bottom = 8.dp
            ),
        horizontalArrangement = Arrangement.spacedBy(26.dp)
    ) {
        Column(
            modifier = Modifier
                .width(colWidth)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            TVArtworkImage(
                track.album.imageUrl,
                size = anchorWidth,
                cornerRadius = 16.dp,
                modifier = Modifier
                    .scale(coverScale)
                    .shadow(22.dp, RoundedCornerShape(16.dp))
                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            )
            Spacer(Modifier.height(14.dp))
            // 严格双基准线对齐（1:1 对标 Apple TV：歌名独占全宽，下一行左歌手胶囊与右心形同轴水平居中）
            Column(
                modifier = Modifier.width(anchorWidth),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    track.name,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val artists = track.resolvedArtistsForNavigation
                    val artistLabel = track.artistNames.ifBlank {
                        appState.sourceForId(track.source)?.info()?.name ?: appState.activeSource.info().name
                    }
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (hasArtists) {
                            TVMetadataLinkPill(
                                title = artistLabel,
                                tint = Color.White.copy(alpha = 0.80f),
                                compact = true,
                                modifier = Modifier
                                    .focusRequester(artistFocus)
                                    .focusProperties {
                                        left = FocusRequester.Cancel
                                        right = heartFocus
                                        down = topRowDownTarget
                                        if (isImmersive) up = FocusRequester.Cancel
                                    }
                            ) {
                                onOpenArtists(track)
                            }
                        } else {
                            Text(
                                artistLabel,
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    CircleIconBtn(
                        if (isLiked) TVIcons.HeartFill else TVIcons.Heart,
                        isLiked,
                        accent,
                        30.dp,
                        modifier = Modifier
                            .focusRequester(heartFocus)
                            .focusProperties {
                                left = if (hasArtists) artistFocus else FocusRequester.Cancel
                                if (!hasRightListContent) right = FocusRequester.Cancel
                                down = topRowDownTarget
                                if (isImmersive) up = FocusRequester.Cancel
                            }
                    ) {
                        scope.launch { appState.toggleLike(track) }
                    }
                }
            }
            if (hasError) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .width(anchorWidth)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x33F55B3D))
                        .border(0.8.dp, Color(0x55F55B3D), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(TVIcons.Warning, contentDescription = null, tint = Color(0xFFFFBC42), modifier = Modifier.size(13.dp))
                    Text(
                        errMsg.orEmpty(),
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    CompactRetryChip(
                        accent = accent,
                        modifier = Modifier
                            .focusRequester(retryFocus)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                if (!hasRightListContent) right = FocusRequester.Cancel
                                up = if (hasArtists) artistFocus else heartFocus
                                down = progressFocus
                            }
                    ) { appState.player.retryCurrentTrack() }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(modifier = Modifier.width(anchorWidth)) {
                InteractiveProgressBar(
                    appState = appState,
                    track = track,
                    accent = accent,
                    onShowSignal = onShowSignal,
                    compact = true,
                    badgeDownFocus = playBtnFocus,
                    progressFocus = progressFocus,
                    badgeFocus = badgeFocus,
                    progressUpFocus = if (hasError) retryFocus else if (hasArtists) artistFocus else heartFocus,
                    badgeRightCancel = !hasRightListContent
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconBtn(
                    TVIcons.BackwardFill, false, accent, 34.dp,
                    modifier = Modifier
                        .focusRequester(prevFocus)
                        .focusProperties {
                            left = FocusRequester.Cancel
                            right = playBtnFocus
                            up = badgeFocus
                            down = bottomBarFocus
                        }
                ) { appState.player.previous() }
                PrimaryPlayBtn(
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    accent = accent,
                    size = 44.dp,
                    modifier = Modifier
                        .focusRequester(playBtnFocus)
                        .focusProperties {
                            left = prevFocus
                            right = nextFocus
                            up = badgeFocus
                            down = bottomBarFocus
                        }
                ) { appState.player.togglePlay() }
                CircleIconBtn(
                    TVIcons.ForwardFill, false, accent, 34.dp,
                    modifier = Modifier
                        .focusRequester(nextFocus)
                        .focusProperties {
                            left = playBtnFocus
                            if (!hasRightListContent) right = FocusRequester.Cancel
                            up = badgeFocus
                            down = bottomBarFocus
                        }
                ) { appState.player.next() }
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            content()
        }
    }
}

@Composable
private fun CompactRetryChip(
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Text(
        I18n.t("Retry"),
        color = if (focused) Color.Black else accent,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(CircleShape)
            .background(if (focused) Color.White else accent.copy(alpha = 0.16f))
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 7.dp, vertical = 2.5.dp)
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun InteractiveProgressBar(
    appState: AppState,
    track: Track,
    accent: Color,
    onShowSignal: () -> Unit,
    compact: Boolean = false,
    badgeDownFocus: FocusRequester? = null,
    progressFocus: FocusRequester = remember { FocusRequester() },
    badgeFocus: FocusRequester = remember { FocusRequester() },
    progressUpFocus: FocusRequester? = null,
    badgeRightCancel: Boolean = false
) {
    val pos by appState.player.positionSec.collectAsState()
    val durState by appState.player.durationSec.collectAsState()
    val stream by appState.player.currentStream.collectAsState()
    val sr by appState.player.activeSampleRateHz.collectAsState()
    val bd by appState.player.activeBitDepth.collectAsState()
    val codec by appState.player.activeCodec.collectAsState()
    val dur = if (durState > 0) durState else track.durationSeconds.coerceAtLeast(1.0)
    val ratio = (pos / dur).coerceIn(0.0, 1.0).toFloat()
    val sourceName = remember(track.source) {
        appState.sourceForId(track.source)?.info()?.name ?: appState.activeSource.info().name
    }
    val signalPath = remember(track.source, sourceName, stream, sr, bd, codec) {
        appState.player.currentAudioSignalPath(sourceName, refreshOutput = false)
    }
    var focused by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 6.dp)) {
        Box(
            modifier = Modifier.fillMaxWidth().height(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (focused) 10.dp else 6.dp)
                    .focusRequester(progressFocus)
                    .focusProperties {
                        down = badgeFocus
                        if (progressUpFocus != null) up = progressUpFocus
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                    .shadow(if (focused) 8.dp else 0.dp, CircleShape, ambientColor = Color.White, spotColor = Color.White)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (focused) 0.28f else 0.18f))
                    .onFocusChanged { focused = it.isFocused || it.hasFocus }
                    .onPreviewKeyEvent { ev ->
                        if (focused && ev.type == KeyEventType.KeyDown) {
                            when (ev.key) {
                                Key.DirectionLeft -> { appState.player.seek((appState.player.livePlaybackPosition() - 10.0).coerceAtLeast(0.0)); true }
                                Key.DirectionRight -> { appState.player.seek((appState.player.livePlaybackPosition() + 10.0).coerceAtMost(dur)); true }
                                else -> false
                            }
                        } else false
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { appState.player.togglePlay() }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                if (focused) listOf(Color.White, Color.White)
                                else listOf(Color.White.copy(alpha = 0.95f), accent.copy(alpha = 0.92f))
                            )
                        )
                )
            }
        }
        // 聚焦进度条时保留左右已播/剩余时间并提亮纯白（杜绝盲拖），仅将中段徽标原位替换为快进提示
        val badgeHorizontalReserve = if (compact) (if (dur >= 3600.0) 48.dp else 38.dp) else 52.dp
        val timeColor = if (focused) Color.White else Color.White.copy(alpha = 0.66f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 22.dp else 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    TVDesign.formatDuration(pos),
                    color = timeColor,
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    style = TVDesign.TabularTextStyle
                )
                Text(
                    "-${TVDesign.formatDuration((dur - pos).coerceAtLeast(0.0))}",
                    color = timeColor,
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    style = TVDesign.TabularTextStyle
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = badgeHorizontalReserve)
                    .alpha(if (focused) 0f else 1f)
            ) {
                TVAudioFormatBadge(
                    signalPath = signalPath,
                    stream = stream,
                    compact = compact,
                    modifier = Modifier
                        .focusRequester(badgeFocus)
                        .focusProperties {
                            up = progressFocus
                            left = FocusRequester.Cancel
                            if (!compact || badgeRightCancel) right = FocusRequester.Cancel
                            if (badgeDownFocus != null) down = badgeDownFocus
                        },
                    onClick = onShowSignal
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = focused,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(140))
            ) {
                Text(
                    text = if (compact) I18n.t("◀ -10s · +10s ▶") else I18n.t("Seek Hint"),
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = if (compact) 9.5.sp else 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(horizontal = badgeHorizontalReserve)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SynchronizedLyricsPane(
    appState: AppState,
    trackKey: String,
    accent: Color,
    isImmersive: Boolean = false,
    onLeftFocus: FocusRequester
) {
    val lines by appState.player.lyrics.collectAsState()
    val loaded by appState.player.lyricsLoaded.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val fallbackPos by appState.player.positionSec.collectAsState()
    val reducedEffects = LocalReducedEffects.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current

    // 帧位置状态不下沉到顶层读取，消除非当前行每秒 60 次全树重组风暴
    val livePosState = remember(trackKey) { mutableDoubleStateOf(appState.player.livePlaybackPosition()) }
    LaunchedEffect(fallbackPos, isPlaying) {
        val fresh = appState.player.livePlaybackPosition()
        if (!isPlaying || abs(fresh - livePosState.doubleValue) > 0.35) {
            livePosState.doubleValue = fresh
        }
    }
    LaunchedEffect(isPlaying, trackKey) {
        livePosState.doubleValue = appState.player.livePlaybackPosition()
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                livePosState.doubleValue = appState.player.livePlaybackPosition()
            }
        }
    }

    val curIdx by remember(lines, livePosState) {
        derivedStateOf { LyricsEngine.index(lines, livePosState.doubleValue) }
    }
    val interlude by remember(lines, livePosState) {
        derivedStateOf {
            val idx = LyricsEngine.index(lines, livePosState.doubleValue)
            LyricsEngine.activeInterlude(lines, livePosState.doubleValue, idx)
        }
    }

    if (lines.isEmpty()) {
        if (!loaded) {
            LyricsSkeletonView(accent = accent)
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    I18n.t("No lyrics. Enjoy the music."),
                    color = Color.White.copy(alpha = 0.48f),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val anchorOffsetPx = remember(maxHeight, density) {
            with(density) { (maxHeight * 0.34f).toPx().toInt() }
        }
        val hasIntroSlot = lines.firstOrNull()?.at?.let { it >= 2.2 } == true
        var hasInitialScrolled by remember(trackKey, lines.size) { mutableStateOf(false) }
        var isUserBrowsingLyrics by remember(trackKey) { mutableStateOf(false) }

        LaunchedEffect(curIdx, lines.size, hasIntroSlot, isUserBrowsingLyrics) {
            if (isUserBrowsingLyrics) return@LaunchedEffect
            if (curIdx >= 0 && curIdx < lines.size) {
                val targetIndex = if (hasIntroSlot) curIdx + 1 else curIdx
                if (!hasInitialScrolled) {
                    hasInitialScrolled = true
                    listState.scrollToItem(targetIndex, scrollOffset = -anchorOffsetPx)
                } else {
                    listState.animateScrollToItem(targetIndex, scrollOffset = -anchorOffsetPx)
                }
            } else if (hasIntroSlot) {
                if (!hasInitialScrolled) {
                    hasInitialScrolled = true
                    listState.scrollToItem(0, scrollOffset = -anchorOffsetPx)
                } else {
                    listState.animateScrollToItem(0, scrollOffset = -anchorOffsetPx)
                }
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 54.dp, bottom = 220.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { isUserBrowsingLyrics = it.hasFocus }
                .fadingVerticalEdges(topFraction = 0.11f, bottomFraction = 0.16f, enabled = !reducedEffects)
        ) {
            if (hasIntroSlot) {
                item(key = "intro-interlude") {
                    val showIntro = interlude?.insertAfterLineIndex == -1
                    LyricsInterludeDotsRow(
                        window = if (showIntro) interlude else null,
                        isVisible = showIntro,
                        positionProvider = { livePosState.doubleValue }
                    )
                }
            }

            itemsIndexed(lines, key = { idx, l -> "$idx-${l.id}" }) { idx, line ->
                val isCredit = remember(line.text) { LyricsEngine.isCredit(line.text) }
                val pres = LyricsEngine.linePresentation(idx, curIdx, isCredit)
                val showGapAfter = idx + 1 < lines.size && lines[idx + 1].at - line.end >= 4.0
                val isGapActive = showGapAfter && interlude?.insertAfterLineIndex == idx

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LyricLineRow(
                        line = line,
                        isCurrent = (pres.tier == LyricHighlightTier.CURRENT),
                        isNear = (pres.tier == LyricHighlightTier.NEAR1),
                        targetScale = pres.scale.toFloat(),
                        targetPrimaryAlpha = pres.primaryOpacity.toFloat(),
                        targetTransAlpha = pres.translationOpacity.toFloat(),
                        targetBlurDp = pres.blurRadius.toFloat(),
                        isFirstItem = (idx == 0 && !hasIntroSlot),
                        isImmersive = isImmersive,
                        isCredit = isCredit,
                        livePosProvider = { livePosState.doubleValue },
                        accent = accent,
                        onLeftFocus = onLeftFocus,
                        onSeek = { appState.player.seek(line.at) }
                    )

                    if (showGapAfter) {
                        LyricsInterludeDotsRow(
                            window = if (isGapActive) interlude else null,
                            isVisible = isGapActive,
                            positionProvider = { livePosState.doubleValue }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsSkeletonView(accent: Color) {
    val transition = rememberInfiniteTransition(label = "lyricSkel")
    val pulse by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), AnimRepeatMode.Reverse),
        label = "lyricSkelPulse"
    )
    Column(
        modifier = Modifier.fillMaxSize().padding(top = 80.dp, start = 14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        val widths = listOf(0.56f, 0.78f, 0.44f, 0.68f, 0.36f)
        widths.forEachIndexed { i, w ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(w)
                    .height(if (i == 1) 26.dp else 20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (i == 1) accent.copy(alpha = pulse * 1.2f)
                        else Color.White.copy(alpha = pulse)
                    )
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            I18n.t("Loading lyrics…"),
            color = Color.White.copy(alpha = 0.46f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun LyricsInterludeDotsRow(
    window: LyricInterludeWindow?,
    isVisible: Boolean,
    positionProvider: () -> Double
) {
    val targetH = if (isVisible) 26f else 0f
    val heightFactor by animateFloatAsState(targetH, tween(220), label = "interludeH")
    if (heightFactor <= 0.5f) return

    val position = if (isVisible) positionProvider() else 0.0
    val progress = if (window != null) {
        val span = max(0.1, window.to - window.from)
        ((position - window.from) / span).coerceIn(0.0, 1.0)
    } else 0.0
    val tailScale = if (window != null) {
        val rem = max(0.0, window.to - position)
        if (rem < 0.45) max(0.65, rem / 0.45).toFloat() else 1f
    } else 1f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightFactor.dp)
            .padding(horizontal = 14.dp)
            .alpha((heightFactor / 26f).coerceIn(0f, 1f)),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { idx ->
            val lit = (progress * 3.0 - idx.toDouble()).coerceIn(0.0, 1.0).toFloat()
            val pulse = (0.90 + 0.20 * (0.5 + 0.5 * sin(position * 3.6 - idx * 0.85))).toFloat()
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .scale(pulse * tailScale)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f + 0.68f * lit))
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveLyricWordFlow(
    line: LyricLine,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    livePosProvider: () -> Double,
    accent: Color
) {
    val livePos = livePosProvider()
    val reducedEffects = LocalReducedEffects.current
    val baseStyle = TVDesign.cleanTextStyle(
        LocalTextStyle.current,
        fontSize = fontSize,
        fontWeight = fontWeight,
        lineHeight = 34.sp
    )
    val words = remember(line.id) { LyricsEngine.displayWords(line) }
    if (words.size > 120) {
        Text(
            line.text,
            color = Color.White,
            style = baseStyle
        )
        return
    }
    FlowRow(
        horizontalArrangement = Arrangement.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        words.forEach { word ->
            val motion = LyricsEngine.wordMotion(word, livePos)
            val wipe = motion.wipeProgress.toFloat().coerceIn(0f, 1f)
            val glow = motion.glowIntensity.toFloat().coerceIn(0f, 1f)
            // 仅保留极克制的垂直轻抬，取消单字 scaleX/Y 缩放，彻底消除邻字碰撞与整行抖动
            val liftDp = if (reducedEffects) 0f else (motion.liftY * 0.7).toFloat().coerceIn(-1.2f, 0f)
            val coreText = remember(word.text) { word.text.trimEnd(' ') }
            val hasTrailingSpace = word.text.length > coreText.length

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (coreText.isNotEmpty()) {
                    if (wipe <= 0.001f) {
                        Text(
                            coreText,
                            color = Color.White.copy(alpha = 0.34f),
                            style = baseStyle
                        )
                    } else if (wipe >= 0.999f) {
                        val litStyle = if (glow > 0.05f && !reducedEffects) {
                            baseStyle.copy(
                                shadow = Shadow(
                                    color = accent.copy(alpha = 0.28f * glow),
                                    offset = Offset.Zero,
                                    blurRadius = 10f
                                )
                            )
                        } else baseStyle
                        Text(
                            coreText,
                            color = Color.White,
                            style = litStyle,
                            modifier = if (liftDp != 0f) Modifier.graphicsLayer {
                                translationY = liftDp.dp.toPx()
                            } else Modifier
                        )
                    } else {
                        // 底层灰字与顶层白字 100% 共用完全相同的 baseStyle（零重影、零基线偏移）
                        val feather = 0.24f
                        val lead = (wipe * (1f + feather) - feather).coerceIn(0f, 1f)
                        val tail = (lead + feather).coerceIn(lead + 0.001f, 1f)
                        Box(
                            modifier = if (liftDp != 0f) Modifier.graphicsLayer {
                                translationY = liftDp.dp.toPx()
                            } else Modifier
                        ) {
                            Text(
                                coreText,
                                color = Color.White.copy(alpha = 0.34f),
                                style = baseStyle
                            )
                            Text(
                                coreText,
                                color = Color.White,
                                style = baseStyle,
                                modifier = Modifier
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = Brush.horizontalGradient(
                                                0f to Color.Black,
                                                lead to Color.Black,
                                                tail to Color.Transparent,
                                                1f to Color.Transparent
                                            ),
                                            blendMode = BlendMode.DstIn
                                        )
                                    }
                            )
                        }
                    }
                }
                if (hasTrailingSpace) {
                    Spacer(Modifier.width(5.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun LyricLineRow(
    line: LyricLine,
    isCurrent: Boolean,
    isNear: Boolean,
    targetScale: Float,
    targetPrimaryAlpha: Float,
    targetTransAlpha: Float,
    targetBlurDp: Float = 0f,
    isFirstItem: Boolean = false,
    isImmersive: Boolean = false,
    isCredit: Boolean,
    livePosProvider: () -> Double,
    accent: Color,
    onLeftFocus: FocusRequester,
    onSeek: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val reducedEffects = LocalReducedEffects.current
    val scale by animateFloatAsState(
        if (focused) 1.03f else targetScale,
        spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "lyricScale"
    )
    val primaryAlpha = if (focused) 1f else targetPrimaryAlpha
    val transAlpha = if (focused) 0.88f else targetTransAlpha
    val fontSize = 24.sp
    val fontWeight = if (isCredit) FontWeight.Medium else FontWeight.Bold
    val inactiveStyle = TVDesign.cleanTextStyle(
        LocalTextStyle.current,
        fontSize = fontSize,
        fontWeight = if (isNear) FontWeight.Bold else FontWeight.SemiBold,
        lineHeight = 32.sp
    )
    val applyBlur = !focused && !reducedEffects && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && targetBlurDp > 0.1f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusProperties {
                left = onLeftFocus
                right = FocusRequester.Cancel
                if (isImmersive && isFirstItem) up = FocusRequester.Cancel
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .then(if (applyBlur) Modifier.blur(targetBlurDp.dp) else Modifier)
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onSeek
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (isCurrent) {
            ActiveLyricWordFlow(
                line = line,
                fontSize = fontSize,
                fontWeight = fontWeight,
                livePosProvider = livePosProvider,
                accent = accent
            )
        } else {
            Text(
                line.text,
                color = Color.White.copy(alpha = primaryAlpha),
                style = inactiveStyle
            )
        }

        if (line.translation.isNotBlank()) {
            Text(
                line.translation,
                color = Color.White.copy(alpha = transAlpha),
                fontSize = if (isCurrent) 14.sp else 12.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun QueuePane(
    appState: AppState,
    accent: Color,
    isImmersive: Boolean = false,
    onLeftFocus: FocusRequester,
    clearLeftFocus: FocusRequester = onLeftFocus,
    onNavigate: (TVRoute) -> Unit
) {
    val queue = appState.player.orderedQueue
    val curOrderIdx by appState.player.currentOrderIndex.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val reducedEffects = LocalReducedEffects.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var showClearConfirm by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<Pair<Int, Track>?>(null) }

    // 打开待播清单时自动定位到当前播放曲目附近
    LaunchedEffect(Unit) {
        if (curOrderIdx > 1 && curOrderIdx < queue.size) {
            listState.scrollToItem((curOrderIdx - 1).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${I18n.t("Up Next")} · ${queue.size}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (queue.size > 1) {
                TVActionPillButton(
                    I18n.t("Clear Queue"),
                    TVIcons.Trash,
                    prominent = false,
                    accent = accent,
                    modifier = Modifier.focusProperties {
                        left = clearLeftFocus
                        right = FocusRequester.Cancel
                        if (isImmersive) up = FocusRequester.Cancel
                    }
                ) {
                    showClearConfirm = true
                }
            }
        }
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 32.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().fadingVerticalEdges(0.02f, 0.08f, enabled = !reducedEffects)
        ) {
            itemsIndexed(queue, key = { idx, tr -> "q-$idx-${tr.compositeKey}" }) { idx, tr ->
                TVTrackRow(
                    track = tr,
                    index = idx,
                    isCurrent = (idx == curOrderIdx),
                    isPlaying = isPlaying,
                    isLiked = likedMap[tr.compositeKey] == true,
                    accent = accent,
                    modifier = Modifier.focusProperties {
                        left = onLeftFocus
                        right = FocusRequester.Cancel
                        if (isImmersive && idx == 0 && queue.size <= 1) up = FocusRequester.Cancel
                    },
                    onLongClick = { menuTarget = idx to tr }
                ) {
                    appState.player.jumpToOrderIndex(idx)
                }
            }
        }
    }

    if (showClearConfirm) {
        TVConfirmDialog(
            title = I18n.t("Clear Queue"),
            message = I18n.tf("Clear Up Next confirmation", (queue.size - 1).coerceAtLeast(0)),
            confirmLabel = I18n.t("Clear Queue"),
            accent = accent,
            destructive = true,
            onConfirm = {
                appState.player.clearQueueKeepingCurrent()
                appState.showToast(I18n.t("Queue Cleared"))
                scope.launch {
                    withFrameNanos { }
                    runCatching { onLeftFocus.requestFocus() }
                }
            },
            onDismiss = { showClearConfirm = false }
        )
    }

    menuTarget?.let { (idx, tr) ->
        TVTrackActionDialog(
            track = tr,
            isLiked = likedMap[tr.compositeKey] == true,
            accent = accent,
            onPlay = { appState.player.jumpToOrderIndex(idx) },
            onToggleLike = { scope.launch { appState.toggleLike(tr) } },
            onOpenAlbum = tr.album.id.takeIf { it.isNotBlank() }?.let { { onNavigate(TVRoute.AlbumDetail(tr.album, tr.source)) } },
            onOpenArtist = null,
            onSelectArtist = { ar -> onNavigate(TVRoute.ArtistDetail(ar, tr.source)) },
            onRemoveFromQueue = if (idx != curOrderIdx) {
                {
                    appState.player.removeFromQueue(idx)
                    appState.showToast(I18n.t("Removed from Up Next"))
                    scope.launch {
                        withFrameNanos { }
                        runCatching { onLeftFocus.requestFocus() }
                    }
                }
            } else null,
            onDismiss = { menuTarget = null }
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CommentsPane(
    appState: AppState,
    accent: Color,
    isImmersive: Boolean = false,
    onLeftFocus: FocusRequester
) {
    val comments by appState.comments.collectAsState()
    val total by appState.commentTotal.collectAsState()
    val loading by appState.isLoadingComments.collectAsState()
    val hasMore by appState.commentsHasMore.collectAsState()
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "${I18n.t("Comments")}${if (total > 0) " · $total" else ""}",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
        if (loading && comments.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
        } else if (comments.isEmpty()) {
            Text(
                I18n.t("No comments yet"),
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 32.dp),
                modifier = Modifier.weight(1f).fillMaxWidth().fadingVerticalEdges(0.02f, 0.08f, enabled = !LocalReducedEffects.current)
            ) {
                itemsIndexed(comments, key = { idx, c -> "c-$idx-${c.id}" }) { idx, c ->
                    var focused by remember { mutableStateOf(false) }
                    val scale by animateFloatAsState(
                        if (focused) 1.02f else 1f,
                        spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
                        label = "commentScale"
                    )
                    val shape = RoundedCornerShape(14.dp)
                    val isCommentLiked = c.liked == true
                    val textColor = if (focused) Color.Black else Color.White.copy(alpha = 0.94f)
                    val metaColor = if (focused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.68f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scale(scale)
                            .shadow(if (focused) 14.dp else 0.dp, shape)
                            .focusProperties {
                                left = onLeftFocus
                                right = FocusRequester.Cancel
                                if (isImmersive && idx == 0) up = FocusRequester.Cancel
                            }
                            .clip(shape)
                            .background(if (focused) Color.White else TVDesign.GlassCardFill)
                            .border(
                                width = if (focused) 0.dp else 1.dp,
                                color = if (focused) Color.Transparent else Color.White.copy(alpha = 0.12f),
                                shape = shape
                            )
                            .onFocusChanged { focused = it.isFocused || it.hasFocus }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                scope.launch { appState.toggleLikeComment(c) }
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TVArtworkImage(c.avatarUrl, size = 22.dp, cornerRadius = 11.dp, circular = true)
                            Text(c.author, color = metaColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            val dateText = remember(c.time) { TVDesign.formatCommentDate(c.time) }
                            if (dateText.isNotEmpty()) {
                                Text(
                                    dateText,
                                    color = if (focused) Color.Black.copy(alpha = 0.48f) else Color.White.copy(alpha = 0.42f),
                                    fontSize = 10.sp,
                                    style = TVDesign.TabularTextStyle,
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            val likes = c.likes ?: 0
                            if (likes > 0 || isCommentLiked) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        if (isCommentLiked) TVIcons.HandThumbsUpFill else TVIcons.HandThumbsUp,
                                        contentDescription = null,
                                        tint = if (isCommentLiked) accent else metaColor,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        "$likes",
                                        color = if (isCommentLiked) accent else metaColor,
                                        fontSize = 11.sp,
                                        fontWeight = if (isCommentLiked) FontWeight.Bold else FontWeight.Normal,
                                        style = TVDesign.TabularTextStyle
                                    )
                                }
                            }
                        }
                        Text(
                            c.text.trim(),
                            color = textColor,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (hasMore) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                            TVActionPillButton(
                                title = if (loading) I18n.t("Loading…") else I18n.t("Load More"),
                                prominent = false,
                                accent = accent,
                                modifier = Modifier.focusProperties {
                                    left = onLeftFocus
                                    right = FocusRequester.Cancel
                                }
                            ) {
                                scope.launch {
                                    appState.loadMoreComments()
                                    if (!appState.commentsHasMore.value) {
                                        withFrameNanos { }
                                        runCatching { onLeftFocus.requestFocus() }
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

@Composable
private fun PrimaryPlayBtn(
    isPlaying: Boolean,
    isLoading: Boolean,
    accent: Color,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.1f else 1f, spring(dampingRatio = 0.76f), label = "playScale")
    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .shadow(if (focused) 14.dp else 8.dp, CircleShape, ambientColor = accent.copy(alpha = 0.5f), spotColor = accent.copy(alpha = 0.5f))
            .clip(CircleShape)
            .background(if (focused) Color.White else accent)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading && !isPlaying) {
            CircularProgressIndicator(color = if (focused) Color.Black else Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                if (isPlaying) TVIcons.PauseFill else TVIcons.PlayFill,
                contentDescription = null,
                tint = if (focused) Color.Black else Color.White,
                modifier = Modifier.size(size * 0.48f)
            )
        }
    }
}

@Composable
private fun CircleIconBtn(
    icon: ImageVector,
    active: Boolean,
    accent: Color,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.09f else 1f, spring(dampingRatio = 0.78f), label = "iconScale")
    val bg = when {
        focused -> Color.White
        active -> accent.copy(alpha = 0.28f)
        else -> Color.White.copy(alpha = 0.13f)
    }
    val tint = when {
        focused -> Color.Black
        active -> accent
        else -> Color.White.copy(alpha = 0.90f)
    }
    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clip(CircleShape)
            .background(bg)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SignalPathDialog(
    info: AudioSignalPathInfo,
    stream: StreamInfo?,
    track: Track,
    accent: Color,
    onDismiss: () -> Unit
) {
    val doneFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { doneFocus.requestFocus() }
    }
    val bitrateText = info.estimatedBitrateKbps.takeIf { it > 0 }?.let { "$it kbps" }
        ?: stream?.bitRate?.let { raw -> if (raw > 10_000) raw / 1000 else raw }
            ?.takeIf { it > 0 }?.let { "$it kbps" }
        ?: "—"
    val outputValue = buildString {
        append(info.outputDeviceName)
        append(" · ")
        append(info.localizedOutputPortLabel)
        if (info.outputSampleRateHz > 0) {
            val khz = info.outputSampleRateHz / 1000.0
            val khzText = if (kotlin.math.abs(Math.rint(khz) - khz) < 0.05) {
                "${khz.toInt()} kHz"
            } else {
                String.format("%.1f kHz", khz)
            }
            append(" · ")
            append(khzText)
        }
    }
    val decoderShort = when {
        info.decoderName.contains("ffmpeg", ignoreCase = true) -> "FFmpeg (Float PCM)"
        info.decoderName.contains("flac", ignoreCase = true) -> info.decoderName
        info.decoderName.isNotBlank() -> info.decoderName
        else -> ""
    }
    val items = buildList {
        add(Triple(TVIcons.MusicNote, I18n.t("Source"), info.sourceName))
        add(Triple(TVIcons.OpticalDisc, I18n.t("Container Format"), "${info.codecFormat} (${info.qualityTier})"))
        add(Triple(TVIcons.Waveform, I18n.t("Sample Rate & Bit Depth"), info.sampleSpecLabel.ifEmpty { I18n.t("Detecting…") }))
        add(Triple(TVIcons.Speedometer, I18n.t("Bitrate"), bitrateText))
        add(Triple(TVIcons.CloudFill, I18n.t("Delivery"), info.deliveryMode))
        add(Triple(TVIcons.Sparkles, I18n.t("Transition"), info.transitionMode))
        if (decoderShort.isNotEmpty()) {
            add(Triple(TVIcons.OpticalDisc, I18n.t("Decoder"), decoderShort))
        }
        add(Triple(TVIcons.RadioWaves, I18n.t("Audio Output"), outputValue))
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val highlight = if (info.isLossless) TVDesign.LosslessGold else accent
        Column(
            modifier = Modifier
                .width(640.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xF514161D))
                .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(20.dp))
                .padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(highlight.copy(alpha = 0.18f))
                        .border(1.dp, highlight.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (info.isLossless) {
                        TVLosslessGlyph(highlight, modifier = Modifier.size(width = 28.dp, height = 16.dp))
                    } else {
                        Icon(TVIcons.Waveform, contentDescription = null, tint = highlight, modifier = Modifier.size(22.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        when {
                            info.isLossless && info.isWirelessCompressedOutput -> I18n.t("Lossless Source · Bluetooth Audio")
                            info.isHiResLossless -> I18n.t("Hi-Res Lossless")
                            info.isLossless -> I18n.t("Bit-Perfect Lossless")
                            else -> I18n.t("Standard Audio")
                        },
                        color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold
                    )
                    Text("${track.name} · ${track.artistNames}", color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TVActionPillButton(
                    I18n.t("Done"),
                    prominent = true,
                    accent = accent,
                    modifier = Modifier
                        .focusRequester(doneFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        },
                    onClick = onDismiss
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { (icon, label, value) ->
                            SignalCard(icon = icon, label = label, value = value, tint = highlight, modifier = Modifier.weight(1f))
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalCard(icon: ImageVector, label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Color.White.copy(alpha = 0.54f), fontSize = 10.sp, maxLines = 1)
            Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
