package com.rmc8.mionmobile

import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

class MionTileService : TileService() {
    private var controller: MediaController? = null
    private var future: ListenableFuture<MediaController>? = null
    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateTile(isPlaying)
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            updateTile(controller?.isPlaying == true)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val pending = MediaController.Builder(this, token).buildAsync()
        future = pending
        pending.addListener(
            {
                runCatching { pending.get() }.onSuccess { mc ->
                    controller = mc
                    mc.addListener(listener)
                    updateTile(mc.isPlaying)
                }
            },
            ContextCompat.getMainExecutor(this),
        )
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTile(controller?.isPlaying == true)
    }

    override fun onClick() {
        super.onClick()
        val active = controller ?: return
        val next = !active.playWhenReady
        active.playWhenReady = next
        updateTile(next)
    }

    override fun onDestroy() {
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        controller = null
        future = null
        super.onDestroy()
    }

    private fun updateTile(playing: Boolean) {
        val tile = qsTile ?: return
        val state = tileDisplayState(this, playing)
        tile.state = if (state.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = state.label
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = state.subtitle
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_mion_mark)
        tile.updateTile()
    }
}

internal data class TileDisplayState(
    val active: Boolean,
    val label: String,
    val subtitle: String,
)

internal fun tileDisplayState(context: android.content.Context, playing: Boolean): TileDisplayState =
    TileDisplayState(
        active = playing,
        label = context.getString(R.string.app_name),
        subtitle = PlaybackStateHolder.displayText(context),
    )
