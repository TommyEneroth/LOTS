package com.cellomusic.app.audio.bow

import kotlinx.serialization.Serializable

/**
 * Domain model for the Bow Coach's drill mode.
 *
 * The Coach has two faces:
 *   · Free-play analytics — the live needle + history strip; emits
 *     [BowAnalyticsEngine.BowMetrics] but doesn't grade or persist.
 *   · Drill mode — pick a string, dynamic, and stroke length; the
 *     trainer paces you through N strokes, segments the audio at
 *     stroke-onset events, and grades each one independently.  This
 *     file is the data backbone of drill mode.
 *
 * Why these particular fields:
 *   · [BowStrokeResult.evenness] is the headline per-stroke grade —
 *     teachers care about steadiness more than absolute pressure.
 *   · [BowStrokeResult.attackQuality] / `releaseQuality` capture the
 *     onset and offset of each stroke separately; advanced cellists
 *     polish their ends without bumping the start.
 *   · [BowStrokeResult.peakRms] doubles as a "did you hit the target
 *     dynamic?" indicator since [BowDrill] carries an expected dynamic.
 *
 * Persistence mirrors [com.cellomusic.app.audio.intonation.IntonationSession]:
 * a denormalised summary row in Room, the full per-stroke JSON on disk
 * — keeps the history list O(1) even as stroke counts grow.
 */

/** The four cello open strings, used to scope drills and seed the
 *  spectral baseline (each string has a different natural brightness). */
@Serializable
enum class BowString(val label: String, val openHz: Float) {
    C("C", 65.41f),
    G("G", 98.00f),
    D("D", 146.83f),
    A("A", 220.00f)
}

/** Standard dynamic markings.  Drill mode only enforces this loosely
 *  via peak RMS — we want feedback on dynamics, not a rigid pass/fail. */
@Serializable
enum class BowDynamic(val label: String, val mark: String, val targetRms: Float) {
    PIANO("Piano", "p", 0.04f),
    MEZZO_PIANO("Mezzo piano", "mp", 0.06f),
    MEZZO_FORTE("Mezzo forte", "mf", 0.10f),
    FORTE("Forte", "f", 0.16f)
}

/** Direction the metronome cursor is currently asking for.
 *  Visualised on the pacing bar; not enforced — the user grades
 *  themselves on whether they actually changed bow on time. */
@Serializable
enum class BowDirection { DOWN, UP }

/** Per-stroke rating bands — same five-band shape as
 *  [com.cellomusic.app.audio.intonation.IntonationRating] so the
 *  history / summary screens can reuse the same colour scheme. */
@Serializable
enum class BowRating(val label: String, val band: String) {
    EXCELLENT("Excellent", "≥ 0.90"),
    GOOD("Good", "0.75 – 0.90"),
    FAIR("Fair", "0.55 – 0.75"),
    NEEDS_WORK("Needs work", "0.30 – 0.55"),
    POOR("Poor", "< 0.30");

    companion object {
        /** Compose a rating from the per-stroke component scores.  All
         *  inputs are in the 0..1 range; weights reflect what teachers
         *  actually grade: evenness dominates, attack/release polish on
         *  top, dynamic accuracy as a sanity check. */
        fun fromComponents(
            evenness: Float,
            attackQuality: Float,
            releaseQuality: Float,
            dynamicAccuracy: Float
        ): BowRating {
            val score = 0.55f * evenness +
                        0.20f * attackQuality +
                        0.15f * releaseQuality +
                        0.10f * dynamicAccuracy
            return when {
                score >= 0.90f -> EXCELLENT
                score >= 0.75f -> GOOD
                score >= 0.55f -> FAIR
                score >= 0.30f -> NEEDS_WORK
                else           -> POOR
            }
        }
    }
}

/** A single drill spec — what the trainer asks the user to do.  Kept
 *  small and serialisable so a session JSON blob fully captures both
 *  the prompt and the result. */
@Serializable
data class BowDrill(
    val string: BowString,
    val dynamic: BowDynamic,
    /** Length of one stroke in seconds.  Pacing bar cycles every
     *  `strokeSec` and the trainer expects a bow change at each tick. */
    val strokeSec: Float = 6f,
    /** Number of strokes the drill walks the user through. */
    val strokeTarget: Int = 8,
    /** Count-in beats before the first stroke begins.  Gives the bow
     *  time to land cleanly on the string. */
    val countInBeats: Int = 4
) {
    val totalDurationSec: Float get() = strokeSec * strokeTarget

    val title: String get() =
        "${string.label} string · ${dynamic.mark} · ${strokeSec.toInt()}s × $strokeTarget"
}

/** One stroke's worth of analyser output, reduced from the live frames
 *  that fell between two adjacent stroke-onset events (or between an
 *  onset and the drill's natural end). */
@Serializable
data class BowStrokeResult(
    val index: Int,
    val direction: BowDirection,
    /** Real elapsed seconds for this stroke. */
    val durationSec: Float,
    /** Mean evenness across the stroke's frames (0..1, 1 = rock-steady). */
    val evenness: Float,
    /** Mean tone quality across the stroke (0..1). */
    val toneAvg: Float,
    /** Highest RMS observed during the stroke. */
    val peakRms: Float,
    /** Quality of the first ~150 ms of the stroke.  A clean attack
     *  means RMS rose smoothly to the dynamic target; a poor attack
     *  shows a scratchy spike. */
    val attackQuality: Float,
    /** Quality of the final ~150 ms.  Strong release = RMS tapers
     *  cleanly; poor release = RMS chops or dies prematurely. */
    val releaseQuality: Float,
    /** How close the stroke came to the drill's target dynamic
     *  (1 = bang-on, 0 = wildly off).  Computed from peakRms. */
    val dynamicAccuracy: Float,
    /** Final five-band rating composed from the components above. */
    val rating: BowRating
)

/**
 * Aggregate stats for a complete drill take — denormalised so the
 * history screen can render the row without re-loading the per-stroke
 * JSON.  Mirrors [com.cellomusic.app.audio.intonation.IntonationSummary].
 */
@Serializable
data class BowDrillSummary(
    val strokesTarget: Int,
    val strokesPlayed: Int,
    val avgEvenness: Float,
    val avgToneQuality: Float,
    val avgDynamicAccuracy: Float,
    /** Counts per rating band — feeds the colour bar on the summary card. */
    val excellent: Int,
    val good: Int,
    val fair: Int,
    val needsWork: Int,
    val poor: Int,
    /** 0..100 final score — scaled blend of the average evenness and
     *  proportion of strokes that landed in EXCELLENT / GOOD. */
    val score: Int
) {
    /** Plain-text grade tag — same scale as IntonationSummary so the
     *  history list chips look identical across coaches. */
    val grade: String get() = when {
        strokesPlayed == 0 -> "—"
        score >= 90 -> "Excellent"
        score >= 80 -> "Very good"
        score >= 70 -> "Good"
        score >= 60 -> "Fair"
        score >= 40 -> "Needs work"
        else        -> "Rough"
    }
}

/** A persisted Bow drill take.  One JSON blob per session on disk;
 *  one denormalised row in Room. */
@Serializable
data class BowSession(
    val sessionId: String,
    val drill: BowDrill,
    val startedAtMs: Long,
    /** Real elapsed analyser seconds (≤ drill.totalDurationSec). */
    val durationSec: Float,
    val strokes: List<BowStrokeResult>,
    val summary: BowDrillSummary
)

/** Reduce a finished drill take into a [BowDrillSummary].  Pure — no
 *  audio, no trainer state.  Lives in one place so the trainer, the
 *  summary screen, and any future PDF report all agree on the formula. */
object BowScoring {

    fun summarize(drill: BowDrill, strokes: List<BowStrokeResult>): BowDrillSummary {
        if (strokes.isEmpty()) {
            return BowDrillSummary(
                strokesTarget = drill.strokeTarget,
                strokesPlayed = 0,
                avgEvenness = 0f, avgToneQuality = 0f, avgDynamicAccuracy = 0f,
                excellent = 0, good = 0, fair = 0, needsWork = 0, poor = 0,
                score = 0
            )
        }
        val n = strokes.size
        var evenSum = 0f; var toneSum = 0f; var dynSum = 0f
        var ex = 0; var go = 0; var fa = 0; var nw = 0; var po = 0
        for (s in strokes) {
            evenSum += s.evenness
            toneSum += s.toneAvg
            dynSum  += s.dynamicAccuracy
            when (s.rating) {
                BowRating.EXCELLENT  -> ex++
                BowRating.GOOD       -> go++
                BowRating.FAIR       -> fa++
                BowRating.NEEDS_WORK -> nw++
                BowRating.POOR       -> po++
            }
        }
        val avgEven = evenSum / n
        val avgTone = toneSum / n
        val avgDyn  = dynSum / n
        // Score formula: evenness drives ~70 % of the total, with a small
        // bump for the proportion of EXCELLENT / GOOD strokes so a few
        // standout strokes are visible in the headline number.
        val standoutRatio = (ex + go).toFloat() / n
        val score = ((avgEven * 0.70f + standoutRatio * 0.30f) * 100f)
                        .toInt().coerceIn(0, 100)
        return BowDrillSummary(
            strokesTarget       = drill.strokeTarget,
            strokesPlayed       = n,
            avgEvenness         = avgEven,
            avgToneQuality      = avgTone,
            avgDynamicAccuracy  = avgDyn,
            excellent           = ex,
            good                = go,
            fair                = fa,
            needsWork           = nw,
            poor                = po,
            score               = score
        )
    }
}
