package com.rmc8.mionmobile

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.rmc8.mionmobile.shared.createPlatformStore
import com.rmc8.mionmobile.shared.createRssFetcher
import com.rmc8.mionmobile.shared.mionMediaRequestHeaders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var volumeBoostDb = 0
    private val mainHandler = Handler(Looper.getMainLooper())
    private var retryAttempts = 0
    private var lastRetryAtMs = 0L

    override fun onCreate() {
        super.onCreate()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

        val prefs = getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(15_000L)
            .setSeekForwardIncrementMs(30_000L)
            .setMediaSourceFactory(DefaultMediaSourceFactory(MionHttpDataSourceFactory(this)))
            .build()
        player.setWakeMode(C.WAKE_MODE_NETWORK)
        player.setSkipSilenceEnabled(prefs.getBoolean("mion-skip-silence", false))
        volumeBoostDb = prefs.getInt("mion-volume-boost-db", 0)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                applyVolumeBoost(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                PlaybackStateHolder.isPlaying = isPlaying
                MionWidgetProvider.updateAll(this@PlaybackService)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!player.playWhenReady) return
                val now = SystemClock.elapsedRealtime()
                if (now - lastRetryAtMs > ERROR_RETRY_WINDOW_MS) retryAttempts = 0
                if (retryAttempts >= MAX_ERROR_RETRIES) return
                retryAttempts++
                lastRetryAtMs = now
                val position = player.currentPosition.coerceAtLeast(0L)
                val mediaId = player.currentMediaItem?.mediaId
                mainHandler.postDelayed(
                    {
                        if (player.playWhenReady &&
                            player.currentMediaItem?.mediaId == mediaId &&
                            mediaId != null
                        ) {
                            runCatching {
                                player.seekTo(position)
                                player.prepare()
                                player.playWhenReady = true
                            }
                        }
                    },
                    ERROR_RETRY_DELAY_MS * retryAttempts,
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) retryAttempts = 0
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                PlaybackStateHolder.title = mediaMetadata.title?.toString().orEmpty()
                PlaybackStateHolder.artist = mediaMetadata.artist?.toString()
                MionWidgetProvider.updateAll(this@PlaybackService)
            }
        })

        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val bookmarkButton = CommandButton.Builder()
            .setDisplayName(getString(R.string.player_quick_bookmark))
            .setIconResId(R.drawable.ic_bookmark)
            .setSessionCommand(SessionCommand(ACTION_ADD_BOOKMARK, Bundle.EMPTY))
            .build()
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .setMediaButtonPreferences(listOf(bookmarkButton))
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                        .add(SessionCommand(ACTION_SET_SKIP_SILENCE, Bundle.EMPTY))
                        .add(SessionCommand(ACTION_SET_VOLUME_BOOST, Bundle.EMPTY))
                        .add(SessionCommand(ACTION_ADD_BOOKMARK, Bundle.EMPTY))
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(commands)
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle,
                ): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        ACTION_SET_SKIP_SILENCE -> {
                            player.setSkipSilenceEnabled(args.getBoolean(EXTRA_ENABLED, false))
                        }

                        ACTION_SET_VOLUME_BOOST -> {
                            volumeBoostDb = args.getInt(EXTRA_DB, 0)
                            applyVolumeBoost(player.audioSessionId)
                        }

                        ACTION_ADD_BOOKMARK -> {
                            val episodeId = session.player.currentMediaItem?.mediaId?.toLongOrNull()
                            if (episodeId != null) {
                                val positionSeconds = session.player.currentPosition.coerceAtLeast(0L) / 1000L
                                CoroutineScope(Dispatchers.IO).launch {
                                    runCatching {
                                        val repository = com.rmc8.mionmobile.shared.LibraryRepository(
                                            createPlatformStore(File(filesDir, "mionmobile.db").absolutePath),
                                            createRssFetcher(defaultUserAgent()),
                                            onOutboxChanged = {
                                                MionBackgroundSync.scheduleImmediateRetry(this@PlaybackService)
                                            },
                                        )
                                        repository.addBookmark(episodeId, positionSeconds, null)
                                    }
                                }
                            }
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .build()
    }

    private fun applyVolumeBoost(audioSessionId: Int) {
        runCatching {
            loudnessEnhancer?.release()
            loudnessEnhancer = null
            if (volumeBoostDb > 0 && audioSessionId != 0) {
                val enhancer = LoudnessEnhancer(audioSessionId)
                enhancer.setTargetGain(volumeBoostDb * 100)
                enhancer.enabled = true
                loudnessEnhancer = enhancer
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TOGGLE_PLAY) {
            mediaSession?.player?.let { player ->
                player.playWhenReady = !player.playWhenReady
            }
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_TOGGLE_PLAY = "com.rmc8.mionmobile.TOGGLE_PLAY"
        const val ACTION_SET_SKIP_SILENCE = "com.rmc8.mionmobile.SET_SKIP_SILENCE"
        const val ACTION_SET_VOLUME_BOOST = "com.rmc8.mionmobile.SET_VOLUME_BOOST"
        const val ACTION_ADD_BOOKMARK = "com.rmc8.mionmobile.ADD_BOOKMARK"
        const val EXTRA_ENABLED = "enabled"
        const val EXTRA_DB = "db"
        private const val MAX_ERROR_RETRIES = 3
        private const val ERROR_RETRY_DELAY_MS = 1_500L
        private const val ERROR_RETRY_WINDOW_MS = 60_000L
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private class MionHttpDataSourceFactory(private val context: Context) : DataSource.Factory {
    override fun createDataSource(): DataSource {
        val prefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        val connection = ConnectionSettings.load(prefs).toNetworkOptions()
        val mionBaseUrl = prefs.getString("mion-server-url", "").orEmpty().trim()
        val apiKey = prefs.getString("mion-api-key", "").orEmpty().trim()
        val baseFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(connection.userAgent)
            .setDefaultRequestProperties(connection.customHeaders)
            .setAllowCrossProtocolRedirects(true)
        val resolver = ResolvingDataSource.Resolver { dataSpec ->
            val headers = mionMediaRequestHeaders(dataSpec.uri.toString(), mionBaseUrl, apiKey)
            if (headers.isEmpty()) {
                dataSpec
            } else {
                dataSpec.buildUpon()
                    .setHttpRequestHeaders(dataSpec.httpRequestHeaders + headers)
                    .build()
            }
        }
        return ResolvingDataSource.Factory(baseFactory, resolver).createDataSource()
    }
}
