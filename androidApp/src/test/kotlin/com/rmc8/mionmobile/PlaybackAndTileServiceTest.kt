package com.rmc8.mionmobile

import android.content.Intent
import androidx.media3.session.MediaSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackAndTileServiceTest {
    @Test
    fun playbackServiceCreatesSessionAndToggleActionFlipsPlayWhenReady() {
        val serviceController = Robolectric.buildService(PlaybackService::class.java).create()
        val service = serviceController.get()
        val sessionField = PlaybackService::class.java.getDeclaredField("mediaSession").apply { isAccessible = true }
        val session = sessionField.get(service) as MediaSession
        val player = session.player
        assertFalse(player.playWhenReady)

        service.onStartCommand(
            Intent(service, PlaybackService::class.java).setAction(PlaybackService.ACTION_TOGGLE_PLAY),
            0,
            1,
        )
        assertTrue(player.playWhenReady)

        service.onStartCommand(
            Intent(service, PlaybackService::class.java).setAction(PlaybackService.ACTION_TOGGLE_PLAY),
            0,
            2,
        )
        assertFalse(player.playWhenReady)

        serviceController.destroy()
    }

    @Test
    fun pipParamsUse16By9AspectRatio() {
        assertEquals(android.util.Rational(16, 9), pipParams().aspectRatio)
    }
}
