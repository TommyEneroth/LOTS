package com.cellomusic.app.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migration from DB version 7 to 8.
 *
 * Adds the `bow_sessions` table that backs the Bow Coach drill mode
 * (see [com.cellomusic.app.data.db.entity.BowSessionEntity]).  Per-stroke
 * breakdowns live as JSON on disk; this table is the index and the
 * denormalised summary used by the history list.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS bow_sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                sessionId TEXT NOT NULL,
                drillKey TEXT NOT NULL,
                drillTitle TEXT NOT NULL,
                startedAtMs INTEGER NOT NULL,
                durationSec REAL NOT NULL,
                strokesTarget INTEGER NOT NULL,
                strokesPlayed INTEGER NOT NULL,
                avgEvenness REAL NOT NULL,
                avgToneQuality REAL NOT NULL,
                avgDynamicAccuracy REAL NOT NULL,
                excellent INTEGER NOT NULL,
                good INTEGER NOT NULL,
                fair INTEGER NOT NULL,
                needsWork INTEGER NOT NULL,
                poor INTEGER NOT NULL,
                score INTEGER NOT NULL,
                resultsJsonPath TEXT NOT NULL
            )
        """)
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_bow_sessions_sessionId ON bow_sessions(sessionId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_bow_sessions_startedAtMs ON bow_sessions(startedAtMs)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_bow_sessions_drillKey ON bow_sessions(drillKey)")
    }
}
