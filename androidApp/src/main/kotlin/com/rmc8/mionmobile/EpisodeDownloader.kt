package com.rmc8.mionmobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object EpisodeDownloader {
    suspend fun download(
        downloadsDir: File,
        episodeId: Long,
        audioUrl: String,
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        if (!downloadsDir.exists()) downloadsDir.mkdirs()
        val tempFile = File(downloadsDir, "ep_${episodeId}.part")
        val finalFile = File(downloadsDir, "ep_${episodeId}.audio")
        val connection = (URL(audioUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MionMobile/0.1.0")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw com.rmc8.mionmobile.shared.MionException(
                    com.rmc8.mionmobile.shared.MionErrorCode.HTTP_ERROR,
                    httpStatus = code,
                )
            }
            connection.inputStream.buffered(32 * 1024).use { input ->
                FileOutputStream(tempFile).buffered(32 * 1024).use { output ->
                    input.copyTo(output)
                }
            }
            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            finalFile.absolutePath to finalFile.length()
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        } finally {
            connection.disconnect()
        }
    }

    fun deleteFile(localPath: String) {
        runCatching { File(localPath).delete() }
    }

    fun clearDir(downloadsDir: File) {
        runCatching { downloadsDir.listFiles()?.forEach { it.delete() } }
    }
}
