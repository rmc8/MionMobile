package com.rmc8.mionmobile

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.OpmlCodec
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.currentTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

internal class LocalDataController(
    private val application: Application,
    private val repository: LibraryRepository,
    private val podcasts: StateFlow<List<Podcast>>,
    private val scope: CoroutineScope,
    private val onLibraryRestored: () -> Unit,
    private val onLibraryUpdated: () -> Unit,
    private val onMessage: (String) -> Unit,
) {
    private val dbFile: File
        get() = File(application.filesDir, "mionmobile.db")

    suspend fun databaseSizeBytes(): Long = withContext(Dispatchers.IO) {
        dbFile.length()
    }

    suspend fun copyDatabaseTo(output: OutputStream): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            dbFile.inputStream().use { input -> input.copyTo(output) }
            true
        }.getOrDefault(false)
    }

    fun notifySqliteExported(success: Boolean) {
        onMessage(
            application.getString(
                if (success) R.string.msg_sqlite_exported else R.string.msg_sqlite_export_failed,
            ),
        )
    }

    fun notifySqliteRestoreFailed() {
        onMessage(application.getString(R.string.msg_sqlite_restore_failed))
    }

    fun restoreSqliteBackup(bytes: ByteArray) {
        scope.launch {
            val ok = runCatching { repository.restoreDatabase(bytes) }.getOrDefault(false)
            if (ok) {
                onLibraryRestored()
                onMessage(application.getString(R.string.msg_sqlite_restored))
            } else {
                onMessage(application.getString(R.string.msg_sqlite_restore_failed))
            }
        }
    }

    fun exportOpmlText(): String = OpmlCodec.export(podcasts.value)

    fun notifyOpmlExported() {
        onMessage(application.getString(R.string.msg_opml_exported))
    }

    fun importOpmlText(xml: String) {
        scope.launch {
            val urls = OpmlCodec.parseFeedUrls(xml)
            val existing = podcasts.value.mapTo(mutableSetOf()) { it.feedUrl }
            val fresh = urls.filter { it !in existing }
            var added = 0
            for (url in fresh) {
                repository.addPodcast(url).onSuccess { added++ }
            }
            onLibraryUpdated()
            onMessage(application.getString(R.string.msg_opml_imported, added))
        }
    }

    fun notifyOpmlImportFailed() {
        onMessage(application.getString(R.string.msg_opml_import_failed))
    }

    fun importLocalAudio(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            var imported = 0
            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    val title = resolveDisplayName(uri)
                    val durationMs = resolveDurationMs(uri)
                    runCatching {
                        repository.importLocalAudio(
                            podcastTitle = application.getString(R.string.local_audio_podcast),
                            title = title,
                            uri = uri.toString(),
                            durationSeconds = durationMs / 1000L,
                            publishedAt = currentTimeMillis(),
                        )
                    }.onSuccess { imported++ }
                }
            }
            onLibraryUpdated()
            onMessage(application.getString(R.string.msg_local_audio_imported, imported))
        }
    }

    private fun resolveDisplayName(uri: Uri): String =
        runCatching {
            application.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()?.substringBeforeLast('.') ?: uri.lastPathSegment ?: "Audio"

    private fun resolveDurationMs(uri: Uri): Long =
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(application, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrDefault(0L)
}
