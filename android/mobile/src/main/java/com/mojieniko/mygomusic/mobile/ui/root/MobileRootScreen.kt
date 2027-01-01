package com.mojieniko.mygomusic.mobile.ui.root

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.mobile.ui.components.MobileFloatingTabBar
import com.mojieniko.mygomusic.mobile.ui.components.MobileMiniPlayerBar
import com.mojieniko.mygomusic.mobile.ui.components.MobileTab
import com.mojieniko.mygomusic.mobile.ui.components.MobileTrackActionSheet
import com.mojieniko.mygomusic.mobile.ui.detail.MobileDetailRoute
import com.mojieniko.mygomusic.mobile.ui.detail.MobileDetailScreen
import com.mojieniko.mygomusic.mobile.ui.home.MobileHomeScreen
import com.mojieniko.mygomusic.mobile.ui.library.MobileLibraryScreen
import com.mojieniko.mygomusic.mobile.ui.nowplaying.MobileNowPlayingSheet
import com.mojieniko.mygomusic.mobile.ui.nowplaying.NowPlayingMode
import com.mojieniko.mygomusic.mobile.ui.search.MobileSearchScreen
import com.mojieniko.mygomusic.mobile.ui.settings.MobileSettingsScreen
import com.mojieniko.mygomusic.mobile.ui.signin.MobileQRSignInDialog
import com.mojieniko.mygomusic.mobile.ui.signin.MobileWebSignInDialog
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.mobile.ui.tvsync.MobileTVSyncSheet
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import kotlinx.coroutines.delay

/**
 * 手机端主根容器：OLED 纯黑/纯白画布 + 底部防穿透暗幕 + 三联横滑迷你条 + 4-Tab 液态玻璃底栏。
 */
@Composable
fun MobileRootScreen(
    appState: AppState,
    initialTVSyncUrl: String? = null,
    onConsumeTVSyncUrl: () -> Unit = {},
    onNowPlayingVisibleChanged: (Boolean) -> Unit = {},
    onKeepScreenOnChanged: (Boolean) -> Unit = {},
    onForceDarkStatusBarChanged: (Boolean) -> Unit = {}
) {
    val colors = LocalMobileColors.current

    var selectedTab by remember { mutableStateOf(MobileTab.HOME) }
    val detailStack = remember { mutableStateListOf<MobileDetailRoute>() }
    var showNowPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(showNowPlaying) { onNowPlayingVisibleChanged(showNowPlaying) }
    var nowPlayingInitialMode by remember { mutableStateOf(NowPlayingMode.COVER) }
    var actionSheetTrack by remember { mutableStateOf<Track?>(null) }
    var showTVSyncSheet by remember { mutableStateOf(false) }
    var tvSyncPendingUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialTVSyncUrl) {
        if (!initialTVSyncUrl.isNullOrBlank()) {
            tvSyncPendingUrl = initialTVSyncUrl
            showTVSyncSheet = true
            onConsumeTVSyncUrl()
        }
    }

    val currentTrack by appState.player.currentTrack.collectAsState()
    val currentOrderIndex by appState.player.currentOrderIndex.collectAsState()
    val repeatMode by appState.player.repeatMode.collectAsState()
    val shuffle by appState.player.shuffle.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val isLoadingTrack by appState.player.isLoading.collectAsState()
    val toastMessage by appState.toastMessage.collectAsState()
    val activeWebSignIn by appState.activeWebSignInRequest.collectAsState()
    val signInPrompt by appState.signInPrompt.collectAsState()
    val isSigningIn by appState.isSigningIn.collectAsState()
    val signInError by appState.signInError.collectAsState()
    val signInTargetSourceId by appState.signInTargetSourceId.collectAsState()
    val activeExternalAuthUrl by appState.activeExternalAuthUrl.collectAsState()
    val pluginSources by appState.pluginSources.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(activeExternalAuthUrl) {
        val url = activeExternalAuthUrl?.trim()
        if (!url.isNullOrBlank()) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    val prevTrack = remember(currentTrack?.compositeKey, currentOrderIndex, repeatMode, shuffle) {
        appState.player.adjacentTrack(-1)
    }
    val nextTrack = remember(currentTrack?.compositeKey, currentOrderIndex, repeatMode, shuffle) {
        appState.player.adjacentTrack(1)
    }

    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hasMiniPlayer = currentTrack != null
    val listBottomPadding = (if (hasMiniPlayer) 168.dp else 104.dp) + navBarBottomPadding

    BackHandler(enabled = showNowPlaying || detailStack.isNotEmpty() || selectedTab != MobileTab.HOME) {
        when {
            showNowPlaying -> showNowPlaying = false
            detailStack.isNotEmpty() -> detailStack.removeAt(detailStack.lastIndex)
            selectedTab != MobileTab.HOME -> selectedTab = MobileTab.HOME
        }
    }

    LaunchedEffect(toastMessage) {
        if (!toastMessage.isNullOrBlank()) {
            delay(2_600L)
            appState.showToast("")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        val activeDetail = detailStack.lastOrNull()
        LaunchedEffect(activeDetail == null) {
            if (activeDetail == null) onForceDarkStatusBarChanged(false)
        }
        if (activeDetail != null) {
            MobileDetailScreen(
                route = activeDetail,
                appState = appState,
                bottomPadding = listBottomPadding,
                onBack = { detailStack.removeAt(detailStack.lastIndex) },
                onOpenDetail = { detailStack.add(it) },
                onOpenNowPlaying = {
                    nowPlayingInitialMode = NowPlayingMode.COVER
                    showNowPlaying = true
                },
                onTrackMoreClick = { actionSheetTrack = it },
                onForceDarkStatusBarChanged = onForceDarkStatusBarChanged
            )
        } else {
            when (selectedTab) {
                MobileTab.HOME -> MobileHomeScreen(
                    appState = appState,
                    bottomPadding = listBottomPadding,
                    onOpenDetail = { detailStack.add(it) },
                    onOpenNowPlaying = {
                        nowPlayingInitialMode = NowPlayingMode.COVER
                        showNowPlaying = true
                    },
                    onOpenSettings = { selectedTab = MobileTab.SETTINGS },
                    onTrackMoreClick = { actionSheetTrack = it }
                )

                MobileTab.LIBRARY -> MobileLibraryScreen(
                    appState = appState,
                    bottomPadding = listBottomPadding,
                    onOpenDetail = { detailStack.add(it) },
                    onOpenNowPlaying = {
                        nowPlayingInitialMode = NowPlayingMode.COVER
                        showNowPlaying = true
                    }
                )

                MobileTab.SEARCH -> MobileSearchScreen(
                    appState = appState,
                    bottomPadding = listBottomPadding,
                    onOpenDetail = { detailStack.add(it) },
                    onTrackMoreClick = { actionSheetTrack = it }
                )

                MobileTab.SETTINGS -> MobileSettingsScreen(
                    appState = appState,
                    bottomPadding = listBottomPadding,
                    onOpenTVSync = {
                        tvSyncPendingUrl = null
                        showTVSyncSheet = true
                    },
                    onOpenOfflineDownloads = {
                        detailStack.add(MobileDetailRoute.OfflineDownloads)
                    }
                )
            }
        }

        // 底缘柔暗遮罩：动态适配系统导航栏高度，柔和过渡防硬切黑墙
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height((if (hasMiniPlayer) 190.dp else 120.dp) + navBarBottomPadding)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.38f to colors.background.copy(alpha = 0.72f),
                        0.72f to colors.background.copy(alpha = 0.96f),
                        1.0f to colors.background
                    )
                )
        )

        // 悬浮三联横滑迷你播放条 + 悬浮 4-Tab 液态玻璃底栏
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val track = currentTrack
            if (track != null) {
                MobileMiniPlayerBar(
                    track = track,
                    prevTrack = prevTrack,
                    nextTrack = nextTrack,
                    isPlaying = isPlaying,
                    isLoading = isLoadingTrack,
                    onOpenNowPlaying = {
                        nowPlayingInitialMode = NowPlayingMode.COVER
                        showNowPlaying = true
                    },
                    onTogglePlay = { appState.player.togglePlay() },
                    onNext = { appState.player.next() },
                    onPrevious = { appState.player.previous() }
                )
                Spacer(Modifier.height(10.dp))
            }
            MobileFloatingTabBar(
                selectedTab = selectedTab,
                onSelect = { tab ->
                    selectedTab = tab
                    detailStack.clear()
                }
            )
        }

        // 轻提示 Toast
        AnimatedVisibility(
            visible = !toastMessage.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp, start = 24.dp, end = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) {
                Text(
                    text = toastMessage.orEmpty(),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 全屏播放页
        AnimatedVisibility(
            visible = showNowPlaying,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            MobileNowPlayingSheet(
                appState = appState,
                initialMode = nowPlayingInitialMode,
                onOpenDetail = { route ->
                    showNowPlaying = false
                    detailStack.add(route)
                },
                onOpenTVSync = {
                    showNowPlaying = false
                    tvSyncPendingUrl = null
                    showTVSyncSheet = true
                },
                onKeepScreenOnChanged = onKeepScreenOnChanged,
                onDismiss = { showNowPlaying = false }
            )
        }
    }

    // 原生 WebView 登录弹窗
    activeWebSignIn?.let { req ->
        MobileWebSignInDialog(
            request = req,
            onCompleteCookie = { cookie -> appState.completeWebSignIn(cookie, req.id) },
            onCancel = { appState.cancelWebSignIn(req.id) }
        )
    }

    // 扫码 / 加载 / 错误 / 外链登录弹窗
    if (activeWebSignIn == null &&
        (isSigningIn || signInPrompt != null || !signInError.isNullOrBlank() || !activeExternalAuthUrl.isNullOrBlank())
    ) {
        val targetSourceName = remember(signInTargetSourceId, pluginSources) {
            signInTargetSourceId?.let { id -> appState.sourceForId(id)?.info()?.name }.orEmpty()
        }
        MobileQRSignInDialog(
            sourceName = targetSourceName,
            prompt = signInPrompt,
            isSigningIn = isSigningIn,
            signInError = signInError,
            externalAuthUrl = activeExternalAuthUrl,
            onRetry = { appState.retrySignIn() },
            onDismiss = { appState.dismissSignIn() },
            onCopyFeedback = { appState.showToast(it) }
        )
    }

    // 歌曲更多操作菜单
    actionSheetTrack?.let { tr ->
        MobileTrackActionSheet(
            track = tr,
            appState = appState,
            onOpenArtist = { artist -> detailStack.add(MobileDetailRoute.ArtistDetail(artist, sourceId = tr.source)) },
            onOpenAlbum = { album -> detailStack.add(MobileDetailRoute.AlbumDetail(album, sourceId = tr.source)) },
            onDismiss = { actionSheetTrack = null }
        )
    }

    // 同步到电视伴侣中心
    if (showTVSyncSheet) {
        MobileTVSyncSheet(
            appState = appState,
            initialEndpointUrl = tvSyncPendingUrl,
            onDismiss = {
                showTVSyncSheet = false
                tvSyncPendingUrl = null
            }
        )
    }
}
