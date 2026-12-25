package com.rmc8.mionmobile

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object AutoBackupScheduler {
    private const val WORK_NAME = "auto-backup-daily"

    fun apply(context: Context, enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS).build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("mion-auto-backup", false)) return Result.success()
        val dbFile = File(applicationContext.filesDir, "mionmobile.db")
        if (!dbFile.exists()) return Result.success()
        val dir = File(applicationContext.filesDir, "auto-backups").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val target = File(dir, "mionmobile-$stamp.db")
        val ok = runCatching {
            val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
            runCatching {
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            }
            db.close()
            dbFile.copyTo(target, overwrite = true)
            true
        }.getOrDefault(false)
        if (!ok) return Result.retry()
        dir.listFiles()
            ?.filter { it.name.endsWith(".db") }
            ?.sortedByDescending { it.name }
            ?.drop(3)
            ?.forEach { it.delete() }
        return Result.success()
    }
}
