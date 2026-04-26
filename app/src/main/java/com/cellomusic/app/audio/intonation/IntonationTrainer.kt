package com.cellomusic.app.audio.intonation

import android.content.Context
import com.cellomusic.app.audio.tuner.TunerEngine
import com.cellomusic.app.domain.model.Score
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Audio-side coordinator for one Intonation Review take.
 *
 * Owns:
 *   · A [TunerEngine] running at the user's preferred analysis rate.
 *   · An [IntonationAnalyzer] keyed on the [IntonationAligner] timeline
 *     for the chosen score.
 *   · The wall-clock since "Start" (used to attribute pitch samples to
 *     expected notes).
 *   · A [State] flow for the UI to drive: idle → countingIn → playing →
 *     finished.
 *
 * Crucially does *not* touch the UI directly — the trainer is created by
 * a ViewModel, given a [CoroutineScope], and emits state via Flows.  The
 * fragment composes those flows for display, the same way the vibrato
 * trainer composes its analyzer.
 *
 * State machine:
 *
 *   IDLE  ──start──▶ COUNTING_IN ──countDone──▶ PLAYING
 *    ▲                                            │
 *    │                                            ├──end of timeline──▶ FINISHED
 *    │                                            │
 *    └─────────────── stop() ─────────────────────┘
 *
 * After FINISHED (or after a manual stop in PLAYING), [buildSession]
 * reduces the analyzer into a [IntonationSession] and returns it for
 * the ViewModel to persist.
 */
class IntonationTrainer(
    private val appContext: Context,
    private val score: Score,
    private val partIndex: Int = 0,
    private val userBpm: Int? = null
) {

    enum class State { IDLE, COUNTING_IN, PLAYING, FINISHED }

    private var tuner: TunerEngine? = null
    private var tunerJob: Job? = null
    private var clockJob: Job? = null

    val timeline: List<IntonationAligner.ExpectedNote> =
        IntonationAligner.buildTimeline(score, partIndex, userBpm)
    val totalDurationSec: Float = IntonationAligner.totalDurationSec(timeline)

    /** Effective BPM that ended up driving the timeline.  May differ from
     *  [userBpm] if the caller passed null and we derived it from the
     *  score's tempo marks. */
    val effectiveBpm: Int = userBpm
        ?: score.globalTempos.firstOrNull()?.bpm
        ?: score.parts.getOrNull(partIndex)?.measures?.firstOrNull()?.tempo?.bpm
        ?: 80
    val tempoSource: String = if (userBpm != null) "user" else "score"

    private val analyzer: IntonationAnalyzer = IntonationAnalyzer(timeline)

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state

    /** Elapsed seconds within the *playing* phase, i.e. excluding count-in.
     *  -ve while counting in (-3.0 → 0). */
    private val _elapsedSec = MutableStateFlow(0f)
    val elapsedSec: StateFlow<Float> = _elapsedSec

    /** Latest live snapshot — emitted on each pitch sample.  The list
     *  contains every bin that has at least one confident sample so far. */
    private val _liveBins = MutableStateFlow<List<IntonationAnalyzer.LiveBin>>(emptyList())
    val liveBins: StateFlow<List<IntonationAnalyzer.LiveBin>> = _liveBins

    /** Latest raw pitch sample.  Used by the trace view to draw the
     *  player's pitch line over the expected pitch. */
    private val _latestSample = MutableStateFlow<Sample?>(null)
    val latestSample: StateFlow<Sample?> = _latestSample

    data class Sample(
        val timeSec: Float,
        val frequencyHz: Float,
        val confidence: Float,
        val centsFromExpected: Float
    )

    private var startNs: Long = 0L
    private var countInBeats: Int = 0
    private var countInSec: Float = 0f
    private var rateHz: Int = IntonationPrefs.DEFAULT_RATE_HZ

    /**
     * Start the trainer.  Triggers the count-in (silent — clicks land in
     * the ViewModel via the live elapsed flow).
     */
    fun start(scope: CoroutineScope) {
        if (_state.value != State.IDLE && _state.value != State.FINISHED) return
        rateHz = IntonationPrefs.getAnalysisRateHz(appContext)
        countInBeats = IntonationPrefs.getCountInBeats(appContext)
        countInSec = countInBeats * (60f / effectiveBpm)
        startNs = System.nanoTime()
        _elapsedSec.value = -countInSec
        _liveBins.value = emptyList()
        _latestSample.value = null
        _state.value = if (countInBeats > 0) State.COUNTING_IN else State.PLAYING

        // Start the pitch flow only when we hit PLAYING.  The clock job
        // ticks at ~30 Hz to keep the elapsed flow smooth even when the
        // analyzer is silent (long rests).
        clockJob = scope.launch(Dispatchers.Default) {
            while (_state.value == State.COUNTING_IN || _state.value == State.PLAYING) {
                val now = (System.nanoTime() - startNs) / 1e9f - countInSec
                _elapsedSec.value = now
                if (_state.value == State.COUNTING_IN && now >= 0f) {
                    _state.value = State.PLAYING
                    launchPitchCollector(scope)
                }
                if (_state.value == State.PLAYING && now >= totalDurationSec) {
                    _state.value = State.FINISHED
                    tuner?.stop()
                }
                kotlinx.coroutines.delay(33)
            }
        }
        // Kick the pitch loop immediately if there is no count-in.
        if (_state.value == State.PLAYING) launchPitchCollector(scope)
    }

    private fun launchPitchCollector(scope: CoroutineScope) {
        if (tunerJob != null) return
        val engine = TunerEngine(analysisRateHz = rateHz).also { tuner = it }
        tunerJob = scope.launch(Dispatchers.IO) {
            engine.pitchFlow().collect { pr ->
                if (pr == null) return@collect
                val now = (System.nanoTime() - startNs) / 1e9f - countInSec
                if (now < 0f) return@collect  // shouldn't happen, defensive
                analyzer.pushSample(now, pr.frequency, pr.confidence)
                // Compute cents from the *currently expected* pitch so the
                // live trace can render the player's deviation in real time.
                val expected = expectedAt(now)
                val cents = if (expected != null && expected.expectedFrequencyHz > 0f)
                    centsBetween(expected.expectedFrequencyHz, pr.frequency)
                else Float.NaN
                _latestSample.value = Sample(now, pr.frequency, pr.confidence, cents)
                _liveBins.value = analyzer.liveSnapshot()
            }
        }
    }

    /** Stop the take.  Idempotent. */
    fun stop() {
        tuner?.stop()
        tuner = null
        tunerJob?.cancel(); tunerJob = null
        clockJob?.cancel(); clockJob = null
        if (_state.value != State.FINISHED) _state.value = State.FINISHED
    }

    /** Build a finished [IntonationSession] from the analyzer's bins.
     *  Safe to call multiple times — the analyzer is left untouched. */
    fun buildSession(): IntonationSession {
        val noteResults = analyzer.finish()
        val summary = IntonationScoring.summarize(noteResults)
        // Real elapsed analyzer time = whatever clock has reached, capped
        // at total timeline length.  Used for the history list's "duration".
        val elapsed = (_elapsedSec.value).coerceAtLeast(0f)
            .coerceAtMost(totalDurationSec)
        return IntonationSession(
            sessionId      = UUID.randomUUID().toString(),
            scoreId        = score.id,
            scoreTitle     = score.title,
            composer       = score.composer,
            startedAtMs    = System.currentTimeMillis() - (elapsed * 1000).toLong(),
            durationSec    = elapsed,
            metronomeBpm   = effectiveBpm,
            tempoSource    = tempoSource,
            noteResults    = noteResults,
            summary        = summary
        )
    }

    /** Find the expected note that contains time [t], or null. */
    fun expectedAt(t: Float): IntonationAligner.ExpectedNote? {
        if (timeline.isEmpty()) return null
        // Linear scan for now — timelines for typical study pieces are
        // a few hundred entries at most.  If this ever bites, swap to the
        // analyzer's binary search.
        var hit: IntonationAligner.ExpectedNote? = null
        for (en in timeline) {
            if (en.startSec > t) break
            if (en.startSec <= t && en.endSec > t) hit = en
        }
        return hit
    }

    private fun centsBetween(targetHz: Float, observedHz: Float): Float =
        (1200.0 * kotlin.math.ln((observedHz / targetHz).toDouble()) /
                kotlin.math.ln(2.0)).toFloat()
}
