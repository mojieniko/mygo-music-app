@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.mojieniko.mygomusic.tv.core.plugin

import android.os.Build
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.FunctionBinding
import com.mojieniko.mygomusic.tv.core.model.Account
import com.mojieniko.mygomusic.tv.core.model.AlbumList
import com.mojieniko.mygomusic.tv.core.model.AlbumPage
import com.mojieniko.mygomusic.tv.core.model.ArtistPage
import com.mojieniko.mygomusic.tv.core.model.Browse
import com.mojieniko.mygomusic.tv.core.model.CommentPage
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.MusicSource
import com.mojieniko.mygomusic.tv.core.model.NavItem
import com.mojieniko.mygomusic.tv.core.model.PlaybackMode
import com.mojieniko.mygomusic.tv.core.model.Playlist
import com.mojieniko.mygomusic.tv.core.model.PluginManifest
import com.mojieniko.mygomusic.tv.core.model.PluginPermissions
import com.mojieniko.mygomusic.tv.core.model.PluginRequestHeaders
import com.mojieniko.mygomusic.tv.core.model.PluginSettingOption
import com.mojieniko.mygomusic.tv.core.model.PluginSettingSpec
import com.mojieniko.mygomusic.tv.core.model.RawLyrics
import com.mojieniko.mygomusic.tv.core.model.SearchKind
import com.mojieniko.mygomusic.tv.core.model.SearchResult
import com.mojieniko.mygomusic.tv.core.model.Show
import com.mojieniko.mygomusic.tv.core.model.ShowPage
import com.mojieniko.mygomusic.tv.core.model.SignInPrompt
import com.mojieniko.mygomusic.tv.core.model.SourceError
import com.mojieniko.mygomusic.tv.core.model.SourceInfo
import com.mojieniko.mygomusic.tv.core.model.Station
import com.mojieniko.mygomusic.tv.core.model.StreamInfo
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.model.TrackPage
import com.mojieniko.mygomusic.tv.core.model.WebSignInRequest
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import com.mojieniko.mygomusic.tv.core.player.AudioFormatInspector
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.net.URLDecoder
import kotlin.io.encoding.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * 基于独立 QuickJS 的插件运行时（1:1 对照 Apple 端 `JSPluginSource`）。
 * 严禁依赖系统 WebView，100% 兼容 Android 7.1.2 / Android 9。
 */
class QuickJSPluginSource(
    val pluginDir: File,
    dataRootDir: File,
    private val httpClient: OkHttpClient = DualOkHttpFactory.externalHttpClient,
    private val allowWebSignInWithQR: Boolean = false
) : MusicSource {

    companion object {
        const val APP_VERSION = "0.1.24.12"
        private const val DEFAULT_TIMEOUT_MS = 30_000L
        private const val SIGN_IN_TIMEOUT_MS = 300_000L
        private val PLACEHOLDER_REGEX = Regex("""\{(setting|storage):([^{}]+)\}""")
        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }

        /**
         * 判断插件是否原生实现了大屏二维码提示（`host.signInPrompt`）。
         * 在无内置浏览器的 Android TV 上，对同时支持 QR 与 `webSignIn` 的双模式插件（如 B站），
         * 隐藏 `host.webSignIn` 即可让其自动优先走电视原生扫码登录。
         */
        fun detectNativeQRSignInSupport(code: String): Boolean = code.contains("signInPrompt")
    }

    val manifest: PluginManifest
    val dataDir: File
    private val transpiled: PluginModuleTranspiler.TranspiledModule
    val supportsNativeQRSignIn: Boolean
    private val locales: Map<String, Map<String, String>>

    private val lock = Any()
    private val settingsMap = LinkedHashMap<String, String>()
    private val storageMap = LinkedHashMap<String, JsonElement>()
    private var granted: Boolean = false

    private val jsExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "mygo-qjs-${pluginDir.name}").apply { isDaemon = true }
    }
    private val jsDispatcher = jsExecutor.asCoroutineDispatcher()
    private val jsScope = CoroutineScope(SupervisorJob() + jsDispatcher)
    private val timerExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "mygo-qjs-timer-${pluginDir.name}").apply { isDaemon = true }
    }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val timers = ConcurrentHashMap<Int, ScheduledFuture<*>>()
    private val activeCalls = ConcurrentHashMap<String, Call>()
    private val pendingCalls = ConcurrentHashMap<String, CompletableDeferred<String?>>()
    private var pendingStorageSave: ScheduledFuture<*>? = null
    private val startNano = System.nanoTime()

    @Volatile
    private var quickJs: QuickJs? = null

    @Volatile
    private var disposed = false

    var onSignInPrompt: ((SignInPrompt) -> Unit)? = null
    var onOpenURL: ((String) -> Unit)? = null
    var onWebSignIn: (suspend (WebSignInRequest) -> String)? = null

    init {
        val canonicalDir = pluginDir.canonicalFile
        val manifestFile = File(canonicalDir, "plugin.json")
        if (!manifestFile.isFile) {
            throw SourceError.Message("Missing plugin.json in ${canonicalDir.name}")
        }
        manifest = json.decodeFromString(manifestFile.readText(Charsets.UTF_8))
        if (!PluginInstaller.isValidPluginID(manifest.id)) {
            throw SourceError.Message("Invalid plugin id: ${manifest.id}")
        }
        manifest.minAppVersion?.trim()?.takeIf { it.isNotEmpty() }?.let { minVer ->
            if (PluginInstaller.parseVersionNumbers(minVer) != null &&
                PluginInstaller.isNewerVersion(minVer, APP_VERSION)
            ) {
                throw SourceError.Message("${manifest.name ?: manifest.id} needs MyGo Music $minVer or later")
            }
        }

        dataDir = File(dataRootDir, manifest.id).apply { mkdirs() }
        val relMain = (manifest.main ?: "index.js").trim()
        if (relMain.isEmpty() || relMain.startsWith("/")) {
            throw SourceError.Message("main must be a relative path: $relMain")
        }
        val mainFile = File(canonicalDir, relMain).canonicalFile
        val dirPrefix = canonicalDir.path.let { if (it.endsWith("/")) it else "$it/" }
        if (!mainFile.path.startsWith(dirPrefix)) {
            throw SourceError.Message("main escapes plugin directory: $relMain")
        }

        val cacheFile = File(dataDir, ".transpiled-cache-v2.json")
        transpiled = PluginModuleTranspiler.bundleEntryCached(mainFile, canonicalDir, cacheFile)
        supportsNativeQRSignIn = detectNativeQRSignInSupport(transpiled.code)
        locales = loadLocales(canonicalDir)
        loadPersistedState()
    }

    private fun loadLocales(dir: File): Map<String, Map<String, String>> {
        val out = LinkedHashMap<String, Map<String, String>>()
        val localesDir = File(dir, "locales")
        if (!localesDir.isDirectory) return out
        localesDir.listFiles()?.filter { it.extension.equals("json", true) }?.forEach { file ->
            runCatching {
                val map = json.decodeFromString<Map<String, String>>(file.readText(Charsets.UTF_8))
                out[file.nameWithoutExtension] = map
            }
        }
        return out
    }

    private fun loadPersistedState() {
        val settingsFile = File(dataDir, "settings.json")
        if (settingsFile.isFile) {
            runCatching {
                val m = json.decodeFromString<Map<String, String>>(settingsFile.readText(Charsets.UTF_8))
                synchronized(lock) { settingsMap.putAll(m) }
            }
        }
        val storageFile = File(dataDir, "storage.json")
        if (storageFile.isFile) {
            runCatching {
                val obj = json.parseToJsonElement(storageFile.readText(Charsets.UTF_8)).jsonObject
                synchronized(lock) { storageMap.putAll(obj) }
            }
        }
        val grantedFile = File(dataDir, "granted.json")
        if (grantedFile.isFile) {
            runCatching {
                granted = grantedFile.readText(Charsets.UTF_8).trim().equals("true", ignoreCase = true)
            }
        }
    }

    fun translate(text: String): String {
        val lang = I18n.languageCode()
        locales[lang]?.get(text)?.takeIf { it.isNotEmpty() }?.let { return it }
        locales.entries.firstOrNull { it.key.equals(lang, ignoreCase = true) }
            ?.value?.get(text)?.takeIf { it.isNotEmpty() }?.let { return it }
        return text
    }

    fun flushStorage() {
        val snapshot: String
        synchronized(lock) {
            pendingStorageSave?.cancel(false)
            pendingStorageSave = null
            snapshot = json.encodeToString(JsonObject(storageMap))
        }
        runCatching {
            dataDir.mkdirs()
            val tmp = File(dataDir, "storage.json.tmp")
            tmp.writeText(snapshot, Charsets.UTF_8)
            tmp.renameTo(File(dataDir, "storage.json"))
        }
    }

    private fun scheduleStorageSave() {
        synchronized(lock) {
            pendingStorageSave?.cancel(false)
            pendingStorageSave = timerExecutor.schedule({ flushStorage() }, 150, TimeUnit.MILLISECONDS)
        }
    }

    fun headersFor(url: String, kind: String): Map<String, String> {
        val rules = manifest.requestHeaders ?: return emptyMap()
        val uri = try { URI(url) } catch (_: Exception) { return emptyMap() }
        val scheme = uri.scheme?.lowercase() ?: return emptyMap()
        if (scheme != "http" && scheme != "https") return emptyMap()
        val host = uri.host?.lowercase() ?: return emptyMap()

        val out = LinkedHashMap<String, String>()
        synchronized(lock) {
            for (rule in rules) {
                if (!rule.kinds.isNullOrEmpty() && kind !in rule.kinds) continue
                if (!ruleReaches(rule, host)) continue
                for ((name, template) in rule.headers) {
                    val filled = fillPlaceholders(template) ?: continue
                    if (name !in out) out[name] = filled
                }
            }
        }
        return out
    }

    private fun ruleReaches(rule: PluginRequestHeaders, host: String): Boolean {
        val perms = manifest.permissions ?: PluginPermissions()
        for (h in rule.hosts) {
            if (h.startsWith("{setting:") && h.endsWith("}")) {
                val key = h.removePrefix("{setting:").removeSuffix("}")
                val raw = settingsMap[key].orEmpty().trim()
                val cfgHost = try {
                    URI(if (raw.contains("://")) raw else "http://$raw").host?.lowercase().orEmpty()
                } catch (_: Exception) { "" }
                if (cfgHost == host && perms.reaches(host)) return true
                continue
            }
            val lower = h.lowercase()
            if (lower == host || (lower.startsWith("*.") && host.endsWith(lower.substring(1)))) return true
        }
        return false
    }

    private fun <R> QuickJs.bindFn(name: String, block: (Array<Any?>) -> R) {
        defineBinding(name, FunctionBinding { args -> block(args) })
    }

    private fun fillPlaceholders(template: String): String? {
        var missing = false
        val filled = PLACEHOLDER_REGEX.replace(template) { m ->
            val kind = m.groupValues[1]
            val key = m.groupValues[2]
            val value = when (kind) {
                "setting" -> settingsMap[key].orEmpty()
                "storage" -> {
                    val el = storageMap[key]
                    when {
                        el == null || el is JsonNull -> ""
                        el is JsonPrimitive && el.isString -> el.content
                        else -> el.toString()
                    }
                }
                else -> ""
            }
            if (value.isEmpty()) {
                missing = true
                ""
            } else {
                value
            }
        }
        if (missing) return null
        return if (filled.contains('\r') || filled.contains('\n')) null else filled
    }

    fun cancelActiveSignIn() {
        resetRuntime()
    }

    fun resetRuntime() {
        failPendingCalls("Plugin reset")
        jsScope.launch {
            timers.values.forEach { it.cancel(false) }
            timers.clear()
            activeCalls.values.forEach { it.cancel() }
            activeCalls.clear()
            runCatching { quickJs?.close() }
            quickJs = null
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        failPendingCalls("Plugin disposed")
        flushStorage()
        timers.values.forEach { it.cancel(false) }
        timers.clear()
        activeCalls.values.forEach { it.cancel() }
        activeCalls.clear()
        ioScope.cancel()
        jsScope.cancel()
        runCatching { quickJs?.close() }
        quickJs = null
        timerExecutor.shutdownNow()
        jsExecutor.shutdownNow()
    }

    private fun failPendingCalls(reason: String) {
        val entries = pendingCalls.entries.toList()
        pendingCalls.clear()
        for ((_, def) in entries) {
            def.completeExceptionally(SourceError.Message(reason))
        }
    }

    private suspend fun ensureQuickJs(): QuickJs {
        quickJs?.let { return it }
        val qjs = QuickJs.create(jsDispatcher)
        installNativeBridges(qjs)
        qjs.evaluate<Any?>(WebApiPolyfill.SCRIPT)
        installHostObject(qjs)
        qjs.evaluate<Any?>(transpiled.code)
        quickJs = qjs
        return qjs
    }

    private fun installNativeBridges(qjs: QuickJs) {
        qjs.bindFn("__nativeScheduleTimer") { args ->
            val id = (args.getOrNull(0) as? Number)?.toInt() ?: 0
            val delayMs = ((args.getOrNull(1) as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val repeats = args.getOrNull(2) as? Boolean ?: false
            val task = if (repeats) {
                val period = delayMs.coerceAtLeast(4L)
                timerExecutor.scheduleAtFixedRate({ fireTimer(id) }, period, period, TimeUnit.MILLISECONDS)
            } else {
                timerExecutor.schedule({
                    timers.remove(id)
                    fireTimer(id)
                }, delayMs, TimeUnit.MILLISECONDS)
            }
            timers[id] = task
            null
        }
        qjs.bindFn("__nativeClearTimer") { args ->
            val id = (args.getOrNull(0) as? Number)?.toInt() ?: 0
            timers.remove(id)?.cancel(false)
            null
        }
        qjs.bindFn("__nativePerformanceNow") { _ ->
            (System.nanoTime() - startNano) / 1_000_000.0
        }
        qjs.bindFn("__nativeBtoa") { args ->
            val s = args.getOrNull(0)?.toString().orEmpty()
            val bytes = ByteArray(s.length) { idx ->
                val code = s[idx].code
                if (code > 0xFF) throw IllegalArgumentException("btoa: character out of Latin1 range")
                code.toByte()
            }
            Base64.Default.encode(bytes)
        }
        qjs.bindFn("__nativeAtob") { args ->
            val raw = args.getOrNull(0)?.toString().orEmpty().filterNot { it.isWhitespace() }
            val bytes = Base64.Default.decode(raw)
            String(bytes, Charsets.ISO_8859_1)
        }
        qjs.bindFn("__nativeTextEncodeB64") { args ->
            val s = args.getOrNull(0)?.toString().orEmpty()
            Base64.Default.encode(s.toByteArray(Charsets.UTF_8))
        }
        qjs.bindFn("__nativeTextDecodeB64") { args ->
            val b64 = args.getOrNull(0)?.toString().orEmpty().filterNot { it.isWhitespace() }
            val label = args.getOrNull(1)?.toString().orEmpty()
            val fatal = args.getOrNull(2) as? Boolean ?: false
            val bytes = Base64.Default.decode(b64)
            PluginHTTPUtilities.decodeWithLabel(bytes, label, fatal)
        }
        qjs.bindFn("__nativeAbortFetch") { args ->
            val reqId = args.getOrNull(0)?.toString().orEmpty()
            activeCalls.remove(reqId)?.cancel()
            null
        }
        qjs.bindFn("__nativeLog") { args ->
            val lvl = args.getOrNull(0)?.toString().orEmpty()
            val msg = args.getOrNull(1)?.toString().orEmpty()
            when (lvl) {
                "error" -> android.util.Log.e("MyGoJS", "[${manifest.id}] $msg")
                "warn" -> android.util.Log.w("MyGoJS", "[${manifest.id}] $msg")
                else -> android.util.Log.d("MyGoJS", "[${manifest.id}] $msg")
            }
            null
        }
        qjs.bindFn("__nativeFetch") { args ->
            val reqId = args.getOrNull(0)?.toString().orEmpty()
            val urlStr = args.getOrNull(1)?.toString().orEmpty()
            val optsJson = args.getOrNull(2)?.toString().orEmpty()
            performNativeFetch(reqId, urlStr, optsJson)
            null
        }
        qjs.bindFn("__nativeFinishCall") { args ->
            val callId = args.getOrNull(0)?.toString().orEmpty()
            val ok = args.getOrNull(1) as? Boolean ?: false
            val payload = args.getOrNull(2)?.toString()
            val def = pendingCalls.remove(callId)
            if (def != null) {
                if (ok) {
                    def.complete(if (payload == "__NULL__") null else payload)
                } else {
                    def.completeExceptionally(parseJsError(payload.orEmpty()))
                }
            }
            null
        }
    }

    private fun fireTimer(id: Int) {
        if (disposed) return
        jsScope.launch {
            val active = quickJs ?: return@launch
            runCatching { active.evaluate<Any?>("globalThis.__fireTimer($id)") }
        }
    }

    private fun performNativeFetch(reqId: String, urlString: String, optsJson: String) {
        ioScope.launch {
            val uri = try { URI(urlString) } catch (_: Exception) {
                rejectFetch(reqId, "Invalid URL: $urlString")
                return@launch
            }
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            if ((scheme != "http" && scheme != "https") || host.isNullOrEmpty()) {
                rejectFetch(reqId, "Invalid URL: $urlString")
                return@launch
            }
            val perms = manifest.permissions ?: PluginPermissions()
            if (!perms.reaches(host)) {
                rejectFetch(reqId, "fetch to $host is not allowed by plugin network permissions")
                return@launch
            }

            val opts = runCatching { json.parseToJsonElement(optsJson).jsonObject }.getOrNull()
            val method = opts?.get("method")?.jsonPrimitive?.contentOrNull?.uppercase() ?: "GET"
            val redirectMode = opts?.get("redirect")?.jsonPrimitive?.contentOrNull?.lowercase() ?: "follow"
            val headerEntries = opts?.get("headerEntries")?.jsonArray.orEmpty()
            val bodyB64 = opts?.get("bodyBase64")?.jsonPrimitive?.contentOrNull
            val bodyStr = opts?.get("body")?.jsonPrimitive?.contentOrNull

            val reqBuilder = Request.Builder().url(urlString)
                .header("User-Agent", "mygo-music/0.1")
            val seenHeaders = HashSet<String>()
            var contentTypeHeader: String? = null
            for (pairEl in headerEntries) {
                val arr = pairEl.jsonArray
                if (arr.size < 2) continue
                val k = arr[0].jsonPrimitive.content
                val v = arr[1].jsonPrimitive.content
                if (k.equals("content-type", true)) contentTypeHeader = v
                if (seenHeaders.add(k.lowercase())) reqBuilder.header(k, v) else reqBuilder.addHeader(k, v)
            }

            val body = if (method == "GET" || method == "HEAD") null else when {
                bodyB64 != null -> Base64.Default.decode(bodyB64.filterNot { it.isWhitespace() })
                    .toRequestBody(contentTypeHeader?.toMediaTypeOrNull())
                bodyStr != null -> bodyStr.toByteArray(Charsets.UTF_8)
                    .toRequestBody(contentTypeHeader?.toMediaTypeOrNull())
                else -> ByteArray(0).toRequestBody(contentTypeHeader?.toMediaTypeOrNull())
            }
            reqBuilder.method(method, body)

            try {
                var currentReq = reqBuilder.build()
                val originalOrigin = originKey(currentReq.url.toString())
                var redirects = 0
                var finalResp: Response? = null
                while (redirects <= 10) {
                    val call = httpClient.newCall(currentReq)
                    activeCalls[reqId] = call
                    val resp = call.execute()
                    activeCalls.remove(reqId)
                    if (resp.code in listOf(301, 302, 303, 307, 308)) {
                        val location = resp.header("Location")
                        if (location.isNullOrBlank() || redirectMode == "manual") {
                            finalResp = resp
                            break
                        }
                        resp.close()
                        if (redirectMode == "error") {
                            rejectFetch(reqId, "fetch failed: redirect mode is \"error\"")
                            return@launch
                        }
                        val nextUrl = currentReq.url.resolve(location)
                        if (nextUrl == null) {
                            rejectFetch(reqId, "Invalid redirect URL: $location")
                            return@launch
                        }
                        val nextHost = nextUrl.host.lowercase()
                        if (!perms.reaches(nextHost)) {
                            rejectFetch(reqId, "fetch redirect to $nextHost is not allowed by plugin network permissions")
                            return@launch
                        }
                        val nextBuilder = currentReq.newBuilder().url(nextUrl)
                        if (originKey(nextUrl.toString()) != originalOrigin) {
                            nextBuilder.removeHeader("Authorization")
                            nextBuilder.removeHeader("Cookie")
                        }
                        currentReq = nextBuilder.build()
                        redirects++
                    } else {
                        finalResp = resp
                        break
                    }
                }
                val resp = finalResp ?: throw IllegalStateException("Too many redirects")
                resp.use {
                    val bytes = it.body?.bytes() ?: ByteArray(0)
                    val payload = PluginHTTPUtilities.buildFetchResponseJson(urlString, it, bytes)
                    val payloadJson = mapToJsonElement(payload).toString()
                    resolveFetch(reqId, payloadJson)
                }
            } catch (e: Exception) {
                activeCalls.remove(reqId)
                val msg = if (e.message?.contains("Canceled", true) == true) "__ABORTED__" else (e.message ?: "fetch error")
                rejectFetch(reqId, msg)
            }
        }
    }

    private fun originKey(url: String): String = try {
        val u = URI(url)
        "${u.scheme?.lowercase()}://${u.host?.lowercase()}${if (u.port > 0) ":${u.port}" else ""}"
    } catch (_: Exception) { "" }

    private fun resolveFetch(reqId: String, jsonStr: String) {
        if (disposed) return
        val escapedId = json.encodeToString(reqId)
        val escapedBody = json.encodeToString(jsonStr)
        jsScope.launch {
            val active = quickJs ?: return@launch
            runCatching { active.evaluate<Any?>("globalThis.__resolveFetch($escapedId, $escapedBody)") }
                .onFailure { android.util.Log.e("MyGoJS", "[${manifest.id}] resolveFetch failed", it) }
        }
    }

    private fun rejectFetch(reqId: String, message: String) {
        if (disposed) return
        val escapedId = json.encodeToString(reqId)
        val escapedMsg = json.encodeToString(message)
        jsScope.launch {
            val active = quickJs ?: return@launch
            runCatching { active.evaluate<Any?>("globalThis.__rejectFetch($escapedId, $escapedMsg)") }
                .onFailure { android.util.Log.e("MyGoJS", "[${manifest.id}] rejectFetch failed", it) }
        }
    }

    private suspend fun installHostObject(qjs: QuickJs) {
        val arch = Build.SUPPORTED_ABIS?.firstOrNull()?.let {
            if (it.contains("arm64")) "arm64" else if (it.contains("armeabi")) "arm" else it
        } ?: "arm64"

        qjs.bindFn("__hostStorageGet") { args ->
            val key = args.getOrNull(0)?.toString().orEmpty()
            val el = synchronized(lock) { storageMap[key] }
            el?.toString() ?: "__UNDEF__"
        }
        qjs.bindFn("__hostStorageSet") { args ->
            val key = args.getOrNull(0)?.toString().orEmpty()
            val rawJson = args.getOrNull(1)?.toString() ?: return@bindFn null
            runCatching {
                val el = json.parseToJsonElement(rawJson)
                synchronized(lock) { storageMap[key] = el }
                scheduleStorageSave()
            }
            null
        }
        qjs.bindFn("__hostStorageRemove") { args ->
            val key = args.getOrNull(0)?.toString().orEmpty()
            synchronized(lock) { storageMap.remove(key) }
            scheduleStorageSave()
            null
        }
        qjs.bindFn("__hostLanguage") { _ -> I18n.languageCode() }
        qjs.bindFn("__hostTranslate") { args -> translate(args.getOrNull(0)?.toString().orEmpty()) }
        qjs.bindFn("__hostSetting") { args -> setting(args.getOrNull(0)?.toString().orEmpty()) }
        qjs.bindFn("__hostMd5") { args -> PluginCrypto.md5Hex(args.getOrNull(0)?.toString().orEmpty()) }
        qjs.bindFn("__hostSha1") { args -> PluginCrypto.sha1Hex(args.getOrNull(0)?.toString().orEmpty()) }
        qjs.bindFn("__hostSha256") { args -> PluginCrypto.sha256Hex(args.getOrNull(0)?.toString().orEmpty()) }
        qjs.bindFn("__hostHmacSha256") { args ->
            PluginCrypto.hmacSha256Hex(args.getOrNull(0)?.toString().orEmpty(), args.getOrNull(1)?.toString().orEmpty())
        }
        qjs.bindFn("__hostAesEcb") { args ->
            PluginCrypto.aesEcbEncryptHex(args.getOrNull(0)?.toString().orEmpty(), args.getOrNull(1)?.toString().orEmpty())
        }
        qjs.bindFn("__hostAesCbc") { args ->
            PluginCrypto.aesCbcEncryptHex(
                args.getOrNull(0)?.toString().orEmpty(),
                args.getOrNull(1)?.toString().orEmpty(),
                args.getOrNull(2)?.toString().orEmpty()
            )
        }
        qjs.bindFn("__hostOpenURL") { args ->
            val u = args.getOrNull(0)?.toString().orEmpty()
            if (u.startsWith("http://") || u.startsWith("https://")) onOpenURL?.invoke(u)
            null
        }
        qjs.bindFn("__hostSignInPrompt") { args ->
            if (disposed) return@bindFn null
            val raw = args.getOrNull(0)?.toString().orEmpty()
            android.util.Log.d("MyGoJS", "[${manifest.id}] signInPrompt: $raw")
            runCatching {
                val p = json.decodeFromString<SignInPrompt>(raw)
                onSignInPrompt?.invoke(p)
            }.onFailure {
                android.util.Log.e("MyGoJS", "[${manifest.id}] signInPrompt decode failed", it)
            }
            null
        }
        qjs.bindFn("__hostRemoveDataDir") { args ->
            val name = args.getOrNull(0)?.toString().orEmpty().trim()
            if (name.isNotEmpty() && name != "." && !name.startsWith("/") && !name.contains("..")) {
                File(dataDir, name).deleteRecursively()
            }
            null
        }
        qjs.bindFn("__hostWebSignIn") { args ->
            val reqId = args.getOrNull(0)?.toString().orEmpty()
            val optsJson = args.getOrNull(1)?.toString().orEmpty()
            ioScope.launch {
                val handler = onWebSignIn
                if (handler == null) {
                    rejectHostPromise(reqId, "webSignIn is not available in this context")
                    return@launch
                }
                try {
                    val obj = json.parseToJsonElement(optsJson).jsonObject
                    val urlStr = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val cookiesOf = obj["cookiesOf"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val until = obj["until"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                    val ua = obj["userAgent"]?.jsonPrimitive?.contentOrNull
                    val cHost = URI(cookiesOf).host?.lowercase().orEmpty()
                    if (!(manifest.permissions ?: PluginPermissions()).reaches(cHost)) {
                        rejectHostPromise(reqId, "webSignIn cookiesOf $cHost is not allowed")
                        return@launch
                    }
                    val cookie = handler(
                        WebSignInRequest(
                            pluginId = manifest.id,
                            pluginName = translate(manifest.name ?: manifest.id),
                            url = urlStr,
                            cookiesOf = cookiesOf,
                            until = until,
                            userAgent = ua
                        )
                    )
                    resolveHostPromise(reqId, json.encodeToString(mapOf("cookie" to cookie)))
                } catch (e: Exception) {
                    rejectHostPromise(reqId, e.message ?: "webSignIn failed")
                }
            }
            null
        }
        qjs.bindFn("__hostWaitForRedirect") { args ->
            val reqId = args.getOrNull(0)?.toString().orEmpty()
            val optsJson = args.getOrNull(1)?.toString().orEmpty()
            ioScope.launch {
                try {
                    val obj = json.parseToJsonElement(optsJson).jsonObject
                    val port = obj["port"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                    require(port >= 1024) { "waitForRedirect requires port >= 1024" }
                    val expectedPath = obj["path"]?.jsonPrimitive?.contentOrNull?.let {
                        if (it.startsWith("/")) it else "/$it"
                    } ?: "/"
                    val pageText = obj["page"]?.jsonPrimitive?.contentOrNull ?: "You're signed in. You can close this page."
                    val timeoutMs = (obj["timeout"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 300_000L).coerceIn(5_000L, 600_000L)
                    val queryMap = listenForLocalRedirect(port, expectedPath, pageText, timeoutMs)
                    resolveHostPromise(reqId, json.encodeToString(queryMap))
                } catch (e: Exception) {
                    rejectHostPromise(reqId, e.message ?: "waitForRedirect failed")
                }
            }
            null
        }

        val webSignInSnippet = if (!allowWebSignInWithQR && supportsNativeQRSignIn) {
            ""
        } else {
            """
                    webSignIn(opts) {
                        const id = 'w_' + (__hseq++);
                        return new Promise((resolve, reject) => {
                            __hp.set(id, { resolve, reject });
                            __hostWebSignIn(id, JSON.stringify(opts || {}));
                        });
                    },
            """
        }
        val hostSetup = """
            (function() {
                const __hp = new Map();
                let __hseq = 1;
                globalThis.__resolveHost = function(id, jsonStr) {
                    const p = __hp.get(id); if (!p) return; __hp.delete(id);
                    p.resolve(JSON.parse(jsonStr));
                };
                globalThis.__rejectHost = function(id, msg) {
                    const p = __hp.get(id); if (!p) return; __hp.delete(id);
                    p.reject(new Error(msg));
                };
                globalThis.host = {
                    platform: 'android',
                    arch: ${json.encodeToString(arch)},
                    appVersion: ${json.encodeToString(APP_VERSION)},
                    dir: ${json.encodeToString(pluginDir.path)},
                    dataDir: ${json.encodeToString(dataDir.path)},
                    storage: {
                        get(k) { const r = __hostStorageGet(String(k)); return r === '__UNDEF__' ? undefined : JSON.parse(r); },
                        set(k, v) { if (v !== undefined) __hostStorageSet(String(k), JSON.stringify(v)); },
                        remove(k) { __hostStorageRemove(String(k)); }
                    },
                    language() { return __hostLanguage(); },
                    t(s) { return __hostTranslate(String(s)); },
                    setting(k) { return __hostSetting(String(k)); },
                    crypto: {
                        md5(s) { return __hostMd5(String(s)); },
                        sha1(s) { return __hostSha1(String(s)); },
                        sha256(s) { return __hostSha256(String(s)); },
                        hmacSha256(k, s) { return __hostHmacSha256(String(k), String(s)); },
                        aesEcbEncrypt(k, s) { return __hostAesEcb(String(k), String(s)); },
                        aesCbcEncrypt(k, iv, s) { return __hostAesCbc(String(k), String(iv), String(s)); }
                    },
                    openURL(u) { __hostOpenURL(String(u)); },
                    signInPrompt(p) { __hostSignInPrompt(JSON.stringify(p || {})); },
                    removeDataDir(n) { __hostRemoveDataDir(String(n)); },
                    spawn() { throw new Error('External programs (spawn/ffmpeg) cannot run on Android'); },
                    $webSignInSnippet
                    waitForRedirect(opts) {
                        const id = 'r_' + (__hseq++);
                        const o = typeof opts === 'number' ? { port: opts } : (opts || {});
                        return new Promise((resolve, reject) => {
                            __hp.set(id, { resolve, reject });
                            __hostWaitForRedirect(id, JSON.stringify(o));
                        });
                    }
                };
            })();
        """.trimIndent()
        qjs.evaluate<Any?>(hostSetup)
    }

    private fun resolveHostPromise(id: String, jsonStr: String) {
        if (disposed) return
        val escId = json.encodeToString(id)
        val escJson = json.encodeToString(jsonStr)
        jsScope.launch {
            val active = quickJs ?: return@launch
            runCatching { active.evaluate<Any?>("globalThis.__resolveHost($escId, $escJson)") }
        }
    }

    private fun rejectHostPromise(id: String, msg: String) {
        if (disposed) return
        val escId = json.encodeToString(id)
        val escMsg = json.encodeToString(msg)
        jsScope.launch {
            val active = quickJs ?: return@launch
            runCatching { active.evaluate<Any?>("globalThis.__rejectHost($escId, $escMsg)") }
        }
    }

    private fun listenForLocalRedirect(
        port: Int,
        expectedPath: String,
        pageText: String,
        timeoutMs: Long
    ): Map<String, String> {
        ServerSocket(port, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            server.reuseAddress = true
            server.soTimeout = 500
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline && !disposed) {
                val client = try { server.accept() } catch (_: Exception) { continue }
                client.use { sock ->
                    val reader = sock.getInputStream().bufferedReader(Charsets.UTF_8)
                    val reqLine = reader.readLine() ?: return@use
                    val target = reqLine.split(' ').getOrNull(1) ?: "/"
                    val uri = URI("http://127.0.0.1$target")
                    val path = uri.path.ifEmpty { "/" }
                    val out = sock.getOutputStream()
                    if (expectedPath != "/" && path != expectedPath) {
                        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        out.flush()
                        return@use
                    }
                    val body = pageText.toByteArray(Charsets.UTF_8)
                    val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                    out.write(resp.toByteArray(Charsets.UTF_8))
                    out.write(body)
                    out.flush()

                    val query = LinkedHashMap<String, String>()
                    uri.rawQuery?.split('&')?.forEach { part ->
                        if (part.isEmpty()) return@forEach
                        val k = URLDecoder.decode(part.substringBefore('='), "UTF-8")
                        val v = if (part.contains('=')) URLDecoder.decode(part.substringAfter('='), "UTF-8") else ""
                        if (k !in query) query[k] = v
                    }
                    return query
                }
            }
            throw SourceError.Message("timed out waiting for the sign-in to come back")
        }
    }

    private suspend fun callJsJson(
        fnName: String,
        args: Map<String, Any?>? = null,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS
    ): String? {
        if (!can(fnName)) throw SourceError.Unsupported(fnName)
        val resultDeferred = CompletableDeferred<String?>()
        val argLiteral = args?.let { mapToJsonElement(it).toString() } ?: ""

        val callId = "c_${System.nanoTime()}"
        val escapedCallId = json.encodeToString(callId)
        try {
            return withTimeout(timeoutMs) {
                pendingCalls[callId] = resultDeferred
                withContext(jsDispatcher) {
                    if (disposed) {
                        pendingCalls.remove(callId)
                        throw SourceError.Message("Plugin disposed")
                    }
                    try {
                        val qjs = ensureQuickJs()
                        val callExpr = """
                            (function() {
                                try {
                                    const fn = globalThis.__exports[${json.encodeToString(fnName)}];
                                    if (typeof fn !== 'function') { __nativeFinishCall($escapedCallId, false, JSON.stringify({ code: 'unsupported', message: '$fnName' })); return; }
                                    const r = fn(${argLiteral});
                                    if (r && typeof r.then === 'function') {
                                        r.then(
                                            v => __nativeFinishCall($escapedCallId, true, v === undefined || v === null ? '__NULL__' : JSON.stringify(v)),
                                            e => __nativeFinishCall($escapedCallId, false, JSON.stringify({ code: e && e.code, message: e && e.message ? e.message : String(e) }))
                                        );
                                    } else {
                                        __nativeFinishCall($escapedCallId, true, r === undefined || r === null ? '__NULL__' : JSON.stringify(r));
                                    }
                                } catch (e) {
                                    __nativeFinishCall($escapedCallId, false, JSON.stringify({ code: e && e.code, message: e && e.message ? e.message : String(e) }));
                                }
                            })();
                        """.trimIndent()
                        qjs.evaluate<Any?>(callExpr)
                    } catch (e: Throwable) {
                        pendingCalls.remove(callId)
                        android.util.Log.e("MyGoJS", "[${manifest.id}] callJsJson($fnName) failed", e)
                        resultDeferred.completeExceptionally(SourceError.Message(e.message ?: "QuickJS error"))
                    }
                }
                resultDeferred.await()
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            if (fnName != "signIn") resetRuntime()
            throw SourceError.Message("Plugin call '$fnName' timed out")
        } finally {
            pendingCalls.remove(callId)
        }
    }

    private fun parseJsError(rawJson: String): SourceError = try {
        val obj = json.parseToJsonElement(rawJson).jsonObject
        val code = obj["code"]?.jsonPrimitive?.contentOrNull
        val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: rawJson
        when (code) {
            "signIn" -> SourceError.SignIn(msg)
            "setup" -> SourceError.Setup(msg)
            "unavailable" -> SourceError.Unavailable(msg)
            "unsupported" -> SourceError.Unsupported(msg)
            else -> SourceError.Message(msg)
        }
    } catch (_: Exception) {
        SourceError.Message(rawJson.ifEmpty { "Plugin error" })
    }

    private fun mapToJsonElement(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is JsonElement -> value
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is Map<*, *> -> JsonObject(value.entries.associate { it.key.toString() to mapToJsonElement(it.value) })
        is Iterable<*> -> JsonArray(value.map { mapToJsonElement(it) })
        else -> JsonPrimitive(value.toString())
    }

    private fun stampTrack(t: Track): Track = t.copy(source = manifest.id)
    private fun stampTracks(list: List<Track>?): List<Track>? = list?.map(::stampTrack)

    override fun info(): SourceInfo = SourceInfo(
        id = manifest.id,
        name = translate(manifest.name ?: manifest.id),
        version = manifest.version,
        playback = manifest.playback ?: PlaybackMode.STREAM,
        settings = manifest.settings?.map { s ->
            PluginSettingSpec(
                key = s.key,
                label = translate(s.label),
                help = s.help?.let(::translate),
                link = s.link,
                type = s.type,
                options = s.options?.map { PluginSettingOption(it.value, translate(it.label)) }
            )
        },
        navigation = manifest.navigation?.map { n ->
            NavItem(n.title?.let(::translate), n.page, n.builtin, n.icon)
        }
    )

    override fun can(capability: String): Boolean = capability in transpiled.exports

    override fun setting(key: String): String = synchronized(lock) { settingsMap[key].orEmpty() }

    override fun setSetting(key: String, value: String) {
        val trimmed = value.trim()
        synchronized(lock) {
            if (trimmed.isEmpty()) settingsMap.remove(key) else settingsMap[key] = trimmed
            val encoded = json.encodeToString(settingsMap)
            dataDir.mkdirs()
            File(dataDir, "settings.json").writeText(encoded, Charsets.UTF_8)
        }
        if (can("setSetting")) {
            ioScope.launch { runCatching { callJsJson("setSetting", mapOf("key" to key, "value" to trimmed)) } }
        }
    }

    override suspend fun signIn(): Account? {
        val data = callJsJson("signIn", timeoutMs = SIGN_IN_TIMEOUT_MS)
        flushStorage()
        return data?.let { json.decodeFromString<Account?>(it) }
    }

    override suspend fun signOut() {
        callJsJson("signOut")
        flushStorage()
    }

    override suspend fun account(): Account? {
        if (!can("account")) return null
        val data = callJsJson("account") ?: return null
        return json.decodeFromString<Account?>(data)
    }

    override suspend fun search(query: String, kind: SearchKind, offset: Int): SearchResult {
        val raw = callJsJson("search", mapOf("query" to query, "kind" to kind.rawValue, "offset" to offset))
            ?: return SearchResult()
        val res = json.decodeFromString<SearchResult>(raw)
        return res.copy(tracks = stampTracks(res.tracks))
    }

    override suspend fun suggest(query: String): List<String> {
        val raw = callJsJson("suggest", mapOf("query" to query)) ?: return emptyList()
        return json.decodeFromString(raw)
    }

    override suspend fun playlists(): List<Playlist> {
        val raw = callJsJson("playlists") ?: return emptyList()
        return json.decodeFromString<List<Playlist>>(raw).map { it.copy(tracks = stampTracks(it.tracks)) }
    }

    override suspend fun savedPlaylists(): List<Playlist> {
        if (!can("savedPlaylists")) return emptyList()
        val raw = callJsJson("savedPlaylists") ?: return emptyList()
        return json.decodeFromString<List<Playlist>>(raw).map { it.copy(tracks = stampTracks(it.tracks)) }
    }

    override suspend fun playlist(id: String): Playlist {
        val raw = callJsJson("playlist", mapOf("id" to id)) ?: throw SourceError.Unavailable("Empty playlist")
        return json.decodeFromString<Playlist>(raw).let { it.copy(tracks = stampTracks(it.tracks)) }
    }

    override suspend fun album(id: String): AlbumPage {
        val raw = callJsJson("album", mapOf("id" to id)) ?: throw SourceError.Unavailable("Empty album")
        return json.decodeFromString<AlbumPage>(raw).let { it.copy(tracks = stampTracks(it.tracks)) }
    }

    override suspend fun artist(id: String): ArtistPage {
        val raw = callJsJson("artist", mapOf("id" to id)) ?: throw SourceError.Unavailable("Empty artist")
        return json.decodeFromString<ArtistPage>(raw).let { it.copy(tracks = stampTracks(it.tracks)) }
    }

    override suspend fun liked(offset: Int): TrackPage {
        val raw = callJsJson("liked", mapOf("offset" to offset)) ?: return TrackPage()
        return json.decodeFromString<TrackPage>(raw).let { it.copy(tracks = stampTracks(it.tracks)) }
    }

    override suspend fun recent(): List<Track> {
        val raw = callJsJson("recent") ?: return emptyList()
        return json.decodeFromString<List<Track>>(raw).map(::stampTrack)
    }

    override suspend fun home(): Browse {
        val raw = callJsJson("home") ?: return Browse()
        val b = json.decodeFromString<Browse>(raw)
        return b.copy(sections = b.sections?.map { it.copy(tracks = stampTracks(it.tracks)) })
    }

    override suspend fun browse(page: String): Browse {
        val raw = callJsJson("browse", mapOf("page" to page)) ?: throw SourceError.Unavailable("Empty browse")
        val b = json.decodeFromString<Browse>(raw)
        return b.copy(sections = b.sections?.map { it.copy(tracks = stampTracks(it.tracks)) })
    }

    override suspend fun isLiked(ids: List<String>): Map<String, Boolean> {
        val raw = callJsJson("isLiked", mapOf("ids" to ids)) ?: return emptyMap()
        return json.decodeFromString(raw)
    }

    override suspend fun like(id: String, on: Boolean) {
        callJsJson("like", mapOf("id" to id, "on" to on))
    }

    override suspend fun savePlaylist(id: String, on: Boolean) {
        callJsJson("savePlaylist", mapOf("id" to id, "on" to on))
    }

    override suspend fun followArtist(id: String, on: Boolean) {
        callJsJson("followArtist", mapOf("id" to id, "on" to on))
    }

    override suspend fun saveAlbum(id: String, on: Boolean) {
        callJsJson("saveAlbum", mapOf("id" to id, "on" to on))
    }

    override suspend fun savedAlbums(offset: Int): AlbumList {
        val raw = callJsJson("savedAlbums", mapOf("offset" to offset)) ?: return AlbumList()
        return json.decodeFromString(raw)
    }

    override suspend fun shows(): List<Show> {
        val raw = callJsJson("shows") ?: return emptyList()
        return json.decodeFromString(raw)
    }

    override suspend fun show(id: String, offset: Int): ShowPage {
        val raw = callJsJson("show", mapOf("id" to id, "offset" to offset)) ?: throw SourceError.Unavailable("Empty show")
        return json.decodeFromString<ShowPage>(raw).let { it.copy(episodes = stampTracks(it.episodes)) }
    }

    override suspend fun stations(): List<Station> {
        val raw = callJsJson("stations") ?: return emptyList()
        return json.decodeFromString(raw)
    }

    override suspend fun stationNext(id: String): List<Track> {
        val raw = callJsJson("stationNext", mapOf("id" to id)) ?: return emptyList()
        return json.decodeFromString<List<Track>>(raw).map(::stampTrack)
    }

    override suspend fun comments(trackId: String, offset: Int): CommentPage {
        val raw = callJsJson("comments", mapOf("trackId" to trackId, "offset" to offset)) ?: return CommentPage()
        return json.decodeFromString(raw)
    }

    override suspend fun likeComment(trackId: String, commentId: String, on: Boolean) {
        callJsJson("likeComment", mapOf("trackId" to trackId, "commentId" to commentId, "on" to on))
    }

    override suspend fun lyrics(id: String): RawLyrics {
        val raw = callJsJson("lyrics", mapOf("id" to id)) ?: return RawLyrics()
        return json.decodeFromString(raw)
    }

    override suspend fun stream(id: String, quality: String): StreamInfo {
        val raw = callJsJson("stream", mapOf("id" to id, "quality" to quality))
            ?: throw SourceError.Unavailable("Empty stream")
        val st = json.decodeFromString<StreamInfo>(raw)
        val trimmedUrl = st.url.trim()
        val normalizedUrl = if (trimmedUrl.isNotEmpty() && !trimmedUrl.startsWith("file://") && !trimmedUrl.startsWith("/")) {
            AudioFormatInspector.encodeUrlPreservingExistingEscapes(trimmedUrl)
        } else {
            trimmedUrl
        }
        val ruleHeaders = headersFor(normalizedUrl, PluginRequestHeaders.KIND_AUDIO)
        val mergedHeaders = if (ruleHeaders.isNotEmpty() || !st.headers.isNullOrEmpty()) {
            AudioFormatInspector.mergeHttpHeadersCaseInsensitive(ruleHeaders, st.headers)
        } else {
            null
        }
        return st.copy(url = normalizedUrl, headers = mergedHeaders)
    }

    override suspend fun played(track: Track) {
        if (!can("played")) return
        runCatching { callJsJson("played", mapOf("id" to track.id)) }
    }
}
