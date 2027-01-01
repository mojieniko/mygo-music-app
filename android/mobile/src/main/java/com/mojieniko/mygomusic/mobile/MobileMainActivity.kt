package com.mojieniko.mygomusic.mobile

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mojieniko.mygomusic.mobile.ui.root.MobileRootScreen
import com.mojieniko.mygomusic.mobile.ui.theme.MobileTheme
import com.mojieniko.mygomusic.tv.companion.TVCompanionSyncClient
import com.mojieniko.mygomusic.tv.core.model.AppThemeMode
import com.mojieniko.mygomusic.tv.core.player.PlaybackService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MyGo Music Android 手机端主 Activity（Edge-to-Edge 全屏、媒体音量流、屏幕常亮、媒体键、通知栏绑定与 `mygo-music://tv-sync` 深链）。
 */
class MobileMainActivity : ComponentActivity() {
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val pendingTVSyncUrl = mutableStateOf<String?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 授权结果不影响主流程 */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 绑定硬件物理音量键默认控制媒体音量流（即使暂停或未起播）
        volumeControlStream = AudioManager.STREAM_MUSIC
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        handleIncomingIntent(intent)

        val app = application as MyGoMobileApp
        requestNotificationPermissionIfNeeded()

        setContent {
            val settings by app.appState.settings.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }

            var nowPlayingVisible by remember { mutableStateOf(false) }
            var forceDarkStatusBar by remember { mutableStateOf(false) }
            var keepScreenOn by remember { mutableStateOf(false) }

            LaunchedEffect(isDark, nowPlayingVisible, forceDarkStatusBar) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                val useWhiteIcons = nowPlayingVisible || forceDarkStatusBar || isDark
                controller.isAppearanceLightStatusBars = !useWhiteIcons
                controller.isAppearanceLightNavigationBars = if (nowPlayingVisible) false else !isDark
            }

            LaunchedEffect(keepScreenOn) {
                if (keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            MobileTheme(
                darkTheme = isDark,
                accentPreset = settings.accentPreset
            ) {
                MobileRootScreen(
                    appState = app.appState,
                    initialTVSyncUrl = pendingTVSyncUrl.value,
                    onConsumeTVSyncUrl = { pendingTVSyncUrl.value = null },
                    onNowPlayingVisibleChanged = { nowPlayingVisible = it },
                    onKeepScreenOnChanged = { keepScreenOn = it },
                    onForceDarkStatusBarChanged = { forceDarkStatusBar = it }
                )
            }
        }

        // 延后绑定 MediaSessionService，确保冷启动首帧零竞争
        lifecycleScope.launch {
            delay(1_200L)
            bindPlaybackSession()
        }
    }

    override fun onPause() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val raw = intent?.dataString ?: return
        val resolved = TVCompanionSyncClient.extractCompanionEndpoint(raw)
        if (!resolved.isNullOrBlank()) {
            pendingTVSyncUrl.value = resolved
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun bindPlaybackSession() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val app = application as? MyGoMobileApp
            if (app != null) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_HEADSETHOOK -> {
                        if (app.playerEngine.currentTrack.value == null) {
                            app.appState.quickStartPlayback()
                        } else {
                            app.playerEngine.togglePlay()
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> {
                        if (app.playerEngine.currentTrack.value == null) {
                            app.appState.quickStartPlayback()
                        } else if (!app.playerEngine.isPlaying.value) {
                            app.playerEngine.togglePlay()
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        if (app.playerEngine.isPlaying.value) {
                            app.playerEngine.togglePlay()
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_NEXT -> {
                        app.playerEngine.next()
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                        app.playerEngine.previous()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onDestroy()
    }
}
