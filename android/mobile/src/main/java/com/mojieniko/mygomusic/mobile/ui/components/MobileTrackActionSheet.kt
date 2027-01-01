package com.mojieniko.mygomusic.mobile.ui.components

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.tv.core.local.LocalMusicSource
import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.Artist
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.launch

/**
 * 歌曲更多操作 BottomSheet：下一首播放、加入队列、喜欢、离线下载/移除、前往歌手/专辑。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileTrackActionSheet(
    track: Track,
    appState: AppState,
    onOpenArtist: (Artist) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalMobileColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState()
    val likedMap by appState.likedMap.collectAsState()
    val downloadedKeys by appState.downloadedTrackKeys.collectAsState()
    val downloadingKeys by appState.downloadingTrackKeys.collectAsState()
    var showArtistPicker by remember { mutableStateOf(false) }

    val isLiked = likedMap[track.compositeKey] == true
    val isDownloaded = track.compositeKey in downloadedKeys
    val isDownloading = track.compositeKey in downloadingKeys
    val navArtists = track.resolvedArtistsForNavigation
    val primaryArtist = navArtists.firstOrNull()
    val canLike = track.unavailable != true && appState.sourceForId(track.source)?.can("like") != false

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.elevatedSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MobileArtworkImage(
                    url = track.album.imageUrl,
                    contentDescription = track.name,
                    shape = RoundedCornerShape(10.dp),
                    sizeHintPx = 180,
                    modifier = Modifier.size(50.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.name,
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artistNames.ifBlank { track.album.name },
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(colors.divider)
            )
            Spacer(Modifier.height(6.dp))

            TrackActionRow(
                icon = TVIcons.TextInsert,
                label = I18n.t("Play Next"),
                onClick = {
                    appState.player.playNext(track)
                    appState.showToast(I18n.t("Added to Play Next"))
                    onDismiss()
                }
            )
            TrackActionRow(
                icon = TVIcons.TextAppend,
                label = I18n.t("Add to Queue"),
                onClick = {
                    appState.player.enqueue(track)
                    appState.showToast(I18n.t("Added to Queue"))
                    onDismiss()
                }
            )
            if (canLike) {
                TrackActionRow(
                    icon = if (isLiked) TVIcons.HeartFill else TVIcons.Heart,
                    label = if (isLiked) I18n.t("Remove from Liked") else I18n.t("Like"),
                    accent = isLiked,
                    onClick = {
                        scope.launch { appState.toggleLike(track) }
                        onDismiss()
                    }
                )
            }
            if (track.source != LocalMusicSource.SOURCE_ID && track.unavailable != true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isDownloading) {
                            if (isDownloaded) {
                                appState.removeOfflineDownload(track.compositeKey)
                            } else {
                                scope.launch { appState.downloadTrackForOffline(track) }
                            }
                            onDismiss()
                        }
                        .padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (isDownloaded) TVIcons.Trash else TVIcons.ArrowDownCircle,
                            contentDescription = null,
                            tint = if (isDownloaded) colors.danger else colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = when {
                            isDownloading -> I18n.t("Downloading...")
                            isDownloaded -> I18n.t("Remove Offline Download")
                            else -> I18n.t("Download for Offline")
                        },
                        color = if (isDownloaded) colors.danger else colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            if (navArtists.size > 1) {
                TrackActionRow(
                    icon = TVIcons.PersonFill,
                    label = I18n.t("Go to Artist"),
                    onClick = { showArtistPicker = !showArtistPicker }
                )
                if (showArtistPicker) {
                    Column(modifier = Modifier.padding(start = 34.dp)) {
                        navArtists.forEach { artist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onOpenArtist(artist)
                                    }
                                    .padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = artist.name,
                                    color = colors.accent,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            } else if (primaryArtist != null) {
                TrackActionRow(
                    icon = TVIcons.PersonFill,
                    label = "${I18n.t("Go to Artist")}: ${primaryArtist.name}",
                    onClick = {
                        onDismiss()
                        onOpenArtist(primaryArtist)
                    }
                )
            }
            if (track.album.id.isNotBlank() && track.album.name.isNotBlank()) {
                TrackActionRow(
                    icon = TVIcons.OpticalDisc,
                    label = "${I18n.t("Go to Album")}: ${track.album.name}",
                    onClick = {
                        onDismiss()
                        onOpenAlbum(track.album)
                    }
                )
            }
            TrackActionRow(
                icon = TVIcons.SquareAndArrowUp,
                label = I18n.t("Share"),
                onClick = {
                    val text = buildString {
                        append(track.name)
                        if (track.artistNames.isNotBlank()) append(" - ${track.artistNames}")
                        if (track.album.name.isNotBlank()) append(" (${track.album.name})")
                    }
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, I18n.t("Share")))
                    }
                    onDismiss()
                }
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun TrackActionRow(
    icon: ImageVector,
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalMobileColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (accent) colors.accent else colors.textPrimary,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = if (accent) colors.accent else colors.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
