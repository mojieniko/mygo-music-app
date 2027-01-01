@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.mojieniko.mygomusic.mobile.ui.signin

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Message
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.SignInPrompt
import com.mojieniko.mygomusic.tv.core.model.WebSignInRequest
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.delay
import kotlin.io.encoding.Base64

/**
 * 原生 Chrome WebView 登录弹窗：
 * - 对齐 iOS 端 `until` 语义（全部必需 Cookie 均非空时自动完成）；
 * - 800ms 主动轮询 CookieManager，兼容 SPA / AJAX 无整页刷新登录流程；
 * - 支持 `target="_blank"` OAuth 弹窗同页接管、加载进度条、刷新与主文档错误提示。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MobileWebSignInDialog(
    request: WebSignInRequest,
    onCompleteCookie: (String) -> Unit,
    onCancel: () -> Unit
) {
    val colors = LocalMobileColors.current
    var completed by remember(request.id) { mutableStateOf(false) }
    var currentUrl by remember(request.id) { mutableStateOf<String?>(request.url) }
    var webViewRef by remember(request.id) { mutableStateOf<WebView?>(null) }
    var loadProgress by remember(request.id) { mutableIntStateOf(0) }
    var loadError by remember(request.id) { mutableStateOf<String?>(null) }

    fun tryFinish(urlToCheck: String?) {
        if (completed) return
        val cm = CookieManager.getInstance()
        val cookieHeader = collectMatchingCookies(request, cm, urlToCheck) ?: return
        if (matchesWebSignInUntil(request.until, cookieHeader)) {
            completed = true
            cm.flush()
            onCompleteCookie(cookieHeader)
        }
    }

    LaunchedEffect(request.id) {
        while (!completed) {
            delay(800L)
            tryFinish(currentUrl)
        }
    }

    DisposableEffect(request.id) {
        onDispose {
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        SideEffect {
            val win = (view.parent as? DialogWindowProvider)?.window
            if (win != null) {
                val ctrl = WindowCompat.getInsetsController(win, view)
                ctrl.isAppearanceLightStatusBars = !colors.isDark
                ctrl.isAppearanceLightNavigationBars = !colors.isDark
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCancel) {
                    Icon(
                        imageVector = TVIcons.Xmark,
                        contentDescription = I18n.t("Cancel"),
                        tint = colors.textPrimary
                    )
                }
                Text(
                    text = request.pluginName?.takeIf { it.isNotBlank() } ?: I18n.t("Sign In"),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(
                    onClick = {
                        loadError = null
                        webViewRef?.reload()
                    }
                ) {
                    Icon(
                        imageVector = TVIcons.ArrowClockwise,
                        contentDescription = I18n.t("Refresh"),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = colors.accent,
                    trackColor = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }

            if (!loadError.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.danger.copy(alpha = 0.14f))
                        .clickable {
                            loadError = null
                            webViewRef?.reload()
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        color = colors.danger,
                        fontSize = 12.5.sp,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    )
                    Text(
                        text = I18n.t("Retry"),
                        color = colors.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        webViewRef = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.setSupportMultipleWindows(true)
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        request.userAgent?.takeIf { it.isNotBlank() }?.let { ua ->
                            settings.userAgentString = ua
                        }
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val popup = WebView(context).apply {
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            popupView: WebView?,
                                            req: WebResourceRequest?
                                        ): Boolean {
                                            val target = req?.url?.toString()
                                            if (!target.isNullOrBlank()) {
                                                currentUrl = target
                                                webViewRef?.loadUrl(target)
                                                tryFinish(target)
                                            }
                                            popupView?.destroy()
                                            return true
                                        }
                                    }
                                }
                                transport.webView = popup
                                resultMsg.sendToTarget()
                                return true
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                loadError = null
                                currentUrl = url
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                resourceRequest: WebResourceRequest?
                            ): Boolean {
                                val nextUrl = resourceRequest?.url?.toString()
                                currentUrl = nextUrl
                                tryFinish(nextUrl)
                                return false
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                currentUrl = url
                                tryFinish(url)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                super.onReceivedError(view, request, error)
                                if (request?.isForMainFrame == true) {
                                    loadError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                        ?: "页面加载失败，点击重试"
                                }
                            }
                        }
                        loadUrl(request.url)
                    }
                }
            )
        }
    }
}

/**
 * 扫码 / 外链登录提示弹窗（对齐 Apple iOS 26 `SignInDialogSheetView`）：
 * - 完整呈现准备中转圈、二维码（远程图片直链 / data:image base64 / ZXing 扫码网页编码）与错误重试；
 * - 对 HTTP/HTTPS 扫码网页补充「在浏览器中打开登录链接」与「复制登录链接」便捷入口。
 */
@Composable
fun MobileQRSignInDialog(
    sourceName: String,
    prompt: SignInPrompt?,
    isSigningIn: Boolean,
    signInError: String?,
    externalAuthUrl: String?,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onCopyFeedback: (String) -> Unit = {}
) {
    val colors = LocalMobileColors.current
    val context = LocalContext.current
    val qrRaw = prompt?.qr?.trim().orEmpty().ifEmpty { externalAuthUrl?.trim().orEmpty() }
    val isRemoteImage = remember(qrRaw) { isDirectQRImageUrl(qrRaw) }
    var remoteImageFailed by remember(qrRaw) { mutableStateOf(false) }
    val decodedDataUri = remember(qrRaw, isRemoteImage) {
        if (isRemoteImage || qrRaw.isEmpty()) null
        else decodeQRCodeDataUri(qrRaw)?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }
    val generatedBitmap = remember(qrRaw, isRemoteImage, remoteImageFailed, decodedDataUri) {
        if (qrRaw.isEmpty() || decodedDataUri != null || (isRemoteImage && !remoteImageFailed)) null
        else generateQrBitmap(qrRaw, 512)
    }
    val isHttpLoginPage = remember(qrRaw, isRemoteImage) {
        val lower = qrRaw.lowercase()
        !isRemoteImage && (lower.startsWith("http://") || lower.startsWith("https://"))
    }
    val titleText = remember(sourceName) {
        if (sourceName.isNotBlank()) "${I18n.t("Sign In")} · $sourceName" else I18n.t("Sign In")
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.elevatedSurface)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = titleText,
                color = colors.textPrimary,
                fontSize = 18.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(16.dp))

            when {
                qrRaw.isNotEmpty() -> {
                    Box(
                        modifier = Modifier
                            .size(210.dp)
                            .shadow(8.dp, RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isRemoteImage && !remoteImageFailed -> {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(qrRaw)
                                        .size(512)
                                        .build(),
                                    imageLoader = remember(context) { ArtworkLoader.get(context) },
                                    contentDescription = "QR Code",
                                    contentScale = ContentScale.Fit,
                                    onError = { remoteImageFailed = true },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            decodedDataUri != null -> {
                                Image(
                                    bitmap = decodedDataUri.asImageBitmap(),
                                    contentDescription = "QR Code",
                                    contentScale = ContentScale.Fit,
                                    filterQuality = FilterQuality.None,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            generatedBitmap != null -> {
                                Image(
                                    bitmap = generatedBitmap.asImageBitmap(),
                                    contentDescription = "QR Code",
                                    contentScale = ContentScale.Fit,
                                    filterQuality = FilterQuality.None,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> {
                                Text(
                                    text = "二维码加载失败",
                                    color = Color.DarkGray,
                                    fontSize = 12.5.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
                isSigningIn -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }

            val messageText = prompt?.text?.takeIf { it.isNotBlank() }
                ?: if (isSigningIn) I18n.t("Preparing sign-in…") else null
            if (!messageText.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = messageText,
                    color = colors.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
            }

            if (isHttpLoginPage) {
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.accent.copy(alpha = 0.14f))
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(qrRaw))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = I18n.t("Open Sign-In Link in Browser"),
                            color = colors.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = I18n.t("Copy Sign-In Link"),
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Sign-In URL", qrRaw))
                                onCopyFeedback(I18n.t("Link copied"))
                            }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            if (!signInError.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.danger.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = signInError,
                        color = colors.danger,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.glassSurface)
                ) {
                    Text(I18n.t("Cancel"), color = colors.textPrimary)
                }
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                ) {
                    Text(if (!signInError.isNullOrBlank()) I18n.t("Retry") else I18n.t("Refresh"))
                }
            }
        }
    }
}

private fun collectMatchingCookies(
    request: WebSignInRequest,
    cookieManager: CookieManager,
    currentUrl: String?
): String? {
    val urlsToCheck = buildList {
        val host = request.cookiesOf.trim()
        if (host.isNotEmpty()) {
            add(if (host.startsWith("http")) host else "https://$host/")
        }
        if (!currentUrl.isNullOrBlank()) add(currentUrl)
        add(request.url)
    }.distinct()
    val pairs = LinkedHashMap<String, String>()
    for (u in urlsToCheck) {
        val raw = cookieManager.getCookie(u) ?: continue
        raw.split(';').forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) {
                val k = part.substring(0, eq).trim()
                val v = part.substring(eq + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) pairs[k] = v
            }
        }
    }
    return if (pairs.isEmpty()) null else pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

/**
 * 严格对齐 iOS 端 `webSignIn.until` 语义：
 * `until` 非空，且其中每一个 Cookie 名称在 `cookieHeader` 中均存在非空值。
 */
fun matchesWebSignInUntil(until: List<String>, cookieHeader: String): Boolean {
    val required = until.map { it.trim() }.filter { it.isNotEmpty() }
    if (required.isEmpty()) return false
    val cookieMap = LinkedHashMap<String, String>()
    cookieHeader.split(';').forEach { part ->
        val eq = part.indexOf('=')
        if (eq > 0) {
            val k = part.substring(0, eq).trim()
            val v = part.substring(eq + 1).trim()
            if (k.isNotEmpty() && v.isNotEmpty()) cookieMap[k] = v
        }
    }
    return required.all { !cookieMap[it].isNullOrEmpty() }
}

/**
 * 判断字符串是否为远程二维码图片直链（而非需 ZXing 编码的扫码授权网页 URL）。
 * 严格按去掉 `?query` 和 `#fragment` 后的路径后缀判断，避免误伤酷狗/B站等含 `qrcode` 的网页链接。
 */
internal fun isDirectQRImageUrl(content: String): Boolean {
    val trimmed = content.trim()
    if (!trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true)
    ) return false
    val path = trimmed.substringBefore('#').substringBefore('?').lowercase()
    return path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
        path.endsWith(".webp") || path.endsWith(".gif")
}

internal fun decodeQRCodeDataUri(content: String): ByteArray? {
    val trimmed = content.trim()
    if (!trimmed.startsWith("data:image/", ignoreCase = true)) return null
    val comma = trimmed.indexOf(',')
    if (comma <= 0 || comma >= trimmed.lastIndex) return null
    val b64 = trimmed.substring(comma + 1).replace(Regex("\\s+"), "")
    if (b64.isEmpty()) return null
    return runCatching { Base64.Default.decode(b64) }.getOrNull()?.takeIf { it.isNotEmpty() }
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    for (y in 0 until sizePx) {
        for (x in 0 until sizePx) {
            bmp.setPixel(
                x,
                y,
                if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            )
        }
    }
    bmp
}.getOrNull()
