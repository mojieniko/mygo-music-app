package com.mojieniko.mygomusic.tv.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.activity.compose.BackHandler
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mojieniko.mygomusic.tv.core.model.Artist
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropFogMath
import com.mojieniko.mygomusic.tv.core.lyrics.BackdropRGBColor
import com.mojieniko.mygomusic.tv.core.model.AccentColorPreset
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.StreamInfo
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.ui.theme.LocalReducedEffects
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * 订阅封面主色与 40×40 模糊底图：缓存未命中时自动后台拉取解码，完成后毫秒级驱动 UI 刷新。
 */
@Composable
fun rememberArtworkBackdropData(artworkUrl: String?): Pair<BackdropRGBColor?, Bitmap?> {
    val context = LocalContext.current
    val version by ArtworkLoader.rgbVersion.collectAsState()
    LaunchedEffect(artworkUrl) {
        if (!artworkUrl.isNullOrBlank()) {
            ArtworkLoader.ensureBackdrop(context, artworkUrl)
        }
    }
    return remember(artworkUrl, version) {
        ArtworkLoader.cachedRGB(artworkUrl) to ArtworkLoader.cachedBlurredBackdrop(artworkUrl)
    }
}

/**
 * 通用上下边缘柔和渐隐遮罩（兼容 Android 7.1.2 与 Android 9）；`enabled = false` 时跳过离屏合成。
 */
fun Modifier.fadingVerticalEdges(
    topFraction: Float = 0.08f,
    bottomFraction: Float = 0.14f,
    enabled: Boolean = true
): Modifier = if (!enabled) this else this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val topStop = topFraction.coerceIn(0f, 0.4f)
        val bottomStop = (1f - bottomFraction.coerceIn(0f, 0.4f)).coerceAtLeast(topStop + 0.01f)
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                topStop to Color.Black,
                bottomStop to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * 全屏深邃弥散封面流光底幕：
 * 使用硬件双线性插值放大的 40×40 BoxBlur 专辑底图 + HSV 双色径向极光，零 RenderScript / API 31 依赖。
 */
@Composable
fun TVAmbientBackdrop(
    artworkUrl: String?,
    accentPreset: AccentColorPreset,
    intensity: Float = 1f,
    modifier: Modifier = Modifier
) {
    val reducedEffects = LocalReducedEffects.current
    val baseAccent = TVDesign.accentColor(accentPreset)
    val (rgb, blurredBitmap) = rememberArtworkBackdropData(artworkUrl)
    val (targetPrimary, targetSecondary) = remember(rgb, baseAccent) {
        if (rgb != null) {
            val pair = BackdropFogMath.backdropColors(rgb)
            Color(pair.first.safeR.toFloat(), pair.first.safeG.toFloat(), pair.first.safeB.toFloat()) to
                Color(pair.second.safeR.toFloat(), pair.second.safeG.toFloat(), pair.second.safeB.toFloat())
        } else {
            baseAccent.copy(alpha = 0.60f) to Color(0xFF1A1D2E)
        }
    }
    val primary by animateColorAsState(targetPrimary, tween(700), label = "bgPrimary")
    val secondary by animateColorAsState(targetSecondary, tween(700), label = "bgSecondary")
    val blurredImage = remember(blurredBitmap, reducedEffects) {
        if (reducedEffects) null else blurredBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    Box(modifier = modifier.fillMaxSize().background(TVDesign.DeepBackground)) {
        if (blurredImage != null) {
            Image(
                bitmap = blurredImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.18f)
                    .alpha((0.28f * intensity).coerceIn(0f, 0.42f))
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = (0.62f * intensity).coerceIn(0f, 0.85f)),
                        primary.copy(alpha = (0.20f * intensity).coerceIn(0f, 0.40f)),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.22f, size.height * 0.18f),
                    radius = size.maxDimension * 0.58f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        secondary.copy(alpha = (0.50f * intensity).coerceIn(0f, 0.80f)),
                        secondary.copy(alpha = (0.14f * intensity).coerceIn(0f, 0.35f)),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.84f, size.height * 0.82f),
                    radius = size.maxDimension * 0.54f
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.52f))
                )
            )
        }
    }
}

@Composable
fun TVArtworkImage(
    urlString: String?,
    size: Dp,
    cornerRadius: Dp = TVDesign.CardCornerRadius,
    circular: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shape: Shape = if (circular) CircleShape else RoundedCornerShape(cornerRadius)
    val imageLoader = remember(context) { ArtworkLoader.get(context) }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(listOf(Color(0xFF2D2D34), Color(0xFF18181D)))
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (circular) TVIcons.PersonFill else TVIcons.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.26f),
            modifier = Modifier.size(size * 0.34f)
        )
        if (!urlString.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(urlString)
                    .size((size.value * 2).toInt().coerceIn(240, 1080))
                    .build(),
                imageLoader = imageLoader,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * 专用于顶栏/底栏/分段器液态玻璃容器内的无框胶囊标签（对齐 Apple tvOS `TVModeChipButton`）。
 */
@Composable
fun TVGlassPillTab(
    title: String,
    icon: ImageVector? = null,
    selected: Boolean = false,
    accent: Color,
    large: Boolean = false,
    useAccentWhenSelected: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.05f else 1f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "glassTabScale"
    )
    val bg by animateColorAsState(
        when {
            focused -> Color.White
            selected && useAccentWhenSelected -> accent
            selected -> Color.White.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        tween(180),
        label = "glassTabBg"
    )
    val fg by animateColorAsState(
        when {
            focused -> Color.Black
            selected -> Color.White
            else -> Color.White.copy(alpha = if (large) 0.88f else 0.78f)
        },
        tween(180),
        label = "glassTabFg"
    )

    Row(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (focused) 8.dp else 0.dp,
                shape = CircleShape,
                ambientColor = Color.Black,
                spotColor = Color.Black
            )
            .clip(CircleShape)
            .background(bg)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = if (large) 16.dp else 13.5.dp,
                vertical = if (large) 7.5.dp else 6.5.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 7.dp else 6.dp)
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(if (large) 16.5.dp else 14.5.dp)
            )
        }
        Text(
            text = title,
            color = fg,
            fontSize = if (large) 12.5.sp else 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * 精致可聚焦内联元数据跳转胶囊（对齐 Apple tvOS `TVMetadataLinkPill`）。
 */
@Composable
fun TVMetadataLinkPill(
    title: String,
    icon: ImageVector? = null,
    tint: Color = Color.White.copy(alpha = 0.82f),
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.05f else 1f,
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "metaScale"
    )
    val fg = if (focused) Color.Black else tint
    val bg = if (focused) Color.White else Color.White.copy(alpha = 0.08f)

    Row(
        modifier = modifier
            .scale(scale)
            .shadow(if (focused) 10.dp else 0.dp, CircleShape)
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (focused) 0.dp else 1.dp,
                color = if (focused) Color.Transparent else Color.White.copy(alpha = 0.12f),
                shape = CircleShape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = if (compact) 8.dp else 11.dp, vertical = if (compact) 3.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(if (compact) 10.dp else 12.dp))
        }
        Text(
            text = title,
            color = fg,
            fontSize = if (compact) 10.sp else 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Icon(
            TVIcons.ChevronRight,
            contentDescription = null,
            tint = fg.copy(alpha = if (focused) 0.82f else 0.50f),
            modifier = Modifier.size(if (compact) 10.dp else 11.dp)
        )
    }
}

@Composable
fun TVActionPillButton(
    title: String,
    icon: ImageVector? = null,
    prominent: Boolean = false,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "pillScale")
    val bg by animateColorAsState(
        when {
            focused -> Color.White
            prominent -> accent
            else -> Color.White.copy(alpha = 0.13f)
        },
        label = "pillBg"
    )
    val fg by animateColorAsState(if (focused) Color.Black else Color.White, label = "pillFg")

    Row(
        modifier = modifier
            .scale(scale)
            .shadow(if (focused) 10.dp else if (prominent) 4.dp else 0.dp, CircleShape)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (focused || prominent) Modifier
                else Modifier.border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.5.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(12.5.dp))
        }
        if (title.isNotEmpty()) {
            Text(
                text = title,
                color = fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun TVPosterCard(
    title: String,
    subtitle: String? = null,
    imageUrl: String?,
    size: Dp = TVDesign.AlbumCardSize,
    circular: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.07f else 1f,
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "cardScale"
    )
    val textOffsetY by animateDpAsState(if (focused) 6.dp else 0.dp, spring(dampingRatio = 0.82f), label = "cardTextY")
    val shape: Shape = if (circular) CircleShape else RoundedCornerShape(TVDesign.CardCornerRadius)

    Column(
        modifier = modifier
            .width(size)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = if (circular) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .scale(scale)
                .shadow(if (focused) 20.dp else 6.dp, shape)
                .then(
                    if (focused) {
                        Modifier.border(
                            width = 1.5.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.96f), Color.White.copy(alpha = 0.65f))
                            ),
                            shape = shape
                        )
                    } else {
                        Modifier.border(0.6.dp, Color.White.copy(alpha = 0.12f), shape)
                    }
                )
        ) {
            TVArtworkImage(imageUrl, size = size, circular = circular)
        }
        Spacer(Modifier.height(7.dp))
        Column(modifier = Modifier.offset(y = textOffsetY).fillMaxWidth()) {
            Text(
                text = title,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.88f),
                fontSize = 13.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = if (focused) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (circular) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = if (focused) 0.78f else 0.54f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (circular) TextAlign.Center else TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun TVGradientPosterCard(
    title: String,
    subtitle: String? = null,
    tag: String = "",
    icon: ImageVector = TVIcons.MusicNote,
    paletteIndex: Int? = null,
    size: Dp = TVDesign.AlbumCardSize,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.07f else 1f,
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "gradScale"
    )
    val textOffsetY by animateDpAsState(if (focused) 6.dp else 0.dp, spring(dampingRatio = 0.82f), label = "gradTextY")
    val (c1, c2) = remember(title, paletteIndex) {
        val idx = (paletteIndex ?: TVDesign.stablePaletteIndex(title)).mod(TVDesign.ThemePalettes.size)
        TVDesign.ThemePalettes[idx]
    }
    val shape = RoundedCornerShape(TVDesign.CardCornerRadius)
    val isRadio = tag == "FM"

    Column(
        modifier = modifier
            .width(size)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .scale(scale)
                .shadow(if (focused) 18.dp else 6.dp, shape)
                .clip(shape)
                .background(Brush.linearGradient(listOf(c1, c2)))
                .then(
                    if (focused) {
                        Modifier.border(
                            width = 1.5.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.96f), Color.White.copy(alpha = 0.65f))
                            ),
                            shape = shape
                        )
                    } else Modifier.border(1.dp, TVDesign.GlassTopHighlightBorder, shape)
                )
        ) {
            // 左上玻璃高光折射 + 电台同心电波装饰
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(this.size.width * 0.16f, this.size.height * 0.14f),
                        radius = this.size.minDimension * 0.8f
                    )
                )
                if (isRadio) {
                    val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
                    listOf(0.42f, 0.64f, 0.86f).forEach { r ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.14f),
                            radius = this.size.minDimension * r * 0.5f,
                            center = center,
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        0.36f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.36f)
                    )
                )
            }

            // 右下低饱和巨幅装饰水印图标
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.12f),
                modifier = Modifier
                    .size(size * 0.56f)
                    .align(Alignment.BottomEnd)
                    .offset(x = size * 0.16f, y = size * 0.16f)
            )

            Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    if (tag.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.20f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            if (isRadio) {
                                Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(Color.White))
                            }
                            Text(
                                text = tag,
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart)
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Column(modifier = Modifier.offset(y = textOffsetY)) {
            Text(
                text = title,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.88f),
                fontSize = 13.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = if (focused) 0.78f else 0.54f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 歌单海报卡：有封面显示真实封面，无封面自动升级为绯红心形/语义主题渐变海报。
 */
@Composable
fun TVPlaylistPosterCard(
    name: String,
    owner: String?,
    imageUrl: String?,
    size: Dp = TVDesign.AlbumCardSize,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    if (!imageUrl.isNullOrBlank()) {
        TVPosterCard(title = name, subtitle = owner, imageUrl = imageUrl, size = size, modifier = modifier, onClick = onClick)
    } else {
        val spec = remember(name, owner) { TVIcons.resolvePlaylistFallbackArtwork(name, owner) }
        TVGradientPosterCard(
            title = name,
            subtitle = owner,
            tag = spec.tag,
            icon = spec.icon,
            paletteIndex = spec.paletteIndex,
            size = size,
            modifier = modifier,
            onClick = onClick
        )
    }
}

/**
 * 轻量化三柱动态音律波形（低端减负模式下自动退化为静态图标）。
 */
@Composable
fun TVEqualizerBars(color: Color, modifier: Modifier = Modifier) {
    if (LocalReducedEffects.current) {
        Icon(TVIcons.Waveform, contentDescription = null, tint = color, modifier = modifier)
        return
    }
    val transition = rememberInfiniteTransition(label = "eqBars")
    val h1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val h2 by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val h3 by transition.animateFloat(
        initialValue = 0.38f,
        targetValue = 0.84f,
        animationSpec = infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3"
    )
    Canvas(modifier = modifier) {
        val barW = size.width * 0.22f
        val gap = (size.width - barW * 3f) / 2f
        val heights = floatArrayOf(h1, h2, h3)
        val r = barW / 2f
        for (i in 0..2) {
            val bh = (size.height * heights[i]).coerceAtLeast(barW)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barW + gap), size.height - bh),
                size = androidx.compose.ui.geometry.Size(barW, bh),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r)
            )
        }
    }
}

@Composable
fun TVStationPosterCard(
    title: String,
    subtitle: String? = null,
    imageUrl: String? = null,
    size: Dp = TVDesign.AlbumCardSize,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    if (!imageUrl.isNullOrBlank()) {
        TVPosterCard(title = title, subtitle = subtitle, imageUrl = imageUrl, size = size, modifier = modifier, onClick = onClick)
        return
    }
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.07f else 1f,
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "stationScale"
    )
    val textOffsetY by animateDpAsState(if (focused) 6.dp else 0.dp, spring(dampingRatio = 0.82f), label = "stationTextY")
    val (c1, c2) = remember(title) {
        TVDesign.ThemePalettes[TVDesign.stablePaletteIndex(title).mod(TVDesign.ThemePalettes.size)]
    }
    val shape = RoundedCornerShape(TVDesign.CardCornerRadius)

    Column(
        modifier = modifier
            .width(size)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .scale(scale)
                .shadow(if (focused) 20.dp else 6.dp, shape)
                .clip(shape)
                .background(Brush.linearGradient(listOf(c1, c2)))
                .then(
                    if (focused) {
                        Modifier.border(
                            width = 1.5.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.96f), Color.White.copy(alpha = 0.65f))
                            ),
                            shape = shape
                        )
                    } else Modifier.border(1.dp, TVDesign.GlassTopHighlightBorder, shape)
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
                listOf(0.42f, 0.64f, 0.86f).forEach { r ->
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f),
                        radius = this.size.minDimension * r * 0.5f,
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }
            }
            Icon(
                TVIcons.RadioWaves,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(size * 0.34f).align(Alignment.Center)
            )
            Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(Color.White))
                    Text("FM", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.38f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(TVIcons.PlayFill, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Column(modifier = Modifier.offset(y = textOffsetY)) {
            Text(
                text = title,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.88f),
                fontSize = 13.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = if (focused) 2 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = if (focused) 0.78f else 0.54f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TVTrackRow(
    track: Track,
    index: Int? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    showArtwork: Boolean = true,
    isLiked: Boolean = false,
    accent: Color,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.025f else 1f,
        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "rowScale"
    )
    val unavailable = track.unavailable == true
    val bg = when {
        focused -> Color.White
        isCurrent -> Color.White.copy(alpha = 0.11f)
        else -> Color.White.copy(alpha = 0.05f)
    }
    val titleColor = when {
        focused -> Color.Black
        isCurrent -> accent
        else -> Color.White
    }
    val subColor = if (focused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.56f)
    val shape = RoundedCornerShape(9.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .shadow(if (focused) 14.dp else 0.dp, shape)
            .alpha(if (unavailable && !focused) 0.48f else 1f)
            .clip(shape)
            .background(bg)
            .border(
                width = if (isCurrent && !focused) 0.8.dp else 0.dp,
                color = if (isCurrent && !focused) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .onPreviewKeyEvent { ev ->
                if (onLongClick != null && ev.type == KeyEventType.KeyDown && ev.key == Key.Menu) {
                    onLongClick()
                    true
                } else {
                    false
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (index != null) {
            Box(modifier = Modifier.width(21.dp), contentAlignment = Alignment.Center) {
                if (isCurrent && !showArtwork) {
                    if (isPlaying) {
                        TVEqualizerBars(
                            color = if (focused) Color.Black else accent,
                            modifier = Modifier.size(11.dp)
                        )
                    } else {
                        Icon(
                            TVIcons.PauseFill,
                            contentDescription = null,
                            tint = if (focused) Color.Black else accent,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                } else {
                    Text(
                        "${index + 1}",
                        color = if (focused) Color.Black.copy(alpha = 0.6f) else if (isCurrent) accent else Color.White.copy(alpha = 0.45f),
                        fontSize = 11.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
        if (showArtwork) {
            Box(contentAlignment = Alignment.Center) {
                TVArtworkImage(track.album.imageUrl, size = 37.dp, cornerRadius = 6.dp)
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .size(37.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isPlaying) {
                            TVEqualizerBars(color = accent, modifier = Modifier.size(13.dp))
                        } else {
                            Icon(
                                TVIcons.PauseFill,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
            Text(track.name, color = titleColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                track.artistNames.takeIf { it.isNotBlank() },
                track.album.name.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, color = subColor, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (unavailable) {
            Text(
                I18n.t("Unavailable"),
                color = subColor,
                fontSize = 9.5.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (focused) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.12f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        if (isLiked) {
            Icon(
                TVIcons.HeartFill,
                contentDescription = null,
                tint = if (focused) accent else accent.copy(alpha = 0.90f),
                modifier = Modifier.size(11.dp)
            )
        }
        if (track.duration > 0) {
            Text(
                TVDesign.formatDuration(track.durationSeconds),
                color = subColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = TVDesign.TabularTextStyle
            )
        }
    }
}

@Composable
fun TVSectionHeader(
    title: String,
    subtitle: String? = null,
    actionTitle: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TVDesign.HorizontalInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = Color.White, fontSize = 17.5.sp, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = Color.White.copy(alpha = 0.56f), fontSize = 11.5.sp)
            }
        }
        if (!actionTitle.isNullOrBlank() && onAction != null) {
            TVSectionSeeAllButton(title = actionTitle, onClick = onAction)
        }
    }
}

@Composable
fun TVSectionSeeAllButton(
    title: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.06f else 1f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "seeAllScale"
    )
    val fg = if (focused) Color.Black else Color.White.copy(alpha = 0.80f)
    Row(
        modifier = modifier
            .scale(scale)
            .shadow(if (focused) 8.dp else 0.dp, CircleShape)
            .clip(CircleShape)
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.09f))
            .then(
                if (focused) Modifier
                else Modifier.border(0.8.dp, Color.White.copy(alpha = 0.15f), CircleShape)
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = title,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
        Icon(
            imageVector = TVIcons.ChevronRight,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(10.dp)
        )
    }
}

/**
 * 解码插件传入的 `data:image/...;base64,...` 二维码图片字节（纯 JVM 可测）。
 */
@OptIn(ExperimentalEncodingApi::class)
fun decodeQRCodeDataUri(content: String): ByteArray? {
    val trimmed = content.trim()
    if (!trimmed.startsWith("data:image/", ignoreCase = true)) return null
    val comma = trimmed.indexOf(',')
    if (comma <= 0 || comma >= trimmed.lastIndex) return null
    val b64 = trimmed.substring(comma + 1).replace(Regex("\\s+"), "")
    if (b64.isEmpty()) return null
    return runCatching { Base64.Default.decode(b64) }.getOrNull()
        ?.takeIf { it.isNotEmpty() }
}

/**
 * 判断字符串是否为远程二维码图片直链（而非需 ZXing 编码的扫码 URL）。
 */
fun isDirectQRImageUrl(content: String): Boolean {
    val trimmed = content.trim()
    if (!trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true)
    ) return false
    val path = trimmed.substringBefore('#').substringBefore('?').lowercase()
    return path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
        path.endsWith(".webp") || path.endsWith(".gif")
}

@Composable
fun TVQRCodeView(content: String, size: Dp = 170.dp) {
    val context = LocalContext.current
    val isRemoteImg = remember(content) { isDirectQRImageUrl(content) }
    val decodedDataUri = remember(content) {
        if (isRemoteImg) null else decodeQRCodeDataUri(content)?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }
    val generatedBitmap = remember(content, isRemoteImg, decodedDataUri) {
        if (isRemoteImg || decodedDataUri != null) null else generateQrBitmap(content, 512)
    }

    Box(
        modifier = Modifier
            .size(size)
            .shadow(10.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            isRemoteImg -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(content.trim())
                        .size(512)
                        .build(),
                    imageLoader = remember(context) { ArtworkLoader.get(context) },
                    contentDescription = "QR Code",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            decodedDataUri != null -> {
                Image(
                    bitmap = decodedDataUri.asImageBitmap(),
                    contentDescription = "QR Code",
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize()
                )
            }
            generatedBitmap != null -> {
                Image(
                    bitmap = generatedBitmap.asImageBitmap(),
                    contentDescription = "QR Code",
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                CircularProgressIndicator(
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 2.5.dp
                )
            }
        }
    }
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? {
    val trimmed = content.trim()
    if (trimmed.isEmpty()) return null
    return try {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.Q,
            EncodeHintType.MARGIN to 1
        )
        val matrix = QRCodeWriter().encode(trimmed, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx) { i ->
            val x = i % sizePx
            val y = i / sizePx
            if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
    } catch (_: Exception) {
        null
    }
}

/**
 * Apple Music 官方无损三波浪矢量标。
 */
@Composable
fun TVLosslessGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bw = 38.553f
        val bh = 20.3166f
        fun px(x: Float) = (x / bw) * w
        fun py(y: Float) = (y / bh) * h

        val p = Path().apply {
            moveTo(px(17.4265f), py(20.3166f))
            cubicTo(px(18.7106f), py(20.3166f), px(19.6537f), py(19.6949f), px(20.3736f), py(18.9226f))
            lineTo(px(19.4400f), py(17.5569f))
            cubicTo(px(18.9825f), py(18.0158f), px(18.4782f), py(18.2647f), px(17.9373f), py(18.2647f))
            cubicTo(px(13.9187f), py(18.2647f), px(13.4054f), py(0f), px(6.4345f), py(0f))
            cubicTo(px(2.5454f), py(0f), px(0.6523f), py(5.5869f), px(0.0667f), py(11.3153f))
            cubicTo(px(0f), py(11.9590f), px(0.2751f), py(12.3033f), px(0.8247f), py(12.3033f))
            cubicTo(px(1.2376f), py(12.3033f), px(1.4989f), py(12.0639f), px(1.5550f), py(11.5762f))
            cubicTo(px(1.9151f), py(8.1912f), px(3.2274f), py(2.0782f), px(5.8014f), py(2.0782f))
            cubicTo(px(7.2308f), py(2.0782f), px(8.0552f), py(3.7081f), px(8.5462f), py(5.4584f))
            cubicTo(px(8.0665f), py(7.0166f), px(7.6613f), py(8.7360f), px(7.3797f), py(11.3153f))
            cubicTo(px(7.3174f), py(11.9590f), px(7.5838f), py(12.3033f), px(8.1377f), py(12.3033f))
            cubicTo(px(8.5619f), py(12.3033f), px(8.8232f), py(12.0639f), px(8.8706f), py(11.5762f))
            cubicTo(px(8.9790f), py(10.6656f), px(9.2170f), py(8.9324f), px(9.4831f), py(8.0118f))
            cubicTo(px(10.9590f), py(12.8857f), px(13.0785f), py(20.3166f), px(17.4265f), py(20.3166f))
            close()

            moveTo(px(24.8399f), py(20.3166f))
            cubicTo(px(25.9926f), py(20.3166f), px(26.9602f), py(19.7932f), px(27.6663f), py(19.0471f))
            lineTo(px(26.7027f), py(17.6970f))
            cubicTo(px(26.3371f), py(18.0158f), px(25.8804f), py(18.2647f), px(25.3570f), py(18.2647f))
            cubicTo(px(21.3716f), py(18.2647f), px(20.8274f), py(0f), px(13.8414f), py(0f))
            cubicTo(px(12.5047f), py(0f), px(11.5246f), py(0.6217f), px(10.8135f), py(1.3941f))
            lineTo(px(11.7603f), py(2.7773f))
            cubicTo(px(12.2284f), py(2.3271f), px(12.7221f), py(2.0782f), px(13.2630f), py(2.0782f))
            cubicTo(px(17.0405f), py(2.0782f), px(17.8761f), py(20.3166f), px(24.8399f), py(20.3166f))
            close()

            moveTo(px(32.1690f), py(20.3166f))
            cubicTo(px(36.0581f), py(20.3166f), px(37.9600f), py(14.7297f), px(38.5456f), py(9.0013f))
            cubicTo(px(38.6035f), py(8.3576f), px(38.3284f), py(8.0133f), px(37.7788f), py(8.0133f))
            cubicTo(px(37.3659f), py(8.0133f), px(37.1046f), py(8.2527f), px(37.0485f), py(8.7404f))
            cubicTo(px(36.6885f), py(12.1254f), px(35.3893f), py(18.2296f), px(32.8109f), py(18.2296f))
            cubicTo(px(31.3815f), py(18.2296f), px(30.5483f), py(16.6086f), px(30.0661f), py(14.8495f))
            cubicTo(px(30.5370f), py(13.3000f), px(30.9510f), py(11.5788f), px(31.2326f), py(9.0013f))
            cubicTo(px(31.2949f), py(8.3576f), px(31.0234f), py(8.0133f), px(30.4746f), py(8.0133f))
            cubicTo(px(30.0416f), py(8.0133f), px(29.7909f), py(8.2527f), px(29.7330f), py(8.7404f))
            cubicTo(px(29.6352f), py(9.6511f), px(29.3865f), py(11.3755f), px(29.1292f), py(12.3048f))
            cubicTo(px(27.6533f), py(7.4310f), px(25.5251f), py(0f), px(21.1771f), py(0f))
            cubicTo(px(19.8930f), py(0f), px(18.9498f), py(0.6217f), px(18.2387f), py(1.4028f))
            lineTo(px(19.1723f), py(2.7598f))
            cubicTo(px(19.6229f), py(2.3008f), px(20.1253f), py(2.0520f), px(20.6681f), py(2.0520f))
            cubicTo(px(24.6848f), py(2.0520f), px(25.2069f), py(20.3166f), px(32.1690f), py(20.3166f))
            close()
        }
        drawPath(p, color = color)
    }
}

/**
 * 格式化音质徽标文案：`compact = true` 时省略采样率/位深/码率数字（如 `无损 · FLAC`），
 * 便于嵌入窄分栏进度条左右时间正中；非 compact 模式补齐 kbps 码率展示。
 */
fun formatAudioBadgeLabel(
    signalPath: AudioSignalPathInfo,
    compact: Boolean,
    streamBitRateKbps: Int? = null
): String {
    val rawCodec = signalPath.codecFormat.trim().takeIf { it.isNotBlank() && !it.equals("Audio", ignoreCase = true) }
    val shortCodec = rawCodec?.substringBefore(' ')?.substringBefore('/')?.trim()?.takeIf { it.isNotEmpty() }
    val bitrateLabel = streamBitRateKbps?.takeIf { it > 0 }?.let { "$it kbps" }
    return when {
        signalPath.isHiResLossless -> {
            if (compact) I18n.t("Hi-Res Lossless")
            else signalPath.sampleSpecLabel.takeIf { it.isNotEmpty() }
                ?.let { "${I18n.t("Hi-Res Lossless")} · $it" }
                ?: listOfNotNull(I18n.t("Hi-Res Lossless"), bitrateLabel).joinToString(" · ")
        }
        signalPath.isLossless -> {
            if (compact) {
                if (shortCodec != null) "${I18n.t("Lossless")} · $shortCodec" else I18n.t("Lossless")
            } else {
                listOfNotNull(
                    I18n.t("Lossless"),
                    rawCodec,
                    signalPath.sampleSpecLabel.takeIf { it.isNotEmpty() } ?: bitrateLabel
                ).joinToString(" · ")
            }
        }
        else -> {
            if (compact) shortCodec ?: signalPath.qualityTier
            else listOfNotNull(rawCodec ?: signalPath.qualityTier, bitrateLabel).joinToString(" · ")
        }
    }
}

@Composable
fun TVAudioFormatBadge(
    signalPath: AudioSignalPathInfo,
    stream: StreamInfo?,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.07f else 1f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "badgeScale"
    )
    val tint = when {
        focused -> Color.Black
        signalPath.isHiResLossless -> TVDesign.LosslessGold
        signalPath.isLossless -> Color.White.copy(alpha = 0.94f)
        else -> Color.White.copy(alpha = 0.78f)
    }
    val bg = when {
        focused -> Color.White
        signalPath.isHiResLossless -> TVDesign.LosslessGold.copy(alpha = 0.18f)
        else -> Color.White.copy(alpha = if (signalPath.isLossless) 0.14f else 0.1f)
    }
    val borderAlpha = when {
        signalPath.isHiResLossless -> 0.45f
        signalPath.isLossless -> 0.28f
        else -> 0.18f
    }
    val normalizedKbps = stream?.bitRate?.let { raw -> if (raw > 10_000) raw / 1000 else raw }
    val label = remember(signalPath, normalizedKbps, compact) {
        formatAudioBadgeLabel(signalPath, compact, normalizedKbps)
    }

    Row(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = if (focused) 10.dp else 0.dp,
                shape = CircleShape,
                ambientColor = Color.White,
                spotColor = Color.White
            )
            .clip(CircleShape)
            .background(bg)
            .border(
                width = 1.dp,
                color = if (focused) Color.Transparent else tint.copy(alpha = borderAlpha),
                shape = CircleShape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 2.5.dp else 3.5.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp)
    ) {
        if (signalPath.isLossless) {
            TVLosslessGlyph(
                color = tint,
                modifier = Modifier.size(
                    width = if (compact) 13.dp else 15.dp,
                    height = if (compact) 7.5.dp else 8.5.dp
                )
            )
        } else {
            Icon(
                TVIcons.Waveform,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(if (compact) 10.dp else 11.dp)
            )
        }
        Text(
            label,
            color = tint,
            fontSize = if (compact) 9.5.sp else 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Apple TV 风格液态玻璃分段控制器。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun <T> TVSegmentedControl(
    options: List<T>,
    selected: T,
    accent: Color,
    embeddedInGlass: Boolean = false,
    iconFor: ((T) -> ImageVector)? = null,
    labelFor: (T) -> String,
    firstItemFocus: FocusRequester? = null,
    firstItemLeftFocus: FocusRequester? = null,
    lastItemFocusRequester: FocusRequester? = null,
    lastItemRightFocus: FocusRequester? = null,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = modifier
            .focusGroup()
            .clip(CircleShape)
            .background(if (embeddedInGlass) Color.White.copy(alpha = 0.08f) else TVDesign.GlassCapsuleFill)
            .then(
                if (embeddedInGlass) Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                else Modifier.border(1.dp, TVDesign.GlassTopHighlightBorder, CircleShape)
            )
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEachIndexed { idx, option ->
            val tabMod = Modifier
                .then(
                    if (idx == 0 && firstItemFocus != null) {
                        Modifier.focusRequester(firstItemFocus)
                    } else Modifier
                )
                .then(
                    if (idx == options.lastIndex && lastItemFocusRequester != null) {
                        Modifier.focusRequester(lastItemFocusRequester)
                    } else Modifier
                )
                .then(
                    if (idx == 0 && firstItemLeftFocus != null || idx == options.lastIndex && lastItemRightFocus != null) {
                        Modifier.focusProperties {
                            if (idx == 0 && firstItemLeftFocus != null) left = firstItemLeftFocus
                            if (idx == options.lastIndex && lastItemRightFocus != null) right = lastItemRightFocus
                        }
                    } else Modifier
                )
            TVGlassPillTab(
                title = labelFor(option),
                icon = iconFor?.invoke(option),
                selected = (option == selected),
                accent = accent,
                useAccentWhenSelected = true,
                modifier = tabMod,
                onClick = { onSelect(option) }
            )
        }
    }
}

/**
 * 带真实颜色圆点的强调色选择胶囊（对齐 Apple tvOS `TVColorSwatchButton`）。
 */
@Composable
fun TVColorSwatchButton(
    title: String,
    swatchColor: Color,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.06f else 1f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "swatchScale"
    )
    val bg = when {
        focused -> Color.White
        isSelected -> swatchColor.copy(alpha = 0.24f)
        else -> Color.White.copy(alpha = 0.09f)
    }
    val fg = if (focused) Color.Black else Color.White

    Row(
        modifier = modifier
            .scale(scale)
            .shadow(if (focused) 10.dp else 0.dp, CircleShape)
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (focused) 0.dp else 1.dp,
                color = when {
                    focused -> Color.Transparent
                    isSelected -> swatchColor.copy(alpha = 0.68f)
                    else -> Color.White.copy(alpha = 0.14f)
                },
                shape = CircleShape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(13.dp)
                .clip(CircleShape)
                .background(swatchColor)
                .border(
                    width = if (isSelected) 1.5.dp else 0.8.dp,
                    color = if (focused) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = if (isSelected) 0.90f else 0.35f),
                    shape = CircleShape
                )
        )
        Text(title, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        if (isSelected) {
            Icon(
                TVIcons.Checkmark,
                contentDescription = null,
                tint = if (focused) Color.Black else swatchColor,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

/**
 * Apple TV 原生对称设置开关行。
 */
@Composable
fun TVSettingsToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isOn: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.02f else 1f,
        spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "toggleRowScale"
    )
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .shadow(if (focused) 12.dp else 0.dp, shape)
            .clip(shape)
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.06f))
            .border(
                width = if (focused) 0.dp else 0.8.dp,
                color = if (focused) Color.Transparent else Color.White.copy(alpha = 0.10f),
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (focused) Color.Black else accent, modifier = Modifier.size(19.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = if (focused) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(subtitle, color = if (focused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.56f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = if (isOn) I18n.t("Enabled") else I18n.t("Disabled"),
            color = when {
                focused -> if (isOn) accent else Color.Black.copy(alpha = 0.65f)
                isOn -> Color.White
                else -> Color.White.copy(alpha = 0.60f)
            },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    when {
                        focused -> if (isOn) accent.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
                        isOn -> accent
                        else -> Color.White.copy(alpha = 0.12f)
                    }
                )
                .padding(horizontal = 11.dp, vertical = 4.dp)
        )
    }
}

/**
 * Apple TV 原生对称设置操作行（左图标标题说明，右当前值与右箭头）。
 */
@Composable
fun TVSettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    valueText: String,
    accent: Color,
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.02f else 1f,
        spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "actionRowScale"
    )
    val shape = RoundedCornerShape(12.dp)
    val iconTint = when {
        focused -> if (destructive) Color(0xFFD93025) else Color.Black
        destructive -> Color(0xFFFF6961)
        else -> accent
    }
    val titleColor = when {
        focused -> if (destructive) Color(0xFFD93025) else Color.Black
        else -> Color.White
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .shadow(if (focused) 12.dp else 0.dp, shape)
            .clip(shape)
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.06f))
            .border(
                width = if (focused) 0.dp else 0.8.dp,
                color = if (focused) Color.Transparent else Color.White.copy(alpha = 0.10f),
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(subtitle, color = if (focused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.56f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(valueText, color = if (focused) Color.Black.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Icon(TVIcons.ChevronRight, contentDescription = null, tint = if (focused) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.40f), modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * 精简「正在播放」悬浮入口胶囊（对齐 Apple tvOS `TVNowPlayingMiniPill`）。
 */
@Composable
fun TVNowPlayingMiniPill(
    track: Track,
    isPlaying: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.05f else 1f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "miniPillScale"
    )
    Row(
        modifier = modifier
            .scale(scale)
            .shadow(if (focused) 12.dp else 4.dp, CircleShape)
            .clip(CircleShape)
            .background(if (focused) Color.White else TVDesign.GlassCapsuleFill)
            .border(
                width = if (focused) 0.dp else 1.dp,
                color = if (focused) Color.Transparent else Color.White.copy(alpha = 0.18f),
                shape = CircleShape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(start = 7.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TVArtworkImage(track.album.imageUrl, size = 26.dp, cornerRadius = 6.dp)
        Column(modifier = Modifier.widthIn(max = 110.dp)) {
            Text(track.name, color = if (focused) Color.Black else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (isPlaying) I18n.t("Now Playing") else track.artistNames,
                color = if (focused) Color.Black.copy(alpha = 0.65f) else accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isPlaying) {
            TVEqualizerBars(
                color = if (focused) Color.Black else accent,
                modifier = Modifier.size(13.dp)
            )
        } else {
            Icon(
                TVIcons.PlayFill,
                contentDescription = null,
                tint = if (focused) Color.Black else accent,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/**
 * 柔光圆徽精致空态卡片。
 */
@Composable
fun TVEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.28f), Color.Transparent)),
                    radius = size.minDimension * 0.5f
                )
            }
            Icon(icon, contentDescription = null, tint = accent.copy(alpha = 0.92f), modifier = Modifier.size(34.dp))
        }
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
            subtitle,
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 36.dp)
        )
    }
}

/**
 * 多歌手合唱快捷选择弹窗（对标 Apple tvOS `TVMultiArtistPickerSheet`）。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TVMultiArtistPickerDialog(
    artists: List<Artist>,
    accent: Color,
    onSelect: (Artist) -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstFocus.requestFocus() }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xF2151821))
                .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(18.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                I18n.t("Go to Artist"),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                artists.forEachIndexed { idx, ar ->
                    val isFirst = (idx == 0)
                    val isLast = (idx == artists.lastIndex)
                    ArtistChoiceRow(
                        artist = ar,
                        accent = accent,
                        modifier = (if (isFirst) Modifier.focusRequester(firstFocus) else Modifier)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                if (isFirst) up = FocusRequester.Cancel
                                if (isLast) down = FocusRequester.Cancel
                            }
                    ) {
                        onSelect(ar)
                        onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistChoiceRow(
    artist: Artist,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.025f else 1f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "artistChoiceScale"
    )
    val fg = if (focused) Color.Black else Color.White
    Row(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .shadow(if (focused) 10.dp else 0.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.06f))
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TVArtworkImage(artist.imageUrl, size = 40.dp, cornerRadius = 20.dp, circular = true)
        Text(
            artist.name,
            color = fg,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            TVIcons.ChevronRight,
            contentDescription = null,
            tint = if (focused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.45f),
            modifier = Modifier.size(15.dp)
        )
    }
}

/**
 * 液态玻璃二次确认弹窗（默认焦点落取消，防止遥控误按删除/清空）。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TVConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    accent: Color,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { cancelFocus.requestFocus() }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(420.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xF0151821))
                .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(18.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(message, color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp, lineHeight = 19.sp)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
            ) {
                TVActionPillButton(
                    title = I18n.t("Cancel"),
                    prominent = false,
                    accent = accent,
                    modifier = Modifier
                        .focusRequester(cancelFocus)
                        .focusProperties {
                            up = FocusRequester.Cancel
                            down = FocusRequester.Cancel
                            left = FocusRequester.Cancel
                        },
                    onClick = onDismiss
                )
                TVActionPillButton(
                    title = confirmLabel,
                    prominent = true,
                    accent = if (destructive) Color(0xFFE53935) else accent,
                    modifier = Modifier.focusProperties {
                        up = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    },
                    onClick = {
                        onConfirm()
                        onDismiss()
                    }
                )
            }
        }
    }
}

private data class TrackMenuAction(
    val title: String,
    val icon: ImageVector,
    val tint: Color,
    val destructive: Boolean = false,
    val autoClose: Boolean = true,
    val onClick: () -> Unit
)

/**
 * 歌曲长按 / 菜单键弹出的液态玻璃快捷动作菜单（内置多歌手选择子面板与焦点闭环封口）。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TVTrackActionDialog(
    track: Track,
    isLiked: Boolean,
    accent: Color,
    onPlay: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onEnqueue: (() -> Unit)? = null,
    onToggleLike: (() -> Unit)? = null,
    onOpenAlbum: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onSelectArtist: ((Artist) -> Unit)? = null,
    onRemoveFromQueue: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val artistFirstFocus = remember { FocusRequester() }
    var pickingArtist by remember { mutableStateOf(false) }
    val artists = remember(track) { track.resolvedArtistsForNavigation }

    LaunchedEffect(pickingArtist) {
        withFrameNanos { }
        if (pickingArtist) {
            runCatching { artistFirstFocus.requestFocus() }
        } else {
            runCatching { firstFocus.requestFocus() }
        }
    }

    val actions = buildList {
        if (onPlay != null) {
            add(TrackMenuAction(I18n.t("Play"), TVIcons.PlayFill, accent, onClick = onPlay))
        }
        if (onPlayNext != null) {
            add(TrackMenuAction(I18n.t("Play Next"), TVIcons.TextInsert, accent, onClick = onPlayNext))
        }
        if (onEnqueue != null) {
            add(TrackMenuAction(I18n.t("Add to Up Next"), TVIcons.TextAppend, accent, onClick = onEnqueue))
        }
        if (onToggleLike != null) {
            add(
                TrackMenuAction(
                    if (isLiked) I18n.t("Unlike") else I18n.t("Like"),
                    if (isLiked) TVIcons.HeartFill else TVIcons.Heart,
                    accent,
                    onClick = onToggleLike
                )
            )
        }
        if (onOpenAlbum != null && track.album.id.isNotBlank()) {
            add(TrackMenuAction(I18n.t("Go to Album"), TVIcons.OpticalDisc, accent, onClick = onOpenAlbum))
        }
        if (artists.isNotEmpty() && (onSelectArtist != null || onOpenArtist != null)) {
            if (onSelectArtist != null && artists.size > 1) {
                add(
                    TrackMenuAction(
                        I18n.t("Go to Artist"),
                        TVIcons.PersonFill,
                        accent,
                        autoClose = false,
                        onClick = { pickingArtist = true }
                    )
                )
            } else {
                add(
                    TrackMenuAction(
                        I18n.t("Go to Artist"),
                        TVIcons.PersonFill,
                        accent,
                        onClick = {
                            if (onSelectArtist != null) onSelectArtist(artists.first())
                            else onOpenArtist?.invoke()
                        }
                    )
                )
            }
        }
        if (onRemoveFromQueue != null) {
            add(
                TrackMenuAction(
                    I18n.t("Remove from Up Next"),
                    TVIcons.Trash,
                    Color(0xFFFF6961),
                    destructive = true,
                    onClick = onRemoveFromQueue
                )
            )
        }
    }

    Dialog(
        onDismissRequest = {
            if (pickingArtist) pickingArtist = false else onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .width(400.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xF2151821))
                .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(18.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (pickingArtist) {
                Text(
                    I18n.t("Go to Artist"),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    artists.forEachIndexed { idx, ar ->
                        val isFirst = (idx == 0)
                        val isLast = (idx == artists.lastIndex)
                        ArtistChoiceRow(
                            artist = ar,
                            accent = accent,
                            modifier = (if (isFirst) Modifier.focusRequester(artistFirstFocus) else Modifier)
                                .focusProperties {
                                    left = FocusRequester.Cancel
                                    right = FocusRequester.Cancel
                                    if (isFirst) up = FocusRequester.Cancel
                                    if (isLast) down = FocusRequester.Cancel
                                }
                        ) {
                            onSelectArtist?.invoke(ar)
                            onDismiss()
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TVArtworkImage(track.album.imageUrl, size = 46.dp, cornerRadius = 8.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artistNames, color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                actions.forEachIndexed { idx, action ->
                    val isFirst = (idx == 0)
                    val isLast = (idx == actions.lastIndex)
                    TrackMenuItem(
                        title = action.title,
                        icon = action.icon,
                        accent = action.tint,
                        destructive = action.destructive,
                        modifier = (if (isFirst) Modifier.focusRequester(firstFocus) else Modifier)
                            .focusProperties {
                                left = FocusRequester.Cancel
                                right = FocusRequester.Cancel
                                if (isFirst) up = FocusRequester.Cancel
                                if (isLast) down = FocusRequester.Cancel
                            }
                    ) {
                        action.onClick()
                        if (action.autoClose) onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackMenuItem(
    title: String,
    icon: ImageVector,
    accent: Color,
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.025f else 1f,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "menuItemScale"
    )
    val fg = when {
        focused -> if (destructive) Color(0xFFD93025) else Color.Black
        destructive -> Color(0xFFFF6961)
        else -> Color.White
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .shadow(if (focused) 10.dp else 0.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.06f))
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = if (focused) fg else accent, modifier = Modifier.size(18.dp))
        Text(title, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
