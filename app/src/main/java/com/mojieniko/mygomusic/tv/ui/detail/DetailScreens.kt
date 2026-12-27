package com.mojieniko.mygomusic.tv.ui.detail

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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.shadow
import com.mojieniko.mygomusic.tv.ui.components.TVEmptyStateCard
import com.mojieniko.mygomusic.tv.ui.components.TVMetadataLinkPill
import com.mojieniko.mygomusic.tv.ui.components.TVNowPlayingMiniPill
import com.mojieniko.mygomusic.tv.ui.components.TVTrackActionDialog
import com.mojieniko.mygomusic.tv.ui.components.rememberArtworkBackdropData
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.mojieniko.mygomusic.tv.core.artwork.ArtistArtworkAnalyzer
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.artwork.TVArtistHeroAnalysis
import com.mojieniko.mygomusic.tv.core.artwork.TVArtistHeroLayoutMode
import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.AlbumPage
import com.mojieniko.mygomusic.tv.core.model.Artist
import com.mojieniko.mygomusic.tv.core.model.ArtistPage
import com.mojieniko.mygomusic.tv.core.model.Browse
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.Playlist
import com.mojieniko.mygomusic.tv.core.model.Show
import com.mojieniko.mygomusic.tv.core.model.ShowPage
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.components.TVActionPillButton
import com.mojieniko.mygomusic.tv.ui.components.TVArtworkImage
import com.mojieniko.mygomusic.tv.ui.components.TVPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVSectionHeader
import com.mojieniko.mygomusic.tv.ui.components.TVTrackRow
import com.mojieniko.mygomusic.tv.ui.home.BrowseSectionBlock
import com.mojieniko.mygomusic.tv.ui.home.TVRoute
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign

/**
 * 歌手详情页：1:1 对齐 Apple tvOS 四形态自适应影院头图 + 三段左边缘色无缝融景。
 */
@Composable
fun ArtistDetailScreen(
    artist: Artist,
    sourceId: String?,
    appState: AppState,
    onBack: () -> Unit,
    onNavigate: (TVRoute) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val context = LocalContext.current
    var page by remember { mutableStateOf<ArtistPage?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var portraitBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var analysis by remember { mutableStateOf<TVArtistHeroAnalysis?>(null) }
    var showAllTracks by remember { mutableStateOf(false) }
    var isFollowing by remember { mutableStateOf(false) }
    var hasMoreTracks by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var searchOffset by remember { mutableStateOf(0) }
    var menuTarget by remember { mutableStateOf<Int?>(null) }

    val settings by appState.settings.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val playAllFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val targetSource = remember(sourceId) { appState.sourceForId(sourceId) ?: appState.activeSource }

    LaunchedEffect(artist.id, artist.name, sourceId) {
        isLoading = true
        val loaded = appState.loadArtistPage(artist.id, artist.name, sourceId)
        page = loaded
        isFollowing = loaded?.artist?.following == true
        hasMoreTracks = loaded?.tracks.orEmpty().size >= 12 && targetSource.can("search")
        searchOffset = loaded?.tracks.orEmpty().size
        isLoading = false
        loaded?.tracks?.takeIf { it.isNotEmpty() }?.let { appState.checkLikes(it) }
        val portraitUrl = loaded?.artist?.imageUrl ?: artist.imageUrl
        if (!portraitUrl.isNullOrBlank()) {
            val req = ImageRequest.Builder(context)
                .data(portraitUrl)
                .size(1080)
                .allowHardware(false)
                .build()
            val res = runCatching { ArtworkLoader.get(context).execute(req) }.getOrNull()
            val bmp = (res as? coil3.request.SuccessResult)?.image?.toBitmap()
            if (bmp != null) {
                portraitBitmap = bmp
                analysis = ArtistArtworkAnalyzer.analyze(bmp, portraitUrl)
            }
        }
    }

    val displayArtist = page?.artist ?: artist
    val tracks = page?.tracks.orEmpty()
    val albums = page?.albums.orEmpty()
    val visibleTracks = if (showAllTracks) tracks else tracks.take(6)
    val layoutMode = TVArtistHeroAnalysis.resolveLayoutMode(
        hasArtistPortrait = portraitBitmap != null,
        artistAspectRatio = analysis?.aspectRatio,
        albumArtworkCount = albums.size
    )
    val portraitAlign = remember(analysis?.focusY) {
        val fy = analysis?.focusY ?: 0.28f
        BiasAlignment(0f, ((fy - 0.5f) * 2f).coerceIn(-0.6f, 0.35f))
    }
    LaunchedEffect(isLoading, tracks.isNotEmpty()) {
        if (!isLoading) {
            runCatching {
                if (tracks.isNotEmpty()) playAllFocus.requestFocus() else closeFocus.requestFocus()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
            ) {
                // 三段左边缘色无缝延展桥
                val edgeTop = analysis?.leftEdgeTopRGB?.let { Color(it.safeR.toFloat(), it.safeG.toFloat(), it.safeB.toFloat()) } ?: accent.copy(alpha = 0.28f)
                val edgeMid = analysis?.leftEdgeMidRGB?.let { Color(it.safeR.toFloat(), it.safeG.toFloat(), it.safeB.toFloat()) } ?: Color.Transparent
                val edgeBot = analysis?.leftEdgeBottomRGB?.let { Color(it.safeR.toFloat(), it.safeG.toFloat(), it.safeB.toFloat()) } ?: Color.Transparent
                val isBright = analysis?.isBrightStudioPortrait == true
                val isDark = analysis?.isDarkStudioPortrait == true

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(edgeTop.copy(alpha = 0.72f), edgeMid.copy(alpha = 0.55f), edgeBot.copy(alpha = 0.15f), Color.Transparent)))
                )

                if (!isLoading || portraitBitmap != null) {
                    when (layoutMode) {
                        TVArtistHeroLayoutMode.CINEMATIC_WIDE -> {
                            portraitBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = displayArtist.name,
                                    contentScale = ContentScale.Crop,
                                    alignment = portraitAlign,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        TVArtistHeroLayoutMode.EDITORIAL_PORTRAIT -> {
                            portraitBitmap?.let { bmp ->
                                val ratio = (analysis?.aspectRatio ?: 1f).coerceIn(0.75f, 1.45f)
                                val portraitWidth = (290f * ratio).dp.coerceAtMost(440.dp)
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                                    if (isDark) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    listOf(Color.White.copy(alpha = 0.22f), accent.copy(alpha = 0.26f), Color.Transparent),
                                                    center = Offset(size.width * 0.84f, size.height * 0.44f),
                                                    radius = 220.dp.toPx()
                                                ),
                                                radius = 220.dp.toPx(),
                                                center = Offset(size.width * 0.84f, size.height * 0.44f)
                                            )
                                        }
                                    }
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = displayArtist.name,
                                        contentScale = ContentScale.Crop,
                                        alignment = portraitAlign,
                                        modifier = Modifier.width(portraitWidth).fillMaxHeight()
                                    )
                                    // 水平融景遮罩：丝滑衔接左缘色桥
                                    Box(
                                        modifier = Modifier
                                            .width(portraitWidth)
                                            .fillMaxHeight()
                                            .background(
                                                Brush.horizontalGradient(
                                                    0.0f to edgeMid,
                                                    0.26f to edgeMid.copy(alpha = if (isBright) 0.55f else 0.35f),
                                                    0.45f to Color.Transparent
                                                )
                                            )
                                    )
                                }
                            }
                        }
                        TVArtistHeroLayoutMode.VINYL_COLLAGE -> {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(end = 48.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.width(300.dp).height(200.dp), contentAlignment = Alignment.Center) {
                                    if (albums.size >= 2) {
                                        TVArtworkImage(albums[1].imageUrl, size = 128.dp, modifier = Modifier.offset(x = (-70).dp).rotate(-8f))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(140.dp)
                                            .offset(x = 56.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF0E0E11))
                                    )
                                    TVArtworkImage(albums.firstOrNull()?.imageUrl, size = 160.dp, cornerRadius = 14.dp)
                                }
                            }
                        }
                        TVArtistHeroLayoutMode.MONOGRAM_STAGE -> {
                            val initial = displayArtist.name.trim().firstOrNull()?.uppercase() ?: "♪"
                            Box(
                                modifier = Modifier.fillMaxSize().padding(end = 70.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text(
                                    initial,
                                    color = Color.White.copy(alpha = 0.20f),
                                    fontSize = 110.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }

                // 左侧阅读保护渐隐 + 底部无缝融景渐隐（不盖死全局流光底幕）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to Color.Black.copy(alpha = 0.56f),
                                0.42f to Color.Black.copy(alpha = 0.26f),
                                0.72f to Color.Transparent
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.55f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.22f)
                            )
                        )
                )

                // 左上角返回 + 左侧歌手信息与操作按钮
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = TVDesign.HorizontalInset, vertical = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    TVActionPillButton(
                        title = I18n.t("Close"),
                        icon = Icons.Rounded.ArrowBack,
                        prominent = false,
                        accent = accent,
                        modifier = Modifier.focusRequester(closeFocus),
                        onClick = onBack
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            displayArtist.name,
                            color = Color.White,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2
                        )
                        val stats = buildList {
                            if (tracks.isNotEmpty()) add(I18n.songs(tracks.size))
                            if (albums.isNotEmpty()) add(I18n.albums(albums.size))
                        }.joinToString(" · ")
                        if (stats.isNotEmpty()) {
                            Text(stats, color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
                        }
                        if (tracks.isNotEmpty() || (targetSource.can("followArtist") && displayArtist.id.isNotBlank())) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                                if (tracks.isNotEmpty()) {
                                    TVActionPillButton(
                                        title = I18n.t("Play All"),
                                        icon = Icons.Rounded.PlayArrow,
                                        prominent = true,
                                        accent = accent,
                                        modifier = Modifier.focusRequester(playAllFocus)
                                    ) {
                                        appState.player.playQueue(tracks, 0)
                                        onOpenNowPlaying()
                                    }
                                    TVActionPillButton(I18n.t("Shuffle"), Icons.Rounded.Shuffle, prominent = false, accent = accent) {
                                        appState.player.playShuffled(tracks)
                                        onOpenNowPlaying()
                                    }
                                }
                                if (targetSource.can("followArtist") && displayArtist.id.isNotBlank()) {
                                    TVActionPillButton(
                                        title = if (isFollowing) "已关注" else "关注",
                                        icon = if (isFollowing) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        prominent = false,
                                        accent = accent
                                    ) {
                                        scope.launch {
                                            isFollowing = appState.toggleFollowArtist(sourceId, displayArtist.id, isFollowing)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isLoading && tracks.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent)
                }
            }
        }

        // 最新发行 / 主打专辑 Spotlight 高光卡片
        albums.firstOrNull()?.let { latestAlbum ->
            item {
                ArtistLatestReleaseCard(latestAlbum, accent) {
                    onNavigate(TVRoute.AlbumDetail(latestAlbum, sourceId))
                }
            }
        }

        if (tracks.isNotEmpty()) {
            item {
                TVSectionHeader(
                    title = I18n.t("Top Songs"),
                    actionTitle = if (tracks.size > 6) {
                        if (showAllTracks) I18n.t("Show Less") else I18n.t("See All")
                    } else null,
                    onAction = { showAllTracks = !showAllTracks }
                )
            }
            item {
                Column(
                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    visibleTracks.chunked(2).forEachIndexed { rIdx, pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEachIndexed { cIdx, tr ->
                                val idx = rIdx * 2 + cIdx
                                Box(modifier = Modifier.weight(1f)) {
                                    TVTrackRow(
                                        track = tr,
                                        index = idx,
                                        isCurrent = tr.compositeKey == currentTrack?.compositeKey,
                                        isPlaying = isPlaying,
                                        isLiked = likedMap[tr.compositeKey] == true,
                                        accent = accent,
                                        onLongClick = { menuTarget = idx }
                                    ) {
                                        appState.player.playQueue(tracks, idx)
                                        onOpenNowPlaying()
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    if (showAllTracks && hasMoreTracks) {
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                            TVActionPillButton(
                                title = if (isLoadingMore) I18n.t("Loading…") else I18n.t("Load More"),
                                prominent = false,
                                accent = accent
                            ) {
                                if (!isLoadingMore) {
                                    scope.launch {
                                        isLoadingMore = true
                                        val (more, stillMore) = appState.loadMoreArtistTracks(displayArtist.name, sourceId, searchOffset)
                                        val seen = tracks.map { it.compositeKey }.toHashSet()
                                        val appended = more.filter { seen.add(it.compositeKey) }
                                        if (appended.isNotEmpty()) {
                                            page = page?.copy(tracks = tracks + appended)
                                            appState.checkLikes(appended)
                                        }
                                        searchOffset += more.size
                                        hasMoreTracks = stillMore && more.isNotEmpty()
                                        isLoadingMore = false
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (albums.isNotEmpty()) {
            item { TVSectionHeader(I18n.t("Albums")) }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
                ) {
                    items(albums) { alb ->
                        TVPosterCard(alb.name, alb.released, alb.imageUrl) {
                            onNavigate(TVRoute.AlbumDetail(alb, sourceId))
                        }
                    }
                }
            }
        }
    }

    menuTarget?.let { idx ->
        tracks.getOrNull(idx)?.let { tr ->
            TVTrackActionDialog(
                track = tr,
                isLiked = likedMap[tr.compositeKey] == true,
                accent = accent,
                onPlay = { appState.player.playQueue(tracks, idx); onOpenNowPlaying() },
                onPlayNext = { appState.player.playNext(tr); appState.showToast(I18n.t("Playing next")) },
                onEnqueue = { appState.player.enqueue(tr); appState.showToast(I18n.t("Added to Up Next")) },
                onToggleLike = { scope.launch { appState.toggleLike(tr) } },
                onOpenAlbum = tr.album.id.takeIf { it.isNotBlank() }?.let { { onNavigate(TVRoute.AlbumDetail(tr.album, sourceId)) } },
                onDismiss = { menuTarget = null }
            )
        }
    }
}

@Composable
private fun ArtistLatestReleaseCard(album: Album, accent: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .padding(horizontal = TVDesign.HorizontalInset)
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) Color.White else TVDesign.GlassCapsuleFill)
            .border(
                width = if (focused) 0.dp else 1.dp,
                color = if (focused) Color.Transparent else Color.White.copy(alpha = 0.14f),
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TVArtworkImage(album.imageUrl, size = 76.dp, cornerRadius = 10.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "最新发行",
                color = if (focused) accent else accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                album.name,
                color = if (focused) Color.Black else Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!album.released.isNullOrBlank()) {
                Text(
                    album.released,
                    color = if (focused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.60f),
                    fontSize = 12.sp
                )
            }
        }
        androidx.compose.material3.Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = if (focused) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.45f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun AlbumDetailScreen(
    album: Album,
    sourceId: String?,
    appState: AppState,
    onBack: () -> Unit,
    onNavigate: (TVRoute) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    var page by remember { mutableStateOf<AlbumPage?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val src = remember(sourceId) { appState.sourceForId(sourceId) ?: appState.activeSource }
    LaunchedEffect(album.id, sourceId) {
        isLoading = true
        val loaded = appState.loadAlbumPage(album.id, sourceId)
        page = loaded
        isSaved = loaded?.album?.saved ?: appState.savedAlbums.value.any { it.id == album.id }
        isLoading = false
        loaded?.tracks?.takeIf { it.isNotEmpty() }?.let { appState.checkLikes(it) }
    }
    val display = page?.album ?: album
    val tracks = page?.tracks.orEmpty()
    val firstArtist = display.artists?.firstOrNull()
    SimpleCollectionDetail(
        tag = I18n.t("Album"),
        title = display.name,
        subtitle = listOfNotNull(
            display.artistNames.takeIf { it.isNotBlank() },
            display.released?.takeIf { it.isNotBlank() },
            formatCollectionStats(tracks)
        ).joinToString(" · "),
        coverUrl = display.imageUrl ?: tracks.firstOrNull()?.album?.imageUrl,
        tracks = tracks,
        isLoading = isLoading,
        showTrackArtwork = false,
        canSave = src.can("saveAlbum") && page != null,
        isSaved = isSaved,
        onToggleSave = {
            scope.launch { isSaved = appState.toggleSaveAlbum(sourceId, display, isSaved) }
        },
        headerArtistLink = firstArtist?.takeIf { it.id.isNotBlank() || it.name.isNotBlank() }?.let { ar ->
            ar.name to { onNavigate(TVRoute.ArtistDetail(ar, sourceId)) }
        },
        appState = appState,
        onBack = onBack,
        onNavigate = onNavigate,
        onOpenNowPlaying = onOpenNowPlaying
    )
}

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    appState: AppState,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    var loaded by remember { mutableStateOf<Playlist?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(playlist.id) {
        isLoading = true
        val full = runCatching { appState.activeSource.playlist(playlist.id) }.getOrNull()
        loaded = full
        isSaved = full?.saved ?: appState.savedPlaylists.value.any { it.id == playlist.id }
        isLoading = false
        full?.tracks?.takeIf { it.isNotEmpty() }?.let { appState.checkLikes(it) }
    }
    val display = loaded ?: playlist
    val tracks = display.tracks.orEmpty()
    SimpleCollectionDetail(
        tag = I18n.t("Playlist"),
        title = display.name,
        subtitle = listOfNotNull(
            display.owner?.takeIf { it.isNotBlank() },
            formatCollectionStats(tracks),
            display.description?.takeIf { it.isNotBlank() }
        ).joinToString(" · "),
        coverUrl = display.imageUrl ?: tracks.firstOrNull()?.album?.imageUrl,
        tracks = tracks,
        isLoading = isLoading,
        canSave = appState.activeSource.can("savePlaylist") && loaded != null,
        isSaved = isSaved,
        onToggleSave = {
            scope.launch { isSaved = appState.toggleSavePlaylist(null, display, isSaved) }
        },
        appState = appState,
        onBack = onBack,
        onOpenNowPlaying = onOpenNowPlaying
    )
}

@Composable
fun ShowDetailScreen(
    show: Show,
    appState: AppState,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    var page by remember { mutableStateOf<ShowPage?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    LaunchedEffect(show.id) {
        isLoading = true
        page = runCatching { appState.activeSource.show(show.id, 0) }.getOrNull()
        isLoading = false
    }
    val display = page?.show ?: show
    val episodes = page?.episodes.orEmpty()
    SimpleCollectionDetail(
        tag = I18n.t("Podcasts"),
        title = display.name,
        subtitle = listOfNotNull(display.publisher?.takeIf { it.isNotBlank() }, formatCollectionStats(episodes)).joinToString(" · "),
        coverUrl = display.imageUrl,
        tracks = episodes,
        isLoading = isLoading,
        appState = appState,
        onBack = onBack,
        onOpenNowPlaying = onOpenNowPlaying
    )
}

@Composable
fun SectionTracksScreen(
    title: String,
    subtitle: String?,
    tracks: List<Track>,
    tag: String = "",
    appState: AppState,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    SimpleCollectionDetail(
        tag = tag.ifBlank { I18n.t("Playlist") },
        title = title,
        subtitle = listOfNotNull(subtitle?.takeIf { it.isNotBlank() }, formatCollectionStats(tracks)).joinToString(" · "),
        coverUrl = tracks.firstOrNull()?.album?.imageUrl,
        tracks = tracks,
        appState = appState,
        onBack = onBack,
        onOpenNowPlaying = onOpenNowPlaying
    )
}

private fun formatCollectionStats(tracks: List<Track>): String? {
    if (tracks.isEmpty()) return null
    val totalMin = (tracks.sumOf { it.durationSeconds } / 60.0).roundToInt()
    return if (totalMin > 0) "${tracks.size} 首 · $totalMin 分钟" else "${tracks.size} 首"
}

/**
 * 首页「发现」二级浏览页（排行榜 / 歌单广场 / 分类频道等）。
 */
@Composable
fun BrowsePageDetailScreen(
    pageId: String,
    fallbackTitle: String,
    appState: AppState,
    onBack: () -> Unit,
    onNavigate: (TVRoute) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    var browse by remember { mutableStateOf<Browse?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    val settings by appState.settings.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val closeFocus = remember { FocusRequester() }

    LaunchedEffect(pageId) {
        isLoading = true
        browse = appState.loadBrowsePage(pageId)
        isLoading = false
        runCatching { closeFocus.requestFocus() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(TVDesign.SectionSpacing)
    ) {
        item {
            Row(
                modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TVActionPillButton(
                    title = I18n.t("Close"),
                    icon = Icons.Rounded.ArrowBack,
                    prominent = false,
                    accent = accent,
                    modifier = Modifier.focusRequester(closeFocus),
                    onClick = onBack
                )
                Text(
                    fallbackTitle,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isLoading) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent)
                }
            }
        } else {
            val sections = browse?.sections.orEmpty().filterNot { it.isEmpty }
            if (sections.isEmpty()) {
                item {
                    Text(
                        I18n.t("Nothing here yet"),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset, vertical = 20.dp)
                    )
                }
            } else {
                sections.forEachIndexed { idx, sec ->
                    item(key = "bp-$idx-${sec.title.orEmpty()}") {
                        BrowseSectionBlock(
                            section = sec,
                            currentTrackKey = currentTrack?.compositeKey,
                            isPlaying = isPlaying,
                            accent = accent,
                            onPlayTracks = { list, i ->
                                appState.player.playQueue(list, i)
                                onOpenNowPlaying()
                            },
                            onNavigate = onNavigate
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleCollectionDetail(
    tag: String,
    title: String,
    subtitle: String,
    coverUrl: String?,
    tracks: List<Track>,
    appState: AppState,
    isLoading: Boolean = false,
    showTrackArtwork: Boolean = true,
    canSave: Boolean = false,
    isSaved: Boolean = false,
    onToggleSave: (() -> Unit)? = null,
    headerArtistLink: Pair<String, () -> Unit>? = null,
    onNavigate: ((TVRoute) -> Unit)? = null,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val settings by appState.settings.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val (domRgb, _) = rememberArtworkBackdropData(coverUrl)
    val coverGlow = remember(domRgb, accent) { TVDesign.brightenedStageAccent(domRgb, accent) }
    val playAllFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var menuTarget by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(tracks.isNotEmpty()) {
        runCatching {
            if (tracks.isNotEmpty()) playAllFocus.requestFocus() else closeFocus.requestFocus()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TVActionPillButton(
                    title = I18n.t("Close"),
                    icon = Icons.Rounded.ArrowBack,
                    prominent = false,
                    accent = accent,
                    modifier = Modifier.focusRequester(closeFocus),
                    onClick = onBack
                )
                currentTrack?.let { cur ->
                    TVNowPlayingMiniPill(cur, isPlaying, accent, onClick = onOpenNowPlaying)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                Box(modifier = Modifier.size(TVDesign.DetailCoverSize + 24.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = Brush.radialGradient(listOf(coverGlow.copy(alpha = 0.28f), Color.Transparent)),
                            radius = size.minDimension * 0.52f
                        )
                    }
                    TVArtworkImage(
                        coverUrl,
                        size = TVDesign.DetailCoverSize,
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .shadow(22.dp, RoundedCornerShape(16.dp))
                            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        tag,
                        color = accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                    Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (headerArtistLink != null) {
                        TVMetadataLinkPill(
                            title = headerArtistLink.first,
                            icon = Icons.Rounded.Person,
                            tint = coverGlow,
                            compact = true,
                            onClick = headerArtistLink.second
                        )
                    }
                    if (subtitle.isNotBlank()) {
                        Text(subtitle, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 2)
                    }
                    if (tracks.isNotEmpty() || (canSave && onToggleSave != null)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (tracks.isNotEmpty()) {
                                TVActionPillButton(
                                    title = I18n.t("Play All"),
                                    icon = Icons.Rounded.PlayArrow,
                                    prominent = true,
                                    accent = accent,
                                    modifier = Modifier.focusRequester(playAllFocus)
                                ) {
                                    appState.player.playQueue(tracks, 0)
                                    onOpenNowPlaying()
                                }
                                TVActionPillButton(I18n.t("Shuffle"), Icons.Rounded.Shuffle, prominent = false, accent = accent) {
                                    appState.player.playShuffled(tracks)
                                    onOpenNowPlaying()
                                }
                            }
                            if (canSave && onToggleSave != null) {
                                TVActionPillButton(
                                    title = if (isSaved) I18n.t("Saved") else I18n.t("Save"),
                                    icon = if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    prominent = false,
                                    accent = accent,
                                    onClick = onToggleSave
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (isLoading && tracks.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accent)
                }
            }
        } else if (tracks.isEmpty()) {
            item {
                TVEmptyStateCard(
                    icon = Icons.Rounded.PlayArrow,
                    title = I18n.t("Nothing here yet"),
                    subtitle = "当前列表暂时没有可播放曲目",
                    accent = accent
                )
            }
        } else {
            itemsIndexed(tracks) { idx, tr ->
                TVTrackRow(
                    track = tr,
                    index = idx,
                    showArtwork = showTrackArtwork,
                    isCurrent = tr.compositeKey == currentTrack?.compositeKey,
                    isPlaying = isPlaying,
                    isLiked = likedMap[tr.compositeKey] == true,
                    accent = accent,
                    onLongClick = { menuTarget = idx }
                ) {
                    appState.player.playQueue(tracks, idx)
                    onOpenNowPlaying()
                }
            }
        }
    }

    menuTarget?.let { idx ->
        tracks.getOrNull(idx)?.let { tr ->
            TVTrackActionDialog(
                track = tr,
                isLiked = likedMap[tr.compositeKey] == true,
                accent = accent,
                onPlay = { appState.player.playQueue(tracks, idx); onOpenNowPlaying() },
                onPlayNext = { appState.player.playNext(tr); appState.showToast(I18n.t("Playing next")) },
                onEnqueue = { appState.player.enqueue(tr); appState.showToast(I18n.t("Added to Up Next")) },
                onToggleLike = { scope.launch { appState.toggleLike(tr) } },
                onOpenAlbum = if (onNavigate != null && tr.album.id.isNotBlank()) {
                    { onNavigate(TVRoute.AlbumDetail(tr.album, tr.source)) }
                } else null,
                onOpenArtist = if (onNavigate != null && tr.resolvedArtistsForNavigation.isNotEmpty()) {
                    { onNavigate(TVRoute.ArtistDetail(tr.resolvedArtistsForNavigation.first(), tr.source)) }
                } else null,
                onDismiss = { menuTarget = null }
            )
        }
    }
}
