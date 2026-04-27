package com.cellomusic.app.data.repository

import android.content.Context
import com.cellomusic.app.audio.bow.BowSession
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.db.dao.BowSessionDao
import com.cellomusic.app.data.db.entity.BowSessionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Persistence layer for Bow Coach drill sessions.
 *
 * Mirrors [IntonationSessionRepository]'s split-storage trick: the heavy
 * per-stroke JSON lives on disk under `filesDir/bow/{sessionId}.json`,
 * and a denormalised summary row in Room makes the history list O(1).
 *
 * One repo per process — [BowSessionRepository.get] is the canonical
 * accessor.  Direct construction is private so the cached single
 * instance can share its `Json` config and per-process file locks.
 */
class BowSessionRepository private constructor(
    private val appContext: Context,
    private val dao: BowSessionDao
) {

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
        // Same defensive flag as IntonationSessionRepository — guards
        // against any future Float.NaN sneaking into a stroke result
        // and crashing the JSON encoder.
        allowSpecialFloatingPointValues = true
    }

    private val sessionsDir: File by lazy {
        File(appContext.filesDir, "bow").apply { mkdirs() }
    }

    val all: Flow<List<BowSessionEntity>> = dao.observeAll()

    fun forDrill(drillKey: String): Flow<List<BowSessionEntity>> =
        dao.observeForDrill(drillKey)

    val bestPerDrill: Flow<List<BowSessionEntity>> = dao.observeBestPerDrill()

    /** Persist a finished session.  Writes the JSON blob first; only on
     *  successful write do we insert the index row.  This way a partial
     *  failure never leaves an orphan row pointing at a missing file. */
    suspend fun save(session: BowSession): Long = withContext(Dispatchers.IO) {
        val file = File(sessionsDir, "${session.sessionId}.json")
        file.writeText(json.encodeToString(BowSession.serializer(), session))
        val drill = session.drill
        val entity = BowSessionEntity(
            sessionId          = session.sessionId,
            drillKey           = drillKeyOf(drill.string.label, drill.dynamic.mark, drill.strokeSec, drill.strokeTarget),
            drillTitle         = drill.title,
            startedAtMs        = session.startedAtMs,
            durationSec        = session.durationSec,
            strokesTarget      = session.summary.strokesTarget,
            strokesPlayed      = session.summary.strokesPlayed,
            avgEvenness        = session.summary.avgEvenness,
            avgToneQuality     = session.summary.avgToneQuality,
            avgDynamicAccuracy = session.summary.avgDynamicAccuracy,
            excellent          = session.summary.excellent,
            good               = session.summary.good,
            fair               = session.summary.fair,
            needsWork          = session.summary.needsWork,
            poor               = session.summary.poor,
            score              = session.summary.score,
            resultsJsonPath    = file.absolutePath
        )
        dao.insert(entity)
    }

    /** Hydrate a session from disk.  Returns `null` if the JSON file is
     *  missing — usually means a sync between this repo and the disk
     *  drifted, e.g. user cleared app data manually. */
    suspend fun load(sessionId: String): BowSession? = withContext(Dispatchers.IO) {
        val entity = dao.bySessionId(sessionId) ?: return@withContext null
        val file = File(entity.resultsJsonPath)
        if (!file.exists()) return@withContext null
        runCatching {
            json.decodeFromString(BowSession.serializer(), file.readText())
        }.getOrNull()
    }

    suspend fun delete(sessionId: String) = withContext(Dispatchers.IO) {
        val entity = dao.bySessionId(sessionId) ?: return@withContext
        runCatching { File(entity.resultsJsonPath).delete() }
        dao.deleteBySessionId(sessionId)
    }

    companion object {
        @Volatile private var INSTANCE: BowSessionRepository? = null
        fun get(context: Context): BowSessionRepository {
            return INSTANCE ?: synchronized(this) {
                val app = context.applicationContext
                val db = AppDatabase.getInstance(app)
                BowSessionRepository(app, db.bowSessionDao())
                    .also { INSTANCE = it }
            }
        }

        /** Stable composite key encoding the drill spec.  Used by
         *  [observeBestPerDrill] and [observeForDrill] so two sessions
         *  on the same drill collapse onto one history bucket. */
        fun drillKeyOf(stringLabel: String, dynamicMark: String,
                       strokeSec: Float, strokeTarget: Int): String =
            "$stringLabel|$dynamicMark|${strokeSec.toInt()}|$strokeTarget"
    }
}
