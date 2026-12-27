package com.mojieniko.mygomusic.tv.ui.library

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.components.TVActionPillButton
import com.mojieniko.mygomusic.tv.ui.components.TVPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVTrackRow
import com.mojieniko.mygomusic.tv.ui.home.TVRoute
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign

private enum class LibraryCategory(val titleKey: String, val icon: ImageVector) {
    LIKED("Liked Songs", Icons.Rounded.Favorite),
    PLAYLISTS("Playlists", Icons.Rounded.QueueMusic),
    ALBUMS("Albums", Icons.Rounded.Album),
    RECENT("Recently Played", Icons.Rounded.History),
    SHOWS("Podcasts", Icons.Rounded.Mic),
    LOCAL("Local Files", Icons.Rounded.Folder)
}

@Composable
fun LibraryScreen(
    appState: AppState,
    onNavigate: (TVRoute) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    var selected by remember { mutableStateOf(LibraryCategory.LIKED) }
    var localTracks by remember { mutableStateOf<List<Track>>(emptyList()) }

    val likedTracks by appState.likedTracks.collectAsState()
    val recentTracks by appState.recentTracks.collectAsState()
    val playlists by appState.myPlaylists.collectAsState()
    val albums by appState.savedAlbums.collectAsState()
    val shows by appState.shows.collectAsState()
    val settings by appState.settings.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val sidebarFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { sidebarFocus.requestFocus() }
    }

    LaunchedEffect(selected) {
        if (selected == LibraryCategory.LOCAL) {
            appState.localSource.rescanSync()
            localTracks = appState.localSource.recent()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(TVDesign.SidebarSpacing)
    ) {
        // 左侧固定宽边栏
        Column(
            modifier = Modifier
                .width(TVDesign.SidebarWidth)
                .fillMaxHeight()
                .focusGroup()
                .clip(RoundedCornerShape(16.dp))
                .background(TVDesign.GlassSurface)
                .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                I18n.t("Library"),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            LibraryCategory.entries.forEach { cat ->
                SidebarItemRow(
                    title = I18n.t(cat.titleKey),
                    icon = cat.icon,
                    selected = (cat == selected),
                    accent = accent,
                    modifier = if (cat == selected) Modifier.focusRequester(sidebarFocus) else Modifier
                ) { selected = cat }
            }
            Spacer(Modifier.weight(1f))
            Text(
                appState.activeSource.info().name,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        // 右侧内容区
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            when (selected) {
                LibraryCategory.LIKED -> TrackListPane(
                    title = I18n.t("Liked Songs"),
                    tracks = likedTracks,
                    emptyText = I18n.t("No liked songs yet"),
                    currentKey = currentTrack?.compositeKey,
                    isPlaying = isPlaying,
                    accent = accent,
                    onPlayAll = { appState.player.playQueue(likedTracks, 0); onOpenNowPlaying() },
                    onShuffle = { appState.player.playShuffled(likedTracks); onOpenNowPlaying() },
                    onPlayTrack = { i -> appState.player.playQueue(likedTracks, i); onOpenNowPlaying() }
                )
                LibraryCategory.RECENT -> TrackListPane(
                    title = I18n.t("Recently Played"),
                    tracks = recentTracks,
                    emptyText = I18n.t("No recent tracks yet"),
                    currentKey = currentTrack?.compositeKey,
                    isPlaying = isPlaying,
                    accent = accent,
                    onPlayAll = { appState.player.playQueue(recentTracks, 0); onOpenNowPlaying() },
                    onShuffle = { appState.player.playShuffled(recentTracks); onOpenNowPlaying() },
                    onPlayTrack = { i -> appState.player.playQueue(recentTracks, i); onOpenNowPlaying() }
                )
                LibraryCategory.LOCAL -> TrackListPane(
                    title = I18n.t("Local Files"),
                    tracks = localTracks,
                    emptyText = I18n.t("No local audio files found"),
                    currentKey = currentTrack?.compositeKey,
                    isPlaying = isPlaying,
                    accent = accent,
                    onPlayAll = { appState.player.playQueue(localTracks, 0); onOpenNowPlaying() },
                    onShuffle = { appState.player.playShuffled(localTracks); onOpenNowPlaying() },
                    onPlayTrack = { i -> appState.player.playQueue(localTracks, i); onOpenNowPlaying() }
                )
                LibraryCategory.PLAYLISTS -> GridPane(
                    title = I18n.t("Playlists"),
                    emptyText = I18n.t("No playlists yet"),
                    items = playlists.map { Triple(it.name, it.owner, it.imageUrl) to TVRoute.PlaylistDetail(it) },
                    onNavigate = onNavigate
                )
                LibraryCategory.ALBUMS -> GridPane(
                    title = I18n.t("Albums"),
                    emptyText = I18n.t("No saved albums yet"),
                    items = albums.map { Triple(it.name, it.artistNames, it.imageUrl) to TVRoute.AlbumDetail(it) },
                    onNavigate = onNavigate
                )
                LibraryCategory.SHOWS -> GridPane(
                    title = I18n.t("Podcasts"),
                    emptyText = I18n.t("No subscribed podcasts yet"),
                    items = shows.map { Triple(it.name, it.publisher, it.imageUrl) to TVRoute.ShowDetail(it) },
                    onNavigate = onNavigate
                )
            }
        }
    }
}

@Composable
fun SidebarItemRow(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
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
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
        Text(title, color = fg, fontSize = 13.sp, fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun TrackListPane(
    title: String,
    tracks: List<Track>,
    emptyText: String,
    currentKey: String?,
    isPlaying: Boolean,
    accent: Color,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onPlayTrack: (Int) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(top = 6.dp, bottom = TVDesign.BottomInset),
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
                    TVActionPillButton(I18n.t("Play All"), Icons.Rounded.PlayArrow, prominent = true, accent = accent, onClick = onPlayAll)
                    TVActionPillButton(I18n.t("Shuffle"), Icons.Rounded.Shuffle, prominent = false, accent = accent, onClick = onShuffle)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        if (tracks.isEmpty()) {
            item {
                Text(emptyText, color = Color.White.copy(alpha = 0.56f), fontSize = 14.sp, modifier = Modifier.padding(top = 24.dp))
            }
        } else {
            itemsIndexed(tracks) { idx, tr ->
                TVTrackRow(
                    track = tr,
                    index = idx,
                    isCurrent = tr.compositeKey == currentKey,
                    isPlaying = isPlaying,
                    accent = accent,
                    onClick = { onPlayTrack(idx) }
                )
            }
        }
    }
}

@Composable
private fun GridPane(
    title: String,
    emptyText: String,
    items: List<Pair<Triple<String, String?, String?>, TVRoute>>,
    onNavigate: (TVRoute) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(top = 6.dp, bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        if (items.isEmpty()) {
            item {
                Text(emptyText, color = Color.White.copy(alpha = 0.56f), fontSize = 14.sp, modifier = Modifier.padding(top = 24.dp))
            }
        } else {
            items.chunked(4).forEach { row ->
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEach { (meta, route) ->
                            TVPosterCard(meta.first, meta.second, meta.third, size = 136.dp) { onNavigate(route) }
                        }
                    }
                }
            }
        }
    }
}
