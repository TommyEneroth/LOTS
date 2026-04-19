package com.cellomusic.app.data.repository

import com.cellomusic.app.data.db.dao.PracticePlanDao
import com.cellomusic.app.data.db.entity.PracticePlanEntity
import com.cellomusic.app.domain.plan.PracticeBlock
import com.cellomusic.app.domain.plan.PracticePlan
import com.cellomusic.app.domain.plan.PresetPlans
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Bridges the domain [PracticePlan] model with the persisted
 * [PracticePlanEntity] Room rows that back user-authored plans.
 *
 * Responsibilities:
 *  · Convert Entity ↔ PracticePlan (blocks live as JSON inside one TEXT
 *    column — see the entity doc for why).
 *  · Expose a unified `findById(id)` that looks up *either* a shipped
 *    preset (string ids like "preset_warmup_5") *or* a user plan
 *    (string ids like "user_42", shorthand for the autoincremented Long).
 *    Keeping one id namespace means callers (the runner, the hub
 *    "Resume" row, launcher shortcuts) don't need to know which pool a
 *    plan came from.
 *  · Insert/update/delete user plans without touching presets.
 *
 * Presets are never persisted — they live in [PresetPlans.ALL] so
 * shipping an updated default list is just a code change, not a
 * migration.  If a preset id shows up in a shortcut or journal entry,
 * it still resolves.
 */
class PracticePlanRepository(private val dao: PracticePlanDao) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Opaque prefix so we can tell user plan ids apart from preset ids. */
    private val USER_ID_PREFIX = "user_"

    /**
     * Flow of user-authored plans only, newest-edit first.  UI merges
     * this with [PresetPlans.ALL] so presets stay at the top of the
     * list and user plans appear below.
     */
    fun getUserPlans(): Flow<List<PracticePlan>> =
        dao.getAll().map { list -> list.map { it.toDomain() } }

    /**
     * Resolve a plan by its domain-level id.  Handles both id spaces:
     *   · `"preset_…"` → looks up [PresetPlans.ALL] in memory.
     *   · `"user_<n>"` → parses `<n>` as Long and hits the DB.
     * Returns null if no match in either space.
     */
    suspend fun findById(planId: String): PracticePlan? {
        PresetPlans.byId(planId)?.let { return it }
        val userId = planId.removePrefix(USER_ID_PREFIX).toLongOrNull() ?: return null
        return dao.getById(userId)?.toDomain()
    }

    /** Insert a brand-new user plan.  Returns its domain id (`"user_<n>"`). */
    suspend fun insert(name: String, description: String, blocks: List<PracticeBlock>): String {
        val now = System.currentTimeMillis()
        val rowId = dao.insert(
            PracticePlanEntity(
                id = 0,
                name = name,
                description = description,
                blocksJson = json.encodeToString(blocks),
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        return "$USER_ID_PREFIX$rowId"
    }

    /**
     * Replace a user plan's contents.  Preserves `createdAtMs` and
     * bumps `updatedAtMs` so the list can sort by recent-edit.
     */
    suspend fun update(
        planId: String,
        name: String,
        description: String,
        blocks: List<PracticeBlock>
    ): Boolean {
        val userId = planId.removePrefix(USER_ID_PREFIX).toLongOrNull() ?: return false
        val existing = dao.getById(userId) ?: return false
        dao.update(
            existing.copy(
                name = name,
                description = description,
                blocksJson = json.encodeToString(blocks),
                updatedAtMs = System.currentTimeMillis()
            )
        )
        return true
    }

    /** Delete a user plan.  No-op (returns false) for preset ids. */
    suspend fun delete(planId: String): Boolean {
        val userId = planId.removePrefix(USER_ID_PREFIX).toLongOrNull() ?: return false
        dao.deleteById(userId)
        return true
    }

    /** True for ids produced by this repository (user plans only). */
    fun isUserPlanId(planId: String): Boolean =
        planId.startsWith(USER_ID_PREFIX)

    // ── Entity ↔ Domain conversion ─────────────────────────────────────

    private fun PracticePlanEntity.toDomain(): PracticePlan {
        val blocks: List<PracticeBlock> = try {
            json.decodeFromString(blocksJson)
        } catch (_: Throwable) {
            // Malformed row — fall through with an empty plan rather
            // than crashing the list UI.  Editor can re-save the plan
            // with a clean block list.
            emptyList()
        }
        return PracticePlan(
            id = "$USER_ID_PREFIX$id",
            name = name,
            description = description,
            blocks = blocks
        )
    }
}
