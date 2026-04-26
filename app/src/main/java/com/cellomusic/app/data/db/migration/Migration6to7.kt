package com.cellomusic.app.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migration from DB version 6 to 7.
 *
 * Adds the `intonation_sessions` table that backs the Intonation Review
 * coach (see [com.cellomusic.app.data.db.entity.IntonationSessionEntity]).
 * Per-note breakdowns live as JSON on disk; this table is the index and
 * the denormalised summary used by the history list.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS intonation_sessions (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                sessionId TEXT NOT NULL,
                scoreId TEXT NOT NULL,
                scoreTitle TEXT NOT NULL,
                composer TEXT,
                startedAtMs INTEGER NOT NULL,
                durationSec REAL NOT NULL,
                metronomeBpm INTEGER NOT NULL,
                tempoSource TEXT NOT NULL,
                notesScored INTEGER NOT NULL,
                notesInTune INTEGER NOT NULL,
                notesSlightlyOff INTEGER NOT NULL,
                notesOff INTEGER NOT NULL,
                notesVeryOff INTEGER NOT NULL,
                notesMissed INTEGER NOT NULL,
                meanAbsCents REAL NOT NULL,
                meanSignedCents REAL NOT NULL,
                score INTEGER NOT NULL,
                resultsJsonPath TEXT NOT NULL
            )
        """)
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_intonation_sessions_sessionId ON intonation_sessions(sessionId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_intonation_sessions_scoreId ON intonation_sessions(scoreId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_intonation_sessions_startedAtMs ON intonation_sessions(startedAtMs)")
    }
}
