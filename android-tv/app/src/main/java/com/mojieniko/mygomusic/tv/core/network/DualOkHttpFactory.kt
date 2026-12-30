package com.mojieniko.mygomusic.tv.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.ProxyInfo
import okhttp3.OkHttpClient
import org.conscrypt.Conscrypt
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.security.Security
import java.util.concurrent.TimeUnit

/**
 * 双 OkHttp 客户端工厂：
 * - externalHttpClient：遵循系统全局 HTTP 代理（如 190 电视 192.168.31.213:7890）并严格尊重 exclList 排除列表与局域网直连规则；
 * - lanDirectHttpClient：强制 Proxy.NO_PROXY，用于 127.0.0.1 OAuth 回调中继与局域网直连通信。
 */
object DualOkHttpFactory {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var conscryptInstalled = false

    fun init(context: Context) {
        appContext = context.applicationContext
        installConscryptIfAvailable()
    }

    /**
     * 在 Android 7.1.2（API 25）上注入 Conscrypt 以获得现代 TLS 1.3 支持，不跳过证书校验。
     */
    fun installConscryptIfAvailable() {
        if (conscryptInstalled) return
        synchronized(this) {
            if (conscryptInstalled) return
            try {
                Security.insertProviderAt(Conscrypt.newProvider(), 1)
            } catch (_: Throwable) {
                // JVM 单测或不支持 JNI 的环境下静默回退系统默认 Provider
            }
            conscryptInstalled = true
        }
    }

    private val systemAwareProxySelector: ProxySelector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> {
            val host = uri?.host?.lowercase()?.trim().orEmpty()
            if (host.isEmpty() || isLocalOrLanHost(host)) {
                return listOf(Proxy.NO_PROXY)
            }
            val proxyInfo = currentSystemProxy()
            if (proxyInfo != null) {
                val pHost = proxyInfo.host
                val pPort = proxyInfo.port
                if (!pHost.isNullOrBlank() && pPort > 0 && !isExcludedByList(host, proxyInfo.exclusionList)) {
                    return listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress(pHost, pPort)))
                }
            }
            val propHost = System.getProperty("http.proxyHost")?.trim()
            val propPort = System.getProperty("http.proxyPort")?.trim()?.toIntOrNull() ?: 0
            val nonProxy = System.getProperty("http.nonProxyHosts").orEmpty()
            if (!propHost.isNullOrEmpty() && propPort > 0 && !isExcludedByNonProxyHosts(host, nonProxy)) {
                return listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress(propHost, propPort)))
            }
            return listOf(Proxy.NO_PROXY)
        }

        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
            // 由 OkHttp 上层重试/报错处理
        }
    }

    val externalHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .proxySelector(systemAwareProxySelector)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(false) // 插件 fetch 自行控制重定向与跨域头剥离
            .followSslRedirects(false)
            .build()
    }

    val externalFollowRedirectClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .proxySelector(systemAwareProxySelector)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val lanDirectHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun currentSystemProxy(): ProxyInfo? {
        val ctx = appContext ?: return null
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.defaultProxy
        } catch (_: Throwable) {
            null
        }
    }

    fun isLocalOrLanHost(rawHost: String): Boolean {
        val host = rawHost.lowercase().trim()
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "0.0.0.0") {
            return true
        }
        if (host.endsWith(".local")) return true
        if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("169.254.")) {
            return true
        }
        if (host.startsWith("172.")) {
            val parts = host.split(".")
            val second = parts.getOrNull(1)?.toIntOrNull()
            if (parts.size == 4 && second != null && second in 16..31) return true
        }
        return false
    }

    private fun isExcludedByList(host: String, exclusionList: Array<String>?): Boolean {
        if (exclusionList.isNullOrEmpty()) return false
        for (raw in exclusionList) {
            val pat = raw.trim().lowercase()
            if (pat.isEmpty()) continue
            if (host == pat) return true
            if (pat.startsWith("*") && host.endsWith(pat.substring(1))) return true
            if (pat.startsWith(".") && host.endsWith(pat)) return true
        }
        return false
    }

    private fun isExcludedByNonProxyHosts(host: String, nonProxyHosts: String): Boolean {
        if (nonProxyHosts.isBlank()) return false
        return isExcludedByList(host, nonProxyHosts.split("|").toTypedArray())
    }
}
