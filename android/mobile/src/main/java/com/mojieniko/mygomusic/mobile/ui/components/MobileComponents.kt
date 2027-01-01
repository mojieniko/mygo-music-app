package com.mojieniko.mygomusic.mobile.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.mobile.ui.theme.MobileDesign
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.BrowseLink
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 手机端主导航 Tab（1:1 对齐 ios26-home.jpg 底部 4 枚 SF Symbols 风格图标）。
 */
enum class MobileTab(
    val labelKey: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", TVIcons.HouseFill, TVIcons.HouseOutline),
    LIBRARY("Library", TVIcons.LibraryStackFill, TVIcons.LibraryStackFill),
    SEARCH("Search", TVIcons.MagnifyingGlass, TVIcons.MagnifyingGlass),
    SETTINGS("Settings", TVIcons.GearshapeFill, TVIcons.GearshapeOutline)
}

/**
 * Apple iOS 原生尺寸精致胶囊开关（48×28dp，丝滑弹簧白圆钮）。
 */
@Composable
fun MobileCupertinoSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else if (colors.isDark) Color(0xFF39393D) else Color(0xFFE5E5EA),
        animationSpec = tween(180),
        label = "cupertinoTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "cupertinoThumb"
    )

    Box(
        modifier = modifier
            .size(width = 48.dp, height = 28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(2.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(24.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

/**
 * 对标 Apple `EqualizerBarsView`：3 根丝滑错相跳动圆角均衡器音柱。
 */
@Composable
fun MobileEqualizerBars(
    isPlaying: Boolean,
    color: Color,
    barCount: Int = 3,
    modifier: Modifier = Modifier
) {
    var timeSec by remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    timeSec += ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.1)
                }
                lastNs = ns
            }
        }
    }

    Row(
        modifier = modifier.height(14.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        repeat(barCount) { idx ->
            val hFrac = if (isPlaying) {
                (0.32f + 0.68f * ((sin(timeSec * (6.2 + idx * 0.7) + idx * 1.45).toFloat() + 1f) * 0.5f))
            } else {
                when (idx % 3) {
                    0 -> 0.42f
                    1 -> 0.72f
                    else -> 0.50f
                }
            }
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .fillMaxHeight(hFrac.coerceIn(0.28f, 1f))
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * iOS 风格三栏 Inline 居中导航顶栏（标题绝对水平居中，不受左右槽位宽度影响）。
 */
@Composable
fun MobileInlineTopBar(
    title: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = LocalMobileColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(50.dp)
            .padding(horizontal = 16.dp)
    ) {
        if (leading != null) {
            Box(modifier = Modifier.align(Alignment.CenterStart)) {
                leading()
            }
        }
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 180.dp)
        )
        if (trailing != null) {
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                trailing()
            }
        }
    }
}

/**
 * 统一封面图片组件：走 `:core` ArtworkLoader 高清升级 + 空图/加载中/失败语义占位图标。
 */
@Composable
fun MobileArtworkImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    sizeHintPx: Int = 512,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    placeholderIcon: ImageVector = TVIcons.MusicNote,
    placeholderContent: (@Composable BoxScope.() -> Unit)? = null
) {
    val colors = LocalMobileColors.current
    val context = LocalContext.current
    val imageLoader = remember(context) { ArtworkLoader.get(context) }
    var loadSucceeded by remember(url) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.placeholderFill),
        contentAlignment = Alignment.Center
    ) {
        if (url.isNullOrBlank() || !loadSucceeded) {
            if (placeholderContent != null) {
                placeholderContent()
            } else {
                Icon(
                    imageVector = placeholderIcon,
                    contentDescription = null,
                    tint = colors.textSecondary.copy(alpha = 0.50f),
                    modifier = Modifier.fillMaxSize(0.36f)
                )
            }
        }
        if (!url.isNullOrBlank()) {
            val request = remember(url, sizeHintPx) {
                ImageRequest.Builder(context)
                    .data(url)
                    .size(sizeHintPx.coerceIn(160, 1080))
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = contentDescription,
                contentScale = contentScale,
                alignment = alignment,
                onState = { state ->
                    loadSucceeded = state is AsyncImagePainter.State.Success
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * 柔光氛围底图（仅用于播放页兜底或加载态，首页/库/搜索/设置一律使用纯净 OLED 画布）。
 */
@Composable
fun MobileAmbientBackdrop(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(600),
        label = "ambientAccent"
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .background(
                Brush.verticalGradient(
                    0f to animatedAccent.copy(alpha = 0.34f),
                    0.55f to animatedAccent.copy(alpha = 0.14f),
                    1f to colors.background
                )
            )
    )
}

/**
 * 音源切换胶囊按钮（对标 Apple `SourceSwitcherMenu` & `ios26-home.jpg` 左上角）：
 * 液态玻璃渐变外框 + 红点 + 强调色音源名（合理可读宽度）+ 向下箭头 + 账号登录/退出快捷菜单。
 */
@Composable
fun MobileSourceSwitcherPill(
    activeSourceName: String,
    sources: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    accountName: String? = null,
    canSignIn: Boolean = false,
    onSignIn: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(if (colors.isDark) Color(0xFF1A1A1D).copy(alpha = 0.92f) else colors.pillUnselected)
                .border(0.8.dp, if (colors.isDark) colors.glassHighlight else colors.glassBorder, CircleShape)
                .clickable { expanded = true }
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
            )
            Text(
                text = activeSourceName,
                color = colors.accent,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 108.dp)
            )
            Icon(
                imageVector = TVIcons.ChevronDown,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(10.5.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.elevatedSurface
        ) {
            sources.forEach { (id, name) ->
                val isCurrent = name == activeSourceName
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = name,
                                color = if (isCurrent) colors.accent else colors.textPrimary,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(end = 12.dp)
                            )
                            if (isCurrent) {
                                Icon(
                                    imageVector = TVIcons.Checkmark,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(id)
                    }
                )
            }
            if (canSignIn && (onSignIn != null || onSignOut != null)) {
                HorizontalDivider(color = colors.divider, modifier = Modifier.padding(vertical = 4.dp))
                if (!accountName.isNullOrBlank()) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "${I18n.t("Signed in")}: $accountName",
                                color = colors.textSecondary,
                                fontSize = 12.5.sp
                            )
                        },
                        enabled = false,
                        onClick = {}
                    )
                    if (onSignOut != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = I18n.t("Sign Out"),
                                    color = colors.danger,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            onClick = {
                                expanded = false
                                onSignOut()
                            }
                        )
                    }
                } else if (onSignIn != null) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = I18n.t("Sign In"),
                                color = colors.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        onClick = {
                            expanded = false
                            onSignIn()
                        }
                    )
                }
            }
        }
    }
}

/**
 * 通用歌曲列表行（1:1 对齐 Apple `TrackRowView`）：
 * - 44dp / 8dp 圆角封面 + 当前曲暗幕动态均衡器音柱；
 * - 歌名旁 `VIP / 无版权` 徽标与 `45%` 置灰、副标旁已离线下载标；
 * - 右侧并排展示：等宽时长 + 爱心 + `•••`；
 * - Apple 缩进 `0.5dp` 分割线；
 * - 支持右滑「下一首播放」与左滑「离线下载 / 收藏」（严格水平方向锁）。
 */
@Composable
fun MobileTrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    onClick: () -> Unit,
    onToggleLike: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    leadingIndex: Int? = null,
    showArtwork: Boolean = true,
    isDownloaded: Boolean = false,
    showDivider: Boolean = true,
    onSwipePlayNext: (() -> Unit)? = null,
    onSwipeSecondary: (() -> Unit)? = null,
    swipeSecondaryLabel: String = I18n.t("Download"),
    swipeSecondaryIcon: ImageVector = TVIcons.ArrowDownCircleFill,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val triggerPx = with(density) { 72.dp.toPx() }
    val maxPullPx = with(density) { 104.dp.toPx() }
    val swipeEnabled = track.unavailable != true && (onSwipePlayNext != null || onSwipeSecondary != null)
    val rowAlpha = if (track.unavailable == true) 0.45f else 1f

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
        ) {
            // 滑动动作背景提示层
            if (swipeEnabled && abs(offsetX.value) > 4f) {
                Row(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (offsetX.value > 0f && onSwipePlayNext != null) {
                        val ready = offsetX.value >= triggerPx
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accent.copy(alpha = if (ready) 1f else 0.78f))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(TVIcons.TextInsert, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text(I18n.t("Next"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (offsetX.value < 0f && onSwipeSecondary != null) {
                        val ready = -offsetX.value >= triggerPx
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0A84FF).copy(alpha = if (ready) 0.96f else 0.74f))
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(swipeSecondaryLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Icon(swipeSecondaryIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCurrent) colors.currentTrackFill else colors.background.copy(alpha = 0.001f))
                    .alpha(rowAlpha)
                    .then(
                        if (swipeEnabled) {
                            Modifier.pointerInput(track.compositeKey, onSwipePlayNext, onSwipeSecondary) {
                                detectHorizontalDragGestures(
                                    onHorizontalDrag = { change, dragAmount ->
                                        val next = offsetX.value + dragAmount
                                        if ((next > 0f && onSwipePlayNext != null) || (next < 0f && onSwipeSecondary != null)) {
                                            change.consume()
                                            scope.launch {
                                                offsetX.snapTo(next.coerceIn(-maxPullPx, maxPullPx))
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        val cur = offsetX.value
                                        scope.launch {
                                            when {
                                                cur >= triggerPx && onSwipePlayNext != null -> onSwipePlayNext()
                                                cur <= -triggerPx && onSwipeSecondary != null -> onSwipeSecondary()
                                            }
                                            offsetX.animateTo(0f, spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium))
                                        }
                                    },
                                    onDragCancel = {
                                        scope.launch { offsetX.animateTo(0f, spring(dampingRatio = 0.82f)) }
                                    }
                                )
                            }
                        } else Modifier
                    )
                    .clickable(onClick = onClick)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingIndex != null) {
                    Text(
                        text = leadingIndex.toString(),
                        style = MobileDesign.TabularTextStyle,
                        color = if (isCurrent) colors.accent else colors.textTertiary,
                        fontSize = 13.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.width(24.dp)
                    )
                }
                if (showArtwork) {
                    Box(modifier = Modifier.size(44.dp)) {
                        MobileArtworkImage(
                            url = track.album.imageUrl,
                            contentDescription = track.name,
                            shape = RoundedCornerShape(8.dp),
                            sizeHintPx = 160,
                            modifier = Modifier
                                .fillMaxSize()
                                .border(0.5.dp, colors.artworkBorder, RoundedCornerShape(8.dp))
                        )
                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center
                            ) {
                                MobileEqualizerBars(isPlaying = isPlaying, color = Color.White)
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = track.name,
                            color = if (isCurrent) colors.accent else colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (track.unavailable == true) {
                            Text(
                                text = I18n.t("VIP / No Rights"),
                                color = colors.textSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.pillUnselected)
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isDownloaded) {
                            Icon(
                                imageVector = TVIcons.ArrowDownCircleFill,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(
                            text = listOfNotNull(
                                track.artistNames.takeIf { it.isNotBlank() },
                                track.album.name.takeIf { it.isNotBlank() }
                            ).joinToString(" · "),
                            color = colors.textSecondary,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (track.durationSeconds > 0) {
                    Text(
                        text = formatDuration(track.durationSeconds),
                        style = MobileDesign.TabularTextStyle,
                        color = colors.textTertiary,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(start = 6.dp, end = if (onToggleLike != null || onMoreClick != null) 2.dp else 0.dp)
                    )
                }
                if (onToggleLike != null) {
                    IconButton(
                        onClick = onToggleLike,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isLiked) TVIcons.HeartFill else TVIcons.Heart,
                            contentDescription = null,
                            tint = if (isLiked) colors.accent else colors.textTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (onMoreClick != null) {
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = TVIcons.Ellipsis,
                            contentDescription = null,
                            tint = colors.textTertiary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
        if (showDivider) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (showArtwork) 68.dp else 16.dp, end = 12.dp)
                    .height(0.5.dp)
                    .background(colors.divider)
            )
        }
    }
}

/**
 * 方形海报卡片（对齐 ios26-home.jpg 专辑行：圆角 12dp + 极细 artworkBorder + 圆形歌手居中对齐）。
 */
@Composable
fun MobilePosterCard(
    title: String,
    subtitle: String?,
    artworkUrl: String?,
    width: Dp = 152.dp,
    circular: Boolean = false,
    placeholderIcon: ImageVector = if (circular) TVIcons.PersonFill else TVIcons.MusicNote,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    val shape = if (circular) CircleShape else RoundedCornerShape(12.dp)
    val align = if (circular) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (circular) TextAlign.Center else TextAlign.Start
    Column(
        modifier = modifier
            .width(width)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = align
    ) {
        MobileArtworkImage(
            url = artworkUrl,
            contentDescription = title,
            shape = shape,
            sizeHintPx = 480,
            placeholderIcon = placeholderIcon,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .border(0.5.dp, colors.artworkBorder, shape)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth()
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private val mobileThemePalettes: List<Pair<Color, Color>> = listOf(
    Color(0xFFFF3B5C) to Color(0xFFA6143A), // 0: 榜单/红心绯红
    Color(0xFFFF6A3D) to Color(0xFFC22D32), // 1: 日推/新歌暖橙
    Color(0xFF4A6CF7) to Color(0xFF1F2B7A), // 2: 播客/轻音乐深蓝
    Color(0xFFF5A623) to Color(0xFFB35A0A), // 3: VIP/有声书琥珀金
    Color(0xFFFF2D55) to Color(0xFF5E2B97), // 4: 电台 FM 紫红
    Color(0xFFFF5E3A) to Color(0xFF8C1D40), // 5: 摇滚/运动炽红
    Color(0xFF1C92D2) to Color(0xFF0E4A7B), // 6: 云盘/欧美冰蓝
    Color(0xFF9B51E0) to Color(0xFF3E1E68), // 7: 粤语/黑胶幻紫
    Color(0xFF11998E) to Color(0xFF0C524E), // 8: 民谣/歌手青碧
    Color(0xFF2F80ED) to Color(0xFF1B3A70), // 9: 歌单/国风靛蓝
    Color(0xFFEC4899) to Color(0xFF6D28D9), // 10: 二次元/ACG 粉紫
    Color(0xFF10B981) to Color(0xFF065F46)  // 11: 派对/驾车翡翠
)

/**
 * Apple Music Radio 风格电台卡片（渐变底 + 3 圈同心电波 + 左上 • FM + 居中 RadioWaves + 右下播放圆钮）。
 */
@Composable
fun MobileStationCard(
    title: String,
    subtitle: String?,
    artworkUrl: String?,
    width: Dp = 152.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    val shape = RoundedCornerShape(14.dp)
    val palette = remember(title) {
        val idx = TVIcons.stablePaletteIndex(title, 8)
        when (idx) {
            0 -> Color(0xFFFF3B5C) to Color(0xFF6A1B4D)
            1 -> Color(0xFF3B82F6) to Color(0xFF1E1B4B)
            2 -> Color(0xFF8B5CF6) to Color(0xFF312E81)
            3 -> Color(0xFFF97316) to Color(0xFF9A3412)
            4 -> Color(0xFF14B8A6) to Color(0xFF115E59)
            5 -> Color(0xFFEC4899) to Color(0xFF701A75)
            6 -> Color(0xFF0EA5E9) to Color(0xFF1D4ED8)
            else -> Color(0xFFEF4444) to Color(0xFF7F1D1D)
        }
    }

    Column(
        modifier = modifier
            .width(width)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .border(0.5.dp, colors.artworkBorder, shape)
        ) {
            MobileArtworkImage(
                url = artworkUrl,
                contentDescription = title,
                shape = shape,
                sizeHintPx = 480,
                placeholderContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(listOf(palette.first, palette.second)))
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width * 0.5f, size.height * 0.5f)
                            val minD = size.minDimension
                            listOf(0.28f, 0.42f, 0.56f).forEachIndexed { idx, frac ->
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.22f - idx * 0.05f),
                                    radius = minD * frac,
                                    center = center,
                                    style = Stroke(width = 1.6f)
                                )
                            }
                        }
                        Icon(
                            imageVector = TVIcons.RadioWaves,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.94f),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxSize(0.38f)
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.28f))
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                            Text(
                                text = "FM",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            // 右下角绯红圆形播放按钮
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .size(32.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = 0.95f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = TVIcons.PlayFill,
                    contentDescription = I18n.t("Play"),
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle?.takeIf { it.isNotBlank() } ?: I18n.t("Radio"),
            color = colors.textSecondary,
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 公共语义渐变导航链接卡片（供首页与 Browse 详情页共用，11 套高辨识度渐变色盘）。
 */
@Composable
fun MobileBrowseLinkCard(
    link: BrowseLink,
    navigationIcon: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    val spec = remember(link.title, link.subtitle, navigationIcon) {
        TVIcons.resolveThemeArtwork(link.title, link.subtitle, navigationIcon)
    }
    val palette = mobileThemePalettes[spec.paletteIndex % mobileThemePalettes.size]
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.elevatedSurface)
            .border(0.6.dp, colors.glassBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MobileArtworkImage(
            url = link.imageUrl,
            contentDescription = link.title,
            shape = RoundedCornerShape(10.dp),
            sizeHintPx = 160,
            placeholderContent = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(palette.first, palette.second))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            },
            modifier = Modifier.size(46.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = link.title,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!link.subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = link.subtitle.orEmpty(),
                    color = colors.textSecondary,
                    fontSize = 12.5.sp,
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
}

/**
 * Apple Music 播放页进度条下方正中音质徽章（1:1 复刻 Apple 官方 42 段 `apple.music.lossless`，至少 28dp 触控热区）。
 */
@Composable
fun MobileNowPlayingAudioBadge(
    signalPath: AudioSignalPathInfo?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = remember(signalPath) { formatMobileAudioBadge(signalPath) }
    val fg = Color.White.copy(alpha = 0.80f)
    Box(
        modifier = modifier
            .heightIn(min = 28.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(Color.White.copy(alpha = 0.13f))
                .padding(horizontal = 8.5.dp, vertical = 2.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (signalPath?.isLossless == true) TVIcons.LosslessWaves else TVIcons.Waveform,
                contentDescription = null,
                tint = fg,
                modifier = if (signalPath?.isLossless == true) {
                    Modifier.size(width = 16.5.dp, height = 9.dp)
                } else {
                    Modifier.size(11.dp)
                }
            )
            Text(
                text = label,
                color = fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/**
 * 悬浮液态玻璃迷你播放条（1:1 复刻 ios26-home.jpg & MiniPlayerBarView）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MobileMiniPlayerBar(
    track: Track,
    prevTrack: Track?,
    nextTrack: Track?,
    isPlaying: Boolean,
    isLoading: Boolean,
    onOpenNowPlaying: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pagerOffsetX = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .shadow(
                elevation = if (colors.isDark) 18.dp else 10.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.25f)
            )
            .clip(CircleShape)
            .background(colors.glassStrongSurface)
            .border(0.75.dp, colors.glassBorder, CircleShape)
            .pointerInput(onOpenNowPlaying) {
                var dragSumY = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragSumY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragSumY += dragAmount
                    },
                    onDragEnd = {
                        if (dragSumY < -with(density) { 36.dp.toPx() }) {
                            onOpenNowPlaying()
                        }
                    }
                )
            }
            .clickable(onClick = onOpenNowPlaying)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        if (abs(pagerOffsetX.value) > 0.5f) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0.0f to Color.Black,
                                    0.92f to Color.Black,
                                    1.0f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
            ) {
                val slotW = with(density) { maxWidth.toPx().coerceAtLeast(120f) }
                val offsetX = pagerOffsetX.value
                val ratio = (abs(offsetX) / slotW).coerceIn(0f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(track.compositeKey, prevTrack?.compositeKey, nextTrack?.compositeKey) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    val candidate = pagerOffsetX.value + dragAmount
                                    val resisted = when {
                                        candidate > 0f && prevTrack == null -> candidate * 0.22f
                                        candidate < 0f && nextTrack == null -> candidate * 0.22f
                                        else -> candidate
                                    }
                                    scope.launch {
                                        pagerOffsetX.snapTo(resisted.coerceIn(-slotW, slotW))
                                    }
                                },
                                onDragEnd = {
                                    val cur = pagerOffsetX.value
                                    val threshold = slotW * 0.28f
                                    scope.launch {
                                        when {
                                            cur < -threshold && nextTrack != null -> {
                                                onNext()
                                                pagerOffsetX.snapTo(0f)
                                            }
                                            cur > threshold && prevTrack != null -> {
                                                onPrevious()
                                                pagerOffsetX.snapTo(0f)
                                            }
                                            else -> pagerOffsetX.animateTo(
                                                0f,
                                                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        pagerOffsetX.animateTo(0f, spring(dampingRatio = 0.85f))
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (prevTrack != null && offsetX > 0.5f) {
                        val incoming = (offsetX / slotW).coerceIn(0f, 1f)
                        MiniPlayerTrackSlot(
                            track = prevTrack,
                            isCurrent = false,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = offsetX - slotW
                                    val s = 0.95f + 0.05f * incoming
                                    scaleX = s
                                    scaleY = s
                                    alpha = 0.45f + 0.55f * incoming
                                }
                        )
                    }
                    MiniPlayerTrackSlot(
                        track = track,
                        isCurrent = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = offsetX
                                val s = 1f - ratio * 0.05f
                                scaleX = s
                                scaleY = s
                                alpha = 1f - ratio * 0.55f
                            }
                    )
                    if (nextTrack != null && offsetX < -0.5f) {
                        val incoming = (-offsetX / slotW).coerceIn(0f, 1f)
                        MiniPlayerTrackSlot(
                            track = nextTrack,
                            isCurrent = false,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationX = offsetX + slotW
                                    val s = 0.95f + 0.05f * incoming
                                    scaleX = s
                                    scaleY = s
                                    alpha = 0.45f + 0.55f * incoming
                                }
                        )
                    }
                }
            }

            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.size(38.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = colors.textPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) TVIcons.PauseFill else TVIcons.PlayFill,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = TVIcons.ForwardFill,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniPlayerTrackSlot(
    track: Track,
    isCurrent: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MobileArtworkImage(
            url = track.album.imageUrl,
            contentDescription = track.name,
            shape = RoundedCornerShape(8.dp),
            sizeHintPx = 160,
            modifier = Modifier
                .size(38.dp)
                .border(0.5.dp, colors.artworkBorder, RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.name,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (isCurrent) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = track.artistNames.ifBlank { track.album.name },
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 悬浮 4-Tab 底部胶囊导航栏（还原 `ios26_v2` 简洁深黑半透明胶囊 + 干净选中气泡）。
 */
@Composable
fun MobileFloatingTabBar(
    selectedTab: MobileTab,
    onSelect: (MobileTab) -> Unit,
    settingsBadgeCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val colors = LocalMobileColors.current
    val selectedPillBg = if (colors.isDark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.065f)
    val unselectedTint = if (colors.isDark) Color.White.copy(alpha = 0.90f) else Color.Black.copy(alpha = 0.72f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp)
            .shadow(
                elevation = if (colors.isDark) 20.dp else 12.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.22f)
            )
            .clip(CircleShape)
            .background(colors.glassStrongSurface)
            .border(0.75.dp, if (colors.isDark) colors.glassHighlight else colors.glassBorder, CircleShape)
            .padding(horizontal = 5.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MobileTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            val interactionSource = remember { MutableInteractionSource() }
            val tint = if (selected) colors.accent else unselectedTint
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (selected) selectedPillBg else Color.Transparent)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelect(tab) }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = I18n.t(tab.labelKey),
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                    if (tab == MobileTab.SETTINGS && settingsBadgeCount > 0) {
                        Box(
                            modifier = Modifier
                                .offset(x = 3.dp, y = (-2).dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = I18n.t(tab.labelKey),
                    color = tint,
                    fontSize = 10.5.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

fun formatDuration(seconds: Double): String {
    if (!seconds.isFinite() || seconds <= 0) return "0:00"
    val total = seconds.toInt()
    val m = total / 60
    val s = total % 60
    return "$m:%02d".format(s)
}

fun formatMobileAudioBadge(info: AudioSignalPathInfo?): String {
    if (info == null) return I18n.t("Streaming")
    val codec = info.codecFormat.uppercase()
        .replace("AUDIO/", "")
        .takeIf { it.isNotBlank() && it != "UNKNOWN" && it != "AUDIO" }
    return when {
        info.isHiResLossless -> I18n.t("Hi-Res Lossless")
        info.isLossless -> codec ?: I18n.t("Lossless")
        codec != null -> codec
        else -> info.qualityTier.ifBlank { I18n.t("Standard") }
    }
}

/**
 * Apple Music 风格纤细圆角胶囊滑条（rememberUpdatedState 防止切歌后闭包陈旧 + 拖动提亮）。
 */
@Composable
fun MobileCapsuleSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    val barHeight by animateDpAsState(
        targetValue = if (isDragging) 10.dp else 6.dp,
        animationSpec = tween(140),
        label = "capsuleSliderHeight"
    )
    val clamped = value.coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                    currentOnValueChange(frac)
                    currentOnValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        currentOnValueChange((offset.x / widthPx).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        currentOnValueChange((change.position.x / widthPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = {
                        isDragging = false
                        currentOnValueChangeFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        currentOnValueChangeFinished()
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val fillW = if (clamped <= 0.001f) 0.dp else maxOf(barHeight, maxWidth * clamped)
        val effectiveActive = activeColor.copy(alpha = if (isDragging) 0.96f else (activeColor.alpha * 0.85f).coerceAtLeast(0.62f))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(CircleShape)
                .background(trackColor)
        ) {
            if (fillW > 0.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(fillW)
                        .clip(CircleShape)
                        .background(effectiveActive)
                )
            }
        }
    }
}
