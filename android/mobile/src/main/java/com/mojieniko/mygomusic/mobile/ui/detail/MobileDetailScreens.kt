package com.mojieniko.mygomusic.mobile.ui.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.mojieniko.mygomusic.mobile.ui.components.MobileStationCard
import com.mojieniko.mygomusic.mobile.ui.components.MobileTrackRow
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.Artist
import com.mojieniko.mygomusic.tv.core.model.Browse
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.Playlist
import com.mojieniko.mygomusic.tv.core.model.Show
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.launch

/**
 * 手机端详情页路由定义。
 */
sealed class MobileDetailRoute {
    data class AlbumDetail(val album: Album, val sourceId: String? = null) : MobileDetailRoute()
    data class PlaylistDetail(val playlist: Playlist, val sourceId: String? = null) : MobileDetailRoute()
    data class ArtistDetail(val artist: Artist, val sourceId: String? = null) : MobileDetailRoute()
    data class ShowDetail(val show: Show, val sourceId: String? = null) : MobileDetailRoute()
    data class BrowseDetail(val pageId: String, val title: String) : MobileDetailRoute()
    data class SectionTracks(val title: String, val tracks: List<Track>) : MobileDetailRoute()
    data object RecentTracks : MobileDetailRoute()
    data object LikedTracks : MobileDetailRoute()
    data object LocalTracks : MobileDetailRoute()
    data object OfflineDownloads : MobileDetailRoute()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileDetailScreen(
    route: MobileDetailRoute,
    appState: AppState,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onOpenDetail: (MobileDetailRoute) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTrackMoreClick: (Track) -> Unit = {},
    onForceDarkStatusBarChanged: (Boolean) -> Unit = {}
) {
    val colors = LocalMobileColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val downloadedKeys by appState.downloadedTrackKeys.collectAsState()
    val recentTracks by appState.recentTracks.collectAsState()
    val likedTracks by appState.likedTracks.collectAsState()
    val savedAlbums by appState.savedAlbums.collectAsState()
    val savedPlaylists by appState.savedPlaylists.collectAsState()
    val offlineRecords by appState.offlineTracks.collectAsState()
    val activeSourceId by appState.activeSourceId.collectAsState()
    val rgbVersion by ArtworkLoader.rgbVersion.collectAsState()

    var refreshNonce by remember(route) { mutableIntStateOf(0) }
    var isLoading by remember(route) { mutableStateOf(false) }
    var loadError by remember(route) { mutableStateOf<String?>(null) }
    var title by remember(route) { mutableStateOf("") }
    var subtitle by remember(route) { mutableStateOf("") }
    var descriptionText by remember(route) { mutableStateOf("") }
    var isDescriptionExpanded by remember(route) { mutableStateOf(false) }
    var accentArtist by remember(route) { mutableStateOf<Artist?>(null) }
    var imageUrl by remember(route) { mutableStateOf<String?>(null) }
    var tracks by remember(route) { mutableStateOf<List<Track>>(emptyList()) }
    var artistAlbums by remember(route) { mutableStateOf<List<Album>>(emptyList()) }
    var browsePage by remember(route) { mutableStateOf<Browse?>(null) }
    var showAllArtistTracks by remember(route) { mutableStateOf(false) }
    var hasMoreArtistTracks by remember(route) { mutableStateOf(false) }
    var isLoadingMoreArtistTracks by remember(route) { mutableStateOf(false) }
    var showHasMore by remember(route) { mutableStateOf(false) }
    var showOffset by remember(route) { mutableIntStateOf(0) }
    var isLoadingMoreEpisodes by remember(route) { mutableStateOf(false) }
    var isSaved by remember(route) { mutableStateOf(false) }
    var isFollowing by remember(route) { mutableStateOf(false) }
    var showClearOfflineConfirm by remember { mutableStateOf(false) }

    val routeSourceId = when (route) {
        is MobileDetailRoute.AlbumDetail -> route.sourceId
        is MobileDetailRoute.PlaylistDetail -> route.sourceId
        is MobileDetailRoute.ArtistDetail -> route.sourceId
        is MobileDetailRoute.ShowDetail -> route.sourceId
        else -> null
    }
    val effectiveSourceId = routeSourceId ?: activeSourceId
    val detailSource = remember(effectiveSourceId) { appState.sourceForId(effectiveSourceId) }

    val listState = rememberLazyListState()
    val isArtist = route is MobileDetailRoute.ArtistDetail
    DisposableEffect(isArtist) {
        onForceDarkStatusBarChanged(isArtist)
        onDispose {
            if (isArtist) onForceDarkStatusBarChanged(false)
        }
    }

    val isHeaderCollapsed by remember(isArtist) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > (if (isArtist) 650 else 420)
        }
    }

    LaunchedEffect(tracks) {
        if (tracks.isNotEmpty()) {
            appState.checkLikes(tracks)
        }
    }

    LaunchedEffect(route, refreshNonce) {
        loadError = null
        when (route) {
            is MobileDetailRoute.AlbumDetail -> {
                title = route.album.name
                subtitle = route.album.released.orEmpty()
                accentArtist = route.album.artists?.firstOrNull()
                imageUrl = route.album.imageUrl
                isSaved = route.album.saved == true || savedAlbums.any { it.id == route.album.id }
                isLoading = true
                val page = appState.loadAlbumPage(route.album.id, route.sourceId)
                if (page != null) {
                    title = page.album.name.ifBlank { title }
                    accentArtist = page.album.artists?.firstOrNull() ?: accentArtist
                    val parts = listOfNotNull(page.album.released?.takeIf { it.isNotBlank() }, "${page.tracks.orEmpty().size} ${I18n.t("tracks")}")
                    subtitle = parts.joinToString(" · ")
                    imageUrl = page.album.imageUrl ?: imageUrl
                    tracks = page.tracks.orEmpty()
                    isSaved = page.album.saved == true || savedAlbums.any { it.id == route.album.id }
                }
                isLoading = false
            }

            is MobileDetailRoute.PlaylistDetail -> {
                title = route.playlist.name
                val ownerPart = route.playlist.owner?.takeIf { it.isNotBlank() }
                val countPart = route.playlist.trackCount?.takeIf { it > 0 }?.let { "$it ${I18n.t("tracks")}" }
                subtitle = listOfNotNull(ownerPart, countPart).joinToString(" · ")
                descriptionText = route.playlist.description.orEmpty()
                imageUrl = route.playlist.imageUrl
                isSaved = route.playlist.saved == true || savedPlaylists.any { it.id == route.playlist.id }
                val preset = route.playlist.tracks.orEmpty()
                if (preset.isNotEmpty() && refreshNonce == 0) {
                    tracks = preset
                } else {
                    isLoading = true
                    val src = appState.sourceForId(route.sourceId ?: appState.activeSourceId.value)
                    val loaded = runCatching { src?.playlist(route.playlist.id) }.getOrNull()
                    if (loaded != null) {
                        title = loaded.name.ifBlank { title }
                        descriptionText = loaded.description?.takeIf { it.isNotBlank() } ?: descriptionText
                        imageUrl = loaded.imageUrl ?: imageUrl
                        tracks = loaded.tracks.orEmpty()
                        val metaOwner = loaded.owner?.takeIf { it.isNotBlank() } ?: ownerPart
                        val metaCount = "${tracks.size} ${I18n.t("tracks")}"
                        subtitle = listOfNotNull(metaOwner, metaCount).joinToString(" · ")
                        isSaved = loaded.saved == true || savedPlaylists.any { it.id == route.playlist.id }
                    }
                    isLoading = false
                }
            }

            is MobileDetailRoute.ArtistDetail -> {
                title = route.artist.name
                subtitle = ""
                imageUrl = route.artist.imageUrl
                isFollowing = route.artist.following == true
                isLoading = true
                val page = appState.loadArtistPage(route.artist.id, route.artist.name, route.sourceId)
                if (page != null) {
                    title = page.artist.name.ifBlank { title }
                    imageUrl = page.artist.imageUrl ?: imageUrl
                    tracks = page.tracks.orEmpty()
                    artistAlbums = page.albums.orEmpty()
                    subtitle = if (tracks.isNotEmpty()) "${tracks.size} ${I18n.t("Songs")}" else ""
                    isFollowing = page.artist.following == true
                    hasMoreArtistTracks = detailSource?.can("search") == true && tracks.isNotEmpty()
                }
                isLoading = false
            }

            is MobileDetailRoute.ShowDetail -> {
                title = route.show.name
                subtitle = route.show.publisher.orEmpty()
                descriptionText = route.show.description.orEmpty()
                imageUrl = route.show.imageUrl
                isLoading = true
                val src = appState.sourceForId(route.sourceId ?: appState.activeSourceId.value)
                val page = runCatching { src?.show(route.show.id, 0) }.getOrNull()
                if (page != null) {
                    title = page.show.name.ifBlank { title }
                    descriptionText = page.show.description?.takeIf { it.isNotBlank() } ?: descriptionText
                    imageUrl = page.show.imageUrl ?: imageUrl
                    val eps = page.episodes.orEmpty()
                    tracks = eps
                    showOffset = eps.size
                    showHasMore = page.more == true && eps.isNotEmpty()
                }
                isLoading = false
            }

            is MobileDetailRoute.BrowseDetail -> {
                title = route.title
                isLoading = true
                val loaded = runCatching { appState.loadBrowsePage(route.pageId) }
                browsePage = loaded.getOrNull()
                if (loaded.isFailure) {
                    loadError = loaded.exceptionOrNull()?.message ?: I18n.t("Load failed")
                } else if (browsePage == null) {
                    loadError = I18n.t("No content")
                }
                isLoading = false
            }

            is MobileDetailRoute.SectionTracks -> {
                title = route.title
                subtitle = "${route.tracks.size} ${I18n.t("tracks")}"
                tracks = route.tracks
                imageUrl = route.tracks.firstOrNull()?.album?.imageUrl
            }

            MobileDetailRoute.RecentTracks -> {
                title = I18n.t("Recently Played")
                subtitle = "${recentTracks.size} ${I18n.t("tracks")}"
                tracks = recentTracks
                imageUrl = recentTracks.firstOrNull()?.album?.imageUrl
            }

            MobileDetailRoute.LikedTracks -> {
                title = I18n.t("Liked Songs")
                subtitle = "${likedTracks.size} ${I18n.t("tracks")}"
                tracks = likedTracks
                imageUrl = likedTracks.firstOrNull()?.album?.imageUrl
            }

            MobileDetailRoute.LocalTracks -> {
                title = I18n.t("Local Music")
                isLoading = true
                tracks = runCatching { appState.localSource.recent() }.getOrDefault(emptyList())
                subtitle = "${tracks.size} ${I18n.t("tracks")}"
                imageUrl = tracks.firstOrNull()?.album?.imageUrl
                isLoading = false
            }

            MobileDetailRoute.OfflineDownloads -> {
                title = I18n.t("Offline Downloads")
                val mb = appState.offlineStore.totalBytes() / (1024.0 * 1024.0)
                subtitle = "${offlineRecords.size} ${I18n.t("tracks")} · %.1f MB".format(mb)
                tracks = offlineRecords.map { it.track }
                imageUrl = tracks.firstOrNull()?.album?.imageUrl
            }
        }
    }

    LaunchedEffect(offlineRecords, route) {
        if (route is MobileDetailRoute.OfflineDownloads) {
            val mb = appState.offlineStore.totalBytes() / (1024.0 * 1024.0)
            subtitle = "${offlineRecords.size} ${I18n.t("tracks")} · %.1f MB".format(mb)
            tracks = offlineRecords.map { it.track }
            imageUrl = tracks.firstOrNull()?.album?.imageUrl
        }
    }

    LaunchedEffect(imageUrl) {
        ArtworkLoader.ensureBackdrop(context, imageUrl)
    }
    val headerGlowBmp = remember(imageUrl, rgbVersion) {
        ArtworkLoader.cachedBlurredBackdrop(imageUrl)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // 专辑 / 歌单顶部延伸 36% 模糊氛围光幕（穿透状态栏，柔隐融入画布）
        if (!isArtist && route !is MobileDetailRoute.BrowseDetail && headerGlowBmp != null && !headerGlowBmp.isRecycled) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
            ) {
                Image(
                    bitmap = headerGlowBmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (colors.isDark) 0.36f else 0.24f }
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to colors.background.copy(alpha = 0.08f),
                                0.55f to colors.background.copy(alpha = 0.35f),
                                1.0f to colors.background
                            )
                        )
                )
            }
        }

        val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = { refreshNonce += 1 },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = when {
                        isArtist -> 0.dp
                        route is MobileDetailRoute.BrowseDetail -> statusTopDp + 54.dp
                        else -> 56.dp
                    },
                    bottom = bottomPadding
                )
            ) {
            if (isArtist) {
                // 1:1 复刻 AppleMusicArtistHeroHeader：370dp 全出血沉浸大片头图
                item(key = "artist_hero") {
                    ArtistFullBleedHeroHeader(
                        artistName = title,
                        subtitle = subtitle,
                        imageUrl = imageUrl,
                        fallbackArtworkUrl = artistAlbums.firstOrNull()?.imageUrl ?: tracks.firstOrNull()?.album?.imageUrl,
                        hasTracks = tracks.isNotEmpty(),
                        onPlay = {
                            appState.player.playQueue(tracks, 0)
                            onOpenNowPlaying()
                        },
                        onShuffle = {
                            appState.player.playShuffled(tracks)
                            onOpenNowPlaying()
                        }
                    )
                }

                // 1. 「最新发行」高光主打专辑卡片
                artistAlbums.firstOrNull()?.let { latest ->
                    item(key = "artist_latest_release") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = I18n.t("Latest Release"),
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.elevatedSurface)
                                    .clickable { onOpenDetail(MobileDetailRoute.AlbumDetail(latest)) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MobileArtworkImage(
                                    url = latest.imageUrl,
                                    contentDescription = latest.name,
                                    shape = RoundedCornerShape(10.dp),
                                    sizeHintPx = 320,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .border(0.5.dp, colors.artworkBorder, RoundedCornerShape(10.dp))
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    if (!latest.released.isNullOrBlank()) {
                                        Text(
                                            text = latest.released.orEmpty(),
                                            color = colors.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(Modifier.height(2.dp))
                                    }
                                    Text(
                                        text = latest.name,
                                        color = colors.textPrimary,
                                        fontSize = 16.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = I18n.t("Album"),
                                            color = colors.accent,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Icon(
                                            imageVector = TVIcons.ChevronRight,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.padding(start = 2.dp).size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. 热门歌曲 Top 5（可展开全部）
                if (tracks.isNotEmpty()) {
                    val visibleTracks = if (showAllArtistTracks) tracks else tracks.take(5)
                    item(key = "artist_top_songs_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = I18n.t("Top Songs"),
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (tracks.size > 5) {
                                Text(
                                    text = I18n.t(if (showAllArtistTracks) "Show Less" else "Show All"),
                                    color = colors.accent,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { showAllArtistTracks = !showAllArtistTracks }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    itemsIndexed(visibleTracks, key = { idx, t -> "at_${t.compositeKey}_$idx" }) { idx, track ->
                        MobileTrackRow(
                            track = track,
                            isCurrent = track.compositeKey == currentTrack?.compositeKey,
                            isPlaying = isPlaying,
                            isLiked = likedMap[track.compositeKey] == true,
                            isDownloaded = track.compositeKey in downloadedKeys,
                            showDivider = idx < visibleTracks.lastIndex,
                            onClick = { appState.player.playQueue(tracks, idx) },
                            onToggleLike = { scope.launch { appState.toggleLike(track) } },
                            onMoreClick = { onTrackMoreClick(track) },
                            onSwipePlayNext = {
                                appState.player.playNext(track)
                                appState.showToast(I18n.t("Added to Play Next"))
                            },
                            onSwipeSecondary = { scope.launch { appState.downloadTrackForOffline(track) } },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    if (showAllArtistTracks && hasMoreArtistTracks) {
                        item(key = "artist_load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isLoadingMoreArtistTracks) {
                                    CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                } else {
                                    Text(
                                        text = I18n.t("Load More"),
                                        color = colors.accent,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.elevatedSurface)
                                            .clickable {
                                                val artistRoute = route as? MobileDetailRoute.ArtistDetail ?: return@clickable
                                                isLoadingMoreArtistTracks = true
                                                scope.launch {
                                                    val (more, hasMore) = appState.loadMoreArtistTracks(title, artistRoute.sourceId, tracks.size)
                                                    if (more.isNotEmpty()) {
                                                        val existing = tracks.map { it.compositeKey }.toSet()
                                                        tracks = tracks + more.filterNot { it.compositeKey in existing }
                                                    }
                                                    hasMoreArtistTracks = hasMore && more.isNotEmpty()
                                                    isLoadingMoreArtistTracks = false
                                                }
                                            }
                                            .padding(horizontal = 20.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (route !is MobileDetailRoute.BrowseDetail) {
                // 专辑 / 歌单 / 合集居中大图头 + Apple 主次双按钮（左实心强调色「播放」、右灰底强调字「随机播放」）
                item(key = "header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val artShape = RoundedCornerShape(14.dp)
                        MobileArtworkImage(
                            url = imageUrl,
                            contentDescription = title,
                            shape = artShape,
                            sizeHintPx = 700,
                            modifier = Modifier
                                .size(236.dp)
                                .shadow(24.dp, artShape)
                                .border(0.5.dp, colors.artworkBorder, artShape)
                        )
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = title,
                            color = colors.textPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val artistObj = accentArtist
                        if (artistObj != null && artistObj.name.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = artistObj.name,
                                color = colors.accent,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable {
                                    onOpenDetail(MobileDetailRoute.ArtistDetail(artistObj))
                                }
                            )
                        }
                        if (subtitle.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = subtitle,
                                color = colors.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (descriptionText.isNotBlank() &&
                            (route is MobileDetailRoute.PlaylistDetail || route is MobileDetailRoute.ShowDetail)
                        ) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = descriptionText,
                                color = colors.textSecondary.copy(alpha = 0.88f),
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                textAlign = TextAlign.Center,
                                maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { isDescriptionExpanded = !isDescriptionExpanded }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (tracks.isNotEmpty()) {
                            Spacer(Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 左：实心强调色底 + 纯白字「播放」
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.accent)
                                        .clickable {
                                            appState.player.playQueue(tracks, 0)
                                            onOpenNowPlaying()
                                        },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = TVIcons.PlayFill,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.size(7.dp))
                                    Text(
                                        text = I18n.t("Play"),
                                        color = Color.White,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                // 右：次级灰底 + 强调色字「随机播放」
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.elevatedSurface)
                                        .border(0.6.dp, colors.glassBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            appState.player.playShuffled(tracks)
                                            onOpenNowPlaying()
                                        },
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = TVIcons.Shuffle,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.size(7.dp))
                                    Text(
                                        text = I18n.t("Shuffle"),
                                        color = colors.accent,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp)
                    }
                }
            }

            // 歌手专辑横向画廊
            if (artistAlbums.isNotEmpty()) {
                item(key = "artist_albums") {
                    Text(
                        text = I18n.t("Albums"),
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 10.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(artistAlbums, key = { it.id }) { alb ->
                            MobilePosterCard(
                                title = alb.name,
                                subtitle = alb.released,
                                artworkUrl = alb.imageUrl,
                                width = 148.dp,
                                onClick = { onOpenDetail(MobileDetailRoute.AlbumDetail(alb)) }
                            )
                        }
                    }
                }
            }

            // Browse 分区（全 7 种分区并列渲染 + 错误/空态）
            val sections = browsePage?.sections.orEmpty()
            if (route is MobileDetailRoute.BrowseDetail && !isLoading) {
                if (!loadError.isNullOrBlank()) {
                    item(key = "browse_error") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 64.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = loadError.orEmpty(),
                                color = colors.textSecondary,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = I18n.t("Retry"),
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.accent)
                                    .clickable { refreshNonce += 1 }
                                    .padding(horizontal = 20.dp, vertical = 9.dp)
                            )
                        }
                    }
                } else if (sections.isEmpty()) {
                    item(key = "browse_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = I18n.t("No Results"),
                                color = colors.textSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
            sections.forEachIndexed { idx, section ->
                if (!section.albums.isNullOrEmpty()) {
                    item(key = "b_alb_$idx") {
                        section.title?.let {
                            Text(
                                text = it,
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(section.albums.orEmpty(), key = { "b_alb_${idx}_${it.id}" }) { alb ->
                                MobilePosterCard(
                                    title = alb.name,
                                    subtitle = alb.artistNames.ifBlank { alb.released },
                                    artworkUrl = alb.imageUrl,
                                    onClick = { onOpenDetail(MobileDetailRoute.AlbumDetail(alb)) }
                                )
                            }
                        }
                    }
                }
                if (!section.playlists.isNullOrEmpty()) {
                    item(key = "b_pl_$idx") {
                        section.title?.let {
                            Text(
                                text = it,
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(section.playlists.orEmpty(), key = { "b_pl_${idx}_${it.id}" }) { pl ->
                                MobilePosterCard(
                                    title = pl.name,
                                    subtitle = pl.owner,
                                    artworkUrl = pl.imageUrl,
                                    onClick = { onOpenDetail(MobileDetailRoute.PlaylistDetail(pl)) }
                                )
                            }
                        }
                    }
                }
                if (!section.artists.isNullOrEmpty()) {
                    item(key = "b_art_$idx") {
                        section.title?.let {
                            Text(
                                text = it,
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(section.artists.orEmpty(), key = { "b_art_${idx}_${it.id}" }) { artist ->
                                MobilePosterCard(
                                    title = artist.name,
                                    subtitle = null,
                                    artworkUrl = artist.imageUrl,
                                    width = 112.dp,
                                    circular = true,
                                    onClick = { onOpenDetail(MobileDetailRoute.ArtistDetail(artist)) }
                                )
                            }
                        }
                    }
                }
                if (!section.shows.isNullOrEmpty()) {
                    item(key = "b_show_$idx") {
                        section.title?.let {
                            Text(
                                text = it,
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(section.shows.orEmpty(), key = { "b_show_${idx}_${it.id}" }) { show ->
                                MobilePosterCard(
                                    title = show.name,
                                    subtitle = show.publisher,
                                    artworkUrl = show.imageUrl,
                                    onClick = { onOpenDetail(MobileDetailRoute.ShowDetail(show)) }
                                )
                            }
                        }
                    }
                }
                if (!section.stations.isNullOrEmpty()) {
                    item(key = "b_st_$idx") {
                        section.title?.let {
                            Text(
                                text = it,
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(section.stations.orEmpty(), key = { "b_st_${idx}_${it.id}" }) { st ->
                                MobileStationCard(
                                    title = st.name,
                                    subtitle = st.description,
                                    artworkUrl = st.imageUrl,
                                    onClick = {
                                        scope.launch {
                                            appState.startStation(st)
                                            onOpenNowPlaying()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                if (!section.tracks.isNullOrEmpty()) {
                    val sTracks = section.tracks.orEmpty()
                    if (!section.title.isNullOrBlank()) {
                        item(key = "b_tr_title_$idx") {
                            Text(
                                text = section.title.orEmpty(),
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                    itemsIndexed(sTracks, key = { tIdx, t -> "bt_${idx}_${tIdx}_${t.compositeKey}" }) { tIdx, track ->
                        MobileTrackRow(
                            track = track,
                            isCurrent = track.compositeKey == currentTrack?.compositeKey,
                            isPlaying = isPlaying,
                            isLiked = likedMap[track.compositeKey] == true,
                            isDownloaded = track.compositeKey in downloadedKeys,
                            leadingIndex = tIdx + 1,
                            showDivider = tIdx < sTracks.lastIndex,
                            onClick = { appState.player.playQueue(sTracks, tIdx) },
                            onToggleLike = if (appState.sourceForId(track.source)?.can("like") == true) {
                                { scope.launch { appState.toggleLike(track) } }
                            } else null,
                            onMoreClick = { onTrackMoreClick(track) },
                            onSwipePlayNext = {
                                appState.player.playNext(track)
                                appState.showToast(I18n.t("Added to Play Next"))
                            },
                            onSwipeSecondary = { scope.launch { appState.downloadTrackForOffline(track) } },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
                if (!section.links.isNullOrEmpty()) {
                    item(key = "b_links_$idx") {
                        section.title?.let {
                            Text(
                                text = it,
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            section.links.orEmpty().forEach { link ->
                                MobileBrowseLinkCard(
                                    link = link,
                                    onClick = { onOpenDetail(MobileDetailRoute.BrowseDetail(link.page, link.title)) }
                                )
                            }
                        }
                    }
                }
            }

            // 非歌手详情页的曲目列表
            if (!isArtist && tracks.isNotEmpty()) {
                val isOfflinePage = route is MobileDetailRoute.OfflineDownloads
                itemsIndexed(tracks, key = { idx, t -> "${t.compositeKey}_$idx" }) { idx, track ->
                    MobileTrackRow(
                        track = track,
                        isCurrent = track.compositeKey == currentTrack?.compositeKey,
                        isPlaying = isPlaying,
                        isLiked = likedMap[track.compositeKey] == true,
                        isDownloaded = track.compositeKey in downloadedKeys,
                        leadingIndex = idx + 1,
                        showArtwork = route !is MobileDetailRoute.AlbumDetail,
                        showDivider = idx < tracks.lastIndex,
                        onClick = { appState.player.playQueue(tracks, idx) },
                        onToggleLike = { scope.launch { appState.toggleLike(track) } },
                        onMoreClick = { onTrackMoreClick(track) },
                        onSwipePlayNext = {
                            appState.player.playNext(track)
                            appState.showToast(I18n.t("Added to Play Next"))
                        },
                        swipeSecondaryLabel = if (isOfflinePage) I18n.t("Remove") else I18n.t("Download"),
                        swipeSecondaryIcon = if (isOfflinePage) TVIcons.Trash else TVIcons.ArrowDownCircleFill,
                        onSwipeSecondary = {
                            if (isOfflinePage) {
                                appState.removeOfflineDownload(track.compositeKey)
                            } else {
                                scope.launch { appState.downloadTrackForOffline(track) }
                            }
                        },
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                if (route is MobileDetailRoute.ShowDetail && showHasMore) {
                    item(key = "show_load_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoadingMoreEpisodes) {
                                CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            } else {
                                Text(
                                    text = I18n.t("Load More"),
                                    color = colors.accent,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.elevatedSurface)
                                        .clickable {
                                            isLoadingMoreEpisodes = true
                                            scope.launch {
                                                val src = appState.sourceForId(route.sourceId ?: appState.activeSourceId.value)
                                                val page = runCatching { src?.show(route.show.id, showOffset) }.getOrNull()
                                                val eps = page?.episodes.orEmpty()
                                                if (eps.isNotEmpty()) {
                                                    tracks = tracks + eps
                                                    showOffset += eps.size
                                                }
                                                showHasMore = page?.more == true && eps.isNotEmpty()
                                                isLoadingMoreEpisodes = false
                                            }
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

        // 顶部导航栏：歌手页未滚动时透明悬浮圆形返回钮；滚动收起或常规页显示居中 Inline 顶栏
        if (isArtist) {
            AnimatedVisibility(
                visible = isHeaderCollapsed,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                MobileInlineTopBar(
                    title = title,
                    modifier = Modifier.background(colors.background.copy(alpha = 0.94f)),
                    leading = {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onBack)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(TVIcons.ChevronLeft, contentDescription = I18n.t("Back"), tint = colors.accent, modifier = Modifier.size(20.dp))
                        }
                    },
                    trailing = if (tracks.isNotEmpty() || detailSource?.can("followArtist") == true) {
                        {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (detailSource?.can("followArtist") == true) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(if (isFollowing) colors.accentSoft else colors.elevatedSurface)
                                            .clickable {
                                                scope.launch {
                                                    isFollowing = appState.toggleFollowArtist(route.sourceId, route.artist.id, isFollowing)
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isFollowing) TVIcons.HeartFill else TVIcons.Heart,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                if (tracks.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(colors.elevatedSurface)
                                            .clickable {
                                                appState.player.playShuffled(tracks)
                                                onOpenNowPlaying()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(TVIcons.Shuffle, contentDescription = I18n.t("Shuffle"), tint = colors.accent, modifier = Modifier.size(13.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent)
                                            .clickable {
                                                appState.player.playQueue(tracks, 0)
                                                onOpenNowPlaying()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(TVIcons.PlayFill, contentDescription = I18n.t("Play"), tint = Color.White, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }
                    } else null
                )
            }
            if (!isHeaderCollapsed) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 16.dp, top = 8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TVIcons.ChevronLeft,
                        contentDescription = I18n.t("Back"),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (detailSource?.can("followArtist") == true) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(end = 16.dp, top = 8.dp)
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(if (isFollowing) colors.accent else Color.Black.copy(alpha = 0.48f))
                            .border(0.6.dp, if (isFollowing) colors.accent else Color.White.copy(alpha = 0.28f), CircleShape)
                            .clickable {
                                scope.launch {
                                    isFollowing = appState.toggleFollowArtist(route.sourceId, route.artist.id, isFollowing)
                                }
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isFollowing) TVIcons.Checkmark else TVIcons.Plus,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = I18n.t(if (isFollowing) "Following" else "Follow"),
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else {
            val topBarOpaque = isHeaderCollapsed || route is MobileDetailRoute.BrowseDetail
            MobileInlineTopBar(
                title = if (topBarOpaque) title else "",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(if (topBarOpaque) colors.background.copy(alpha = 0.94f) else Color.Transparent),
                leading = {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onBack)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(TVIcons.ChevronLeft, contentDescription = I18n.t("Back"), tint = colors.accent, modifier = Modifier.size(20.dp))
                        Text(I18n.t("Back"), color = colors.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                },
                trailing = when {
                    route is MobileDetailRoute.OfflineDownloads && tracks.isNotEmpty() -> {
                        {
                            Text(
                                text = I18n.t("Clear"),
                                color = colors.danger,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showClearOfflineConfirm = true }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                    (route is MobileDetailRoute.AlbumDetail || route is MobileDetailRoute.PlaylistDetail) -> {
                        val allDownloaded = tracks.isNotEmpty() && tracks.all { it.compositeKey in downloadedKeys }
                        val canSaveAlbum = route is MobileDetailRoute.AlbumDetail && detailSource?.can("saveAlbum") == true
                        val canSavePlaylist = route is MobileDetailRoute.PlaylistDetail &&
                            route.playlist.mine != true &&
                            detailSource?.can("savePlaylist") == true
                        if (tracks.isNotEmpty() || canSaveAlbum || canSavePlaylist) {
                            {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (canSaveAlbum) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(if (isSaved) colors.accentSoft else colors.elevatedSurface)
                                                .clickable {
                                                    val albumRoute = route as MobileDetailRoute.AlbumDetail
                                                    scope.launch {
                                                        isSaved = appState.toggleSaveAlbum(albumRoute.sourceId, albumRoute.album, isSaved)
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isSaved) TVIcons.HeartFill else TVIcons.Heart,
                                                contentDescription = null,
                                                tint = colors.accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    if (canSavePlaylist) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(if (isSaved) colors.accentSoft else colors.elevatedSurface)
                                                .clickable {
                                                    val playlistRoute = route as MobileDetailRoute.PlaylistDetail
                                                    scope.launch {
                                                        isSaved = appState.toggleSavePlaylist(playlistRoute.sourceId, playlistRoute.playlist, isSaved)
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isSaved) TVIcons.HeartFill else TVIcons.Heart,
                                                contentDescription = null,
                                                tint = colors.accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    if (tracks.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(colors.elevatedSurface)
                                                .clickable(enabled = !allDownloaded) {
                                                    scope.launch { appState.downloadTracksForOffline(tracks) }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (allDownloaded) TVIcons.CheckmarkCircleFill else TVIcons.ArrowDownCircle,
                                                contentDescription = I18n.t("Download All"),
                                                tint = colors.accent,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else null
                    }
                    else -> null
                }
            )
        }
    }

    if (showClearOfflineConfirm) {
        AlertDialog(
            onDismissRequest = { showClearOfflineConfirm = false },
            containerColor = colors.elevatedSurface,
            title = { Text(I18n.t("Clear All Offline Downloads?"), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "确定清空全部 ${tracks.size} 首离线下载歌曲？",
                    color = colors.textSecondary,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        appState.clearAllOfflineDownloads()
                        showClearOfflineConfirm = false
                    }
                ) {
                    Text(I18n.t("Clear"), color = colors.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearOfflineConfirm = false }) {
                    Text(I18n.t("Cancel"), color = colors.textSecondary)
                }
            }
        )
    }
}

/**
 * 1:1 复刻 `AppleMusicArtistHeroHeader`：370dp 全宽全出血沉浸大片头图（顶部对齐防削头 + 5 段融底渐变）。
 */
@Composable
private fun ArtistFullBleedHeroHeader(
    artistName: String,
    subtitle: String,
    imageUrl: String?,
    fallbackArtworkUrl: String?,
    hasTracks: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit
) {
    val colors = LocalMobileColors.current
    val primary = imageUrl?.trim().orEmpty()
    val fallback = fallbackArtworkUrl?.trim().orEmpty()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(370.dp)
    ) {
        when {
            primary.isNotEmpty() -> {
                MobileArtworkImage(
                    url = primary,
                    contentDescription = artistName,
                    shape = RoundedCornerShape(0.dp),
                    sizeHintPx = 1080,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            }
            fallback.isNotEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MobileArtworkImage(
                        url = fallback,
                        contentDescription = null,
                        shape = RoundedCornerShape(0.dp),
                        sizeHintPx = 360,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
                    MobileArtworkImage(
                        url = fallback,
                        contentDescription = artistName,
                        shape = CircleShape,
                        sizeHintPx = 512,
                        modifier = Modifier
                            .size(152.dp)
                            .shadow(22.dp, CircleShape)
                            .border(1.2.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    )
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(colors.accent.copy(alpha = 0.45f), Color(0xFF1F1F28))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(TVIcons.Waveform, contentDescription = null, tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(46.dp))
                    }
                }
            }
        }

        // 5 段垂直融底渐变
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.38f),
                        0.28f to Color.Transparent,
                        0.56f to Color.Black.copy(alpha = 0.18f),
                        0.84f to Color.Black.copy(alpha = 0.68f),
                        1.00f to colors.background
                    )
                )
        )

        // 左下艺名 + 曲数 & 右下随机圆钮 + 强调色主播放大圆钮
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artistName,
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 38.sp
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (hasTracks) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .clickable(onClick = onShuffle),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(TVIcons.Shuffle, contentDescription = I18n.t("Shuffle"), tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .shadow(12.dp, CircleShape)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .clickable(onClick = onPlay),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(TVIcons.PlayFill, contentDescription = I18n.t("Play"), tint = Color.White, modifier = Modifier.size(21.dp))
                    }
                }
            }
        }
    }
}
