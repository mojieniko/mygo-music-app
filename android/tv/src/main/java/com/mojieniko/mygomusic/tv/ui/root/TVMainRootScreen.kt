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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.mojieniko.mygomusic.tv.ui.theme.LocalReducedEffects
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.delay

enum class RootTab(val labelKey: String, val icon: ImageVector) {
    HOME("Home", TVIcons.HouseFill),
    SEARCH("Search", TVIcons.MagnifyingGlass),
    LIBRARY("Library", TVIcons.MusicNoteList),
    NOW_PLAYING("Now Playing", TVIcons.Waveform),
    SETTINGS("Settings", TVIcons.GearshapeFill)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TVMainRootScreen(
    appState: AppState,
    companion: TVCompanionServer,
    onKeepScreenOnChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(RootTab.HOME) }
    var nowPlayingPane by remember { mutableStateOf(NowPlayingPane.COVER) }
    var nowPlayingImmersive by remember { mutableStateOf(false) }
    var stageChromeHidden by remember { mutableStateOf(false) }
    val backStack = remember { mutableStateListOf<TVRoute>() }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    val tabFocusRequesters = remember { RootTab.entries.associateWith { FocusRequester() } }
    val nowPlayingPrimaryFocus = remember { FocusRequester() }
    val librarySidebarFocus = remember { FocusRequester() }
    val settingsSidebarFocus = remember { FocusRequester() }
    val homeHeroPlayFocus = remember { FocusRequester() }
    var homeHeroMounted by remember { mutableStateOf(false) }
    var hadDetail by remember { mutableStateOf(false) }
    var focusNowPlayingPlayTrigger by remember { mutableIntStateOf(0) }
    var suppressNextDetailReturnFocus by remember { mutableStateOf(false) }

    val openNowPlayingFromPlayback: () -> Unit = {
        if (backStack.isNotEmpty()) {
            suppressNextDetailReturnFocus = true
            backStack.clear()
        }
        selectedTab = RootTab.NOW_PLAYING
        focusNowPlayingPlayTrigger++
    }

    // 冷启动首帧自动将焦点授予顶栏「首页」，避免用户第一下方向键被吞
    LaunchedEffect(Unit) {
        runCatching { tabFocusRequesters[selectedTab]?.requestFocus() }
    }

    val settings by appState.settings.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val toast by appState.toastMessage.collectAsState()
    val signInPrompt by appState.signInPrompt.collectAsState()
    val isSigningIn by appState.isSigningIn.collectAsState()
    val signInError by appState.signInError.collectAsState()
    val signInTargetSourceId by appState.signInTargetSourceId.collectAsState()
    val webSignIn by appState.activeWebSignInRequest.collectAsState()
    val externalAuthUrl by appState.activeExternalAuthUrl.collectAsState()
    val companionStatus by companion.status.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)

    // 切离正在播放或进入详情页时自动退出纯净全屏沉浸与律动隐退态
    LaunchedEffect(selectedTab, backStack.isNotEmpty()) {
        if (selectedTab != RootTab.NOW_PLAYING || backStack.isNotEmpty()) {
            nowPlayingImmersive = false
            stageChromeHidden = false
        }
    }

    // 屏幕常亮策略：仅在正在播放且停留在封面/歌词/律动主面时保持常亮
    val keepOn = isPlaying && backStack.isEmpty() && selectedTab == RootTab.NOW_PLAYING &&
        nowPlayingPane in setOf(NowPlayingPane.COVER, NowPlayingPane.LYRICS, NowPlayingPane.STAGE)
    LaunchedEffect(keepOn) {
        onKeepScreenOnChanged(keepOn)
    }

    // 详情页全部弹出返回顶层时，把焦点稳妥归还到当前顶部 Tab（点播自动切入播放页时除外）
    val hasDetail = backStack.isNotEmpty()
    LaunchedEffect(hasDetail) {
        if (hadDetail && !hasDetail) {
            if (suppressNextDetailReturnFocus) {
                suppressNextDetailReturnFocus = false
            } else if (!(selectedTab == RootTab.NOW_PLAYING && (nowPlayingPane == NowPlayingPane.STAGE || nowPlayingImmersive))) {
                runCatching { tabFocusRequesters[selectedTab]?.requestFocus() }
            }
        }
        hadDetail = hasDetail
    }

    LaunchedEffect(focusNowPlayingPlayTrigger) {
        if (focusNowPlayingPlayTrigger > 0) {
            repeat(3) {
                withFrameNanos { }
                if (selectedTab == RootTab.NOW_PLAYING && backStack.isEmpty() && nowPlayingPane != NowPlayingPane.STAGE) {
                    if (runCatching { nowPlayingPrimaryFocus.requestFocus(); true }.getOrDefault(false)) {
                        return@LaunchedEffect
                    }
                }
            }
        }
    }

    // 完整 TV 返回键状态机：唤醒隐退 -> 详情 -> 退沉浸 -> 律动退封面（归焦）-> 非首页回首页 -> 首页 2 秒内双按退出
    BackHandler(enabled = true) {
        when {
            stageChromeHidden -> {
                stageChromeHidden = false
            }
            backStack.isNotEmpty() -> {
                backStack.removeAt(backStack.lastIndex)
            }
            selectedTab == RootTab.NOW_PLAYING && nowPlayingImmersive -> {
                nowPlayingImmersive = false
            }
            selectedTab == RootTab.NOW_PLAYING && nowPlayingPane == NowPlayingPane.STAGE -> {
                nowPlayingPane = NowPlayingPane.COVER
                focusNowPlayingPlayTrigger++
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
                    appState.showToast(I18n.t("Press Back again to exit"))
                }
            }
        }
    }

    val topRoute = backStack.lastOrNull()
    val showTopBar = topRoute == null && !(selectedTab == RootTab.NOW_PLAYING && (nowPlayingImmersive || stageChromeHidden))

    CompositionLocalProvider(LocalReducedEffects provides settings.reducedEffects) {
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
                        .padding(start = TVDesign.HorizontalInset, end = TVDesign.HorizontalInset, top = 16.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .focusProperties {
                                enter = { tabFocusRequesters[selectedTab] ?: FocusRequester.Default }
                            }
                            .focusGroup()
                            .clip(CircleShape)
                            .background(Color(0x6612141C))
                            .border(0.5.dp, Color.White.copy(alpha = 0.09f), CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RootTab.entries.forEach { tab ->
                            TVGlassPillTab(
                                title = I18n.t(tab.labelKey),
                                icon = tab.icon,
                                selected = (tab == selectedTab),
                                accent = accent,
                                large = true,
                                useAccentWhenSelected = false,
                                modifier = Modifier
                                    .focusRequester(tabFocusRequesters.getValue(tab))
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        if (tab == RootTab.entries.first()) left = FocusRequester.Cancel
                                        if (tab == RootTab.entries.last()) right = FocusRequester.Cancel
                                        when (selectedTab) {
                                            RootTab.HOME -> if (homeHeroMounted) down = homeHeroPlayFocus
                                            RootTab.NOW_PLAYING -> if (currentTrack != null && nowPlayingPane != NowPlayingPane.STAGE) {
                                                down = nowPlayingPrimaryFocus
                                            }
                                            RootTab.LIBRARY -> down = librarySidebarFocus
                                            RootTab.SETTINGS -> down = settingsSidebarFocus
                                            else -> Unit
                                        }
                                    }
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
                            onOpenNowPlaying = openNowPlayingFromPlayback
                        )
                        is TVRoute.AlbumDetail -> AlbumDetailScreen(
                            album = topRoute.album,
                            sourceId = topRoute.sourceId,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = openNowPlayingFromPlayback
                        )
                        is TVRoute.PlaylistDetail -> PlaylistDetailScreen(
                            playlist = topRoute.playlist,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = openNowPlayingFromPlayback
                        )
                        is TVRoute.ShowDetail -> ShowDetailScreen(
                            show = topRoute.show,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = openNowPlayingFromPlayback
                        )
                        is TVRoute.SectionTracks -> SectionTracksScreen(
                            title = topRoute.title,
                            subtitle = topRoute.subtitle,
                            tracks = topRoute.tracks,
                            tag = topRoute.tag,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = openNowPlayingFromPlayback
                        )
                        is TVRoute.BrowsePage -> BrowsePageDetailScreen(
                            pageId = topRoute.page,
                            fallbackTitle = topRoute.title,
                            appState = appState,
                            onBack = { backStack.removeAt(backStack.lastIndex) },
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = openNowPlayingFromPlayback
                        )
                    }
                } else {
                    when (selectedTab) {
                        RootTab.HOME -> HomeScreen(
                            appState,
                            heroPlayFocus = homeHeroPlayFocus,
                            onHeroMounted = { homeHeroMounted = it },
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = openNowPlayingFromPlayback,
                            onOpenSettings = { selectedTab = RootTab.SETTINGS }
                        )
                        RootTab.SEARCH -> SearchScreen(appState, onNavigate = { backStack.add(it) }, onOpenNowPlaying = openNowPlayingFromPlayback)
                        RootTab.LIBRARY -> LibraryScreen(
                            appState = appState,
                            sidebarFocus = librarySidebarFocus,
                            onNavigate = { backStack.add(it) },
                            onOpenNowPlaying = openNowPlayingFromPlayback
                        )
                        RootTab.NOW_PLAYING -> NowPlayingScreen(
                            appState = appState,
                            selectedPane = nowPlayingPane,
                            isImmersive = nowPlayingImmersive,
                            primaryPlayFocus = nowPlayingPrimaryFocus,
                            onToggleImmersive = { nowPlayingImmersive = !nowPlayingImmersive },
                            onChromeHiddenChanged = { stageChromeHidden = it },
                            onSelectPane = { nowPlayingPane = it },
                            onGoHome = { selectedTab = RootTab.HOME },
                            onNavigate = { backStack.add(it) }
                        )
                        RootTab.SETTINGS -> SettingsScreen(appState, companion, sidebarFocus = settingsSidebarFocus)
                    }
                }
            }
        }

        // 底部液态玻璃 Toast（在正在播放页自动抬升避让底部模式栏）
        val toastBottom = if (topRoute == null && selectedTab == RootTab.NOW_PLAYING) 64.dp else 24.dp
        AnimatedVisibility(
            visible = !toast.isNullOrBlank(),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = toastBottom)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier
                    .shadow(12.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xE8161922))
                    .border(0.8.dp, TVDesign.GlassTopHighlightBorder, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(TVIcons.CheckmarkCircleFill, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                Text(toast.orEmpty(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    // 大屏原生扫码登录弹窗（支持酷狗 / 网易云 / B站 / 汽水等直出二维码秒登）
    if ((isSigningIn || signInPrompt != null || !signInError.isNullOrBlank()) &&
        webSignIn == null && externalAuthUrl.isNullOrBlank()
    ) {
        val sourceName = remember(signInTargetSourceId) {
            signInTargetSourceId?.let { appState.sourceForId(it)?.info()?.name }
                ?: appState.activeSource.info().name
        }
        val primaryFocus = remember { FocusRequester() }
        LaunchedEffect(signInError, isSigningIn, signInTargetSourceId) {
            withFrameNanos { }
            runCatching { primaryFocus.requestFocus() }
        }
        Dialog(
            onDismissRequest = { appState.dismissSignIn() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = TVDesign.HorizontalInset)
                    .width(680.dp)
                    .heightIn(min = 286.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF5141720))
                    .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(22.dp))
                    .padding(28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(32.dp)
            ) {
                val qr = signInPrompt?.qr
                if (!qr.isNullOrBlank()) {
                    TVQRCodeView(qr, size = 220.dp)
                } else {
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(color = accent, modifier = Modifier.size(38.dp), strokeWidth = 3.dp)
                        } else {
                            Icon(
                                TVIcons.QrCode,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.45f),
                                modifier = Modifier.size(72.dp)
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(sourceName, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(
                        signInPrompt?.text ?: I18n.t("Preparing sign-in…"),
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (!signInError.isNullOrBlank()) {
                        Text(
                            signInError.orEmpty(),
                            color = Color(0xFFFF9F0A),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x28FF9F0A))
                                .border(1.dp, Color(0x55FF9F0A), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!signInError.isNullOrBlank() && !isSigningIn && !signInTargetSourceId.isNullOrBlank()) {
                            TVActionPillButton(
                                title = I18n.t("Retry"),
                                icon = TVIcons.ArrowClockwise,
                                prominent = true,
                                accent = accent,
                                modifier = Modifier
                                    .focusRequester(primaryFocus)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        down = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                    }
                            ) { appState.retrySignIn() }
                            TVActionPillButton(
                                title = I18n.t("Cancel"),
                                icon = TVIcons.Xmark,
                                prominent = false,
                                accent = accent,
                                modifier = Modifier.focusProperties {
                                    up = FocusRequester.Cancel
                                    down = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                }
                            ) { appState.dismissSignIn() }
                        } else {
                            TVActionPillButton(
                                title = I18n.t("Cancel"),
                                icon = TVIcons.Xmark,
                                prominent = false,
                                accent = accent,
                                modifier = Modifier
                                    .focusRequester(primaryFocus)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        down = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                    }
                            ) { appState.dismissSignIn() }
                        }
                    }
                }
            }
        }
    }

    // 手机伴侣网页 Cookie / 外部 OAuth 接管弹窗（纯网页登录插件兜底）
    val ws = webSignIn
    val extUrl = externalAuthUrl
    if (ws != null || !extUrl.isNullOrBlank()) {
        val pluginName = remember(ws?.pluginName, signInTargetSourceId) {
            ws?.pluginName?.takeIf { it.isNotBlank() }
                ?: signInTargetSourceId?.let { appState.sourceForId(it)?.info()?.name }
                ?: appState.activeSource.info().name
        }
        val cancelFocus = remember { FocusRequester() }
        LaunchedEffect(ws?.id, extUrl) {
            companion.ensureHealthy()
            withFrameNanos { }
            runCatching { cancelFocus.requestFocus() }
        }
        Dialog(
            onDismissRequest = { appState.dismissSignIn() },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = TVDesign.HorizontalInset)
                    .width(700.dp)
                    .heightIn(min = 300.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF5141720))
                    .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(22.dp))
                    .padding(28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(32.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TVQRCodeView(
                        companionStatus.baseURLString.ifEmpty { extUrl ?: ws?.url.orEmpty() },
                        size = 210.dp
                    )
                    Text(
                        I18n.t("Scan with iPhone on Same Wi-Fi"),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(TVIcons.QrCode, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                        Text(I18n.t("Complete Sign-In on iPhone"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("$pluginName · ${I18n.t("Web Sign-In Relay")}", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        I18n.t("Companion Step 1"),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp
                    )
                    if (companionStatus.baseURLString.isNotBlank()) {
                        Text(
                            companionStatus.baseURLString,
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.09f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    if (!ws?.until.isNullOrEmpty()) {
                        Text(
                            "Required: ${ws?.until.orEmpty().joinToString(", ")}",
                            color = Color.White.copy(alpha = 0.62f),
                            fontSize = 11.sp
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    TVActionPillButton(
                        title = I18n.t("Cancel"),
                        icon = TVIcons.Xmark,
                        prominent = false,
                        accent = accent,
                        modifier = Modifier
                            .focusRequester(cancelFocus)
                            .focusProperties {
                                up = FocusRequester.Cancel
                                down = FocusRequester.Cancel
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                            }
                    ) { appState.dismissSignIn() }
                }
            }
        }
    }
    }
}
