package com.cellomusic.app.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * User-authored practice plan.  The shipped presets
 * (see [com.cellomusic.app.domain.plan.PresetPlans]) stay as in-memory
 * objects — only plans the student creates or edits are persisted.
 *
 * Blocks are stored as a single JSON array in [blocksJson] rather than in
 * a child table:
 *   · Plans are small (typically < 20 blocks) — no scan-across-rows benefit.
 *   · We never query inside the blocks — the runner always loads the whole
 *     plan at once.
 *   · One less table, one less migration to worry about when the
 *     [com.cellomusic.app.domain.plan.PracticeBlock] schema evolves.
 *
 * The JSON is kotlinx.serialization of `List<PracticeBlock>` — see
 * [com.cellomusic.app.data.repository.PracticePlanRepository].
 */
@Entity(tableName = "practice_plans")
data class PracticePlanEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val description: String,
    val blocksJson: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)
