package com.mojieniko.mygomusic.mobile.ui.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.mobile.ui.components.MobileArtworkImage
import com.mojieniko.mygomusic.mobile.ui.components.MobileBrowseLinkCard
import com.mojieniko.mygomusic.mobile.ui.components.MobileInlineTopBar
import com.mojieniko.mygomusic.mobile.ui.components.MobilePosterCard
import com.mojieniko.mygomusic.mobile.ui.components.MobileSourceSwitcherPill
import com.mojieniko.mygomusic.mobile.ui.components.MobileStationCard
import com.mojieniko.mygomusic.mobile.ui.components.MobileTrackRow
import com.mojieniko.mygomusic.mobile.ui.detail.MobileDetailRoute
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropFogMath
import com.mojieniko.mygomusic.tv.core.lyrics.DailyFeatureCardMath
import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.Artist
import com.mojieniko.mygomusic.tv.core.model.BrowseLink
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.MusicSection
import com.mojieniko.mygomusic.tv.core.model.Playlist
import com.mojieniko.mygomusic.tv.core.model.Show
import com.mojieniko.mygomusic.tv.core.model.Station
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.sin

/**
 * 手机端首页（1:1 复刻 ios26-home.jpg）：
 * - 三栏 Inline 居中导航栏（左上红点红字音源切换 / 居中「首页」/ 右上账号头像）；
 * - OLED 纯黑/纯白画布 + 黑胶唱片 Hero 主卡（同心弧线 + 单个纯白胶囊按钮 + 3 层封面叠放）；
 * - 纯净专辑/歌单/单曲分区（强调色无箭头「查看全部」）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileHomeScreen(
    appState: AppState,
    bottomPadding: Dp,
    onOpenDetail: (MobileDetailRoute) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
    onTrackMoreClick: (Track) -> Unit = {}
) {
    val colors = LocalMobileColors.current
    val scope = rememberCoroutineScope()

    val browse by appState.homeBrowse.collectAsState()
    val isLoading by appState.isLoadingHome.collectAsState()
    val homeError by appState.homeError.collectAsState()
    val recentTracks by appState.recentTracks.collectAsState()
    val activeSourceId by appState.activeSourceId.collectAsState()
    val pluginSources by appState.pluginSources.collectAsState()
    val accounts by appState.accountsBySource.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()

    val lang = I18n.languageCode()
    val sourceOptions: List<Pair<String, String>> = remember(pluginSources, lang) {
        buildList {
            pluginSources.forEach { src ->
                val displayName = src.info().name.takeIf { it.isNotBlank() }
                    ?: src.manifest.name?.takeIf { it.isNotBlank() }
                    ?: src.manifest.id
                add(src.manifest.id to displayName)
            }
            add("local" to I18n.t("Local Music"))
        }
    }
    val activeSourceName = remember(activeSourceId, sourceOptions, lang) {
        sourceOptions.firstOrNull { it.first == activeSourceId }?.second ?: I18n.t("Home")
    }
    val activeAccount = accounts[activeSourceId]
    val activeSource = remember(activeSourceId, pluginSources) {
        appState.sourceForId(activeSourceId)
    }
    val activeSourceInfo = remember(activeSource) { activeSource?.info() }
    val homeTitle = remember(activeSourceInfo, lang) {
        activeSourceInfo?.navigation?.firstOrNull { it.builtin == "home" }?.title?.takeIf { it.isNotBlank() }
            ?: I18n.t("Home")
    }
    val downloadedKeys by appState.downloadedTrackKeys.collectAsState()

    // 严格对齐 Apple BrowseSectionsStack：取首个含歌曲分区作为 Hero 主卡并从下方剔除，仅无含歌曲分区时 fallback 最近播放
    val rawSections = remember(browse) {
        browse?.sections.orEmpty().filter { !it.isEmpty }
    }
    val leadTrackSectionIndex = remember(rawSections) {
        rawSections.indexOfFirst { !it.tracks.isNullOrEmpty() }
    }
    val leadSection: MusicSection? = remember(rawSections, leadTrackSectionIndex) {
        if (leadTrackSectionIndex >= 0) rawSections[leadTrackSectionIndex] else null
    }
    val heroTracks = remember(leadSection, recentTracks) {
        leadSection?.tracks?.takeIf { it.isNotEmpty() } ?: recentTracks
    }
    val heroTitle = remember(leadSection, recentTracks, lang) {
        leadSection?.title?.takeIf { it.isNotBlank() }
            ?: if (recentTracks.isNotEmpty()) I18n.t("Recently Played") else I18n.t("Daily Picks")
    }

    val isQueueFromHero = remember(currentTrack?.compositeKey, heroTracks) {
        DailyFeatureCardMath.isQueueActive(appState.player.orderedQueue, currentTrack, heroTracks)
    }

    val sections = remember(rawSections, leadTrackSectionIndex) {
        if (leadTrackSectionIndex >= 0) {
            rawSections.filterIndexed { i, _ -> i != leadTrackSectionIndex }
        } else {
            rawSections
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        MobileInlineTopBar(
            title = homeTitle,
            leading = {
                MobileSourceSwitcherPill(
                    activeSourceName = activeSourceName,
                    sources = sourceOptions,
                    onSelect = { id -> appState.switchSource(id) },
                    accountName = activeAccount?.name,
                    canSignIn = activeSource?.can("signIn") == true,
                    onSignIn = { appState.startSignIn(activeSourceId) },
                    onSignOut = { scope.launch { appState.signOut(activeSourceId) } }
                )
            },
            trailing = if (activeAccount != null) {
                {
                    val accountPage = activeAccount.page
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) Color(0xFF1A1A1D).copy(alpha = 0.92f) else colors.pillUnselected)
                            .border(0.8.dp, if (colors.isDark) colors.glassHighlight else colors.glassBorder, CircleShape)
                            .clickable {
                                if (!accountPage.isNullOrBlank()) {
                                    onOpenDetail(MobileDetailRoute.BrowseDetail(accountPage, I18n.t("My Page")))
                                } else {
                                    appState.showToast(activeAccount.name)
                                }
                            }
                            .padding(start = 6.dp, end = if (!accountPage.isNullOrBlank()) 9.dp else 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val avatar = activeAccount.imageUrl
                        if (!avatar.isNullOrBlank()) {
                            MobileArtworkImage(
                                url = avatar,
                                contentDescription = activeAccount.name,
                                shape = CircleShape,
                                sizeHintPx = 120,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = activeAccount.name.firstOrNull()?.uppercase() ?: "M",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = activeAccount.name,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 76.dp)
                        )
                        if (!accountPage.isNullOrBlank()) {
                            Icon(
                                imageVector = TVIcons.ChevronRight,
                                contentDescription = null,
                                tint = colors.textSecondary.copy(alpha = 0.65f),
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            } else null
        )

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = { appState.requestRefreshActiveSource() },
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = bottomPadding)
            ) {
                // Hero 黑胶唱片主视觉卡（1:1 复刻 DailyFeatureCardView / ios26-home.jpg）
                if (heroTracks.isNotEmpty()) {
                    item(key = "hero") {
                        MobileDailyFeatureCard(
                            title = heroTitle,
                            tracks = heroTracks,
                            isQueueFromCard = isQueueFromHero,
                            isPlayingFromCard = isQueueFromHero && isPlaying,
                            onPlay = {
                                if (isQueueFromHero) {
                                    appState.player.togglePlay()
                                } else {
                                    val startIdx = heroTracks.indexOfFirst { it.unavailable != true }.coerceAtLeast(0)
                                    appState.player.playQueue(heroTracks, startIdx)
                                }
                            },
                            onOpen = {
                                val lead = leadSection
                                if (lead != null) {
                                    val morePage = lead.morePage
                                    val pageTitle = lead.pageTitle?.takeIf { it.isNotBlank() } ?: heroTitle
                                    if (!morePage.isNullOrBlank()) {
                                        onOpenDetail(MobileDetailRoute.BrowseDetail(morePage, pageTitle))
                                    } else {
                                        onOpenDetail(MobileDetailRoute.SectionTracks(pageTitle, heroTracks))
                                    }
                                } else {
                                    onOpenDetail(MobileDetailRoute.RecentTracks)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                // 空态 / 加载中 / 错误态
                if (browse == null && isLoading && heroTracks.isEmpty()) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 80.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp)
                        }
                    }
                } else if (browse == null && !homeError.isNullOrBlank()) {
                    item(key = "error") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 64.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = homeError.orEmpty(),
                                color = colors.textSecondary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = { appState.requestRefreshActiveSource() },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                                ) {
                                    Text(I18n.t("Retry"))
                                }
                                Button(
                                    onClick = onOpenSettings,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.elevatedSurface)
                                ) {
                                    Text(I18n.t("Settings"), color = colors.textPrimary)
                                }
                            }
                        }
                    }
                }

                // 首次装机或完全空态引导卡片
                if (!isLoading && homeError.isNullOrBlank() && heroTracks.isEmpty() && sections.isEmpty()) {
                    item(key = "welcome_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 24.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(colors.elevatedSurface)
                                .border(0.6.dp, colors.glassBorder, RoundedCornerShape(22.dp))
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = TVIcons.Sparkles,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = if (pluginSources.isEmpty()) "欢迎使用 MyGo Music" else "当前音源暂无推荐内容",
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (pluginSources.isEmpty()) {
                                    "前往设置页的插件商店安装音源插件，或导入本地无损音频即可开始听歌"
                                } else {
                                    "下拉刷新或切换其他音源"
                                },
                                color = colors.textSecondary,
                                fontSize = 13.5.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(20.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (activeSource?.can("signIn") == true && activeAccount == null) {
                                    Button(
                                        onClick = { appState.startSignIn(activeSourceId) },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = I18n.t("Sign In"),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = onOpenSettings,
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = if (pluginSources.isEmpty()) I18n.t("Open Plugin Store") else I18n.t("Open Settings"),
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Button(
                                    onClick = { appState.requestRefreshActiveSource() },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.pillUnselected),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = I18n.t("Refresh"),
                                        color = colors.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                // 首页各分区
                sections.forEachIndexed { idx, section ->
                    item(key = "sec_${idx}_${section.title.orEmpty()}") {
                        MobileHomeSectionView(
                            section = section,
                            currentTrackKey = currentTrack?.compositeKey,
                            isPlaying = isPlaying,
                            likedMap = likedMap,
                            downloadedKeys = downloadedKeys,
                            onPlayTracks = { tracks, index ->
                                appState.player.playQueue(tracks, index)
                            },
                            canLikeTrack = { track ->
                                appState.sourceForId(track.source)?.can("like") == true
                            },
                            onToggleLike = { track -> scope.launch { appState.toggleLike(track) } },
                            onSwipePlayNext = { track ->
                                appState.player.playNext(track)
                                appState.showToast(I18n.t("Added to Play Next"))
                            },
                            onSwipeDownload = { track ->
                                scope.launch { appState.downloadTrackForOffline(track) }
                            },
                            onTrackMoreClick = onTrackMoreClick,
                            onOpenPlaylist = { onOpenDetail(MobileDetailRoute.PlaylistDetail(it)) },
                            onOpenAlbum = { onOpenDetail(MobileDetailRoute.AlbumDetail(it)) },
                            onOpenArtist = { onOpenDetail(MobileDetailRoute.ArtistDetail(it)) },
                            onOpenShow = { onOpenDetail(MobileDetailRoute.ShowDetail(it)) },
                            onStartStation = { st ->
                                scope.launch {
                                    appState.startStation(st)
                                    onOpenNowPlaying()
                                }
                            },
                            onOpenTracksMore = { title, tracks ->
                                onOpenDetail(MobileDetailRoute.SectionTracks(title, tracks))
                            },
                            onOpenBrowse = { page, title ->
                                onOpenDetail(MobileDetailRoute.BrowseDetail(page, title))
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 1:1 复刻 Apple `DailyFeatureCardView`（ios26-home.jpg）：
 * 封面主色渐变 + 同心黑胶弧线 + 单个纯白胶囊按钮 + 右侧 3 层错落封面叠放与滑出黑胶唱片。
 */
@Composable
private fun MobileDailyFeatureCard(
    title: String,
    tracks: List<Track>,
    isQueueFromCard: Boolean,
    isPlayingFromCard: Boolean,
    onPlay: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalMobileColors.current
    val rgbVersion by ArtworkLoader.rgbVersion.collectAsState()

    val coverURLs = remember(tracks) { DailyFeatureCardMath.featuredCoverURLs(tracks, 3) }
    val primaryCoverUrl = coverURLs.firstOrNull() ?: tracks.firstOrNull()?.album?.imageUrl
    val summary = remember(tracks) { DailyFeatureCardMath.artistSummary(tracks) }

    LaunchedEffect(primaryCoverUrl) {
        ArtworkLoader.ensureBackdrop(context, primaryCoverUrl)
    }

    val dominantRgb = remember(primaryCoverUrl, rgbVersion) {
        ArtworkLoader.cachedRGB(primaryCoverUrl)
    }
    val blurredCover = remember(primaryCoverUrl, rgbVersion) {
        ArtworkLoader.cachedBlurredBackdrop(primaryCoverUrl)
    }

    val (deepRgb, richRgb, glowRgb) = remember(dominantRgb) {
        BackdropFogMath.dailyCardColors(dominantRgb)
    }
    val deepColor = Color(deepRgb.safeR.toFloat(), deepRgb.safeG.toFloat(), deepRgb.safeB.toFloat())
    val richColor = Color(richRgb.safeR.toFloat(), richRgb.safeG.toFloat(), richRgb.safeB.toFloat())
    val glowColor = Color(glowRgb.safeR.toFloat(), glowRgb.safeG.toFloat(), glowRgb.safeB.toFloat())

    var animTimeSec by remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(isPlayingFromCard) {
        if (!isPlayingFromCard) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                    animTimeSec += dt
                }
                lastNs = ns
            }
        }
    }

    val cardShape = RoundedCornerShape(22.dp)
    val sleeveRotation by animateFloatAsState(
        targetValue = if (isPlayingFromCard) -1.5f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "sleeveRot"
    )
    val sleeveSize = 106.dp
    val recordSize = 98.dp
    val pullOutDp by animateDpAsState(
        targetValue = if (isQueueFromCard) sleeveSize * 0.34f else sleeveSize * 0.25f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
        label = "vinylPullOut"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(186.dp)
            .shadow(
                elevation = if (colors.isDark) 14.dp else 10.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = 0.40f),
                spotColor = deepColor.copy(alpha = 0.45f)
            )
            .clip(cardShape)
            .background(deepColor)
            .border(0.85.dp, Color.White.copy(alpha = 0.14f), cardShape)
            .clickable(onClick = onOpen)
    ) {
        val density = LocalDensity.current
        val cardWPx = with(density) { maxWidth.toPx() }
        val cardHPx = with(density) { maxHeight.toPx() }
        val trailingPx = with(density) { 14.dp.toPx() }
        val stackWPx = with(density) { 154.dp.toPx() }
        val sleeveCenterOffsetPx = with(density) { (sleeveSize * 0.08f).toPx() }
        val pullOutPx = with(density) { pullOutDp.toPx() }
        val recordRadiusPx = with(density) { (recordSize / 2).toPx() }
        val recordCenterX = cardWPx - trailingPx - stackWPx * 0.5f + sleeveCenterOffsetPx + pullOutPx
        val recordCenterY = cardHPx * 0.5f

        // 1. 底层渐变
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        0.08f to deepColor,
                        0.84f to richColor,
                        1.0f to richColor.copy(alpha = 0.85f)
                    )
                )
        )

        // 2. 模糊封面底纹
        if (blurredCover != null && !blurredCover.isRecycled) {
            Image(
                bitmap = blurredCover.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.18f
                        scaleY = 1.18f
                        alpha = 0.24f
                    }
            )
        }

        // 3. 左侧压暗渐变（保证白色标题高对比）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to deepColor.copy(alpha = 0.88f),
                        0.62f to Color.Transparent
                    )
                )
        )

        // 4. 径向辉光 + 同心圆环黑胶纹理弧线
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(recordCenterX, recordCenterY)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.34f), Color.Transparent),
                    center = center,
                    radius = with(density) { 126.dp.toPx() }
                ),
                center = center,
                radius = with(density) { 126.dp.toPx() }
            )

            val gap = with(density) { 16.dp.toPx() }
            val ripple = if (isPlayingFromCard) ((animTimeSec * (gap / 6.0)) % gap).toFloat() else 0f
            var r = recordRadiusPx + with(density) { 6.dp.toPx() } + ripple
            val maxR = max(size.width, size.height) * 1.15f
            while (r < maxR) {
                val falloff = 1f - (r - recordRadiusPx) / (size.height * 1.45f)
                val fadeIn = ((r - recordRadiusPx - with(density) { 6.dp.toPx() }) / gap).coerceIn(0f, 1f)
                val alpha = 0.11f * falloff * fadeIn
                if (alpha <= 0.005f) break
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = r,
                    center = center,
                    style = Stroke(width = with(density) { 1.dp.toPx() })
                )
                r += gap
            }
        }

        // 5. 前景信息列 + 右侧 3 层封面与旋转黑胶
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Top
            ) {
                Text(
                    text = I18n.today(),
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp,
                    maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = summary,
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.weight(1f))

                // 单个纯白胶囊主按钮（1:1 对齐 DailyHeroPlayPillButton：播放中=动态音柱，暂停=继续播放，未播=播放）
                val heroInk = Color(0xFF1D1D1F)
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .shadow(10.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (isPlayingFromCard) {
                        com.mojieniko.mygomusic.mobile.ui.components.MobileEqualizerBars(
                            isPlaying = true,
                            color = colors.accent,
                            barCount = 3
                        )
                        Text(
                            text = I18n.t("Playing"),
                            color = heroInk,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    } else {
                        Icon(
                            imageVector = TVIcons.PlayFill,
                            contentDescription = null,
                            tint = heroInk,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isQueueFromCard) I18n.t("Resume") else I18n.t("Play"),
                            color = heroInk,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            // 右侧 3 层错落封面 + 滑出旋转黑胶
            Box(
                modifier = Modifier
                    .width(154.dp)
                    .height(sleeveSize + 10.dp),
                contentAlignment = Alignment.Center
            ) {
                val sleeveCenterOffsetDp = sleeveSize * 0.08f
                val thirdSize = sleeveSize * 0.78f
                val secondSize = sleeveSize * 0.89f

                // 第 3 张封面
                if (coverURLs.size >= 3) {
                    MobileArtworkImage(
                        url = coverURLs[2],
                        contentDescription = null,
                        shape = RoundedCornerShape(9.dp),
                        sizeHintPx = 240,
                        modifier = Modifier
                            .offset(x = sleeveCenterOffsetDp - sleeveSize * 0.35f, y = 2.dp)
                            .size(thirdSize)
                            .graphicsLayer {
                                rotationZ = -11f
                                alpha = 0.88f
                            }
                            .shadow(10.dp, RoundedCornerShape(9.dp))
                    )
                }

                // 第 2 张封面
                if (coverURLs.size >= 2) {
                    MobileArtworkImage(
                        url = coverURLs[1],
                        contentDescription = null,
                        shape = RoundedCornerShape(10.dp),
                        sizeHintPx = 240,
                        modifier = Modifier
                            .offset(x = sleeveCenterOffsetDp - sleeveSize * 0.18f, y = 1.dp)
                            .size(secondSize)
                            .graphicsLayer {
                                rotationZ = -5.4f
                                alpha = 0.95f
                            }
                            .shadow(12.dp, RoundedCornerShape(10.dp))
                    )
                }

                // 黑胶唱片
                Box(
                    modifier = Modifier
                        .offset(x = sleeveCenterOffsetDp + pullOutDp)
                        .size(recordSize)
                        .graphicsLayer {
                            rotationZ = if (isPlayingFromCard) ((animTimeSec * 28.0) % 360.0).toFloat() else 0f
                        }
                        .shadow(10.dp, CircleShape)
                        .clip(CircleShape)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val r = size.minDimension / 2f
                        val c = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF1E1E20), Color(0xFF0A0A0C), Color(0xFF161618)),
                                center = c,
                                radius = r
                            ),
                            radius = r,
                            center = c
                        )
                        // 对角高光反光扇区
                        drawArc(
                            color = Color.White.copy(alpha = 0.10f),
                            startAngle = -38f,
                            sweepAngle = 44f,
                            useCenter = true,
                            topLeft = Offset.Zero,
                            size = Size(size.width, size.height)
                        )
                        drawArc(
                            color = Color.White.copy(alpha = 0.08f),
                            startAngle = 142f,
                            sweepAngle = 44f,
                            useCenter = true,
                            topLeft = Offset.Zero,
                            size = Size(size.width, size.height)
                        )
                        // 细密唱片纹路
                        listOf(0.56f, 0.65f, 0.74f, 0.82f, 0.90f, 0.96f).forEach { frac ->
                            drawCircle(
                                color = Color.White.copy(alpha = 0.07f),
                                radius = r * frac,
                                center = c,
                                style = Stroke(width = 1f)
                            )
                        }
                    }
                    // 中心圆形专辑标签
                    MobileArtworkImage(
                        url = primaryCoverUrl,
                        contentDescription = null,
                        shape = CircleShape,
                        sizeHintPx = 120,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(recordSize * 0.34f)
                    )
                    // 轴心黑孔
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0C0C0E))
                    )
                }

                // 第 1 张主封面套
                MobileArtworkImage(
                    url = primaryCoverUrl,
                    contentDescription = title,
                    shape = RoundedCornerShape(11.5.dp),
                    sizeHintPx = 420,
                    modifier = Modifier
                        .offset(x = sleeveCenterOffsetDp, y = if (isPlayingFromCard) (-1).dp else 0.dp)
                        .size(sleeveSize)
                        .graphicsLayer { rotationZ = sleeveRotation }
                        .shadow(14.dp, RoundedCornerShape(11.5.dp))
                        .border(0.6.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(11.5.dp))
                )
            }
        }
    }
}

@Composable
private fun MobileHomeSectionView(
    section: MusicSection,
    currentTrackKey: String?,
    isPlaying: Boolean,
    likedMap: Map<String, Boolean>,
    downloadedKeys: Set<String>,
    onPlayTracks: (List<Track>, Int) -> Unit,
    canLikeTrack: (Track) -> Boolean = { true },
    onToggleLike: (Track) -> Unit,
    onSwipePlayNext: (Track) -> Unit,
    onSwipeDownload: (Track) -> Unit,
    onTrackMoreClick: (Track) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    onOpenShow: (Show) -> Unit,
    onStartStation: (Station) -> Unit,
    onOpenTracksMore: (String, List<Track>) -> Unit,
    onOpenBrowse: (String, String) -> Unit
) {
    val colors = LocalMobileColors.current
    val title = section.title?.takeIf { it.isNotBlank() }

    Column(modifier = Modifier.padding(top = 24.dp)) {
        if (title != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val hasMore = !section.morePage.isNullOrBlank() || (section.tracks?.size ?: 0) > 6
                if (hasMore) {
                    Text(
                        text = I18n.t("See All"),
                        color = colors.accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                val page = section.morePage
                                if (!page.isNullOrBlank()) onOpenBrowse(page, title)
                                else onOpenTracksMore(title, section.tracks.orEmpty())
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
            }
        }

        if (!section.albums.isNullOrEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(section.albums.orEmpty(), key = { "alb_${it.id}" }) { alb ->
                    MobilePosterCard(
                        title = alb.name,
                        subtitle = alb.artistNames.ifBlank { alb.released },
                        artworkUrl = alb.imageUrl,
                        placeholderIcon = TVIcons.OpticalDisc,
                        onClick = { onOpenAlbum(alb) }
                    )
                }
            }
        }

        if (!section.playlists.isNullOrEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(section.playlists.orEmpty(), key = { "pl_${it.id}" }) { pl ->
                    MobilePosterCard(
                        title = pl.name,
                        subtitle = pl.trackCount?.takeIf { it > 0 }?.let { "$it ${I18n.t("tracks")}" }
                            ?: pl.owner ?: pl.description,
                        artworkUrl = pl.imageUrl,
                        placeholderIcon = TVIcons.MusicNoteList,
                        onClick = { onOpenPlaylist(pl) }
                    )
                }
            }
        }

        if (!section.artists.isNullOrEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(section.artists.orEmpty(), key = { "art_${it.id}" }) { artist ->
                    MobilePosterCard(
                        title = artist.name,
                        subtitle = I18n.t("Artist"),
                        artworkUrl = artist.imageUrl,
                        width = 118.dp,
                        circular = true,
                        placeholderIcon = TVIcons.PersonFill,
                        onClick = { onOpenArtist(artist) }
                    )
                }
            }
        }

        if (!section.shows.isNullOrEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(section.shows.orEmpty(), key = { "show_${it.id}" }) { show ->
                    MobilePosterCard(
                        title = show.name,
                        subtitle = show.publisher,
                        artworkUrl = show.imageUrl,
                        placeholderIcon = TVIcons.MicFill,
                        onClick = { onOpenShow(show) }
                    )
                }
            }
        }

        if (!section.stations.isNullOrEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(section.stations.orEmpty(), key = { "st_${it.id}" }) { st ->
                    MobileStationCard(
                        title = st.name,
                        subtitle = st.description,
                        artworkUrl = st.imageUrl,
                        onClick = { onStartStation(st) }
                    )
                }
            }
        }

        if (!section.tracks.isNullOrEmpty()) {
            val tracks = section.tracks.orEmpty()
            val visible = tracks.take(6)
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                visible.forEachIndexed { idx, track ->
                    MobileTrackRow(
                        track = track,
                        isCurrent = track.compositeKey == currentTrackKey,
                        isPlaying = isPlaying,
                        isLiked = likedMap[track.compositeKey] == true,
                        isDownloaded = track.compositeKey in downloadedKeys,
                        showDivider = idx < visible.lastIndex,
                        onClick = { onPlayTracks(tracks, idx) },
                        onToggleLike = if (canLikeTrack(track)) ({ onToggleLike(track) }) else null,
                        onMoreClick = { onTrackMoreClick(track) },
                        onSwipePlayNext = { onSwipePlayNext(track) },
                        onSwipeSecondary = { onSwipeDownload(track) }
                    )
                }
            }
        }

        if (!section.links.isNullOrEmpty()) {
            val links = section.links.orEmpty()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                links.forEach { link ->
                    MobileBrowseLinkCard(
                        link = link,
                        onClick = { onOpenBrowse(link.page, link.title) }
                    )
                }
            }
        }
    }
}
