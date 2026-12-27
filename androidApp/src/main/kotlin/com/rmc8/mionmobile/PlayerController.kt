package com.rmc8.mionmobile

import android.Manifest
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.ui.PlaybackSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File

internal interface PlaybackTransport {
    var playWhenReady: Boolean
    val currentPosition: Long
    val duration: Long
    fun seekTo(positionMs: Long)
    fun setPlaybackSpeed(speed: Float)
}

private class MediaControllerTransport(private val controller: MediaController) : PlaybackTransport {
    override var playWhenReady: Boolean
        get() = controller.playWhenReady
        set(value) { controller.playWhenReady = value }
    override val currentPosition: Long get() = controller.currentPosition
    override val duration: Long get() = controller.duration
    override fun seekTo(positionMs: Long) = controller.seekTo(positionMs)
    override fun setPlaybackSpeed(speed: Float) = controller.setPlaybackSpeed(speed)
}

@Stable
internal class PlayerController(
    private val saveProgress: (episodeId: Long, positionMs: Long, durationMs: Long) -> Unit = { _, _, _ -> },
    private val transportOverride: PlaybackTransport? = null,
) {
    internal var mediaController by mutableStateOf<MediaController?>(null)
    internal var currentEpisode: Episode? = null
    internal var podcasts: List<Podcast> = emptyList()
    internal var settings: PlaybackSettings = PlaybackSettings()
    internal var pausedPositionMs: Long? = null

    private fun activeTransport(): PlaybackTransport? =
        transportOverride ?: mediaController?.let(::MediaControllerTransport)

    var isPlaying by mutableStateOf(false)
        internal set
    var positionMs by mutableLongStateOf(0L)
        internal set
    var durationMs by mutableLongStateOf(0L)
        internal set
    var playbackSpeed by mutableFloatStateOf(1.0f)
        internal set
    var sleepTimerRemainingSeconds by mutableStateOf<Long?>(null)
        internal set
    var sleepAtEpisodeEnd by mutableStateOf(false)
        internal set

    fun togglePlayPause() {
        val active = activeTransport() ?: return
        if (active.playWhenReady) {
            pausedPositionMs = active.currentPosition.coerceAtLeast(0)
            active.playWhenReady = false
            isPlaying = false
            currentEpisode?.let { ep ->
                saveProgress(ep.id, active.currentPosition, active.duration.coerceAtLeast(0))
            }
            return
        }
        val rewindSeconds = settings.resumeRewindSeconds
        val pausedAt = pausedPositionMs
        if (rewindSeconds > 0 && pausedAt != null && pausedAt > 0L) {
            val target = (pausedAt - rewindSeconds * 1000L).coerceAtLeast(0L)
            active.seekTo(target)
            positionMs = target
        }
        pausedPositionMs = null
        active.playWhenReady = true
        isPlaying = true
    }

    fun seekTo(targetMs: Long) {
        val active = activeTransport() ?: return
        val clamped = targetMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        active.seekTo(clamped)
        positionMs = clamped
    }

    fun skipBy(deltaMs: Long) {
        val active = activeTransport() ?: return
        seekTo(active.currentPosition + deltaMs)
    }

    fun setSpeed(speed: Float) {
        playbackSpeed = speed
        activeTransport()?.setPlaybackSpeed(speed)
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepAtEpisodeEnd = false
        sleepTimerRemainingSeconds = minutes?.let { it * 60L }
    }

    fun toggleSleepAtEpisodeEnd() {
        sleepTimerRemainingSeconds = null
        sleepAtEpisodeEnd = !sleepAtEpisodeEnd
    }
}

@Composable
internal fun rememberPlayerController(
    viewModel: MainViewModel,
    selectedEpisode: Episode?,
    podcasts: List<Podcast>,
    playbackSettings: PlaybackSettings,
): PlayerController {
    val context = LocalContext.current
    val playRequestId by viewModel.playRequestId.collectAsStateWithLifecycle()
    val controller = remember(viewModel) {
        PlayerController(saveProgress = viewModel::saveProgress)
    }
    controller.currentEpisode = selectedEpisode
    controller.podcasts = podcasts
    controller.settings = playbackSettings

    PlayerSessionEffect(controller, playbackSettings)
    PlayerSleepTimerEffect(controller)
    PlayerConnectionEffect(context, controller, viewModel)
    PlayerBluetoothEffect(
        context = context,
        controller = controller,
        autoPause = playbackSettings.bluetoothAutoPause,
        autoPlay = playbackSettings.bluetoothAutoPlay,
    )
    PlayerProgressSavingEffect(selectedEpisode, controller, viewModel)
    PlayerMediaSetupEffect(selectedEpisode, controller, viewModel, playbackSettings, playRequestId)
    PlayerTickEffect(selectedEpisode, controller, viewModel, playbackSettings.skipOutroSeconds)
    return controller
}

@Composable
private fun PlayerSessionEffect(controller: PlayerController, playbackSettings: PlaybackSettings) {
    LaunchedEffect(controller.mediaController, playbackSettings.skipSilence, playbackSettings.volumeBoostDb) {
        val active = controller.mediaController ?: return@LaunchedEffect
        runCatching {
            active.sendCustomCommand(
                SessionCommand(PlaybackService.ACTION_SET_SKIP_SILENCE, Bundle.EMPTY),
                Bundle().apply { putBoolean(PlaybackService.EXTRA_ENABLED, playbackSettings.skipSilence) },
            )
            active.sendCustomCommand(
                SessionCommand(PlaybackService.ACTION_SET_VOLUME_BOOST, Bundle.EMPTY),
                Bundle().apply { putInt(PlaybackService.EXTRA_DB, playbackSettings.volumeBoostDb) },
            )
        }
    }
}

@Composable
private fun PlayerSleepTimerEffect(controller: PlayerController) {
    LaunchedEffect(controller.sleepTimerRemainingSeconds) {
        val current = controller.sleepTimerRemainingSeconds ?: return@LaunchedEffect
        if (current <= 0L) {
            controller.mediaController?.playWhenReady = false
            controller.sleepTimerRemainingSeconds = null
            return@LaunchedEffect
        }
        delay(1000)
        controller.sleepTimerRemainingSeconds = (current - 1L).coerceAtLeast(0L)
    }
}

@Composable
private fun PlayerConnectionEffect(
    context: Context,
    controller: PlayerController,
    viewModel: MainViewModel,
) {
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var activeController: MediaController? = null
        val mainHandler = Handler(Looper.getMainLooper())
        var retryAttempts = 0
        var lastRetryAtMs = 0L
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                controller.isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                val mc = activeController ?: return
                val episodeId = controller.currentEpisode?.id ?: return
                if (!mc.playWhenReady) return
                val now = SystemClock.elapsedRealtime()
                if (now - lastRetryAtMs > ERROR_RETRY_WINDOW_MS) retryAttempts = 0
                if (retryAttempts >= MAX_ERROR_RETRIES) return
                retryAttempts++
                lastRetryAtMs = now
                val position = mc.currentPosition.coerceAtLeast(0L)
                mainHandler.postDelayed(
                    {
                        if (activeController === mc &&
                            controller.currentEpisode?.id == episodeId &&
                            mc.playWhenReady
                        ) {
                            runCatching {
                                mc.seekTo(position)
                                mc.prepare()
                                mc.playWhenReady = true
                            }
                        }
                    },
                    ERROR_RETRY_DELAY_MS * retryAttempts,
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    if (controller.sleepAtEpisodeEnd) {
                        controller.sleepAtEpisodeEnd = false
                        activeController?.playWhenReady = false
                        return
                    }
                    val finishedId = controller.currentEpisode?.id ?: return
                    viewModel.advanceQueueAfter(finishedId)
                }
            }
        }
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mc ->
                    activeController = mc
                    mc.addListener(listener)
                    controller.isPlaying = mc.isPlaying
                    controller.mediaController = mc
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            activeController?.removeListener(listener)
            MediaController.releaseFuture(future)
            controller.mediaController = null
        }
    }
}

private const val MAX_ERROR_RETRIES = 3
private const val ERROR_RETRY_DELAY_MS = 1_500L
private const val ERROR_RETRY_WINDOW_MS = 60_000L

@Composable
private fun PlayerBluetoothEffect(
    context: Context,
    controller: PlayerController,
    autoPause: Boolean,
    autoPlay: Boolean,
) {
    DisposableEffect(context, controller.mediaController, autoPause, autoPlay) {
        val active = controller.mediaController ?: return@DisposableEffect onDispose { }
        // Wired/headset unplug is handled by ExoPlayer's handleAudioBecomingNoisy. Registering a
        // second noisy receiver here could pause playback on spurious route-change broadcasts.
        val bluetoothReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED) return
                val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                when {
                    state == BluetoothProfile.STATE_CONNECTED && autoPlay && active.mediaItemCount > 0 -> {
                        active.playWhenReady = true
                    }

                    state == BluetoothProfile.STATE_DISCONNECTED && autoPause -> {
                        // Only pause if no other external audio output is still active; otherwise a
                        // disconnect of an unrelated headset would stop active playback.
                        if (!hasExternalAudioOutput(context)) {
                            active.playWhenReady = false
                        }
                    }
                }
            }
        }
        val hasBluetoothPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val registerBluetooth = (autoPause || autoPlay) && hasBluetoothPermission && runCatching {
            ContextCompat.registerReceiver(
                context,
                bluetoothReceiver,
                IntentFilter(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED,
            )
        }.isSuccess

        onDispose {
            if (registerBluetooth) runCatching { context.unregisterReceiver(bluetoothReceiver) }
        }
    }
}

private fun hasExternalAudioOutput(context: Context): Boolean {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    val externalTypes = setOf(
        android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        android.media.AudioDeviceInfo.TYPE_BLE_HEADSET,
        android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER,
        android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
        android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
        android.media.AudioDeviceInfo.TYPE_HEARING_AID,
    )
    return runCatching {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in externalTypes }
    }.getOrDefault(false)
}

@Composable
private fun PlayerProgressSavingEffect(
    selectedEpisode: Episode?,
    controller: PlayerController,
    viewModel: MainViewModel,
) {
    DisposableEffect(selectedEpisode?.id, controller.mediaController) {
        val episodeId = selectedEpisode?.id
        val active = controller.mediaController
        onDispose {
            if (episodeId != null && active != null) {
                viewModel.saveProgress(episodeId, active.currentPosition, active.duration.coerceAtLeast(0))
            }
        }
    }
}

@Composable
private fun PlayerMediaSetupEffect(
    selectedEpisode: Episode?,
    controller: PlayerController,
    viewModel: MainViewModel,
    playbackSettings: PlaybackSettings,
    playRequestId: Long,
) {
    LaunchedEffect(selectedEpisode?.id, controller.mediaController, playRequestId) {
        val active = controller.mediaController ?: return@LaunchedEffect
        val episode = selectedEpisode ?: run {
            active.stop()
            active.clearMediaItems()
            controller.positionMs = 0L
            controller.durationMs = 0L
            return@LaunchedEffect
        }
        val currentId = active.currentMediaItem?.mediaId
        val requestedSeek = viewModel.consumePendingSeekMs()
        if (currentId == episode.id.toString() && requestedSeek == null) {
            controller.positionMs = active.currentPosition.coerceAtLeast(0)
            controller.durationMs = active.duration.coerceAtLeast(0).takeIf { it > 0 } ?: (episode.durationSeconds * 1000)
            controller.isPlaying = active.isPlaying
            return@LaunchedEffect
        }
        val savedPos = viewModel.savedPositionMs(episode.id)
        val podcastOverride = viewModel.podcastPlaybackSettingsFor(episode.podcastId)
        val introMs = (podcastOverride?.skipIntroSeconds ?: playbackSettings.skipIntroSeconds) * 1000L
        val episodeDurationMs = episode.durationSeconds * 1000L
        val startPos = resolveStartPositionMs(
            requestedSeekMs = requestedSeek,
            savedPosMs = savedPos,
            introSkipMs = introMs,
            episodeDurationMs = episodeDurationMs,
        )
        val podcast = controller.podcasts.firstOrNull { it.id == episode.podcastId }
        val metadata = MediaMetadata.Builder()
            .setTitle(episode.title)
            .setArtist(podcast?.title)
            .apply {
                podcast?.imageUrl?.takeIf { it.isNotBlank() }?.let {
                    setArtworkUri(Uri.parse(it))
                }
            }
            .build()
        val localPath = viewModel.localAudioPath(episode.id)
        val remoteUrl = if (localPath == null) viewModel.remoteStreamUrl(episode.id) else null
        val audioUri = when {
            localPath != null -> Uri.fromFile(File(localPath))
            remoteUrl != null -> Uri.parse(remoteUrl)
            else -> Uri.parse(episode.audioUrl)
        }
        val mediaItem = MediaItem.Builder()
            .setMediaId(episode.id.toString())
            .setUri(audioUri)
            .setMediaMetadata(metadata)
            .build()
        val overrideSpeed = podcastOverride?.speed
        val effectiveSpeed = overrideSpeed ?: controller.playbackSpeed
        if (overrideSpeed != null) {
            controller.playbackSpeed = overrideSpeed
        }
        controller.pausedPositionMs = null
        active.stop()
        active.clearMediaItems()
        active.setMediaItem(mediaItem)
        active.setPlaybackSpeed(effectiveSpeed)
        if (startPos > 0) active.seekTo(startPos)
        active.prepare()
        active.playWhenReady = true
        controller.durationMs = episode.durationSeconds * 1000
        controller.positionMs = startPos
    }
}

@Composable
private fun PlayerTickEffect(
    selectedEpisode: Episode?,
    controller: PlayerController,
    viewModel: MainViewModel,
    skipOutroSeconds: Int,
) {
    LaunchedEffect(selectedEpisode?.id, controller.mediaController, skipOutroSeconds) {
        val active = controller.mediaController ?: return@LaunchedEffect
        val episode = selectedEpisode ?: return@LaunchedEffect
        val podcastOverride = viewModel.podcastPlaybackSettingsFor(episode.podcastId)
        val outroMs = (podcastOverride?.skipOutroSeconds ?: skipOutroSeconds) * 1000L
        var outroSkipped = false
        val tracker = PlaybackProgressTracker()
        while (isActive) {
            delay(1000)
            controller.positionMs = active.currentPosition.coerceAtLeast(0)
            controller.durationMs = active.duration.coerceAtLeast(0).takeIf { it > 0 } ?: (episode.durationSeconds * 1000)
            val skipTarget = outroSkipTargetMs(
                positionMs = controller.positionMs,
                durationMs = controller.durationMs,
                outroMs = outroMs,
                alreadySkipped = outroSkipped,
            )
            if (skipTarget != null) {
                outroSkipped = true
                active.seekTo(skipTarget)
            }
            val outcome = tracker.onTick(active.isPlaying)
            if (outcome.saveProgress) {
                viewModel.saveProgress(episode.id, controller.positionMs, controller.durationMs)
            }
            outcome.listenedSecondsToRecord?.let { seconds ->
                viewModel.recordListening(episode.id, episode.podcastId, seconds)
            }
        }
    }
}
