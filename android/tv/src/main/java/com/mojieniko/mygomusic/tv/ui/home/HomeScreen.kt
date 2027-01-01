package com.mojieniko.mygomusic.tv.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropFogMath
import com.mojieniko.mygomusic.tv.core.lyrics.DailyFeatureCardMath
import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.Artist
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.MusicSection
import com.mojieniko.mygomusic.tv.core.model.Playlist
import com.mojieniko.mygomusic.tv.core.model.Show
import com.mojieniko.mygomusic.tv.core.model.Station
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import com.mojieniko.mygomusic.tv.ui.theme.LocalReducedEffects
import com.mojieniko.mygomusic.tv.ui.components.TVActionPillButton
import com.mojieniko.mygomusic.tv.ui.components.TVArtworkImage
import com.mojieniko.mygomusic.tv.ui.components.TVGradientPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVPlaylistPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVStationPosterCard
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mojieniko.mygomusic.tv.ui.components.TVTrackActionDialog
import com.mojieniko.mygomusic.tv.ui.components.TVSectionHeader
import com.mojieniko.mygomusic.tv.ui.components.TVTrackRow
import com.mojieniko.mygomusic.tv.ui.components.rememberArtworkBackdropData
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.launch

sealed interface TVRoute {
    data class AlbumDetail(val album: Album, val sourceId: String? = null) : TVRoute
    data class PlaylistDetail(val playlist: Playlist) : TVRoute
    data class ArtistDetail(val artist: Artist, val sourceId: String? = null) : TVRoute
    data class ShowDetail(val show: Show) : TVRoute
    data class SectionTracks(
        val title: String,
        val subtitle: String?,
        val tracks: List<Track>,
        val tag: String = ""
    ) : TVRoute
    data class BrowsePage(val page: String, val title: String) : TVRoute
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeScreen(
    appState: AppState,
    heroPlayFocus: FocusRequester = remember { FocusRequester() },
    onHeroMounted: (Boolean) -> Unit = {},
    onNavigate: (TVRoute) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val homeBrowse by appState.homeBrowse.collectAsState()
    val isLoading by appState.isLoadingHome.collectAsState()
    val homeError by appState.homeError.collectAsState()
    val recentTracks by appState.recentTracks.collectAsState()
    val likedTracks by appState.likedTracks.collectAsState()
    val myPlaylists by appState.myPlaylists.collectAsState()
    val savedAlbums by appState.savedAlbums.collectAsState()
    val stations by appState.stations.collectAsState()
    val shows by appState.shows.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val settings by appState.settings.collectAsState()
    val accountsBySource by appState.accountsBySource.collectAsState()
    val activeSourceId by appState.activeSourceId.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val queue by appState.player.queue.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val scope = rememberCoroutineScope()
    var menuTrack by remember { mutableStateOf<Pair<List<Track>, Int>?>(null) }

    val customNavItems = remember(homeBrowse, settings.source) {
        appState.activeSource.info().navigation.orEmpty().filter { !it.page.isNullOrBlank() }
    }

    val leadPair = remember(homeBrowse, recentTracks, likedTracks) {
        val secs = homeBrowse?.sections.orEmpty()
        val idx = secs.indexOfFirst { !it.tracks.isNullOrEmpty() }
        when {
            idx >= 0 -> secs[idx] to idx
            recentTracks.isNotEmpty() -> MusicSection(title = I18n.t("Recently Played"), tracks = recentTracks) to null
            likedTracks.isNotEmpty() -> MusicSection(title = I18n.t("Liked Songs"), tracks = likedTracks) to null
            else -> null
        }
    }

    val sections = homeBrowse?.sections.orEmpty()
    val isEmpty = sections.all { it.isEmpty } && recentTracks.isEmpty() && myPlaylists.isEmpty() && savedAlbums.isEmpty() && stations.isEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(TVDesign.SectionSpacing)
    ) {
        // 1. 标志性「每日推荐」3 封面错落黑胶 Hero 大卡（冷启时原位渲染等高骨架，消除布局跳变）
        if (leadPair != null) {
            item(key = "hero") {
                val section = leadPair.first
                val tracks = section.tracks.orEmpty()
                val isQueueActive = DailyFeatureCardMath.isQueueActive(queue, currentTrack, tracks)
                DailyHeroCard(
                    section = section,
                    isPlayingFromCard = isQueueActive && isPlaying,
                    accent = accent,
                    playFocus = heroPlayFocus,
                    onHeroMounted = onHeroMounted,
                    onPlay = {
                        if (isQueueActive) {
                            appState.player.togglePlay()
                        } else if (tracks.isNotEmpty()) {
                            appState.player.playQueue(tracks, 0)
                            onOpenNowPlaying()
                        }
                    },
                    onOpen = {
                        val more = section.morePage?.takeIf { it.isNotBlank() }
                        if (more != null) {
                            onNavigate(
                                TVRoute.BrowsePage(
                                    page = more,
                                    title = section.pageTitle ?: section.title ?: I18n.t("Daily Picks")
                                )
                            )
                        } else {
                            onNavigate(
                                TVRoute.SectionTracks(
                                    title = section.pageTitle ?: section.title ?: I18n.t("Daily Picks"),
                                    subtitle = section.subtitle,
                                    tracks = tracks,
                                    tag = section.title ?: I18n.t("Daily Picks")
                                )
                            )
                        }
                    }
                )
            }
        } else if (isLoading) {
            item(key = "hero-skeleton") {
                DailyHeroSkeletonCard(accent = accent)
            }
        }

        // 1.5 插件自定义导航「探索」横排（首行紧邻 Hero 时显式 up -> heroPlayFocus 防止右侧射穿飞顶栏）
        if (customNavItems.isNotEmpty()) {
            item(key = "explore-nav") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TVSectionHeader(I18n.t("Explore"))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        itemsIndexed(customNavItems) { idx, nav ->
                            val pageId = nav.page.orEmpty()
                            val label = nav.title?.takeIf { it.isNotBlank() } ?: pageId
                            TVActionPillButton(
                                title = label,
                                icon = TVIcons.forNavIcon(nav.icon),
                                prominent = false,
                                accent = accent,
                                modifier = Modifier.focusProperties {
                                    if (leadPair != null) up = heroPlayFocus
                                    if (idx == 0) left = FocusRequester.Cancel
                                    if (idx == customNavItems.lastIndex) right = FocusRequester.Cancel
                                }
                            ) {
                                onNavigate(TVRoute.BrowsePage(pageId, label))
                            }
                        }
                    }
                }
            }
        }

        // 2. 加载 / 错误 / 空态（已展示 Hero 骨架卡时不再重复转圈）
        if (isLoading && isEmpty && leadPair != null) {
            item(key = "loading") {
                Row(
                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text(I18n.t("Loading…"), color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                }
            }
        } else if (!homeError.isNullOrBlank() && isEmpty) {
            item(key = "error") {
                val canSignIn = appState.activeSource.can("signIn") && accountsBySource[activeSourceId] == null
                Column(
                    modifier = Modifier
                        .padding(horizontal = TVDesign.HorizontalInset)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(TVDesign.GlassSurface)
                        .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(14.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(homeError.orEmpty(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (canSignIn) {
                            TVActionPillButton(I18n.t("Sign In"), TVIcons.QrCode, prominent = true, accent = accent) {
                                appState.startSignIn(activeSourceId)
                            }
                        }
                        TVActionPillButton(I18n.t("Retry"), TVIcons.ArrowClockwise, prominent = !canSignIn, accent = accent) {
                            scope.launch { appState.refreshActiveSource() }
                        }
                    }
                }
            }
        } else if (isEmpty) {
            item(key = "empty") {
                val canSignIn = appState.activeSource.can("signIn") && accountsBySource[activeSourceId] == null
                Column(
                    modifier = Modifier
                        .padding(horizontal = TVDesign.HorizontalInset)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(TVDesign.GlassSurface)
                        .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(14.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(I18n.t("Nothing here yet"), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        I18n.t("Scan QR code with your iPhone to install plugins, enter settings or complete web sign-in"),
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (canSignIn) {
                            TVActionPillButton(I18n.t("Sign In"), TVIcons.QrCode, prominent = true, accent = accent) {
                                appState.startSignIn(activeSourceId)
                            }
                        } else {
                            TVActionPillButton(I18n.t("Open Settings"), TVIcons.GearshapeFill, prominent = true, accent = accent) {
                                onOpenSettings()
                            }
                        }
                    }
                }
            }
        }

        // 3. Home Browse 其余分区
        val firstNonEmptySecIdx = sections.indexOfFirst { idxSec ->
            val s = if (sections.indexOf(idxSec) == leadPair?.second) idxSec.copy(tracks = null) else idxSec
            !s.isEmpty
        }
        sections.forEachIndexed { idx, rawSec ->
            val sec = if (idx == leadPair?.second) rawSec.copy(tracks = null) else rawSec
            if (!sec.isEmpty) {
                val upToHero = (leadPair != null && customNavItems.isEmpty() && idx == firstNonEmptySecIdx)
                item(key = "sec-$idx-${sec.title.orEmpty()}") {
                    BrowseSectionBlock(
                        section = sec,
                        currentTrackKey = currentTrack?.compositeKey,
                        isPlaying = isPlaying,
                        accent = accent,
                        upToHeroFocus = if (upToHero) heroPlayFocus else null,
                        navIconByPage = customNavItems.associate { it.page.orEmpty() to it.icon },
                        onPlayTracks = { list, i ->
                            appState.player.playQueue(list, i)
                            onOpenNowPlaying()
                        },
                        likedKeys = likedMap,
                        onTrackLongClick = { list, i -> menuTrack = list to i },
                        onNavigate = onNavigate
                    )
                }
            }
        }

        // 4. 补充歌单 / 专辑 / 电台货架
        if (myPlaylists.isNotEmpty() && sections.none { !it.playlists.isNullOrEmpty() }) {
            item(key = "playlists-shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TVSectionHeader(I18n.t("Playlists"))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
                    ) {
                        items(myPlaylists, key = { it.id }) { pl ->
                            TVPlaylistPosterCard(pl.name, pl.owner, pl.imageUrl) {
                                onNavigate(TVRoute.PlaylistDetail(pl))
                            }
                        }
                    }
                }
            }
        }

        if (savedAlbums.isNotEmpty() && sections.none { !it.albums.isNullOrEmpty() }) {
            item(key = "albums-shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TVSectionHeader(I18n.t("Albums"))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
                    ) {
                        items(savedAlbums, key = { it.id }) { alb ->
                            TVPosterCard(alb.name, alb.artistNames, alb.imageUrl) {
                                onNavigate(TVRoute.AlbumDetail(alb))
                            }
                        }
                    }
                }
            }
        }

        if (stations.isNotEmpty()) {
            item(key = "stations-shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TVSectionHeader(I18n.t("Stations"))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
                    ) {
                        itemsIndexed(stations, key = { _, it -> it.id }) { idx, st ->
                            TVStationPosterCard(
                                title = st.name,
                                subtitle = st.description,
                                imageUrl = st.imageUrl,
                                modifier = Modifier.focusProperties {
                                    if (idx == 0) left = FocusRequester.Cancel
                                    if (idx == stations.lastIndex) right = FocusRequester.Cancel
                                }
                            ) {
                                scope.launch {
                                    val tracks = runCatching { appState.activeSource.stationNext(st.id) }.getOrDefault(emptyList())
                                    if (tracks.isNotEmpty()) {
                                        appState.player.playQueue(tracks, 0)
                                        onOpenNowPlaying()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (shows.isNotEmpty() && sections.none { !it.shows.isNullOrEmpty() }) {
            item(key = "shows-shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TVSectionHeader(I18n.t("Podcasts"))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
                    ) {
                        items(shows, key = { it.id }) { sh ->
                            TVPosterCard(sh.name, sh.publisher, sh.imageUrl) {
                                onNavigate(TVRoute.ShowDetail(sh))
                            }
                        }
                    }
                }
            }
        }
    }

    menuTrack?.let { (list, idx) ->
        val tr = list.getOrNull(idx)
        if (tr != null) {
            TVTrackActionDialog(
                track = tr,
                isLiked = likedMap[tr.compositeKey] == true,
                accent = accent,
                onPlay = { appState.player.playQueue(list, idx); onOpenNowPlaying() },
                onPlayNext = { appState.player.playNext(tr); appState.showToast(I18n.t("Playing next")) },
                onEnqueue = { appState.player.enqueue(tr); appState.showToast(I18n.t("Added to Up Next")) },
                onToggleLike = { scope.launch { appState.toggleLike(tr) } },
                onOpenAlbum = tr.album.id.takeIf { it.isNotBlank() }?.let { { onNavigate(TVRoute.AlbumDetail(tr.album, tr.source)) } },
                onSelectArtist = { ar -> onNavigate(TVRoute.ArtistDetail(ar, tr.source)) },
                onDismiss = { menuTrack = null }
            )
        }
    }
}

@Composable
private fun DailyHeroSkeletonCard(accent: Color) {
    val inf = rememberInfiniteTransition(label = "heroSkel")
    val pulse by inf.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.18f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Reverse),
        label = "heroSkelPulse"
    )
    val shape = RoundedCornerShape(TVDesign.HeroCornerRadius)
    Box(
        modifier = Modifier
            .padding(horizontal = TVDesign.HorizontalInset)
            .fillMaxWidth()
            .height(172.dp)
            .shadow(14.dp, shape)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A1D28), accent.copy(alpha = 0.16f), Color(0xFF14161F))
                )
            )
            .border(0.8.dp, Color.White.copy(alpha = 0.12f), shape)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.width(86.dp).height(11.dp).clip(CircleShape).background(Color.White.copy(alpha = pulse)))
                Box(modifier = Modifier.width(190.dp).height(26.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = pulse * 1.2f)))
                Box(modifier = Modifier.width(240.dp).height(12.dp).clip(CircleShape).background(Color.White.copy(alpha = pulse * 0.85f)))
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(modifier = Modifier.width(82.dp).height(30.dp).clip(CircleShape).background(accent.copy(alpha = 0.35f)))
                    Box(modifier = Modifier.width(96.dp).height(30.dp).clip(CircleShape).background(Color.White.copy(alpha = pulse)))
                }
            }
            Box(modifier = Modifier.width(230.dp).height(132.dp), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.size(104.dp).offset(x = 46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)))
                Box(modifier = Modifier.size(120.dp).offset(x = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = pulse)))
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DailyHeroCard(
    section: MusicSection,
    isPlayingFromCard: Boolean,
    accent: Color,
    playFocus: FocusRequester,
    onHeroMounted: (Boolean) -> Unit,
    onPlay: () -> Unit,
    onOpen: () -> Unit
) {
    DisposableEffect(Unit) {
        onHeroMounted(true)
        onDispose { onHeroMounted(false) }
    }
    val tracks = section.tracks.orEmpty()
    val covers = remember(tracks) { DailyFeatureCardMath.featuredCoverURLs(tracks, 3) }
    val primaryUrl = covers.firstOrNull()
    val (rgb, blurredBitmap) = rememberArtworkBackdropData(primaryUrl)
    val blurredImage = remember(blurredBitmap) { blurredBitmap?.takeIf { !it.isRecycled }?.asImageBitmap() }
    val (targetDeep, targetRich, targetGlow) = remember(rgb) {
        val (d, r, g) = BackdropFogMath.dailyCardColors(rgb)
        Triple(
            Color(d.safeR.toFloat(), d.safeG.toFloat(), d.safeB.toFloat()),
            Color(r.safeR.toFloat(), r.safeG.toFloat(), r.safeB.toFloat()),
            Color(g.safeR.toFloat(), g.safeG.toFloat(), g.safeB.toFloat())
        )
    }
    val deep by animateColorAsState(targetDeep, tween(600), label = "heroDeep")
    val rich by animateColorAsState(targetRich, tween(600), label = "heroRich")
    val glow by animateColorAsState(targetGlow, tween(600), label = "heroGlow")
    val reducedEffects = LocalReducedEffects.current
    val vinylOffsetX by animateDpAsState(
        targetValue = if (isPlayingFromCard && !reducedEffects) 56.dp else 46.dp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessLow),
        label = "heroVinylOffset"
    )
    val vinylRotation = if (isPlayingFromCard && !reducedEffects) {
        val inf = rememberInfiniteTransition(label = "heroVinylSpin")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(12_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "heroVinylAngle"
        ).value
    } else 0f
    val shape = RoundedCornerShape(TVDesign.HeroCornerRadius)

    Box(
        modifier = Modifier
            .padding(horizontal = TVDesign.HorizontalInset)
            .fillMaxWidth()
            .height(172.dp)
            .shadow(18.dp, shape)
            .clip(shape)
            .background(Brush.linearGradient(listOf(deep, rich, deep.copy(alpha = 0.94f))))
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape)
    ) {
        if (blurredImage != null) {
            Image(
                bitmap = blurredImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.22f)
            )
        }
        // 左侧压暗 + 黑胶中心柔和主题光晕与同心涟漪
        Canvas(modifier = Modifier.matchParentSize()) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to deep.copy(alpha = 0.84f),
                    0.60f to deep.copy(alpha = 0f)
                )
            )
            val center = Offset(size.width - 102.dp.toPx(), size.height * 0.5f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glow.copy(alpha = 0.34f), glow.copy(alpha = 0f)),
                    center = center,
                    radius = 140.dp.toPx()
                ),
                radius = 140.dp.toPx(),
                center = center
            )
            var r = 64.dp.toPx()
            repeat(6) { idx ->
                drawCircle(
                    color = Color.White.copy(alpha = (0.065f - idx * 0.01f).coerceAtLeast(0.008f)),
                    radius = r,
                    center = center,
                    style = Stroke(width = 0.9.dp.toPx())
                )
                r += 16.dp.toPx()
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 26.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(I18n.today(), color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    section.title ?: I18n.t("Daily Picks"),
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    DailyFeatureCardMath.artistSummary(tracks),
                    color = Color.White.copy(alpha = 0.84f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TVActionPillButton(
                        title = if (isPlayingFromCard) I18n.t("Pause") else I18n.t("Play"),
                        icon = if (isPlayingFromCard) TVIcons.PauseFill else TVIcons.PlayFill,
                        prominent = true,
                        accent = accent,
                        modifier = Modifier
                            .focusRequester(playFocus)
                            .focusProperties { left = FocusRequester.Cancel },
                        onClick = onPlay
                    )
                    TVActionPillButton(
                        title = I18n.t("See All"),
                        icon = TVIcons.ListBullet,
                        prominent = false,
                        accent = accent,
                        modifier = Modifier.focusProperties { right = FocusRequester.Cancel },
                        onClick = onOpen
                    )
                }
            }

            // 右侧 3 封面错落 + 半抽出黑胶唱盘
            Box(modifier = Modifier.width(230.dp).height(132.dp), contentAlignment = Alignment.Center) {
                if (covers.size >= 3) {
                    TVArtworkImage(
                        covers[2],
                        size = 96.dp,
                        cornerRadius = 10.dp,
                        modifier = Modifier.offset(x = (-54).dp, y = 4.dp).rotate(-11f)
                    )
                }
                if (covers.size >= 2) {
                    TVArtworkImage(
                        covers[1],
                        size = 108.dp,
                        cornerRadius = 10.dp,
                        modifier = Modifier.offset(x = (-26).dp, y = 2.dp).rotate(-5.4f)
                    )
                }
                // 半抽出黑胶（中心贴首曲小圆封面 + 对角金属反光，播放中抽出旋转）
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .offset(x = vinylOffsetX)
                        .graphicsLayer { rotationZ = vinylRotation }
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xFF24242C), Color(0xFF0E0E12), Color(0xFF1A1A20))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(Color.White.copy(alpha = 0.08f), radius = size.minDimension * 0.45f, style = Stroke(0.7.dp.toPx()))
                        drawCircle(Color.White.copy(alpha = 0.06f), radius = size.minDimension * 0.39f, style = Stroke(0.7.dp.toPx()))
                        drawCircle(Color.White.copy(alpha = 0.06f), radius = size.minDimension * 0.33f, style = Stroke(0.7.dp.toPx()))
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent),
                                start = Offset(0f, size.height),
                                end = Offset(size.width, 0f)
                            )
                        )
                    }
                    if (!primaryUrl.isNullOrBlank()) {
                        TVArtworkImage(primaryUrl, size = 40.dp, cornerRadius = 20.dp, circular = true)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.85f))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color.Black)
                    )
                }
                val coverTilt = if (isPlayingFromCard && !reducedEffects) -1.5f else 0f
                TVArtworkImage(
                    covers.firstOrNull(),
                    size = 120.dp,
                    cornerRadius = 12.dp,
                    modifier = Modifier
                        .offset(x = 8.dp)
                        .graphicsLayer { rotationZ = coverTilt }
                        .shadow(14.dp, RoundedCornerShape(12.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BrowseSectionBlock(
    section: MusicSection,
    currentTrackKey: String?,
    isPlaying: Boolean,
    accent: Color,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onNavigate: (TVRoute) -> Unit,
    likedKeys: Map<String, Boolean> = emptyMap(),
    upToHeroFocus: FocusRequester? = null,
    navIconByPage: Map<String, String?> = emptyMap(),
    onTrackLongClick: ((List<Track>, Int) -> Unit)? = null
) {
    val secTracks = section.tracks.orEmpty()
    val morePage = section.morePage?.takeIf { it.isNotBlank() }
    val headerAction: (() -> Unit)? = when {
        morePage != null -> {
            { onNavigate(TVRoute.BrowsePage(morePage, section.pageTitle ?: section.title.orEmpty())) }
        }
        secTracks.size > 8 -> {
            {
                onNavigate(
                    TVRoute.SectionTracks(
                        title = section.pageTitle ?: section.title.orEmpty(),
                        subtitle = section.subtitle,
                        tracks = secTracks,
                        tag = section.title.orEmpty()
                    )
                )
            }
        }
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        section.title?.takeIf { it.isNotBlank() }?.let { secTitle ->
            TVSectionHeader(
                title = secTitle,
                subtitle = section.subtitle,
                actionTitle = if (headerAction != null) I18n.t("See All") else null,
                onAction = headerAction
            )
        }
        section.playlists?.takeIf { it.isNotEmpty() }?.let { list ->
            LazyRow(
                contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
            ) {
                itemsIndexed(list) { idx, pl ->
                    TVPlaylistPosterCard(
                        pl.name,
                        pl.owner,
                        pl.imageUrl,
                        modifier = Modifier.focusProperties {
                            if (upToHeroFocus != null) up = upToHeroFocus
                            if (idx == 0) left = FocusRequester.Cancel
                            if (idx == list.lastIndex) right = FocusRequester.Cancel
                        }
                    ) { onNavigate(TVRoute.PlaylistDetail(pl)) }
                }
            }
        }
        section.albums?.takeIf { it.isNotEmpty() }?.let { list ->
            LazyRow(
                contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
            ) {
                itemsIndexed(list) { idx, alb ->
                    TVPosterCard(
                        alb.name,
                        alb.artistNames,
                        alb.imageUrl,
                        modifier = Modifier.focusProperties {
                            if (upToHeroFocus != null) up = upToHeroFocus
                            if (idx == 0) left = FocusRequester.Cancel
                            if (idx == list.lastIndex) right = FocusRequester.Cancel
                        }
                    ) { onNavigate(TVRoute.AlbumDetail(alb)) }
                }
            }
        }
        section.artists?.takeIf { it.isNotEmpty() }?.let { list ->
            LazyRow(
                contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
            ) {
                itemsIndexed(list) { idx, art ->
                    TVPosterCard(
                        art.name,
                        null,
                        art.imageUrl,
                        size = TVDesign.ArtistCardSize,
                        circular = true,
                        modifier = Modifier.focusProperties {
                            if (upToHeroFocus != null) up = upToHeroFocus
                            if (idx == 0) left = FocusRequester.Cancel
                            if (idx == list.lastIndex) right = FocusRequester.Cancel
                        }
                    ) {
                        onNavigate(TVRoute.ArtistDetail(art))
                    }
                }
            }
        }
        section.shows?.takeIf { it.isNotEmpty() }?.let { list ->
            LazyRow(
                contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
            ) {
                itemsIndexed(list) { idx, sh ->
                    TVPosterCard(
                        sh.name,
                        sh.publisher,
                        sh.imageUrl,
                        modifier = Modifier.focusProperties {
                            if (upToHeroFocus != null) up = upToHeroFocus
                            if (idx == 0) left = FocusRequester.Cancel
                            if (idx == list.lastIndex) right = FocusRequester.Cancel
                        }
                    ) { onNavigate(TVRoute.ShowDetail(sh)) }
                }
            }
        }
        section.stations?.takeIf { it.isNotEmpty() }?.let { list ->
            LazyRow(
                contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
            ) {
                itemsIndexed(list) { idx, st ->
                    TVStationPosterCard(
                        title = st.name,
                        subtitle = st.description,
                        imageUrl = st.imageUrl,
                        modifier = Modifier.focusProperties {
                            if (upToHeroFocus != null) up = upToHeroFocus
                            if (idx == 0) left = FocusRequester.Cancel
                            if (idx == list.lastIndex) right = FocusRequester.Cancel
                        }
                    ) {
                        onNavigate(TVRoute.BrowsePage(st.id, st.name))
                    }
                }
            }
        }
        section.links?.takeIf { it.isNotEmpty() }?.let { list ->
            LazyRow(
                contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
            ) {
                itemsIndexed(list) { idx, link ->
                    val openLink = {
                        if (link.page.isNotBlank()) {
                            onNavigate(TVRoute.BrowsePage(link.page, link.title))
                        }
                    }
                    val cardMod = Modifier.focusProperties {
                        if (upToHeroFocus != null) up = upToHeroFocus
                        if (idx == 0) left = FocusRequester.Cancel
                        if (idx == list.lastIndex) right = FocusRequester.Cancel
                    }
                    if (!link.imageUrl.isNullOrBlank()) {
                        TVPosterCard(link.title, link.subtitle, link.imageUrl, modifier = cardMod, onClick = openLink)
                    } else {
                        val navIcon = navIconByPage[link.page]
                        val spec = remember(link.title, link.subtitle, navIcon) {
                            TVIcons.resolveThemeArtwork(link.title, link.subtitle, navIcon)
                        }
                        TVGradientPosterCard(
                            title = link.title,
                            subtitle = link.subtitle,
                            tag = spec.tag,
                            icon = spec.icon,
                            paletteIndex = spec.paletteIndex,
                            modifier = cardMod,
                            onClick = openLink
                        )
                    }
                }
            }
        }
        section.tracks?.takeIf { it.isNotEmpty() }?.let { list ->
            val visible = list.take(8)
            val rows = visible.chunked(2)
            val lastTrackFocus = remember(visible.size) { FocusRequester() }
            val hasTrailingOdd = rows.size >= 2 && rows.last().size == 1
            Column(
                modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rows.forEachIndexed { rowIdx, pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        pair.forEachIndexed { colIdx, tr ->
                            val realIdx = rowIdx * 2 + colIdx
                            val isLastOdd = hasTrailingOdd && rowIdx == rows.lastIndex && colIdx == 0
                            val isAboveGap = hasTrailingOdd && rowIdx == rows.lastIndex - 1 && colIdx == 1
                            Box(modifier = Modifier.weight(1f)) {
                                TVTrackRow(
                                    track = tr,
                                    isCurrent = tr.compositeKey == currentTrackKey,
                                    isPlaying = isPlaying,
                                    isLiked = likedKeys[tr.compositeKey] == true,
                                    accent = accent,
                                    modifier = (if (isLastOdd) Modifier.focusRequester(lastTrackFocus) else Modifier)
                                        .focusProperties {
                                            if (colIdx == 0) left = FocusRequester.Cancel
                                            if (colIdx == 1 || pair.size == 1) right = FocusRequester.Cancel
                                            if (rowIdx == 0 && upToHeroFocus != null) up = upToHeroFocus
                                            if (isAboveGap) down = lastTrackFocus
                                        },
                                    onLongClick = onTrackLongClick?.let { cb -> { cb(list, realIdx) } },
                                    onClick = { onPlayTracks(list, realIdx) }
                                )
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
