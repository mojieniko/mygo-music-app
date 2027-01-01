package com.mojieniko.mygomusic.tv.ui.detail

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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
import com.mojieniko.mygomusic.tv.ui.components.TVAmbientBackdrop
import com.mojieniko.mygomusic.tv.ui.components.TVArtworkImage
import com.mojieniko.mygomusic.tv.ui.components.TVEmptyStateCard
import com.mojieniko.mygomusic.tv.ui.components.TVMetadataLinkPill
import com.mojieniko.mygomusic.tv.ui.components.TVNowPlayingMiniPill
import com.mojieniko.mygomusic.tv.ui.components.TVPlaylistPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVPosterCard
import com.mojieniko.mygomusic.tv.ui.components.TVSectionHeader
import com.mojieniko.mygomusic.tv.ui.components.TVTrackActionDialog
import com.mojieniko.mygomusic.tv.ui.components.TVTrackRow
import com.mojieniko.mygomusic.tv.ui.components.rememberArtworkBackdropData
import com.mojieniko.mygomusic.tv.ui.home.BrowseSectionBlock
import com.mojieniko.mygomusic.tv.ui.home.TVRoute
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val StageBaseDark = Color(0xFF0B0C11)

private val BrightStudioColorFilter: ColorFilter by lazy {
    val scale = 0.94f
    val bias = -8f
    ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, bias,
                0f, scale, 0f, 0f, bias,
                0f, 0f, scale, 0f, bias,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
}

/**
 * 歌手详情页：1:1 对标 Apple tvOS `TVArtistDetailView` + `TVArtistHeroBannerView`（方案 A：无左上角关闭按钮）。
 */
@OptIn(ExperimentalComposeUiApi::class)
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
    val latestReleaseFocus = remember { FocusRequester() }
    val emptyActionFocus = remember { FocusRequester() }
    val miniPillFocus = remember { FocusRequester() }
    val rightMostActionFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val targetSource = remember(sourceId) { appState.sourceForId(sourceId) ?: appState.activeSource }

    // 先读短期缓存，命中则首帧直接展示无需转圈
    LaunchedEffect(artist.id, artist.name, sourceId) {
        val cachedPage = appState.cachedArtistPage(artist.id, artist.name, sourceId)
        if (cachedPage != null) {
            page = cachedPage
            isFollowing = cachedPage.artist.following == true
            hasMoreTracks = cachedPage.tracks.orEmpty().size >= 12 && targetSource.can("search")
            searchOffset = cachedPage.tracks.orEmpty().size
            isLoading = false
            cachedPage.tracks?.takeIf { it.isNotEmpty() }?.let { t -> launch { appState.checkLikes(t) } }
            return@LaunchedEffect
        }
        isLoading = true
        val loaded = appState.loadArtistPage(artist.id, artist.name, sourceId)
        page = loaded
        isFollowing = loaded?.artist?.following == true
        hasMoreTracks = loaded?.tracks.orEmpty().size >= 12 && targetSource.can("search")
        searchOffset = loaded?.tracks.orEmpty().size
        isLoading = false
        // 喜欢态检查完全异步，绝不阻塞首屏渲染或写真加载
        loaded?.tracks?.takeIf { it.isNotEmpty() }?.let { t -> launch { appState.checkLikes(t) } }
    }

    // 独立并行拉取歌手写真图与分阶段视觉分析（第 0ms 启动，不等待接口返回）
    val resolvedPortraitUrl = page?.artist?.imageUrl ?: artist.imageUrl
    LaunchedEffect(resolvedPortraitUrl) {
        val portraitUrl = resolvedPortraitUrl
        if (portraitUrl.isNullOrBlank()) return@LaunchedEffect
        val req = ImageRequest.Builder(context)
            .data(portraitUrl)
            .size(1080)
            .allowHardware(false)
            .build()
        val res = runCatching { ArtworkLoader.get(context).execute(req) }.getOrNull()
        val bmp = (res as? coil3.request.SuccessResult)?.image?.toBitmap() ?: return@LaunchedEffect
        portraitBitmap = bmp
        val cachedAnalysis = ArtistArtworkAnalyzer.cached(portraitUrl)
        if (cachedAnalysis != null) {
            analysis = cachedAnalysis
        } else {
            val fast = withContext(Dispatchers.Default) { ArtistArtworkAnalyzer.analyzeColorFast(bmp) }
            analysis = fast
            launch {
                analysis = ArtistArtworkAnalyzer.refineWithFace(bmp, fast, portraitUrl)
            }
        }
    }

    val displayArtist = page?.artist ?: artist
    val tracks = page?.tracks.orEmpty()
    val albums = page?.albums.orEmpty()
    val fallbackHeroUrl = albums.firstOrNull()?.imageUrl ?: tracks.firstOrNull()?.album?.imageUrl
    val ambientArtworkUrl = displayArtist.imageUrl ?: fallbackHeroUrl
    val (_, blurredHeroBmp) = rememberArtworkBackdropData(ambientArtworkUrl)
    val visibleTracks = if (showAllTracks) tracks else tracks.take(6)

    val layoutMode = TVArtistHeroAnalysis.resolveLayoutMode(
        hasArtistPortrait = portraitBitmap != null,
        artistAspectRatio = analysis?.aspectRatio,
        albumArtworkCount = albums.size
    )
    val portraitAlign = remember(analysis?.focusY, analysis?.aspectRatio) {
        val ratio = analysis?.aspectRatio ?: 1f
        val fy = analysis?.focusY ?: 0.26f
        if (ratio in 0.90f..1.15f) Alignment.Center
        else BiasAlignment(0f, ((fy - 0.5f) * 2f).coerceIn(-0.6f, 0.35f))
    }

    LaunchedEffect(isLoading, tracks.isNotEmpty(), albums.isNotEmpty()) {
        if (!isLoading) {
            runCatching {
                when {
                    tracks.isNotEmpty() -> playAllFocus.requestFocus()
                    albums.isNotEmpty() -> latestReleaseFocus.requestFocus()
                    else -> emptyActionFocus.requestFocus()
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 整页专属动态氛围底幕（随当前歌手换色）
        TVAmbientBackdrop(
            artworkUrl = ambientArtworkUrl,
            accentPreset = settings.accentPreset,
            intensity = 0.94f
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = TVDesign.BottomInset),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                val isBright = analysis?.isBrightStudioPortrait == true
                val isDark = analysis?.isDarkStudioPortrait == true
                val isLowSat = analysis?.isLowSaturationPortrait == true
                // 对标 Apple tvOS：歌手头图氛围光晕优先使用写真/专辑提取主色（低饱和度兜底柔和冷光）
                val heroPrimaryGlow = remember(analysis?.leftEdgeMidRGB, blurredHeroBmp, isLowSat, accent) {
                    val rgb = analysis?.leftEdgeMidRGB
                    if (rgb != null && !isLowSat) {
                        TVDesign.brightenedStageAccent(
                            com.mojieniko.mygomusic.tv.core.lyrics.BackdropRGBColor(rgb.safeR, rgb.safeG, rgb.safeB),
                            accent
                        )
                    } else Color(0xFF5D6B8E)
                }
                val edgeTop = analysis?.leftEdgeTopRGB?.let { Color(it.safeR.toFloat(), it.safeG.toFloat(), it.safeB.toFloat()) } ?: heroPrimaryGlow.copy(alpha = 0.45f)
                val edgeMid = analysis?.leftEdgeMidRGB?.let { Color(it.safeR.toFloat(), it.safeG.toFloat(), it.safeB.toFloat()) } ?: heroPrimaryGlow.copy(alpha = 0.36f)
                val edgeBot = analysis?.leftEdgeBottomRGB?.let { Color(it.safeR.toFloat(), it.safeG.toFloat(), it.safeB.toFloat()) } ?: StageBaseDark
                val blurredImage = remember(blurredHeroBmp) { blurredHeroBmp?.takeIf { !it.isRecycled }?.asImageBitmap() }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(308.dp)
                ) {
                    // 所有视觉底幕与人物层统一做垂直 DstIn 淡出到完全透明，消除 308dp 处任何横线或色差断层
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.00f to Color.Black,
                                        0.56f to Color.Black,
                                        0.78f to Color.Black.copy(alpha = 0.52f),
                                        0.92f to Color.Black.copy(alpha = 0.12f),
                                        1.00f to Color.Transparent
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                    ) {
                    // 1. 同源模糊底幕
                    if (blurredImage != null) {
                        Image(
                            bitmap = blurredImage,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier
                                .fillMaxSize()
                                .scale(1.22f)
                                .alpha(if (isBright) 0.24f else 0.44f)
                        )
                    }

                    // 2. 三段左边缘色无缝延展桥（DstIn 水平渐进透明）
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        0.00f to Color.Black.copy(alpha = 0.18f),
                                        0.36f to Color.Black.copy(alpha = 0.56f),
                                        0.68f to Color.Black.copy(alpha = 0.96f),
                                        1.00f to Color.Black.copy(alpha = 0.75f)
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                            .background(Brush.verticalGradient(listOf(edgeTop, edgeMid, edgeBot)))
                            .alpha(if (isBright) 0.52f else 0.78f)
                    )

                    // 3. 低饱和黑白棚拍左上轻混专辑/主题微光；彩色图右中柔光
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (isLowSat) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                                    center = Offset(size.width * 0.20f, size.height * 0.22f),
                                    radius = size.minDimension * 1.15f
                                ),
                                radius = size.minDimension * 1.15f,
                                center = Offset(size.width * 0.20f, size.height * 0.22f)
                            )
                        } else {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(accent.copy(alpha = 0.24f), Color.Transparent),
                                    center = Offset(size.width * 0.56f, size.height * 0.38f),
                                    radius = size.minDimension * 1.2f
                                ),
                                radius = size.minDimension * 1.2f,
                                center = Offset(size.width * 0.56f, size.height * 0.38f)
                            )
                        }
                    }

                    // 4. 左侧文字阅读保护深色渐隐
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.00f to StageBaseDark.copy(alpha = 0.84f),
                                    0.30f to StageBaseDark.copy(alpha = 0.56f),
                                    0.56f to StageBaseDark.copy(alpha = 0.20f),
                                    0.78f to Color.Transparent
                                )
                            )
                    )

                    // 5. 四形态右翼/全幅主角层
                    if (!isLoading || portraitBitmap != null) {
                        when (layoutMode) {
                            TVArtistHeroLayoutMode.CINEMATIC_WIDE -> {
                                portraitBitmap?.let { bmp ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                            .drawWithContent {
                                                drawContent()
                                                drawRect(
                                                    brush = Brush.verticalGradient(
                                                        0.00f to Color.Black,
                                                        0.72f to Color.Black,
                                                        0.90f to Color.Black.copy(alpha = 0.48f),
                                                        1.00f to Color.Transparent
                                                    ),
                                                    blendMode = BlendMode.DstIn
                                                )
                                            }
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = displayArtist.name,
                                            contentScale = ContentScale.Crop,
                                            alignment = portraitAlign,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.horizontalGradient(
                                                        0.00f to Color.Black.copy(alpha = 0.72f),
                                                        0.36f to Color.Black.copy(alpha = 0.42f),
                                                        0.68f to Color.Black.copy(alpha = 0.08f),
                                                        1.00f to Color.Transparent
                                                    )
                                                )
                                        )
                                    }
                                }
                            }

                            TVArtistHeroLayoutMode.EDITORIAL_PORTRAIT -> {
                                portraitBitmap?.let { bmp ->
                                    val ratio = (analysis?.aspectRatio ?: 1f).coerceIn(0.75f, 1.45f)
                                    val portraitWidth = (308f * ratio).dp.coerceAtMost(440.dp)
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                                        if (isDark) {
                                            Canvas(modifier = Modifier.fillMaxSize()) {
                                                val c = Offset(size.width * 0.84f, size.height * 0.44f)
                                                drawCircle(
                                                    brush = Brush.radialGradient(
                                                        listOf(Color.White.copy(alpha = 0.22f), accent.copy(alpha = 0.30f), Color.Transparent),
                                                        center = c,
                                                        radius = 220.dp.toPx()
                                                    ),
                                                    radius = 220.dp.toPx(),
                                                    center = c,
                                                    blendMode = BlendMode.Screen
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(portraitWidth)
                                                .fillMaxHeight()
                                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                                .drawWithContent {
                                                    drawContent()
                                                    // 水平非线性 S 曲线融景透明遮罩
                                                    val hStops = if (isBright) {
                                                        arrayOf(
                                                            0.00f to Color.Transparent,
                                                            0.08f to Color.Black.copy(alpha = 0.08f),
                                                            0.18f to Color.Black.copy(alpha = 0.34f),
                                                            0.28f to Color.Black.copy(alpha = 0.76f),
                                                            0.36f to Color.Black,
                                                            0.88f to Color.Black,
                                                            1.00f to Color.Black.copy(alpha = 0.72f)
                                                        )
                                                    } else {
                                                        arrayOf(
                                                            0.00f to Color.Transparent,
                                                            0.06f to Color.Black.copy(alpha = 0.10f),
                                                            0.14f to Color.Black.copy(alpha = 0.38f),
                                                            0.22f to Color.Black.copy(alpha = 0.78f),
                                                            0.29f to Color.Black,
                                                            0.91f to Color.Black,
                                                            1.00f to Color.Black.copy(alpha = 0.84f)
                                                        )
                                                    }
                                                    drawRect(
                                                        brush = Brush.horizontalGradient(colorStops = hStops),
                                                        blendMode = BlendMode.DstIn
                                                    )
                                                    // 垂直底部融景透明遮罩（彻底消除底边硬切线）
                                                    drawRect(
                                                        brush = Brush.verticalGradient(
                                                            0.00f to Color.Black,
                                                            0.72f to Color.Black,
                                                            0.87f to Color.Black.copy(alpha = 0.56f),
                                                            0.96f to Color.Black.copy(alpha = 0.14f),
                                                            1.00f to Color.Transparent
                                                        ),
                                                        blendMode = BlendMode.DstIn
                                                    )
                                                }
                                        ) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = displayArtist.name,
                                                contentScale = ContentScale.Crop,
                                                alignment = portraitAlign,
                                                colorFilter = if (isBright) BrightStudioColorFilter else null,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            if (isBright) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            Brush.verticalGradient(
                                                                0.00f to Color.Black.copy(alpha = 0.14f),
                                                                0.18f to Color.Transparent
                                                            )
                                                        )
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            Brush.horizontalGradient(
                                                                0.84f to Color.Transparent,
                                                                1.00f to Color.Black.copy(alpha = 0.18f)
                                                            )
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            TVArtistHeroLayoutMode.VINYL_COLLAGE -> {
                                val covers = albums.take(3).mapNotNull { it.imageUrl }
                                Box(
                                    modifier = Modifier.fillMaxSize().padding(end = 40.dp, bottom = 10.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Box(modifier = Modifier.width(360.dp).height(220.dp), contentAlignment = Alignment.Center) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            drawCircle(
                                                brush = Brush.radialGradient(
                                                    listOf(accent.copy(alpha = 0.42f), Color.Transparent),
                                                    center = center,
                                                    radius = size.minDimension * 0.8f
                                                ),
                                                radius = size.minDimension * 0.8f,
                                                center = center
                                            )
                                        }
                                        if (covers.size >= 2) {
                                            TVArtworkImage(
                                                covers[1],
                                                size = 124.dp,
                                                cornerRadius = 12.dp,
                                                modifier = Modifier
                                                    .offset(x = (-88).dp, y = 10.dp)
                                                    .rotate(-8f)
                                                    .alpha(0.76f)
                                                    .shadow(16.dp, RoundedCornerShape(12.dp))
                                            )
                                        }
                                        if (covers.size >= 3) {
                                            TVArtworkImage(
                                                covers[2],
                                                size = 118.dp,
                                                cornerRadius = 12.dp,
                                                modifier = Modifier
                                                    .offset(x = 92.dp, y = 12.dp)
                                                    .rotate(9f)
                                                    .alpha(0.70f)
                                                    .shadow(14.dp, RoundedCornerShape(12.dp))
                                            )
                                        }
                                        // 半抽出精密金属光泽黑胶唱盘
                                        Canvas(
                                            modifier = Modifier
                                                .size(150.dp)
                                                .offset(x = 56.dp, y = 2.dp)
                                                .shadow(18.dp, CircleShape)
                                        ) {
                                            drawCircle(
                                                brush = Brush.sweepGradient(
                                                    listOf(
                                                        Color(0xFF141414),
                                                        Color(0xFF383838),
                                                        Color(0xFF121212),
                                                        Color(0xFF303030),
                                                        Color(0xFF141414)
                                                    )
                                                )
                                            )
                                            drawCircle(Color.White.copy(alpha = 0.14f), style = Stroke(1.2.dp.toPx()))
                                            listOf(0.84f, 0.71f, 0.58f).forEach { r ->
                                                drawCircle(
                                                    Color.White.copy(alpha = 0.08f),
                                                    radius = size.minDimension * r * 0.5f,
                                                    style = Stroke(0.8.dp.toPx())
                                                )
                                            }
                                            drawCircle(accent.copy(alpha = 0.88f), radius = size.minDimension * 0.16f)
                                            drawCircle(Color.Black.copy(alpha = 0.85f), radius = size.minDimension * 0.03f)
                                        }
                                        covers.firstOrNull()?.let { lead ->
                                            TVArtworkImage(
                                                lead,
                                                size = 164.dp,
                                                cornerRadius = 14.dp,
                                                modifier = Modifier
                                                    .shadow(24.dp, RoundedCornerShape(14.dp))
                                                    .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(14.dp))
                                            )
                                        }
                                    }
                                }
                            }

                            TVArtistHeroLayoutMode.MONOGRAM_STAGE -> {
                                val initial = displayArtist.name.trim().firstOrNull()?.uppercase() ?: "♪"
                                Box(
                                    modifier = Modifier.fillMaxSize().padding(end = 68.dp, bottom = 10.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Box(modifier = Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            drawCircle(
                                                brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.30f), Color.Transparent)),
                                                radius = size.minDimension * 0.50f
                                            )
                                            drawCircle(Color.White.copy(alpha = 0.12f), radius = 85.dp.toPx(), style = Stroke(1.2.dp.toPx()))
                                            drawCircle(Color.White.copy(alpha = 0.07f), radius = 110.dp.toPx(), style = Stroke(1.dp.toPx()))
                                        }
                                        Text(
                                            initial,
                                            fontSize = 96.sp,
                                            fontWeight = FontWeight.Black,
                                            style = TVDesign.cleanTextStyle(
                                                LocalTextStyle.current,
                                                fontSize = 96.sp,
                                                fontWeight = FontWeight.Black,
                                                brush = Brush.linearGradient(
                                                    listOf(Color.White.copy(alpha = 0.40f), Color.White.copy(alpha = 0.10f))
                                                )
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    } // 结束头图视觉层统一 DstIn 淡出容器

                    // 7. 左侧杂志级排印与主控按钮（方案 A：无左上角关闭按钮）
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(0.62f)
                            .padding(horizontal = TVDesign.HorizontalInset, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                                .padding(horizontal = 11.dp, vertical = 4.dp)
                        ) {
                            Text(
                                I18n.t("Artist"),
                                color = Color.White.copy(alpha = 0.94f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            )
                            val srcName = targetSource.info().name
                            if (srcName.isNotBlank()) {
                                Box(modifier = Modifier.size(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.48f)))
                                Text(srcName, color = Color.White.copy(alpha = 0.74f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Text(
                            displayArtist.name,
                            color = Color.White,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            maxLines = 2,
                            lineHeight = 44.sp,
                            style = TVDesign.cleanTextStyle(
                                LocalTextStyle.current,
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 44.sp,
                                shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 3f), 14f)
                            )
                        )

                        val stats = buildList {
                            if (tracks.isNotEmpty()) {
                                val songText = if (hasMoreTracks) "${tracks.size}+ 首" else I18n.songs(tracks.size)
                                add(songText)
                            }
                            if (albums.isNotEmpty()) add(I18n.albums(albums.size))
                        }.joinToString(" · ")
                        if (stats.isNotEmpty()) {
                            Text(stats, color = Color.White.copy(alpha = 0.84f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }

                        val canFollow = targetSource.can("followArtist") && displayArtist.id.isNotBlank()
                        val hasActionRow = tracks.isNotEmpty() || canFollow
                        if (hasActionRow) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                                if (tracks.isNotEmpty()) {
                                    TVActionPillButton(
                                        title = I18n.t("Play All"),
                                        icon = TVIcons.PlayFill,
                                        prominent = true,
                                        accent = accent,
                                        modifier = Modifier
                                            .focusRequester(playAllFocus)
                                            .focusProperties { up = FocusRequester.Cancel }
                                    ) {
                                        appState.player.playQueue(tracks, 0)
                                        onOpenNowPlaying()
                                    }
                                    TVActionPillButton(
                                        I18n.t("Shuffle"),
                                        TVIcons.Shuffle,
                                        prominent = false,
                                        accent = accent,
                                        modifier = (if (!canFollow) Modifier.focusRequester(rightMostActionFocus) else Modifier)
                                            .focusProperties {
                                                if (!canFollow && currentTrack != null) {
                                                    up = miniPillFocus
                                                    right = miniPillFocus
                                                } else {
                                                    up = FocusRequester.Cancel
                                                }
                                            }
                                    ) {
                                        appState.player.playShuffled(tracks)
                                        onOpenNowPlaying()
                                    }
                                }
                                if (canFollow) {
                                    TVActionPillButton(
                                        title = if (isFollowing) I18n.t("Following") else I18n.t("Follow"),
                                        icon = if (isFollowing) TVIcons.Checkmark else TVIcons.Plus,
                                        prominent = false,
                                        accent = accent,
                                        modifier = Modifier
                                            .focusRequester(rightMostActionFocus)
                                            .focusProperties {
                                                if (currentTrack != null) {
                                                    up = miniPillFocus
                                                    right = miniPillFocus
                                                } else {
                                                    up = FocusRequester.Cancel
                                                }
                                            }
                                    ) {
                                        scope.launch {
                                            isFollowing = appState.toggleFollowArtist(sourceId, displayArtist.id, isFollowing)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 8. 右上角迷你正在播放胶囊（加载中未挂载 emptyActionFocus 时严禁指向它防崩溃）
                    currentTrack?.let { cur ->
                        val hasArtistActionRow = tracks.isNotEmpty() || (targetSource.can("followArtist") && displayArtist.id.isNotBlank())
                        val emptyMounted = !isLoading && tracks.isEmpty() && albums.isEmpty()
                        val pillTarget: FocusRequester = when {
                            hasArtistActionRow -> rightMostActionFocus
                            albums.isNotEmpty() -> latestReleaseFocus
                            emptyMounted -> emptyActionFocus
                            else -> FocusRequester.Cancel
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(horizontal = TVDesign.HorizontalInset, vertical = 18.dp)
                        ) {
                            TVNowPlayingMiniPill(
                                cur,
                                isPlaying,
                                accent,
                                modifier = Modifier
                                    .focusRequester(miniPillFocus)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                        left = pillTarget
                                        down = pillTarget
                                    },
                                onClick = onOpenNowPlaying
                            )
                        }
                    }
                }
            }

            if (isLoading && tracks.isEmpty() && albums.isEmpty()) {
                item {
                    Row(
                        modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(I18n.t("Loading…"), color = Color.White.copy(alpha = 0.68f), fontSize = 13.sp)
                    }
                }
            } else if (!isLoading && tracks.isEmpty() && albums.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = TVDesign.HorizontalInset),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TVEmptyStateCard(
                            icon = TVIcons.PersonFill,
                            title = I18n.t("Nothing here yet"),
                            subtitle = "未加载到该歌手的歌曲或专辑信息",
                            accent = accent
                        )
                        TVActionPillButton(
                            title = I18n.t("Close"),
                            prominent = false,
                            accent = accent,
                            modifier = Modifier.focusRequester(emptyActionFocus),
                            onClick = onBack
                        )
                    }
                }
            }

            // 最新发行 / 主打专辑 Spotlight 高光卡片（无曲目但有关注按钮时，up 必须指向关注钮防永久不可达）
            val canFollowArtist = targetSource.can("followArtist") && displayArtist.id.isNotBlank()
            (albums.firstOrNull { it.id.isNotBlank() } ?: albums.firstOrNull())?.let { latestAlbum ->
                item {
                    ArtistLatestReleaseCard(
                        album = latestAlbum,
                        accent = accent,
                        modifier = if (tracks.isEmpty()) {
                            Modifier
                                .focusRequester(latestReleaseFocus)
                                .focusProperties {
                                    up = when {
                                        canFollowArtist -> rightMostActionFocus
                                        currentTrack != null -> miniPillFocus
                                        else -> FocusRequester.Cancel
                                    }
                                }
                        } else Modifier
                    ) {
                        onNavigate(TVRoute.AlbumDetail(latestAlbum, sourceId))
                    }
                }
            }

            if (tracks.isNotEmpty()) {
                item {
                    val countSuffix = if (hasMoreTracks) "${tracks.size}+" else "${tracks.size}"
                    TVSectionHeader(
                        title = "${I18n.t("Top Songs")} · $countSuffix",
                        actionTitle = if (tracks.size > 6) {
                            if (showAllTracks) I18n.t("Show Less") else I18n.t("See All")
                        } else null,
                        onAction = { showAllTracks = !showAllTracks }
                    )
                }
                itemsIndexed(
                    visibleTracks.chunked(2),
                    key = { rIdx, pair -> "ar-tr-$rIdx-${pair.first().compositeKey}" }
                ) { rIdx, pair ->
                    Row(
                        modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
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
                    item(key = "ar-load-more") {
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

            if (albums.isNotEmpty()) {
                item { TVSectionHeader(I18n.t("Albums"), subtitle = I18n.albums(albums.size)) }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 10.dp),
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
private fun ArtistLatestReleaseCard(
    album: Album,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) 1.022f else 1f,
        spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
        label = "spotlightScale"
    )
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .padding(horizontal = TVDesign.HorizontalInset)
            .fillMaxWidth()
            .scale(scale)
            .shadow(if (focused) 18.dp else 0.dp, shape)
            .clip(shape)
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.08f))
            .border(
                width = if (focused) 0.dp else 1.dp,
                color = if (focused) Color.Transparent else Color.White.copy(alpha = 0.14f),
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        TVArtworkImage(
            album.imageUrl,
            size = 82.dp,
            cornerRadius = 12.dp,
            modifier = Modifier.shadow(10.dp, RoundedCornerShape(12.dp))
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                I18n.t("Latest Release"),
                color = if (focused) Color.White else accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (focused) accent else accent.copy(alpha = 0.18f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            )
            Text(
                album.name,
                color = if (focused) Color.Black else Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = listOfNotNull(album.released?.takeIf { it.isNotBlank() }, album.artistNames.takeIf { it.isNotBlank() }).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    color = if (focused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.64f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            TVIcons.ChevronRight,
            contentDescription = null,
            tint = if (focused) Color.Black.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.45f),
            modifier = Modifier.size(22.dp).padding(end = 2.dp)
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
    // 智能歌手兜底：album.artists -> 首曲歌手 -> album.artistNames
    val primaryArtist = display.artists?.firstOrNull { it.id.isNotBlank() || it.name.isNotBlank() }
        ?: tracks.firstOrNull()?.resolvedArtistsForNavigation?.firstOrNull()
        ?: display.artistNames.takeIf { it.isNotBlank() }?.let { Artist(id = "", name = it) }

    SimpleCollectionDetail(
        tag = I18n.t("Album"),
        title = display.name,
        subtitle = listOfNotNull(
            display.released?.takeIf { it.isNotBlank() },
            formatCollectionStats(tracks)
        ).joinToString(" · "),
        coverUrl = display.imageUrl ?: tracks.firstOrNull()?.album?.imageUrl,
        tracks = tracks,
        sectionTitle = I18n.t("Songs"),
        isLoading = isLoading,
        showTrackArtwork = false,
        canSave = src.can("saveAlbum") && page != null,
        isSaved = isSaved,
        onToggleSave = {
            scope.launch { isSaved = appState.toggleSaveAlbum(sourceId, display, isSaved) }
        },
        headerArtistLink = primaryArtist?.takeIf { it.name.isNotBlank() }?.let { ar ->
            (display.artistNames.ifBlank { ar.name }) to { onNavigate(TVRoute.ArtistDetail(ar, sourceId)) }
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
    onNavigate: (TVRoute) -> Unit,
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
        full?.tracks?.takeIf { it.isNotEmpty() }?.let { t -> launch { appState.checkLikes(t) } }
    }
    val display = loaded ?: playlist
    val tracks = display.tracks.orEmpty()
    SimpleCollectionDetail(
        tag = I18n.t("Playlist"),
        title = display.name,
        subtitle = listOfNotNull(
            display.owner?.takeIf { it.isNotBlank() },
            formatCollectionStats(tracks)
        ).joinToString(" · "),
        description = display.description,
        coverUrl = display.imageUrl ?: tracks.firstOrNull()?.album?.imageUrl,
        tracks = tracks,
        sectionTitle = I18n.t("Songs"),
        isLoading = isLoading,
        canSave = appState.activeSource.can("savePlaylist") && loaded != null,
        isSaved = isSaved,
        onToggleSave = {
            scope.launch { isSaved = appState.toggleSavePlaylist(null, display, isSaved) }
        },
        appState = appState,
        onBack = onBack,
        onNavigate = onNavigate,
        onOpenNowPlaying = onOpenNowPlaying
    )
}

@Composable
fun ShowDetailScreen(
    show: Show,
    appState: AppState,
    onBack: () -> Unit,
    onNavigate: (TVRoute) -> Unit,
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
        description = display.description,
        coverUrl = display.imageUrl,
        tracks = episodes,
        sectionTitle = "节目",
        isLoading = isLoading,
        appState = appState,
        onBack = onBack,
        onNavigate = onNavigate,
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
    onNavigate: (TVRoute) -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    LaunchedEffect(tracks) {
        if (tracks.isNotEmpty()) {
            appState.checkLikes(tracks)
        }
    }
    SimpleCollectionDetail(
        tag = tag.ifBlank { I18n.t("Playlist") },
        title = title,
        subtitle = listOfNotNull(subtitle?.takeIf { it.isNotBlank() }, formatCollectionStats(tracks)).joinToString(" · "),
        coverUrl = tracks.firstOrNull()?.album?.imageUrl,
        tracks = tracks,
        sectionTitle = I18n.t("Songs"),
        appState = appState,
        onBack = onBack,
        onNavigate = onNavigate,
        onOpenNowPlaying = onOpenNowPlaying
    )
}

private fun formatCollectionStats(tracks: List<Track>): String? {
    if (tracks.isEmpty()) return null
    val totalMin = (tracks.sumOf { it.durationSeconds } / 60.0).roundToInt()
    return if (totalMin > 0) "${tracks.size} 首 · $totalMin 分钟" else "${tracks.size} 首"
}

/**
 * 首页「发现」二级浏览页（方案 A：无左上角关闭按钮）。
 */
@OptIn(ExperimentalComposeUiApi::class)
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
    val likedMap by appState.likedMap.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val playAllFocus = remember { FocusRequester() }
    val firstCardFocus = remember { FocusRequester() }
    val emptyCloseFocus = remember { FocusRequester() }
    val miniPillFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var menuTrack by remember { mutableStateOf<Pair<List<Track>, Int>?>(null) }

    LaunchedEffect(pageId) {
        isLoading = true
        val loaded = appState.loadBrowsePage(pageId)
        browse = loaded
        isLoading = false
        val allTracks = loaded?.sections.orEmpty().flatMap { it.tracks.orEmpty() }
        if (allTracks.isNotEmpty()) {
            launch { appState.checkLikes(allTracks) }
        }
    }

    val sections = browse?.sections.orEmpty().filterNot { it.isEmpty }
    val singleTracks = sections.singleOrNull()?.let { sec ->
        val onlyTracks = sec.links.isNullOrEmpty() && sec.playlists.isNullOrEmpty() &&
            sec.albums.isNullOrEmpty() && sec.artists.isNullOrEmpty() && sec.shows.isNullOrEmpty()
        if (onlyTracks) sec.tracks?.takeIf { it.isNotEmpty() } else null
    }
    val firstGridSectionIdx = remember(sections) {
        sections.indexOfFirst { sec ->
            !sec.playlists.isNullOrEmpty() || !sec.albums.isNullOrEmpty() ||
                !sec.artists.isNullOrEmpty() || !sec.links.isNullOrEmpty()
        }
    }
    LaunchedEffect(isLoading, singleTracks != null, firstGridSectionIdx, sections.isEmpty()) {
        if (!isLoading) {
            runCatching {
                when {
                    !singleTracks.isNullOrEmpty() -> playAllFocus.requestFocus()
                    firstGridSectionIdx >= 0 -> firstCardFocus.requestFocus()
                    sections.isEmpty() -> emptyCloseFocus.requestFocus()
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        TVAmbientBackdrop(
            artworkUrl = browse?.imageUrl ?: singleTracks?.firstOrNull()?.album?.imageUrl ?: currentTrack?.album?.imageUrl,
            accentPreset = settings.accentPreset,
            intensity = 0.88f
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 24.dp, bottom = TVDesign.BottomInset),
            verticalArrangement = Arrangement.spacedBy(TVDesign.SectionSpacing)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TVDesign.HorizontalInset),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        browse?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!singleTracks.isNullOrEmpty()) {
                        TVActionPillButton(
                            title = I18n.t("Play All"),
                            icon = TVIcons.PlayFill,
                            prominent = true,
                            accent = accent,
                            modifier = Modifier.focusRequester(playAllFocus)
                        ) {
                            appState.player.playQueue(singleTracks, 0)
                            onOpenNowPlaying()
                        }
                        TVActionPillButton(I18n.t("Shuffle"), TVIcons.Shuffle, prominent = false, accent = accent) {
                            appState.player.playShuffled(singleTracks)
                            onOpenNowPlaying()
                        }
                    } else {
                        currentTrack?.let { cur ->
                            TVNowPlayingMiniPill(
                                cur,
                                isPlaying,
                                accent,
                                modifier = Modifier
                                    .focusRequester(miniPillFocus)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                        // 仅当网格在首分区时才安全指向 firstCardFocus，防首屏纯曲目时未挂载崩溃
                                        if (firstGridSectionIdx == 0) down = firstCardFocus
                                    },
                                onClick = onOpenNowPlaying
                            )
                        }
                    }
                }
            }
            if (isLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(36.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accent)
                    }
                }
            } else if (sections.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = TVDesign.HorizontalInset, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TVEmptyStateCard(
                            icon = TVIcons.SquareGrid2x2Fill,
                            title = I18n.t("Nothing here yet"),
                            subtitle = "暂时没有可浏览的内容",
                            accent = accent
                        )
                        TVActionPillButton(
                            title = I18n.t("Close"),
                            prominent = false,
                            accent = accent,
                            modifier = Modifier.focusRequester(emptyCloseFocus),
                            onClick = onBack
                        )
                    }
                }
            } else {
                sections.forEachIndexed { idx, sec ->
                    val hasGridContent = !sec.playlists.isNullOrEmpty() || !sec.albums.isNullOrEmpty() ||
                        !sec.artists.isNullOrEmpty() || !sec.links.isNullOrEmpty()
                    if (!hasGridContent) {
                        item(key = "bp-$idx-${sec.title.orEmpty()}") {
                            BrowseSectionBlock(
                                section = sec,
                                currentTrackKey = currentTrack?.compositeKey,
                                isPlaying = isPlaying,
                                accent = accent,
                                likedKeys = likedMap,
                                onTrackLongClick = { list, i -> menuTrack = list to i },
                                onPlayTracks = { list, i ->
                                    appState.player.playQueue(list, i)
                                    onOpenNowPlaying()
                                },
                                onNavigate = onNavigate
                            )
                        }
                    } else {
                        if (!sec.title.isNullOrBlank()) {
                            val totalInSec = (sec.playlists?.size ?: 0) + (sec.albums?.size ?: 0) +
                                (sec.artists?.size ?: 0) + (sec.shows?.size ?: 0) +
                                (sec.stations?.size ?: 0) + (sec.links?.size ?: 0) + (sec.tracks?.size ?: 0)
                            val titleWithCount = if (sections.size == 1 && totalInSec > 0) "${sec.title.orEmpty()} · $totalInSec" else sec.title.orEmpty()
                            item(key = "bp-hdr-$idx-${sec.title.orEmpty()}") {
                                TVSectionHeader(title = titleWithCount, subtitle = sec.subtitle)
                            }
                        }
                        var firstAssigned = (idx != firstGridSectionIdx)
                        val cardSz = TVDesign.GridCardSize
                        sec.playlists?.takeIf { it.isNotEmpty() }?.chunked(5)?.forEachIndexed { rIdx, row ->
                            val assignInRow = !firstAssigned && rIdx == 0
                            if (assignInRow) firstAssigned = true
                            item(key = "bp-pl-$idx-$rIdx-${row.first().id}") {
                                Row(
                                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    row.forEachIndexed { cIdx, pl ->
                                        val mod = if (assignInRow && cIdx == 0) Modifier.focusRequester(firstCardFocus) else Modifier
                                        TVPlaylistPosterCard(pl.name, pl.owner, pl.imageUrl, size = cardSz, modifier = mod) {
                                            onNavigate(TVRoute.PlaylistDetail(pl))
                                        }
                                    }
                                }
                            }
                        }
                        sec.albums?.takeIf { it.isNotEmpty() }?.chunked(5)?.forEachIndexed { rIdx, row ->
                            val assignInRow = !firstAssigned && rIdx == 0
                            if (assignInRow) firstAssigned = true
                            item(key = "bp-alb-$idx-$rIdx-${row.first().id}") {
                                Row(
                                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    row.forEachIndexed { cIdx, alb ->
                                        val mod = if (assignInRow && cIdx == 0) Modifier.focusRequester(firstCardFocus) else Modifier
                                        TVPosterCard(alb.name, alb.artistNames, alb.imageUrl, size = cardSz, modifier = mod) {
                                            onNavigate(TVRoute.AlbumDetail(alb))
                                        }
                                    }
                                }
                            }
                        }
                        sec.artists?.takeIf { it.isNotEmpty() }?.chunked(5)?.forEachIndexed { rIdx, row ->
                            val assignInRow = !firstAssigned && rIdx == 0
                            if (assignInRow) firstAssigned = true
                            item(key = "bp-art-$idx-$rIdx-${row.first().id}") {
                                Row(
                                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    row.forEachIndexed { cIdx, art ->
                                        val mod = if (assignInRow && cIdx == 0) Modifier.focusRequester(firstCardFocus) else Modifier
                                        TVPosterCard(art.name, null, art.imageUrl, size = cardSz, circular = true, modifier = mod) {
                                            onNavigate(TVRoute.ArtistDetail(art))
                                        }
                                    }
                                }
                            }
                        }
                        sec.shows?.takeIf { it.isNotEmpty() }?.chunked(5)?.forEachIndexed { rIdx, row ->
                            val assignInRow = !firstAssigned && rIdx == 0
                            if (assignInRow) firstAssigned = true
                            item(key = "bp-sh-$idx-$rIdx-${row.first().id}") {
                                Row(
                                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    row.forEachIndexed { cIdx, sh ->
                                        val mod = if (assignInRow && cIdx == 0) Modifier.focusRequester(firstCardFocus) else Modifier
                                        TVPosterCard(sh.name, sh.publisher, sh.imageUrl, size = cardSz, modifier = mod) {
                                            onNavigate(TVRoute.ShowDetail(sh))
                                        }
                                    }
                                }
                            }
                        }
                        sec.stations?.takeIf { it.isNotEmpty() }?.chunked(5)?.forEachIndexed { rIdx, row ->
                            val assignInRow = !firstAssigned && rIdx == 0
                            if (assignInRow) firstAssigned = true
                            item(key = "bp-st-$idx-$rIdx-${row.first().id}") {
                                Row(
                                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    row.forEachIndexed { cIdx, st ->
                                        val mod = if (assignInRow && cIdx == 0) Modifier.focusRequester(firstCardFocus) else Modifier
                                        com.mojieniko.mygomusic.tv.ui.components.TVStationPosterCard(
                                            title = st.name,
                                            subtitle = st.description,
                                            imageUrl = st.imageUrl,
                                            size = cardSz,
                                            modifier = mod
                                        ) {
                                            onNavigate(TVRoute.BrowsePage(st.id, st.name))
                                        }
                                    }
                                }
                            }
                        }
                        sec.links?.takeIf { it.isNotEmpty() }?.chunked(5)?.forEachIndexed { rIdx, row ->
                            val assignInRow = !firstAssigned && rIdx == 0
                            if (assignInRow) firstAssigned = true
                            item(key = "bp-lnk-$idx-$rIdx-${row.first().page}-${row.first().title}") {
                                Row(
                                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    row.forEachIndexed { cIdx, link ->
                                        val mod = if (assignInRow && cIdx == 0) Modifier.focusRequester(firstCardFocus) else Modifier
                                        val openLink = {
                                            if (link.page.isNotBlank()) {
                                                onNavigate(TVRoute.BrowsePage(link.page, link.title))
                                            }
                                        }
                                        if (!link.imageUrl.isNullOrBlank()) {
                                            TVPosterCard(link.title, link.subtitle, link.imageUrl, size = cardSz, modifier = mod, onClick = openLink)
                                        } else {
                                            val spec = remember(link.title, link.subtitle) {
                                                TVIcons.resolveThemeArtwork(link.title, link.subtitle)
                                            }
                                            com.mojieniko.mygomusic.tv.ui.components.TVGradientPosterCard(
                                                title = link.title,
                                                subtitle = link.subtitle,
                                                tag = spec.tag,
                                                icon = spec.icon,
                                                paletteIndex = spec.paletteIndex,
                                                size = cardSz,
                                                modifier = mod,
                                                onClick = openLink
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        sec.tracks?.takeIf { it.isNotEmpty() }?.let { list ->
                            itemsIndexed(
                                list.chunked(2),
                                key = { rIdx, pair -> "bp-tr-$idx-$rIdx-${pair.first().compositeKey}" }
                            ) { rIdx, pair ->
                                Row(
                                    modifier = Modifier.padding(horizontal = TVDesign.HorizontalInset),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    pair.forEachIndexed { cIdx, tr ->
                                        val realIdx = rIdx * 2 + cIdx
                                        Box(modifier = Modifier.weight(1f)) {
                                            TVTrackRow(
                                                track = tr,
                                                isCurrent = tr.compositeKey == currentTrack?.compositeKey,
                                                isPlaying = isPlaying,
                                                isLiked = likedMap[tr.compositeKey] == true,
                                                accent = accent,
                                                onLongClick = { menuTrack = list to realIdx },
                                                onClick = {
                                                    appState.player.playQueue(list, realIdx)
                                                    onOpenNowPlaying()
                                                }
                                            )
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    menuTrack?.let { (list, idx) ->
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
                onDismiss = { menuTrack = null }
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SimpleCollectionDetail(
    tag: String,
    title: String,
    subtitle: String,
    description: String? = null,
    coverUrl: String?,
    tracks: List<Track>,
    sectionTitle: String = I18n.t("Songs"),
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
    val emptyActionFocus = remember { FocusRequester() }
    val miniPillFocus = remember { FocusRequester() }
    val artistLinkFocus = remember { FocusRequester() }
    val rightMostActionFocus = remember { FocusRequester() }
    val hasSaveBtn = canSave && onToggleSave != null
    val hasActionRow = tracks.isNotEmpty() || hasSaveBtn
    val scope = rememberCoroutineScope()
    var menuTarget by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(isLoading, tracks.isNotEmpty()) {
        if (!isLoading) {
            runCatching {
                if (tracks.isNotEmpty()) playAllFocus.requestFocus()
                else emptyActionFocus.requestFocus()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 整页专属专辑/歌单封面氛围底幕
        TVAmbientBackdrop(
            artworkUrl = coverUrl,
            accentPreset = settings.accentPreset,
            intensity = 0.94f
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = TVDesign.HorizontalInset, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    // 专辑/歌单封面背光严格对标 Apple tvOS 使用主题强调色 accent
                    Box(modifier = Modifier.size(236.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.24f), Color.Transparent)),
                                radius = size.minDimension * 0.54f
                            )
                        }
                        TVArtworkImage(
                            coverUrl,
                            size = 212.dp,
                            cornerRadius = 16.dp,
                            modifier = Modifier
                                .shadow(26.dp, RoundedCornerShape(16.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        // 顶行 Tag 与迷你播放胶囊并排，彻底杜绝长标题撞车重叠
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                tag,
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 11.dp, vertical = 4.dp)
                            )
                            currentTrack?.let { cur ->
                                val emptyMounted = !isLoading && tracks.isEmpty()
                                val pillLeftTarget = when {
                                    headerArtistLink != null -> artistLinkFocus
                                    hasActionRow -> rightMostActionFocus
                                    emptyMounted -> emptyActionFocus
                                    else -> FocusRequester.Cancel
                                }
                                val pillDownTarget = when {
                                    hasActionRow -> rightMostActionFocus
                                    headerArtistLink != null -> artistLinkFocus
                                    emptyMounted -> emptyActionFocus
                                    else -> FocusRequester.Cancel
                                }
                                TVNowPlayingMiniPill(
                                    cur,
                                    isPlaying,
                                    accent,
                                    modifier = Modifier
                                        .focusRequester(miniPillFocus)
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            right = FocusRequester.Cancel
                                            left = pillLeftTarget
                                            down = pillDownTarget
                                        },
                                    onClick = onOpenNowPlaying
                                )
                            }
                        }
                        Text(
                            title,
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 36.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (headerArtistLink != null) {
                            TVMetadataLinkPill(
                                title = headerArtistLink.first,
                                icon = TVIcons.PersonFill,
                                tint = accent,
                                compact = false,
                                modifier = Modifier
                                    .focusRequester(artistLinkFocus)
                                    .focusProperties {
                                        left = FocusRequester.Cancel
                                        up = FocusRequester.Cancel
                                        right = if (currentTrack != null) miniPillFocus else FocusRequester.Cancel
                                    },
                                onClick = headerArtistLink.second
                            )
                        }
                            if (subtitle.isNotBlank()) {
                                Text(subtitle, color = Color.White.copy(alpha = 0.68f), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            }
                            if (!description.isNullOrBlank()) {
                                Text(description, color = Color.White.copy(alpha = 0.58f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (hasActionRow) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                                    if (tracks.isNotEmpty()) {
                                        TVActionPillButton(
                                            title = I18n.t("Play All"),
                                            icon = TVIcons.PlayFill,
                                            prominent = true,
                                            accent = accent,
                                            modifier = Modifier
                                                .focusRequester(playAllFocus)
                                                .focusProperties {
                                                    up = if (headerArtistLink != null) artistLinkFocus else FocusRequester.Cancel
                                                }
                                        ) {
                                            appState.player.playQueue(tracks, 0)
                                            onOpenNowPlaying()
                                        }
                                        TVActionPillButton(
                                            I18n.t("Shuffle"),
                                            TVIcons.Shuffle,
                                            prominent = false,
                                            accent = accent,
                                            modifier = (if (!hasSaveBtn) Modifier.focusRequester(rightMostActionFocus) else Modifier)
                                                .focusProperties {
                                                    when {
                                                        headerArtistLink != null -> {
                                                            up = artistLinkFocus
                                                            if (!hasSaveBtn && currentTrack != null) right = miniPillFocus
                                                        }
                                                        !hasSaveBtn && currentTrack != null -> {
                                                            up = miniPillFocus
                                                            right = miniPillFocus
                                                        }
                                                        else -> up = FocusRequester.Cancel
                                                    }
                                                }
                                        ) {
                                            appState.player.playShuffled(tracks)
                                            onOpenNowPlaying()
                                        }
                                    }
                                    if (hasSaveBtn) {
                                        TVActionPillButton(
                                            title = if (isSaved) I18n.t("Saved") else I18n.tc("Save", "library"),
                                            icon = if (isSaved) TVIcons.HeartFill else TVIcons.Heart,
                                            prominent = false,
                                            accent = accent,
                                            modifier = Modifier
                                                .focusRequester(rightMostActionFocus)
                                                .focusProperties {
                                                    when {
                                                        headerArtistLink != null -> {
                                                            up = artistLinkFocus
                                                            if (currentTrack != null) right = miniPillFocus
                                                        }
                                                        currentTrack != null -> {
                                                            up = miniPillFocus
                                                            right = miniPillFocus
                                                        }
                                                        else -> up = FocusRequester.Cancel
                                                    }
                                                },
                                            onClick = { onToggleSave?.invoke() }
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
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TVEmptyStateCard(
                            icon = TVIcons.PlayFill,
                            title = I18n.t("Nothing here yet"),
                            subtitle = "当前列表暂时没有可播放曲目",
                            accent = accent
                        )
                        TVActionPillButton(
                            title = I18n.t("Close"),
                            prominent = false,
                            accent = accent,
                            modifier = Modifier.focusRequester(emptyActionFocus),
                            onClick = onBack
                        )
                    }
                }
            } else {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Text(sectionTitle, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("· ${tracks.size}", color = Color.White.copy(alpha = 0.52f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                itemsIndexed(tracks, key = { idx, tr -> "col-$idx-${tr.compositeKey}" }) { idx, tr ->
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
                onSelectArtist = onNavigate?.let { nav -> { ar -> nav(TVRoute.ArtistDetail(ar, tr.source)) } },
                onDismiss = { menuTarget = null }
            )
        }
    }
}
