package com.mojieniko.mygomusic.tv.core.state

import android.os.Build
import com.mojieniko.mygomusic.tv.companion.TVCompanionDelegate
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.local.EpisodeProgressStore
import com.mojieniko.mygomusic.tv.core.local.LocalMusicSource
import com.mojieniko.mygomusic.tv.core.local.OfflineDownloadStore
import com.mojieniko.mygomusic.tv.core.local.OfflineTrackRecord
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import com.mojieniko.mygomusic.tv.core.player.AudioFormatInspector
import okhttp3.Request
import com.mojieniko.mygomusic.tv.core.model.Account
import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.AlbumPage
import com.mojieniko.mygomusic.tv.core.model.AppSettings
import com.mojieniko.mygomusic.tv.core.model.ArtistPage
import com.mojieniko.mygomusic.tv.core.model.Browse
import com.mojieniko.mygomusic.tv.core.model.Comment
import com.mojieniko.mygomusic.tv.core.model.CommunityPluginEntry
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.MusicSource
import com.mojieniko.mygomusic.tv.core.model.Playlist
import com.mojieniko.mygomusic.tv.core.model.PluginLoadFailure
import com.mojieniko.mygomusic.tv.core.model.PluginOrigin
import com.mojieniko.mygomusic.tv.core.model.PluginRequestHeaders
import com.mojieniko.mygomusic.tv.core.model.SavedPlaybackSession
import com.mojieniko.mygomusic.tv.core.model.SearchKind
import com.mojieniko.mygomusic.tv.core.model.SearchResult
import com.mojieniko.mygomusic.tv.core.model.Show
import com.mojieniko.mygomusic.tv.core.model.SignInPrompt
import com.mojieniko.mygomusic.tv.core.model.Station
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.model.WebSignInRequest
import com.mojieniko.mygomusic.tv.core.player.PlayerEngine
import com.mojieniko.mygomusic.tv.core.plugin.PluginInstaller
import com.mojieniko.mygomusic.tv.core.plugin.QuickJSPluginSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * 全局应用状态中心：承载插件、账号、首页、搜索、音乐库、评论、扫码与伴侣网页 Cookie 登录。
 */
class AppState(
    val baseDataDir: File,
    val localSource: LocalMusicSource,
    val player: PlayerEngine,
    private val allowWebSignInWithQR: Boolean = false,
    private val defaultDeviceName: String = "Android TV"
) : TVCompanionDelegate {

    override val deviceName: String
        get() = Build.MODEL?.takeIf { it.isNotBlank() } ?: defaultDeviceName

    private val _isOnCellularNetwork = MutableStateFlow(false)
    val isOnCellularNetwork: StateFlow<Boolean> = _isOnCellularNetwork.asStateFlow()

    /**
     * 更新网络制式：离线时冻结当前状态，避免缓存键在 Wi-Fi/蜂窝之间漂移。
     */
    fun updateNetworkType(isConnected: Boolean, isCellular: Boolean) {
        if (!isConnected) return
        _isOnCellularNetwork.value = isCellular
    }

    /**
     * 按当前网络制式解析生效的流媒体音质（Wi-Fi 走 wifiQuality，蜂窝走 cellularQuality）。
     */
    fun resolveEffectiveStreamingQuality(): com.mojieniko.mygomusic.tv.core.model.AudioQuality {
        val s = _settings.value
        return if (_isOnCellularNetwork.value) s.cellularQuality else s.wifiQuality
    }

    override val pluginsDir: File = File(baseDataDir, "plugins").apply { mkdirs() }
    override val pluginDataDir: File = File(baseDataDir, "plugin-data").apply { mkdirs() }
    override val sessionFile: File = File(baseDataDir, "session.json")
    private val settingsFile: File = File(baseDataDir, "settings.json")

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _pluginSources = MutableStateFlow<List<QuickJSPluginSource>>(emptyList())
    val pluginSources: StateFlow<List<QuickJSPluginSource>> = _pluginSources.asStateFlow()

    private val _pluginOrigins = MutableStateFlow<Map<String, PluginOrigin>>(emptyMap())
    val pluginOrigins: StateFlow<Map<String, PluginOrigin>> = _pluginOrigins.asStateFlow()

    private val _pluginLoadFailures = MutableStateFlow<List<PluginLoadFailure>>(emptyList())
    val pluginLoadFailures: StateFlow<List<PluginLoadFailure>> = _pluginLoadFailures.asStateFlow()

    private val _activeSourceId = MutableStateFlow(_settings.value.source)
    val activeSourceId: StateFlow<String> = _activeSourceId.asStateFlow()

    private val _accountsBySource = MutableStateFlow<Map<String, Account>>(emptyMap())
    val accountsBySource: StateFlow<Map<String, Account>> = _accountsBySource.asStateFlow()

    private val _homeBrowse = MutableStateFlow<Browse?>(null)
    val homeBrowse: StateFlow<Browse?> = _homeBrowse.asStateFlow()

    private val _isLoadingHome = MutableStateFlow(true)
    val isLoadingHome: StateFlow<Boolean> = _isLoadingHome.asStateFlow()

    private val _homeError = MutableStateFlow<String?>(null)
    val homeError: StateFlow<String?> = _homeError.asStateFlow()

    private val _recentTracks = MutableStateFlow<List<Track>>(emptyList())
    val recentTracks: StateFlow<List<Track>> = _recentTracks.asStateFlow()

    private val _likedTracks = MutableStateFlow<List<Track>>(emptyList())
    val likedTracks: StateFlow<List<Track>> = _likedTracks.asStateFlow()

    private val _myPlaylists = MutableStateFlow<List<Playlist>>(emptyList())
    val myPlaylists: StateFlow<List<Playlist>> = _myPlaylists.asStateFlow()

    private val _savedPlaylists = MutableStateFlow<List<Playlist>>(emptyList())
    val savedPlaylists: StateFlow<List<Playlist>> = _savedPlaylists.asStateFlow()

    private val _savedAlbums = MutableStateFlow<List<Album>>(emptyList())
    val savedAlbums: StateFlow<List<Album>> = _savedAlbums.asStateFlow()

    private val _stations = MutableStateFlow<List<Station>>(emptyList())
    val stations: StateFlow<List<Station>> = _stations.asStateFlow()

    private val _shows = MutableStateFlow<List<Show>>(emptyList())
    val shows: StateFlow<List<Show>> = _shows.asStateFlow()

    private val _likedMap = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val likedMap: StateFlow<Map<String, Boolean>> = _likedMap.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchKind = MutableStateFlow(SearchKind.TRACKS)
    val searchKind: StateFlow<SearchKind> = _searchKind.asStateFlow()

    private val _searchResult = MutableStateFlow(SearchResult())
    val searchResult: StateFlow<SearchResult> = _searchResult.asStateFlow()

    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()
    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()
    private val _isLoadingMoreSearch = MutableStateFlow(false)
    val isLoadingMoreSearch: StateFlow<Boolean> = _isLoadingMoreSearch.asStateFlow()
    private var searchJob: Job? = null

    private data class TimedCacheEntry<T>(val value: T, val savedAtMs: Long)
    private val cacheLock = Any()
    private val artistPageCache = object : LinkedHashMap<String, TimedCacheEntry<ArtistPage>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TimedCacheEntry<ArtistPage>>?): Boolean = size > 24
    }
    private val albumPageCache = object : LinkedHashMap<String, TimedCacheEntry<AlbumPage>>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TimedCacheEntry<AlbumPage>>?): Boolean = size > 24
    }
    private val pageCacheTtlMs = 10 * 60 * 1000L

    private val _comments = MutableStateFlow<List<Comment>>(emptyList())
    val comments: StateFlow<List<Comment>> = _comments.asStateFlow()

    private val _commentTotal = MutableStateFlow(0)
    val commentTotal: StateFlow<Int> = _commentTotal.asStateFlow()

    private val _isLoadingComments = MutableStateFlow(false)
    val isLoadingComments: StateFlow<Boolean> = _isLoadingComments.asStateFlow()

    private val _commentsHasMore = MutableStateFlow(false)
    val commentsHasMore: StateFlow<Boolean> = _commentsHasMore.asStateFlow()
    private var commentsOffset = 0
    private var commentsTrack: Track? = null
    private var commentsGen = 0L
    private var refreshJob: Job? = null
    private var refreshGen = 0L

    private val _communityPlugins = MutableStateFlow<List<CommunityPluginEntry>>(emptyList())
    val communityPlugins: StateFlow<List<CommunityPluginEntry>> = _communityPlugins.asStateFlow()

    private val _isLoadingCommunity = MutableStateFlow(false)
    val isLoadingCommunity: StateFlow<Boolean> = _isLoadingCommunity.asStateFlow()

    private val _installingPluginRepos = MutableStateFlow<Set<String>>(emptySet())
    val installingPluginRepos: StateFlow<Set<String>> = _installingPluginRepos.asStateFlow()

    private val _availablePluginUpdates = MutableStateFlow<Map<String, String>>(emptyMap())
    val availablePluginUpdates: StateFlow<Map<String, String>> = _availablePluginUpdates.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _updatingPluginIds = MutableStateFlow<Set<String>>(emptySet())
    val updatingPluginIds: StateFlow<Set<String>> = _updatingPluginIds.asStateFlow()

    private val _installError = MutableStateFlow<String?>(null)
    val installError: StateFlow<String?> = _installError.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // 登录状态
    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _signInPrompt = MutableStateFlow<SignInPrompt?>(null)
    val signInPrompt: StateFlow<SignInPrompt?> = _signInPrompt.asStateFlow()

    private val _signInError = MutableStateFlow<String?>(null)
    val signInError: StateFlow<String?> = _signInError.asStateFlow()

    private val _signInTargetSourceId = MutableStateFlow<String?>(null)
    val signInTargetSourceId: StateFlow<String?> = _signInTargetSourceId.asStateFlow()

    private val _activeWebSignInRequest = MutableStateFlow<WebSignInRequest?>(null)
    val activeWebSignInRequest: StateFlow<WebSignInRequest?> = _activeWebSignInRequest.asStateFlow()

    private val _activeExternalAuthUrl = MutableStateFlow<String?>(null)
    val activeExternalAuthUrl: StateFlow<String?> = _activeExternalAuthUrl.asStateFlow()

    val offlineStore = OfflineDownloadStore(File(baseDataDir, "offline"))
    val episodeProgressStore = EpisodeProgressStore(File(baseDataDir, "episode_progress.json"))

    private val _offlineTracks = MutableStateFlow(offlineStore.allRecords())
    val offlineTracks: StateFlow<List<OfflineTrackRecord>> = _offlineTracks.asStateFlow()

    private val _downloadedTrackKeys = MutableStateFlow(offlineStore.downloadedKeys())
    val downloadedTrackKeys: StateFlow<Set<String>> = _downloadedTrackKeys.asStateFlow()

    private val _downloadingTrackKeys = MutableStateFlow<Set<String>>(emptySet())
    val downloadingTrackKeys: StateFlow<Set<String>> = _downloadingTrackKeys.asStateFlow()

    fun isTrackDownloaded(track: Track): Boolean = track.compositeKey in _downloadedTrackKeys.value

    fun flushAllPluginStorage() {
        _pluginSources.value.forEach { runCatching { it.flushStorage() } }
    }

    suspend fun downloadTrackForOffline(track: Track) {
        if (track.source == LocalMusicSource.SOURCE_ID || track.unavailable == true) return
        val compKey = track.compositeKey
        if (offlineStore.isDownloaded(compKey) || compKey in _downloadingTrackKeys.value) return
        val sid = track.source ?: _activeSourceId.value
        val src = sourceForId(sid) ?: run {
            showToast(I18n.t("Download failed"))
            return
        }
        _downloadingTrackKeys.value = _downloadingTrackKeys.value + compKey
        var tempAudio: File? = null
        try {
            val ok = withContext(Dispatchers.IO) {
                val quality = resolveEffectiveStreamingQuality().rawValue
                val streamInfo = src.stream(track.id, quality)
                val rawUrl = streamInfo.url.trim()
                if (rawUrl.isBlank() || AudioFormatInspector.isHlsStream(rawUrl, streamInfo.type) ||
                    AudioFormatInspector.detectUnsupportedAudioFormat(rawUrl, streamInfo.type) != null
                ) {
                    return@withContext false
                }
                val tmp = File.createTempFile("mygo-offline-", ".dat", baseDataDir)
                tempAudio = tmp
                val reqBuilder = Request.Builder().url(rawUrl)
                streamInfo.headers?.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k, v) }
                val mimeType: String?
                DualOkHttpFactory.audioStreamHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext false
                    val body = resp.body ?: return@withContext false
                    val ct = resp.header("Content-Type")?.lowercase().orEmpty()
                    if (ct.contains("text/html") || ct.contains("application/json")) return@withContext false
                    mimeType = ct
                    tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
                }
                if (tmp.length() <= 0L) return@withContext false
                val ext = OfflineDownloadStore.preferredAudioExt(streamInfo.type, mimeType, rawUrl)
                val rawLyrics = if (src.can("lyrics") && !track.isEpisode) {
                    runCatching { src.lyrics(track.id) }.getOrNull()
                } else null
                val (lrcText, trText) = OfflineDownloadStore.serializeRawLyrics(rawLyrics)
                val coverBytes = track.album.imageUrl?.takeIf { it.startsWith("http") }?.let { imgUrl ->
                    runCatching {
                        val imgReq = Request.Builder().url(imgUrl).apply {
                            imageHeaders(imgUrl).forEach { (k, v) -> header(k, v) }
                        }.build()
                        DualOkHttpFactory.externalHttpClient.newCall(imgReq).execute().use { r ->
                            if (r.isSuccessful) r.body?.bytes() else null
                        }
                    }.getOrNull()
                }
                offlineStore.saveDownloadedTrack(track, tmp, ext, lrcText, trText, coverBytes)
                true
            }
            if (ok) {
                _offlineTracks.value = offlineStore.allRecords()
                _downloadedTrackKeys.value = offlineStore.downloadedKeys()
                showToast(I18n.t("Downloaded for offline playback"))
            } else {
                showToast(I18n.t("Download failed"))
            }
        } catch (_: Exception) {
            showToast(I18n.t("Download failed"))
        } finally {
            runCatching { tempAudio?.delete() }
            _downloadingTrackKeys.value = _downloadingTrackKeys.value - compKey
        }
    }

    suspend fun downloadTracksForOffline(tracks: List<Track>) {
        val targets = tracks.filter {
            it.source != LocalMusicSource.SOURCE_ID && it.unavailable != true && !isTrackDownloaded(it)
        }
        if (targets.isEmpty()) {
            showToast(I18n.t("Already downloaded"))
            return
        }
        var okCount = 0
        for (track in targets) {
            val before = isTrackDownloaded(track)
            downloadTrackForOffline(track)
            if (!before && isTrackDownloaded(track)) okCount += 1
        }
        showToast("已离线下载 $okCount / ${targets.size} 首")
    }

    fun removeOfflineDownload(compositeKey: String) {
        if (offlineStore.delete(compositeKey)) {
            _offlineTracks.value = offlineStore.allRecords()
            _downloadedTrackKeys.value = offlineStore.downloadedKeys()
            showToast(I18n.t("Removed offline download"))
        }
    }

    fun clearAllOfflineDownloads() {
        offlineStore.clearAll()
        _offlineTracks.value = emptyList()
        _downloadedTrackKeys.value = emptySet()
        showToast(I18n.t("Cleared offline downloads"))
    }

    private var webSignInDeferred: CompletableDeferred<String>? = null
    private var signInJob: Job? = null
    private var signInGeneration: Long = 0L

    init {
        I18n.setLanguage(_settings.value.language)
        player.updateGapless(_settings.value.gaplessPlayback)
        player.onNotice = { showToast(it) }
        player.offlineFileResolver = { track -> offlineStore.audioFile(track.compositeKey) }
        player.offlineLyricsResolver = { track -> offlineStore.lyrics(track.compositeKey) }
        player.episodePositionProvider = { key -> episodeProgressStore.resumePosition(key) }
        player.onEpisodeProgressUpdated = { key, pos, dur -> episodeProgressStore.saveProgress(key, pos, dur) }
        ArtworkLoader.headersProvider = { url -> imageHeaders(url) }
        // 冷启动秒开流水线：
        // 1) 极速并发读取活跃音源 HomeSnapshot + session + 仅初始化活跃插件文件夹；
        // 2) 立刻上屏真实快照并让活跃插件独占第一顺位拉取 home()；
        // 3) 延后在后台加载其余非活跃插件、本地曲库扫描、账号信息与歌词补拉。
        scope.launch {
            val activeIdAtStart = _activeSourceId.value
            val fastSnap = withContext(Dispatchers.IO) {
                val homeSnapJob = async { readHomeSnapshotFromDisk(activeIdAtStart) }
                val sessionJob = async { readSavedSessionFromDisk() }
                val activePluginJob = async { loadSinglePluginById(activeIdAtStart) }
                FastStartupSnapshot(
                    homeSnapshot = homeSnapJob.await(),
                    savedSession = sessionJob.await(),
                    activePlugin = activePluginJob.await()
                )
            }
            fastSnap.homeSnapshot?.let { applyHomeSnapshot(it) }
            fastSnap.activePlugin?.let { (src, origin) ->
                attachPluginCallbacks(src)
                _pluginSources.value = listOf(src)
                if (origin != null) {
                    _pluginOrigins.value = _pluginOrigins.value + (src.manifest.id to origin)
                }
            }
            if (fastSnap.savedSession != null && fastSnap.savedSession.queue.isNotEmpty()) {
                player.restoreSession(fastSnap.savedSession, fetchLyricsImmediately = false)
            }
            if (fastSnap.activePlugin != null || activeIdAtStart == LocalMusicSource.SOURCE_ID) {
                requestRefreshActiveSource()
            }

            // 后台低优先级补齐其余插件与本地曲库（不释放已挂载的活跃插件实例）
            launch(Dispatchers.IO) {
                localSource.rescan()
                val alreadyLoadedId = fastSnap.activePlugin?.first?.manifest?.id
                val loadRes = loadPluginFoldersFromDisk(skipPluginIds = setOfNotNull(alreadyLoadedId))
                val mergedSources = buildList {
                    fastSnap.activePlugin?.first?.let { add(it) }
                    addAll(loadRes.first)
                }.sortedBy { it.pluginDir.name }
                val mergedOrigins = LinkedHashMap<String, PluginOrigin>()
                fastSnap.activePlugin?.let { (s, o) -> if (o != null) mergedOrigins[s.manifest.id] = o }
                mergedOrigins.putAll(loadRes.second)

                withContext(Dispatchers.Main.immediate) {
                    val prevActiveId = _activeSourceId.value
                    _pluginSources.value = mergedSources
                    _pluginOrigins.value = mergedOrigins
                    _pluginLoadFailures.value = loadRes.third
                    val curId = _activeSourceId.value
                    if (sourceForId(curId) == null || !isSourceEnabled(curId)) {
                        val firstEnabled = mergedSources.firstOrNull { isSourceEnabled(it.manifest.id) }?.manifest?.id
                            ?: LocalMusicSource.SOURCE_ID
                        _activeSourceId.value = firstEnabled
                    }
                    if (_activeSourceId.value != prevActiveId || fastSnap.activePlugin == null) {
                        clearSourceData()
                        readHomeSnapshotFromDisk(_activeSourceId.value)?.let { applyHomeSnapshot(it) }
                        requestRefreshActiveSource()
                    }
                }

                // 延迟 1.5s 再刷新各插件账号态与恢复曲目歌词，避免与首屏 home() 争抢 QuickJS 线程
                delay(1_500L)
                val map = LinkedHashMap<String, Account>()
                val ordered = mergedSources.sortedByDescending { it.manifest.id == _activeSourceId.value }
                for (p in ordered) {
                    if (!p.can("account")) continue
                    runCatching { p.account() }.getOrNull()?.let { map[p.manifest.id] = it }
                }
                _accountsBySource.value = map
                player.refreshCurrentTrackLyricsIfNeeded()
            }
        }
    }

    private data class FastStartupSnapshot(
        val homeSnapshot: HomeSnapshot?,
        val savedSession: SavedPlaybackSession?,
        val activePlugin: Pair<QuickJSPluginSource, PluginOrigin?>?
    )

    @Serializable
    internal data class HomeSnapshot(
        val sourceId: String = "",
        val homeBrowse: Browse? = null,
        val recentTracks: List<Track> = emptyList(),
        val myPlaylists: List<Playlist> = emptyList(),
        val savedPlaylists: List<Playlist> = emptyList(),
        val savedAlbums: List<Album> = emptyList(),
        val stations: List<Station> = emptyList(),
        val shows: List<Show> = emptyList(),
        val savedAtMs: Long = 0L
    )

    private fun homeSnapshotFile(sourceId: String): File {
        val safe = sourceId.ifBlank { LocalMusicSource.SOURCE_ID }.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(baseDataDir, "home-cache-$safe.json")
    }

    internal fun readHomeSnapshotFromDisk(sourceId: String): HomeSnapshot? = runCatching {
        val f = homeSnapshotFile(sourceId)
        if (!f.isFile || f.length() == 0L) return null
        val snap = json.decodeFromString<HomeSnapshot>(f.readText(Charsets.UTF_8))
        snap.takeIf { it.homeBrowse != null || it.recentTracks.isNotEmpty() || it.myPlaylists.isNotEmpty() }
    }.getOrNull()

    private fun saveHomeSnapshotToDisk(sourceId: String) {
        val snap = HomeSnapshot(
            sourceId = sourceId,
            homeBrowse = _homeBrowse.value,
            recentTracks = _recentTracks.value.take(40),
            myPlaylists = _myPlaylists.value.take(40),
            savedPlaylists = _savedPlaylists.value.take(40),
            savedAlbums = _savedAlbums.value.take(40),
            stations = _stations.value.take(40),
            shows = _shows.value.take(40),
            savedAtMs = System.currentTimeMillis()
        )
        if (snap.homeBrowse == null && snap.recentTracks.isEmpty() && snap.myPlaylists.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val target = homeSnapshotFile(sourceId)
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, "${target.name}.tmp")
                tmp.writeText(json.encodeToString(snap), Charsets.UTF_8)
                tmp.renameTo(target)
            }
        }
    }

    private fun applyHomeSnapshot(snap: HomeSnapshot) {
        _homeBrowse.value = snap.homeBrowse
        _recentTracks.value = snap.recentTracks
        _myPlaylists.value = snap.myPlaylists
        _savedPlaylists.value = snap.savedPlaylists
        _savedAlbums.value = snap.savedAlbums
        _stations.value = snap.stations
        _shows.value = snap.shows
        _homeError.value = null
        _isLoadingHome.value = false
    }

    private fun attachPluginCallbacks(src: QuickJSPluginSource) {
        val pid = src.manifest.id
        src.onSignInPrompt = { prompt ->
            if (_signInTargetSourceId.value == pid || _signInTargetSourceId.value == null) {
                _signInTargetSourceId.value = pid
                _signInPrompt.value = prompt
            }
        }
        src.onOpenURL = { url ->
            if (_signInTargetSourceId.value == pid || _signInTargetSourceId.value == null) {
                _signInTargetSourceId.value = pid
                _activeExternalAuthUrl.value = url
            }
        }
        src.onWebSignIn = { req -> awaitWebSignInFromCompanion(req) }
    }

    private fun loadSinglePluginById(targetId: String): Pair<QuickJSPluginSource, PluginOrigin?>? {
        if (targetId.isBlank() || targetId == LocalMusicSource.SOURCE_ID) return null
        val folders = pluginsDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }.orEmpty()
        // 优先匹配与 targetId 同名的目录（绝大多数情况 1 次命中）
        val direct = folders.firstOrNull { it.name == targetId }
        val candidates = if (direct != null) listOf(direct) else folders.filter { f ->
            val mf = File(f, "plugin.json")
            mf.isFile && runCatching { mf.readText(Charsets.UTF_8).contains("\"$targetId\"") }.getOrDefault(false)
        }
        for (folder in candidates) {
            runCatching {
                val src = QuickJSPluginSource(folder, pluginDataDir, allowWebSignInWithQR = allowWebSignInWithQR)
                if (src.manifest.id == targetId) {
                    val originFile = File(folder, ".origin.json")
                    val origin = if (originFile.isFile) {
                        runCatching { json.decodeFromString<PluginOrigin>(originFile.readText(Charsets.UTF_8)) }.getOrNull()
                    } else null
                    return src to origin
                } else {
                    src.dispose()
                }
            }
        }
        return null
    }

    private fun loadSettings(): AppSettings = runCatching {
        if (settingsFile.isFile) json.decodeFromString<AppSettings>(settingsFile.readText(Charsets.UTF_8))
        else AppSettings()
    }.getOrDefault(AppSettings())

    override fun currentSettings(): AppSettings = _settings.value

    override fun applySettings(settings: AppSettings) {
        val prev = _settings.value
        _settings.value = settings
        I18n.setLanguage(settings.language)
        player.updateGapless(settings.gaplessPlayback)
        if (prev.wifiQuality != settings.wifiQuality ||
            prev.cellularQuality != settings.cellularQuality ||
            prev.quality != settings.quality
        ) {
            player.invalidatePrefetch()
        }
        runCatching {
            settingsFile.parentFile?.mkdirs()
            settingsFile.writeText(json.encodeToString(settings), Charsets.UTF_8)
        }
    }

    fun updateSettings(block: (AppSettings) -> AppSettings) {
        applySettings(block(_settings.value))
    }

    val activeSource: MusicSource
        get() = sourceForId(_activeSourceId.value) ?: localSource

    val enabledSources: List<MusicSource>
        get() = _pluginSources.value.filter { isSourceEnabled(it.manifest.id) } + localSource

    fun isSourceEnabled(id: String): Boolean =
        id == LocalMusicSource.SOURCE_ID || id !in _settings.value.disabledPlugins

    fun sourceForId(id: String?): MusicSource? {
        if (id.isNullOrEmpty() || id == LocalMusicSource.SOURCE_ID) return localSource
        return _pluginSources.value.firstOrNull { it.manifest.id == id }
    }

    fun imageHeaders(url: String): Map<String, String> {
        val merged = LinkedHashMap<String, String>()
        for (p in _pluginSources.value) {
            merged.putAll(p.headersFor(url, PluginRequestHeaders.KIND_IMAGE))
        }
        return merged
    }

    private fun clearPageCaches() {
        synchronized(cacheLock) {
            artistPageCache.clear()
            albumPageCache.clear()
        }
    }

    private fun clearSourceData() {
        searchJob?.cancel()
        searchJob = null
        _homeBrowse.value = null
        _homeError.value = null
        _recentTracks.value = emptyList()
        _likedTracks.value = emptyList()
        _myPlaylists.value = emptyList()
        _savedPlaylists.value = emptyList()
        _savedAlbums.value = emptyList()
        _stations.value = emptyList()
        _shows.value = emptyList()
        _searchResult.value = SearchResult()
        _searchSuggestions.value = emptyList()
        _isSearching.value = false
        clearPageCaches()
    }

    private fun loadPluginFoldersFromDisk(
        skipPluginIds: Set<String> = emptySet()
    ): Triple<List<QuickJSPluginSource>, Map<String, PluginOrigin>, List<PluginLoadFailure>> {
        val loaded = mutableListOf<QuickJSPluginSource>()
        val origins = LinkedHashMap<String, PluginOrigin>()
        val failures = mutableListOf<PluginLoadFailure>()

        pluginsDir.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedBy { it.name }
            ?.forEach { folder ->
                if (skipPluginIds.isNotEmpty() && folder.name in skipPluginIds) return@forEach
                try {
                    val src = QuickJSPluginSource(folder, pluginDataDir, allowWebSignInWithQR = allowWebSignInWithQR)
                    if (src.manifest.id in skipPluginIds) {
                        src.dispose()
                        return@forEach
                    }
                    attachPluginCallbacks(src)
                    loaded.add(src)
                    val originFile = File(folder, ".origin.json")
                    if (originFile.isFile) {
                        runCatching {
                            origins[src.manifest.id] = json.decodeFromString(originFile.readText(Charsets.UTF_8))
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("MyGoPlugins", "Failed to load plugin ${folder.name}", e)
                    failures.add(PluginLoadFailure(folder.name, folder.path, e.message ?: "Load failed"))
                }
            }
        return Triple(loaded, origins, failures)
    }

    private fun applyLoadedPlugins(
        loaded: List<QuickJSPluginSource>,
        origins: Map<String, PluginOrigin>,
        failures: List<PluginLoadFailure>
    ) {
        val prevActiveId = _activeSourceId.value
        val oldPlugins = _pluginSources.value
        _pluginSources.value = loaded
        _pluginOrigins.value = origins
        _pluginLoadFailures.value = failures
        // 清理已移除插件的更新标记
        val loadedIds = loaded.map { it.manifest.id }.toSet()
        _availablePluginUpdates.value = _availablePluginUpdates.value.filterKeys { it in loadedIds }

        val curId = _activeSourceId.value
        val shouldAutoSwitchFromEmptyLocal = oldPlugins.isEmpty() &&
            curId == LocalMusicSource.SOURCE_ID &&
            localSource.trackCount() == 0
        if (shouldAutoSwitchFromEmptyLocal || sourceForId(curId) == null || !isSourceEnabled(curId)) {
            val firstEnabled = loaded.firstOrNull { isSourceEnabled(it.manifest.id) }?.manifest?.id
                ?: LocalMusicSource.SOURCE_ID
            _activeSourceId.value = firstEnabled
            if (shouldAutoSwitchFromEmptyLocal && firstEnabled != LocalMusicSource.SOURCE_ID) {
                updateSettings { it.copy(source = firstEnabled) }
            }
        }
        if (_activeSourceId.value != prevActiveId) {
            clearSourceData()
            requestRefreshActiveSource()
        }

        // 旧插件实例放到后台安全释放
        if (oldPlugins.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                oldPlugins.forEach { runCatching { it.dispose() } }
            }
        }

        // 异步刷新各插件账号信息
        scope.launch(Dispatchers.IO) {
            val map = LinkedHashMap<String, Account>()
            for (p in loaded) {
                if (!p.can("account")) continue
                runCatching { p.account() }.getOrNull()?.let { map[p.manifest.id] = it }
            }
            _accountsBySource.value = map
        }
    }

    override fun reloadPlugins() {
        val (loaded, origins, failures) = loadPluginFoldersFromDisk()
        applyLoadedPlugins(loaded, origins, failures)
    }

    override fun switchSource(sourceId: String): Boolean {
        val src = sourceForId(sourceId) ?: return false
        if (!isSourceEnabled(sourceId)) return false
        val newId = src.info().id
        _activeSourceId.value = newId
        updateSettings { it.copy(source = newId) }
        clearSourceData()
        readHomeSnapshotFromDisk(newId)?.let { applyHomeSnapshot(it) }
        requestRefreshActiveSource()
        return true
    }

    override fun togglePlugin(pluginId: String, enabled: Boolean) {
        updateSettings { s ->
            val set = s.disabledPlugins.toMutableSet()
            if (enabled) set.remove(pluginId) else set.add(pluginId)
            s.copy(disabledPlugins = set.sorted())
        }
        if (!enabled && _activeSourceId.value == pluginId) {
            val next = enabledSources.firstOrNull()?.info()?.id ?: LocalMusicSource.SOURCE_ID
            switchSource(next)
        }
    }

    fun removePlugin(pluginId: String) {
        _pluginSources.value.firstOrNull { it.manifest.id == pluginId }?.dispose()
        File(pluginsDir, pluginId).deleteRecursively()
        reloadPlugins()
        showToast("已移除插件")
    }

    fun requestRefreshActiveSource() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            refreshActiveSource()
        }
    }

    suspend fun refreshActiveSource() {
        val gen = ++refreshGen
        val expectedSourceId = _activeSourceId.value
        val src = sourceForId(expectedSourceId) ?: localSource
        fun isStale(): Boolean = gen != refreshGen || _activeSourceId.value != expectedSourceId

        val hasWarmSnapshot = _homeBrowse.value != null || _recentTracks.value.isNotEmpty() || _myPlaylists.value.isNotEmpty()
        if (!hasWarmSnapshot) {
            _isLoadingHome.value = true
        }
        _homeError.value = null
        try {
            // 阶段 A：首页主内容独占 QuickJS 通道，避免 8 个接口同时踩踏堵死首屏 home()
            var loadedRecentInStageA = false
            if (src.can("home")) {
                try {
                    val browse = src.home()
                    if (!isStale()) {
                        _homeBrowse.value = browse
                        _isLoadingHome.value = false
                        saveHomeSnapshotToDisk(expectedSourceId)
                    }
                } catch (e: Exception) {
                    if (!isStale()) {
                        if (!hasWarmSnapshot) {
                            _homeError.value = e.message ?: I18n.t("Nothing here yet")
                        }
                        _isLoadingHome.value = false
                    }
                }
            } else if (src.can("recent")) {
                loadedRecentInStageA = true
                val rec = runCatching { src.recent() }.getOrDefault(emptyList())
                if (!isStale()) {
                    _recentTracks.value = rec
                    _isLoadingHome.value = false
                    saveHomeSnapshotToDisk(expectedSourceId)
                }
            } else {
                if (!isStale()) _isLoadingHome.value = false
            }

            if (isStale()) return

            // 阶段 B：首屏就绪后并发补齐次要音乐库与发现区数据
            coroutineScope {
                if (!loadedRecentInStageA) {
                    if (src.can("recent")) launch {
                        val rec = runCatching { src.recent() }.getOrDefault(emptyList())
                        if (!isStale()) _recentTracks.value = rec
                    } else if (!hasWarmSnapshot) {
                        if (!isStale()) _recentTracks.value = emptyList()
                    }
                }
                if (src.can("liked")) launch {
                    val liked = runCatching { src.liked(0).tracks.orEmpty() }.getOrDefault(emptyList())
                    if (!isStale()) {
                        _likedTracks.value = liked
                        if (liked.isNotEmpty()) {
                            val merged = LinkedHashMap(_likedMap.value)
                            liked.forEach { merged[it.compositeKey] = true }
                            _likedMap.value = merged
                        }
                    }
                } else if (!hasWarmSnapshot) {
                    if (!isStale()) _likedTracks.value = emptyList()
                }
                if (src.can("playlists")) launch {
                    val pls = runCatching { src.playlists() }.getOrDefault(emptyList())
                    if (!isStale()) _myPlaylists.value = pls
                } else if (!hasWarmSnapshot) {
                    if (!isStale()) _myPlaylists.value = emptyList()
                }
                if (src.can("savedPlaylists")) launch {
                    val spls = runCatching { src.savedPlaylists() }.getOrDefault(emptyList())
                    if (!isStale()) _savedPlaylists.value = spls
                } else if (!hasWarmSnapshot) {
                    if (!isStale()) _savedPlaylists.value = emptyList()
                }
                if (src.can("savedAlbums")) launch {
                    val albs = runCatching { src.savedAlbums(0).albums.orEmpty() }.getOrDefault(emptyList())
                    if (!isStale()) _savedAlbums.value = albs
                } else if (!hasWarmSnapshot) {
                    if (!isStale()) _savedAlbums.value = emptyList()
                }
                if (src.can("stations")) launch {
                    val sts = runCatching { src.stations() }.getOrDefault(emptyList())
                    if (!isStale()) _stations.value = sts
                } else if (!hasWarmSnapshot) {
                    if (!isStale()) _stations.value = emptyList()
                }
                if (src.can("shows")) launch {
                    val shs = runCatching { src.shows() }.getOrDefault(emptyList())
                    if (!isStale()) _shows.value = shs
                } else if (!hasWarmSnapshot) {
                    if (!isStale()) _shows.value = emptyList()
                }
            }
            if (!isStale()) {
                saveHomeSnapshotToDisk(expectedSourceId)
            }
        } catch (e: Exception) {
            if (!isStale()) {
                if (!hasWarmSnapshot) {
                    _homeError.value = e.message ?: I18n.t("Nothing here yet")
                }
                _isLoadingHome.value = false
            }
        }
    }

    suspend fun loadBrowsePage(pageId: String): Browse? {
        if (!activeSource.can("browse")) return null
        return runCatching { activeSource.browse(pageId) }.getOrNull()
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
        if (q.trim().isEmpty()) {
            searchJob?.cancel()
            searchJob = null
            _searchResult.value = SearchResult()
            _searchSuggestions.value = emptyList()
            _isSearching.value = false
        }
    }

    fun setSearchKind(k: SearchKind) { _searchKind.value = k }

    fun triggerSearch(debounceMs: Long = 0L, withSuggestions: Boolean = false) {
        searchJob?.cancel()
        val q = _searchQuery.value.trim()
        if (q.isEmpty()) {
            _searchResult.value = SearchResult()
            _searchSuggestions.value = emptyList()
            _isSearching.value = false
            return
        }
        val kindSnapshot = _searchKind.value
        searchJob = scope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            if (q != _searchQuery.value.trim()) return@launch
            if (withSuggestions) {
                launch { updateSuggestions(q) }
            }
            executeSearch(q, kindSnapshot)
        }
    }

    suspend fun updateSuggestions(q: String) {
        val trimmed = q.trim()
        if (trimmed.isEmpty() || !activeSource.can("suggest")) {
            _searchSuggestions.value = emptyList()
            return
        }
        val res = runCatching { activeSource.suggest(trimmed) }.getOrDefault(emptyList())
        if (trimmed == _searchQuery.value.trim()) {
            _searchSuggestions.value = res
        }
    }

    suspend fun performSearch() {
        val q = _searchQuery.value.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        executeSearch(q, _searchKind.value)
    }

    private suspend fun executeSearch(q: String, kind: SearchKind) {
        _isSearching.value = true
        _searchError.value = null
        try {
            val res = activeSource.search(q, kind, 0)
            if (q == _searchQuery.value.trim() && kind == _searchKind.value) {
                _searchResult.value = res
                val hist = (listOf(q) + _settings.value.searchHistory.filterNot { it.equals(q, ignoreCase = true) }).take(12)
                updateSettings { it.copy(searchHistory = hist) }
                res.tracks?.takeIf { it.isNotEmpty() }?.let { tracks ->
                    scope.launch { checkLikes(tracks) }
                }
            }
        } catch (e: Exception) {
            if (q == _searchQuery.value.trim() && kind == _searchKind.value) {
                _searchResult.value = SearchResult()
                _searchError.value = e.message ?: I18n.t("No Results")
            }
        } finally {
            if (q == _searchQuery.value.trim() && kind == _searchKind.value) {
                _isSearching.value = false
            }
        }
    }

    suspend fun loadMoreSearch() {
        val q = _searchQuery.value.trim()
        val kind = _searchKind.value
        val cur = _searchResult.value
        if (q.isEmpty() || _isLoadingMoreSearch.value || cur.more != true) return
        val offset = when (kind) {
            SearchKind.TRACKS -> cur.tracks.orEmpty().size
            SearchKind.ALBUMS -> cur.albums.orEmpty().size
            SearchKind.ARTISTS -> cur.artists.orEmpty().size
            SearchKind.PLAYLISTS -> cur.playlists.orEmpty().size
            SearchKind.SHOWS -> cur.shows.orEmpty().size
        }
        _isLoadingMoreSearch.value = true
        try {
            val next = activeSource.search(q, kind, offset)
            if (q == _searchQuery.value.trim() && kind == _searchKind.value) {
                _searchResult.value = cur.copy(
                    tracks = (cur.tracks.orEmpty() + next.tracks.orEmpty()).ifEmpty { null },
                    albums = (cur.albums.orEmpty() + next.albums.orEmpty()).ifEmpty { null },
                    artists = (cur.artists.orEmpty() + next.artists.orEmpty()).ifEmpty { null },
                    playlists = (cur.playlists.orEmpty() + next.playlists.orEmpty()).ifEmpty { null },
                    shows = (cur.shows.orEmpty() + next.shows.orEmpty()).ifEmpty { null },
                    more = next.more
                )
                next.tracks?.takeIf { it.isNotEmpty() }?.let { tracks ->
                    scope.launch { checkLikes(tracks) }
                }
            }
        } catch (_: Exception) {
        } finally {
            _isLoadingMoreSearch.value = false
        }
    }

    suspend fun startStation(station: Station) {
        val src = activeSource
        if (!src.can("stationNext")) return
        runCatching { src.stationNext(station.id) }
            .onSuccess { tracks ->
                if (tracks.isNotEmpty()) {
                    player.playQueue(tracks, 0)
                }
            }
            .onFailure { e ->
                showToast(e.message ?: station.name)
            }
    }

    fun isTrackLiked(track: Track): Boolean = _likedMap.value[track.compositeKey] == true

    suspend fun syncLikedState(track: Track) {
        if (_likedTracks.value.any { it.compositeKey == track.compositeKey }) {
            _likedMap.value = _likedMap.value + (track.compositeKey to true)
            return
        }
        val src = sourceForId(track.source) ?: activeSource
        if (!src.can("isLiked")) return
        runCatching { src.isLiked(listOf(track.id)) }.onSuccess { map ->
            val liked = map[track.id] ?: false
            _likedMap.value = _likedMap.value + (track.compositeKey to liked)
        }
    }

    suspend fun toggleLike(track: Track) {
        val src = sourceForId(track.source) ?: activeSource
        if (!src.can("like")) return
        val next = !isTrackLiked(track)
        runCatching { src.like(track.id, next) }.onSuccess {
            _likedMap.value = _likedMap.value + (track.compositeKey to next)
            _likedTracks.value = if (next) {
                listOf(track) + _likedTracks.value.filterNot { it.compositeKey == track.compositeKey }
            } else {
                _likedTracks.value.filterNot { it.compositeKey == track.compositeKey }
            }
            showToast(if (next) "已添加到我喜欢的音乐" else "已取消喜欢")
        }
    }

    suspend fun checkLikes(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val grouped = tracks.groupBy { it.source ?: _activeSourceId.value }
        val updates = LinkedHashMap<String, Boolean>()
        for ((sid, list) in grouped) {
            val src = sourceForId(sid) ?: activeSource
            if (!src.can("isLiked")) continue
            val map = runCatching { src.isLiked(list.map { it.id }) }.getOrNull() ?: continue
            list.forEach { t ->
                map[t.id]?.let { updates[t.compositeKey] = it }
            }
        }
        if (updates.isNotEmpty()) {
            _likedMap.value = _likedMap.value + updates
        }
    }

    suspend fun toggleFollowArtist(sourceId: String?, artistId: String, currentlyFollowing: Boolean): Boolean {
        val src = sourceForId(sourceId) ?: activeSource
        if (!src.can("followArtist") || artistId.isBlank()) return currentlyFollowing
        val next = !currentlyFollowing
        return runCatching { src.followArtist(artistId, next) }
            .fold(
                onSuccess = {
                    showToast(if (next) "已关注歌手" else "已取消关注")
                    next
                },
                onFailure = { currentlyFollowing }
            )
    }

    suspend fun toggleSaveAlbum(sourceId: String?, album: Album, currentlySaved: Boolean): Boolean {
        val src = sourceForId(sourceId) ?: activeSource
        if (!src.can("saveAlbum") || album.id.isBlank()) return currentlySaved
        val next = !currentlySaved
        return runCatching { src.saveAlbum(album.id, next) }
            .fold(
                onSuccess = {
                    _savedAlbums.value = if (next) {
                        listOf(album.copy(saved = true)) + _savedAlbums.value.filterNot { it.id == album.id }
                    } else {
                        _savedAlbums.value.filterNot { it.id == album.id }
                    }
                    showToast(if (next) "已收藏专辑" else "已取消收藏")
                    next
                },
                onFailure = { currentlySaved }
            )
    }

    suspend fun toggleSavePlaylist(sourceId: String?, playlist: Playlist, currentlySaved: Boolean): Boolean {
        val src = sourceForId(sourceId) ?: activeSource
        if (!src.can("savePlaylist") || playlist.id.isBlank()) return currentlySaved
        val next = !currentlySaved
        return runCatching { src.savePlaylist(playlist.id, next) }
            .fold(
                onSuccess = {
                    _savedPlaylists.value = if (next) {
                        listOf(playlist.copy(saved = true)) + _savedPlaylists.value.filterNot { it.id == playlist.id }
                    } else {
                        _savedPlaylists.value.filterNot { it.id == playlist.id }
                    }
                    showToast(if (next) "已收藏歌单" else "已取消收藏")
                    next
                },
                onFailure = { currentlySaved }
            )
    }

    suspend fun loadMoreArtistTracks(artistName: String, sourceId: String?, offset: Int): Pair<List<Track>, Boolean> {
        val src = sourceForId(sourceId) ?: activeSource
        if (!src.can("search") || artistName.isBlank()) return emptyList<Track>() to false
        val res = runCatching { src.search(artistName, SearchKind.TRACKS, offset) }.getOrNull()
            ?: return emptyList<Track>() to false
        val tracks = res.tracks.orEmpty()
        return tracks to (res.more == true || tracks.size >= 20)
    }

    suspend fun loadComments(track: Track) {
        val gen = ++commentsGen
        commentsTrack = track
        commentsOffset = 0
        val src = sourceForId(track.source) ?: activeSource
        if (!src.can("comments")) {
            _comments.value = emptyList()
            _commentTotal.value = 0
            _commentsHasMore.value = false
            _isLoadingComments.value = false
            return
        }
        _isLoadingComments.value = true
        try {
            val page = src.comments(track.id, 0)
            if (gen != commentsGen || commentsTrack?.compositeKey != track.compositeKey) return
            val list = page.comments.orEmpty()
            _comments.value = list
            _commentTotal.value = page.total ?: list.size
            _commentsHasMore.value = page.more == true && list.isNotEmpty()
            commentsOffset = list.size
        } catch (_: Exception) {
            if (gen != commentsGen || commentsTrack?.compositeKey != track.compositeKey) return
            _comments.value = emptyList()
            _commentsHasMore.value = false
        } finally {
            if (gen == commentsGen) _isLoadingComments.value = false
        }
    }

    suspend fun loadMoreComments() {
        val track = commentsTrack ?: return
        val gen = commentsGen
        if (_isLoadingComments.value || !_commentsHasMore.value) return
        val src = sourceForId(track.source) ?: activeSource
        if (!src.can("comments")) return
        _isLoadingComments.value = true
        try {
            val page = src.comments(track.id, commentsOffset)
            if (gen != commentsGen || commentsTrack?.compositeKey != track.compositeKey) return
            val incoming = page.comments.orEmpty()
            val seen = _comments.value.map { it.id }.toHashSet()
            val merged = _comments.value + incoming.filter { it.id.isBlank() || seen.add(it.id) }
            _comments.value = merged
            commentsOffset += incoming.size
            _commentsHasMore.value = page.more == true && incoming.isNotEmpty()
        } catch (_: Exception) {
        } finally {
            if (gen == commentsGen) _isLoadingComments.value = false
        }
    }

    suspend fun toggleLikeComment(comment: Comment) {
        val track = commentsTrack ?: player.currentTrack.value ?: return
        val src = sourceForId(track.source) ?: activeSource
        if (!src.can("likeComment") || comment.id.isBlank()) return
        val next = !(comment.liked ?: false)
        runCatching { src.likeComment(track.id, comment.id, next) }.onSuccess {
            _comments.value = _comments.value.map { c ->
                if (c.id == comment.id) {
                    val curLikes = c.likes ?: 0
                    c.copy(liked = next, likes = (curLikes + if (next) 1 else -1).coerceAtLeast(0))
                } else c
            }
        }
    }

    suspend fun signOut(pluginId: String) {
        val src = sourceForId(pluginId) ?: return
        if (src.can("signOut")) {
            runCatching { src.signOut() }
        }
        _accountsBySource.value = _accountsBySource.value - pluginId
        clearPageCaches()
        showToast("${src.info().name} 已退出登录")
        if (_activeSourceId.value == pluginId) refreshActiveSource()
    }

    fun quickStartPlayback(): Boolean {
        val candidates = _homeBrowse.value?.sections
            ?.firstOrNull { !it.tracks.isNullOrEmpty() }?.tracks
            ?.takeIf { it.isNotEmpty() }
            ?: _recentTracks.value.takeIf { it.isNotEmpty() }
            ?: _likedTracks.value.takeIf { it.isNotEmpty() }
            ?: return false
        player.playQueue(candidates, 0)
        return true
    }

    fun cachedAlbumPage(albumId: String, sourceId: String?): AlbumPage? {
        val sid = sourceId?.takeIf { it.isNotBlank() } ?: _activeSourceId.value
        val key = "$sid|$albumId"
        val now = System.currentTimeMillis()
        return synchronized(cacheLock) {
            val entry = albumPageCache[key] ?: return@synchronized null
            if (now - entry.savedAtMs > pageCacheTtlMs) {
                albumPageCache.remove(key)
                null
            } else {
                entry.value
            }
        }
    }

    suspend fun loadAlbumPage(albumId: String, sourceId: String?): AlbumPage? {
        val src = sourceForId(sourceId) ?: activeSource
        val sid = src.info().id
        cachedAlbumPage(albumId, sid)?.let { return it }
        val loaded = runCatching { src.album(albumId) }.getOrNull() ?: return null
        synchronized(cacheLock) {
            albumPageCache["$sid|$albumId"] = TimedCacheEntry(loaded, System.currentTimeMillis())
        }
        return loaded
    }

    fun cachedArtistPage(artistId: String, fallbackName: String, sourceId: String?): ArtistPage? {
        val sid = sourceId?.takeIf { it.isNotBlank() } ?: _activeSourceId.value
        val key = "$sid|${artistId.trim()}|${fallbackName.trim().lowercase()}"
        val now = System.currentTimeMillis()
        return synchronized(cacheLock) {
            val entry = artistPageCache[key] ?: return@synchronized null
            if (now - entry.savedAtMs > pageCacheTtlMs) {
                artistPageCache.remove(key)
                null
            } else {
                entry.value
            }
        }
    }

    private fun cacheArtistPage(sid: String, artistId: String, fallbackName: String, page: ArtistPage) {
        val key = "$sid|${artistId.trim()}|${fallbackName.trim().lowercase()}"
        synchronized(cacheLock) {
            artistPageCache[key] = TimedCacheEntry(page, System.currentTimeMillis())
        }
    }

    suspend fun loadArtistPage(artistId: String, fallbackName: String, sourceId: String?): ArtistPage? {
        val src = sourceForId(sourceId) ?: activeSource
        val sid = src.info().id
        val trimmedId = artistId.trim()
        val trimmedName = fallbackName.trim()

        cachedArtistPage(trimmedId, trimmedName, sid)?.let { return it }

        // 1) 直接查 artistId
        if (trimmedId.isNotEmpty() && src.can("artist")) {
            runCatching { src.artist(trimmedId) }.getOrNull()?.let { page ->
                if (!page.tracks.isNullOrEmpty() || !page.albums.isNullOrEmpty() || !page.artist.imageUrl.isNullOrBlank()) {
                    cacheArtistPage(sid, trimmedId, trimmedName, page)
                    return page
                }
            }
        }

        // 2) 按歌手名搜索最匹配歌手 ID 后再拉取歌手页
        if (trimmedName.isNotEmpty() && src.can("search") && src.can("artist")) {
            val found = runCatching { src.search(trimmedName, SearchKind.ARTISTS, 0).artists?.firstOrNull() }.getOrNull()
            if (found != null && found.id.isNotEmpty()) {
                runCatching { src.artist(found.id) }.getOrNull()?.let { page ->
                    cacheArtistPage(sid, trimmedId, trimmedName, page)
                    return page
                }
            }
        }

        // 3) 兜底搜索该歌手歌曲聚合
        if (trimmedName.isNotEmpty() && src.can("search")) {
            val foundTracks = runCatching { src.search(trimmedName, SearchKind.TRACKS, 0).tracks.orEmpty() }
                .getOrDefault(emptyList())
                .filter { tr ->
                    tr.artists.orEmpty().any { it.name.contains(trimmedName, ignoreCase = true) } ||
                        tr.artistNames.contains(trimmedName, ignoreCase = true)
                }
            if (foundTracks.isNotEmpty()) {
                val page = ArtistPage(
                    artist = com.mojieniko.mygomusic.tv.core.model.Artist(
                        id = trimmedId,
                        name = trimmedName,
                        imageUrl = foundTracks.firstOrNull()?.album?.imageUrl
                    ),
                    tracks = foundTracks
                )
                cacheArtistPage(sid, trimmedId, trimmedName, page)
                return page
            }
        }

        // 4) 终极兜底：当前播放队列匹配曲目
        if (trimmedName.isNotEmpty() || trimmedId.isNotEmpty()) {
            val queueMatched = player.queue.value.filter { tr ->
                (trimmedId.isNotEmpty() && tr.artists.orEmpty().any { it.id == trimmedId }) ||
                    (trimmedName.isNotEmpty() && tr.artistNames.contains(trimmedName, ignoreCase = true))
            }
            if (queueMatched.isNotEmpty()) {
                return ArtistPage(
                    artist = com.mojieniko.mygomusic.tv.core.model.Artist(
                        id = trimmedId,
                        name = trimmedName,
                        imageUrl = queueMatched.firstOrNull()?.album?.imageUrl
                    ),
                    tracks = queueMatched
                )
            }
        }
        return null
    }

    suspend fun loadCommunityPlugins() {
        _isLoadingCommunity.value = true
        runCatching { PluginInstaller.fetchCommunityPlugins(githubToken = _settings.value.githubToken) }
            .onSuccess { _communityPlugins.value = it }
            .onFailure { _installError.value = it.message }
        _isLoadingCommunity.value = false
    }

    override suspend fun installPluginFromGitHub(repo: String): Result<Unit> {
        val repoKey = normalizeRepoKey(repo)
        if (repoKey.isEmpty()) return Result.failure(IllegalArgumentException("Empty repository"))
        if (repoKey in _installingPluginRepos.value) return Result.success(Unit)
        _installingPluginRepos.value = _installingPluginRepos.value + repoKey
        _installError.value = null
        return try {
            PluginInstaller.installFromGitHub(repo, pluginsDir, githubToken = _settings.value.githubToken)
            reloadPlugins()
            showToast("已安装插件：$repo")
            Result.success(Unit)
        } catch (e: Exception) {
            _installError.value = e.message
            Result.failure(e)
        } finally {
            _installingPluginRepos.value = _installingPluginRepos.value - repoKey
        }
    }

    companion object {
        fun normalizeRepoKey(repo: String): String =
            runCatching { PluginInstaller.parseRepo(repo).lowercase() }
                .getOrElse { repo.trim().lowercase() }
    }

    override suspend fun importPluginZip(bytes: ByteArray, fileName: String): Result<Unit> {
        val tmp = File.createTempFile("mygo-zip-", ".zip")
        return try {
            tmp.writeBytes(bytes)
            PluginInstaller.installFromZip(tmp, pluginsDir)
            reloadPlugins()
            showToast("已导入插件：$fileName")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tmp.delete()
        }
    }

    override fun savePluginSettings(pluginId: String, values: Map<String, String>): Result<Unit> {
        val src = sourceForId(pluginId) ?: return Result.failure(IllegalArgumentException("Plugin not found"))
        return runCatching {
            values.forEach { (k, v) -> src.setSetting(k, v) }
            if (_activeSourceId.value == pluginId) scope.launch { refreshActiveSource() }
        }
    }

    override fun startSignIn(pluginId: String) {
        val src = sourceForId(pluginId) ?: return
        val prevId = _signInTargetSourceId.value
        signInJob?.cancel()
        if (_isSigningIn.value && !prevId.isNullOrBlank()) {
            (sourceForId(prevId) as? QuickJSPluginSource)?.cancelActiveSignIn()
        }
        val gen = ++signInGeneration
        _signInTargetSourceId.value = pluginId
        _signInError.value = null
        _signInPrompt.value = null
        _activeExternalAuthUrl.value = null
        _isSigningIn.value = true
        signInJob = scope.launch {
            try {
                var acc = src.signIn()
                if (gen != signInGeneration) return@launch
                if (acc == null && src.can("account")) {
                    acc = runCatching { src.account() }.getOrNull()
                    if (gen != signInGeneration) return@launch
                }
                if (acc != null) {
                    _accountsBySource.value = _accountsBySource.value + (pluginId to acc)
                    showToast("${src.info().name} 登录成功 · ${acc.name}")
                } else {
                    showToast("${src.info().name} 登录成功")
                }
                _signInPrompt.value = null
                _activeExternalAuthUrl.value = null
                _signInError.value = null
                _isSigningIn.value = false
                _signInTargetSourceId.value = null
                clearPageCaches()
                if (_activeSourceId.value == pluginId) refreshActiveSource()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == signInGeneration) {
                    _signInPrompt.value = null
                    _activeExternalAuthUrl.value = null
                    _isSigningIn.value = false
                    _signInError.value = e.message ?: "登录失败"
                }
            }
        }
    }

    fun retrySignIn() {
        val target = _signInTargetSourceId.value ?: return
        startSignIn(target)
    }

    fun dismissSignIn() {
        signInGeneration++
        signInJob?.cancel()
        signInJob = null
        val targetId = _signInTargetSourceId.value
        if (!targetId.isNullOrBlank()) {
            (sourceForId(targetId) as? QuickJSPluginSource)?.cancelActiveSignIn()
        }
        webSignInDeferred?.cancel()
        webSignInDeferred = null
        _activeWebSignInRequest.value = null
        _activeExternalAuthUrl.value = null
        _isSigningIn.value = false
        _signInPrompt.value = null
        _signInError.value = null
        _signInTargetSourceId.value = null
    }

    private suspend fun awaitWebSignInFromCompanion(req: WebSignInRequest): String {
        val def = CompletableDeferred<String>()
        webSignInDeferred = def
        _activeWebSignInRequest.value = req
        return try {
            def.await()
        } finally {
            _activeWebSignInRequest.value = null
            webSignInDeferred = null
        }
    }

    override fun completeWebSignIn(cookie: String, requestId: String?) {
        webSignInDeferred?.complete(cookie)
        _activeWebSignInRequest.value = null
    }

    override fun cancelWebSignIn(requestId: String?) {
        dismissSignIn()
    }

    override fun clearExternalAuthUrl() {
        _activeExternalAuthUrl.value = null
    }

    override fun importLocalAudio(bytes: ByteArray, fileName: String): Result<String> = runCatching {
        val saved = localSource.importAudioFile(bytes, fileName)
        saved.name
    }

    override fun restoreSession(session: SavedPlaybackSession) {
        player.restoreSession(session)
    }

    suspend fun checkForPluginUpdates(manual: Boolean = false) {
        if (_isCheckingUpdates.value) return
        val origins = _pluginOrigins.value
        val plugins = _pluginSources.value
        val targets = plugins.mapNotNull { p ->
            val pid = p.manifest.id
            val origin = origins[pid] ?: return@mapNotNull null
            Triple(pid, p.info().version.orEmpty(), origin.repo)
        }
        if (targets.isEmpty()) {
            if (manual) showToast("暂无可检查更新的仓库插件")
            return
        }
        _isCheckingUpdates.value = true
        try {
            val token = _settings.value.githubToken
            val found = coroutineScope {
                targets.map { (pid, curVer, repo) ->
                    async(Dispatchers.IO) {
                        val latest = PluginInstaller.fetchLatestReleaseVersion(repo, githubToken = token)
                            ?: return@async null
                        val currentNorm = curVer.ifBlank { origins[pid]?.version.orEmpty() }
                        if (PluginInstaller.isNewerVersion(latest, currentNorm)) pid to latest else null
                    }
                }.awaitAll().filterNotNull().toMap()
            }
            _availablePluginUpdates.value = found
            if (manual) {
                showToast(
                    if (found.isEmpty()) "所有插件均已是最新版本"
                    else "发现 ${found.size} 个插件有新版本"
                )
            }
        } finally {
            _isCheckingUpdates.value = false
        }
    }

    suspend fun updatePlugin(pluginId: String): Boolean {
        val origin = _pluginOrigins.value[pluginId] ?: return false
        if (pluginId in _updatingPluginIds.value) return false
        _updatingPluginIds.value = _updatingPluginIds.value + pluginId
        return try {
            PluginInstaller.installFromGitHub(origin.repo, pluginsDir, githubToken = _settings.value.githubToken)
            _availablePluginUpdates.value = _availablePluginUpdates.value - pluginId
            reloadPlugins()
            showToast("已更新插件：$pluginId")
            true
        } catch (e: Exception) {
            showToast("更新失败：${e.message ?: "未知错误"}")
            false
        } finally {
            _updatingPluginIds.value = _updatingPluginIds.value - pluginId
        }
    }

    suspend fun updateAllPlugins() {
        val ids = _availablePluginUpdates.value.keys.toList()
        if (ids.isEmpty()) return
        var okCount = 0
        for (id in ids) {
            if (updatePlugin(id)) okCount++
        }
        if (okCount > 0) {
            showToast("已完成 $okCount 个插件更新")
        }
    }

    private fun readSavedSessionFromDisk(): SavedPlaybackSession? = runCatching {
        if (sessionFile.isFile) json.decodeFromString<SavedPlaybackSession>(sessionFile.readText(Charsets.UTF_8))
        else null
    }.getOrNull()

    override fun controlPlayer(action: String): Boolean {
        when (action) {
            "toggle" -> player.togglePlay()
            "next" -> player.next()
            "previous", "prev" -> player.previous()
        }
        return player.isPlaying.value
    }

    override fun showToast(message: String) {
        _toastMessage.value = message
        scope.launch {
            delay(2800)
            if (_toastMessage.value == message) _toastMessage.value = null
        }
    }

    override fun buildStatusJson(): JsonObject = buildJsonObject {
        put("deviceName", deviceName)
        put("protocolVersion", 2)
        put("supportsAppSync", true)
        put("activeSourceId", _activeSourceId.value)
        put("activeSourceName", activeSource.info().name)
        put("isSigningIn", _isSigningIn.value)
        put("localTrackCount", localSource.trackCount())
        put("sources", buildJsonArray {
            enabledSources.forEach { s ->
                val i = s.info()
                add(buildJsonObject {
                    put("id", i.id); put("name", i.name); put("active", _activeSourceId.value == i.id)
                })
            }
        })
        put("plugins", buildJsonArray {
            _pluginSources.value.forEach { p ->
                val info = p.info()
                add(buildJsonObject {
                    put("id", info.id)
                    put("name", info.name)
                    put("version", info.version.orEmpty())
                    put("enabled", isSourceEnabled(info.id))
                    put("active", _activeSourceId.value == info.id)
                    put("canSignIn", p.can("signIn"))
                    put("canSignOut", p.can("signOut"))
                    _accountsBySource.value[info.id]?.let { acc ->
                        put("account", buildJsonObject { put("id", acc.id); put("name", acc.name) })
                    }
                    _pluginOrigins.value[info.id]?.let { put("repo", it.repo) }
                    put("settings", buildJsonArray {
                        info.settings.orEmpty().forEach { sp ->
                            add(buildJsonObject {
                                put("key", sp.key)
                                put("label", sp.label)
                                put("type", sp.type ?: "text")
                                put("value", p.setting(sp.key))
                            })
                        }
                    })
                })
            }
        })
        _activeWebSignInRequest.value?.let { req ->
            put("webSignIn", buildJsonObject {
                put("id", req.id); put("pluginId", req.pluginId.orEmpty())
                put("pluginName", req.pluginName.orEmpty()); put("url", req.url)
                put("cookiesOf", req.cookiesOf)
                put("until", buildJsonArray { req.until.forEach { add(JsonPrimitive(it)) } })
            })
        }
        _activeExternalAuthUrl.value?.let { put("externalAuthUrl", it) }
        player.currentTrack.value?.let { cur ->
            put("nowPlaying", buildJsonObject {
                put("name", cur.name)
                put("artist", cur.artistNames)
                put("album", cur.album.name)
                put("isPlaying", player.isPlaying.value)
            })
        }
    }
}
