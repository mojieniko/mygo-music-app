package com.mojieniko.mygomusic.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QrCode
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mojieniko.mygomusic.tv.BuildConfig
import com.mojieniko.mygomusic.tv.companion.TVCompanionServer
import com.mojieniko.mygomusic.tv.core.local.LocalMusicSource
import com.mojieniko.mygomusic.tv.core.model.AccentColorPreset
import com.mojieniko.mygomusic.tv.core.model.AppLanguage
import com.mojieniko.mygomusic.tv.core.model.AudioQuality
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.model.StageStyle
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.components.TVActionPillButton
import com.mojieniko.mygomusic.tv.ui.components.TVQRCodeView
import com.mojieniko.mygomusic.tv.ui.library.SidebarItemRow
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import kotlinx.coroutines.launch

private enum class SettingsTab(val titleKey: String, val icon: ImageVector) {
    PLUGINS("Plugins", Icons.Rounded.Extension),
    STORE("Plugin Store", Icons.Rounded.Apps),
    COMPANION("Phone Companion", Icons.Rounded.QrCode),
    PLAYBACK("Audio Quality", Icons.Rounded.GraphicEq),
    APPEARANCE("Appearance", Icons.Rounded.Palette)
}

@Composable
fun SettingsScreen(
    appState: AppState,
    companion: TVCompanionServer
) {
    var selected by remember { mutableStateOf(SettingsTab.COMPANION) }
    val settings by appState.settings.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val sidebarFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { sidebarFocus.requestFocus() }
    }

    LaunchedEffect(selected) {
        if (selected == SettingsTab.STORE && appState.communityPlugins.value.isEmpty()) {
            appState.loadCommunityPlugins()
        }
        if (selected == SettingsTab.COMPANION) {
            companion.ensureHealthy()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TVDesign.HorizontalInset, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(TVDesign.SidebarSpacing)
    ) {
        Column(
            modifier = Modifier
                .width(TVDesign.SidebarWidth)
                .fillMaxHeight()
                .focusGroup()
                .clip(RoundedCornerShape(16.dp))
                .background(TVDesign.GlassSurface)
                .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                I18n.t("Settings"),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            SettingsTab.entries.forEach { tab ->
                SidebarItemRow(
                    I18n.t(tab.titleKey),
                    tab.icon,
                    tab == selected,
                    accent,
                    modifier = if (tab == selected) Modifier.focusRequester(sidebarFocus) else Modifier
                ) { selected = tab }
            }
            Spacer(Modifier.weight(1f))
            Text("MyGo Music · Android TV", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp))
            Text("v${BuildConfig.VERSION_NAME}", color = Color.White.copy(alpha = 0.45f), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp))
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            when (selected) {
                SettingsTab.PLUGINS -> InstalledPluginsPane(appState, accent) { selected = SettingsTab.COMPANION }
                SettingsTab.STORE -> PluginStorePane(appState, accent)
                SettingsTab.COMPANION -> CompanionPane(companion, accent)
                SettingsTab.PLAYBACK -> PlaybackPane(appState, accent)
                SettingsTab.APPEARANCE -> AppearancePane(appState, accent)
            }
        }
    }
}

@Composable
private fun InstalledPluginsPane(appState: AppState, accent: Color, onOpenCompanion: () -> Unit) {
    val plugins by appState.pluginSources.collectAsState()
    val accounts by appState.accountsBySource.collectAsState()
    val activeId by appState.activeSourceId.collectAsState()
    val failures by appState.pluginLoadFailures.collectAsState()
    var expandedPluginId by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(top = 6.dp, bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text(I18n.t("Plugins"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        if (plugins.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(TVDesign.GlassSurface)
                        .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(14.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(I18n.t("No plugins installed"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(I18n.t("Scan QR code with your iPhone to install plugins, enter settings or complete web sign-in"), color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                    TVActionPillButton(I18n.t("Phone Companion"), Icons.Rounded.QrCode, prominent = true, accent = accent, onClick = onOpenCompanion)
                }
            }
        } else {
            items(plugins) { p ->
                val info = p.info()
                val enabled = appState.isSourceEnabled(info.id)
                val active = activeId == info.id
                val acc = accounts[info.id]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) accent.copy(alpha = 0.16f) else TVDesign.GlassSurface)
                        .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(info.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        info.version?.let { Text("v$it", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp) }
                        if (active) {
                            Text(
                                I18n.t("Active"), color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(CircleShape).background(accent.copy(alpha = 0.24f)).padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        acc?.let { "${I18n.t("Signed in")} · ${it.name}" } ?: if (enabled) I18n.t("Enabled") else I18n.t("Disabled"),
                        color = if (acc != null) Color(0xFF56E08F) else Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!active && enabled) {
                            TVActionPillButton(I18n.t("Switch Source"), prominent = true, accent = accent) { appState.switchSource(info.id) }
                        }
                        if (p.can("signIn")) {
                            TVActionPillButton(I18n.t("Sign In"), prominent = acc == null, accent = accent) { appState.startSignIn(info.id) }
                        }
                        if (!info.settings.isNullOrEmpty()) {
                            TVActionPillButton(
                                if (expandedPluginId == info.id) "收起配置" else "配置",
                                prominent = false,
                                accent = accent
                            ) {
                                expandedPluginId = if (expandedPluginId == info.id) null else info.id
                            }
                        }
                        TVActionPillButton(if (enabled) I18n.t("Disable") else I18n.t("Enable"), prominent = false, accent = accent) {
                            appState.togglePlugin(info.id, !enabled)
                        }
                        TVActionPillButton(I18n.t("Remove"), Icons.Rounded.Delete, prominent = false, accent = Color.Red) {
                            appState.removePlugin(info.id)
                        }
                    }
                    if (expandedPluginId == info.id && !info.settings.isNullOrEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.28f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            info.settings.forEach { spec ->
                                val rawVal = p.setting(spec.key)
                                val displayVal = if (rawVal.isBlank()) "未设置"
                                else if (spec.type.equals("secret", true) || spec.key.contains("cookie", true) || spec.key.contains("token", true)) "已配置（已隐藏）"
                                else rawVal
                                Text(
                                    "• ${spec.label}: $displayVal",
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                "提示：可通过手机伴侣扫码页快捷修改插件配置与凭据",
                                color = Color.White.copy(alpha = 0.48f),
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
        // 内置本地音源卡
        item {
            val isLocalActive = activeId == LocalMusicSource.SOURCE_ID
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isLocalActive) accent.copy(alpha = 0.16f) else TVDesign.GlassSurface)
                    .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(I18n.t("Local Files"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(I18n.tf("%d Tracks", appState.localSource.trackCount()), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                }
                if (!isLocalActive) {
                    TVActionPillButton(I18n.t("Switch Source"), prominent = false, accent = accent) {
                        appState.switchSource(LocalMusicSource.SOURCE_ID)
                    }
                }
            }
        }
        if (failures.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(I18n.t("Load Warnings"), color = Color(0xFFFF9F0A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    failures.forEach { Text("• ${it.folderName}: ${it.reason}", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp) }
                }
            }
        }
    }
}

@Composable
private fun PluginStorePane(appState: AppState, accent: Color) {
    val entries by appState.communityPlugins.collectAsState()
    val installing by appState.isInstallingPlugin.collectAsState()
    val origins by appState.pluginOrigins.collectAsState()
    val scope = rememberCoroutineScope()

    LazyColumn(
        contentPadding = PaddingValues(top = 6.dp, bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(I18n.t("Plugin Store"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                TVActionPillButton(I18n.t("Refresh"), Icons.Rounded.Refresh, prominent = false, accent = accent) {
                    scope.launch { appState.loadCommunityPlugins() }
                }
            }
        }
        items(entries) { entry ->
            val installed = origins.values.any { it.repo.equals(entry.repo, ignoreCase = true) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TVDesign.GlassSurface)
                    .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${entry.shortName}  ★ ${entry.stars}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(entry.repo, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    if (entry.description.isNotBlank()) {
                        Text(entry.description, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, maxLines = 2)
                    }
                }
                TVActionPillButton(
                    title = if (installed) I18n.t("Installed") else if (installing) I18n.t("Installing…") else I18n.t("Install"),
                    prominent = !installed,
                    accent = accent
                ) {
                    scope.launch { appState.installPluginFromGitHub(entry.repo) }
                }
            }
        }
    }
}

@Composable
private fun CompanionPane(companion: TVCompanionServer, accent: Color) {
    val st by companion.status.collectAsState()
    val lastMsg by companion.lastEventMessage.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(I18n.t("Phone Companion"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(TVDesign.GlassSurface)
                .border(1.dp, TVDesign.GlassBorder, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (st.isRunning) {
                TVQRCodeView(st.baseURLString, size = 166.dp)
            } else {
                Box(
                    modifier = Modifier.size(166.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) { Text(I18n.t("Companion Stopped"), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                Text(
                    if (st.isRunning) I18n.t("Companion Running") else I18n.t("Companion Stopped"),
                    color = if (st.isRunning) Color(0xFF30D158) else Color(0xFFFF9F0A),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                if (st.isRunning) {
                    Text(st.baseURLString, color = accent, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                    Text("${I18n.t("Pairing Code")}: ${st.token}", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                } else if (!st.lastError.isNullOrBlank()) {
                    Text(st.lastError.orEmpty(), color = Color(0xFFFF9F0A), fontSize = 11.sp)
                }
                Text("• ${I18n.t("TV Companion Sync Tip")}", color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
                Text("• ${I18n.t("Companion Step 1")}", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                if (lastMsg.isNotBlank()) {
                    Text(lastMsg, color = Color(0xFF56E08F), fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    TVActionPillButton(
                        title = if (st.isRunning) I18n.t("Stop Companion") else I18n.t("Start Companion"),
                        prominent = !st.isRunning,
                        accent = accent
                    ) { if (st.isRunning) companion.stop() else companion.start() }
                    TVActionPillButton(I18n.t("Refresh QR Code"), Icons.Rounded.Refresh, prominent = false, accent = accent) {
                        companion.restartWithFreshToken()
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaybackPane(appState: AppState, accent: Color) {
    val settings by appState.settings.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    var cacheBytes by remember { mutableStateOf(appState.player.usedCacheBytes()) }
    val cacheMb = "%.1f MB".format(cacheBytes / (1024.0 * 1024.0))

    Column(modifier = Modifier.fillMaxSize().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(I18n.t("Audio Quality"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(I18n.t("Streaming Quality"), color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AudioQuality.entries.forEach { q ->
                TVActionPillButton(I18n.t(q.labelKey), prominent = (q == settings.wifiQuality), accent = accent) {
                    appState.updateSettings { it.copy(wifiQuality = q, quality = q) }
                    if (isPlaying) {
                        appState.showToast("已切换音质，下一首或重播生效")
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TVActionPillButton(
                "${I18n.t("Gapless Playback")}: ${if (settings.gaplessPlayback) I18n.t("Enabled") else I18n.t("Disabled")}",
                prominent = settings.gaplessPlayback,
                accent = accent
            ) { appState.updateSettings { it.copy(gaplessPlayback = !it.gaplessPlayback) } }
            TVActionPillButton("${I18n.t("Clear Audio Cache")} ($cacheMb)", Icons.Rounded.Delete, prominent = false, accent = Color.Red) {
                appState.player.clearCache()
                cacheBytes = appState.player.usedCacheBytes()
                appState.showToast(I18n.t("Cache cleared"))
            }
        }
    }
}

@Composable
private fun AppearancePane(appState: AppState, accent: Color) {
    val settings by appState.settings.collectAsState()

    Column(modifier = Modifier.fillMaxSize().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(I18n.t("Appearance"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(I18n.t("Accent Color"), color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentColorPreset.entries.forEach { p ->
                TVActionPillButton(I18n.t(p.labelKey), prominent = (p == settings.accentPreset), accent = TVDesign.accentColor(p)) {
                    appState.updateSettings { it.copy(accentPreset = p) }
                }
            }
        }
        Text(I18n.t("Stage Style"), color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StageStyle.entries.forEach { s ->
                TVActionPillButton(I18n.t(s.labelKey), prominent = (s == settings.stageStyle), accent = accent) {
                    appState.updateSettings { it.copy(stageStyle = s) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TVActionPillButton(
                "${I18n.t("Stage Sparks")}: ${if (settings.stageSparks) I18n.t("Enabled") else I18n.t("Disabled")}",
                prominent = settings.stageSparks,
                accent = accent
            ) { appState.updateSettings { it.copy(stageSparks = !it.stageSparks) } }
            TVActionPillButton(
                "${I18n.t("Reduced Effects")}: ${if (settings.reducedEffects) I18n.t("Enabled") else I18n.t("Disabled")}",
                prominent = settings.reducedEffects,
                accent = accent
            ) { appState.updateSettings { it.copy(reducedEffects = !it.reducedEffects) } }
        }
        Text(I18n.t("Language"), color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
                TVActionPillButton(lang.displayName, prominent = (lang == settings.language), accent = accent) {
                    appState.updateSettings { it.copy(language = lang) }
                }
            }
        }
    }
}
