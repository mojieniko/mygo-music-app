package com.mojieniko.mygomusic.tv.companion

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import java.util.concurrent.Executors
import com.mojieniko.mygomusic.tv.core.model.PluginManifest
import com.mojieniko.mygomusic.tv.core.model.PluginOrigin
import com.mojieniko.mygomusic.tv.core.plugin.PluginInstaller
import com.mojieniko.mygomusic.tv.core.state.AppState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.util.ArrayDeque
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory

data class TVCompanionRemoteStatus(
    val endpointURL: String,
    val deviceName: String,
    val activeSourceName: String,
    val installedPluginNames: List<String>,
    val supportsAppSync: Boolean,
    val nowPlayingTitle: String? = null
)

data class DiscoveredTVCompanion(
    val id: String,
    val name: String,
    val host: String,
    val port: Int
)

/**
 * 手机端「同步到 Apple TV / Android TV」局域网客户端（与 `TVCompanionServer` / Apple `TVCompanionSyncClient` 100% 互通）。
 */
object TVCompanionSyncClient {
    private const val MAX_SINGLE_PLUGIN_BYTES = 8 * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * 解析电视二维码、带后缀地址或 `mygo-music://tv-sync?url=...` 深链为标准化 `http://host:port/token`。
     */
    fun extractCompanionEndpoint(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val uri = runCatching { URI(trimmed) }.getOrNull()
        val schemeLower = uri?.scheme?.lowercase()
        if (schemeLower == "mygo-music" || schemeLower == "mygo-music-dev") {
            val hostLower = uri.host?.lowercase().orEmpty()
            val pathLower = uri.rawPath?.trim('/').orEmpty().lowercase()
            if (hostLower == "tv-sync" || pathLower == "tv-sync") {
                val query = uri.rawQuery.orEmpty()
                val embedded = query.split('&')
                    .mapNotNull { part ->
                        val eq = part.indexOf('=')
                        if (eq <= 0) null
                        else {
                            val k = part.substring(0, eq)
                            val v = part.substring(eq + 1)
                            if (k == "url") runCatching { URLDecoder.decode(v, "UTF-8") }.getOrNull() else null
                        }
                    }
                    .firstOrNull()
                if (!embedded.isNullOrBlank()) return extractCompanionEndpoint(embedded)
            }
            return null
        }

        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) trimmed else "http://$trimmed"
        val parsed = runCatching { URI(withScheme) }.getOrNull() ?: return null
        val pScheme = parsed.scheme?.lowercase() ?: return null
        if (pScheme != "http" && pScheme != "https") return null
        val host = parsed.host?.takeIf { it.isNotBlank() } ?: return null
        val tokenSeg = parsed.rawPath.orEmpty().split('/').firstOrNull { it.isNotBlank() } ?: return null
        val portPart = if (parsed.port > 0) ":${parsed.port}" else ""
        return "$pScheme://$host$portPart/$tokenSeg"
    }

    /**
     * 打包本机插件源码、登录态凭证、通用偏好与可选播放队列。
     */
    fun buildPayload(
        appState: AppState,
        options: TVCompanionSyncOptions = TVCompanionSyncOptions(),
        deviceName: String = "Android Phone"
    ): TVCompanionSyncPayload {
        val archives = mutableListOf<TVCompanionSyncedPluginArchive>()
        var totalBytes = 0

        if (options.includePlugins) {
            val folders = appState.pluginsDir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name }
                .orEmpty()
            for (folder in folders) {
                val manifestFile = File(folder, "plugin.json")
                if (!manifestFile.isFile) continue
                val manifest = runCatching {
                    json.decodeFromString<PluginManifest>(manifestFile.readText(Charsets.UTF_8))
                }.getOrNull() ?: continue
                if (manifest.id == "demo" || !PluginInstaller.isValidPluginID(manifest.id)) continue

                val files = mutableListOf<TVCompanionSyncedFile>()
                var pluginBytes = 0
                val basePath = folder.canonicalPath
                folder.walkTopDown().forEach { f ->
                    if (!f.isFile) return@forEach
                    val fullPath = runCatching { f.canonicalPath }.getOrNull() ?: return@forEach
                    if (!fullPath.startsWith("$basePath${File.separator}")) return@forEach
                    val rawRel = fullPath.removePrefix("$basePath${File.separator}")
                    val safeRel = TVCompanionSyncService.sanitizedRelativePath(rawRel) ?: return@forEach
                    val bytes = runCatching { f.readBytes() }.getOrNull() ?: return@forEach
                    pluginBytes += bytes.size
                    if (pluginBytes > MAX_SINGLE_PLUGIN_BYTES) return@forEach
                    files.add(TVCompanionSyncedFile(relativePath = safeRel, data = bytes))
                }
                if (files.isEmpty()) continue
                totalBytes += pluginBytes
                require(totalBytes <= TVCompanionSyncService.MAX_PAYLOAD_BYTES) { "Sync payload exceeds 32 MB limit" }
                val origin = File(folder, ".origin.json").takeIf { it.isFile }?.let { of ->
                    runCatching { json.decodeFromString<PluginOrigin>(of.readText(Charsets.UTF_8)) }.getOrNull()
                }
                archives.add(
                    TVCompanionSyncedPluginArchive(
                        id = manifest.id,
                        name = manifest.name?.takeIf { it.isNotBlank() } ?: manifest.id,
                        version = manifest.version,
                        origin = origin,
                        files = files.sortedBy { it.relativePath }
                    )
                )
            }
        }

        val pluginDataMap = LinkedHashMap<String, TVCompanionSyncedPluginData>()
        if (options.includePluginCredentials) {
            appState.flushAllPluginStorage()
            val dataFolders = appState.pluginDataDir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name }
                .orEmpty()
            for (folder in dataFolders) {
                val pid = folder.name
                if (pid == "demo" || !PluginInstaller.isValidPluginID(pid)) continue
                val settingsBytes = File(folder, "settings.json").takeIf { it.isFile }?.readBytes()
                val grantedBytes = File(folder, "granted.json").takeIf { it.isFile }?.readBytes()
                val storageBytes = File(folder, "storage.json").takeIf { it.isFile }?.readBytes()
                if (settingsBytes != null || grantedBytes != null || storageBytes != null) {
                    totalBytes += (settingsBytes?.size ?: 0) + (grantedBytes?.size ?: 0) + (storageBytes?.size ?: 0)
                    require(totalBytes <= TVCompanionSyncService.MAX_PAYLOAD_BYTES) { "Sync payload exceeds 32 MB limit" }
                    pluginDataMap[pid] = TVCompanionSyncedPluginData(
                        settingsJSON = settingsBytes,
                        grantedJSON = grantedBytes,
                        storageJSON = storageBytes
                    )
                }
            }
        }

        val s = appState.currentSettings()
        val portable = if (options.includeSettings) {
            TVCompanionPortableSettings(
                activeSourceID = appState.activeSourceId.value,
                disabledPlugins = s.disabledPlugins,
                wifiQuality = s.wifiQuality.rawValue,
                gaplessPlayback = s.gaplessPlayback,
                accentPreset = s.accentPreset.rawValue,
                stageStyle = s.stageStyle.rawValue,
                stageSparks = s.stageSparks,
                hotComments = s.hotComments,
                language = s.language.rawValue,
                githubToken = s.githubToken.takeIf { it.isNotBlank() }
            )
        } else null

        val sessionBytes = if (options.includePlaybackSession && appState.sessionFile.isFile) {
            runCatching { appState.sessionFile.readBytes() }.getOrNull()
        } else null

        return TVCompanionSyncPayload(
            version = 1,
            sourceDeviceName = deviceName,
            exportedAt = System.currentTimeMillis() / 1000.0,
            options = options,
            plugins = archives,
            pluginData = pluginDataMap,
            portableSettings = portable,
            playbackSessionJSON = sessionBytes
        )
    }

    suspend fun fetchStatus(
        endpoint: String,
        client: OkHttpClient = DualOkHttpFactory.lanDirectHttpClient
    ): Result<TVCompanionRemoteStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = extractCompanionEndpoint(endpoint)
                ?: throw IllegalArgumentException("无效的电视伴侣地址")
            val req = Request.Builder().url("$normalized/api/status").get().build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: $text")
                val obj = json.parseToJsonElement(text).jsonObject
                val deviceName = obj["deviceName"]?.jsonPrimitive?.content ?: "TV"
                val activeSourceName = obj["activeSourceName"]?.jsonPrimitive?.content.orEmpty()
                val plugins = obj["plugins"]?.jsonArray?.mapNotNull { el ->
                    runCatching { el.jsonObject["name"]?.jsonPrimitive?.content }.getOrNull()
                }.orEmpty()
                val supportsAppSync = obj["supportsAppSync"]?.jsonPrimitive?.booleanOrNull == true
                val nowPlaying = obj["nowPlaying"]?.let { np ->
                    runCatching { np.jsonObject["name"]?.jsonPrimitive?.content }.getOrNull()
                }
                TVCompanionRemoteStatus(
                    endpointURL = normalized,
                    deviceName = deviceName,
                    activeSourceName = activeSourceName,
                    installedPluginNames = plugins,
                    supportsAppSync = supportsAppSync,
                    nowPlayingTitle = nowPlaying
                )
            }
        }
    }

    suspend fun pushSyncPayload(
        payload: TVCompanionSyncPayload,
        endpoint: String,
        client: OkHttpClient = DualOkHttpFactory.lanDirectHttpClient
    ): Result<TVCompanionSyncApplyReport> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = extractCompanionEndpoint(endpoint)
                ?: throw IllegalArgumentException("无效的电视伴侣地址")
            val encoded = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
            require(encoded.size <= TVCompanionSyncService.MAX_PAYLOAD_BYTES) { "Sync payload exceeds 32 MB limit" }
            val req = Request.Builder()
                .url("$normalized/api/sync/import")
                .post(encoded.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: $text")
                runCatching { json.decodeFromString<TVCompanionSyncApplyReport>(text) }
                    .getOrDefault(TVCompanionSyncApplyReport(ok = true, sourceDeviceName = payload.sourceDeviceName))
            }
        }
    }

    suspend fun sendPlayerControl(
        endpoint: String,
        action: String,
        client: OkHttpClient = DualOkHttpFactory.lanDirectHttpClient
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = extractCompanionEndpoint(endpoint)
                ?: throw IllegalArgumentException("无效的电视伴侣地址")
            val body = buildJsonObject { put("action", action) }.toString()
            val req = Request.Builder()
                .url("$normalized/api/player/control")
                .post(body.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                val obj = json.parseToJsonElement(text).jsonObject
                obj["isPlaying"]?.jsonPrimitive?.booleanOrNull == true
            }
        }
    }
}

/**
 * 局域网 mDNS 自动发现 `_mygomusic-tv._tcp.`（内置串行 resolve 队列，避免 Android NsdManager 并发报错）。
 */
class TVCompanionNsdBrowser(context: Context) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null
    private val serviceInfoCallbacks = LinkedHashMap<String, Any>()
    private val callbackExecutor = Executors.newSingleThreadExecutor()
    private val _discoveredTVs = MutableStateFlow<List<DiscoveredTVCompanion>>(emptyList())
    val discoveredTVs: StateFlow<List<DiscoveredTVCompanion>> = _discoveredTVs.asStateFlow()

    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val mapLock = Any()
    private val foundMap = LinkedHashMap<String, DiscoveredTVCompanion>()

    fun start() {
        if (discoveryListener != null) return
        val mgr = nsdManager ?: return
        runCatching {
            val lock = multicastLock ?: wifiManager?.createMulticastLock("mygo_tv_nsd")?.apply {
                setReferenceCounted(false)
            }
            multicastLock = lock
            if (lock != null && !lock.isHeld) lock.acquire()
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String?) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                val info = serviceInfo ?: return
                if (!info.serviceType.contains("_mygomusic-tv._tcp")) return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    registerApi34Callback(mgr, info)
                } else {
                    synchronized(resolveQueue) {
                        resolveQueue.addLast(info)
                        drainNextResolve()
                    }
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo?) {
                val name = serviceInfo?.serviceName ?: return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val cb = synchronized(mapLock) { serviceInfoCallbacks.remove(name) }
                    if (cb is NsdManager.ServiceInfoCallback) {
                        runCatching { mgr.unregisterServiceInfoCallback(cb) }
                    }
                }
                synchronized(mapLock) {
                    foundMap.remove(name)
                    _discoveredTVs.value = foundMap.values.toList()
                }
            }

            override fun onDiscoveryStopped(serviceType: String?) {}
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                stop()
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
        }
        runCatching {
            mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
            discoveryListener = listener
        }.onFailure {
            stop()
        }
    }

    private fun registerApi34Callback(mgr: NsdManager, info: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val name = info.serviceName ?: return
        val existing = synchronized(mapLock) { serviceInfoCallbacks[name] }
        if (existing != null) return
        val cb = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
            override fun onServiceUpdated(updated: NsdServiceInfo) {
                val host = updated.hostAddresses.firstOrNull { it.hostAddress?.contains(':') == false }?.hostAddress
                    ?: updated.hostAddresses.firstOrNull()?.hostAddress
                if (!host.isNullOrBlank() && updated.port > 0) {
                    val item = DiscoveredTVCompanion(
                        id = "${updated.serviceName}@$host:${updated.port}",
                        name = updated.serviceName,
                        host = host,
                        port = updated.port
                    )
                    synchronized(mapLock) {
                        foundMap[updated.serviceName] = item
                        _discoveredTVs.value = foundMap.values.toList()
                    }
                }
            }

            override fun onServiceLost() {
                synchronized(mapLock) {
                    foundMap.remove(name)
                    _discoveredTVs.value = foundMap.values.toList()
                }
            }

            override fun onServiceInfoCallbackUnregistered() {}
        }
        synchronized(mapLock) { serviceInfoCallbacks[name] = cb }
        runCatching {
            mgr.registerServiceInfoCallback(info, callbackExecutor, cb)
        }.onFailure {
            synchronized(mapLock) { serviceInfoCallbacks.remove(name) }
        }
    }

    private fun drainNextResolve() {
        val mgr = nsdManager ?: return
        if (resolving) return
        val next = resolveQueue.pollFirst() ?: return
        resolving = true
        runCatching {
            mgr.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                    synchronized(resolveQueue) {
                        resolving = false
                        drainNextResolve()
                    }
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo?) {
                    val info = serviceInfo
                    @Suppress("DEPRECATION")
                    val host = info?.host?.hostAddress
                    if (info != null && !host.isNullOrBlank() && info.port > 0) {
                        val item = DiscoveredTVCompanion(
                            id = "${info.serviceName}@$host:${info.port}",
                            name = info.serviceName,
                            host = host,
                            port = info.port
                        )
                        synchronized(mapLock) {
                            foundMap[info.serviceName] = item
                            _discoveredTVs.value = foundMap.values.toList()
                        }
                    }
                    synchronized(resolveQueue) {
                        resolving = false
                        drainNextResolve()
                    }
                }
            })
        }.onFailure {
            resolving = false
        }
    }

    fun stop() {
        val listener = discoveryListener
        discoveryListener = null
        synchronized(resolveQueue) {
            resolveQueue.clear()
            resolving = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val callbacks = synchronized(mapLock) {
                val copy = serviceInfoCallbacks.values.toList()
                serviceInfoCallbacks.clear()
                copy
            }
            callbacks.forEach { cb ->
                if (cb is NsdManager.ServiceInfoCallback) {
                    runCatching { nsdManager?.unregisterServiceInfoCallback(cb) }
                }
            }
        }
        if (listener != null) {
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        synchronized(mapLock) {
            foundMap.clear()
            _discoveredTVs.value = emptyList()
        }
        runCatching {
            multicastLock?.takeIf { it.isHeld }?.release()
        }
    }

    companion object {
        private const val SERVICE_TYPE = "_mygomusic-tv._tcp."
    }
}
