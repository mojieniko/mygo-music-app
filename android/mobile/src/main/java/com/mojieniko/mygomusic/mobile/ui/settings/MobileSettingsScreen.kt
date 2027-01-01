package com.mojieniko.mygomusic.mobile.ui.settings

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.mobile.BuildConfig
import com.mojieniko.mygomusic.mobile.ui.components.MobileCupertinoSwitch
import com.mojieniko.mygomusic.mobile.ui.components.MobileInlineTopBar
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import com.mojieniko.mygomusic.tv.core.model.AccentColorPreset
import com.mojieniko.mygomusic.tv.core.model.AppLanguage
import com.mojieniko.mygomusic.tv.core.model.AppThemeMode
import com.mojieniko.mygomusic.tv.core.model.AudioQuality
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import com.mojieniko.mygomusic.tv.core.plugin.QuickJSPluginSource
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 判断插件商店条目是否已安装（严格按 `origin.repo` 精确忽略大小写比对，避免 `.contains(id)` 误判锁死）。
 */
internal fun isCommunityPluginInstalled(repo: String, installedRepoKeys: Set<String>): Boolean =
    AppState.normalizeRepoKey(repo) in installedRepoKeys

/**
 * 手机端设置页（1:1 对齐 Apple `SettingsView` Form 结构）：
 * - 精致 `MobileCupertinoSwitch` + 单行右侧下拉菜单 + `AccentColorPickerRow`；
 * - 离线下载点击进入管理页（不再一点即清空）；
 * - 完整「歌曲缓存」「本地音乐」「插件管理（配置/更新/卸载/本地 ZIP/GitHub Token/手动仓库安装）」。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileSettingsScreen(
    appState: AppState,
    bottomPadding: Dp,
    onOpenTVSync: () -> Unit = {},
    onOpenOfflineDownloads: () -> Unit = {}
) {
    val colors = LocalMobileColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by appState.settings.collectAsState()
    val plugins by appState.pluginSources.collectAsState()
    val pluginOrigins by appState.pluginOrigins.collectAsState()
    val pluginLoadFailures by appState.pluginLoadFailures.collectAsState()
    val availableUpdates by appState.availablePluginUpdates.collectAsState()
    val accounts by appState.accountsBySource.collectAsState()
    val isCellular by appState.isOnCellularNetwork.collectAsState()
    val offlineRecords by appState.offlineTracks.collectAsState()
    val communityPlugins by appState.communityPlugins.collectAsState()
    val isLoadingCommunity by appState.isLoadingCommunity.collectAsState()
    val installingRepos by appState.installingPluginRepos.collectAsState()
    val installError by appState.installError.collectAsState()
    val sleepSec by appState.player.sleepTimerRemainingSec.collectAsState()
    val sleepAfterTrack by appState.player.sleepAfterCurrentTrack.collectAsState()

    var showPluginStore by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showTokenDialog by remember { mutableStateOf(false) }
    var signOutConfirmTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var managingPlugin by remember { mutableStateOf<QuickJSPluginSource?>(null) }
    var uninstallConfirmTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    var usedCacheBytes by remember { mutableLongStateOf(0L) }
    var localTrackCount by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            usedCacheBytes = appState.player.usedCacheBytes() + ArtworkLoader.diskCacheSizeBytes(context)
            localTrackCount = appState.localSource.trackCount().toLong()
        }
    }

    val zipImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val fileName = withContext(Dispatchers.IO) {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "plugin.zip"
            }
            val bytes = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            if (bytes != null && bytes.isNotEmpty()) {
                appState.importPluginZip(bytes, fileName)
                    .onSuccess { appState.showToast("已导入插件: $fileName") }
                    .onFailure { appState.showToast(it.message ?: "导入失败") }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        MobileInlineTopBar(title = I18n.t("Settings"))

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding)
        ) {
            // 1. 通用
            item(key = "general_section") {
                SettingsSectionHeader(I18n.t("General"))
                SettingsCard {
                    SettingsMenuPickerRow(
                        title = I18n.t("Language"),
                        currentLabel = settings.language.displayName,
                        options = AppLanguage.entries.map { it to it.displayName },
                        selected = settings.language,
                        onSelect = { lang -> appState.updateSettings { it.copy(language = lang) } }
                    )
                    SettingsDivider()
                    SettingsMenuPickerRow(
                        title = I18n.t("Theme"),
                        currentLabel = I18n.t(settings.themeMode.labelKey),
                        options = AppThemeMode.entries.map { it to I18n.t(it.labelKey) },
                        selected = settings.themeMode,
                        onSelect = { m -> appState.updateSettings { it.copy(themeMode = m) } }
                    )
                    SettingsDivider()
                    AccentColorPickerRow(
                        selectedPreset = settings.accentPreset,
                        onSelect = { preset -> appState.updateSettings { it.copy(accentPreset = preset) } }
                    )
                }
            }

            // 1.5 跨端同步到客厅电视
            item(key = "tv_sync_section") {
                SettingsSectionHeader("Apple TV / Android TV")
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenTVSync)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = TVIcons.TvFill,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = I18n.t("Sync to Living Room TV"),
                                color = colors.textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = I18n.t("Sync plugins, accounts & settings over LAN"),
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Icon(
                            imageVector = TVIcons.QrCode,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 2. 播放与音质
            item(key = "playback_section") {
                SettingsSectionHeader(I18n.t("Playback"))
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isCellular) TVIcons.RadioWaves else TVIcons.Wifi,
                            contentDescription = null,
                            tint = if (isCellular) Color(0xFFFF9F0A) else colors.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = I18n.t(if (isCellular) "Current Network: Cellular" else "Current Network: Wi-Fi"),
                            color = colors.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    SettingsDivider()
                    SettingsMenuPickerRow(
                        title = I18n.t("Wi-Fi Quality"),
                        currentLabel = I18n.t(settings.wifiQuality.labelKey),
                        options = AudioQuality.entries.map { it to I18n.t(it.labelKey) },
                        selected = settings.wifiQuality,
                        onSelect = { q ->
                            appState.updateSettings {
                                it.copy(
                                    wifiQuality = q,
                                    quality = if (!isCellular) q else it.quality
                                )
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsMenuPickerRow(
                        title = I18n.t("Cellular Quality"),
                        currentLabel = I18n.t(settings.cellularQuality.labelKey),
                        options = AudioQuality.entries.map { it to I18n.t(it.labelKey) },
                        selected = settings.cellularQuality,
                        onSelect = { q ->
                            appState.updateSettings {
                                it.copy(
                                    cellularQuality = q,
                                    quality = if (isCellular) q else it.quality
                                )
                            }
                        }
                    )
                    SettingsDivider()
                    val activeTimerKey = when {
                        sleepAfterTrack -> -1
                        sleepSec != null -> ((sleepSec ?: 0) + 59) / 60
                        else -> 0
                    }
                    val timerLabel = when {
                        sleepAfterTrack -> I18n.t("After current track")
                        sleepSec != null -> {
                            val sec = (sleepSec ?: 0).coerceAtLeast(0)
                            "%02d:%02d".format(sec / 60, sec % 60)
                        }
                        else -> I18n.t("Off")
                    }
                    SettingsMenuPickerRow(
                        title = I18n.t("Sleep Timer"),
                        currentLabel = timerLabel,
                        options = listOf(
                            0 to I18n.t("Off"),
                            -1 to I18n.t("After current track"),
                            15 to "15 ${I18n.t("min")}",
                            30 to "30 ${I18n.t("min")}",
                            45 to "45 ${I18n.t("min")}",
                            60 to "60 ${I18n.t("min")}"
                        ),
                        selected = activeTimerKey,
                        onSelect = { k ->
                            when (k) {
                                0 -> appState.player.cancelSleepTimer()
                                -1 -> appState.player.setSleepAfterCurrentTrack()
                                else -> appState.player.setSleepTimer(k)
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = I18n.t("Gapless Playback"),
                        subtitle = I18n.t("Eliminate gaps between consecutive tracks"),
                        checked = settings.gaplessPlayback,
                        onCheckedChange = { v -> appState.updateSettings { it.copy(gaplessPlayback = v) } }
                    )
                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenOfflineDownloads)
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val mb = appState.offlineStore.totalBytes() / (1024.0 * 1024.0)
                        Text(
                            text = I18n.t("Offline Downloads"),
                            color = colors.textPrimary,
                            fontSize = 15.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (offlineRecords.isEmpty()) "0 MB" else "${I18n.songs(offlineRecords.size)} · %.1f MB".format(mb),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Icon(
                            imageVector = TVIcons.ChevronRight,
                            contentDescription = null,
                            tint = colors.textTertiary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            // 2.5 歌曲缓存
            item(key = "cache_section") {
                SettingsSectionHeader(I18n.t("Cache"))
                SettingsCard {
                    val cacheOptions = listOf(
                        0 to I18n.t("Off"),
                        1024 to "1 GB",
                        2048 to "2 GB",
                        5120 to "5 GB",
                        10240 to "10 GB"
                    )
                    val cacheLabel = cacheOptions.firstOrNull { it.first == settings.cacheMB }?.second
                        ?: if (settings.cacheMB <= 0) I18n.t("Off") else "${settings.cacheMB} MB"
                    SettingsMenuPickerRow(
                        title = I18n.t("Cache Limit"),
                        currentLabel = cacheLabel,
                        options = cacheOptions,
                        selected = settings.cacheMB,
                        onSelect = { mb -> appState.updateSettings { it.copy(cacheMB = mb) } }
                    )
                    SettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showClearCacheConfirm = true }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val mb = usedCacheBytes / (1024.0 * 1024.0)
                        Text(
                            text = I18n.t("Clear Cache"),
                            color = colors.accent,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "%.1f MB".format(mb),
                            color = colors.textSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                }
            }

            // 3. 律动舞台
            item(key = "stage_section") {
                SettingsSectionHeader(I18n.t("Experiments"))
                SettingsCard {
                    SettingsMenuPickerRow(
                        title = I18n.t("Stage Style"),
                        currentLabel = I18n.t(settings.stageStyle.labelKey),
                        options = StageStyle.entries.map { it to I18n.t(it.labelKey) },
                        selected = settings.stageStyle,
                        onSelect = { st -> appState.updateSettings { it.copy(stageStyle = st) } }
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = I18n.t("Stage Sparks"),
                        subtitle = null,
                        checked = settings.stageSparks,
                        onCheckedChange = { v -> appState.updateSettings { it.copy(stageSparks = v) } }
                    )
                    SettingsDivider()
                    SettingsSwitchRow(
                        title = I18n.t("Top Comments in Quiet Parts"),
                        subtitle = I18n.t("Show song top comments during instrumental breaks"),
                        checked = settings.hotComments,
                        onCheckedChange = { v -> appState.updateSettings { it.copy(hotComments = v) } }
                    )
                }
            }

            // 4. 插件与音源
            item(key = "plugins_section") {
                SettingsSectionHeader(I18n.t("Plugins"))
                SettingsCard {
                    if (pluginLoadFailures.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.danger.copy(alpha = 0.10f))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            pluginLoadFailures.forEach { failure ->
                                Text(
                                    text = "${failure.folderName}: ${failure.reason}",
                                    color = colors.danger,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        SettingsDivider()
                    }

                    plugins.forEachIndexed { idx, src ->
                        val pid = src.manifest.id
                        val displayName = src.info().name.takeIf { it.isNotBlank() }
                            ?: src.manifest.name?.takeIf { it.isNotBlank() }
                            ?: pid
                        val enabled = appState.isSourceEnabled(pid)
                        val account = accounts[pid]
                        val updateVer = availableUpdates[pid]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { managingPlugin = src }
                                .padding(horizontal = 16.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = displayName,
                                        color = colors.textPrimary,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!updateVer.isNullOrBlank()) {
                                        Text(
                                            text = "v$updateVer",
                                            color = colors.accent,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.accentSoft)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = account?.name?.let { "${I18n.t("Signed in")}: $it" }
                                        ?: "v${src.manifest.version}",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            if (enabled && src.can("signIn")) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.pillUnselected)
                                        .clickable {
                                            if (account != null) {
                                                signOutConfirmTarget = pid to displayName
                                            } else {
                                                appState.startSignIn(pid)
                                            }
                                        }
                                        .padding(horizontal = 11.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (account != null) I18n.t("Sign Out") else I18n.t("Sign In"),
                                        color = colors.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                            }
                            MobileCupertinoSwitch(
                                checked = enabled,
                                onCheckedChange = { appState.togglePlugin(pid, it) }
                            )
                        }
                        if (idx < plugins.lastIndex) SettingsDivider()
                    }
                    if (plugins.isNotEmpty()) SettingsDivider()
                    SettingsActionRow(
                        icon = TVIcons.Sparkles,
                        title = I18n.t("Plugin Store"),
                        tint = colors.accent,
                        onClick = { showPluginStore = true }
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = TVIcons.FolderFill,
                        title = I18n.t("Import Plugin ZIP"),
                        tint = colors.textPrimary,
                        onClick = { zipImportLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = TVIcons.ArrowClockwise,
                        title = I18n.t("Check for Updates"),
                        tint = colors.textPrimary,
                        onClick = { scope.launch { appState.checkForPluginUpdates(manual = true) } }
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        icon = TVIcons.KeyFill,
                        title = "GitHub Token",
                        tint = colors.textPrimary,
                        trailingText = if (settings.githubToken.isBlank()) I18n.t("Off") else "••••••",
                        onClick = { showTokenDialog = true }
                    )
                }
            }

            // 5. 本地音乐
            item(key = "local_section") {
                SettingsSectionHeader(I18n.t("Local Files"))
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(I18n.t("Local Music"), color = colors.textPrimary, fontSize = 15.5.sp)
                            Text(I18n.songs(localTrackCount.toInt()), color = colors.textSecondary, fontSize = 12.sp)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.pillUnselected)
                                .clickable {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            appState.localSource.rescan()
                                            localTrackCount = appState.localSource.trackCount().toLong()
                                        }
                                        appState.showToast(I18n.t("Rescanned"))
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = I18n.t("Rescan"),
                                color = colors.accent,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // 6. 关于
            item(key = "about_section") {
                SettingsSectionHeader(I18n.t("About"))
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(I18n.t("Version"), color = colors.textPrimary, fontSize = 15.5.sp)
                        Text(
                            text = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            color = colors.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }

    // 清理缓存二次确认
    if (showClearCacheConfirm) {
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            containerColor = colors.elevatedSurface,
            title = { Text(I18n.t("Clear Cache"), color = colors.textPrimary) },
            text = {
                Text(
                    "%.1f MB".format(usedCacheBytes / (1024.0 * 1024.0)),
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearCacheConfirm = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            appState.player.clearCache()
                            ArtworkLoader.clearDiskCache(context)
                            usedCacheBytes = appState.player.usedCacheBytes() + ArtworkLoader.diskCacheSizeBytes(context)
                        }
                        appState.showToast(I18n.t("Cache Cleared"))
                    }
                }) {
                    Text(I18n.t("Clear Cache"), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) {
                    Text(I18n.t("Cancel"), color = colors.textSecondary)
                }
            }
        )
    }

    // 退出登录二次确认
    signOutConfirmTarget?.let { (pid, name) ->
        AlertDialog(
            onDismissRequest = { signOutConfirmTarget = null },
            containerColor = colors.elevatedSurface,
            title = { Text(I18n.t("Sign Out?"), color = colors.textPrimary) },
            text = { Text(name, color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    signOutConfirmTarget = null
                    scope.launch { appState.signOut(pid) }
                }) {
                    Text(I18n.t("Sign Out"), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { signOutConfirmTarget = null }) {
                    Text(I18n.t("Cancel"), color = colors.textSecondary)
                }
            }
        )
    }

    // 卸载插件二次确认
    uninstallConfirmTarget?.let { (pid, name) ->
        AlertDialog(
            onDismissRequest = { uninstallConfirmTarget = null },
            containerColor = colors.elevatedSurface,
            title = { Text(I18n.t("Uninstall Plugin?"), color = colors.textPrimary) },
            text = { Text(name, color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    uninstallConfirmTarget = null
                    managingPlugin = null
                    appState.removePlugin(pid)
                }) {
                    Text(I18n.t("Uninstall Plugin"), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { uninstallConfirmTarget = null }) {
                    Text(I18n.t("Cancel"), color = colors.textSecondary)
                }
            }
        )
    }

    // GitHub Token 弹窗
    if (showTokenDialog) {
        var draft by remember { mutableStateOf(settings.githubToken) }
        AlertDialog(
            onDismissRequest = { showTokenDialog = false },
            containerColor = colors.elevatedSurface,
            title = { Text("GitHub Token", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    placeholder = { Text("ghp_...", color = colors.textTertiary) }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    appState.updateSettings { it.copy(githubToken = draft.trim()) }
                    showTokenDialog = false
                }) {
                    Text(I18n.t("Save"), color = colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTokenDialog = false }) {
                    Text(I18n.t("Cancel"), color = colors.textSecondary)
                }
            }
        )
    }

    // 单个插件配置与管理 BottomSheet（info.settings / 检查更新 / 卸载）
    managingPlugin?.let { src ->
        val pid = src.manifest.id
        val info = remember(src) { src.info() }
        val specs = info.settings.orEmpty()
        val draftValues = remember(pid) {
            mutableStateMapOf<String, String>().apply {
                specs.forEach { sp ->
                    put(sp.key, src.setting(sp.key).orEmpty())
                }
            }
        }
        val updateVer = availableUpdates[pid]
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { managingPlugin = null },
            sheetState = sheetState,
            containerColor = colors.elevatedSurface,
            modifier = Modifier.statusBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = info.name.ifBlank { src.manifest.name ?: pid },
                    color = colors.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ID: $pid · v${src.manifest.version}",
                    color = colors.textSecondary,
                    fontSize = 12.5.sp
                )
                if (specs.isNotEmpty()) {
                    specs.forEach { spec ->
                        val v = draftValues[spec.key].orEmpty()
                        when (spec.type?.lowercase()) {
                            "boolean" -> Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(spec.label.ifBlank { spec.key }, color = colors.textPrimary, fontSize = 14.5.sp)
                                MobileCupertinoSwitch(
                                    checked = v.equals("true", true) || v == "1",
                                    onCheckedChange = { checked -> draftValues[spec.key] = if (checked) "true" else "false" }
                                )
                            }
                            else -> OutlinedTextField(
                                value = v,
                                onValueChange = { draftValues[spec.key] = it },
                                label = { Text(spec.label.ifBlank { spec.key }) },
                                supportingText = spec.help?.takeIf { it.isNotBlank() }?.let { h -> { Text(h) } },
                                singleLine = true,
                                visualTransformation = if (spec.type.equals("password", true)) {
                                    PasswordVisualTransformation()
                                } else {
                                    VisualTransformation.None
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Button(
                        onClick = {
                            appState.savePluginSettings(pid, draftValues.toMap())
                                .onSuccess {
                                    appState.showToast(I18n.t("Save"))
                                    managingPlugin = null
                                }
                                .onFailure { appState.showToast(it.message ?: "Save failed") }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(I18n.t("Save"))
                    }
                }
                if (!updateVer.isNullOrBlank()) {
                    Button(
                        onClick = {
                            scope.launch {
                                val ok = appState.updatePlugin(pid)
                                if (ok) managingPlugin = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${I18n.t("Update")} → v$updateVer")
                    }
                }
                Button(
                    onClick = { uninstallConfirmTarget = pid to info.name.ifBlank { pid } },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(I18n.t("Uninstall Plugin"), color = colors.danger)
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    // 插件商店 BottomSheet（精确 repo 匹配 + 手动输入仓库/URL 安装 + 错误提示与刷新）
    if (showPluginStore) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        LaunchedEffect(Unit) { appState.loadCommunityPlugins() }
        val installedRepoKeys = remember(pluginOrigins) {
            pluginOrigins.values.map { AppState.normalizeRepoKey(it.repo) }.toSet()
        }
        var manualRepo by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showPluginStore = false },
            sheetState = sheetState,
            containerColor = colors.elevatedSurface,
            modifier = Modifier.statusBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = I18n.t("Plugin Store"),
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = TVIcons.ArrowClockwise,
                        contentDescription = I18n.t("Refresh"),
                        tint = colors.accent,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { scope.launch { appState.loadCommunityPlugins() } }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualRepo,
                        onValueChange = { manualRepo = it },
                        singleLine = true,
                        placeholder = { Text(I18n.t("Manual Install"), fontSize = 12.5.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val target = manualRepo.trim()
                            if (target.isNotEmpty()) {
                                scope.launch { appState.installPluginFromGitHub(target) }
                            }
                        },
                        enabled = manualRepo.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent)
                    ) {
                        Text(I18n.t("Install"), fontSize = 12.5.sp)
                    }
                }
                if (!installError.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = installError.orEmpty(),
                        color = colors.danger,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.danger.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (isLoadingCommunity && communityPlugins.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.accent)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        items(communityPlugins, key = { it.repo }) { entry ->
                            val repoKey = AppState.normalizeRepoKey(entry.repo)
                            val isInstalling = installingRepos.contains(repoKey)
                            val isInstalled = isCommunityPluginInstalled(entry.repo, installedRepoKeys)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        entry.shortName,
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "@${entry.owner} · ★ ${entry.stars}",
                                        color = colors.textTertiary,
                                        fontSize = 11.5.sp
                                    )
                                    if (entry.description.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            entry.description,
                                            color = colors.textSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isInstalled) colors.pillUnselected else colors.accent)
                                        .clickable(enabled = !isInstalling && !isInstalled) {
                                            scope.launch { appState.installPluginFromGitHub(entry.repo) }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    when {
                                        isInstalling -> CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        isInstalled -> Text(
                                            I18n.t("Installed"),
                                            color = colors.textSecondary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        else -> Text(
                                            I18n.t("Install"),
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            SettingsDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    tint: Color,
    trailingText: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalMobileColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = tint,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        Icon(
            imageVector = TVIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(13.dp)
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    val colors = LocalMobileColors.current
    Text(
        text = title,
        color = colors.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 28.dp, end = 24.dp, top = 20.dp, bottom = 6.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val colors = LocalMobileColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.elevatedSurface)
    ) {
        content()
    }
}

@Composable
private fun SettingsDivider() {
    val colors = LocalMobileColors.current
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.5.dp)
            .background(colors.divider)
    )
}

@Composable
private fun <T> SettingsMenuPickerRow(
    title: String,
    currentLabel: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    val colors = LocalMobileColors.current
    var expanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = true }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 15.5.sp,
            modifier = Modifier.weight(1f)
        )
        Box {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = currentLabel,
                    color = colors.textSecondary,
                    fontSize = 14.5.sp,
                    maxLines = 1
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = TVIcons.ChevronUpDown,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(15.dp)
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = colors.elevatedSurface
            ) {
                options.forEach { (value, label) ->
                    val isSelected = value == selected
                    DropdownMenuItem(
                        text = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) colors.accent else colors.textPrimary,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = TVIcons.Checkmark,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelect(value)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalMobileColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = colors.textPrimary, fontSize = 15.5.sp)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(text = subtitle, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
        MobileCupertinoSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AccentColorPickerRow(
    selectedPreset: AccentColorPreset,
    onSelect: (AccentColorPreset) -> Unit
) {
    val colors = LocalMobileColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = I18n.t("Accent Color"), color = colors.textPrimary, fontSize = 15.5.sp)
            Text(text = I18n.t(selectedPreset.labelKey), color = colors.textSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AccentColorPreset.entries.forEach { preset ->
                val (r, g, b) = preset.rgb()
                val swatch = Color(r, g, b)
                val selected = selectedPreset == preset
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(preset) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .border(2.5.dp, swatch.copy(alpha = 0.48f), CircleShape)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(swatch),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = TVIcons.Checkmark,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = I18n.t(preset.labelKey),
                        color = if (selected) colors.textPrimary else colors.textSecondary,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
