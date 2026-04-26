package com.cellomusic.app.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persisted index row for an Intonation Review session.
 *
 * The full per-note results live as a JSON blob on disk (under
 * `filesDir/intonation/{sessionId}.json`) — same trick used for
 * [com.cellomusic.app.data.db.entity.ScoreEntity], where keeping the
 * heavy payload out of SQLite means the history list stays snappy even
 * when sessions contain thousands of notes.
 *
 * Everything in this row is also denormalised summary data, so the
 * history adapter can render a list item without touching the JSON file.
 */
@Entity(
    tableName = "intonation_sessions",
    indices = [
        Index(value = ["sessionId"], unique = true),
        Index(value = ["scoreId"]),
        Index(value = ["startedAtMs"])
    ]
)
data class IntonationSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** UUID — also the JSON file name on disk. */
    val sessionId: String,
    /** Source score id (matches [com.cellomusic.app.domain.model.Score.id]
     *  and [ScoreEntity.scoreId]). */
    val scoreId: String,
    val scoreTitle: String,
    val composer: String?,
    val startedAtMs: Long,
    /** Real elapsed seconds (analyzer wall-clock, not score length). */
    val durationSec: Float,
    val metronomeBpm: Int,
    /** "score" or "user" — see [com.cellomusic.app.audio.intonation.IntonationSession]. */
    val tempoSource: String,

    // ── Denormalised summary, populated from IntonationSummary ──
    val notesScored: Int,
    val notesInTune: Int,
    val notesSlightlyOff: Int,
    val notesOff: Int,
    val notesVeryOff: Int,
    val notesMissed: Int,
    val meanAbsCents: Float,
    val meanSignedCents: Float,
    /** 0..100 — see [com.cellomusic.app.audio.intonation.IntonationScoring]. */
    val score: Int,

    /** Path to the JSON blob with the per-note breakdown. */
    val resultsJsonPath: String
)
