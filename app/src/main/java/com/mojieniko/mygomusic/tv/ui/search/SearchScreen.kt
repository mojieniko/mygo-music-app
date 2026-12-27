package com.mojieniko.mygomusic.tv.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.SearchKind
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.components.TVActionPillButton
import com.mojieniko.mygomusic.tv.ui.components.TVPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVTrackRow
import com.mojieniko.mygomusic.tv.ui.home.TVRoute
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 遥控器友好搜索页：系统输入法 + A-Z/0-9 快捷输入条 + 历史/建议胶囊 + 5 分类结果。
 */
@Composable
fun SearchScreen(
    appState: AppState,
    onNavigate: (TVRoute) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val query by appState.searchQuery.collectAsState()
    val kind by appState.searchKind.collectAsState()
    val result by appState.searchResult.collectAsState()
    val suggestions by appState.searchSuggestions.collectAsState()
    val isSearching by appState.isSearching.collectAsState()
    val settings by appState.settings.collectAsState()
    val currentTrack by appState.player.currentTrack.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var isEditing by remember { mutableStateOf(false) }
    var searchBoxFocused by remember { mutableStateOf(false) }
    val textFieldFocus = remember { FocusRequester() }

    // 按返回键先退出编辑态收起软键盘
    BackHandler(enabled = isEditing) {
        isEditing = false
        keyboard?.hide()
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            runCatching { textFieldFocus.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }

    // 350ms 防抖自动联想与搜索
    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@LaunchedEffect
        delay(350)
        appState.updateSuggestions(trimmed)
        appState.performSearch()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 搜索框与按钮：默认非编辑态胶囊，避免方向键经过时误弹搜狗输入法锁死按键
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TVDesign.HorizontalInset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (searchBoxFocused && !isEditing) Color.White.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.1f)
                        )
                        .border(
                            width = if (searchBoxFocused || isEditing) 1.5.dp else 1.dp,
                            color = if (isEditing) accent else if (searchBoxFocused) Color.White else Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .then(
                            if (!isEditing) {
                                Modifier
                                    .onFocusChanged { searchBoxFocused = it.isFocused || it.hasFocus }
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { isEditing = true }
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.72f))
                    Box(modifier = Modifier.weight(1f)) {
                        if (isEditing) {
                            BasicTextField(
                                value = query,
                                onValueChange = { appState.setSearchQuery(it) },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                                cursorBrush = SolidColor(accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        isEditing = false
                                        keyboard?.hide()
                                        scope.launch { appState.performSearch() }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(textFieldFocus)
                            )
                        } else if (query.isEmpty()) {
                            Text(
                                "${I18n.t("Songs, albums, artists, playlists")}（按确认调用系统输入法）",
                                color = Color.White.copy(alpha = 0.50f),
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        } else {
                            Text(
                                query,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
                TVActionPillButton(I18n.t("Search"), Icons.Rounded.Search, prominent = true, accent = accent) {
                    isEditing = false
                    keyboard?.hide()
                    scope.launch { appState.performSearch() }
                }
                if (query.isNotEmpty()) {
                    TVActionPillButton("", Icons.Rounded.Backspace, prominent = false, accent = accent) {
                        appState.setSearchQuery(query.dropLast(1))
                    }
                    TVActionPillButton("", Icons.Rounded.Clear, prominent = false, accent = accent) {
                        appState.setSearchQuery("")
                    }
                }
            }
        }

        // 5 分类分段
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchKind.entries) { k ->
                    val label = when (k) {
                        SearchKind.TRACKS -> I18n.t("Songs")
                        SearchKind.ALBUMS -> I18n.t("Albums")
                        SearchKind.ARTISTS -> I18n.t("Artists")
                        SearchKind.PLAYLISTS -> I18n.t("Playlists")
                        SearchKind.SHOWS -> I18n.t("Podcasts")
                    }
                    TVActionPillButton(label, prominent = (k == kind), accent = accent) {
                        appState.setSearchKind(k)
                        if (query.isNotBlank()) scope.launch { appState.performSearch() }
                    }
                }
            }
        }

        // 搜索历史或建议胶囊
        if (query.isBlank() && settings.searchHistory.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TVDesign.HorizontalInset),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(I18n.t("Recent Searches"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        TVActionPillButton(I18n.t("Clear History"), prominent = false, accent = accent) {
                            appState.updateSettings { it.copy(searchHistory = emptyList()) }
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(settings.searchHistory) { kw ->
                            TVActionPillButton(kw, Icons.Rounded.History, prominent = false, accent = accent) {
                                appState.setSearchQuery(kw)
                                scope.launch { appState.performSearch() }
                            }
                        }
                    }
                }
            }
        } else if (suggestions.isNotEmpty()) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(suggestions.take(8)) { sug ->
                        TVActionPillButton(sug, Icons.Rounded.Search, prominent = false, accent = accent) {
                            appState.setSearchQuery(sug)
                            scope.launch { appState.performSearch() }
                        }
                    }
                }
            }
        }

        // 2 行全屏居中 D-Pad 快捷字母网格（零横滑溢出）
        item {
            val row1 = ('A'..'R').map { it.toString() }
            val row2 = ('S'..'Z').map { it.toString() } + ('0'..'9').map { it.toString() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TVDesign.HorizontalInset),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row1.forEach { ch ->
                        SearchKeyChip(ch, accent) {
                            appState.setSearchQuery(query + ch.lowercase())
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row2.forEach { ch ->
                        SearchKeyChip(ch, accent) {
                            appState.setSearchQuery(query + ch.lowercase())
                        }
                    }
                    SearchKeyChip("␣", accent, wide = true) {
                        appState.setSearchQuery("$query ")
                    }
                    SearchKeyChip("⌫", accent, wide = true) {
                        appState.setSearchQuery(query.dropLast(1))
                    }
                }
            }
        }

        // 结果区域
        if (isSearching) {
            item {
                Row(
                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(I18n.t("Searching…"), color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                }
            }
        } else {
            val tracks = result.tracks.orEmpty()
            if (tracks.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tracks.chunked(2).forEachIndexed { rIdx, pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEachIndexed { cIdx, tr ->
                                    val idx = rIdx * 2 + cIdx
                                    Box(modifier = Modifier.weight(1f)) {
                                        TVTrackRow(
                                            track = tr,
                                            isCurrent = tr.compositeKey == currentTrack?.compositeKey,
                                            isPlaying = isPlaying,
                                            accent = accent
                                        ) {
                                            appState.player.playQueue(tracks, idx)
                                            onOpenNowPlaying()
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            val albums = result.albums.orEmpty()
            if (albums.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
                    ) {
                        items(albums) { a ->
                            TVPosterCard(a.name, a.artistNames, a.imageUrl) { onNavigate(TVRoute.AlbumDetail(a)) }
                        }
                    }
                }
            }
            val artists = result.artists.orEmpty()
            if (artists.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
                    ) {
                        items(artists) { ar ->
                            TVPosterCard(ar.name, null, ar.imageUrl, size = TVDesign.ArtistCardSize, circular = true) {
                                onNavigate(TVRoute.ArtistDetail(ar))
                            }
                        }
                    }
                }
            }
            val playlists = result.playlists.orEmpty()
            if (playlists.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
                    ) {
                        items(playlists) { pl ->
                            TVPosterCard(pl.name, pl.owner, pl.imageUrl) { onNavigate(TVRoute.PlaylistDetail(pl)) }
                        }
                    }
                }
            }
            val shows = result.shows.orEmpty()
            if (shows.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(TVDesign.ShelfItemSpacing)
                    ) {
                        items(shows) { sh ->
                            TVPosterCard(sh.name, sh.publisher, sh.imageUrl) { onNavigate(TVRoute.ShowDetail(sh)) }
                        }
                    }
                }
            }
            if (query.isNotBlank() && result.count == 0) {
                item {
                    Text(
                        I18n.t("Nothing found"),
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset, vertical = 20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchKeyChip(label: String, accent: Color, wide: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by androidx.compose.animation.core.animateFloatAsState(if (focused) 1.08f else 1f, label = "keyScale")
    Box(
        modifier = Modifier
            .width(if (wide) 46.dp else 34.dp)
            .height(34.dp)
            .scale(scale)
            .clip(RoundedCornerShape(9.dp))
            .background(if (focused) Color.White else TVDesign.GlassCardFill)
            .border(
                width = 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(9.dp)
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (focused) Color.Black else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
