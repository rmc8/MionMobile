package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.ui.PlaybackSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakePlaybackTransport(
    playWhenReady: Boolean = false,
    currentPosition: Long = 0L,
    duration: Long = 60_000L,
) : PlaybackTransport {
    override var playWhenReady: Boolean = playWhenReady
    override var currentPosition: Long = currentPosition
    override var duration: Long = duration
    val seekTargets = mutableListOf<Long>()
    val speeds = mutableListOf<Float>()

    override fun seekTo(positionMs: Long) {
        seekTargets += positionMs
        currentPosition = positionMs
    }

    override fun setPlaybackSpeed(speed: Float) {
        speeds += speed
    }
}

private fun playerEpisode(id: Long = 7L) = Episode(
    id = id,
    podcastId = 1L,
    guid = "guid-$id",
    title = "Episode $id",
    audioUrl = "https://example.com/$id.mp3",
    durationSeconds = 60L,
    publishedAt = 1L,
    description = null,
)

class PlayerControllerTest {
    @Test
    fun pauseSavesProgressAndResumeAppliesRewind() {
        val saved = mutableListOf<Triple<Long, Long, Long>>()
        val transport = FakePlaybackTransport(playWhenReady = true, currentPosition = 30_000L, duration = 60_000L)
        val controller = PlayerController(
            saveProgress = { id, position, duration -> saved += Triple(id, position, duration) },
            transportOverride = transport,
        )
        controller.currentEpisode = playerEpisode()
        controller.settings = PlaybackSettings(resumeRewindSeconds = 10)

        controller.togglePlayPause()
        assertFalse(transport.playWhenReady)
        assertFalse(controller.isPlaying)
        assertEquals(30_000L, controller.pausedPositionMs)
        assertEquals(listOf(Triple(7L, 30_000L, 60_000L)), saved)

        controller.togglePlayPause()
        assertTrue(transport.playWhenReady)
        assertTrue(controller.isPlaying)
        assertEquals(listOf(20_000L), transport.seekTargets)
        assertEquals(20_000L, controller.positionMs)
        assertNull(controller.pausedPositionMs)
    }

    @Test
    fun resumeRewindClampsAtZeroWhenPausedEarly() {
        val transport = FakePlaybackTransport(playWhenReady = true, currentPosition = 3_000L, duration = 60_000L)
        val controller = PlayerController(transportOverride = transport)
        controller.settings = PlaybackSettings(resumeRewindSeconds = 10)

        controller.togglePlayPause()
        controller.togglePlayPause()
        assertTrue(transport.playWhenReady)
        assertEquals(listOf(0L), transport.seekTargets)
        assertEquals(0L, controller.positionMs)
    }

    @Test
    fun seekAndSkipClampWithinDuration() {
        val transport = FakePlaybackTransport(currentPosition = 25_000L, duration = 60_000L)
        val controller = PlayerController(transportOverride = transport)
        controller.durationMs = 60_000L

        controller.seekTo(-1_000L)
        assertEquals(0L, controller.positionMs)
        controller.seekTo(99_000L)
        assertEquals(60_000L, controller.positionMs)

        controller.durationMs = 60_000L
        transport.currentPosition = 25_000L
        controller.skipBy(5_000L)
        assertEquals(30_000L, controller.positionMs)
        controller.skipBy(-40_000L)
        assertEquals(0L, controller.positionMs)
        assertEquals(listOf(0L, 60_000L, 30_000L, 0L), transport.seekTargets)
    }

    @Test
    fun speedAndSleepTimerUpdateState() {
        val transport = FakePlaybackTransport()
        val controller = PlayerController(transportOverride = transport)

        controller.setSpeed(1.5f)
        assertEquals(1.5f, controller.playbackSpeed)
        assertEquals(listOf(1.5f), transport.speeds)

        controller.setSleepTimerMinutes(5)
        assertEquals(300L, controller.sleepTimerRemainingSeconds)
        assertFalse(controller.sleepAtEpisodeEnd)

        controller.toggleSleepAtEpisodeEnd()
        assertNull(controller.sleepTimerRemainingSeconds)
        assertTrue(controller.sleepAtEpisodeEnd)

        controller.setSleepTimerMinutes(1)
        assertEquals(60L, controller.sleepTimerRemainingSeconds)
        assertFalse(controller.sleepAtEpisodeEnd)

        controller.setSleepTimerMinutes(null)
        assertNull(controller.sleepTimerRemainingSeconds)
        assertFalse(controller.sleepAtEpisodeEnd)
    }

    @Test
    fun noTransportIsSafeNoOpExceptSpeedState() {
        val controller = PlayerController()
        controller.currentEpisode = playerEpisode()
        controller.togglePlayPause()
        controller.seekTo(1_000L)
        controller.skipBy(1_000L)

        assertFalse(controller.isPlaying)
        assertEquals(0L, controller.positionMs)
        assertNull(controller.pausedPositionMs)

        controller.setSpeed(2.0f)
        assertEquals(2.0f, controller.playbackSpeed)
    }
}
