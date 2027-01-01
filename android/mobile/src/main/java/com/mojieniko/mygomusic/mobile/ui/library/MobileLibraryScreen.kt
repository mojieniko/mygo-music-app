package com.mojieniko.mygomusic.mobile.ui.library

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.mobile.ui.components.MobileArtworkImage
import com.mojieniko.mygomusic.mobile.ui.components.MobileInlineTopBar
import com.mojieniko.mygomusic.mobile.ui.components.MobilePosterCard
import com.mojieniko.mygomusic.mobile.ui.components.MobileStationCard
import com.mojieniko.mygomusic.mobile.ui.detail.MobileDetailRoute
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.Playlist
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 手机端音乐库（1:1 对齐 Apple `compactLibraryList`：音源名分组 + 自定义导航项 + 40dp 歌单分组列表行）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileLibraryScreen(
    appState: AppState,
    bottomPadding: Dp,
    onOpenDetail: (MobileDetailRoute) -> Unit,
    onOpenNowPlaying: () -> Unit = {}
) {
    val colors = LocalMobileColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = I18n.languageCode()
    val activeSourceId by appState.activeSourceId.collectAsState()
    val pluginSources by appState.pluginSources.collectAsState()
    val isLoadingHome by appState.isLoadingHome.collectAsState()
    val likedTracks by appState.likedTracks.collectAsState()
    val recentTracks by appState.recentTracks.collectAsState()
    val offlineTracks by appState.offlineTracks.collectAsState()
    val myPlaylists by appState.myPlaylists.collectAsState()
    val savedPlaylists by appState.savedPlaylists.collectAsState()
    val savedAlbums by appState.savedAlbums.collectAsState()
    val stations by appState.stations.collectAsState()
    val shows by appState.shows.collectAsState()

    val activeSource = remember(activeSourceId, pluginSources) {
        appState.sourceForId(activeSourceId)
    }
    val sourceInfo = remember(activeSource) {
        activeSource?.info()
    }
    val customNavItems = remember(sourceInfo, lang) {
        val builtinTitles = setOf(
            I18n.t("Liked Songs"),
            I18n.t("Recently Played"),
            I18n.t("Offline Downloads"),
            "Liked Songs",
            "Recently Played",
            "Offline Downloads",
            "我喜欢的音乐",
            "最近播放",
            "离线下载"
        )
        sourceInfo?.navigation.orEmpty().filter {
            !it.page.isNullOrBlank() &&
                it.builtin == null &&
                it.title?.trim() !in builtinTitles
        }
    }
    val likedNav = remember(sourceInfo) {
        sourceInfo?.navigation?.firstOrNull { it.builtin == "liked" || it.builtin == "likes" }
    }
    val recentNav = remember(sourceInfo) {
        sourceInfo?.navigation?.firstOrNull { it.builtin == "recent" }
    }
    val canShowLiked = activeSourceId == "local" || activeSource?.can("liked") == true || likedTracks.isNotEmpty()
    val canShowRecent = activeSourceId == "local" || activeSource?.can("recent") == true || recentTracks.isNotEmpty()

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var imported = 0
            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    val fileName = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "track.mp3"
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull() ?: continue
                    if (appState.importLocalAudio(bytes, fileName).isSuccess) imported += 1
                }
            }
            appState.showToast(
                if (imported > 0) "已导入 $imported 个本地文件" else "未导入有效音频文件"
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        MobileInlineTopBar(
            title = I18n.t("Library"),
            trailing = if (activeSourceId == "local") {
                {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.elevatedSurface)
                            .clickable {
                                importLauncher.launch(arrayOf("audio/*", "application/octet-stream"))
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(TVIcons.Plus, contentDescription = null, tint = colors.accent, modifier = Modifier.size(13.dp))
                        Text(
                            text = I18n.t("Import"),
                            color = colors.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else null
        )

        PullToRefreshBox(
            isRefreshing = isLoadingHome,
            onRefresh = { appState.requestRefreshActiveSource() },
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding)
            ) {
                item(key = "source_header") {
                    LibraryGroupHeader(sourceInfo?.name?.takeIf { it.isNotBlank() } ?: I18n.t("Library"))
                }
                item(key = "shortcuts") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.elevatedSurface)
                    ) {
                        if (canShowLiked) {
                            LibraryShortcutRow(
                                icon = likedNav?.icon?.let { TVIcons.forNavIcon(it) } ?: TVIcons.HeartFill,
                                title = likedNav?.title?.takeIf { it.isNotBlank() } ?: I18n.t("Liked Songs"),
                                count = likedTracks.size,
                                onClick = { onOpenDetail(MobileDetailRoute.LikedTracks) }
                            )
                        }
                        if (canShowRecent) {
                            LibraryShortcutRow(
                                icon = recentNav?.icon?.let { TVIcons.forNavIcon(it) } ?: TVIcons.Clock,
                                title = recentNav?.title?.takeIf { it.isNotBlank() } ?: I18n.t("Recently Played"),
                                count = recentTracks.size,
                                onClick = { onOpenDetail(MobileDetailRoute.RecentTracks) }
                            )
                        }
                        LibraryShortcutRow(
                            icon = TVIcons.ArrowDownCircleFill,
                            title = I18n.t("Offline Downloads"),
                            count = offlineTracks.size,
                            onClick = { onOpenDetail(MobileDetailRoute.OfflineDownloads) }
                        )
                        customNavItems.forEachIndexed { idx, nav ->
                            val page = nav.page.orEmpty()
                            LibraryShortcutRow(
                                icon = TVIcons.forNavIcon(nav.icon),
                                title = nav.title?.takeIf { it.isNotBlank() } ?: page,
                                count = null,
                                showDivider = idx < customNavItems.lastIndex,
                                onClick = { onOpenDetail(MobileDetailRoute.BrowseDetail(page, nav.title ?: page)) }
                            )
                        }
                    }
                }

                // 仅本地音源或独立「本机内容」展示本地音乐入口，避免混入第三方插件分组
                if (activeSourceId == "local") {
                    item(key = "local_device_section") {
                        LibraryGroupHeader(I18n.t("Local Music"))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.elevatedSurface)
                        ) {
                            LibraryShortcutRow(
                                icon = TVIcons.FolderFill,
                                title = I18n.t("Local Music"),
                                count = null,
                                showDivider = false,
                                onClick = { onOpenDetail(MobileDetailRoute.LocalTracks) }
                            )
                        }
                    }
                }

                if (stations.isNotEmpty()) {
                    item(key = "stations") {
                        LibrarySectionTitle(I18n.t("Stations"))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(stations, key = { it.id }) { st ->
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

                if (myPlaylists.isNotEmpty()) {
                    item(key = "my_playlists") {
                        LibraryGroupHeader(I18n.t("My Playlists"))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.elevatedSurface)
                        ) {
                            myPlaylists.forEachIndexed { idx, pl ->
                                LibraryPlaylistRow(
                                    playlist = pl,
                                    subtitle = pl.trackCount?.let { "$it ${I18n.t("tracks")}" } ?: pl.owner,
                                    showDivider = idx < myPlaylists.lastIndex,
                                    onClick = { onOpenDetail(MobileDetailRoute.PlaylistDetail(pl)) }
                                )
                            }
                        }
                    }
                }

                if (savedPlaylists.isNotEmpty()) {
                    item(key = "saved_playlists") {
                        LibraryGroupHeader(I18n.t("Saved Playlists"))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.elevatedSurface)
                        ) {
                            savedPlaylists.forEachIndexed { idx, pl ->
                                LibraryPlaylistRow(
                                    playlist = pl,
                                    subtitle = listOfNotNull(
                                        pl.trackCount?.let { "$it ${I18n.t("tracks")}" },
                                        pl.owner?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ").ifBlank { null },
                                    showDivider = idx < savedPlaylists.lastIndex,
                                    onClick = { onOpenDetail(MobileDetailRoute.PlaylistDetail(pl)) }
                                )
                            }
                        }
                    }
                }

                if (savedAlbums.isNotEmpty()) {
                    item(key = "saved_albums") {
                        LibrarySectionTitle(I18n.t("Saved Albums"))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(savedAlbums, key = { it.id }) { alb ->
                                MobilePosterCard(
                                    title = alb.name,
                                    subtitle = alb.artistNames.ifBlank { alb.released },
                                    artworkUrl = alb.imageUrl,
                                    placeholderIcon = TVIcons.OpticalDisc,
                                    onClick = { onOpenDetail(MobileDetailRoute.AlbumDetail(alb)) }
                                )
                            }
                        }
                    }
                }

                if (shows.isNotEmpty()) {
                    item(key = "shows") {
                        LibrarySectionTitle(I18n.t("Podcasts"))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(shows, key = { it.id }) { show ->
                                MobilePosterCard(
                                    title = show.name,
                                    subtitle = show.publisher,
                                    artworkUrl = show.imageUrl,
                                    placeholderIcon = TVIcons.MicFill,
                                    onClick = { onOpenDetail(MobileDetailRoute.ShowDetail(show)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryGroupHeader(title: String) {
    val colors = LocalMobileColors.current
    Text(
        text = title,
        color = colors.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 28.dp, end = 20.dp, top = 18.dp, bottom = 6.dp)
    )
}

@Composable
private fun LibraryShortcutRow(
    icon: ImageVector,
    title: String,
    count: Int?,
    showDivider: Boolean = true,
    onClick: () -> Unit
) {
    val colors = LocalMobileColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (count != null && count > 0) {
                Text(
                    text = count.toString(),
                    color = colors.textTertiary,
                    fontSize = 13.5.sp,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
            Icon(
                imageVector = TVIcons.ChevronRight,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(13.dp)
            )
        }
        if (showDivider) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 50.dp)
                    .height(0.5.dp)
                    .background(colors.divider)
            )
        }
    }
}

@Composable
private fun LibraryPlaylistRow(
    playlist: Playlist,
    subtitle: String?,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalMobileColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MobileArtworkImage(
                url = playlist.imageUrl,
                contentDescription = playlist.name,
                shape = RoundedCornerShape(8.dp),
                sizeHintPx = 140,
                placeholderIcon = TVIcons.MusicNoteList,
                modifier = Modifier
                    .size(40.dp)
                    .border(0.5.dp, colors.artworkBorder, RoundedCornerShape(8.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    color = colors.textPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = TVIcons.ChevronRight,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(13.dp)
            )
        }
        if (showDivider) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 66.dp)
                    .height(0.5.dp)
                    .background(colors.divider)
            )
        }
    }
}

@Composable
private fun LibrarySectionTitle(title: String) {
    val colors = LocalMobileColors.current
    Text(
        text = title,
        color = colors.textPrimary,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
    )
}
