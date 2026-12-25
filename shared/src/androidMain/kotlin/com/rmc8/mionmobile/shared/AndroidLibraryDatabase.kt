package com.rmc8.mionmobile.shared

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AndroidLibraryDatabase(path: String) {
    private val dbPath = path
    var db: SQLiteDatabase = SQLiteDatabase.openOrCreateDatabase(path, null)
        private set

    init {
        ensureLibrarySchema(db)
    }

    private fun openDatabase(): SQLiteDatabase =
        SQLiteDatabase.openOrCreateDatabase(dbPath, null).also { ensureLibrarySchema(it) }

    suspend fun restore(bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            db.close()
            java.io.File("$dbPath-wal").delete()
            java.io.File("$dbPath-shm").delete()
            java.io.File(dbPath).writeBytes(bytes)
            db = openDatabase()
            true
        }.getOrElse {
            runCatching { db = openDatabase() }
            false
        }
    }
}
