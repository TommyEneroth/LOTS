package com.cellomusic.app.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migration from DB version 5 to 6.
 *
 * Adds the `practice_plans` table that backs user-authored practice
 * plans (see [com.cellomusic.app.data.db.entity.PracticePlanEntity]).
 * The shipped presets stay in-memory; only plans the student creates
 * or edits are stored here.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS practice_plans (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                blocksJson TEXT NOT NULL,
                createdAtMs INTEGER NOT NULL,
                updatedAtMs INTEGER NOT NULL
            )
        """)
    }
}
