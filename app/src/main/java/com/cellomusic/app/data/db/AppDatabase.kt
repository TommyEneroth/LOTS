package com.cellomusic.app.data.db

import android.content.Context
import androidx.room.*
import com.cellomusic.app.data.db.dao.*
import com.cellomusic.app.data.db.entity.*
import com.cellomusic.app.data.db.migration.MIGRATION_3_4
import com.cellomusic.app.data.db.migration.MIGRATION_4_5
import com.cellomusic.app.data.db.migration.MIGRATION_5_6
import com.cellomusic.app.data.db.migration.MIGRATION_6_7
import com.cellomusic.app.data.db.migration.MIGRATION_7_8
import com.cellomusic.app.data.db.migration.MIGRATION_8_9
import com.cellomusic.app.data.db.migration.migrateJsonJournal

@Database(
    entities = [
        ScoreEntity::class,
        PracticeSessionEntity::class,
        PracticeGoalEntity::class,
        GamificationEntity::class,
        TempoLogEntity::class,
        MeasurePracticeEntity::class,
        HealthLogEntity::class,
        AchievementEntity::class,
        PracticePlanEntity::class,
        IntonationSessionEntity::class,
        BowSessionEntity::class,
        FolderEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scoreDao(): ScoreDao
    abstract fun practiceSessionDao(): PracticeSessionDao
    abstract fun practiceGoalDao(): PracticeGoalDao
    abstract fun gamificationDao(): GamificationDao
    abstract fun tempoLogDao(): TempoLogDao
    abstract fun measurePracticeDao(): MeasurePracticeDao
    abstract fun healthLogDao(): HealthLogDao
    abstract fun achievementDao(): AchievementDao
    abstract fun practicePlanDao(): PracticePlanDao
    abstract fun intonationSessionDao(): IntonationSessionDao
    abstract fun bowSessionDao(): BowSessionDao
    abstract fun folderDao(): FolderDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                Room.databaseBuilder(
                    appContext,
                    AppDatabase::class.java,
                    "cello_music_db"
                )
                .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                .fallbackToDestructiveMigration()
                .addCallback(object : Callback() {
                    override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        super.onOpen(db)
                        // Migrate legacy JSON journal entries on first open after upgrade
                        migrateJsonJournal(db, appContext.filesDir)
                    }
                })
                .build()
                .also { INSTANCE = it }
            }
        }
    }
}
