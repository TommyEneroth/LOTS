package com.cellomusic.app.audio.intonation

import kotlinx.serialization.Serializable

/**
 * Domain model for the Intonation Review coach.
 *
 * The trainer reads a [com.cellomusic.app.domain.model.Score], walks the
 * cello part in tempo, and — for each notated pitch — collects pitch
 * samples from [com.cellomusic.app.audio.tuner.TunerEngine].  At the end
 * (or at every "stop") the trainer emits an [IntonationSession]
 * containing one [NoteIntonationResult] per notated note.
 *
 * Why these particular fields:
 *   · `centsOffsetMean` is what most students intuitively want to see —
 *     "am I sharp or flat on this note, and by how much?".
 *   · `centsOffsetMedian` is what we *grade* against, because a single
 *     attack overshoot can skew the mean by 30–40 cents on a short note.
 *   · `centsAbsMean` measures wobble around the player's own centerline
 *     and lets the rating distinguish "in tune but very wobbly" from
 *     "consistently 18 cents flat".
 *   · `confidenceMean` is carried through so the summary screen can dim
 *     notes where the mic never picked up a clean reading (rest, page
 *     turn, hesitant student).
 *   · `attackOffsetMs` is the time from the note's notated start to the
 *     first confident pitch reading — a friendly proxy for "did you come
 *     in on time?".
 *
 * The whole thing is plain serializable data (`@Serializable`) so we can
 * round-trip it through Room as a JSON blob — same trick the Score model
 * uses, no migration headaches when fields are added later.
 */

/** Five-band rating for a single note's intonation. */
@Serializable
enum class IntonationRating(val label: String, val band: String) {
    /** ≤ 10 cents off — concert-acceptable. */
    IN_TUNE("In tune", "≤ 10¢"),
    /** 10–20 cents — audible to a trained ear but not jarring. */
    SLIGHTLY_OFF("Slightly off", "10–20¢"),
    /** 20–40 cents — clearly out, needs a finger correction. */
    OFF("Off", "20–40¢"),
    /** > 40 cents but still the right pitch class — finger landed in the
     *  wrong neighbourhood; usually a position error. */
    VERY_OFF("Very off", "> 40¢"),
    /** No usable pitch was captured for this note window — either the
     *  student skipped it, the bow stopped, or the room was too noisy. */
    MISSED("Missed", "no pitch");

    companion object {
        /** Map a median absolute-cents value to a rating band.  `null`
         *  (no confident reading) → MISSED. */
        fun fromCents(absCents: Float?): IntonationRating = when {
            absCents == null   -> MISSED
            absCents <= 10f    -> IN_TUNE
            absCents <= 20f    -> SLIGHTLY_OFF
            absCents <= 40f    -> OFF
            else               -> VERY_OFF
        }
    }
}

/**
 * Per-note intonation result.  One of these is produced for every notated
 * Note (or single-pitch element) in the part the trainer walked.  Rests,
 * chords, and other elements are collapsed into separate counters on the
 * session itself.
 */
@Serializable
data class NoteIntonationResult(
    /** Stable id from the source [Note] — lets the summary screen scroll
     *  to and highlight the exact element in the score. */
    val noteId: String,
    /** Display string, e.g. "C3", "F#4".  Useful when rendering a result
     *  table without re-resolving the score. */
    val noteLabel: String,
    /** 1-based measure number from the source score. */
    val measureNumber: Int,
    /** Tick offset within the measure where the note begins. */
    val startTick: Int,
    /** Note's expected duration in seconds at the session's tempo. */
    val durationSec: Float,
    /** Expected pitch in Hz (the target the analyzer compared against). */
    val expectedFrequencyHz: Float,
    /** Mean signed cents offset across confident samples.  Positive =
     *  sharp.  `Float.NaN` if no confident sample was captured. */
    val centsOffsetMean: Float,
    /** Median signed cents — what the rating is computed from. */
    val centsOffsetMedian: Float,
    /** Mean absolute cents — wobble around the median. */
    val centsAbsMean: Float,
    /** Mean confidence (0..1) of the samples in this note's window. */
    val confidenceMean: Float,
    /** Time in ms from notated start to the first confident pitch reading,
     *  or `null` if the note was never picked up. */
    val attackOffsetMs: Int?,
    /** Number of confident samples that contributed to the stats above.
     *  A note with `< 2` is downgraded automatically to MISSED. */
    val sampleCount: Int,
    /** Final rating band. */
    val rating: IntonationRating
)

/**
 * One complete pass through (some prefix of) a score.
 *
 * `metronomeBpm` and `tempoSource` are split because the user can choose
 * to override the score's own tempo from the trainer screen — useful for
 * slow practice without re-saving the score.
 */
@Serializable
data class IntonationSession(
    /** Random UUID.  We don't reuse the Room rowId here so the same id
     *  works as the JSON file name and the summary screen URL. */
    val sessionId: String,
    /** Source score id (matches [com.cellomusic.app.domain.model.Score.id]). */
    val scoreId: String,
    val scoreTitle: String,
    val composer: String?,
    /** Wall-clock start, ms since epoch. */
    val startedAtMs: Long,
    /** Total elapsed seconds the analyzer was actually running. */
    val durationSec: Float,
    val metronomeBpm: Int,
    /** "score" if the bpm came from the score's first tempo mark,
     *  "user" if the student overrode it on the trainer screen. */
    val tempoSource: String,
    /** All notes that were walked, in tick order. */
    val noteResults: List<NoteIntonationResult>,
    /** Aggregate scoring summary — denormalised so the history list can
     *  show "Average: 9¢" without re-loading every note. */
    val summary: IntonationSummary
)

/**
 * Aggregate stats derived from a [IntonationSession]'s note list.
 *
 * Stored alongside the session so list views don't pay for a re-scan;
 * computed once at save-time by [IntonationSession.computeSummary].
 */
@Serializable
data class IntonationSummary(
    val notesScored: Int,
    val notesInTune: Int,
    val notesSlightlyOff: Int,
    val notesOff: Int,
    val notesVeryOff: Int,
    val notesMissed: Int,
    /** Mean absolute median-cents across all scored notes (excluding
     *  MISSED).  `0f` if no notes were scored. */
    val meanAbsCents: Float,
    /** Mean signed median-cents.  Negative means the student tended to
     *  play flat overall. */
    val meanSignedCents: Float,
    /** Score 0..100 — see [IntonationSession.computeSummary] for the
     *  weighting.  Designed so a typical "decent run" sits in the 70s. */
    val score: Int
) {
    /** Plain-text grade tag.  Keep these short so the history list can
     *  show them in a chip without truncation. */
    val grade: String get() = when {
        notesScored == 0 -> "—"
        score >= 90 -> "Excellent"
        score >= 80 -> "Very good"
        score >= 70 -> "Good"
        score >= 60 -> "Fair"
        score >= 40 -> "Needs work"
        else        -> "Rough"
    }
}

/**
 * Build a [IntonationSession] from the running trainer state.  Encapsulates
 * the scoring formula in one place so it stays consistent across the
 * trainer, the summary screen, and the PDF report.
 */
object IntonationScoring {

    /** Weights for the per-band counts when computing the 0..100 score.
     *  Tuned so a clean run with a couple of slips lands ~80; consistent
     *  20-cent flatness lands ~55. */
    private const val W_IN_TUNE       = 1.00f
    private const val W_SLIGHTLY_OFF  = 0.75f
    private const val W_OFF           = 0.40f
    private const val W_VERY_OFF      = 0.10f
    private const val W_MISSED        = 0.00f

    fun summarize(notes: List<NoteIntonationResult>): IntonationSummary {
        if (notes.isEmpty()) return IntonationSummary(
            0, 0, 0, 0, 0, 0, 0f, 0f, 0
        )
        var inTune = 0; var slight = 0; var off = 0; var veryOff = 0; var missed = 0
        var absSum = 0f; var signedSum = 0f; var absCount = 0
        for (n in notes) when (n.rating) {
            IntonationRating.IN_TUNE      -> { inTune++; absSum += kotlin.math.abs(n.centsOffsetMedian); signedSum += n.centsOffsetMedian; absCount++ }
            IntonationRating.SLIGHTLY_OFF -> { slight++; absSum += kotlin.math.abs(n.centsOffsetMedian); signedSum += n.centsOffsetMedian; absCount++ }
            IntonationRating.OFF          -> { off++;    absSum += kotlin.math.abs(n.centsOffsetMedian); signedSum += n.centsOffsetMedian; absCount++ }
            IntonationRating.VERY_OFF     -> { veryOff++; absSum += kotlin.math.abs(n.centsOffsetMedian); signedSum += n.centsOffsetMedian; absCount++ }
            IntonationRating.MISSED       -> { missed++ }
        }
        val total = notes.size
        val weighted = inTune * W_IN_TUNE + slight * W_SLIGHTLY_OFF +
                       off * W_OFF + veryOff * W_VERY_OFF + missed * W_MISSED
        val score = ((weighted / total) * 100f).toInt().coerceIn(0, 100)
        return IntonationSummary(
            notesScored      = total,
            notesInTune      = inTune,
            notesSlightlyOff = slight,
            notesOff         = off,
            notesVeryOff     = veryOff,
            notesMissed      = missed,
            meanAbsCents     = if (absCount == 0) 0f else absSum / absCount,
            meanSignedCents  = if (absCount == 0) 0f else signedSum / absCount,
            score            = score
        )
    }
}
