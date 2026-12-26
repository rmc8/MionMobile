package com.rmc8.mionmobile

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class MionFileLaunchers(
    val exportOpml: () -> Unit,
    val exportSqlite: () -> Unit,
    val exportMionBackup: () -> Unit,
    val restoreMionBackup: () -> Unit,
    val importLocalAudio: () -> Unit,
    val restoreSqlite: () -> Unit,
    val importOpml: () -> Unit,
)

@Composable
internal fun rememberMionFileLaunchers(viewModel: MainViewModel): MionFileLaunchers {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val exportOpmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/x-opml"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(viewModel.exportOpmlText())
                }
            }.onSuccess { viewModel.notifyOpmlExported() }
        }
    }

    val exportSqliteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            viewModel.copyDatabaseTo(out)
                        } ?: false
                    }.getOrDefault(false)
                }
                viewModel.notifySqliteExported(ok)
            }
        }
    }

    val exportMionBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            viewModel.downloadMionBackup { result ->
                result.onSuccess { bytes ->
                    val ok = runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out -> out.write(bytes) } != null
                    }.getOrDefault(false)
                    viewModel.notifyMionBackup(ok)
                }.onFailure {
                    viewModel.notifyMionBackup(false)
                }
            }
        }
    }

    val restoreMionBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.restoreMionBackup(uri)
        }
    }

    val importLocalAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            viewModel.importLocalAudio(uris)
        }
    }

    val restoreSqliteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.onSuccess { bytes ->
                if (bytes != null && bytes.isNotEmpty()) {
                    viewModel.restoreSqliteBackup(bytes)
                } else {
                    viewModel.notifySqliteRestoreFailed()
                }
            }.onFailure {
                viewModel.notifySqliteRestoreFailed()
            }
        }
    }

    val importOpmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                }.orEmpty()
            }.onSuccess { xml ->
                viewModel.importOpmlText(xml)
            }.onFailure {
                viewModel.notifyOpmlImportFailed()
            }
        }
    }

    return MionFileLaunchers(
        exportOpml = { exportOpmlLauncher.launch("mion-subscriptions.opml") },
        exportSqlite = { exportSqliteLauncher.launch("mion-backup.db") },
        exportMionBackup = { exportMionBackupLauncher.launch("mion-backup.sqlite") },
        restoreMionBackup = { restoreMionBackupLauncher.launch(arrayOf("*/*")) },
        importLocalAudio = { importLocalAudioLauncher.launch(arrayOf("audio/*")) },
        restoreSqlite = { restoreSqliteLauncher.launch(arrayOf("*/*")) },
        importOpml = { importOpmlLauncher.launch(arrayOf("*/*")) },
    )
}
