package com.rmc8.mionmobile

import android.content.Context
import android.net.Uri
import com.rmc8.mionmobile.shared.AndroidMionClient
import com.rmc8.mionmobile.shared.MionErrorCode
import com.rmc8.mionmobile.shared.MionException
import com.rmc8.mionmobile.shared.MionServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

internal class MionBackupTransfer(
    private val context: Context,
    private val client: AndroidMionClient,
) {
    suspend fun download(config: MionServerConfig): Result<ByteArray> =
        client.downloadBackup(config)

    suspend fun restore(config: MionServerConfig, backupBytes: ByteArray): Result<Unit> =
        client.restoreBackup(config, backupBytes)

    suspend fun restore(config: MionServerConfig, uri: Uri): Result<Unit> {
        val contentLength = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
        }
        if (contentLength > MAX_BACKUP_UPLOAD_BYTES) {
            return Result.failure(MionException(MionErrorCode.PARSE_ERROR))
        }
        return client.restoreBackup(config, contentLength) {
            context.contentResolver.openInputStream(uri)
                ?: throw FileNotFoundException("Unable to open backup file")
        }
    }

    private companion object {
        const val MAX_BACKUP_UPLOAD_BYTES = 512L * 1024L * 1024L
    }
}
