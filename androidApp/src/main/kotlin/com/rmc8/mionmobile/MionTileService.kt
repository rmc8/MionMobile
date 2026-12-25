package com.rmc8.mionmobile

import android.content.ComponentName
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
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
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_mion_mark)
        tile.updateTile()
    }
}
