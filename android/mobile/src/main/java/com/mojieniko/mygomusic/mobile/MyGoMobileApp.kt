package com.mojieniko.mygomusic.mobile

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.mojieniko.mygomusic.tv.core.local.LocalMusicSource
import com.mojieniko.mygomusic.tv.core.network.DualOkHttpFactory
import com.mojieniko.mygomusic.tv.core.player.MyGoAppHost
import com.mojieniko.mygomusic.tv.core.player.PlayerEngine
import com.mojieniko.mygomusic.tv.core.plugin.PluginModuleTranspiler
import com.mojieniko.mygomusic.tv.core.state.AppState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * MyGo Music Android 手机端 Application 入口。
 * - 复用 `:core` 插件引擎、播放引擎与状态中心；
 * - 开启 `allowWebSignInWithQR = true`，同时支持原生 Chrome WebView 登录与扫码登录；
 * - 监听网络制式变化，离线时冻结当前状态防止缓存键在 Wi-Fi/蜂窝之间漂移。
 */
class MyGoMobileApp : Application(), MyGoAppHost {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var localSource: LocalMusicSource
        private set
    override lateinit var playerEngine: PlayerEngine
        private set
    override lateinit var appState: AppState
        private set

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun createLaunchPendingIntent(context: Context): PendingIntent? {
        val intent = Intent(context, MobileMainActivity::class.java).apply {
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
                stateRef?.resolveEffectiveStreamingQuality()
                    ?: com.mojieniko.mygomusic.tv.core.model.AudioQuality.LOSSLESS
            },
            cacheLimitMBProvider = {
                stateRef?.currentSettings()?.cacheMB ?: 2048
            }
        )
        val createdState = AppState(
            baseDataDir = dataRoot,
            localSource = localSource,
            player = playerEngine,
            allowWebSignInWithQR = true,
            defaultDeviceName = "Android Phone"
        )
        stateRef = createdState
        appState = createdState

        registerNetworkObserver()

        appScope.launch {
            DualOkHttpFactory.installConscryptIfAvailable()
        }
    }

    private fun registerNetworkObserver() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        syncCurrentNetwork(cm)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = syncCurrentNetwork(cm)
            override fun onLost(network: Network) = syncCurrentNetwork(cm)
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                appState.updateNetworkType(isConnected = connected, isCellular = cellular)
            }
        }
        networkCallback = callback
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, callback)
        }
    }

    private fun syncCurrentNetwork(cm: ConnectivityManager) {
        val active = cm.activeNetwork
        val caps = if (active != null) cm.getNetworkCapabilities(active) else null
        val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val cellular = caps != null &&
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        appState.updateNetworkType(isConnected = connected, isCellular = cellular)
    }

    override fun onTerminate() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        networkCallback?.let { cb -> runCatching { cm?.unregisterNetworkCallback(cb) } }
        networkCallback = null
        playerEngine.release()
        super.onTerminate()
    }
}
