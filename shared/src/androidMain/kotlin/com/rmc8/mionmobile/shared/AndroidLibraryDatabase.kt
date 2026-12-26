package com.rmc8.mionmobile.shared

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal class AndroidLibraryDatabase(private val dbPath: String) {
    private val lock = Any()

    @Volatile
    private var instance: SQLiteDatabase? = null

    val db: SQLiteDatabase
        get() = instance ?: synchronized(lock) {
            instance ?: openOrRecover().also { instance = it }
        }

    private fun openDatabase(): SQLiteDatabase =
        SQLiteDatabase.openOrCreateDatabase(dbPath, null).also { ensureLibrarySchema(it) }

    private fun openOrRecover(): SQLiteDatabase = try {
        openDatabase()
    } catch (error: SQLiteException) {
        if (!isCorruption(error)) throw error
        quarantineCorruptDatabase()
        openDatabase()
    }

    private fun isCorruption(error: SQLiteException): Boolean {
        if (error is SQLiteDatabaseCorruptException) return true
        val message = error.message.orEmpty().lowercase()
        return "not a database" in message || "malformed" in message || "corrupt" in message
    }

    private fun quarantineCorruptDatabase() {
        runCatching { instance?.close() }
        instance = null
        deleteDbFiles("$dbPath.corrupt")
        for (suffix in DB_SUFFIXES) {
            val source = File("$dbPath$suffix")
            if (source.exists() && !source.renameTo(File("$dbPath.corrupt$suffix"))) {
                runCatching { source.delete() }
            }
        }
    }

    suspend fun restore(bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val liveFile = File(dbPath)
        val candidatePath = "$dbPath.restore.tmp"
        val backupPath = "$dbPath.restore.bak"
        val candidateFile = File(candidatePath)
        val backupFile = File(backupPath)
        deleteDbFiles(candidatePath)
        deleteDbFiles(backupPath)
        try {
            runCatching {
                candidateFile.writeBytes(bytes)
                val valid = runCatching {
                    SQLiteDatabase.openDatabase(
                        candidatePath,
                        null,
                        SQLiteDatabase.OPEN_READWRITE,
                    ).use { test -> ensureLibrarySchema(test) }
                }.isSuccess
                if (!valid) return@runCatching false

                synchronized(lock) {
                    runCatching { instance?.close() }
                    instance = null
                    deleteDbFiles(dbPath, includeMain = false)
                    val oldMoved = !liveFile.exists() || liveFile.renameTo(backupFile)
                    if (!oldMoved) {
                        instance = openOrRecover()
                        return@synchronized false
                    }
                    if (!candidateFile.renameTo(liveFile)) {
                        if (backupFile.exists()) backupFile.renameTo(liveFile)
                        instance = openOrRecover()
                        return@synchronized false
                    }
                    val restored = runCatching { openDatabase() }.getOrNull()
                    if (restored == null) {
                        liveFile.delete()
                        if (backupFile.exists()) backupFile.renameTo(liveFile)
                        instance = openOrRecover()
                        return@synchronized false
                    }
                    instance = restored
                    deleteDbFiles(backupPath)
                    true
                }
            }.getOrElse {
                synchronized(lock) {
                    if (instance == null) {
                        if (backupFile.exists() && !liveFile.exists()) backupFile.renameTo(liveFile)
                        instance = runCatching { openOrRecover() }.getOrNull()
                    }
                }
                false
            }
        } finally {
            deleteDbFiles(candidatePath)
        }
    }

    private fun deleteDbFiles(path: String, includeMain: Boolean = true) {
        if (includeMain) runCatching { File(path).delete() }
        for (suffix in DB_SUFFIXES) {
            if (suffix.isNotEmpty()) runCatching { File("$path$suffix").delete() }
        }
    }

    private companion object {
        val DB_SUFFIXES = listOf("", "-wal", "-shm")
    }
}
