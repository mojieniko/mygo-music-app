package com.mojieniko.mygomusic.tv.ui.root

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.mojieniko.mygomusic.tv.companion.TVCompanionServer
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.components.TVActionPillButton
import com.mojieniko.mygomusic.tv.ui.components.TVAmbientBackdrop
import com.mojieniko.mygomusic.tv.ui.components.TVGlassPillTab
import com.mojieniko.mygomusic.tv.ui.components.TVQRCodeView
import com.mojieniko.mygomusic.tv.ui.detail.AlbumDetailScreen
import com.mojieniko.mygomusic.tv.ui.detail.ArtistDetailScreen
import com.mojieniko.mygomusic.tv.ui.detail.BrowsePageDetailScreen
import com.mojieniko.mygomusic.tv.ui.detail.PlaylistDetailScreen
import com.mojieniko.mygomusic.tv.ui.detail.SectionTracksScreen
import com.mojieniko.mygomusic.tv.ui.detail.ShowDetailScreen
import com.mojieniko.mygomusic.tv.ui.home.HomeScreen
import com.mojieniko.mygomusic.tv.ui.home.TVRoute
import com.mojieniko.mygomusic.tv.ui.library.LibraryScreen
import com.mojieniko.mygomusic.tv.ui.nowplaying.NowPlayingPane
import com.mojieniko.mygomusic.tv.ui.nowplaying.NowPlayingScreen
import com.mojieniko.mygomusic.tv.ui.search.SearchScreen
import com.mojieniko.mygomusic.tv.ui.settings.SettingsScreen
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign

enum class RootTab(val labelKey: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    SEARCH("Search", Icons.Rounded.Search),
    LIBRARY("Library", Icons.Rounded.QueueMusic),
    NOW_PLAYING("Now Playing", Icons.Rounded.GraphicEq),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun TVMainRootScreen(
    appState: AppState,
    companion: TVCompanionServer,
    onKeepScreenOnChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(RootTab.HOME) }
    var nowPlayingPane by remember { mutableStateOf(NowPlayingPane.COVER) }
    val backStack = remember { mutableStateListOf<TVRoute>() }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    val tabFocusRequesters = remember { RootTab.entries.associateWith { FocusRequester() } }
    var hadDetail by remember { mutableStateOf(false) }

    val settings by appState.settings.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val toast by appState.toastMessage.collectAsState()
    val signInPrompt by appState.signInPrompt.collectAsState()
    val isSigningIn by appState.isSigningIn.collectAsState()
    val signInError by appState.signInError.collectAsState()
    val webSignIn by appState.activeWebSignInRequest.collectAsState()
    val companionStatus by companion.status.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)

    // 屏幕常亮策略：仅在正在播放且停留在封面/歌词/律动主面时保持常亮
    val keepOn = isPlaying && backStack.isEmpty() && selectedTab == RootTab.NOW_PLAYING &&
        nowPlayingPane in setOf(NowPlayingPane.COVER, NowPlayingPane.LYRICS, NowPlayingPane.STAGE)
    LaunchedEffect(keepOn) {
        onKeepScreenOnChanged(keepOn)
    }

    // 详情页全部弹出返回顶层时，把焦点稳妥归还到当前顶部 Tab
    val hasDetail = backStack.isNotEmpty()
    LaunchedEffect(hasDetail) {
        if (hadDetail && !hasDetail && !(selectedTab == RootTab.NOW_PLAYING && nowPlayingPane == NowPlayingPane.STAGE)) {
            runCatching { tabFocusRequesters[selectedTab]?.requestFocus() }
        }
        hadDetail = hasDetail
    }

    // 完整 TV 返回键状态机：详情 -> 上一页；律动 -> 封面；非首页 -> 首页；首页 2 秒内双按退出
    BackHandler(enabled = true) {
        when {
            backStack.isNotEmpty() -> {
                backStack.removeAt(backStack.lastIndex)
            }
            selectedTab == RootTab.NOW_PLAYING && nowPlayingPane == NowPlayingPane.STAGE -> {
                nowPlayingPane = NowPlayingPane.COVER
            }
            selectedTab != RootTab.HOME -> {
                selectedTab = RootTab.HOME
                runCatching { tabFocusRequesters[RootTab.HOME]?.requestFocus() }
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs < 2_000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressMs = now
                    appState.showToast("再按一次返回键退出")
                }
            }
        }
    }

    val topRoute = backStack.lastOrNull()
    val showTopBar = topRoute == null && !(selectedTab == RootTab.NOW_PLAYING && nowPlayingPane == NowPlayingPane.STAGE)

    Box(modifier = Modifier.fillMaxSize().background(TVDesign.DeepBackground)) {
        TVAmbientBackdrop(
            artworkUrl = currentTrack?.album?.imageUrl,
            accentPreset = settings.accentPreset,
            intensity = if (selectedTab == RootTab.NOW_PLAYING && nowPlayingPane == NowPlayingPane.STAGE) 1.1f else 0.9f
        )

        Column(modifier = Modifier.fillMaxSize()) {
            if (showTopBar) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.55f),
                                0.78f to Color.Black.copy(alpha = 0.25f),
                                1.0f to Color.Transparent
                            )
                        )
                        .padding(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .focusGroup()
                            .clip(CircleShape)
                            .background(TVDesign.GlassCapsuleFill)
                            .border(1.dp, TVDesign.GlassTopHighlightBorder, CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RootTab.entries.forEach { tab ->
                            TVGlassPillTab(
                                title = I18n.t(tab.labelKey),
                                icon = tab.icon,
                                selected = (tab == selectedTab),
                                accent = accent,
                                modifier = Modifier.focusRequester(tabFocusRequesters.getValue(tab))
                            ) {
                                backStack.clear()
                                selectedTab = tab
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (topRoute != null) {
                    when (topRoute) {
                        is TVRoute.ArtistDetail -> ArtistDetailScreen(
                            artist = topRoute.artist,
                            sourceId = topRoute.sourceId,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = { backStack.clear(); selectedTab = RootTab.NOW_PLAYING }
                        )
                        is TVRoute.AlbumDetail -> AlbumDetailScreen(
                            album = topRoute.album,
                            sourceId = topRoute.sourceId,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = { backStack.clear(); selectedTab = RootTab.NOW_PLAYING }
                        )
                        is TVRoute.PlaylistDetail -> PlaylistDetailScreen(
                            playlist = topRoute.playlist,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onOpenNowPlaying = { backStack.clear(); selectedTab = RootTab.NOW_PLAYING }
                        )
                        is TVRoute.ShowDetail -> ShowDetailScreen(
                            show = topRoute.show,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onOpenNowPlaying = { backStack.clear(); selectedTab = RootTab.NOW_PLAYING }
                        )
                        is TVRoute.SectionTracks -> SectionTracksScreen(
                            title = topRoute.title,
                            subtitle = topRoute.subtitle,
                            tracks = topRoute.tracks,
                            tag = topRoute.tag,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onOpenNowPlaying = { backStack.clear(); selectedTab = RootTab.NOW_PLAYING }
                        )
                        is TVRoute.BrowsePage -> BrowsePageDetailScreen(
                            pageId = topRoute.page,
                            fallbackTitle = topRoute.title,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = { backStack.clear(); selectedTab = RootTab.NOW_PLAYING }
                        )
                    }
                } else {
                    when (selectedTab) {
                        RootTab.HOME -> HomeScreen(appState, onNavigate = { backStack.add(it) }, onOpenNowPlaying = { selectedTab = RootTab.NOW_PLAYING })
                        RootTab.SEARCH -> SearchScreen(appState, onNavigate = { backStack.add(it) }, onOpenNowPlaying = { selectedTab = RootTab.NOW_PLAYING })
                        RootTab.LIBRARY -> LibraryScreen(appState, onNavigate = { backStack.add(it) }, onOpenNowPlaying = { selectedTab = RootTab.NOW_PLAYING })
                        RootTab.NOW_PLAYING -> NowPlayingScreen(
                            appState = appState,
                            selectedPane = nowPlayingPane,
                            onSelectPane = { nowPlayingPane = it },
                            onGoHome = { selectedTab = RootTab.HOME },
                            onNavigate = { backStack.add(it) }
                        )
                        RootTab.SETTINGS -> SettingsScreen(appState, companion)
                    }
                }
            }
        }

        // 底部液态玻璃 Toast
        AnimatedVisibility(
            visible = !toast.isNullOrBlank(),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 26.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .shadow(14.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xE8161922))
                    .border(1.dp, TVDesign.GlassTopHighlightBorder, CircleShape)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(toast.orEmpty(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    // 扫码登录弹窗
    if ((isSigningIn || signInPrompt != null || !signInError.isNullOrBlank()) && webSignIn == null) {
        Dialog(onDismissRequest = { appState.dismissSignIn() }) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF14161D))
                    .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                val qr = signInPrompt?.qr
                if (!qr.isNullOrBlank()) {
                    TVQRCodeView(qr, size = 180.dp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(signInPrompt?.text ?: I18n.t("Preparing sign-in…"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (!signInError.isNullOrBlank()) {
                        Text(signInError.orEmpty(), color = Color(0xFFFF9F0A), fontSize = 12.sp)
                    }
                    TVActionPillButton(I18n.t("Cancel"), prominent = false, accent = accent) { appState.dismissSignIn() }
                }
            }
        }
    }

    // 手机伴侣网页 Cookie 接管弹窗
    val ws = webSignIn
    if (ws != null) {
        Dialog(onDismissRequest = { appState.cancelWebSignIn(ws.id) }) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF14161D))
                    .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(18.dp))
                    .padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                TVQRCodeView(companionStatus.baseURLString.ifEmpty { ws.url }, size = 180.dp)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(I18n.t("Complete Sign-In on iPhone"), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(companionStatus.baseURLString, color = accent, fontSize = 12.sp)
                    Text("Required: ${ws.until.joinToString(", ")}", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                    TVActionPillButton(I18n.t("Cancel"), prominent = false, accent = accent) { appState.cancelWebSignIn(ws.id) }
                }
            }
        }
    }
}
