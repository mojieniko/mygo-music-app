package com.mojieniko.mygomusic.tv.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.mojieniko.mygomusic.tv.core.model.AccentColorPreset
import com.mojieniko.mygomusic.tv.core.model.AudioSignalPathInfo
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.StreamInfo
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign

/**
 * 全屏深邃弥散流光底幕：零软件模糊（兼容 Android 7.1.2 Mali-450 与 Android 9）。
 */
@Composable
fun TVAmbientBackdrop(
    artworkUrl: String?,
    accentPreset: AccentColorPreset,
    intensity: Float = 1f,
    modifier: Modifier = Modifier
) {
    val baseAccent = TVDesign.accentColor(accentPreset)
    val rgb = remember(artworkUrl) { ArtworkLoader.cachedRGB(artworkUrl) }
    val (primary, secondary) = remember(rgb, baseAccent) {
        if (rgb != null) {
            val pair = BackdropFogMath.backdropColors(rgb)
            Color(pair.first.safeR.toFloat(), pair.first.safeG.toFloat(), pair.first.safeB.toFloat()) to
                Color(pair.second.safeR.toFloat(), pair.second.safeG.toFloat(), pair.second.safeB.toFloat())
        } else {
            baseAccent.copy(alpha = 0.55f) to Color(0xFF1A1D2E)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(TVDesign.DeepBackground)
    ) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.55f * intensity), primary.copy(alpha = 0.16f * intensity), Color.Transparent),
                center = Offset(size.width * 0.22f, size.height * 0.18f),
                radius = size.maxDimension * 0.56f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(secondary.copy(alpha = 0.48f * intensity), secondary.copy(alpha = 0.12f * intensity), Color.Transparent),
                center = Offset(size.width * 0.84f, size.height * 0.82f),
                radius = size.maxDimension * 0.52f
            )
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.18f), Color.Black.copy(alpha = 0.58f))
            )
        )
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
            imageVector = if (circular) Icons.Rounded.Person else Icons.Rounded.MusicNote,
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
            else -> Color.White.copy(alpha = 0.14f)
        },
        label = "pillBg"
    )
    val fg by animateColorAsState(if (focused) Color.Black else Color.White, label = "pillFg")

    Row(
        modifier = modifier
            .scale(scale)
            .shadow(if (focused) 10.dp else 0.dp, CircleShape)
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (focused) 0.dp else 1.dp,
                color = Color.White.copy(alpha = if (focused) 0f else 0.18f),
                shape = CircleShape
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        }
        Text(
            text = title,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun TVPosterCard(
    title: String,
    subtitle: String? = null,
    imageUrl: String?,
    size: Dp = TVDesign.AlbumCardSize,
    circular: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "cardScale")
    val shape: Shape = if (circular) CircleShape else RoundedCornerShape(TVDesign.CardCornerRadius)

    Column(
        modifier = Modifier
            .width(size)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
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
                .shadow(if (focused) 14.dp else 4.dp, shape)
                .border(
                    width = if (focused) 2.dp else 0.dp,
                    color = if (focused) Color.White else Color.Transparent,
                    shape = shape
                )
        ) {
            TVArtworkImage(imageUrl, size = size, circular = circular)
        }
        Spacer(Modifier.height(if (focused) 10.dp else 7.dp))
        Text(
            text = title,
            color = if (focused) Color.White else Color.White.copy(alpha = 0.88f),
            fontSize = 13.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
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
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TVGradientPosterCard(
    title: String,
    subtitle: String? = null,
    tag: String = "",
    icon: ImageVector = Icons.Rounded.MusicNote,
    size: Dp = TVDesign.AlbumCardSize,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "gradScale")
    val (c1, c2) = remember(title) { TVDesign.ThemePalettes[TVDesign.stablePaletteIndex(title)] }
    val shape = RoundedCornerShape(TVDesign.CardCornerRadius)

    Column(
        modifier = Modifier
            .width(size)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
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
                .shadow(if (focused) 14.dp else 4.dp, shape)
                .clip(shape)
                .background(Brush.linearGradient(listOf(c1, c2)))
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.18f),
                    shape = shape
                )
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                if (tag.isNotEmpty()) {
                    Text(
                        text = tag,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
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
        Spacer(Modifier.height(if (focused) 10.dp else 7.dp))
        Text(
            text = title,
            color = if (focused) Color.White else Color.White.copy(alpha = 0.88f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TVTrackRow(
    track: Track,
    index: Int? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    showArtwork: Boolean = true,
    accent: Color,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.02f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "rowScale")
    val unavailable = track.unavailable == true
    val bg = when {
        focused -> Color.White
        isCurrent -> Color.White.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.05f)
    }
    val titleColor = when {
        focused -> Color.Black
        isCurrent -> accent
        else -> Color.White
    }
    val subColor = if (focused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.56f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .alpha(if (unavailable && !focused) 0.48f else 1f)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (index != null) {
            Box(modifier = Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                if (isCurrent && !showArtwork) {
                    Icon(
                        if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = if (focused) Color.Black else accent,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        "${index + 1}",
                        color = if (focused) Color.Black.copy(alpha = 0.6f) else if (isCurrent) accent else Color.White.copy(alpha = 0.45f),
                        fontSize = 12.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
        if (showArtwork) {
            Box(contentAlignment = Alignment.Center) {
                TVArtworkImage(track.album.imageUrl, size = 38.dp, cornerRadius = 6.dp)
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.Pause,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(track.name, color = titleColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                track.artistNames.takeIf { it.isNotBlank() },
                track.album.name.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, color = subColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (unavailable) {
            Text(
                I18n.t("Unavailable"),
                color = subColor,
                fontSize = 10.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (focused) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.12f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        if (track.duration > 0) {
            Text(
                TVDesign.formatDuration(track.durationSeconds),
                color = subColor,
                fontSize = 11.sp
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
        Column {
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = Color.White.copy(alpha = 0.56f), fontSize = 12.sp)
            }
        }
        if (!actionTitle.isNullOrBlank() && onAction != null) {
            TVActionPillButton(title = actionTitle, prominent = false, accent = Color.White, onClick = onAction)
        }
    }
}

@Composable
fun TVQRCodeView(content: String, size: Dp = 170.dp) {
    val bitmap = remember(content) { generateQrBitmap(content, 512) }
    Box(
        modifier = Modifier
            .size(size)
            .shadow(10.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "QR Code",
                filterQuality = FilterQuality.None,
                modifier = Modifier.fillMaxSize()
            )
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

@Composable
fun TVAudioFormatBadge(
    signalPath: AudioSignalPathInfo,
    stream: StreamInfo?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "badgeScale")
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
    val label = remember(signalPath, stream) {
        when {
            signalPath.isHiResLossless -> {
                val spec = signalPath.sampleSpecLabel
                if (spec.isNotEmpty()) "${I18n.t("Hi-Res Lossless")} · $spec" else I18n.t("Hi-Res Lossless")
            }
            signalPath.isLossless -> {
                val spec = signalPath.sampleSpecLabel
                val c = signalPath.codecFormat
                listOf(I18n.t("Lossless"), c.takeIf { it.isNotBlank() && it != "Audio" }, spec.takeIf { it.isNotBlank() })
                    .filterNotNull()
                    .joinToString(" · ")
            }
            else -> signalPath.codecFormat.ifBlank { signalPath.qualityTier }
        }
    }

    Row(
        modifier = Modifier
            .scale(scale)
            .clip(CircleShape)
            .background(bg)
            .border(
                width = 1.dp,
                color = if (focused) Color.Transparent else tint.copy(alpha = 0.28f),
                shape = CircleShape
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (signalPath.isLossless) {
            TVLosslessGlyph(color = tint, modifier = Modifier.size(width = 16.dp, height = 9.dp))
        } else {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
        }
        Text(label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
