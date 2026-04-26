package com.cellomusic.app.data.db.dao

import androidx.room.*
import com.cellomusic.app.data.db.entity.IntonationSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IntonationSessionDao {

    @Query("SELECT * FROM intonation_sessions ORDER BY startedAtMs DESC")
    fun observeAll(): Flow<List<IntonationSessionEntity>>

    @Query("SELECT * FROM intonation_sessions WHERE scoreId = :scoreId ORDER BY startedAtMs DESC")
    fun observeForScore(scoreId: String): Flow<List<IntonationSessionEntity>>

    @Query("SELECT * FROM intonation_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun bySessionId(sessionId: String): IntonationSessionEntity?

    @Query("SELECT * FROM intonation_sessions WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): IntonationSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: IntonationSessionEntity): Long

    @Delete
    suspend fun delete(session: IntonationSessionEntity)

    @Query("DELETE FROM intonation_sessions WHERE sessionId = :sessionId")
    suspend fun deleteBySessionId(sessionId: String)

    @Query("SELECT COUNT(*) FROM intonation_sessions")
    suspend fun count(): Int

    /** Best (highest-score) session per score, for the "personal best"
     *  badge on the picker screen. */
    @Query("""
        SELECT s.* FROM intonation_sessions s
        INNER JOIN (
            SELECT scoreId, MAX(score) AS best
            FROM intonation_sessions
            GROUP BY scoreId
        ) g ON s.scoreId = g.scoreId AND s.score = g.best
        ORDER BY s.startedAtMs DESC
    """)
    fun observeBestPerScore(): Flow<List<IntonationSessionEntity>>
}
