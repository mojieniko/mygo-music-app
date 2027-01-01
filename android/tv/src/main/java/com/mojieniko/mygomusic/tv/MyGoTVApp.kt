package com.mojieniko.mygomusic.tv

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mojieniko.mygomusic.tv.companion.TVCompanionNsdService
import com.mojieniko.mygomusic.tv.companion.TVCompanionServer
import com.mojieniko.mygomusic.tv.core.local.LocalMusicSource
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import com.mojieniko.mygomusic.tv.core.player.MyGoAppHost
import com.mojieniko.mygomusic.tv.core.player.PlayerEngine
import com.mojieniko.mygomusic.tv.core.plugin.PluginModuleTranspiler
import com.mojieniko.mygomusic.tv.core.state.AppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class MyGoTVApp : Application(), MyGoAppHost {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var localSource: LocalMusicSource
        private set
    override lateinit var playerEngine: PlayerEngine
        private set
    override lateinit var appState: AppState
        private set
    lateinit var companionServer: TVCompanionServer
        private set
    private lateinit var nsdService: TVCompanionNsdService

    override fun createLaunchPendingIntent(context: Context): PendingIntent? {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onCreate() {
        super.onCreate()
        DualOkHttpFactory.init(this)

        // 注入隔离 TS 类型剥离器源码
        PluginModuleTranspiler.typeScriptProgramProvider = {
            runCatching {
                assets.open("MyGoTypeScript.js").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()
        }

        val dataRoot = File(filesDir, "mygo_data").apply { mkdirs() }
        localSource = LocalMusicSource(File(dataRoot, "local"))
        val sessionFile = File(dataRoot, "session.json")

        var stateRef: AppState? = null
        playerEngine = PlayerEngine(
            context = this,
            sessionFile = sessionFile,
            sourceResolver = { id -> stateRef?.sourceForId(id) ?: localSource },
            qualityProvider = {
                stateRef?.currentSettings()?.wifiQuality
                    ?: com.mojieniko.mygomusic.tv.core.model.AudioQuality.LOSSLESS
            },
            cacheLimitMBProvider = {
                stateRef?.currentSettings()?.cacheMB ?: 2048
            }
        )
        val createdState = AppState(dataRoot, localSource, playerEngine)
        stateRef = createdState
        appState = createdState

        nsdService = TVCompanionNsdService(this)
        companionServer = TVCompanionServer(appState, nsdService)
        appScope.launch {
            DualOkHttpFactory.installConscryptIfAvailable()
        }
        appScope.launch {
            // 延后拉起伴侣局域网服务与 mDNS 注册，让冷启动首帧与首页加载零竞争
            delay(1_500L)
            companionServer.start(preferredPort = 8790)
        }
    }

    override fun onTerminate() {
        companionServer.stop()
        playerEngine.release()
        super.onTerminate()
    }
}
