package com.mojieniko.mygomusic.mobile.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.mobile.ui.components.MobileArtworkImage
import com.mojieniko.mygomusic.mobile.ui.components.MobileInlineTopBar
import com.mojieniko.mygomusic.mobile.ui.components.MobileTrackRow
import com.mojieniko.mygomusic.mobile.ui.detail.MobileDetailRoute
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.mobile.ui.theme.MobileDesign
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.SearchKind
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.launch

/**
 * 手机端搜索页（对齐 Apple `SearchView`：`xmark.circle.fill` 清除圆钮 + 优雅空态 + 2 列自适应海报网格）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MobileSearchScreen(
    appState: AppState,
    bottomPadding: Dp,
    onOpenDetail: (MobileDetailRoute) -> Unit,
    onTrackMoreClick: (Track) -> Unit = {}
) {
    val colors = LocalMobileColors.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val lang = I18n.languageCode()

    val query by appState.searchQuery.collectAsState()
    val kind by appState.searchKind.collectAsState()
    val result by appState.searchResult.collectAsState()
    val suggestions by appState.searchSuggestions.collectAsState()
    val isSearching by appState.isSearching.collectAsState()
    val searchError by appState.searchError.collectAsState()
    val isLoadingMore by appState.isLoadingMoreSearch.collectAsState()
    val settings by appState.settings.collectAsState()
    val likedMap by appState.likedMap.collectAsState()
    val downloadedKeys by appState.downloadedTrackKeys.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()

    val kinds = androidx.compose.runtime.remember(lang) {
        listOf(
            SearchKind.TRACKS to I18n.t("Songs"),
            SearchKind.ALBUMS to I18n.t("Albums"),
            SearchKind.ARTISTS to I18n.t("Artists"),
            SearchKind.PLAYLISTS to I18n.t("Playlists"),
            SearchKind.SHOWS to I18n.t("Podcasts")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        MobileInlineTopBar(title = I18n.t("Search"))

        // Apple 风格 12dp 圆角灰色搜索槽
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.elevatedSurface)
                .border(0.6.dp, colors.glassBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = TVIcons.MagnifyingGlass,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(9.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = I18n.t("Songs, albums, artists..."),
                        color = colors.textTertiary,
                        fontSize = 15.sp
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = {
                        appState.setSearchQuery(it)
                        if (it.isNotBlank()) appState.triggerSearch(debounceMs = 450L, withSuggestions = true)
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = MobileDesign.AppFontFamily,
                        color = colors.textPrimary,
                        fontSize = 15.sp
                    ),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboardController?.hide()
                        appState.triggerSearch(0L)
                    }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { appState.setSearchQuery("") },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = TVIcons.XmarkCircleFill,
                        contentDescription = I18n.t("Clear"),
                        tint = colors.textTertiary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // 分类标签条
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(kinds, key = { it.first.name }) { (k, label) ->
                val selected = k == kind
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) colors.accent else colors.elevatedSurface)
                        .clickable {
                            appState.setSearchKind(k)
                            if (query.isNotBlank()) appState.triggerSearch(0L)
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        if (query.isBlank()) {
            if (settings.searchHistory.isNotEmpty()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = I18n.t("Recent Searches"),
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = I18n.t("Clear"),
                            color = colors.accent,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable {
                                appState.updateSettings { it.copy(searchHistory = emptyList()) }
                            }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        settings.searchHistory.forEach { term ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.elevatedSurface)
                                    .clickable {
                                        keyboardController?.hide()
                                        appState.setSearchQuery(term)
                                        appState.triggerSearch(0L)
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = term,
                                    color = colors.textPrimary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            } else {
                // 居中大放大镜优雅空态
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = bottomPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = TVIcons.MagnifyingGlass,
                        contentDescription = null,
                        tint = colors.textTertiary.copy(alpha = 0.45f),
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = I18n.t("Songs, albums, artists..."),
                        color = colors.textSecondary,
                        fontSize = 14.5.sp
                    )
                }
            }
        } else if (isSearching) {
            if (suggestions.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    items(suggestions.take(6), key = { "sug_$it" }) { sug ->
                        SearchSuggestionRow(
                            text = sug,
                            onClick = {
                                keyboardController?.hide()
                                appState.setSearchQuery(sug)
                                appState.triggerSearch(0L)
                            }
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp)
            }
        } else if (!searchError.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 24.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = searchError.orEmpty(),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent)
                        .clickable {
                            keyboardController?.hide()
                            appState.triggerSearch(0L)
                        }
                        .padding(horizontal = 20.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = I18n.t("Retry"),
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            val hasMore = result.more == true
            val isEmptyResult = when (kind) {
                SearchKind.TRACKS -> result.tracks.isNullOrEmpty()
                SearchKind.ALBUMS -> result.albums.isNullOrEmpty()
                SearchKind.ARTISTS -> result.artists.isNullOrEmpty()
                SearchKind.PLAYLISTS -> result.playlists.isNullOrEmpty()
                SearchKind.SHOWS -> result.shows.isNullOrEmpty()
            }
            if (isEmptyResult && suggestions.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    items(suggestions.take(8), key = { "sug_empty_$it" }) { sug ->
                        SearchSuggestionRow(
                            text = sug,
                            onClick = {
                                keyboardController?.hide()
                                appState.setSearchQuery(sug)
                                appState.triggerSearch(0L)
                            }
                        )
                    }
                }
            } else if (isEmptyResult) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = bottomPadding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = TVIcons.MagnifyingGlass,
                        contentDescription = null,
                        tint = colors.textTertiary.copy(alpha = 0.45f),
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = I18n.t("No Results"),
                        color = colors.textSecondary,
                        fontSize = 14.5.sp
                    )
                }
            } else {
                when (kind) {
                    SearchKind.TRACKS -> {
                        val tracks = result.tracks.orEmpty()
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = bottomPadding)
                        ) {
                            itemsIndexed(tracks, key = { idx, t -> "${t.compositeKey}_$idx" }) { idx, track ->
                                MobileTrackRow(
                                    track = track,
                                    isCurrent = track.compositeKey == currentTrack?.compositeKey,
                                    isPlaying = isPlaying,
                                    isLiked = likedMap[track.compositeKey] == true,
                                    isDownloaded = track.compositeKey in downloadedKeys,
                                    showDivider = idx < tracks.lastIndex,
                                    onClick = { appState.player.playQueue(tracks, idx) },
                                    onToggleLike = if (appState.sourceForId(track.source)?.can("like") == true) {
                                        { scope.launch { appState.toggleLike(track) } }
                                    } else null,
                                    onMoreClick = { onTrackMoreClick(track) },
                                    onSwipePlayNext = {
                                        appState.player.playNext(track)
                                        appState.showToast(I18n.t("Added to Play Next"))
                                    },
                                    onSwipeSecondary = { scope.launch { appState.downloadTrackForOffline(track) } }
                                )
                            }
                            if (hasMore) {
                                item(key = "load_more_tracks") {
                                    SearchLoadMoreFooter(
                                        isLoading = isLoadingMore,
                                        onClick = { scope.launch { appState.loadMoreSearch() } }
                                    )
                                }
                            }
                        }
                    }

                    SearchKind.ALBUMS -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(result.albums.orEmpty(), key = { it.id }) { album ->
                                SearchGridPoster(
                                    title = album.name,
                                    subtitle = album.artistNames.ifBlank { album.released.orEmpty() },
                                    imageUrl = album.imageUrl,
                                    circular = false,
                                    placeholderIcon = TVIcons.OpticalDisc,
                                    onClick = { onOpenDetail(MobileDetailRoute.AlbumDetail(album)) }
                                )
                            }
                            if (hasMore) {
                                item(
                                    key = "load_more_albums",
                                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }
                                ) {
                                    SearchLoadMoreFooter(
                                        isLoading = isLoadingMore,
                                        onClick = { scope.launch { appState.loadMoreSearch() } }
                                    )
                                }
                            }
                        }
                    }

                    SearchKind.ARTISTS -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(result.artists.orEmpty(), key = { it.id }) { artist ->
                                SearchGridPoster(
                                    title = artist.name,
                                    subtitle = I18n.t("Artist"),
                                    imageUrl = artist.imageUrl,
                                    circular = true,
                                    placeholderIcon = TVIcons.PersonFill,
                                    onClick = { onOpenDetail(MobileDetailRoute.ArtistDetail(artist)) }
                                )
                            }
                            if (hasMore) {
                                item(
                                    key = "load_more_artists",
                                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }
                                ) {
                                    SearchLoadMoreFooter(
                                        isLoading = isLoadingMore,
                                        onClick = { scope.launch { appState.loadMoreSearch() } }
                                    )
                                }
                            }
                        }
                    }

                    SearchKind.PLAYLISTS -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(result.playlists.orEmpty(), key = { it.id }) { pl ->
                                SearchGridPoster(
                                    title = pl.name,
                                    subtitle = pl.owner ?: pl.description.orEmpty(),
                                    imageUrl = pl.imageUrl,
                                    circular = false,
                                    placeholderIcon = TVIcons.MusicNoteList,
                                    onClick = { onOpenDetail(MobileDetailRoute.PlaylistDetail(pl)) }
                                )
                            }
                            if (hasMore) {
                                item(
                                    key = "load_more_playlists",
                                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }
                                ) {
                                    SearchLoadMoreFooter(
                                        isLoading = isLoadingMore,
                                        onClick = { scope.launch { appState.loadMoreSearch() } }
                                    )
                                }
                            }
                        }
                    }

                    SearchKind.SHOWS -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(result.shows.orEmpty(), key = { it.id }) { show ->
                                SearchGridPoster(
                                    title = show.name,
                                    subtitle = show.publisher.orEmpty(),
                                    imageUrl = show.imageUrl,
                                    circular = false,
                                    placeholderIcon = TVIcons.MicFill,
                                    onClick = { onOpenDetail(MobileDetailRoute.ShowDetail(show)) }
                                )
                            }
                            if (hasMore) {
                                item(
                                    key = "load_more_shows",
                                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }
                                ) {
                                    SearchLoadMoreFooter(
                                        isLoading = isLoadingMore,
                                        onClick = { scope.launch { appState.loadMoreSearch() } }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSuggestionRow(
    text: String,
    onClick: () -> Unit
) {
    val colors = LocalMobileColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = TVIcons.MagnifyingGlass,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = text,
            color = colors.textPrimary,
            fontSize = 14.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SearchLoadMoreFooter(
    isLoading: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalMobileColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = colors.accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.elevatedSurface)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 20.dp, vertical = 9.dp)
            ) {
                Text(
                    text = I18n.t("Load More"),
                    color = colors.accent,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SearchGridPoster(
    title: String,
    subtitle: String,
    imageUrl: String?,
    circular: Boolean,
    placeholderIcon: androidx.compose.ui.graphics.vector.ImageVector = TVIcons.MusicNote,
    onClick: () -> Unit
) {
    val colors = LocalMobileColors.current
    val shape = if (circular) CircleShape else RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = if (circular) Alignment.CenterHorizontally else Alignment.Start
    ) {
        MobileArtworkImage(
            url = imageUrl,
            contentDescription = title,
            shape = shape,
            sizeHintPx = 480,
            placeholderIcon = placeholderIcon,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .border(0.5.dp, colors.artworkBorder, shape)
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (circular) TextAlign.Center else TextAlign.Start
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (circular) TextAlign.Center else TextAlign.Start
            )
        }
    }
}
