package com.mojieniko.mygomusic.tv.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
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
import com.mojieniko.mygomusic.tv.ui.components.TVColorSwatchButton
import com.mojieniko.mygomusic.tv.ui.components.TVConfirmDialog
import com.mojieniko.mygomusic.tv.ui.components.TVQRCodeView
import com.mojieniko.mygomusic.tv.ui.components.TVSegmentedControl
import com.mojieniko.mygomusic.tv.ui.components.TVSettingsActionRow
import com.mojieniko.mygomusic.tv.ui.components.TVSettingsToggleRow
import com.mojieniko.mygomusic.tv.ui.library.SidebarItemRow
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.launch

private enum class SettingsTab(val titleKey: String, val icon: ImageVector) {
    PLUGINS("Plugins", TVIcons.PuzzlepieceFill),
    STORE("Plugin Store", TVIcons.SquareGrid2x2Fill),
    COMPANION("Phone Companion", TVIcons.QrCode),
    PLAYBACK("Audio Quality", TVIcons.SliderHorizontal),
    APPEARANCE("Appearance", TVIcons.PaintpaletteFill)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsScreen(
    appState: AppState,
    companion: TVCompanionServer,
    sidebarFocus: FocusRequester = remember { FocusRequester() }
) {
    var selected by remember {
        mutableStateOf(
            if (appState.pluginSources.value.isNotEmpty()) SettingsTab.PLUGINS
            else SettingsTab.COMPANION
        )
    }
    val settings by appState.settings.collectAsState()
    val availableUpdates by appState.availablePluginUpdates.collectAsState()
    val accent = TVDesign.accentColor(settings.accentPreset)
    val pluginsPrimaryFocus = remember { FocusRequester() }
    val storePrimaryFocus = remember { FocusRequester() }
    val companionPrimaryFocus = remember { FocusRequester() }
    val playbackPrimaryFocus = remember { FocusRequester() }
    val appearancePrimaryFocus = remember { FocusRequester() }
    var pluginsPrimaryMounted by remember { mutableStateOf(false) }
    var storePrimaryMounted by remember { mutableStateOf(false) }
    var companionPrimaryMounted by remember { mutableStateOf(false) }
    var playbackPrimaryMounted by remember { mutableStateOf(false) }
    var appearancePrimaryMounted by remember { mutableStateOf(false) }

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
                .focusProperties {
                    enter = { sidebarFocus }
                }
                .focusGroup()
                .clip(RoundedCornerShape(16.dp))
                .background(TVDesign.GlassCapsuleFill)
                .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                I18n.t("Settings"),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            SettingsTab.entries.forEach { tab ->
                val badgeCount = if (tab == SettingsTab.PLUGINS) availableUpdates.size else 0
                val isLast = (tab == SettingsTab.entries.last())
                SidebarItemRow(
                    I18n.t(tab.titleKey),
                    tab.icon,
                    tab == selected,
                    accent,
                    badgeCount = badgeCount,
                    modifier = (if (tab == selected) Modifier.focusRequester(sidebarFocus) else Modifier)
                        .focusProperties {
                            left = FocusRequester.Cancel
                            if (isLast) down = FocusRequester.Cancel
                            if (tab == selected) {
                                when (selected) {
                                    SettingsTab.PLUGINS -> if (pluginsPrimaryMounted) right = pluginsPrimaryFocus
                                    SettingsTab.STORE -> if (storePrimaryMounted) right = storePrimaryFocus
                                    SettingsTab.COMPANION -> if (companionPrimaryMounted) right = companionPrimaryFocus
                                    SettingsTab.PLAYBACK -> if (playbackPrimaryMounted) right = playbackPrimaryFocus
                                    SettingsTab.APPEARANCE -> if (appearancePrimaryMounted) right = appearancePrimaryFocus
                                }
                            }
                        }
                ) { selected = tab }
            }
            Spacer(Modifier.weight(1f))
            Text("MyGo Music · Android TV", color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp))
            Text("v${BuildConfig.VERSION_NAME}", color = Color.White.copy(alpha = 0.45f), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp))
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            when (selected) {
                SettingsTab.PLUGINS -> InstalledPluginsPane(
                    appState,
                    accent,
                    leftFocus = sidebarFocus,
                    primaryFocus = pluginsPrimaryFocus,
                    onPrimaryMounted = { pluginsPrimaryMounted = it }
                ) { selected = SettingsTab.COMPANION }
                SettingsTab.STORE -> PluginStorePane(
                    appState,
                    accent,
                    leftFocus = sidebarFocus,
                    primaryFocus = storePrimaryFocus,
                    onPrimaryMounted = { storePrimaryMounted = it }
                )
                SettingsTab.COMPANION -> CompanionPane(
                    companion,
                    accent,
                    leftFocus = sidebarFocus,
                    primaryFocus = companionPrimaryFocus,
                    onPrimaryMounted = { companionPrimaryMounted = it }
                )
                SettingsTab.PLAYBACK -> PlaybackPane(
                    appState,
                    accent,
                    leftFocus = sidebarFocus,
                    primaryFocus = playbackPrimaryFocus,
                    onPrimaryMounted = { playbackPrimaryMounted = it }
                )
                SettingsTab.APPEARANCE -> AppearancePane(
                    appState,
                    accent,
                    leftFocus = sidebarFocus,
                    primaryFocus = appearancePrimaryFocus,
                    onPrimaryMounted = { appearancePrimaryMounted = it }
                )
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
private fun InstalledPluginsPane(
    appState: AppState,
    accent: Color,
    leftFocus: FocusRequester,
    primaryFocus: FocusRequester,
    onPrimaryMounted: (Boolean) -> Unit,
    onOpenCompanion: () -> Unit
) {
    val plugins by appState.pluginSources.collectAsState()
    val accounts by appState.accountsBySource.collectAsState()
    val activeId by appState.activeSourceId.collectAsState()
    val failures by appState.pluginLoadFailures.collectAsState()
    val availableUpdates by appState.availablePluginUpdates.collectAsState()
    val isCheckingUpdates by appState.isCheckingUpdates.collectAsState()
    val updatingIds by appState.updatingPluginIds.collectAsState()
    val scope = rememberCoroutineScope()
    var expandedPluginId by remember { mutableStateOf<String?>(null) }
    var pendingRemove by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingSignOut by remember { mutableStateOf<Pair<String, String>?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(top = 16.dp, bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "plugins-header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(I18n.t("Plugins"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (availableUpdates.isNotEmpty()) {
                        TVActionPillButton(
                            title = I18n.t("Update All"),
                            icon = TVIcons.ArrowClockwise,
                            prominent = true,
                            accent = accent,
                            modifier = Modifier.focusProperties { left = leftFocus }
                        ) {
                            scope.launch { appState.updateAllPlugins() }
                        }
                    }
                    TVActionPillButton(
                        title = if (isCheckingUpdates) I18n.t("Loading…") else I18n.t("Check for Updates"),
                        icon = TVIcons.ArrowClockwise,
                        prominent = false,
                        accent = accent,
                        modifier = if (availableUpdates.isEmpty()) Modifier.focusProperties { left = leftFocus } else Modifier
                    ) {
                        if (!isCheckingUpdates) {
                            scope.launch { appState.checkForPluginUpdates(manual = true) }
                        }
                    }
                }
            }
        }
        if (plugins.isEmpty()) {
            item {
                DisposableEffect(Unit) {
                    onPrimaryMounted(true)
                    onDispose { onPrimaryMounted(false) }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(TVDesign.GlassCapsuleFill)
                        .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(14.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(I18n.t("No plugins installed"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(I18n.t("Scan QR code with your iPhone to install plugins, enter settings or complete web sign-in"), color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                    TVActionPillButton(
                        I18n.t("Phone Companion"),
                        TVIcons.QrCode,
                        prominent = true,
                        accent = accent,
                        modifier = Modifier
                            .focusRequester(primaryFocus)
                            .focusProperties { left = leftFocus },
                        onClick = onOpenCompanion
                    )
                }
            }
        } else {
            itemsIndexed(plugins, key = { _, it -> it.info().id }) { pIdx, p ->
                val isFirstPlugin = (pIdx == 0)
                if (isFirstPlugin) {
                    DisposableEffect(Unit) {
                        onPrimaryMounted(true)
                        onDispose { onPrimaryMounted(false) }
                    }
                }
                val info = p.info()
                val enabled = appState.isSourceEnabled(info.id)
                val active = activeId == info.id
                val acc = accounts[info.id]
                val pendingVer = availableUpdates[info.id]
                val isUpdating = info.id in updatingIds
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) accent.copy(alpha = 0.16f) else TVDesign.GlassCapsuleFill)
                        .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(14.dp))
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
                    val statusText = buildString {
                        append(acc?.let { "${I18n.t("Signed in")} · ${it.name}" } ?: if (enabled) I18n.t("Enabled") else I18n.t("Disabled"))
                        if (!pendingVer.isNullOrBlank()) {
                            append(" · 可更新至 $pendingVer")
                        }
                    }
                    Text(
                        statusText,
                        color = if (!pendingVer.isNullOrBlank()) accent else if (acc != null) Color(0xFF56E08F) else Color.White.copy(alpha = 0.6f),
                        fontSize = 11.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val hasUpdateBtn = !pendingVer.isNullOrBlank()
                        val hasSwitchBtn = !active && enabled
                        val hasSignInBtn = p.can("signIn")
                        val hasConfigBtn = !info.settings.isNullOrEmpty()
                        val leftMod = (if (isFirstPlugin) Modifier.focusRequester(primaryFocus) else Modifier)
                            .focusProperties { left = leftFocus }
                        if (hasUpdateBtn) {
                            TVActionPillButton(
                                title = if (isUpdating) I18n.t("Installing…") else I18n.t("Update"),
                                prominent = true,
                                accent = accent,
                                modifier = leftMod
                            ) {
                                if (!isUpdating) {
                                    scope.launch { appState.updatePlugin(info.id) }
                                }
                            }
                        }
                        if (hasSwitchBtn) {
                            TVActionPillButton(
                                I18n.t("Switch Source"),
                                prominent = true,
                                accent = accent,
                                modifier = if (!hasUpdateBtn) leftMod else Modifier
                            ) {
                                runCatching { leftFocus.requestFocus() }
                                appState.switchSource(info.id)
                            }
                        }
                        if (hasSignInBtn) {
                            val signInMod = if (!hasUpdateBtn && !hasSwitchBtn) leftMod else Modifier
                            TVActionPillButton(
                                title = if (acc == null) I18n.t("Sign In") else I18n.t("Sign Out"),
                                icon = if (acc == null) null else TVIcons.Logout,
                                prominent = (acc == null),
                                accent = accent,
                                modifier = signInMod
                            ) {
                                if (acc == null) {
                                    appState.startSignIn(info.id)
                                } else {
                                    pendingSignOut = info.id to info.name
                                }
                            }
                        }
                        if (hasConfigBtn) {
                            TVActionPillButton(
                                if (expandedPluginId == info.id) I18n.t("Hide Config") else I18n.t("Config"),
                                prominent = false,
                                accent = accent,
                                modifier = if (!hasUpdateBtn && !hasSwitchBtn && !hasSignInBtn) leftMod else Modifier
                            ) {
                                expandedPluginId = if (expandedPluginId == info.id) null else info.id
                            }
                        }
                        TVActionPillButton(
                            if (enabled) I18n.t("Disable") else I18n.t("Enable"),
                            prominent = false,
                            accent = accent,
                            modifier = if (!hasUpdateBtn && !hasSwitchBtn && !hasSignInBtn && !hasConfigBtn) leftMod else Modifier
                        ) {
                            appState.togglePlugin(info.id, !enabled)
                        }
                        TVActionPillButton(I18n.t("Remove"), TVIcons.Trash, prominent = false, accent = Color.Red) {
                            pendingRemove = info.id to info.name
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
                            info.settings.orEmpty().forEach { spec ->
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
        item {
            val isLocalActive = activeId == LocalMusicSource.SOURCE_ID
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isLocalActive) accent.copy(alpha = 0.16f) else TVDesign.GlassCapsuleFill)
                    .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(I18n.t("Local Files"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(I18n.tf("%d Tracks", appState.localSource.trackCount()), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
                }
                if (!isLocalActive) {
                    TVActionPillButton(
                        I18n.t("Switch Source"),
                        prominent = false,
                        accent = accent,
                        modifier = Modifier.focusProperties { left = leftFocus }
                    ) {
                        runCatching { leftFocus.requestFocus() }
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

    pendingRemove?.let { (pid, name) ->
        TVConfirmDialog(
            title = "移除插件",
            message = "确定要移除「$name」吗？移除后相关登录态将被清除。",
            confirmLabel = I18n.t("Remove"),
            accent = accent,
            destructive = true,
            onConfirm = { appState.removePlugin(pid) },
            onDismiss = { pendingRemove = null }
        )
    }

    pendingSignOut?.let { (pid, name) ->
        TVConfirmDialog(
            title = "退出登录",
            message = "确定退出「$name」的当前账号吗？",
            confirmLabel = "退出登录",
            accent = accent,
            destructive = true,
            onConfirm = { scope.launch { appState.signOut(pid) } },
            onDismiss = { pendingSignOut = null }
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PluginStorePane(
    appState: AppState,
    accent: Color,
    leftFocus: FocusRequester,
    primaryFocus: FocusRequester,
    onPrimaryMounted: (Boolean) -> Unit
) {
    val entries by appState.communityPlugins.collectAsState()
    val installingRepos by appState.installingPluginRepos.collectAsState()
    val loading by appState.isLoadingCommunity.collectAsState()
    val installError by appState.installError.collectAsState()
    val origins by appState.pluginOrigins.collectAsState()
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var repoInput by remember { mutableStateOf("") }
    var editingRepo by remember { mutableStateOf(false) }
    var wasEditingRepo by remember { mutableStateOf(false) }
    var repoEverFocused by remember { mutableStateOf(false) }
    var repoFocused by remember { mutableStateOf(false) }
    val repoFocusReq = remember { FocusRequester() }
    val repoBoxFocus = primaryFocus
    val manualRepoKey = remember(repoInput) { AppState.normalizeRepoKey(repoInput) }
    val isManualInstalling = manualRepoKey.isNotEmpty() && manualRepoKey in installingRepos

    BackHandler(enabled = editingRepo) {
        editingRepo = false
        keyboard?.hide()
    }

    LaunchedEffect(editingRepo) {
        if (editingRepo) {
            repoEverFocused = false
            runCatching { repoFocusReq.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
            if (wasEditingRepo) {
                runCatching { repoBoxFocus.requestFocus() }
            }
        }
        wasEditingRepo = editingRepo
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 16.dp, bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(I18n.t("Plugin Store"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                TVActionPillButton(
                    I18n.t("Refresh"),
                    TVIcons.ArrowClockwise,
                    prominent = false,
                    accent = accent,
                    modifier = Modifier.focusProperties { left = leftFocus }
                ) {
                    scope.launch { appState.loadCommunityPlugins() }
                }
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(TVDesign.GlassCapsuleFill)
                    .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("从 GitHub 手动安装", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (repoFocused && !editingRepo) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.09f))
                            .border(
                                1.dp,
                                if (editingRepo) accent else if (repoFocused) Color.White else Color.White.copy(alpha = 0.16f),
                                RoundedCornerShape(10.dp)
                            )
                            .then(
                                if (!editingRepo) {
                                    DisposableEffect(Unit) {
                                        onPrimaryMounted(true)
                                        onDispose { onPrimaryMounted(false) }
                                    }
                                    Modifier
                                        .focusRequester(repoBoxFocus)
                                        .focusProperties { left = leftFocus }
                                        .onFocusChanged { repoFocused = it.isFocused || it.hasFocus }
                                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                            editingRepo = true
                                        }
                                } else Modifier
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        if (editingRepo) {
                            BasicTextField(
                                value = repoInput,
                                onValueChange = { repoInput = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace, platformStyle = TVDesign.CleanPlatformTextStyle, lineHeightStyle = TVDesign.CleanLineHeightStyle),
                                cursorBrush = SolidColor(accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { editingRepo = false; keyboard?.hide() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(repoFocusReq)
                                    .onFocusChanged { st ->
                                        if (st.isFocused) {
                                            repoEverFocused = true
                                        } else if (repoEverFocused && editingRepo) {
                                            editingRepo = false
                                            keyboard?.hide()
                                        }
                                    }
                            )
                        } else if (repoInput.isBlank()) {
                            Text("owner/repo（按确认键输入仓库地址）", color = Color.White.copy(alpha = 0.48f), fontSize = 12.sp)
                        } else {
                            Text(repoInput, color = Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    TVActionPillButton(
                        title = if (isManualInstalling) I18n.t("Installing…") else I18n.t("Install"),
                        prominent = true,
                        accent = accent
                    ) {
                        val target = repoInput.trim()
                        if (target.isNotEmpty() && !isManualInstalling) {
                            editingRepo = false
                            scope.launch {
                                appState.installPluginFromGitHub(target).onSuccess { repoInput = "" }
                            }
                        }
                    }
                }
                if (!installError.isNullOrBlank()) {
                    Text(installError.orEmpty(), color = Color(0xFFFF6961), fontSize = 11.sp)
                }
            }
        }
        if (loading && entries.isEmpty()) {
            item {
                Row(
                    modifier = Modifier.padding(vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = accent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(I18n.t("Loading…"), color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }
        } else {
            items(
                entries.chunked(2),
                key = { pair -> "store-${pair.first().repo}" }
            ) { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEachIndexed { colIdx, entry ->
                        val installed = origins.values.any { it.repo.equals(entry.repo, ignoreCase = true) }
                        val isCardInstalling = AppState.normalizeRepoKey(entry.repo) in installingRepos
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(TVDesign.GlassCapsuleFill)
                                .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(entry.shortName, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Icon(TVIcons.StarFill, contentDescription = null, tint = Color(0xFFFFD60A), modifier = Modifier.size(11.dp))
                                    Text("${entry.stars}", color = Color(0xFFFFD60A), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Text(entry.repo, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (entry.description.isNotBlank()) {
                                Text(entry.description, color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(2.dp))
                            TVActionPillButton(
                                title = if (installed) I18n.t("Installed") else if (isCardInstalling) I18n.t("Installing…") else I18n.t("Install"),
                                prominent = !installed,
                                accent = accent,
                                modifier = if (colIdx == 0) Modifier.focusProperties { left = leftFocus } else Modifier
                            ) {
                                if (!isCardInstalling) {
                                    scope.launch { appState.installPluginFromGitHub(entry.repo) }
                                }
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CompanionPane(
    companion: TVCompanionServer,
    accent: Color,
    leftFocus: FocusRequester,
    primaryFocus: FocusRequester = remember { FocusRequester() },
    onPrimaryMounted: (Boolean) -> Unit = {}
) {
    val st by companion.status.collectAsState()
    val lastMsg by companion.lastEventMessage.collectAsState()

    DisposableEffect(Unit) {
        onPrimaryMounted(true)
        onDispose { onPrimaryMounted(false) }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(I18n.t("Phone Companion"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(TVDesign.GlassCapsuleFill)
                .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (st.isRunning) {
                TVQRCodeView(st.baseURLString, size = 168.dp)
            } else {
                Box(
                    modifier = Modifier.size(168.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) { Text(I18n.t("Companion Stopped"), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (st.isRunning) Color(0xFF30D158) else Color(0xFFFF9F0A))
                    )
                    Text(
                        if (st.isRunning) I18n.t("Companion Running") else I18n.t("Companion Stopped"),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (st.isRunning && st.token.isNotBlank()) {
                        Text(
                            "${I18n.t("Pairing Code")}: ${st.token}",
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                if (st.isRunning) {
                    Text(
                        st.baseURLString,
                        color = accent,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.34f))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                } else if (!st.lastError.isNullOrBlank()) {
                    Text(st.lastError.orEmpty(), color = Color(0xFFFF9F0A), fontSize = 11.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(TVIcons.Wifi, contentDescription = null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(13.dp))
                        Text(I18n.t("Companion Step 1"), color = Color.White.copy(alpha = 0.74f), fontSize = 11.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(TVIcons.QrCode, contentDescription = null, tint = Color.White.copy(alpha = 0.72f), modifier = Modifier.size(13.dp))
                        Text(I18n.t("TV Companion Sync Tip"), color = Color.White.copy(alpha = 0.74f), fontSize = 11.sp)
                    }
                }
                if (lastMsg.isNotBlank()) {
                    Text(lastMsg, color = Color(0xFF56E08F), fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    TVActionPillButton(
                        title = if (st.isRunning) I18n.t("Stop Companion") else I18n.t("Start Companion"),
                        prominent = !st.isRunning,
                        accent = accent,
                        modifier = Modifier
                            .focusRequester(primaryFocus)
                            .focusProperties { left = leftFocus }
                    ) { if (st.isRunning) companion.stop() else companion.start() }
                    TVActionPillButton(I18n.t("Refresh QR Code"), TVIcons.ArrowClockwise, prominent = false, accent = accent) {
                        companion.restartWithFreshToken()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlaybackPane(
    appState: AppState,
    accent: Color,
    leftFocus: FocusRequester? = null,
    primaryFocus: FocusRequester = remember { FocusRequester() },
    onPrimaryMounted: (Boolean) -> Unit = {}
) {
    val settings by appState.settings.collectAsState()
    val isPlaying by appState.player.isPlaying.collectAsState()
    var cacheBytes by remember { mutableStateOf(appState.player.usedCacheBytes()) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    val cacheMb = "%.1f MB".format(cacheBytes / (1024.0 * 1024.0))

    DisposableEffect(Unit) {
        onPrimaryMounted(true)
        onDispose { onPrimaryMounted(false) }
    }

    Column(modifier = Modifier.fillMaxSize().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(I18n.t("Audio Quality"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(TVDesign.GlassCapsuleFill)
                .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(16.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(I18n.t("Streaming Quality"), color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            TVSegmentedControl(
                options = AudioQuality.entries,
                selected = settings.wifiQuality,
                accent = accent,
                embeddedInGlass = true,
                firstItemFocus = primaryFocus,
                firstItemLeftFocus = leftFocus,
                iconFor = { q ->
                    when (q) {
                        AudioQuality.STANDARD -> TVIcons.MusicNote
                        AudioQuality.HIGH -> TVIcons.Sparkles
                        AudioQuality.LOSSLESS -> TVIcons.Waveform
                    }
                },
                labelFor = { I18n.t(it.labelKey) }
            ) { q ->
                appState.updateSettings { it.copy(wifiQuality = q, quality = q) }
                if (isPlaying) appState.showToast("已切换音质，下一首或重播生效")
            }
            TVSettingsToggleRow(
                title = I18n.t("Gapless Playback"),
                subtitle = "提前预缓冲下一首音频，实现曲目之间零停顿无缝衔接",
                icon = TVIcons.Waveform,
                isOn = settings.gaplessPlayback,
                accent = accent,
                modifier = if (leftFocus != null) Modifier.focusProperties { left = leftFocus } else Modifier
            ) {
                appState.updateSettings { it.copy(gaplessPlayback = !it.gaplessPlayback) }
            }
            TVSettingsActionRow(
                title = I18n.t("Clear Audio Cache"),
                subtitle = "清除已缓存的音频分段以释放电视存储空间",
                icon = TVIcons.Trash,
                valueText = cacheMb,
                accent = accent,
                destructive = true,
                modifier = if (leftFocus != null) Modifier.focusProperties { left = leftFocus } else Modifier
            ) {
                showClearCacheConfirm = true
            }
        }
    }

    if (showClearCacheConfirm) {
        TVConfirmDialog(
            title = I18n.t("Clear Audio Cache"),
            message = "确定清除全部 $cacheMb 的音频缓存吗？",
            confirmLabel = I18n.t("Clear Audio Cache"),
            accent = accent,
            destructive = true,
            onConfirm = {
                appState.player.clearCache()
                cacheBytes = appState.player.usedCacheBytes()
                appState.showToast(I18n.t("Cache cleared"))
            },
            onDismiss = { showClearCacheConfirm = false }
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
private fun AppearancePane(
    appState: AppState,
    accent: Color,
    leftFocus: FocusRequester,
    primaryFocus: FocusRequester = remember { FocusRequester() },
    onPrimaryMounted: (Boolean) -> Unit = {}
) {
    val settings by appState.settings.collectAsState()

    DisposableEffect(Unit) {
        onPrimaryMounted(true)
        onDispose { onPrimaryMounted(false) }
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 16.dp, bottom = TVDesign.BottomInset),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Text(I18n.t("Appearance"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(TVDesign.GlassCapsuleFill)
                    .border(1.dp, TVDesign.GlassTopHighlightBorder, RoundedCornerShape(16.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(I18n.t("Accent Color"), color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentColorPreset.entries.forEachIndexed { idx, p ->
                        TVColorSwatchButton(
                            title = I18n.t(p.labelKey),
                            swatchColor = TVDesign.accentColor(p),
                            isSelected = (p == settings.accentPreset),
                            modifier = if (idx == 0) Modifier.focusRequester(primaryFocus).focusProperties { left = leftFocus } else Modifier
                        ) {
                            appState.updateSettings { it.copy(accentPreset = p) }
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text(I18n.t("Stage Style"), color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                TVSegmentedControl(
                    options = StageStyle.entries,
                    selected = settings.stageStyle,
                    accent = accent,
                    embeddedInGlass = true,
                    firstItemLeftFocus = leftFocus,
                    iconFor = { TVIcons.Sparkles },
                    labelFor = { I18n.t(it.labelKey) }
                ) { s ->
                    appState.updateSettings { it.copy(stageStyle = s) }
                }
                TVSettingsToggleRow(
                    title = I18n.t("Stage Sparks"),
                    subtitle = "在律动舞台起唱瞬间绽放放射状光束火花",
                    icon = TVIcons.Sparkles,
                    isOn = settings.stageSparks,
                    accent = accent,
                    modifier = Modifier.focusProperties { left = leftFocus }
                ) {
                    appState.updateSettings { it.copy(stageSparks = !it.stageSparks) }
                }
                TVSettingsToggleRow(
                    title = I18n.t("Reduced Effects"),
                    subtitle = "为老旧电视盒子减少额外动画与粒子渲染开销",
                    icon = TVIcons.Speedometer,
                    isOn = settings.reducedEffects,
                    accent = accent,
                    modifier = Modifier.focusProperties { left = leftFocus }
                ) {
                    appState.updateSettings { it.copy(reducedEffects = !it.reducedEffects) }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text(I18n.t("Language"), color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                TVSegmentedControl(
                    options = AppLanguage.entries,
                    selected = settings.language,
                    accent = accent,
                    embeddedInGlass = true,
                    firstItemLeftFocus = leftFocus,
                    labelFor = { it.displayName }
                ) { lang ->
                    appState.updateSettings { it.copy(language = lang) }
                }
            }
        }
    }
}
