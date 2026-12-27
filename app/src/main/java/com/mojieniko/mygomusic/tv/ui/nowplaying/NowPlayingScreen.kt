package com.mojieniko.mygomusic.tv.ui.nowplaying

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Square
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mojieniko.mygomusic.tv.core.lyrics.LyricsEngine
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.RepeatMode
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.components.TVActionPillButton
import com.mojieniko.mygomusic.tv.ui.components.TVArtworkImage
import com.mojieniko.mygomusic.tv.ui.components.TVAudioFormatBadge
import com.mojieniko.mygomusic.tv.ui.components.TVLosslessGlyph
import com.mojieniko.mygomusic.tv.ui.components.TVTrackRow
import com.mojieniko.mygomusic.tv.ui.home.TVRoute
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class NowPlayingPane(val labelKey: String, val icon: ImageVector) {
    COVER("Cover", Icons.Rounded.Square),
    LYRICS("Lyrics", Icons.Rounded.FormatQuote),
    STAGE("Stage", Icons.Rounded.AutoAwesome),
    QUEUE("Up Next", Icons.Rounded.FormatListBulleted),
    COMMENTS("Comments", Icons.Rounded.ChatBubble)
}

@Composable
fun NowPlayingScreen(
    appState: AppState,
    selectedPane: NowPlayingPane,
    onSelectPane: (NowPlayingPane) -> Unit,
    onGoHome: () -> Unit,
    onNavigate: (TVRoute) -> Unit
) {
    val track by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val settings by appState.settings.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    var showSignalPath by remember { mutableStateOf(false) }

    // 仅在律动舞台视图开启 PCM FFT 频谱分析，避免其余页面占用音频线程 CPU
    androidx.compose.runtime.DisposableEffect(selectedPane) {
        appState.player.setStageAnalysisEnabled(selectedPane == NowPlayingPane.STAGE)
        onDispose { appState.player.setStageAnalysisEnabled(false) }
    }

    // 律动舞台 6 秒自动隐退
    var lastActivityMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var chromeHidden by remember { mutableStateOf(false) }
    LaunchedEffect(selectedPane, isPlaying, lastActivityMs) {
        if (selectedPane == NowPlayingPane.STAGE && isPlaying) {
            chromeHidden = false
            delay(6_000L)
            chromeHidden = true
        } else {
            chromeHidden = false
        }
    }

    val cur = track
    if (cur == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(I18n.t("Nothing Playing"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    I18n.t("Pick a song from Home, Search or Library to start listening on Android TV"),
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 13.sp
                )
                TVActionPillButton(I18n.t("Home"), prominent = true, accent = accent, onClick = onGoHome)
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

    val chromeAlpha by animateFloatAsState(if (chromeHidden) 0f else 1f, label = "chromeAlpha")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent {
                if (it.type == KeyEventType.KeyDown) {
                    lastActivityMs = System.currentTimeMillis()
                    if (chromeHidden) {
                        // 隐退状态下首键仅唤醒控制栏，消费事件防止盲按误切模式
                        chromeHidden = false
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        if (selectedPane == NowPlayingPane.STAGE) {
            StageVisualizerCanvas(appState, cur)
        }

        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedPane) {
                    NowPlayingPane.COVER -> CoverHeroPane(appState, cur, accent, onShowSignal = { showSignalPath = true }, onNavigate = onNavigate)
                    NowPlayingPane.LYRICS -> SplitAnchorPane(appState, cur, accent, onShowSignal = { showSignalPath = true }) {
                        SynchronizedLyricsPane(appState, accent)
                    }
                    NowPlayingPane.STAGE -> Unit
                    NowPlayingPane.QUEUE -> SplitAnchorPane(appState, cur, accent, onShowSignal = { showSignalPath = true }) {
                        QueuePane(appState, accent)
                    }
                    NowPlayingPane.COMMENTS -> SplitAnchorPane(appState, cur, accent, onShowSignal = { showSignalPath = true }) {
                        CommentsPane(appState)
                    }
                }
            }

            // 底部居中悬浮模式栏（单一恒定节点）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TVDesign.HorizontalInset, vertical = 10.dp)
                    .alpha(chromeAlpha)
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .focusGroup()
                        .clip(CircleShape)
                        .background(TVDesign.GlassSurface)
                        .border(1.dp, TVDesign.GlassBorder, CircleShape)
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    NowPlayingPane.entries.forEach { pane ->
                        TVActionPillButton(
                            title = I18n.t(pane.labelKey),
                            icon = pane.icon,
                            prominent = (pane == selectedPane),
                            accent = accent,
                            onClick = { onSelectPane(pane) }
                        )
                    }
                }
                if (selectedPane == NowPlayingPane.STAGE) {
                    Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                        TVActionPillButton(
                            title = I18n.t(settings.stageStyle.labelKey),
                            icon = Icons.Rounded.AutoAwesome,
                            prominent = false,
                            accent = accent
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
        SignalPathDialog(
            info = appState.player.currentAudioSignalPath(sourceName, refreshOutput = true),
            track = cur,
            accent = accent,
            onDismiss = { showSignalPath = false }
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CoverHeroPane(
    appState: AppState,
    track: Track,
    accent: Color,
    onShowSignal: () -> Unit,
    onNavigate: (TVRoute) -> Unit
) {
    val isPlaying by appState.player.isPlaying.collectAsState()
    val isLoading by appState.player.isLoading.collectAsState()
    val shuffle by appState.player.shuffle.collectAsState()
    val repeat by appState.player.repeatMode.collectAsState()
    val errMsg by appState.player.errorMessage.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val isLiked = likedMap[track.compositeKey] == true
    val coverScale by animateFloatAsState(if (isPlaying) 1f else 0.93f, label = "coverScale")
    val scope = rememberCoroutineScope()
    val playBtnFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { playBtnFocus.requestFocus() }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TVDesign.HorizontalInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(42.dp)
    ) {
        TVArtworkImage(
            track.album.imageUrl,
            size = 240.dp,
            cornerRadius = 18.dp,
            modifier = Modifier.scale(coverScale).shadow(22.dp, RoundedCornerShape(18.dp))
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(track.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val firstArtist = track.resolvedArtistsForNavigation.firstOrNull()
                if (firstArtist != null) {
                    TVActionPillButton(track.artistNames, prominent = false, accent = accent) {
                        onNavigate(TVRoute.ArtistDetail(firstArtist, track.source))
                    }
                }
                if (track.album.name.isNotBlank() && track.album.id.isNotBlank()) {
                    TVActionPillButton(track.album.name, prominent = false, accent = accent) {
                        onNavigate(TVRoute.AlbumDetail(track.album, track.source))
                    }
                }
                Spacer(Modifier.weight(1f))
                CircleIconBtn(if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, isLiked, accent, 38.dp) {
                    scope.launch { appState.toggleLike(track) }
                }
            }

            if (!errMsg.isNullOrBlank()) {
                Text(errMsg.orEmpty(), color = Color(0xFFFFB74D), fontSize = 12.sp, maxLines = 2)
            }

            InteractiveProgressBar(appState, track, accent, onShowSignal, compact = true)

            // 5 键镜像对称播控（独立 focusGroup，循环键禁止向右斜跳到右上角心形）
            Row(
                modifier = Modifier.fillMaxWidth().focusGroup(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircleIconBtn(Icons.Rounded.Shuffle, shuffle, accent, 40.dp) { appState.player.toggleShuffle() }
                    CircleIconBtn(Icons.Rounded.SkipPrevious, false, accent, 40.dp) { appState.player.previous() }
                    PrimaryPlayBtn(
                        isPlaying = isPlaying,
                        isLoading = isLoading,
                        accent = accent,
                        size = 52.dp,
                        modifier = Modifier.focusRequester(playBtnFocus)
                    ) { appState.player.togglePlay() }
                    CircleIconBtn(Icons.Rounded.SkipNext, false, accent, 40.dp) { appState.player.next() }
                    CircleIconBtn(
                        if (repeat == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        repeat != RepeatMode.OFF,
                        accent,
                        40.dp,
                        modifier = Modifier.focusProperties { right = FocusRequester.Cancel }
                    ) { appState.player.cycleRepeat() }
                }
            }
        }
    }
}

@Composable
private fun SplitAnchorPane(
    appState: AppState,
    track: Track,
    accent: Color,
    onShowSignal: () -> Unit,
    content: @Composable () -> Unit
) {
    val isPlaying by appState.player.isPlaying.collectAsState()
    val isLoading by appState.player.isLoading.collectAsState()
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TVDesign.HorizontalInset, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        Column(
            modifier = Modifier.width(230.dp).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            TVArtworkImage(track.album.imageUrl, size = 186.dp, cornerRadius = 14.dp)
            Spacer(Modifier.height(12.dp))
            Text(track.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artistNames, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            InteractiveProgressBar(appState, track, accent, onShowSignal, compact = true)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconBtn(Icons.Rounded.SkipPrevious, false, accent, 34.dp) { appState.player.previous() }
                PrimaryPlayBtn(isPlaying, isLoading, accent, 42.dp) { appState.player.togglePlay() }
                CircleIconBtn(Icons.Rounded.SkipNext, false, accent, 34.dp) { appState.player.next() }
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            content()
        }
    }
}

@Composable
private fun InteractiveProgressBar(
    appState: AppState,
    track: Track,
    accent: Color,
    onShowSignal: () -> Unit,
    compact: Boolean = false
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

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (focused) 10.dp else 6.dp)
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
                    .background(Brush.horizontalGradient(if (focused) listOf(Color.White, Color.White) else listOf(Color.White, accent)))
            )
        }
        if (compact) {
            // 窄栏双行排版：第一行时间左右对齐，第二行无损徽章居中，杜绝相撞
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(TVDesign.formatDuration(pos), color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp)
                Text("-${TVDesign.formatDuration((dur - pos).coerceAtLeast(0.0))}", color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp)
            }
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TVAudioFormatBadge(signalPath, stream, onClick = onShowSignal)
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(TVDesign.formatDuration(pos), color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp)
                    Text("-${TVDesign.formatDuration((dur - pos).coerceAtLeast(0.0))}", color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp)
                }
                Box(modifier = Modifier.align(Alignment.Center)) {
                    TVAudioFormatBadge(signalPath, stream, onClick = onShowSignal)
                }
            }
        }
    }
}

@Composable
private fun SynchronizedLyricsPane(appState: AppState, accent: Color) {
    val lines by appState.player.lyrics.collectAsState()
    val loaded by appState.player.lyricsLoaded.collectAsState()
    val pos by appState.player.positionSec.collectAsState()
    val listState = rememberLazyListState()
    val curIdx = remember(lines, pos) { LyricsEngine.index(lines, pos) }

    LaunchedEffect(curIdx) {
        if (curIdx >= 0 && curIdx < lines.size) {
            listState.animateScrollToItem((curIdx - 2).coerceAtLeast(0))
        }
    }

    if (lines.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (!loaded) I18n.t("Loading lyrics…") else I18n.t("No lyrics. Enjoy the music."),
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(lines) { idx, line ->
            val pres = LyricsEngine.linePresentation(idx, curIdx, LyricsEngine.isCredit(line.text))
            var focused by remember { mutableStateOf(false) }
            val alpha = if (focused) 1f else pres.primaryOpacity.toFloat()
            val scale = if (focused) 1.03f else pres.scale.toFloat()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(scale)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (focused) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .onFocusChanged { focused = it.isFocused || it.hasFocus }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { appState.player.seek(line.at) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    line.text,
                    color = if (idx == curIdx) Color.White else Color.White.copy(alpha = alpha),
                    fontSize = 24.sp,
                    fontWeight = if (idx == curIdx) FontWeight.ExtraBold else FontWeight.Bold
                )
                if (line.translation.isNotBlank()) {
                    Text(
                        line.translation,
                        color = Color.White.copy(alpha = if (focused) 0.88f else pres.translationOpacity.toFloat()),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun QueuePane(appState: AppState, accent: Color) {
    val queue = appState.player.orderedQueue
    val curOrderIdx by appState.player.currentOrderIndex.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${I18n.t("Up Next")} · ${queue.size}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (queue.size > 1) {
                TVActionPillButton(I18n.t("Clear Queue"), prominent = false, accent = accent) {
                    appState.player.clearQueueKeepingCurrent()
                    appState.showToast(I18n.t("Queue Cleared"))
                }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(queue) { idx, tr ->
                TVTrackRow(tr, index = idx, isCurrent = (idx == curOrderIdx), isPlaying = isPlaying, accent = accent) {
                    appState.player.jumpToOrderIndex(idx)
                }
            }
        }
    }
}

@Composable
private fun CommentsPane(appState: AppState) {
    val comments by appState.comments.collectAsState()
    val total by appState.commentTotal.collectAsState()
    val loading by appState.isLoadingComments.collectAsState()

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("${I18n.t("Comments")}${if (total > 0) " · $total" else ""}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (loading && comments.isEmpty()) {
            CircularProgressIndicator(color = Color.White)
        } else if (comments.isEmpty()) {
            Text(I18n.t("No comments yet"), color = Color.White.copy(alpha = 0.5f), fontSize = 14.sp)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(comments) { _, c ->
                    var focused by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = if (focused) 0.16f else 0.08f))
                            .border(
                                width = if (focused) 1.dp else 0.dp,
                                color = if (focused) Color.White.copy(alpha = 0.72f) else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .onFocusChanged { focused = it.isFocused || it.hasFocus }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {}
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(c.author, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(c.text.trim(), color = Color.White, fontSize = 13.sp)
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
    val scale by animateFloatAsState(if (focused) 1.1f else 1f, label = "playScale")
    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .shadow(10.dp, CircleShape)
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
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = if (focused) Color.Black else Color.White,
                modifier = Modifier.size(size * 0.52f)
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
    val scale by animateFloatAsState(if (focused) 1.09f else 1f, label = "iconScale")
    val bg = when {
        focused -> Color.White
        active -> accent.copy(alpha = 0.28f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    val tint = when {
        focused -> Color.Black
        active -> accent
        else -> Color.White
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

@Composable
private fun SignalPathDialog(
    info: AudioSignalPathInfo,
    track: Track,
    accent: Color,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        val highlight = if (info.isLossless) TVDesign.LosslessGold else accent
        Column(
            modifier = Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF14161D))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (info.isLossless) {
                    TVLosslessGlyph(highlight, modifier = Modifier.size(width = 32.dp, height = 18.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (info.isHiResLossless) I18n.t("Hi-Res Lossless")
                        else if (info.isLossless) I18n.t("Bit-Perfect Lossless")
                        else I18n.t("Standard Audio"),
                        color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold
                    )
                    Text("${track.name} · ${track.artistNames}", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1)
                }
                TVActionPillButton(I18n.t("Done"), prominent = true, accent = accent, onClick = onDismiss)
            }
            SignalRow(I18n.t("Source"), info.sourceName)
            SignalRow(I18n.t("Container Format"), "${info.codecFormat} (${info.qualityTier})")
            SignalRow(I18n.t("Sample Rate & Bit Depth"), info.sampleSpecLabel.ifEmpty { "44.1 kHz / 16-bit" })
            SignalRow(I18n.t("Delivery"), info.deliveryMode)
            SignalRow(I18n.t("Transition"), info.transitionMode)
            SignalRow(I18n.t("Audio Output"), "${info.outputDeviceName} · ${info.outputPortType}")
        }
    }
}

@Composable
private fun SignalRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White.copy(alpha = 0.56f), fontSize = 12.sp)
        Text(value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
