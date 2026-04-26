package com.cellomusic.app.data.repository

import android.content.Context
import com.cellomusic.app.audio.intonation.IntonationSession
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.db.dao.IntonationSessionDao
import com.cellomusic.app.data.db.entity.IntonationSessionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Persistence layer for [IntonationSession]s.
 *
 * Mirrors [ScoreRepository]'s split-storage trick: the heavy
 * per-note JSON lives on disk under `filesDir/intonation/{sessionId}.json`,
 * and a denormalised summary row in Room makes the history list O(1).
 *
 * One repo per process — [IntonationSessionRepository.get] is the
 * canonical accessor.  Callers should never construct directly because
 * we want the cached single instance to share its in-memory `Json`
 * configuration and per-process file locks.
 */
class IntonationSessionRepository private constructor(
    private val appContext: Context,
    private val dao: IntonationSessionDao
) {

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
        // Per-note results carry Float.NaN for centsOffsetMean/Median/
        // AbsMean when a note never collected ≥ 2 confident samples (every
        // unplayed note past the playhead, plus skipped or muted notes
        // mid-piece).  Without this flag the encoder throws
        // JsonEncodingException on the first NaN and the save coroutine
        // crashes the app — particularly visible on early Stops, since
        // pressing Stop before the bow even moves makes 100 % of notes
        // NaN.  Reading these values back is symmetric.
        allowSpecialFloatingPointValues = true
    }

    private val sessionsDir: File by lazy {
        File(appContext.filesDir, "intonation").apply { mkdirs() }
    }

    val all: Flow<List<IntonationSessionEntity>> = dao.observeAll()

    fun forScore(scoreId: String): Flow<List<IntonationSessionEntity>> =
        dao.observeForScore(scoreId)

    val bestPerScore: Flow<List<IntonationSessionEntity>> = dao.observeBestPerScore()

    /** Persist a finished session.  Writes the JSON blob first; only on
     *  successful write do we insert the index row.  This way a partial
     *  failure never leaves an orphan row pointing at a missing file. */
    suspend fun save(session: IntonationSession): Long = withContext(Dispatchers.IO) {
        val file = File(sessionsDir, "${session.sessionId}.json")
        file.writeText(json.encodeToString(IntonationSession.serializer(), session))
        val entity = IntonationSessionEntity(
            sessionId        = session.sessionId,
            scoreId          = session.scoreId,
            scoreTitle       = session.scoreTitle,
            composer         = session.composer,
            startedAtMs      = session.startedAtMs,
            durationSec      = session.durationSec,
            metronomeBpm     = session.metronomeBpm,
            tempoSource      = session.tempoSource,
            notesScored      = session.summary.notesScored,
            notesInTune      = session.summary.notesInTune,
            notesSlightlyOff = session.summary.notesSlightlyOff,
            notesOff         = session.summary.notesOff,
            notesVeryOff     = session.summary.notesVeryOff,
            notesMissed      = session.summary.notesMissed,
            meanAbsCents     = session.summary.meanAbsCents,
            meanSignedCents  = session.summary.meanSignedCents,
            score            = session.summary.score,
            resultsJsonPath  = file.absolutePath
        )
        dao.insert(entity)
    }

    /** Hydrate a session from disk.  Returns `null` if the JSON file is
     *  missing — usually means a sync between this repo and the disk
     *  drifted, e.g. user cleared app data manually. */
    suspend fun load(sessionId: String): IntonationSession? = withContext(Dispatchers.IO) {
        val entity = dao.bySessionId(sessionId) ?: return@withContext null
        val file = File(entity.resultsJsonPath)
        if (!file.exists()) return@withContext null
        runCatching {
            json.decodeFromString(IntonationSession.serializer(), file.readText())
        }.getOrNull()
    }

    suspend fun delete(sessionId: String) = withContext(Dispatchers.IO) {
        val entity = dao.bySessionId(sessionId) ?: return@withContext
        runCatching { File(entity.resultsJsonPath).delete() }
        dao.deleteBySessionId(sessionId)
    }

    companion object {
        @Volatile private var INSTANCE: IntonationSessionRepository? = null
        fun get(context: Context): IntonationSessionRepository {
            return INSTANCE ?: synchronized(this) {
                val app = context.applicationContext
                val db = AppDatabase.getInstance(app)
                IntonationSessionRepository(app, db.intonationSessionDao())
                    .also { INSTANCE = it }
            }
        }
    }
}
