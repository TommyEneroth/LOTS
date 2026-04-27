package com.cellomusic.app.data.db.dao

import androidx.room.*
import com.cellomusic.app.data.db.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {

    /** Folders directly under [parentId]. Pass null for root-level folders.
     *  Sorted by lower-cased name so "Bach" and "bach" interleave naturally. */
    @Query("""
        SELECT * FROM folders
         WHERE (:parentId IS NULL AND parentId IS NULL)
            OR parentId = :parentId
         ORDER BY LOWER(name) ASC
    """)
    fun foldersIn(parentId: Long?): Flow<List<FolderEntity>>

    /** Subset of [foldersIn] surfaced as a one-shot suspend.  Used by
     *  the move-score dialog so we can build the picker on demand. */
    @Query("""
        SELECT * FROM folders
         WHERE (:parentId IS NULL AND parentId IS NULL)
            OR parentId = :parentId
         ORDER BY LOWER(name) ASC
    """)
    suspend fun foldersInOnce(parentId: Long?): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): FolderEntity?

    @Query("SELECT * FROM folders ORDER BY LOWER(name) ASC")
    suspend fun all(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(folder: FolderEntity): Long

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Cascade helper for [com.cellomusic.app.data.repository.FolderRepository.delete]:
     *  remove every subfolder of [parentId] in one statement. */
    @Query("DELETE FROM folders WHERE parentId = :parentId")
    suspend fun deleteSubfoldersOf(parentId: Long)

    @Query("SELECT COUNT(*) FROM folders WHERE parentId = :parentId")
    suspend fun countSubfolders(parentId: Long): Int
}
