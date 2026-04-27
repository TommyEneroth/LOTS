package com.cellomusic.app.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persisted index row for a Bow Coach drill session.
 *
 * Mirrors [IntonationSessionEntity] — heavy per-stroke results live as
 * a JSON blob on disk under `filesDir/bow/{sessionId}.json`, and this
 * row carries enough denormalised summary data to render a history
 * list without touching the file.
 */
@Entity(
    tableName = "bow_sessions",
    indices = [
        Index(value = ["sessionId"], unique = true),
        Index(value = ["startedAtMs"]),
        Index(value = ["drillKey"])
    ]
)
data class BowSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** UUID — also the JSON file name on disk. */
    val sessionId: String,
    /** Composite key encoding the drill spec — "string|dynamic|strokeSec|strokeTarget".
     *  Lets the picker show the user's best per-drill without a per-row scan. */
    val drillKey: String,
    /** Friendly drill title — e.g. "G string · mf · 6s × 8". */
    val drillTitle: String,
    val startedAtMs: Long,
    /** Real elapsed analyser seconds. */
    val durationSec: Float,

    // ── Denormalised summary, populated from BowDrillSummary ──
    val strokesTarget: Int,
    val strokesPlayed: Int,
    val avgEvenness: Float,
    val avgToneQuality: Float,
    val avgDynamicAccuracy: Float,
    val excellent: Int,
    val good: Int,
    val fair: Int,
    val needsWork: Int,
    val poor: Int,
    /** 0..100. */
    val score: Int,

    /** Path to the JSON blob with the per-stroke breakdown. */
    val resultsJsonPath: String
)
