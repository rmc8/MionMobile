package com.rmc8.mionmobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackLogicTest {
    @Test
    fun requestedSeekAlwaysWins() {
        assertEquals(
            12_345L,
            resolveStartPositionMs(
                requestedSeekMs = 12_345L,
                savedPosMs = 5_000L,
                introSkipMs = 30_000L,
                episodeDurationMs = 600_000L,
            ),
        )
    }

    @Test
    fun introSkipAppliesOnlyForUnstartedEpisode() {
        assertEquals(
            30_000L,
            resolveStartPositionMs(
                requestedSeekMs = null,
                savedPosMs = 0L,
                introSkipMs = 30_000L,
                episodeDurationMs = 600_000L,
            ),
        )
        assertEquals(
            5_000L,
            resolveStartPositionMs(
                requestedSeekMs = null,
                savedPosMs = 5_000L,
                introSkipMs = 30_000L,
                episodeDurationMs = 600_000L,
            ),
        )
        assertEquals(
            0L,
            resolveStartPositionMs(
                requestedSeekMs = null,
                savedPosMs = 0L,
                introSkipMs = 30_000L,
                episodeDurationMs = 30_000L,
            ),
        )
    }

    @Test
    fun outroSkipTriggersOnlyInsideOutroWindow() {
        assertNull(outroSkipTargetMs(positionMs = 100_000L, durationMs = 600_000L, outroMs = 30_000L, alreadySkipped = false))
        assertEquals(600_000L, outroSkipTargetMs(positionMs = 570_000L, durationMs = 600_000L, outroMs = 30_000L, alreadySkipped = false))
        assertEquals(600_000L, outroSkipTargetMs(positionMs = 599_999L, durationMs = 600_000L, outroMs = 30_000L, alreadySkipped = false))
        assertNull(outroSkipTargetMs(positionMs = 600_000L, durationMs = 600_000L, outroMs = 30_000L, alreadySkipped = false))
        assertNull(outroSkipTargetMs(positionMs = 590_000L, durationMs = 600_000L, outroMs = 30_000L, alreadySkipped = true))
        assertNull(outroSkipTargetMs(positionMs = 590_000L, durationMs = 600_000L, outroMs = 0L, alreadySkipped = false))
        assertNull(outroSkipTargetMs(positionMs = 590_000L, durationMs = 30_000L, outroMs = 30_000L, alreadySkipped = false))
    }

    @Test
    fun trackerSavesEveryFifthPlayingTickAndRecordsEveryTenListenedSeconds() {
        val tracker = PlaybackProgressTracker()
        val saves = mutableListOf<Int>()
        val recorded = mutableListOf<Long>()

        for (tick in 1..12) {
            val outcome = tracker.onTick(isPlaying = true)
            if (outcome.saveProgress) saves += tick
            outcome.listenedSecondsToRecord?.let { recorded += it }
        }

        assertEquals(listOf(5, 10), saves)
        assertEquals(listOf(10L), recorded)
    }

    @Test
    fun trackerDoesNotCountPausedTicksAsListeningButStillTracksTickInterval() {
        val tracker = PlaybackProgressTracker()
        var saveCount = 0
        var listenedTotal = 0L

        // 4 paused ticks, then playing ticks: first playing tick is tick 5 -> save, but no listening yet.
        repeat(4) {
            val outcome = tracker.onTick(isPlaying = false)
            if (outcome.saveProgress) saveCount++
            outcome.listenedSecondsToRecord?.let { listenedTotal += it }
        }
        val fifth = tracker.onTick(isPlaying = true)
        assertTrue(fifth.saveProgress)
        assertNull(fifth.listenedSecondsToRecord)
        assertEquals(0L, listenedTotal)

        var recorded = 0L
        repeat(9) {
            val outcome = tracker.onTick(isPlaying = true)
            if (outcome.saveProgress) saveCount++
            outcome.listenedSecondsToRecord?.let { recorded += it }
        }
        assertEquals(10L, recorded)
        assertFalse(saveCount == 0)
    }
}
