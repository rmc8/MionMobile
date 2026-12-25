package com.rmc8.mionmobile

import android.content.Context
import com.rmc8.mionmobile.shared.DownloadRecord
import com.rmc8.mionmobile.shared.LibraryRepository

internal object DownloadRetention {
    suspend fun apply(
        context: Context,
        repository: LibraryRepository,
        maxCount: Int,
        maxMb: Int,
    ): Int {
        if (maxCount <= 0 && maxMb <= 0) return 0
        val maxBytes = if (maxMb > 0) maxMb * 1024L * 1024L else 0L
        val all = repository.downloads().sortedByDescending { it.downloadedAt }
        val kept = mutableListOf<DownloadRecord>()
        var totalBytes = 0L
        var removed = 0
        for (record in all) {
            val withinCount = maxCount <= 0 || kept.size < maxCount
            val withinSize = maxBytes <= 0L || totalBytes + record.sizeBytes <= maxBytes
            if (withinCount && withinSize) {
                kept += record
                totalBytes += record.sizeBytes
            } else {
                EpisodeDownloader.deleteFile(record.localPath)
                DownloadNotifier.cancel(context, record.episodeId)
                repository.deleteDownload(record.episodeId)
                removed++
            }
        }
        return removed
    }
}
