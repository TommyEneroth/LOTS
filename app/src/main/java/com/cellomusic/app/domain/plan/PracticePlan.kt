package com.cellomusic.app.domain.plan

import kotlinx.serialization.Serializable

/**
 * A practice plan's intended skill level.  Used by the plan list to
 * filter chips (All / Beginner / Intermediate / Advanced) and to
 * recommend an appropriate plan for a student's current level.
 *
 * The bands map roughly to:
 *   · BEGINNER     — first 0–2 years of cello
 *   · INTERMEDIATE — years 2–5
 *   · ADVANCED     — 5+ years, conservatoire / pre-pro
 *   · ALL_LEVELS   — equally useful at any stage (micro-practice,
 *                    recovery, mental practice)
 */
@Serializable
enum class SkillLevel(val label: String) {
    BEGINNER("Beginner"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Advanced"),
    ALL_LEVELS("All levels")
}

/**
 * The situation a plan is designed for — drives the plan list grouping
 * so the student can think "I have a lesson in 30 minutes, what should
 * I do?" and find the right plan instantly.
 */
@Serializable
enum class PracticeSituation(val label: String, val groupOrder: Int) {
    WARMUP          ("Warm-up",            10),
    DAILY           ("Daily practice",     20),
    BEFORE_LESSON   ("Before next lesson", 30),
    BEFORE_CONCERT  ("Before concert",     40),
    AUDITION_PREP   ("Audition prep",      50),
    TECHNIQUE_FOCUS ("Technique focus",    60),
    SIGHT_READING   ("Sight-reading",      70),
    COOL_DOWN       ("Cool-down",          80),
    MICRO           ("Micro-practice",     90),
    RECOVERY        ("Recovery / light",  100),
    MENTAL          ("Mental practice",   110)
}

/**
 * Optional in-app tool or coach the runner offers to launch from inside
 * a [PracticeBlock].  When set, the runner shows an "Open [tool]"
 * button below the hint; the student can navigate to the tool, work
 * with it, and the back gesture returns to the runner with the block
 * timer still ticking (the runner's state lives in its ViewModel).
 *
 * METRONOME is intentionally omitted — the runner already auto-starts
 * the embedded metronome whenever a block carries a non-zero `bpm`.
 * That existing channel is preserved so legacy plans keep working.
 */
@Serializable
enum class BlockTool(val label: String) {
    TUNER             ("Tuner"),
    DRONE             ("Drone"),
    DB_METER          ("dB Meter"),
    BOW_COACH         ("Bow Coach"),
    VIBRATO_TRAINER   ("Vibrato Trainer"),
    INTONATION_REVIEW ("Intonation Review")
}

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
 * @param targetMinutes How long this block should run.
 * @param bpm    If > 0 the runner's embedded metronome auto-starts at this
 *               tempo when the block begins.  0 = no metronome.
 * @param tool   If non-null, the runner surfaces an "Open [tool]" button
 *               for this block so the student can launch the matching
 *               in-app tool / coach without leaving the plan.
 * @param toolNote Optional hint passed through to the launched tool —
 *               e.g. for [BlockTool.DRONE] it's the suggested string
 *               ("D"), for [BlockTool.INTONATION_REVIEW] it could be a
 *               score id.  Tool fragments are free to ignore it; this
 *               field is currently advisory only.
 *
 * @Serializable so user-authored plans can persist their block lists as a
 * single JSON TEXT column (see PracticePlanEntity.blocksJson).  Existing
 * user plans (saved before `tool` and `toolNote` existed) deserialise
 * cleanly because the JSON config has `ignoreUnknownKeys = true` and
 * `encodeDefaults = true`, and the new fields default to null.
 */
@Serializable
data class PracticeBlock(
    val title: String,
    val hint: String,
    val category: String,
    val targetMinutes: Int,
    val bpm: Int = 0,
    val tool: BlockTool? = null,
    val toolNote: String? = null
)

/**
 * A named ordered sequence of [PracticeBlock]s — a structured warm-up,
 * daily routine, lesson- or concert-prep drill.
 */
data class PracticePlan(
    val id: String,
    val name: String,
    val description: String,
    val blocks: List<PracticeBlock>,
    val level: SkillLevel = SkillLevel.ALL_LEVELS,
    val situation: PracticeSituation = PracticeSituation.DAILY,
    /** Optional one-line eyebrow shown above the plan title on the
     *  card — e.g. "Year 1 students" or "Pre-recital ritual". */
    val subtitle: String? = null
) {
    val totalMinutes: Int get() = blocks.sumOf { it.targetMinutes }

    /** Estimated XP a clean run will earn — base XP from the gamification
     *  formula (10 per minute) so the card can show "≈ 250 XP" upfront. */
    val estimatedXp: Int get() = totalMinutes * 10
}
