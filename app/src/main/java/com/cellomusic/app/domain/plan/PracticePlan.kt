package com.cellomusic.app.domain.plan

import kotlinx.serialization.Serializable

/**
 * A single timed segment inside a [PracticePlan] — e.g. "Long Tones, 2 min,
 * no metronome" or "C major scale, 3 min, 60 bpm".
 *
 * @param title  Short label shown large on the runner screen.
 * @param hint   One-line coaching nudge shown below the title.
 * @param category Maps to the same category strings the Journal uses
 *                 (INTONATION, VIBRATO, BOW_TECHNIQUE, MEMORIZATION,
 *                 SCALES, SIGHT_READING, GENERAL) so each block logged
 *                 as its own journal session feeds per-category analytics.
 * @param targetMinutes How long this block should run.  The timer counts up
 *                      and turns green when the target is reached; the
 *                      student can keep going or skip to the next block.
 * @param bpm    If > 0 the runner's embedded metronome auto-starts at this
 *               tempo when the block begins.  0 = no metronome (free play,
 *               long tones, ear training, etc.).
 *
 * @Serializable so user-authored plans can persist their block lists as a
 * single JSON TEXT column (see PracticePlanEntity.blocksJson).  The preset
 * plans in [PresetPlans] don't use this path — they live as in-memory
 * objects — but sharing one type keeps the domain API uniform.
 */
@Serializable
data class PracticeBlock(
    val title: String,
    val hint: String,
    val category: String,
    val targetMinutes: Int,
    val bpm: Int = 0
)

/**
 * A named ordered sequence of [PracticeBlock]s — a structured warm-up,
 * daily routine, or lesson-prep drill.
 *
 * Plans are hardcoded presets for v1 (see [PresetPlans]); user-created
 * plans would persist behind an entity layer but that's deferred until
 * the feature proves out.
 */
data class PracticePlan(
    val id: String,
    val name: String,
    val description: String,
    val blocks: List<PracticeBlock>
) {
    val totalMinutes: Int get() = blocks.sumOf { it.targetMinutes }
}
