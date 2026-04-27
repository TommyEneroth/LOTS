package com.cellomusic.app.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migration from DB version 8 to 9.
 *
 * Adds the `folders` table that backs the library's two-level folder
 * organisation, plus a nullable `folderId` column on `scores`.  Existing
 * scores keep `folderId = NULL` (root level), so nothing visibly moves
 * after upgrade — the user starts seeing folders only after they create
 * one.
 *
 * The two-level depth limit is enforced by [com.cellomusic.app.data.repository.FolderRepository],
 * not the schema — SQLite is happy to nest folders arbitrarily deep,
 * but the repo refuses inserts/moves that would land below depth 1.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS folders (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL,
                parentId INTEGER,
                dateCreated INTEGER NOT NULL
            )
        """)
        db.execSQL("CREATE INDEX IF NOT EXISTS index_folders_parentId ON folders(parentId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_folders_name ON folders(name)")

        // Add folderId to scores.  Default NULL — every existing score
        // sits at the root level until the user moves it.
        db.execSQL("ALTER TABLE scores ADD COLUMN folderId INTEGER")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_scores_folderId ON scores(folderId)")
    }
}
