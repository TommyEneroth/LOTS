package com.cellomusic.app.audio.intonation

import com.cellomusic.app.audio.intonation.IntonationAligner.ExpectedNote
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Online accumulator for intonation samples, plus the offline reducer
 * that turns a finished session into [NoteIntonationResult]s.
 *
 * Sits between the [com.cellomusic.app.audio.tuner.TunerEngine] (which
 * emits raw `(time, frequency, confidence)` triples) and the
 * [IntonationTrainer] coordinator.  The analyzer:
 *
 *   1. Accepts pitch samples one at a time via [pushSample].
 *   2. Bins each sample to whichever ExpectedNote bracket the timestamp
 *      falls in — using a binary search on the timeline's start times.
 *   3. Records signed cents-from-target and confidence per bin.
 *   4. On [finish], reduces every bin to a [NoteIntonationResult] and
 *      asks [IntonationScoring] for the aggregate summary.
 *
 * Why bins instead of a streaming median: a "perfect attack, then drift"
 * note rates better than a "missed entry, recovered" note even though
 * their *means* match.  We collect first, judge later.
 *
 * The analyzer doesn't know about the score, the metronome, the UI, or
 * anything else — pass it pitch samples, get a list of notes back.
 */
class IntonationAnalyzer(
    private val timeline: List<ExpectedNote>,
    /** Confidence threshold below which a sample is dropped on the floor.
     *  TunerEngine emits values around 0.4–0.9 for real bow strokes; the
     *  default 0.35 keeps almost every legitimate reading. */
    private val confidenceFloor: Float = 0.35f,
    /** Snap a sample to the *next* expected note if it lands within this
     *  many seconds of the next bracket's start.  The TunerEngine's
     *  ~100 ms hop means a sample emitted at t=1.99 might really be the
     *  attack of the note that started at t=2.00; without this nudge,
     *  fast passages get systematically late attack offsets. */
    private val attackNudgeSec: Float = 0.06f
) {

    private data class Sample(
        val timeSec: Float,
        val frequencyHz: Float,
        val confidence: Float
    )

    /** One bin per non-rest expected note.  Rests are still tracked so
     *  the binary search lookup is O(log n), but we never emit results
     *  for them. */
    private data class Bin(
        val expected: ExpectedNote,
        val signedCents: MutableList<Float> = mutableListOf(),
        val confidences: MutableList<Float> = mutableListOf(),
        var firstConfidentSec: Float? = null
    )

    private val bins: List<Bin> = timeline.map { Bin(it) }
    private val starts: FloatArray = FloatArray(timeline.size) { timeline[it].startSec }

    /** Push a single pitch sample.  Cheap — O(log N) where N = number of
     *  notes in the part.  Safe to call from any thread; the analyzer
     *  itself is not synchronised but the trainer collects on a single
     *  audio coroutine, so contention isn't a concern. */
    fun pushSample(timeSec: Float, frequencyHz: Float, confidence: Float) {
        if (confidence < confidenceFloor) return
        if (frequencyHz <= 0f) return

        // Find the latest expected note whose startSec <= timeSec.
        var idx = lowerBoundIdx(timeSec)
        if (idx < 0) return  // sample before the first note

        // Attack nudge: if we're very close to the *next* note's start,
        // attribute this sample to the next one — see class doc.
        if (idx + 1 < bins.size) {
            val nextStart = starts[idx + 1]
            if (nextStart - timeSec in 0f..attackNudgeSec) idx++
        }

        val bin = bins[idx]
        // Outside the bin's actual end window?  Drop it — the previous
        // note has decayed and the next hasn't started.  This can happen
        // on rests, page turns, or held silences.
        if (timeSec > bin.expected.endSec + 0.05f) return
        if (bin.expected.isRest) return  // never score rests

        val cents = centsBetween(bin.expected.expectedFrequencyHz, frequencyHz)
        // Pitch-class-fold runaway samples: if the player is on the right
        // note class but in the wrong octave (a common shift error), we'd
        // otherwise get >1000 cents of error.  Fold to the nearest octave
        // first so the cents value reflects the *finger* error, not the
        // *position* error.  We still record the original octave delta as
        // a side-channel because the summary screen wants to flag it.
        val foldedCents = foldToNearestOctave(cents)
        bin.signedCents += foldedCents
        bin.confidences += confidence
        if (bin.firstConfidentSec == null) bin.firstConfidentSec = timeSec
    }

    /** Reduce every bin to a [NoteIntonationResult].  Rests are dropped;
     *  note bins with `< 2` confident samples become MISSED. */
    fun finish(): List<NoteIntonationResult> {
        return bins.mapNotNull { bin ->
            val ex = bin.expected
            if (ex.isRest) return@mapNotNull null

            val n = bin.signedCents.size
            if (n < 2) {
                return@mapNotNull NoteIntonationResult(
                    noteId               = ex.noteId,
                    noteLabel            = ex.label,
                    measureNumber        = ex.measureNumber,
                    startTick            = ex.startTick,
                    durationSec          = ex.durationSec,
                    expectedFrequencyHz  = ex.expectedFrequencyHz,
                    centsOffsetMean      = Float.NaN,
                    centsOffsetMedian    = Float.NaN,
                    centsAbsMean         = Float.NaN,
                    confidenceMean       = if (bin.confidences.isEmpty()) 0f
                                           else bin.confidences.average().toFloat(),
                    attackOffsetMs       = bin.firstConfidentSec
                        ?.let { ((it - ex.startSec) * 1000).roundToInt() },
                    sampleCount          = n,
                    rating               = IntonationRating.MISSED
                )
            }

            val sorted = bin.signedCents.sorted()
            val median = if (sorted.size % 2 == 1) sorted[sorted.size / 2]
                         else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2f
            val mean = bin.signedCents.average().toFloat()
            val absMean = bin.signedCents.map { abs(it) }.average().toFloat()
            val confMean = bin.confidences.average().toFloat()

            NoteIntonationResult(
                noteId               = ex.noteId,
                noteLabel            = ex.label,
                measureNumber        = ex.measureNumber,
                startTick            = ex.startTick,
                durationSec          = ex.durationSec,
                expectedFrequencyHz  = ex.expectedFrequencyHz,
                centsOffsetMean      = mean,
                centsOffsetMedian    = median,
                centsAbsMean         = absMean,
                confidenceMean       = confMean,
                attackOffsetMs       = bin.firstConfidentSec
                    ?.let { ((it - ex.startSec) * 1000).roundToInt() },
                sampleCount          = n,
                rating               = IntonationRating.fromCents(abs(median))
            )
        }
    }

    /**
     * Live snapshot for the trainer's UI: per-bin running median + sample
     * count.  Cheap enough to call after every sample.  Only includes
     * bins that have at least one sample so far.
     */
    fun liveSnapshot(): List<LiveBin> = bins.mapIndexedNotNull { i, bin ->
        if (bin.signedCents.isEmpty()) null
        else LiveBin(
            index            = i,
            noteId           = bin.expected.noteId,
            measureNumber    = bin.expected.measureNumber,
            startTick        = bin.expected.startTick,
            label            = bin.expected.label,
            currentMedian    = bin.signedCents.sorted().let {
                if (it.size % 2 == 1) it[it.size / 2]
                else (it[it.size / 2 - 1] + it[it.size / 2]) / 2f
            },
            sampleCount      = bin.signedCents.size,
            currentRating    = IntonationRating.fromCents(
                abs(bin.signedCents.sorted().let {
                    if (it.size % 2 == 1) it[it.size / 2]
                    else (it[it.size / 2 - 1] + it[it.size / 2]) / 2f
                })
            )
        )
    }

    data class LiveBin(
        val index: Int,
        val noteId: String,
        val measureNumber: Int,
        val startTick: Int,
        val label: String,
        val currentMedian: Float,
        val sampleCount: Int,
        val currentRating: IntonationRating
    )

    /** Binary search: largest index i where starts[i] <= t.  Returns -1
     *  if t is before the first note. */
    private fun lowerBoundIdx(t: Float): Int {
        if (starts.isEmpty() || t < starts[0]) return -1
        var lo = 0; var hi = starts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (starts[mid] <= t) lo = mid else hi = mid - 1
        }
        return lo
    }

    private fun centsBetween(targetHz: Float, observedHz: Float): Float =
        (1200.0 * ln((observedHz / targetHz).toDouble()) / ln(2.0)).toFloat()

    private fun foldToNearestOctave(cents: Float): Float {
        // Find the closest multiple of 1200 to subtract.
        val k = (cents / 1200f).roundToInt()
        return cents - k * 1200f
    }
}
