package com.cellomusic.app.data.db.dao

import androidx.room.*
import com.cellomusic.app.data.db.entity.BowSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BowSessionDao {

    @Query("SELECT * FROM bow_sessions ORDER BY startedAtMs DESC")
    fun observeAll(): Flow<List<BowSessionEntity>>

    @Query("SELECT * FROM bow_sessions WHERE drillKey = :drillKey ORDER BY startedAtMs DESC")
    fun observeForDrill(drillKey: String): Flow<List<BowSessionEntity>>

    @Query("SELECT * FROM bow_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun bySessionId(sessionId: String): BowSessionEntity?

    @Query("SELECT * FROM bow_sessions WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): BowSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: BowSessionEntity): Long

    @Delete
    suspend fun delete(session: BowSessionEntity)

    @Query("DELETE FROM bow_sessions WHERE sessionId = :sessionId")
    suspend fun deleteBySessionId(sessionId: String)

    @Query("SELECT COUNT(*) FROM bow_sessions")
    suspend fun count(): Int

    /** Best (highest-score) session per drillKey, for the "personal best"
     *  badge on the drill picker. */
    @Query("""
        SELECT s.* FROM bow_sessions s
        INNER JOIN (
            SELECT drillKey, MAX(score) AS best
            FROM bow_sessions
            GROUP BY drillKey
        ) g ON s.drillKey = g.drillKey AND s.score = g.best
        ORDER BY s.startedAtMs DESC
    """)
    fun observeBestPerDrill(): Flow<List<BowSessionEntity>>
}
