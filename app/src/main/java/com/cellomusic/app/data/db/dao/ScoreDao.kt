package com.cellomusic.app.data.db.dao

import androidx.room.*
import com.cellomusic.app.data.db.entity.ScoreEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScoreDao {

    @Query("SELECT * FROM scores ORDER BY lastOpened DESC, dateAdded DESC")
    fun getAllScores(): Flow<List<ScoreEntity>>

    /** Scores in a specific folder.  Pass null for the root level
     *  (scores not assigned to any folder).  Sorted alphabetically by
     *  title (case-insensitive) so a folder reads like a sorted index;
     *  ties broken by date-added so two same-title scores stay stable.
     *  Note: this differs intentionally from [getAllScores] — surfaces
     *  outside the library (Intonation picker etc.) want recency order. */
    @Query("""
        SELECT * FROM scores
         WHERE (:folderId IS NULL AND folderId IS NULL)
            OR folderId = :folderId
         ORDER BY LOWER(title) ASC, dateAdded DESC
    """)
    fun getScoresInFolder(folderId: Long?): Flow<List<ScoreEntity>>

    /** Move a score into a folder, or to root with folderId = null. */
    @Query("UPDATE scores SET folderId = :folderId WHERE id = :id")
    suspend fun moveToFolder(id: Long, folderId: Long?)

    /** Sweep helper for folder deletion: re-home every score under
     *  [from] to [to] in one statement.  Caller is responsible for the
     *  depth invariant. */
    @Query("UPDATE scores SET folderId = :to WHERE folderId = :from")
    suspend fun rehomeScores(from: Long, to: Long?)

    /** Single-row count of scores inside [folderId].  Used by the
     *  library list's folder rows to show "n items" without
     *  subscribing to the full per-folder Flow. */
    @Query("SELECT COUNT(*) FROM scores WHERE folderId = :folderId")
    suspend fun countScoresIn(folderId: Long): Int

    @Query("SELECT * FROM scores WHERE title LIKE '%' || :query || '%' OR composer LIKE '%' || :query || '%' ORDER BY title ASC")
    fun searchScores(query: String): Flow<List<ScoreEntity>>

    @Query("SELECT * FROM scores WHERE isFavorite = 1 ORDER BY title ASC")
    fun getFavorites(): Flow<List<ScoreEntity>>

    @Query("SELECT * FROM scores WHERE id = :id")
    suspend fun getScoreById(id: Long): ScoreEntity?

    @Query("SELECT * FROM scores WHERE scoreId = :scoreId")
    suspend fun getScoreByScoreId(scoreId: String): ScoreEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScore(score: ScoreEntity): Long

    @Update
    suspend fun updateScore(score: ScoreEntity)

    @Query("UPDATE scores SET lastOpened = :timestamp, lastMeasure = :measure WHERE id = :id")
    suspend fun updateLastOpened(id: Long, timestamp: Long, measure: Int)

    @Query("UPDATE scores SET isFavorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: Long, fav: Boolean)

    @Query("UPDATE scores SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String)

    @Query("UPDATE scores SET title = :title, composer = :composer WHERE id = :id")
    suspend fun updateTitleAndComposer(id: Long, title: String, composer: String?)

    @Query("""UPDATE scores SET omrStatus = :status, measureCount = :measureCount,
              noteCount = :noteCount,
              keySignature = :keySignature, timeSignatureTop = :tsTop,
              timeSignatureBottom = :tsBottom WHERE id = :id""")
    suspend fun updateOmrResult(
        id: Long, status: String, measureCount: Int, noteCount: Int,
        keySignature: String, tsTop: Int, tsBottom: Int
    )

    @Delete
    suspend fun deleteScore(score: ScoreEntity)

    @Query("DELETE FROM scores WHERE id = :id")
    suspend fun deleteScoreById(id: Long)

    @Query("SELECT COUNT(*) FROM scores")
    suspend fun getCount(): Int
}
