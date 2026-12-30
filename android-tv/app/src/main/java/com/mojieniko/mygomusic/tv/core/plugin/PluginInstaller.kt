package com.mojieniko.mygomusic.tv.core.plugin

import com.mojieniko.mygomusic.tv.core.model.CommunityPluginEntry
import com.mojieniko.mygomusic.tv.core.model.PluginManifest
import com.mojieniko.mygomusic.tv.core.model.PluginOrigin
import com.mojieniko.mygomusic.tv.core.model.SourceError
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * 插件安装、GitHub 仓库解析、社区插件发现与防 ZipSlip 解压。
 */
object PluginInstaller {
    private val REPO_REGEX = Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""")
    private val PLUGIN_ID_REGEX = Regex("""^[A-Za-z0-9][A-Za-z0-9_.-]*$""")
    private val json = Json { ignoreUnknownKeys = true }

    fun isValidPluginID(id: String): Boolean =
        id.isNotEmpty() && !id.contains("..") && PLUGIN_ID_REGEX.matches(id)

    fun parseRepo(input: String): String {
        var s = input.trim()
        when {
            s.startsWith("git@github.com:", ignoreCase = true) -> s = s.substring("git@github.com:".length)
            s.startsWith("https://", ignoreCase = true) -> s = s.substring("https://".length)
            s.startsWith("http://", ignoreCase = true) -> s = s.substring("http://".length)
        }
        if (s.startsWith("www.", ignoreCase = true)) s = s.substring(4)
        if (s.startsWith("github.com/", ignoreCase = true)) {
            var rest = s.substring("github.com/".length)
            rest = rest.substringBefore('#').substringBefore('?')
            val parts = rest.split('/')
            if (parts.size >= 2) rest = "${parts[0]}/${parts[1]}"
            s = rest
        }
        s = s.trimEnd('/').removeSuffix(".git")
        if (!REPO_REGEX.matches(s) || s.contains("..")) {
            throw SourceError.Message("not a GitHub repository: ${input.trim()}")
        }
        return s
    }

    fun parseVersionNumbers(version: String): List<Int>? {
        val norm = version.trim().trimStart('v', 'V').substringBefore('-').substringBefore('+')
        if (norm.isEmpty()) return null
        val nums = mutableListOf<Int>()
        for (part in norm.split('.')) {
            val n = part.toIntOrNull() ?: return null
            nums.add(n)
        }
        return nums.ifEmpty { null }
    }

    fun isNewerVersion(candidate: String, than: String): Boolean {
        val a = parseVersionNumbers(candidate)
        val b = parseVersionNumbers(than)
        if (a == null || b == null) return candidate != than && candidate.isNotEmpty()
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return false
    }

    suspend fun fetchCommunityPlugins(
        client: OkHttpClient = DualOkHttpFactory.externalFollowRedirectClient,
        githubToken: String = ""
    ): List<CommunityPluginEntry> = withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder()
            .url("https://api.github.com/search/repositories?q=topic:mygo-music-plugin&sort=stars&per_page=30")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "mygo-music-android-tv/0.1")
        if (githubToken.isNotBlank()) reqBuilder.header("Authorization", "Bearer $githubToken")

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw SourceError.Message("GitHub API HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).jsonObject
            val items = root["items"]?.jsonArray ?: return@withContext emptyList()
            items.mapNotNull { el ->
                val obj = el.jsonObject
                val fullName = obj["full_name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val owner = fullName.substringBefore('/')
                val shortName = fullName.substringAfter('/')
                val desc = obj["description"]?.jsonPrimitive?.content?.takeIf { it != "null" }.orEmpty()
                val stars = obj["stargazers_count"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                val htmlUrl = obj["html_url"]?.jsonPrimitive?.content.orEmpty()
                CommunityPluginEntry(fullName, shortName, owner, desc, stars, htmlUrl)
            }
        }
    }

    suspend fun fetchLatestReleaseVersion(
        repoInput: String,
        client: OkHttpClient = DualOkHttpFactory.externalFollowRedirectClient,
        githubToken: String = ""
    ): String? = withContext(Dispatchers.IO) {
        val repo = runCatching { parseRepo(repoInput) }.getOrNull() ?: return@withContext null
        val relReq = Request.Builder()
            .url("https://api.github.com/repos/$repo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "mygo-music-android-tv/0.1")
            .apply { if (githubToken.isNotBlank()) header("Authorization", "Bearer $githubToken") }
            .build()
        runCatching {
            client.newCall(relReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                obj["tag_name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() && it != "null" }
            }
        }.getOrNull()
    }

    suspend fun installFromGitHub(
        repoInput: String,
        pluginsDir: File,
        client: OkHttpClient = DualOkHttpFactory.externalFollowRedirectClient,
        githubToken: String = ""
    ): PluginManifest = withContext(Dispatchers.IO) {
        val repo = parseRepo(repoInput)
        val releaseUrl = "https://api.github.com/repos/$repo/releases/latest"
        var downloadUrl: String? = null
        var version = "main"

        val relReq = Request.Builder()
            .url(releaseUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "mygo-music-android-tv/0.1")
            .apply { if (githubToken.isNotBlank()) header("Authorization", "Bearer $githubToken") }
            .build()

        runCatching {
            client.newCall(relReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                    version = obj["tag_name"]?.jsonPrimitive?.content ?: "latest"
                    val assets = obj["assets"]?.jsonArray.orEmpty()
                    val zipAsset = assets.firstOrNull { a ->
                        val n = a.jsonObject["name"]?.jsonPrimitive?.content.orEmpty().lowercase()
                        n.endsWith(".zip") && !n.contains("windows") && !n.contains("darwin")
                    }
                    downloadUrl = zipAsset?.jsonObject?.get("browser_download_url")?.jsonPrimitive?.content
                        ?: obj["zipball_url"]?.jsonPrimitive?.content
                }
            }
        }

        val finalUrl = downloadUrl ?: "https://api.github.com/repos/$repo/zipball"
        val tmpZip = File.createTempFile("mygo-plugin-", ".zip")
        try {
            val dlReq = Request.Builder()
                .url(finalUrl)
                .header("User-Agent", "mygo-music-android-tv/0.1")
                .apply { if (githubToken.isNotBlank()) header("Authorization", "Bearer $githubToken") }
                .build()
            client.newCall(dlReq).execute().use { resp ->
                if (!resp.isSuccessful) throw SourceError.Message("下载插件失败：HTTP ${resp.code}")
                val bodyStream = resp.body?.byteStream() ?: throw SourceError.Message("下载插件失败：响应体为空")
                bodyStream.use { input ->
                    tmpZip.outputStream().use { output -> input.copyTo(output) }
                }
            }
            installFromZip(tmpZip, pluginsDir, PluginOrigin(repo, version))
        } finally {
            tmpZip.delete()
        }
    }

    fun installFromZip(zipFile: File, pluginsDir: File, origin: PluginOrigin? = null): PluginManifest {
        pluginsDir.mkdirs()
        val staging = File(pluginsDir, ".install-${UUID.randomUUID()}")
        staging.mkdirs()
        try {
            val canonicalStaging = staging.canonicalPath + File.separator
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(staging, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalStaging) && outFile.canonicalPath != staging.canonicalPath) {
                        throw SourceError.Message("ZipSlip path blocked: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { out -> zis.copyTo(out) }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            // 查找 plugin.json（允许顶层带一层仓库子目录）
            val manifestFile = File(staging, "plugin.json").takeIf { it.isFile }
                ?: staging.walkTopDown().maxDepth(3).firstOrNull { it.name == "plugin.json" && it.isFile }
                ?: throw SourceError.Message("ZIP 中未找到 plugin.json")

            val pluginRoot = manifestFile.parentFile ?: staging
            val manifest = json.decodeFromString<PluginManifest>(manifestFile.readText(Charsets.UTF_8))
            if (!isValidPluginID(manifest.id) || manifest.id == "demo") {
                throw SourceError.Message("Invalid plugin id: ${manifest.id}")
            }

            if (origin != null) {
                File(pluginRoot, ".origin.json").writeText(
                    json.encodeToString(PluginOrigin.serializer(), origin),
                    Charsets.UTF_8
                )
            }

            val target = File(pluginsDir, manifest.id)
            val backup = File(pluginsDir, ".bak-${UUID.randomUUID()}")
            if (target.exists()) target.renameTo(backup)
            try {
                if (!pluginRoot.renameTo(target)) {
                    pluginRoot.copyRecursively(target, overwrite = true)
                }
            } catch (e: Exception) {
                if (backup.exists()) backup.renameTo(target)
                throw e
            } finally {
                backup.deleteRecursively()
            }
            return manifest
        } finally {
            staging.deleteRecursively()
        }
    }
}
