package com.cellomusic.app.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.cellomusic.app.data.db.entity.PracticePlanEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PracticePlanDao {

    /** Newest-first so edits appear at the top of the list. */
    @Query("SELECT * FROM practice_plans ORDER BY updatedAtMs DESC")
    fun getAll(): Flow<List<PracticePlanEntity>>

    @Query("SELECT * FROM practice_plans WHERE id = :id")
    suspend fun getById(id: Long): PracticePlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(plan: PracticePlanEntity): Long

    @Update
    suspend fun update(plan: PracticePlanEntity)

    @Delete
    suspend fun delete(plan: PracticePlanEntity)

    @Query("DELETE FROM practice_plans WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM practice_plans")
    suspend fun getCount(): Int
}
