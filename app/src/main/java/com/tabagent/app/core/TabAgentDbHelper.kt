package com.tabagent.app.core

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/**
 * Raw SQLiteOpenHelper with FTS4 + 5.0 MB hard storage watchdog.
 * Auto-evicts oldest 25% of logs and runs incremental_vacuum at 4.5 MB.
 */
class TabAgentDbHelper(private val context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        const val DB_NAME = "tabagent.db"
        const val DB_VERSION = 2
        private const val WATCHDOG_THRESHOLD_BYTES = 4_500_000L // 4.5 MB
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
        db.execSQL("PRAGMA auto_vacuum = INCREMENTAL;")
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS command_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                tier TEXT NOT NULL,
                utterance TEXT NOT NULL,
                result TEXT NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE VIRTUAL TABLE IF NOT EXISTS command_fts USING fts4(
                utterance, result, content='command_logs'
            );
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("DROP TABLE IF EXISTS command_fts;")
            db.execSQL("DROP TABLE IF EXISTS command_logs;")
            onCreate(db)
        }
    }

    fun logAction(tier: String, utterance: String, result: String) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("ts", System.currentTimeMillis())
            put("tier", tier)
            put("utterance", utterance)
            put("result", result)
        }
        val rowId = db.insert("command_logs", null, cv)
        if (rowId > 0) {
            db.execSQL(
                "INSERT INTO command_fts(docid, utterance, result) VALUES (?, ?, ?)",
                arrayOf(rowId, utterance, result)
            )
        }
        enforceStorageWatchdog(db)
    }

    fun getDbSizeBytes(): Long {
        val dbFile: File = context.getDatabasePath(DB_NAME)
        return if (dbFile.exists()) dbFile.length() else 0L
    }

    private fun enforceStorageWatchdog(db: SQLiteDatabase) {
        if (getDbSizeBytes() < WATCHDOG_THRESHOLD_BYTES) return
        db.beginTransaction()
        try {
            db.execSQL(
                """
                DELETE FROM command_logs WHERE id IN (
                    SELECT id FROM command_logs ORDER BY ts ASC
                    LIMIT (SELECT MAX(1, COUNT(*) / 4) FROM command_logs)
                );
                """.trimIndent()
            )
            db.execSQL("INSERT INTO command_fts(command_fts) VALUES('rebuild');")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        db.execSQL("PRAGMA incremental_vacuum;")
    }
}
