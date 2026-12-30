package com.mojieniko.mygomusic.tv.ui.library

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import androidx.compose.runtime.rememberCoroutineScope
import com.mojieniko.mygomusic.tv.ui.components.TVActionPillButton
import com.mojieniko.mygomusic.tv.ui.components.TVEmptyStateCard
import com.mojieniko.mygomusic.tv.ui.components.TVPlaylistPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVTrackActionDialog
import com.mojieniko.mygomusic.tv.ui.components.TVTrackRow
import kotlinx.coroutines.launch
import com.mojieniko.mygomusic.tv.ui.home.TVRoute
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons

private enum class LibraryCategory(val titleKey: String, val icon: ImageVector) {
    LIKED("Liked Songs", TVIcons.HeartFill),
    PLAYLISTS("Playlists", TVIcons.MusicNoteList),
    ALBUMS("Albums", TVIcons.OpticalDisc),
    RECENT("Recently Played", TVIcons.Clock),
    SHOWS("Podcasts", TVIcons.MicFill),
    LOCAL("Local Files", TVIcons.FolderFill)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun LibraryScreen(
    appState: AppState,
    sidebarFocus: FocusRequester = remember { FocusRequester() },
    onNavigate: (TVRoute) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    var selected by remember { mutableStateOf(LibraryCategory.LIKED) }
    var localTracks by remember { mutableStateOf<List<Track>>(emptyList()) }

    val likedTracks by appState.likedTracks.collectAsState()
    val recentTracks by appState.recentTracks.collectAsState()
    val playlists by appState.myPlaylists.collectAsState()
    val savedPlaylists by appState.savedPlaylists.collectAsState()
    val albums by appState.savedAlbums.collectAsState()
    val shows by appState.shows.collectAsState()
    val accounts by appState.accountsBySource.collectAsState()
    val activeSourceId by appState.activeSourceId.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val settings by appState.settings.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val scope = rememberCoroutineScope()
    var menuTarget by remember { mutableStateOf<Pair<List<Track>, Int>?>(null) }
    val firstTrackFocus = remember { FocusRequester() }
    var firstTrackMounted by remember { mutableStateOf(false) }
    val firstGridCardFocus = remember { FocusRequester() }
    var firstGridCardMounted by remember { mutableStateOf(false) }
    val allPlaylists = remember(playlists, savedPlaylists) {
        val seen = HashSet<String>()
        (playlists + savedPlaylists).filter { seen.add(it.id) }
    }
    val hasRightContent = when (selected) {
        LibraryCategory.LIKED -> likedTracks.isNotEmpty()
        LibraryCategory.RECENT -> recentTracks.isNotEmpty()
        LibraryCategory.LOCAL -> localTracks.isNotEmpty()
        LibraryCategory.PLAYLISTS -> allPlaylists.isNotEmpty()
        LibraryCategory.ALBUMS -> albums.isNotEmpty()
        LibraryCategory.SHOWS -> shows.isNotEmpty()
    }

    LaunchedEffect(selected) {
        if (selected == LibraryCategory.LOCAL) {
            appState.localSource.rescan()
            localTracks = appState.localSource.recent()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(TVDesign.SidebarSpacing)
    ) {
        // 左侧固定宽液态玻璃边栏
        Column(
            modifier = Modifier
                .width(TVDesign.SidebarWidth)
                .fillMaxHeight()
                .focusProperties {
                    enter = { sidebarFocus }
                }
                .focusGroup()
                .clip(RoundedCornerShape(16.dp))
                .background(TVDesign.GlassCapsuleFill)
                .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                I18n.t("Library"),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            LibraryCategory.entries.forEach { cat ->
                val isLast = (cat == LibraryCategory.entries.last())
                SidebarItemRow(
                    title = I18n.t(cat.titleKey),
                    icon = cat.icon,
                    selected = (cat == selected),
                    accent = accent,
                    modifier = (if (cat == selected) Modifier.focusRequester(sidebarFocus) else Modifier)
                        .focusProperties {
                            left = FocusRequester.Cancel
                            if (isLast) down = FocusRequester.Cancel
                            if (!hasRightContent) {
                                right = FocusRequester.Cancel
                            } else if (cat == selected) {
                                when (selected) {
                                    LibraryCategory.LIKED, LibraryCategory.RECENT, LibraryCategory.LOCAL ->
                                        if (firstTrackMounted) right = firstTrackFocus
                                    LibraryCategory.PLAYLISTS, LibraryCategory.ALBUMS, LibraryCategory.SHOWS ->
                                        if (firstGridCardMounted) right = firstGridCardFocus
                                }
                            }
                        }
                ) { selected = cat }
            }
            Spacer(Modifier.weight(1f))
            Column(modifier = Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    appState.activeSource.info().name,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                accounts[activeSourceId]?.let { acc ->
                    Text(acc.name, color = Color.White.copy(alpha = 0.48f), fontSize = 10.sp)
                }
            }
        }

        // 右侧内容区
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            when (selected) {
                LibraryCategory.LIKED -> TrackListPane(
                    title = I18n.t("Liked Songs"),
                    tracks = likedTracks,
                    emptyIcon = TVIcons.HeartFill,
                    emptyText = I18n.t("No liked songs yet"),
                    emptySubtitle = "长按任意歌曲或点击爱心即可收藏到这里",
                    currentKey = currentTrack?.compositeKey,
                    isPlaying = isPlaying,
                    likedMap = likedMap,
                    accent = accent,
                    onPlayAll = { appState.player.playQueue(likedTracks, 0); onOpenNowPlaying() },
                    onShuffle = { appState.player.playShuffled(likedTracks); onOpenNowPlaying() },
                    onLongClick = { i -> menuTarget = likedTracks to i },
                    onPlayTrack = { i -> appState.player.playQueue(likedTracks, i); onOpenNowPlaying() },
                    leftFocus = sidebarFocus,
                    firstTrackFocus = firstTrackFocus,
                    onFirstTrackMounted = { firstTrackMounted = it }
                )
                LibraryCategory.RECENT -> TrackListPane(
                    title = I18n.t("Recently Played"),
                    tracks = recentTracks,
                    emptyIcon = TVIcons.Clock,
                    emptyText = I18n.t("No recent tracks yet"),
                    emptySubtitle = "播放过的歌曲会自动记录在这里",
                    currentKey = currentTrack?.compositeKey,
                    isPlaying = isPlaying,
                    likedMap = likedMap,
                    accent = accent,
                    onPlayAll = { appState.player.playQueue(recentTracks, 0); onOpenNowPlaying() },
                    onShuffle = { appState.player.playShuffled(recentTracks); onOpenNowPlaying() },
                    onLongClick = { i -> menuTarget = recentTracks to i },
                    onPlayTrack = { i -> appState.player.playQueue(recentTracks, i); onOpenNowPlaying() },
                    leftFocus = sidebarFocus,
                    firstTrackFocus = firstTrackFocus,
                    onFirstTrackMounted = { firstTrackMounted = it }
                )
                LibraryCategory.LOCAL -> TrackListPane(
                    title = I18n.t("Local Files"),
                    tracks = localTracks,
                    emptyIcon = TVIcons.FolderFill,
                    emptyText = I18n.t("No local audio files found"),
                    emptySubtitle = "通过手机伴侣局域网上传音频即可离线播放",
                    currentKey = currentTrack?.compositeKey,
                    isPlaying = isPlaying,
                    likedMap = likedMap,
                    accent = accent,
                    onPlayAll = { appState.player.playQueue(localTracks, 0); onOpenNowPlaying() },
                    onShuffle = { appState.player.playShuffled(localTracks); onOpenNowPlaying() },
                    onLongClick = { i -> menuTarget = localTracks to i },
                    onPlayTrack = { i -> appState.player.playQueue(localTracks, i); onOpenNowPlaying() },
                    leftFocus = sidebarFocus,
                    firstTrackFocus = firstTrackFocus,
                    onFirstTrackMounted = { firstTrackMounted = it }
                )
                LibraryCategory.PLAYLISTS -> GridPane(
                    title = I18n.t("Playlists"),
                    emptyIcon = TVIcons.MusicNoteList,
                    emptyText = I18n.t("No playlists yet"),
                    emptySubtitle = "在当前音源创建或收藏歌单后会同步显示",
                    accent = accent,
                    items = allPlaylists.map { Triple(it.name, it.owner, it.imageUrl) to TVRoute.PlaylistDetail(it) },
                    isPlaylistGrid = true,
                    leftFocus = sidebarFocus,
                    firstCardFocus = firstGridCardFocus,
                    onFirstCardMounted = { firstGridCardMounted = it },
                    onNavigate = onNavigate
                )
                LibraryCategory.ALBUMS -> GridPane(
                    title = I18n.t("Albums"),
                    emptyIcon = TVIcons.OpticalDisc,
                    emptyText = I18n.t("No saved albums yet"),
                    emptySubtitle = "在专辑详情页点击收藏即可加入音乐库",
                    accent = accent,
                    items = albums.map { Triple(it.name, it.artistNames, it.imageUrl) to TVRoute.AlbumDetail(it) },
                    leftFocus = sidebarFocus,
                    firstCardFocus = firstGridCardFocus,
                    onFirstCardMounted = { firstGridCardMounted = it },
                    onNavigate = onNavigate
                )
                LibraryCategory.SHOWS -> GridPane(
                    title = I18n.t("Podcasts"),
                    emptyIcon = TVIcons.MicFill,
                    emptyText = I18n.t("No subscribed podcasts yet"),
                    emptySubtitle = "订阅播客后可在此快捷继续收听",
                    accent = accent,
                    items = shows.map { Triple(it.name, it.publisher, it.imageUrl) to TVRoute.ShowDetail(it) },
                    leftFocus = sidebarFocus,
                    firstCardFocus = firstGridCardFocus,
                    onFirstCardMounted = { firstGridCardMounted = it },
                    onNavigate = onNavigate
                )
            }
        }
    }

    menuTarget?.let { (list, idx) ->
        list.getOrNull(idx)?.let { tr ->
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
                onDismiss = { menuTarget = null }
            )
        }
    }
}

@Composable
fun SidebarItemRow(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.035f else 1f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "sidebarScale"
    )
    val bg = when {
        focused -> Color.White
        selected -> accent.copy(alpha = 0.26f)
        else -> Color.Transparent
    }
    val fg = if (focused) Color.Black else Color.White
    val iconTint = when {
        focused -> Color.Black
        selected -> accent
        else -> Color.White.copy(alpha = 0.72f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .shadow(if (focused) 10.dp else 0.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(14.dp))
        Text(
            title,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (badgeCount > 0) {
            Text(
                "$badgeCount",
                color = if (focused) Color.White else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (focused) accent.copy(alpha = 0.9f) else accent)
                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TrackListPane(
    title: String,
    tracks: List<Track>,
    emptyIcon: ImageVector,
    emptyText: String,
    emptySubtitle: String,
    currentKey: String?,
    isPlaying: Boolean,
    likedMap: Map<String, Boolean>,
    accent: Color,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onLongClick: (Int) -> Unit,
    onPlayTrack: (Int) -> Unit,
    leftFocus: FocusRequester? = null,
    firstTrackFocus: FocusRequester? = null,
    onFirstTrackMounted: (Boolean) -> Unit = {}
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 16.dp, bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (tracks.isNotEmpty()) {
                    TVActionPillButton(
                        I18n.t("Play All"),
                        TVIcons.PlayFill,
                        prominent = true,
                        accent = accent,
                        modifier = if (leftFocus != null) Modifier.focusProperties { left = leftFocus } else Modifier,
                        onClick = onPlayAll
                    )
                    TVActionPillButton(I18n.t("Shuffle"), TVIcons.Shuffle, prominent = false, accent = accent, onClick = onShuffle)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (tracks.isEmpty()) {
            item {
                TVEmptyStateCard(emptyIcon, emptyText, emptySubtitle, accent)
            }
        } else {
            itemsIndexed(tracks, key = { idx, tr -> "lib-$idx-${tr.compositeKey}" }) { idx, tr ->
                if (idx == 0 && firstTrackFocus != null) {
                    DisposableEffect(Unit) {
                        onFirstTrackMounted(true)
                        onDispose { onFirstTrackMounted(false) }
                    }
                }
                val rowMod = Modifier
                    .then(if (idx == 0 && firstTrackFocus != null) Modifier.focusRequester(firstTrackFocus) else Modifier)
                    .then(if (leftFocus != null) Modifier.focusProperties { left = leftFocus } else Modifier)
                TVTrackRow(
                    track = tr,
                    index = idx,
                    isCurrent = tr.compositeKey == currentKey,
                    isPlaying = isPlaying,
                    isLiked = likedMap[tr.compositeKey] == true,
                    accent = accent,
                    modifier = rowMod,
                    onLongClick = { onLongClick(idx) },
                    onClick = { onPlayTrack(idx) }
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun GridPane(
    title: String,
    emptyIcon: ImageVector,
    emptyText: String,
    emptySubtitle: String,
    accent: Color,
    items: List<Pair<Triple<String, String?, String?>, TVRoute>>,
    isPlaylistGrid: Boolean = false,
    leftFocus: FocusRequester? = null,
    firstCardFocus: FocusRequester? = null,
    onFirstCardMounted: (Boolean) -> Unit = {},
    onNavigate: (TVRoute) -> Unit
) {
    val rows = remember(items) { items.chunked(4) }
    val hasTrailingPartial = rows.size >= 2 && rows.last().size < 4
    val lastRowLastFocus = remember(items.size) { FocusRequester() }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item { Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        if (items.isEmpty()) {
            item {
                TVEmptyStateCard(emptyIcon, emptyText, emptySubtitle, accent)
            }
        } else {
            itemsIndexed(
                rows,
                key = { rIdx, row -> "lib-grid-$rIdx-${row.first().first.first}" }
            ) { rIdx, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    row.forEachIndexed { colIdx, (meta, route) ->
                        val isFirstCard = (rIdx == 0 && colIdx == 0 && firstCardFocus != null)
                        if (isFirstCard) {
                            DisposableEffect(Unit) {
                                onFirstCardMounted(true)
                                onDispose { onFirstCardMounted(false) }
                            }
                        }
                        val isLastRowLast = hasTrailingPartial && rIdx == rows.lastIndex && colIdx == row.lastIndex
                        val isAboveGap = hasTrailingPartial && rIdx == rows.lastIndex - 1 && colIdx >= rows.last().size
                        val cardModifier = Modifier
                            .then(if (isFirstCard) Modifier.focusRequester(firstCardFocus!!) else Modifier)
                            .then(if (isLastRowLast) Modifier.focusRequester(lastRowLastFocus) else Modifier)
                            .focusProperties {
                                if (colIdx == 0 && leftFocus != null) left = leftFocus
                                if (colIdx == 3 || colIdx == row.lastIndex) right = FocusRequester.Cancel
                                if (isAboveGap) down = lastRowLastFocus
                            }
                        if (isPlaylistGrid) {
                            TVPlaylistPosterCard(meta.first, meta.second, meta.third, size = 136.dp, modifier = cardModifier) { onNavigate(route) }
                        } else {
                            TVPosterCard(meta.first, meta.second, meta.third, size = 136.dp, modifier = cardModifier) { onNavigate(route) }
                        }
                    }
                }
            }
        }
    }
}
