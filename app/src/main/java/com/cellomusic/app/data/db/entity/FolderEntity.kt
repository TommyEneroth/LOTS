package com.cellomusic.app.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Library folder.  Two-level depth: a folder's [parentId] is either
 * null (root-level folder) or the id of a root-level folder.  The
 * repository enforces this invariant on insert and move; the schema
 * itself only knows that [parentId] points at another folder row.
 *
 * Naming intentionally case-sensitive — "Bach" and "bach" coexist.
 * The library UI groups folders before scores, sorted by name.
 */
@Entity(
    tableName = "folders",
    indices = [
        Index(value = ["parentId"]),
        Index(value = ["name"])
    ]
)
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Null = top-level folder, else the id of a root-level [FolderEntity]. */
    val parentId: Long? = null,
    val dateCreated: Long = System.currentTimeMillis()
)
