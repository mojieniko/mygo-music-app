package com.mojieniko.mygomusic.mobile.ui.tvsync

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mojieniko.mygomusic.mobile.ui.components.MobileCupertinoSwitch
import com.mojieniko.mygomusic.mobile.ui.theme.LocalMobileColors
import com.mojieniko.mygomusic.mobile.ui.theme.MobileDesign
import com.mojieniko.mygomusic.tv.companion.DiscoveredTVCompanion
import com.mojieniko.mygomusic.tv.companion.TVCompanionNsdBrowser
import com.mojieniko.mygomusic.tv.companion.TVCompanionRemoteStatus
import com.mojieniko.mygomusic.tv.companion.TVCompanionSyncApplyReport
import com.mojieniko.mygomusic.tv.companion.TVCompanionSyncClient
import com.mojieniko.mygomusic.tv.companion.TVCompanionSyncOptions
import com.mojieniko.mygomusic.tv.core.model.I18n
import com.mojieniko.mygomusic.tv.core.state.AppState
import com.mojieniko.mygomusic.tv.ui.theme.TVIcons
import kotlinx.coroutines.launch

/**
 * 安卓手机「同步到 Apple TV / Android TV」伴侣中心：
 * - mDNS 自动发现局域网电视（`_mygomusic-tv._tcp.`）；
 * - 支持直接粘贴伴侣链接或接收 `mygo-music://tv-sync?url=...` 深链自动握手；
 * - 一键同步插件源码、会员登录态、通用偏好与可选播放队列。
 */
@Composable
fun MobileTVSyncSheet(
    appState: AppState,
    initialEndpointUrl: String? = null,
    onDismiss: () -> Unit
) {
    val colors = LocalMobileColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val nsdBrowser = remember(context) { TVCompanionNsdBrowser(context.applicationContext) }
    val discoveredTVs by nsdBrowser.discoveredTVs.collectAsState()
    val plugins by appState.pluginSources.collectAsState()
    val accounts by appState.accountsBySource.collectAsState()

    var endpointInput by remember { mutableStateOf(initialEndpointUrl.orEmpty()) }
    var selectedTV by remember { mutableStateOf<DiscoveredTVCompanion?>(null) }
    var pairingCode by remember { mutableStateOf("") }
    var remoteStatus by remember { mutableStateOf<TVCompanionRemoteStatus?>(null) }
    var syncOptions by remember { mutableStateOf(TVCompanionSyncOptions()) }
    var isConnecting by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var syncReport by remember { mutableStateOf<TVCompanionSyncApplyReport?>(null) }

    DisposableEffect(nsdBrowser) {
        nsdBrowser.start()
        onDispose { nsdBrowser.stop() }
    }

    suspend fun connect(rawInput: String) {
        isConnecting = true
        errorMessage = null
        syncReport = null
        TVCompanionSyncClient.fetchStatus(rawInput)
            .onSuccess { status ->
                remoteStatus = status
                endpointInput = status.endpointURL
            }
            .onFailure { err ->
                errorMessage = err.message ?: "连接电视伴侣失败"
            }
        isConnecting = false
    }

    LaunchedEffect(initialEndpointUrl) {
        if (!initialEndpointUrl.isNullOrBlank()) {
            connect(initialEndpointUrl)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        SideEffect {
            val win = (view.parent as? DialogWindowProvider)?.window
            if (win != null) {
                val ctrl = WindowCompat.getInsetsController(win, view)
                ctrl.isAppearanceLightStatusBars = !colors.isDark
                ctrl.isAppearanceLightNavigationBars = !colors.isDark
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 顶栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(TVIcons.Xmark, contentDescription = I18n.t("Close"), tint = colors.textPrimary)
                }
                Text(
                    text = I18n.t("Sync to TV"),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.size(48.dp))
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 20.dp,
                    vertical = 8.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 已连接状态卡片
                val remote = remoteStatus
                if (remote != null) {
                    item(key = "connected_card") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.cardSurface)
                                .border(0.75.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = remote.deviceName,
                                        color = colors.textPrimary,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${remote.activeSourceName.ifBlank { "—" }} · ${remote.installedPluginNames.size} 个插件",
                                        color = colors.textSecondary,
                                        fontSize = 12.5.sp
                                    )
                                }
                                TextButton(onClick = { remoteStatus = null; syncReport = null }) {
                                    Text(I18n.t("Disconnect"), color = colors.textSecondary)
                                }
                            }
                            if (!remote.nowPlayingTitle.isNullOrBlank()) {
                                Text(
                                    text = "正在播放：${remote.nowPlayingTitle}",
                                    color = colors.accent,
                                    fontSize = 12.5.sp
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                TVControlPill(TVIcons.BackwardFill) {
                                    scope.launch { TVCompanionSyncClient.sendPlayerControl(remote.endpointURL, "previous") }
                                }
                                TVControlPill(TVIcons.PlayFill) {
                                    scope.launch { TVCompanionSyncClient.sendPlayerControl(remote.endpointURL, "toggle") }
                                }
                                TVControlPill(TVIcons.ForwardFill) {
                                    scope.launch { TVCompanionSyncClient.sendPlayerControl(remote.endpointURL, "next") }
                                }
                            }
                        }
                    }

                    // 同步范围开关
                    item(key = "sync_options") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.cardSurface)
                                .border(0.6.dp, colors.glassBorder, RoundedCornerShape(20.dp))
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            SyncToggleRow(
                                title = "插件源码",
                                subtitle = "当前本机已安装 ${plugins.size} 个插件",
                                checked = syncOptions.includePlugins,
                                onCheckedChange = { syncOptions = syncOptions.copy(includePlugins = it) }
                            )
                            SyncToggleRow(
                                title = "账号登录态与配置",
                                subtitle = "当前已登录 ${accounts.size} 个账号",
                                checked = syncOptions.includePluginCredentials,
                                onCheckedChange = { syncOptions = syncOptions.copy(includePluginCredentials = it) }
                            )
                            SyncToggleRow(
                                title = "通用偏好设置",
                                subtitle = "音质、主题强调色、律动风格与语言",
                                checked = syncOptions.includeSettings,
                                onCheckedChange = { syncOptions = syncOptions.copy(includeSettings = it) }
                            )
                            SyncToggleRow(
                                title = "接力当前播放队列",
                                subtitle = "将当前歌曲与进度一并发送到电视",
                                checked = syncOptions.includePlaybackSession,
                                showDivider = false,
                                onCheckedChange = { syncOptions = syncOptions.copy(includePlaybackSession = it) }
                            )
                        }
                    }
                } else {
                    // 连接地址输入框
                    item(key = "connect_input") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.cardSurface)
                                .border(0.6.dp, colors.glassBorder, RoundedCornerShape(20.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "输入电视伴侣地址或配对链接",
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.background)
                                    .border(0.6.dp, colors.glassBorder, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                if (endpointInput.isEmpty()) {
                                    Text(
                                        text = "http://192.168.31.190:8790/配对码",
                                        color = colors.textTertiary,
                                        fontSize = 13.5.sp
                                    )
                                }
                                BasicTextField(
                                    value = endpointInput,
                                    onValueChange = { endpointInput = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontFamily = MobileDesign.AppFontFamily,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp
                                    ),
                                    cursorBrush = SolidColor(colors.accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Button(
                                onClick = { scope.launch { connect(endpointInput) } },
                                enabled = endpointInput.isNotBlank() && !isConnecting,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isConnecting) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Text(I18n.t("Connect"))
                                }
                            }
                        }
                    }

                    // 局域网自动发现列表
                    item(key = "discovered_tvs") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.cardSurface)
                                .border(0.6.dp, colors.glassBorder, RoundedCornerShape(20.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(TVIcons.Wifi, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = "局域网自动发现 (${discoveredTVs.size})",
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            nsdBrowser.stop()
                                            nsdBrowser.start()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = TVIcons.ArrowClockwise,
                                        contentDescription = I18n.t("Refresh"),
                                        tint = colors.accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = I18n.t("Refresh"),
                                        color = colors.accent,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Text(
                                text = "本机可同步：${plugins.size} 个插件 · ${accounts.size} 个已登录账号",
                                color = colors.textTertiary,
                                fontSize = 12.sp
                            )
                            if (discoveredTVs.isEmpty()) {
                                Text(
                                    text = "正在扫描同局域网下的 Apple TV / Android TV…",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp
                                )
                            } else {
                                discoveredTVs.forEach { tv ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.glassSurface)
                                            .clickable {
                                                selectedTV = tv
                                                pairingCode = ""
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(tv.name, color = colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                                            Text("${tv.host}:${tv.port}", color = colors.textSecondary, fontSize = 12.sp)
                                        }
                                        Icon(TVIcons.ChevronRight, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // 同步成功反馈卡片
                val report = syncReport
                if (report != null) {
                    item(key = "sync_report") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.accentSoft)
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(TVIcons.CheckmarkCircleFill, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
                            Text(
                                text = "已同步 ${report.syncedPluginIDs.size} 个插件、${report.syncedCredentialIDs.size} 个账号配置" +
                                    if (report.restoredPlaybackSession) "，并接力播放队列" else "",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // 错误提示
                if (!errorMessage.isNullOrBlank()) {
                    item(key = "error") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.danger.copy(alpha = 0.14f))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(TVIcons.Warning, contentDescription = null, tint = colors.danger, modifier = Modifier.size(18.dp))
                            Text(errorMessage.orEmpty(), color = colors.danger, fontSize = 13.sp)
                        }
                    }
                }
            }

            // 底部一键同步主按钮
            if (remoteStatus != null) {
                val canSync = !isSyncing && (
                    syncOptions.includePlugins || syncOptions.includePluginCredentials ||
                        syncOptions.includeSettings || syncOptions.includePlaybackSession
                    )
                Button(
                    onClick = {
                        val endpoint = remoteStatus?.endpointURL ?: return@Button
                        scope.launch {
                            isSyncing = true
                            errorMessage = null
                            val payload = runCatching {
                                TVCompanionSyncClient.buildPayload(appState, syncOptions, appState.deviceName)
                            }.getOrElse { err ->
                                errorMessage = err.message ?: "打包本机数据失败"
                                isSyncing = false
                                return@launch
                            }
                            TVCompanionSyncClient.pushSyncPayload(payload, endpoint)
                                .onSuccess { r ->
                                    syncReport = r
                                    appState.showToast("同步成功：${r.syncedPluginIDs.size} 个插件")
                                }
                                .onFailure { err ->
                                    errorMessage = err.message ?: "同步推送失败"
                                }
                            isSyncing = false
                        }
                    },
                    enabled = canSync,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                        .height(50.dp)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = if (isSyncing) "正在同步到电视…" else "立即同步到电视",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // 发现设备后的配对码输入弹窗
    val tv = selectedTV
    if (tv != null) {
        AlertDialog(
            onDismissRequest = { selectedTV = null },
            containerColor = colors.elevatedSurface,
            title = { Text(tv.name, color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "请输入电视屏幕上显示的 8 位配对码",
                        color = colors.textSecondary,
                        fontSize = 13.5.sp
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.background)
                            .border(0.6.dp, colors.glassBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        BasicTextField(
                            value = pairingCode,
                            onValueChange = { pairingCode = it.trim() },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = MobileDesign.AppFontFamily,
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val url = "http://${tv.host}:${tv.port}/${pairingCode.trim()}"
                        selectedTV = null
                        scope.launch { connect(url) }
                    },
                    enabled = pairingCode.isNotBlank()
                ) {
                    Text(I18n.t("Connect"), color = colors.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedTV = null }) {
                    Text(I18n.t("Cancel"), color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun TVControlPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val colors = LocalMobileColors.current
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(colors.glassSurface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun SyncToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    showDivider: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalMobileColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = colors.textSecondary, fontSize = 12.sp)
            }
            MobileCupertinoSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
        if (showDivider) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(colors.divider)
            )
        }
    }
}
