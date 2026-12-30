package com.mojieniko.mygomusic.tv.companion

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo

/**
 * 使用 Android 原生 NsdManager 注册 `_mygomusic-tv._tcp`，让 iPhone 版自动发现电视。
 */
class TVCompanionNsdService(context: Context) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var listener: NsdManager.RegistrationListener? = null

    fun register(port: Int, serviceName: String = "MyGoMusicTV") {
        unregister()
        val mgr = nsdManager ?: return
        val info = NsdServiceInfo().apply {
            this.serviceName = serviceName
            this.serviceType = "_mygomusic-tv._tcp."
            this.port = port
        }
        val regListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo?) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo?) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {}
        }
        runCatching {
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, regListener)
            listener = regListener
        }
    }

    fun unregister() {
        val cur = listener ?: return
        listener = null
        runCatching { nsdManager?.unregisterService(cur) }
    }
}
