package com.rmc8.mionmobile

import com.rmc8.mionmobile.shared.NetworkOptions
import com.rmc8.mionmobile.shared.openMediaHttpConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection

object EpisodeDownloader {
    suspend fun download(
        downloadsDir: File,
        episodeId: Long,
        audioUrl: String,
        networkOptions: NetworkOptions = NetworkOptions(),
        mionBaseUrl: String = "",
        mionApiKey: String = "",
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): Pair<String, Long> = withContext(Dispatchers.IO) {
        if (!downloadsDir.exists()) downloadsDir.mkdirs()
        val tempFile = File(downloadsDir, "ep_${episodeId}.part")
        val finalFile = File(downloadsDir, "ep_${episodeId}.audio")
        val existingBytes = if (tempFile.exists()) tempFile.length() else 0L
        val connection = openMediaHttpConnection(
            url = audioUrl,
            options = networkOptions,
            mionBaseUrl = mionBaseUrl,
            mionApiKey = mionApiKey,
            method = "GET",
        ).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            if (existingBytes > 0L) {
                setRequestProperty("Range", "bytes=$existingBytes-")
            }
        }
        try {
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND || code !in 200..299) {
                if (code == 416 && tempFile.exists() && tempFile.length() > 0L) {
                    if (finalFile.exists()) finalFile.delete()
                    if (!tempFile.renameTo(finalFile)) {
                        tempFile.copyTo(finalFile, overwrite = true)
                        tempFile.delete()
                    }
                    return@withContext finalFile.absolutePath to finalFile.length()
                }
                throw com.rmc8.mionmobile.shared.MionException(
                    com.rmc8.mionmobile.shared.MionErrorCode.HTTP_ERROR,
                    httpStatus = code,
                )
            }
            val append = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
            val contentLength = connection.contentLengthLong
            val total = if (contentLength > 0L) {
                (if (append) existingBytes else 0L) + contentLength
            } else {
                -1L
            }
            var downloaded = if (append) existingBytes else 0L
            connection.inputStream.use { input ->
                FileOutputStream(tempFile, append).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                    output.flush()
                }
            }
            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            finalFile.absolutePath to finalFile.length()
        } catch (t: Throwable) {
            if (t !is CancellationException) {
                tempFile.delete()
            }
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
