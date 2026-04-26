package com.cellomusic.app.audio.intonation

import com.cellomusic.app.domain.model.Measure
import com.cellomusic.app.domain.model.Note
import com.cellomusic.app.domain.model.Pitch
import com.cellomusic.app.domain.model.PitchStep
import com.cellomusic.app.domain.model.Score

/**
 * Pre-trainer pass: walk the cello part of a [Score] and produce a flat,
 * tick-ordered list of [ExpectedNote]s with absolute start/stop times in
 * seconds at the chosen tempo.
 *
 * The trainer needs *time*, not music-theoretic ticks, because the
 * intonation analyzer matches pitch samples by wall-clock since session
 * start.  Doing this conversion once up-front means the audio loop just
 * does an array lookup per sample — no tempo math in the hot path.
 *
 * Design choices:
 *   · Chords are flattened to their *highest* sounding pitch.  Cello
 *     double-stops are common in beginner repertoire but a monophonic
 *     pitch detector can only score one of them; the top voice is what
 *     students sing along to and what teachers grade.
 *   · Rests insert a "silence" entry so the trainer can show the
 *     metronome cursor moving even when nothing is being scored.
 *   · Repeats are not yet expanded — the user picks "play it through
 *     once" or hits Stop on the second pass.  Repeats would multiply
 *     elements without changing pitch ids; we'd lose attribution back
 *     to a single notated note.
 *
 * Tempo handling: the score's `globalTempos` and per-measure `tempo` marks
 * are honoured, falling back to the BPM the caller provides (which itself
 * defaults to the score's first tempo if any, else 80).  The result is a
 * map keyed on (measureNumber, startTick) so the analyzer can reverse-map
 * a pitch sample timestamp to a note.
 */
object IntonationAligner {

    /** One element on the timeline.  `pitch == null` means a rest or
     *  unpitched element. */
    data class ExpectedNote(
        val noteId: String,
        val measureNumber: Int,
        val startTick: Int,
        val pitch: Pitch?,
        /** Source [Note] for round-tripping into the score view. */
        val sourceNote: Note?,
        /** Absolute start time, seconds since session start. */
        val startSec: Float,
        /** Absolute end time, seconds since session start. */
        val endSec: Float,
        /** Convenience: end - start. */
        val durationSec: Float,
        /** Display label, e.g. "C3", "F#4", "rest". */
        val label: String,
        /** Expected frequency in Hz, or `0f` for rests. */
        val expectedFrequencyHz: Float,
        /** Index of this note's parent element in `measure.elements` (the
         *  original, unsorted list).  For a [ChordNote] this is the chord's
         *  index, *not* the index of the top voice — `ScoreCanvasView`
         *  highlights whole columns, not individual chord tones. */
        val elementIndex: Int = 0
    ) {
        val isRest: Boolean get() = pitch == null
    }

    private const val TICKS_PER_QUARTER = 480

    /**
     * Build a timeline.
     *
     * @param score      Score to walk.
     * @param partIndex  Which part to analyse — 0 by default (most cello
     *                   scores have a single part).
     * @param userBpmOverride If non-null, ignore the score's tempo marks
     *                        entirely and play everything at this BPM.
     */
    fun buildTimeline(
        score: Score,
        partIndex: Int = 0,
        userBpmOverride: Int? = null
    ): List<ExpectedNote> {
        val part = score.parts.getOrNull(partIndex) ?: return emptyList()
        val out = mutableListOf<ExpectedNote>()

        // Default tempo: explicit user override → first global tempo →
        // first per-measure tempo → 80 (a generic adult-beginner pace).
        val firstTempoBpm = userBpmOverride
            ?: score.globalTempos.firstOrNull()?.bpm
            ?: part.measures.firstOrNull()?.tempo?.bpm
            ?: 80
        var currentBpm = firstTempoBpm
        var clockSec = 0f

        for (measure in part.measures) {
            // Honour a per-measure tempo change — but never override the
            // user's explicit BPM choice (slow practice mode).
            if (userBpmOverride == null) {
                measure.tempo?.bpm?.let { currentBpm = it }
            }
            val secPerTick = (60f / currentBpm) / TICKS_PER_QUARTER

            // Map element id → its index in the *original* `measure.elements`
            // list.  We need this for `ScoreCanvasView`, which highlights
            // notes by (measureNumber, originalIndex).  After we filter and
            // sort below, the iteration index no longer matches.
            val origIndexById = HashMap<String, Int>(measure.elements.size).apply {
                for ((i, e) in measure.elements.withIndex()) put(e.id, i)
            }

            // Sort by startTick so out-of-order voices don't scramble the
            // timeline.  We don't merge voices: voice 1 typically carries
            // the melody and that's what we score.
            //
            // `staff` lives on Note and Rest individually (not on the
            // sealed MusicElement parent), so the smart-cast inside the
            // filter is what makes the property accessible.  Chords ride
            // through unfiltered — their notes' staff is bookkept inside.
            val elements = measure.elements
                .filter { el ->
                    when (el) {
                        is Note -> el.staff == 1
                        is com.cellomusic.app.domain.model.Rest -> el.staff == 1
                        else -> true
                    }
                }
                .sortedBy { it.startTick }

            elementLoop@ for (el in elements) {
                val durTicks = el.duration.toTicksWithDots(el.dotCount, TICKS_PER_QUARTER)
                val startSec = clockSec + el.startTick * secPerTick
                val endSec = startSec + durTicks * secPerTick

                when (el) {
                    is Note -> {
                        // Skip the *continuation* of a tied note — the
                        // trainer should still be analysing the original
                        // pitch attack.  We treat tie-stop as silence so
                        // we don't double-count.
                        if (el.tie == com.cellomusic.app.domain.model.TieType.STOP) {
                            // Extend the previous expected note's end if
                            // it shares the same pitch — that gives the
                            // analyzer the full ringing window.
                            val prevIdx = out.indexOfLast { !it.isRest }
                            if (prevIdx >= 0) {
                                val prev = out[prevIdx]
                                if (prev.pitch == el.pitch) {
                                    out[prevIdx] = prev.copy(
                                        endSec = endSec,
                                        durationSec = endSec - prev.startSec
                                    )
                                }
                            }
                            continue@elementLoop
                        }
                        out += ExpectedNote(
                            noteId               = el.id,
                            measureNumber        = measure.number,
                            startTick            = el.startTick,
                            pitch                = el.pitch,
                            sourceNote           = el,
                            startSec             = startSec,
                            endSec               = endSec,
                            durationSec          = endSec - startSec,
                            label                = labelOf(el.pitch),
                            expectedFrequencyHz  = el.pitch.toFrequency().toFloat(),
                            elementIndex         = origIndexById[el.id] ?: 0
                        )
                    }
                    is com.cellomusic.app.domain.model.ChordNote -> {
                        // Top of the chord.  `notes` is non-empty per the
                        // schema; sort by midi descending and pick the top.
                        val top = el.notes.maxByOrNull { it.pitch.toMidiNote() }
                            ?: continue@elementLoop
                        out += ExpectedNote(
                            noteId               = top.id,
                            measureNumber        = measure.number,
                            startTick            = el.startTick,
                            pitch                = top.pitch,
                            sourceNote           = top,
                            startSec             = startSec,
                            endSec               = endSec,
                            durationSec          = endSec - startSec,
                            label                = labelOf(top.pitch),
                            expectedFrequencyHz  = top.pitch.toFrequency().toFloat(),
                            // Highlight the chord column itself, not the
                            // top voice — `el.id` is the ChordNote, which
                            // is what `measure.elements` actually contains.
                            elementIndex         = origIndexById[el.id] ?: 0
                        )
                    }
                    is com.cellomusic.app.domain.model.Rest -> {
                        out += ExpectedNote(
                            noteId               = el.id,
                            measureNumber        = measure.number,
                            startTick            = el.startTick,
                            pitch                = null,
                            sourceNote           = null,
                            startSec             = startSec,
                            endSec               = endSec,
                            durationSec          = endSec - startSec,
                            label                = "rest",
                            expectedFrequencyHz  = 0f,
                            elementIndex         = origIndexById[el.id] ?: 0
                        )
                    }
                }
            }

            // Advance the clock by the measure's notional length.  Use
            // the time signature when present; otherwise fall back to the
            // furthest end-tick we observed — handy for partial measures.
            val measureTicks = measure.timeSignature?.ticksPerMeasure(TICKS_PER_QUARTER)
                ?: ((elements.maxOfOrNull { it.startTick + it.duration.toTicksWithDots(it.dotCount, TICKS_PER_QUARTER) } ?: 0))
            clockSec += measureTicks * secPerTick
        }

        return out
    }

    /** Total seconds covered by a built timeline.  Convenient for the
     *  trainer's progress bar without re-scanning every note. */
    fun totalDurationSec(timeline: List<ExpectedNote>): Float =
        timeline.maxOfOrNull { it.endSec } ?: 0f

    private fun labelOf(p: Pitch): String {
        val step = when (p.step) {
            PitchStep.C -> "C"; PitchStep.D -> "D"; PitchStep.E -> "E"; PitchStep.F -> "F"
            PitchStep.G -> "G"; PitchStep.A -> "A"; PitchStep.B -> "B"
        }
        val acc = when (p.alter) {
            com.cellomusic.app.domain.model.Alter.DOUBLE_FLAT -> "♭♭"
            com.cellomusic.app.domain.model.Alter.FLAT        -> "♭"
            com.cellomusic.app.domain.model.Alter.NATURAL     -> ""
            com.cellomusic.app.domain.model.Alter.SHARP       -> "♯"
            com.cellomusic.app.domain.model.Alter.DOUBLE_SHARP -> "𝄪"
        }
        return "$step$acc${p.octave}"
    }
}
