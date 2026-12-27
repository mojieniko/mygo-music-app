package com.mojieniko.mygomusic.tv.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 1:1 对应 Apple 端 `Sources/MyGoMusicCore/MusicModels.swift` 的核心数据模型与 MusicSource 协议。
 */

@Serializable
data class Artist(
    @Serializable(with = LossyStringSerializer::class)
    val id: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val name: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val imageUrl: String? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val following: Boolean? = null
)

@Serializable
data class Album(
    @Serializable(with = LossyStringSerializer::class)
    val id: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val name: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val imageUrl: String? = null,
    val artists: List<Artist>? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val released: String? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val saved: Boolean? = null
) {
    val artistNames: String
        get() = artists.orEmpty().joinToString(", ") { it.name }
}

@Serializable
data class Track(
    @Serializable(with = LossyStringSerializer::class)
    val id: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val source: String? = null,
    @Serializable(with = LossyStringSerializer::class)
    val name: String = "",
    val artists: List<Artist>? = null,
    val album: Album = Album(),
    @Serializable(with = LossyLongSerializer::class)
    val duration: Long = 0L,
    @Serializable(with = LossyNullableStringSerializer::class)
    val url: String? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val unavailable: Boolean? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val showId: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val description: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val published: String? = null
) {
    val artistNames: String
        get() = artists.orEmpty().joinToString(", ") { it.name }

    val durationSeconds: Double
        get() = duration / 1000.0

    val isEpisode: Boolean
        get() = !showId.isNullOrEmpty()

    val compositeKey: String
        get() = "${source ?: "local"}:$id"

    val resolvedArtistsForNavigation: List<Artist>
        get() {
            val structured = artists.orEmpty().mapNotNull { artist ->
                val trimmed = artist.name.trim()
                if (trimmed.isEmpty()) null
                else Artist(
                    id = artist.id.trim(),
                    name = trimmed,
                    imageUrl = artist.imageUrl,
                    following = artist.following
                )
            }
            if (structured.isNotEmpty()) return structured
            return artistNames
                .split(',', '/', '、', '&', '×')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { Artist(id = "", name = it) }
        }
}

@Serializable
data class Playlist(
    @Serializable(with = LossyStringSerializer::class)
    val id: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val name: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val imageUrl: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val description: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val owner: String? = null,
    @Serializable(with = LossyNullableIntSerializer::class)
    val trackCount: Int? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val mine: Boolean? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val saved: Boolean? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val fixed: Boolean? = null,
    val tracks: List<Track>? = null
)

@Serializable
data class ArtistPage(
    val artist: Artist = Artist(),
    val tracks: List<Track>? = null,
    val albums: List<Album>? = null
)

@Serializable
data class AlbumPage(
    val album: Album = Album(),
    val tracks: List<Track>? = null
)

@Serializable
data class Account(
    @Serializable(with = LossyStringSerializer::class)
    val id: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val name: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val imageUrl: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val page: String? = null
)

@Serializable
enum class SearchKind(val rawValue: String) {
    @SerialName("tracks") TRACKS("tracks"),
    @SerialName("albums") ALBUMS("albums"),
    @SerialName("artists") ARTISTS("artists"),
    @SerialName("playlists") PLAYLISTS("playlists"),
    @SerialName("shows") SHOWS("shows")
}

@Serializable
data class SearchResult(
    val tracks: List<Track>? = null,
    val albums: List<Album>? = null,
    val artists: List<Artist>? = null,
    val playlists: List<Playlist>? = null,
    val shows: List<Show>? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val more: Boolean? = null
) {
    val count: Int
        get() = (tracks?.size ?: 0) + (albums?.size ?: 0) + (artists?.size ?: 0) +
            (playlists?.size ?: 0) + (shows?.size ?: 0)
}

@Serializable
data class TrackPage(
    val tracks: List<Track>? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val more: Boolean? = null
)

@Serializable
data class AlbumList(
    val albums: List<Album>? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val more: Boolean? = null
)

@Serializable
data class Show(
    @Serializable(with = LossyStringSerializer::class)
    val id: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val name: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val imageUrl: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val description: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val publisher: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val publisherPage: String? = null,
    @Serializable(with = LossyNullableIntSerializer::class)
    val episodeCount: Int? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val subscribed: Boolean? = null
)

@Serializable
data class ShowPage(
    val show: Show = Show(),
    val episodes: List<Track>? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val more: Boolean? = null
)

@Serializable
data class Station(
    @Serializable(with = LossyStringSerializer::class)
    val id: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val name: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val description: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val imageUrl: String? = null
)

@Serializable
data class Comment(
    @Serializable(with = LossyStringSerializer::class)
    val id: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val author: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val avatarUrl: String? = null,
    @Serializable(with = LossyStringSerializer::class)
    val text: String = "",
    @Serializable(with = LossyNullableLongSerializer::class)
    val time: Long? = null,
    @Serializable(with = LossyNullableIntSerializer::class)
    val likes: Int? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val liked: Boolean? = null
)

@Serializable
data class CommentPage(
    val comments: List<Comment>? = null,
    @Serializable(with = LossyNullableIntSerializer::class)
    val total: Int? = null,
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val more: Boolean? = null
)

@Serializable
data class Browse(
    @Serializable(with = LossyNullableStringSerializer::class)
    val title: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val subtitle: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val imageUrl: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val description: String? = null,
    val sections: List<MusicSection>? = null
)

@Serializable
data class MusicSection(
    @Serializable(with = LossyNullableStringSerializer::class)
    val title: String? = null,
    val tracks: List<Track>? = null,
    val albums: List<Album>? = null,
    val artists: List<Artist>? = null,
    val playlists: List<Playlist>? = null,
    val shows: List<Show>? = null,
    val stations: List<Station>? = null,
    val links: List<BrowseLink>? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val morePage: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val empty: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val pageTitle: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val subtitle: String? = null
) {
    val isEmpty: Boolean
        get() = tracks.isNullOrEmpty() && albums.isNullOrEmpty() && artists.isNullOrEmpty() &&
            playlists.isNullOrEmpty() && shows.isNullOrEmpty() && stations.isNullOrEmpty() &&
            links.isNullOrEmpty()
}

@Serializable
data class BrowseLink(
    @Serializable(with = LossyStringSerializer::class)
    val title: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val subtitle: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val imageUrl: String? = null,
    @Serializable(with = LossyStringSerializer::class)
    val page: String = ""
)

@Serializable
data class NavItem(
    @Serializable(with = LossyNullableStringSerializer::class)
    val title: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val page: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val builtin: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val icon: String? = null
)

@Serializable
data class StreamInfo(
    @Serializable(with = LossyStringSerializer::class)
    val url: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val type: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val quality: String? = null,
    @Serializable(with = LossyNullableIntSerializer::class)
    val bitRate: Int? = null,
    @Serializable(with = LossyNullableLongSerializer::class)
    val size: Long? = null,
    @Serializable(with = LossyNullableDoubleSerializer::class)
    val peak: Double? = null,
    @Serializable(with = LossyNullableDoubleSerializer::class)
    val gain: Double? = null,
    @Serializable(with = LossyStringMapSerializer::class)
    val headers: Map<String, String>? = null
)

@Serializable
data class RawLyrics(
    @Serializable(with = LossyNullableStringSerializer::class)
    val lrc: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val translation: String? = null,
    val lines: List<RawLyricLine>? = null
)

@Serializable
data class RawLyricLine(
    @Serializable(with = LossyLongSerializer::class)
    val start: Long = 0L,
    @Serializable(with = LossyNullableLongSerializer::class)
    val end: Long? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val text: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val translation: String? = null,
    val words: List<RawLyricWord>? = null
)

@Serializable
data class RawLyricWord(
    @Serializable(with = LossyLongSerializer::class)
    val start: Long = 0L,
    @Serializable(with = LossyLongSerializer::class)
    val end: Long = 0L,
    @Serializable(with = LossyStringSerializer::class)
    val text: String = ""
)

@Serializable
data class RemoteDevice(
    @Serializable(with = LossyStringSerializer::class)
    val id: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val name: String = "",
    @Serializable(with = LossyNullableBooleanSerializer::class)
    val active: Boolean? = null
)

@Serializable
data class RemoteState(
    @Serializable(with = LossyBooleanSerializer::class)
    val playing: Boolean = false,
    @Serializable(with = LossyNullableStringSerializer::class)
    val trackId: String? = null,
    @Serializable(with = LossyLongSerializer::class)
    val position: Long = 0L,
    @Serializable(with = LossyLongSerializer::class)
    val duration: Long = 0L,
    @Serializable(with = LossyIntSerializer::class)
    val volume: Int = 100,
    @Serializable(with = LossyNullableStringSerializer::class)
    val device: String? = null
)

@Serializable
enum class PlaybackMode(val rawValue: String) {
    @SerialName("stream") STREAM("stream"),
    @SerialName("remote") REMOTE("remote")
}

@Serializable
data class PluginSettingOption(
    @Serializable(with = LossyStringSerializer::class)
    val value: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val label: String = ""
)

@Serializable
data class PluginSettingSpec(
    @Serializable(with = LossyStringSerializer::class)
    val key: String = "",
    @Serializable(with = LossyStringSerializer::class)
    val label: String = "",
    @Serializable(with = LossyNullableStringSerializer::class)
    val help: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val link: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val type: String? = null,
    val options: List<PluginSettingOption>? = null
)

@Serializable
data class SourceInfo(
    val id: String,
    val name: String,
    val version: String? = null,
    val playback: PlaybackMode? = PlaybackMode.STREAM,
    val settings: List<PluginSettingSpec>? = null,
    val navigation: List<NavItem>? = null
)

@Serializable
data class SignInPrompt(
    @Serializable(with = LossyNullableStringSerializer::class)
    val qr: String? = null,
    @Serializable(with = LossyNullableStringSerializer::class)
    val text: String? = null
)

@Serializable
data class PluginPermissions(
    val network: List<String>? = null,
    @Serializable(with = ProcessPermissionsSerializer::class)
    val process: List<String>? = null
) {
    fun reaches(host: String): Boolean {
        val lowerHost = host.lowercase()
        for (pattern in network.orEmpty()) {
            val p = pattern.lowercase()
            if (p == "*" || p == lowerHost) return true
            if (p.startsWith("*.")) {
                val suffix = p.substring(1) // ".example.com"
                if (lowerHost.endsWith(suffix)) return true
            }
        }
        return false
    }

    fun coversPattern(pattern: String): Boolean {
        val lowerPattern = pattern.lowercase()
        for (h in network.orEmpty()) {
            val lowerH = h.lowercase()
            if (lowerH == "*" || lowerH == lowerPattern) return true
            if (lowerH.startsWith("*.")) {
                val stripped = if (lowerPattern.startsWith("*")) lowerPattern.substring(1) else lowerPattern
                val suffix = lowerH.substring(1)
                if (stripped.endsWith(suffix)) return true
            }
        }
        return false
    }
}

@Serializable
data class PluginRequestHeaders(
    val hosts: List<String> = emptyList(),
    val kinds: List<String>? = null,
    val headers: Map<String, String> = emptyMap()
) {
    companion object {
        const val KIND_IMAGE = "image"
        const val KIND_AUDIO = "audio"
    }
}

@Serializable
data class PluginManifest(
    val id: String,
    val name: String? = null,
    val version: String? = null,
    val minAppVersion: String? = null,
    val main: String? = "index.js",
    val playback: PlaybackMode? = PlaybackMode.STREAM,
    val permissions: PluginPermissions? = null,
    val requestHeaders: List<PluginRequestHeaders>? = null,
    val settings: List<PluginSettingSpec>? = null,
    val navigation: List<NavItem>? = null,
    val repository: String? = null,
    val homepage: String? = null
)

data class WebSignInRequest(
    val id: String = java.util.UUID.randomUUID().toString(),
    val pluginId: String? = null,
    val pluginName: String? = null,
    val url: String,
    val cookiesOf: String,
    val until: List<String>,
    val userAgent: String? = null
)

@Serializable
data class PluginOrigin(
    val repo: String,
    val version: String
)

data class CommunityPluginEntry(
    val repo: String,
    val shortName: String,
    val owner: String,
    val description: String,
    val stars: Int,
    val htmlUrl: String
)

data class PluginLoadFailure(
    val folderName: String,
    val path: String,
    val reason: String
)

data class PendingPluginUpdateApproval(
    val requestId: String = java.util.UUID.randomUUID().toString(),
    val pluginId: String,
    val pluginName: String,
    val targetVersion: String,
    val addedPermissions: PluginPermissions,
    val stagingPath: String,
    val repo: String?
)

sealed class SourceError(message: String) : Exception(message) {
    class SignIn(reason: String = "") :
        SourceError(reason.ifEmpty { I18n.t("Sign in to play this song") })
    class Setup(reason: String = "") :
        SourceError(reason.ifEmpty { I18n.t("The plugin needs setting up") })
    class Unavailable(reason: String = "") :
        SourceError(reason.ifEmpty { I18n.t("This song isn't available") })
    class Unsupported(reason: String = "") :
        SourceError(reason.ifEmpty { "not supported by this source" })
    class Message(msg: String) : SourceError(msg)
}

/**
 * 统一音乐源契约（对应 Apple MusicSource 协议）。
 */
interface MusicSource {
    fun info(): SourceInfo
    fun can(capability: String): Boolean

    fun setting(key: String): String
    fun setSetting(key: String, value: String)

    suspend fun signIn(): Account? = throw SourceError.Unsupported("signIn")
    suspend fun signOut() { throw SourceError.Unsupported("signOut") }
    suspend fun account(): Account? = null

    suspend fun search(query: String, kind: SearchKind, offset: Int = 0): SearchResult =
        throw SourceError.Unsupported("search")
    suspend fun suggest(query: String): List<String> = emptyList()
    suspend fun playlists(): List<Playlist> = emptyList()
    suspend fun savedPlaylists(): List<Playlist> = emptyList()
    suspend fun playlist(id: String): Playlist = throw SourceError.Unsupported("playlist")
    suspend fun album(id: String): AlbumPage = throw SourceError.Unsupported("album")
    suspend fun artist(id: String): ArtistPage = throw SourceError.Unsupported("artist")
    suspend fun liked(offset: Int = 0): TrackPage = TrackPage()
    suspend fun recent(): List<Track> = emptyList()

    suspend fun home(): Browse = Browse()
    suspend fun browse(page: String): Browse = throw SourceError.Unsupported("browse")

    suspend fun isLiked(ids: List<String>): Map<String, Boolean> = emptyMap()
    suspend fun like(id: String, on: Boolean) { throw SourceError.Unsupported("like") }
    suspend fun likeEpisode(id: String, on: Boolean) { throw SourceError.Unsupported("likeEpisode") }

    suspend fun savePlaylist(id: String, on: Boolean) { throw SourceError.Unsupported("savePlaylist") }
    suspend fun followArtist(id: String, on: Boolean) { throw SourceError.Unsupported("followArtist") }
    suspend fun saveAlbum(id: String, on: Boolean) { throw SourceError.Unsupported("saveAlbum") }
    suspend fun savedAlbums(offset: Int = 0): AlbumList = AlbumList()

    suspend fun shows(): List<Show> = emptyList()
    suspend fun show(id: String, offset: Int = 0): ShowPage = throw SourceError.Unsupported("show")
    suspend fun subscribeShow(id: String, on: Boolean) { throw SourceError.Unsupported("subscribeShow") }

    suspend fun stations(): List<Station> = emptyList()
    suspend fun stationNext(id: String): List<Track> = emptyList()

    suspend fun comments(trackId: String, offset: Int = 0): CommentPage = CommentPage()
    suspend fun likeComment(trackId: String, commentId: String, on: Boolean) {
        throw SourceError.Unsupported("likeComment")
    }

    suspend fun lyrics(id: String): RawLyrics = RawLyrics()
    suspend fun stream(id: String, quality: String): StreamInfo =
        throw SourceError.Unsupported("stream")
    suspend fun played(track: Track) {}
}

/**
 * 封面尺寸占位符替换。
 */
fun sizedImageURL(url: String?, px: Int): String? {
    if (url.isNullOrEmpty()) return null
    return url
        .replace("{size}", px.toString())
        .replace("%7Bsize%7D", px.toString(), ignoreCase = true)
}

/**
 * 将请求像素收敛为酷狗/网易/QQ 等主流 CDN 通用标准档位。
 */
fun canonicalArtworkPixelSize(requested: Int): Int {
    if (requested <= 240) return 240
    if (requested <= 400) return 400
    if (requested <= 480) return 480
    if (requested <= 640) return 640
    if (requested <= 800) return 800
    return 1080
}

private val KUGOU_SIZE_REGEX = Regex("""(/(?:uploadpic/softhead|stdmusic|uploadpic/sinf)/)(\d+)(/)""", RegexOption.IGNORE_CASE)
private val NETEASE_PARAM_REGEX = Regex("""([?&]param=)(\d+)y(\d+)""", RegexOption.IGNORE_CASE)
private val QQ_SIZE_REGEX = Regex("""(T00[12]R)(\d+)x(\d+)""", RegexOption.IGNORE_CASE)

/**
 * 对主流音乐源写死低分辨率缩略图的 CDN 链接做白名单高清升级。
 */
fun upgradedHighResArtworkURL(urlString: String, targetPixelSize: Int): String? {
    val px = canonicalArtworkPixelSize(targetPixelSize)
    if (px < 640) return null
    val host = try {
        java.net.URI(urlString).host?.lowercase()
    } catch (_: Exception) {
        null
    } ?: return null

    if (host.contains("kugou.com")) {
        val targetSeg = if (px >= 1000) 1080 else 800
        val match = KUGOU_SIZE_REGEX.find(urlString) ?: return null
        val cur = match.groupValues[2].toIntOrNull() ?: return null
        if (cur >= targetSeg) return null
        val upgraded = urlString.replaceRange(match.range, "${match.groupValues[1]}$targetSeg${match.groupValues[3]}")
        return if (upgraded == urlString) null else upgraded
    }

    if (host.contains("music.126.net")) {
        val match = NETEASE_PARAM_REGEX.find(urlString) ?: return null
        val curW = match.groupValues[2].toIntOrNull() ?: return null
        if (curW >= px) return null
        val upgraded = urlString.replaceRange(match.range, "${match.groupValues[1]}${px}y${px}")
        return if (upgraded == urlString) null else upgraded
    }

    if (host.contains("y.gtimg.cn")) {
        val targetSeg = 800
        val match = QQ_SIZE_REGEX.find(urlString) ?: return null
        val curW = match.groupValues[2].toIntOrNull() ?: return null
        if (curW >= targetSeg) return null
        val upgraded = urlString.replaceRange(match.range, "${match.groupValues[1]}${targetSeg}x${targetSeg}")
        return if (upgraded == urlString) null else upgraded
    }

    return null
}
