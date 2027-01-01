package com.mojieniko.mygomusic.tv.companion

import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.SavedPlaybackSession
import com.mojieniko.mygomusic.tv.core.model.WebSignInRequest
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import com.mojieniko.mygomusic.tv.core.plugin.QuickJSPluginSource
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.withCharset
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.options
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Request
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URI
import java.net.URLDecoder
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TVCompanionStatus(
    val isRunning: Boolean = false,
    val hostIP: String = "127.0.0.1",
    val port: Int = 0,
    val token: String = "",
    val lastError: String? = null
) {
    val baseURLString: String
        get() = if (isRunning && port > 0 && token.isNotEmpty()) "http://$hostIP:$port/$token" else ""
}

interface TVCompanionDelegate {
    val deviceName: String
    val pluginsDir: File
    val pluginDataDir: File
    val sessionFile: File
    fun buildStatusJson(): JsonObject
    fun controlPlayer(action: String): Boolean
    fun switchSource(sourceId: String): Boolean
    fun togglePlugin(pluginId: String, enabled: Boolean)
    suspend fun installPluginFromGitHub(repo: String): Result<Unit>
    suspend fun importPluginZip(bytes: ByteArray, fileName: String): Result<Unit>
    fun savePluginSettings(pluginId: String, values: Map<String, String>): Result<Unit>
    fun startSignIn(pluginId: String)
    fun completeWebSignIn(cookie: String, requestId: String?)
    fun cancelWebSignIn(requestId: String?)
    fun clearExternalAuthUrl()
    fun importLocalAudio(bytes: ByteArray, fileName: String): Result<String>
    fun currentSettings(): com.mojieniko.mygomusic.tv.core.model.AppSettings
    fun applySettings(settings: com.mojieniko.mygomusic.tv.core.model.AppSettings)
    fun reloadPlugins()
    fun restoreSession(session: SavedPlaybackSession)
    fun showToast(message: String)
}

/**
 * 基于 Ktor CIO 的局域网手机伴侣 HTTP/1.1 服务（与 Apple 端 `TVCompanionServer.swift` 100% 协议互通）。
 */
class TVCompanionServer(
    private val delegate: TVCompanionDelegate,
    private val nsdService: TVCompanionNsdService? = null
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val htmlUtf8 = ContentType.Text.Html.withCharset(Charsets.UTF_8)
    private val jsonUtf8 = ContentType.Application.Json.withCharset(Charsets.UTF_8)
    private var engine: EmbeddedServer<*, *>? = null

    private val _status = MutableStateFlow(TVCompanionStatus())
    val status: StateFlow<TVCompanionStatus> = _status.asStateFlow()

    private val _lastEventMessage = MutableStateFlow("")
    val lastEventMessage: StateFlow<String> = _lastEventMessage.asStateFlow()

    private val faviconSvg =
        """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><rect width="64" height="64" rx="16" fill="#fa2d48"/><path d="M44 18v22.5a6.5 6.5 0 1 1-4-6V24.5l-14 3.5v16.5a6.5 6.5 0 1 1-4-6V23l22-5z" fill="#fff"/></svg>""".toByteArray()

    @Synchronized
    fun start(preferredPort: Int = 8790, customToken: String? = null): Boolean {
        if (engine != null && _status.value.isRunning) {
            refreshHostIP()
            return true
        }
        stop()

        val token = customToken?.trim()?.takeIf { it.isNotEmpty() } ?: makeRandomToken()
        val ports = if (preferredPort == 0) listOf(0) else (preferredPort..minOf(65534, preferredPort + 20)).toList()
        var lastError: String? = null

        for (candidate in ports) {
            try {
                val srv = embeddedServer(CIO, host = "0.0.0.0", port = candidate) {
                    routing {
                        options("{...}") {
                            call.response.header(HttpHeaders.AccessControlAllowOrigin, "*")
                            call.response.header(HttpHeaders.AccessControlAllowMethods, "GET, POST, HEAD, OPTIONS")
                            call.response.header(HttpHeaders.AccessControlAllowHeaders, "Content-Type, X-File-Name")
                            call.respondText("", status = HttpStatusCode.NoContent)
                        }
                        get("/favicon.ico") {
                            call.respondBytes(faviconSvg, ContentType.Image.SVG)
                        }
                        get("/") {
                            call.respondText(pairingEntryHtml(invalid = false), htmlUtf8)
                        }
                        route("/{token}/{...}") {
                            get {
                                val reqToken = call.parameters["token"].orEmpty()
                                val fullPath = call.request.path()
                                if (!reqToken.equals(token, ignoreCase = true)) {
                                    handleInvalidToken(call.request.httpMethod, fullPath) { status, ct, body ->
                                        call.respondText(body, ct, status)
                                    }
                                    return@get
                                }
                                val subPath = fullPath.removePrefix("/$reqToken").ifEmpty { "/" }
                                if (subPath == "/") {
                                    recordConnected()
                                    addCorsHeaders(call)
                                    call.respondText(companionHtml(token), htmlUtf8)
                                } else if (subPath == "/api/status") {
                                    addCorsHeaders(call)
                                    call.respondText(
                                        delegate.buildStatusJson().toString(),
                                        jsonUtf8
                                    )
                                } else {
                                    addCorsHeaders(call)
                                    call.respondText("""{"error":"Not found"}""", jsonUtf8, HttpStatusCode.NotFound)
                                }
                            }
                            head {
                                val reqToken = call.parameters["token"].orEmpty()
                                addCorsHeaders(call)
                                if (!reqToken.equals(token, ignoreCase = true)) {
                                    call.respondText("", status = HttpStatusCode.Forbidden)
                                } else {
                                    call.respondText("", htmlUtf8, HttpStatusCode.OK)
                                }
                            }
                            post {
                                val reqToken = call.parameters["token"].orEmpty()
                                val fullPath = call.request.path()
                                addCorsHeaders(call)
                                if (!reqToken.equals(token, ignoreCase = true)) {
                                    call.respondText("""{"error":"Invalid or missing companion token"}""", jsonUtf8, HttpStatusCode.Forbidden)
                                    return@post
                                }
                                val subPath = fullPath.removePrefix("/$reqToken").ifEmpty { "/" }
                                val (status, ct, body) = handlePostRoute(
                                    subPath = subPath,
                                    fileNameHeader = call.request.headers["X-File-Name"],
                                    receiveBytes = { call.receive<ByteArray>() },
                                    receiveText = { call.receiveText() }
                                )
                                call.respondText(body, ct, status)
                            }
                        }
                        get("/{token}") {
                            val reqToken = call.parameters["token"].orEmpty()
                            addCorsHeaders(call)
                            if (!reqToken.equals(token, ignoreCase = true)) {
                                call.respondText(pairingEntryHtml(invalid = true), htmlUtf8, HttpStatusCode.Forbidden)
                            } else {
                                recordConnected()
                                call.respondText(companionHtml(token), htmlUtf8)
                            }
                        }
                    }
                }
                srv.start(wait = false)
                engine = srv
                val hostIp = detectLanIPv4() ?: "127.0.0.1"
                val actualPort = candidate
                _status.value = TVCompanionStatus(true, hostIp, actualPort, token, null)
                if (actualPort > 0) nsdService?.register(actualPort)
                return true
            } catch (e: Exception) {
                lastError = e.message ?: "无法绑定端口 $candidate"
            }
        }
        _status.value = TVCompanionStatus(false, detectLanIPv4() ?: "127.0.0.1", 0, "", lastError)
        return false
    }

    fun ensureHealthy(preferredPort: Int = 8790): Boolean {
        if (engine != null && _status.value.isRunning) {
            refreshHostIP()
            return true
        }
        val savedToken = _status.value.token.takeIf { it.isNotEmpty() }
        return start(preferredPort, savedToken)
    }

    fun restartWithFreshToken(preferredPort: Int = 8790): Boolean {
        stop()
        return start(preferredPort, null)
    }

    @Synchronized
    fun stop() {
        nsdService?.unregister()
        runCatching { engine?.stop(200, 500) }
        engine = null
        _status.value = TVCompanionStatus(false, detectLanIPv4() ?: _status.value.hostIP, 0, "", null)
    }

    private fun refreshHostIP() {
        val latest = detectLanIPv4() ?: return
        val cur = _status.value
        if (latest != cur.hostIP) _status.value = cur.copy(hostIP = latest)
    }

    private fun recordConnected() {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _lastEventMessage.value = "手机伴侣已连接 · $time"
    }

    private fun addCorsHeaders(call: io.ktor.server.application.ApplicationCall) {
        call.response.header(HttpHeaders.AccessControlAllowOrigin, "*")
        call.response.header(HttpHeaders.CacheControl, "no-store")
    }

    private suspend fun handleInvalidToken(
        method: HttpMethod,
        path: String,
        respond: suspend (HttpStatusCode, ContentType, String) -> Unit
    ) {
        if (method == HttpMethod.Get && !path.contains("/api/", true)) {
            respond(HttpStatusCode.Forbidden, htmlUtf8, pairingEntryHtml(invalid = true))
        } else {
            respond(HttpStatusCode.Forbidden, jsonUtf8, """{"error":"Invalid or missing companion token"}""")
        }
    }

    private suspend inline fun <T> runOnMain(crossinline block: () -> T): T {
        val mainLooper = runCatching { android.os.Looper.getMainLooper() }.getOrNull()
        return if (mainLooper != null && android.os.Looper.myLooper() != mainLooper) {
            withContext(Dispatchers.Main.immediate) { block() }
        } else {
            block()
        }
    }

    private fun <T> runOnMainBlocking(block: () -> T): T {
        val mainLooper = runCatching { android.os.Looper.getMainLooper() }.getOrNull()
        return if (mainLooper != null && android.os.Looper.myLooper() != mainLooper) {
            runBlocking(Dispatchers.Main.immediate) { block() }
        } else {
            block()
        }
    }

    private suspend fun handlePostRoute(
        subPath: String,
        fileNameHeader: String?,
        receiveBytes: suspend () -> ByteArray,
        receiveText: suspend () -> String
    ): Triple<HttpStatusCode, ContentType, String> {
        return try {
            when (subPath) {
                "/api/player/control" -> {
                    val obj = json.parseToJsonElement(receiveText()).jsonObject
                    val action = obj["action"]?.jsonPrimitive?.content?.lowercase().orEmpty()
                    val playing = runOnMain { delegate.controlPlayer(action) }
                    okJson(buildJsonObject { put("ok", true); put("isPlaying", playing) })
                }
                "/api/sources/switch" -> {
                    val obj = json.parseToJsonElement(receiveText()).jsonObject
                    val sid = obj["sourceId"]?.jsonPrimitive?.content.orEmpty()
                    if (sid.isEmpty()) return errJson(HttpStatusCode.BadRequest, "Missing sourceId")
                    runOnMain { delegate.switchSource(sid) }
                    _lastEventMessage.value = "已通过手机伴侣切换音源：$sid"
                    okJson(buildJsonObject { put("ok", true); put("activeSourceId", sid) })
                }
                "/api/plugins/toggle" -> {
                    val obj = json.parseToJsonElement(receiveText()).jsonObject
                    val pid = obj["pluginId"]?.jsonPrimitive?.content.orEmpty()
                    val enabled = obj["enabled"]?.jsonPrimitive?.booleanOrNull ?: return errJson(HttpStatusCode.BadRequest, "Invalid enabled")
                    runOnMain { delegate.togglePlugin(pid, enabled) }
                    _lastEventMessage.value = if (enabled) "已启用插件：$pid" else "已禁用插件：$pid"
                    okJson(buildJsonObject { put("ok", true) })
                }
                "/api/plugins/install-github" -> {
                    val obj = json.parseToJsonElement(receiveText()).jsonObject
                    val repo = obj["repo"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (repo.isEmpty()) return errJson(HttpStatusCode.BadRequest, "Missing repo")
                    delegate.installPluginFromGitHub(repo)
                        .onSuccess {
                            _lastEventMessage.value = "已从 GitHub 安装插件：$repo"
                            return okJson(buildJsonObject { put("ok", true); put("repo", repo) })
                        }
                        .onFailure { return errJson(HttpStatusCode.BadRequest, it.message ?: "Install failed") }
                    okJson(buildJsonObject { put("ok", true) })
                }
                "/api/plugins/upload-zip" -> {
                    val bytes = receiveBytes()
                    if (bytes.isEmpty()) return errJson(HttpStatusCode.BadRequest, "Empty zip payload")
                    val name = fileNameHeader?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() } ?: "plugin.zip"
                    delegate.importPluginZip(bytes, name)
                        .onSuccess {
                            _lastEventMessage.value = "已导入 ZIP 插件：$name"
                            return okJson(buildJsonObject { put("ok", true); put("file", name) })
                        }
                        .onFailure { return errJson(HttpStatusCode.BadRequest, it.message ?: "Import failed") }
                    okJson(buildJsonObject { put("ok", true) })
                }
                "/api/plugins/settings" -> {
                    val obj = json.parseToJsonElement(receiveText()).jsonObject
                    val pid = obj["pluginId"]?.jsonPrimitive?.content.orEmpty()
                    val valuesObj = obj["values"]?.jsonObject ?: return errJson(HttpStatusCode.BadRequest, "Missing values")
                    val values = valuesObj.mapValues { it.value.jsonPrimitive.content }
                    delegate.savePluginSettings(pid, values)
                        .onSuccess { return okJson(buildJsonObject { put("ok", true) }) }
                        .onFailure { return errJson(HttpStatusCode.BadRequest, it.message ?: "Save failed") }
                    okJson(buildJsonObject { put("ok", true) })
                }
                "/api/signin/start" -> {
                    val obj = json.parseToJsonElement(receiveText()).jsonObject
                    val pid = obj["pluginId"]?.jsonPrimitive?.content.orEmpty()
                    runOnMain { delegate.startSignIn(pid) }
                    okJson(buildJsonObject { put("ok", true) })
                }
                "/api/signin/web-complete" -> {
                    val obj = json.parseToJsonElement(receiveText()).jsonObject
                    val cookie = obj["cookie"]?.jsonPrimitive?.content?.trim().orEmpty()
                    if (cookie.isEmpty()) return errJson(HttpStatusCode.BadRequest, "Cookie cannot be empty")
                    val reqId = obj["requestId"]?.jsonPrimitive?.content
                    runOnMain { delegate.completeWebSignIn(cookie, reqId) }
                    _lastEventMessage.value = "已通过手机伴侣完成网页 Cookie 登录"
                    okJson(buildJsonObject { put("ok", true) })
                }
                "/api/signin/web-cancel" -> {
                    val obj = runCatching { json.parseToJsonElement(receiveText()).jsonObject }.getOrNull()
                    runOnMain { delegate.cancelWebSignIn(obj?.get("requestId")?.jsonPrimitive?.content) }
                    okJson(buildJsonObject { put("ok", true) })
                }
                "/api/signin/redirect-relay" -> {
                    val obj = json.parseToJsonElement(receiveText()).jsonObject
                    val rawUrl = obj["url"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val uri = try { URI(rawUrl) } catch (_: Exception) { return errJson(HttpStatusCode.BadRequest, "Invalid URL") }
                    val host = uri.host?.lowercase().orEmpty()
                    if ((host != "127.0.0.1" && host != "localhost") || uri.port < 1024) {
                        return errJson(HttpStatusCode.BadRequest, "Only http://127.0.0.1:<port>=1024 redirect URLs are allowed")
                    }
                    val target = "http://127.0.0.1:${uri.port}${uri.rawPath ?: "/"}${uri.rawQuery?.let { "?$it" }.orEmpty()}"
                    val code = withContext(Dispatchers.IO) {
                        DualOkHttpFactory.lanDirectHttpClient.newCall(Request.Builder().url(target).build()).execute().use { it.code }
                    }
                    delegate.clearExternalAuthUrl()
                    _lastEventMessage.value = "已中继 OAuth 回调至端口 ${uri.port}"
                    okJson(buildJsonObject { put("ok", true); put("status", code) })
                }
                "/api/sync/import" -> {
                    val bytes = receiveBytes()
                    if (bytes.isEmpty()) return errJson(HttpStatusCode.BadRequest, "Empty sync payload")
                    if (bytes.size > TVCompanionSyncService.MAX_PAYLOAD_BYTES) {
                        return errJson(HttpStatusCode.PayloadTooLarge, "Sync payload exceeds 32 MB limit")
                    }
                    val payload = json.decodeFromString<TVCompanionSyncPayload>(bytes.toString(Charsets.UTF_8))
                    val report = TVCompanionSyncService.applyPayload(
                        payload = payload,
                        pluginsDir = delegate.pluginsDir,
                        pluginDataDir = delegate.pluginDataDir,
                        sessionFile = delegate.sessionFile,
                        currentSettings = delegate.currentSettings(),
                        onSettingsUpdated = { s -> runOnMainBlocking { delegate.applySettings(s) } },
                        onReloadPlugins = { runOnMainBlocking { delegate.reloadPlugins() } },
                        onSwitchSource = { sid -> runOnMainBlocking { delegate.switchSource(sid) } },
                        onRestoreSession = { sess -> runOnMainBlocking { delegate.restoreSession(sess) } }
                    )
                    val fromName = report.sourceDeviceName.ifEmpty { "iPhone" }
                    val msg = I18n.tf("Synced %d plugins and %d accounts from %s", report.syncedPluginIDs.size, report.syncedCredentialIDs.size, fromName)
                    _lastEventMessage.value = msg
                    delegate.showToast(msg)
                    Triple(HttpStatusCode.OK, jsonUtf8, json.encodeToString(report))
                }
                "/api/local/upload" -> {
                    val bytes = receiveBytes()
                    if (bytes.isEmpty()) return errJson(HttpStatusCode.BadRequest, "Empty audio payload")
                    val name = fileNameHeader?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() } ?: "track.mp3"
                    delegate.importLocalAudio(bytes, name)
                        .onSuccess { saved ->
                            _lastEventMessage.value = "已上传本地文件：$saved"
                            return okJson(buildJsonObject { put("ok", true); put("file", saved) })
                        }
                        .onFailure { return errJson(HttpStatusCode.BadRequest, it.message ?: "Upload failed") }
                    okJson(buildJsonObject { put("ok", true) })
                }
                else -> errJson(HttpStatusCode.NotFound, "Not found")
            }
        } catch (e: Exception) {
            errJson(HttpStatusCode.BadRequest, e.message ?: "Request failed")
        }
    }

    private fun okJson(obj: JsonObject) = Triple(HttpStatusCode.OK, jsonUtf8, obj.toString())
    private fun errJson(status: HttpStatusCode, msg: String) =
        Triple(status, jsonUtf8, buildJsonObject { put("error", msg) }.toString())

    companion object {
        private val TOKEN_CHARS = "abcdefghjkmnpqrstuvwxyz23456789".toCharArray()
        private val random = SecureRandom()

        fun makeRandomToken(): String =
            CharArray(8) { TOKEN_CHARS[random.nextInt(TOKEN_CHARS.size)] }.concatToString()

        fun detectLanIPv4(): String? {
            return try {
                val scored = mutableListOf<Pair<Int, String>>()
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                while (interfaces.hasMoreElements()) {
                    val nif = interfaces.nextElement()
                    if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
                    val name = nif.name.lowercase()
                    if (name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("docker") || name.startsWith("p2p")) continue
                    val addrs = nif.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr !is Inet4Address || addr.isLoopbackAddress || addr.isLinkLocalAddress) continue
                        val ip = addr.hostAddress ?: continue
                        var score = 0
                        if (name == "wlan0") score += 100
                        else if (name == "eth0") score += 95
                        else if (name.startsWith("wlan") || name.startsWith("eth")) score += 70
                        if (DualOkHttpFactory.isLocalOrLanHost(ip)) score += 50
                        scored.add(score to ip)
                    }
                }
                scored.maxByOrNull { it.first }?.second
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun pairingEntryHtml(invalid: Boolean): String {
        val notice = if (invalid) {
            "<p class=\"err\">当前链接中的配对码已过期或无效，请核对电视「设置 → 手机伴侣」屏幕上的最新配对码。</p>"
        } else {
            "<p class=\"sub\">请输入电视「设置 → 手机伴侣」屏幕上显示的 8 位配对码进入控制台。</p>"
        }
        return """<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>MyGo Music · 连接电视</title><style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;padding:24px;background:radial-gradient(circle at top,#271525 0%,#0b0c10 60%);color:#f5f5f7;font-family:-apple-system,sans-serif}.box{width:100%;max-width:420px;background:rgba(255,255,255,.08);border:1px solid rgba(255,255,255,.15);border-radius:22px;padding:24px}h1{margin:0 0 8px;font-size:22px}.sub{color:rgba(245,245,247,.68);font-size:14px}.err{color:#ff9f0a;background:rgba(255,159,10,.14);border-radius:12px;padding:12px;font-size:13px}input{width:100%;box-sizing:border-box;background:rgba(0,0,0,.38);color:#fff;border:1px solid rgba(255,255,255,.18);border-radius:14px;padding:13px;font-size:18px;text-align:center;margin:14px 0}button{width:100%;background:#fa2d48;color:#fff;border:0;border-radius:14px;padding:13px;font-size:15px;font-weight:700}</style></head><body><div class="box"><h1>MyGo Music · 手机伴侣</h1>$notice<form onsubmit="go(event)"><input id="code" placeholder="输入 8 位配对码"><button type="submit">连接电视</button></form></div><script>function go(e){e.preventDefault();var v=(document.getElementById('code').value||'').trim().toLowerCase();if(v)location.href='/'+encodeURIComponent(v)+'/';}</script></body></html>"""
    }

    private fun companionHtml(token: String): String = """<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>MyGo Music · Android TV 手机伴侣</title>
<style>
  :root{--bg:#0b0c10;--card:rgba(255,255,255,.08);--border:rgba(255,255,255,.14);--text:#f5f5f7;--muted:rgba(245,245,247,.62);--accent:#fa2d48;--ok:#30d158}
  *{box-sizing:border-box}body{margin:0;padding:20px 16px 56px;background:radial-gradient(circle at top,#2a1628 0%,var(--bg) 56%);color:var(--text);font-family:-apple-system,sans-serif}
  .wrap{max-width:560px;margin:0 auto}.card{background:var(--card);border:1px solid var(--border);border-radius:18px;padding:16px;margin-bottom:14px}
  h1{font-size:22px;margin:0 0 6px}h2{font-size:16px;margin:0 0 10px}.sub,.pmeta{font-size:13px;color:var(--muted);line-height:1.45}
  input,textarea{width:100%;background:rgba(0,0,0,.38);color:#fff;border:1px solid var(--border);border-radius:12px;padding:11px 12px;font-size:14px;margin-bottom:10px}
  button{background:var(--accent);color:#fff;border:0;border-radius:12px;padding:11px 14px;font-size:14px;font-weight:600;width:100%}
  button.sec{background:rgba(255,255,255,.14)}.row{display:flex;gap:8px}.row button{flex:1}.hidden{display:none}
  #toast{position:fixed;left:50%;bottom:24px;transform:translateX(-50%);background:rgba(28,28,32,.96);padding:10px 18px;border-radius:99px;font-size:13px;display:none}
</style>
</head>
<body><div class="wrap">
  <h1>MyGo Music · Android TV 伴侣</h1>
  <p class="sub" id="statusLine">正在连接电视…</p>
  <div class="card" style="border-color:rgba(250,45,72,.52)">
    <h2>用 iPhone 版 MyGo Music 一键同步</h2>
    <p class="pmeta">直传已装插件、会员 Cookie 与播放偏好到这台安卓电视。</p>
    <button type="button" onclick="launchSync()">打开 MyGo Music 一键同步</button>
  </div>
  <div class="card hidden" id="npCard">
    <h2>正在播放遥控</h2><div id="npTitle">-</div><p class="pmeta" id="npSub">-</p>
    <div class="row"><button class="sec" onclick="ctrl('previous')">上一首</button><button id="npBtn" onclick="ctrl('toggle')">暂停</button><button class="sec" onclick="ctrl('next')">下一首</button></div>
  </div>
  <div class="card hidden" id="wsCard">
    <h2>等待网页 Cookie 登录</h2><p class="pmeta" id="wsHint"></p>
    <p class="pmeta hidden" id="wsUrlWrap"><a id="wsOpenLink" href="#" target="_blank" rel="noopener" style="color:#fa2d48;text-decoration:none;font-weight:600">在手机浏览器打开登录页 ↗</a></p>
    <textarea id="wsCookie" placeholder="粘贴 Cookie"></textarea>
    <div class="row"><button onclick="submitWs()">提交</button><button class="sec" onclick="cancelWs()">取消</button></div>
  </div>
  <div class="card hidden" id="oauthCard">
    <h2>外部 OAuth 授权回调中继</h2>
    <p class="pmeta">点击下方打开授权页，完成后把跳转的 <code>http://127.0.0.1:...</code> 地址粘贴回这里提交。</p>
    <p class="pmeta"><a id="oauthOpenLink" href="#" target="_blank" rel="noopener" style="color:#fa2d48;text-decoration:none;font-weight:600">在手机浏览器打开授权页 ↗</a></p>
    <input id="oauthRedirectUrl" placeholder="粘贴回调地址 http://127.0.0.1:...">
    <button onclick="submitOAuth()">提交回调地址</button>
  </div>
  <div class="card">
    <h2>安装插件</h2>
    <input id="repo" placeholder="GitHub 仓库（如 owner/repo）">
    <button onclick="installGh()" style="margin-bottom:10px">从 GitHub 安装</button>
    <input type="file" id="zipFile" accept=".zip">
    <button class="sec" onclick="uploadZip()">上传 ZIP 安装</button>
  </div>
  <div class="card hidden" id="srcCard">
    <h2>切换电视音源</h2>
    <div id="srcList" style="display:flex;flex-wrap:wrap;gap:8px"></div>
  </div>
  <div class="card">
    <h2>上传本地音乐 / 歌词</h2>
    <input type="file" id="audioFiles" multiple accept=".mp3,.flac,.m4a,.aac,.wav,.mp4,.ogg,.opus,.aiff,.aif,.lrc">
    <button id="uploadBtn" class="sec" onclick="uploadAudio()">上传到电视本地曲库</button>
  </div>
</div><div id="toast"></div>
<script>
const BASE = "/$token";
let reqId = null;
function toast(m){const t=document.getElementById('toast');t.textContent=m;t.style.display='block';setTimeout(()=>t.style.display='none',2800);}
function launchSync(){location.href='mygo-music://tv-sync?url='+encodeURIComponent(location.origin+BASE);}
async function api(p,o){const r=await fetch(BASE+p,o||{});const j=await r.json().catch(()=>({}));if(!r.ok)throw new Error(j.error||('HTTP '+r.status));return j;}
function renderSources(s){const card=document.getElementById('srcCard');const box=document.getElementById('srcList');const list=(s.plugins||[]).filter(p=>p.enabled!==false).map(p=>({id:p.id,name:p.name||p.id}));list.push({id:'local',name:'本地文件'});if(list.length<=1){card.classList.add('hidden');return;}card.classList.remove('hidden');box.innerHTML='';for(const it of list){const b=document.createElement('button');b.type='button';b.textContent=it.name;b.style.width='auto';b.style.padding='8px 14px';b.className=(it.id===s.activeSourceId)?'':'sec';b.onclick=()=>switchSrc(it.id);box.appendChild(b);}}
async function switchSrc(sid){try{await api('/api/sources/switch',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({sourceId:sid})});toast('已切换音源');refresh();}catch(e){toast(e.message);}}
async function refresh(){try{const s=await api('/api/status');document.getElementById('statusLine').textContent='已连接 '+s.deviceName+' · 音源：'+s.activeSourceName+' · 插件数：'+(s.plugins||[]).length;renderSources(s);const np=document.getElementById('npCard');if(s.nowPlaying){np.classList.remove('hidden');document.getElementById('npTitle').textContent=s.nowPlaying.name;document.getElementById('npSub').textContent=s.nowPlaying.artist||'';document.getElementById('npBtn').textContent=s.nowPlaying.isPlaying?'暂停':'播放';}else np.classList.add('hidden');const ws=document.getElementById('wsCard');if(s.webSignIn){reqId=s.webSignIn.id;document.getElementById('wsHint').textContent=s.webSignIn.cookiesOf;const uw=document.getElementById('wsUrlWrap');if(s.webSignIn.url){document.getElementById('wsOpenLink').href=s.webSignIn.url;uw.classList.remove('hidden');}else uw.classList.add('hidden');ws.classList.remove('hidden');}else{reqId=null;ws.classList.add('hidden');}const oc=document.getElementById('oauthCard');if(s.externalAuthUrl){document.getElementById('oauthOpenLink').href=s.externalAuthUrl;oc.classList.remove('hidden');}else{oc.classList.add('hidden');}}catch(e){document.getElementById('statusLine').textContent='连接断开：'+e.message;}}
async function ctrl(a){await api('/api/player/control',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({action:a})});setTimeout(refresh,250);}
async function installGh(){const r=document.getElementById('repo').value.trim();if(!r)return toast('请输入仓库');try{await api('/api/plugins/install-github',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({repo:r})});toast('安装成功');refresh();}catch(e){toast(e.message);}}
async function uploadZip(){const f=document.getElementById('zipFile').files[0];if(!f)return toast('请选择 ZIP');try{await api('/api/plugins/upload-zip',{method:'POST',headers:{'Content-Type':'application/octet-stream','X-File-Name':encodeURIComponent(f.name)},body:await f.arrayBuffer()});toast('导入成功');refresh();}catch(e){toast(e.message);}}
async function submitWs(){const c=document.getElementById('wsCookie').value.trim();if(!c)return toast('请粘贴 Cookie');try{await api('/api/signin/web-complete',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({requestId:reqId,cookie:c})});document.getElementById('wsCookie').value='';toast('已提交');refresh();}catch(e){toast(e.message);}}
async function cancelWs(){await api('/api/signin/web-cancel',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({requestId:reqId})});refresh();}
async function submitOAuth(){const u=document.getElementById('oauthRedirectUrl').value.trim();if(!u)return toast('请粘贴回调地址');try{await api('/api/signin/redirect-relay',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({url:u})});document.getElementById('oauthRedirectUrl').value='';toast('已中继回调');refresh();}catch(e){toast(e.message);}}
async function uploadAudio(){const fs=Array.from(document.getElementById('audioFiles').files||[]);if(!fs.length)return toast('请选择音频文件');const btn=document.getElementById('uploadBtn');btn.disabled=true;btn.textContent='上传中…';let ok=0,fail=0;for(const f of fs){try{await api('/api/local/upload',{method:'POST',headers:{'Content-Type':'application/octet-stream','X-File-Name':encodeURIComponent(f.name)},body:await f.arrayBuffer()});ok++;}catch(e){fail++;}}btn.disabled=false;btn.textContent='上传到电视本地曲库';toast(fail===0?('已上传 '+ok+' 个文件'):('成功 '+ok+' 个，失败 '+fail+' 个'));refresh();}
refresh();setInterval(refresh,3500);
</script></body></html>"""
}
