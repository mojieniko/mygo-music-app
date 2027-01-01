package com.mojieniko.mygomusic.tv.core.player

import android.app.PendingIntent
import android.content.Context
import com.mojieniko.mygomusic.tv.core.state.AppState

/**
 * 宿主 Application 抽象接口，用于 `:core` 中的 `PlaybackService` 与 `:tv` / `:mobile` 应用壳解耦。
 */
interface MyGoAppHost {
    val playerEngine: PlayerEngine
    val appState: AppState

    /**
     * 点击系统媒体通知栏时返回应用的 PendingIntent；返回 null 时由系统默认处理。
     */
    fun createLaunchPendingIntent(context: Context): PendingIntent? = null
}
