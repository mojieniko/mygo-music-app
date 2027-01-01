package com.mojieniko.mygomusic.tv.core.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.mojieniko.mygomusic.tv.core.artwork.ArtworkLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 后台媒体会话服务：统一响应蓝牙音箱、HDMI-CEC 与实体遥控器 Play/Pause/Prev/Next 媒体键。
 * - 兼容 Android 7.1.2（API 25，无 NotificationChannel）与 Android 8+；
 * - 覆写 pause() 确保播客进度保存；播客单集切歌自动转为 ±15s / +30s；
 * - 注入携带插件 imageHeaders 的 BitmapLoader，修复防盗链封面在通知栏与锁屏裂图。
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        val app = application as? MyGoAppHost ?: return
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
                engine.currentTrack.value?.isEpisode == true ||
                    engine.orderedQueue.size > 1 ||
                    super.hasNextMediaItem()

            override fun hasPreviousMediaItem(): Boolean =
                engine.currentTrack.value?.isEpisode == true ||
                    engine.orderedQueue.isNotEmpty() ||
                    super.hasPreviousMediaItem()

            override fun play() {
                if (engine.currentTrack.value == null) {
                    app.appState.quickStartPlayback()
                } else if (!engine.isPlaying.value) {
                    engine.togglePlay()
                } else {
                    super.play()
                }
            }

            override fun pause() {
                if (engine.isPlaying.value) {
                    engine.togglePlay()
                } else {
                    super.pause()
                }
            }

            override fun seekToNext() {
                if (engine.currentTrack.value?.isEpisode == true) {
                    engine.seek((engine.livePlaybackPosition() + 30.0).coerceAtLeast(0.0))
                } else {
                    engine.next()
                }
            }

            override fun seekToNextMediaItem() {
                seekToNext()
            }

            override fun seekToPrevious() {
                if (engine.currentTrack.value?.isEpisode == true) {
                    engine.seek((engine.livePlaybackPosition() - 15.0).coerceAtLeast(0.0))
                } else {
                    engine.previous()
                }
            }

            override fun seekToPreviousMediaItem() {
                seekToPrevious()
            }
        }
        val builder = MediaSession.Builder(this, forwardingPlayer)
            .setBitmapLoader(HeaderAwareArtworkBitmapLoader(applicationContext, serviceScope))
        app.createLaunchPendingIntent(this)?.let { builder.setSessionActivity(it) }
        mediaSession = builder.build()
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
        serviceScope.cancel()
        super.onDestroy()
    }

    private class HeaderAwareArtworkBitmapLoader(
        private val context: Context,
        private val scope: CoroutineScope
    ) : BitmapLoader {
        override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
            val bmp = BitmapFactory.decodeByteArray(data, 0, data.size)
            return if (bmp != null) {
                Futures.immediateFuture(bmp)
            } else {
                Futures.immediateFailedFuture(IllegalArgumentException("Unable to decode artwork bytes"))
            }
        }

        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
            val future = SettableFuture.create<Bitmap>()
            val urlStr = uri.toString()
            scope.launch {
                try {
                    val req = ImageRequest.Builder(context)
                        .data(urlStr)
                        .size(600)
                        .allowHardware(false)
                        .build()
                    val result = ArtworkLoader.get(context).execute(req)
                    if (result is SuccessResult) {
                        future.set(result.image.toBitmap())
                    } else {
                        future.setException(IllegalStateException("Artwork load failed: $urlStr"))
                    }
                } catch (t: Throwable) {
                    future.setException(t)
                }
            }
            return future
        }
    }

    companion object {
        const val CHANNEL_ID = "mygo_music_playback"
    }
}
