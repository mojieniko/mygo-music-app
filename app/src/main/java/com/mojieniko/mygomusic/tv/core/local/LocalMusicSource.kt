package com.mojieniko.mygomusic.tv.core.local

import android.media.MediaMetadataRetriever
import com.mojieniko.mygomusic.tv.core.model.Album
import com.mojieniko.mygomusic.tv.core.model.AlbumPage
import com.mojieniko.mygomusic.tv.core.model.Artist
import com.mojieniko.mygomusic.tv.core.model.ArtistPage
import com.mojieniko.mygomusic.tv.core.model.Browse
import com.mojieniko.mygomusic.tv.core.model.MusicSection
import com.mojieniko.mygomusic.tv.core.model.MusicSource
import com.mojieniko.mygomusic.tv.core.model.PlaybackMode
import com.mojieniko.mygomusic.tv.core.model.RawLyrics
import com.mojieniko.mygomusic.tv.core.model.SearchKind
import com.mojieniko.mygomusic.tv.core.model.SearchResult
import com.mojieniko.mygomusic.tv.core.model.SourceError
import com.mojieniko.mygomusic.tv.core.model.SourceInfo
import com.mojieniko.mygomusic.tv.core.model.StreamInfo
import com.mojieniko.mygomusic.tv.core.model.Track
import com.mojieniko.mygomusic.tv.core.model.TrackPage
import com.mojieniko.mygomusic.tv.core.model.I18n
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 内置本地音乐源（扫描伴侣上传的音频与同名 .lrc 歌词）。
 */
class LocalMusicSource(val dataDir: File) : MusicSource {
    val musicDir: File = File(dataDir, "MusicFiles").apply { mkdirs() }
    private val supportedExts = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg")

    @Volatile
    private var tracks: List<Track> = emptyList()

    @Volatile
    private var fileMap: Map<String, File> = emptyMap()

    suspend fun rescan() = withContext(Dispatchers.IO) {
        rescanSync()
    }

    fun trackCount(): Int = tracks.size

    fun rescanSync() {
        val nextTracks = mutableListOf<Track>()
        val nextFiles = LinkedHashMap<String, File>()
        val files = musicDir.listFiles()?.filter { it.isFile && it.extension.lowercase() in supportedExts }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()

        for (file in files) {
            val id = file.name
            var title = file.nameWithoutExtension
            var artist = ""
            var album = ""
            var durationMs = 0L
            runCatching {
                val mmr = MediaMetadataRetriever()
                mmr.setDataSource(file.absolutePath)
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let { title = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { artist = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { album = it }
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { durationMs = it }
                mmr.release()
            }
            val track = Track(
                id = id,
                source = SOURCE_ID,
                name = title,
                artists = if (artist.isNotBlank()) listOf(Artist(id = artist, name = artist)) else null,
                album = Album(id = album.ifBlank { id }, name = album),
                duration = durationMs,
                url = file.toURI().toString()
            )
            nextTracks.add(track)
            nextFiles[id] = file
        }
        tracks = nextTracks
        fileMap = nextFiles
    }

    fun importAudioFile(bytes: ByteArray, fileName: String): File {
        val safeName = File(fileName).name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "track.mp3" }
        val ext = File(safeName).extension.lowercase()
        require(ext in supportedExts || ext == "lrc") { "不支持的文件格式: .$ext" }
        val dest = File(musicDir, safeName)
        dest.writeBytes(bytes)
        if (ext in supportedExts) rescanSync()
        return dest
    }

    override fun info(): SourceInfo = SourceInfo(
        id = SOURCE_ID,
        name = I18n.t("Local Files"),
        version = "1.0",
        playback = PlaybackMode.STREAM
    )

    override fun can(capability: String): Boolean = capability in setOf(
        "home", "search", "recent", "liked", "lyrics", "stream", "album", "artist"
    )

    override fun setting(key: String): String = ""
    override fun setSetting(key: String, value: String) {}

    override suspend fun home(): Browse = Browse(
        title = I18n.t("Local Files"),
        sections = if (tracks.isEmpty()) emptyList() else listOf(
            MusicSection(title = I18n.t("Local Files"), tracks = tracks)
        )
    )

    override suspend fun search(query: String, kind: SearchKind, offset: Int): SearchResult {
        val q = query.trim().lowercase()
        val matched = if (q.isEmpty()) tracks else tracks.filter {
            it.name.lowercase().contains(q) || it.artistNames.lowercase().contains(q) || it.album.name.lowercase().contains(q)
        }
        return if (kind == SearchKind.TRACKS) SearchResult(tracks = matched) else SearchResult()
    }

    override suspend fun recent(): List<Track> = tracks
    override suspend fun liked(offset: Int): TrackPage = TrackPage(tracks = emptyList())

    override suspend fun album(id: String): AlbumPage {
        val matched = tracks.filter { it.album.id == id }
        val album = matched.firstOrNull()?.album ?: Album(id = id, name = id)
        return AlbumPage(album = album, tracks = matched)
    }

    override suspend fun artist(id: String): ArtistPage {
        val matched = tracks.filter { it.artists.orEmpty().any { a -> a.id == id || a.name == id } }
        return ArtistPage(artist = Artist(id = id, name = id), tracks = matched)
    }

    override suspend fun lyrics(id: String): RawLyrics = withContext(Dispatchers.IO) {
        val audioFile = fileMap[id] ?: return@withContext RawLyrics()
        val lrcFile = File(musicDir, "${audioFile.nameWithoutExtension}.lrc")
        if (lrcFile.isFile) RawLyrics(lrc = lrcFile.readText(Charsets.UTF_8)) else RawLyrics()
    }

    override suspend fun stream(id: String, quality: String): StreamInfo {
        val file = fileMap[id] ?: throw SourceError.Unavailable("找不到本地文件: $id")
        return StreamInfo(
            url = file.toURI().toString(),
            type = file.extension.lowercase(),
            quality = if (file.extension.lowercase() in setOf("flac", "wav")) "lossless" else "high",
            size = file.length()
        )
    }

    companion object {
        const val SOURCE_ID = "local"
    }
}
