package com.mojieniko.mygomusic.tv

import android.content.ComponentName
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mojieniko.mygomusic.tv.core.player.PlaybackService
import com.mojieniko.mygomusic.tv.ui.root.TVMainRootScreen
import com.mojieniko.mygomusic.tv.ui.theme.TVDesign

class MainActivity : ComponentActivity() {
    private val myGoApp: MyGoTVApp
        get() = application as MyGoTVApp

    private var controllerFuture: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(typography = TVDesign.AppTypography) {
                CompositionLocalProvider(
                    LocalTextStyle provides LocalTextStyle.current.copy(
                        fontFamily = TVDesign.AppFontFamily,
                        platformStyle = TVDesign.CleanPlatformTextStyle,
                        lineHeightStyle = TVDesign.CleanLineHeightStyle
                    )
                ) {
                    TVMainRootScreen(
                        appState = myGoApp.appState,
                        companion = myGoApp.companionServer,
                        onKeepScreenOnChanged = { keepOn ->
                            if (keepOn) {
                                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            } else {
                                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching {
            val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
            controllerFuture = MediaController.Builder(this, token).buildAsync()
        }
    }

    override fun onStop() {
        controllerFuture?.let { future ->
            MediaController.releaseFuture(future)
        }
        controllerFuture = null
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        myGoApp.companionServer.ensureHealthy(preferredPort = 8790)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (myGoApp.playerEngine.currentTrack.value != null) {
                        myGoApp.playerEngine.togglePlay()
                    } else {
                        myGoApp.appState.quickStartPlayback()
                    }
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    if (myGoApp.playerEngine.currentTrack.value == null) {
                        myGoApp.appState.quickStartPlayback()
                    } else if (!myGoApp.playerEngine.isPlaying.value) {
                        myGoApp.playerEngine.togglePlay()
                    }
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    if (myGoApp.playerEngine.isPlaying.value) myGoApp.playerEngine.togglePlay()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    myGoApp.playerEngine.next()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    myGoApp.playerEngine.previous()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}
