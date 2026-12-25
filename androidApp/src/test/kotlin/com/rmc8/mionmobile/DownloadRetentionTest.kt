package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.DownloadRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRetentionTest {
    private val mb = 1024L * 1024L

    private fun record(id: Long, sizeMb: Long, downloadedAt: Long) = DownloadRecord(
        episodeId = id,
        localPath = "/tmp/ep-$id.mp3",
        sizeBytes = sizeMb * mb,
        downloadedAt = downloadedAt,
    )

    @Test
    fun selectVictims_noLimits_returnsEmpty() {
        val records = listOf(record(1, 50, 100), record(2, 50, 200))
        assertTrue(DownloadRetention.selectVictims(records, maxCount = 0, maxMb = 0).isEmpty())
    }

    @Test
    fun selectVictims_maxCount_keepsNewest() {
        val records = listOf(
            record(1, 10, 100),
            record(2, 10, 300),
            record(3, 10, 200),
        )
        val victims = DownloadRetention.selectVictims(records, maxCount = 2, maxMb = 0)
        assertEquals(listOf(1L), victims.map { it.episodeId })
    }

    @Test
    fun selectVictims_maxMb_removesOlderWhenBudgetExceeded() {
        val records = listOf(
            record(1, 30, 100),
            record(2, 40, 300),
            record(3, 35, 200),
        )
        val victims = DownloadRetention.selectVictims(records, maxCount = 0, maxMb = 70)
        assertEquals(listOf(3L), victims.map { it.episodeId })
    }

    @Test
    fun selectVictims_bothLimits_enforcesCountAndSizeTogether() {
        val records = listOf(
            record(1, 20, 400),
            record(2, 20, 300),
            record(3, 20, 200),
            record(4, 20, 100),
        )
        val victims = DownloadRetention.selectVictims(records, maxCount = 3, maxMb = 45)
        assertEquals(listOf(3L, 4L), victims.map { it.episodeId })
    }
}
