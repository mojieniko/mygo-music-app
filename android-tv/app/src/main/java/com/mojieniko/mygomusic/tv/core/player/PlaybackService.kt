package com.mojieniko.mygomusic.tv.core.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.mojieniko.mygomusic.tv.MyGoTVApp

/**
 * 后台媒体会话服务：统一响应蓝牙音箱、HDMI-CEC 与实体遥控器 Play/Pause/Prev/Next 媒体键。
 * 兼容 Android 7.1.2（API 25，无 NotificationChannel）与 Android 8+。
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MyGo Music Playback",
                NotificationManager.IMPORTANCE_LOW
            )
            nm?.createNotificationChannel(channel)
        }
        val app = application as? MyGoTVApp ?: return
        val engine = app.playerEngine
        val forwardingPlayer = object : ForwardingPlayer(engine.exoPlayer) {
            override fun getAvailableCommands(): Player.Commands =
                super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_PLAY_PAUSE)
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()

            override fun isCommandAvailable(command: Int): Boolean = when (command) {
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
                else -> super.isCommandAvailable(command)
            }

            override fun hasNextMediaItem(): Boolean =
                engine.orderedQueue.size > 1 || super.hasNextMediaItem()

            override fun hasPreviousMediaItem(): Boolean =
                engine.orderedQueue.isNotEmpty() || super.hasPreviousMediaItem()

            override fun play() {
                if (engine.currentTrack.value == null) {
                    app.appState.quickStartPlayback()
                } else if (!engine.isPlaying.value) {
                    engine.togglePlay()
                } else {
                    super.play()
                }
            }

            override fun seekToNext() {
                engine.next()
            }

            override fun seekToNextMediaItem() {
                engine.next()
            }

            override fun seekToPrevious() {
                engine.previous()
            }

            override fun seekToPreviousMediaItem() {
                engine.previous()
            }
        }
        mediaSession = MediaSession.Builder(this, forwardingPlayer).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "mygo_music_playback"
    }
}
