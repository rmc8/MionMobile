package com.rmc8.mionmobile

import android.content.Context
import com.rmc8.mionmobile.shared.DownloadRecord
import com.rmc8.mionmobile.shared.LibraryRepository

internal object DownloadRetention {
    internal fun selectVictims(
        records: List<DownloadRecord>,
        maxCount: Int,
        maxMb: Int,
    ): List<DownloadRecord> {
        if (maxCount <= 0 && maxMb <= 0) return emptyList()
        val maxBytes = if (maxMb > 0) maxMb * 1024L * 1024L else 0L
        val sorted = records.sortedByDescending { it.downloadedAt }
        var keptCount = 0
        var totalBytes = 0L
        val victims = mutableListOf<DownloadRecord>()
        for (record in sorted) {
            val withinCount = maxCount <= 0 || keptCount < maxCount
            val withinSize = maxBytes <= 0L || totalBytes + record.sizeBytes <= maxBytes
            if (withinCount && withinSize) {
                keptCount++
                totalBytes += record.sizeBytes
            } else {
                victims += record
            }
        }
        return victims
    }

    suspend fun apply(
        context: Context,
        repository: LibraryRepository,
        maxCount: Int,
        maxMb: Int,
    ): Int {
        val victims = selectVictims(repository.downloads(), maxCount, maxMb)
        for (record in victims) {
            EpisodeDownloader.deleteFile(record.localPath)
            DownloadNotifier.cancel(context, record.episodeId)
            repository.deleteDownload(record.episodeId)
        }
        return victims.size
    }
}
