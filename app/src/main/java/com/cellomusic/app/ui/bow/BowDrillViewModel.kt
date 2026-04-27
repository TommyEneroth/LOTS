package com.cellomusic.app.ui.bow

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cellomusic.app.audio.bow.*
import com.cellomusic.app.data.repository.BowSessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.absoluteValue

/**
 * Drives the structured Long-Tone Drill take.
 *
 * State machine, mirroring [com.cellomusic.app.audio.intonation.IntonationTrainer]:
 *
 *   IDLE  ──start──▶ COUNT_IN ──count done──▶ PLAYING
 *                                              │
 *                                              ├── all strokes done ──▶ FINISHED
 *                                              │
 *                                              └─── stop() ───────────▶ FINISHED
 *
 * Each stroke is a fixed-length window of audio.  We segment the
 * incoming [BowAnalyticsEngine.BowMetrics] into consecutive [drill.strokeSec]-long
 * buckets keyed by elapsed time (not stroke onsets — onsets are noisy and
 * can fire mid-stroke during a sharp re-attack; the pacing bar promises
 * the user a fixed cadence and we grade against that promise).  Within
 * each bucket we accumulate the per-frame metrics and reduce to a
 * [BowStrokeResult] when the bucket closes.
 */
class BowDrillViewModel(application: Application) : AndroidViewModel(application) {

    enum class State { IDLE, COUNT_IN, PLAYING, FINISHED }

    private val ctx get() = getApplication<Application>().applicationContext
    private val sessionRepo = BowSessionRepository.get(ctx)
    private val engine = BowAnalyticsEngine()

    // ── Drill spec — set by the fragment before start() ──────────────
    private var drill: BowDrill = BowDrill(BowString.G, BowDynamic.MEZZO_FORTE)
    fun setDrill(d: BowDrill) { drill = d }
    fun currentDrill(): BowDrill = drill

    // ── Public flows ─────────────────────────────────────────────────
    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state

    /** Negative while counting in (-N..0), then climbs from 0 to drill total. */
    private val _elapsedSec = MutableStateFlow(0f)
    val elapsedSec: StateFlow<Float> = _elapsedSec

    /** Index of the currently-active stroke (0-based, -1 during count-in). */
    private val _strokeIndex = MutableStateFlow(-1)
    val strokeIndex: StateFlow<Int> = _strokeIndex

    /** Direction the user should be bowing right now — flips every stroke. */
    private val _direction = MutableStateFlow(BowDirection.DOWN)
    val direction: StateFlow<BowDirection> = _direction

    /** Live history feeding the BowHistoryView. */
    data class HistorySample(val tSec: Float, val amp: Float, val even: Float, val onset: Boolean)
    private val _history = MutableStateFlow<List<HistorySample>>(emptyList())
    val history: StateFlow<List<HistorySample>> = _history
    private val historyDeque = ArrayDeque<HistorySample>()
    private val HISTORY_WINDOW_SEC = 12f

    /** Strokes recorded so far during the current take.  Updated as
     *  each stroke window closes.  The summary is built from this list
     *  on save. */
    private val _strokes = MutableStateFlow<List<BowStrokeResult>>(emptyList())
    val strokes: StateFlow<List<BowStrokeResult>> = _strokes

    /** Saved session id, observed by the fragment so it can navigate
     *  to the summary screen.  Null until save completes. */
    private val _savedSessionId = MutableStateFlow<String?>(null)
    val savedSessionId: StateFlow<String?> = _savedSessionId

    fun consumeSavedSession() { _savedSessionId.value = null }

    private var clockJob: Job? = null
    private var pumpJob: Job? = null
    private var saveJob: Job? = null
    private var startMs: Long = 0L
    private var countInSec: Float = 0f

    // Per-stroke accumulator — reset each time the bucket boundary is crossed.
    private var bucketIdx = -1
    private var bucketEvenSum = 0f
    private var bucketToneSum = 0f
    private var bucketCount = 0
    private var bucketPeakRms = 0f
    private var bucketStartSec = 0f
    private val bucketEarlyRmsBuf = ArrayDeque<Float>()  // first ~150ms — attack window
    private val bucketLateRmsBuf  = ArrayDeque<Float>()  // last  ~150ms — release window
    private val ATTACK_FRAMES = 6   // ~140ms at 43Hz
    private val RELEASE_FRAMES = 6

    fun start() {
        if (_state.value == State.PLAYING || _state.value == State.COUNT_IN) return
        // If we're in FINISHED → user wants a re-run; reset everything.
        resetAccumulators()
        _strokes.value = emptyList()
        _history.value = emptyList()
        historyDeque.clear()
        _savedSessionId.value = null
        bucketIdx = -1

        // Beat duration assumed = strokeSec / 4 for count-in (so 4 beats
        // ≈ one stroke's worth of pre-roll).  Keeps the metronome cue
        // proportional to how long the user is going to bow each stroke.
        val beatSec = drill.strokeSec / 4f
        countInSec = beatSec * drill.countInBeats
        startMs = SystemClock.elapsedRealtime()
        _elapsedSec.value = -countInSec
        _state.value = if (drill.countInBeats > 0) State.COUNT_IN else State.PLAYING
        _direction.value = BowDirection.DOWN
        _strokeIndex.value = if (_state.value == State.PLAYING) 0 else -1

        // Clock — drives state transitions + pacing UI even when the
        // analyser is silent (so the pacing bar doesn't freeze).
        clockJob = viewModelScope.launch(Dispatchers.Default) {
            while (_state.value == State.COUNT_IN || _state.value == State.PLAYING) {
                val now = (SystemClock.elapsedRealtime() - startMs) / 1000f - countInSec
                _elapsedSec.value = now
                if (_state.value == State.COUNT_IN && now >= 0f) {
                    _state.value = State.PLAYING
                    _strokeIndex.value = 0
                    bucketStartSec = 0f
                }
                if (_state.value == State.PLAYING) {
                    val idx = (now / drill.strokeSec).toInt()
                    if (idx != _strokeIndex.value) {
                        // We just crossed a bucket boundary.  Close the
                        // outgoing stroke (if any), bump the index, and
                        // flip the direction.
                        closeBucket(idx, finalNow = idx * drill.strokeSec)
                        if (idx >= drill.strokeTarget) {
                            _state.value = State.FINISHED
                            engine.let { /* engineJob is cancelled below */ }
                            break
                        }
                        _strokeIndex.value = idx
                        _direction.value = if (idx % 2 == 0) BowDirection.DOWN else BowDirection.UP
                        bucketStartSec = idx * drill.strokeSec
                    }
                }
                delay(33)
            }
            // Trainer ended — make sure the audio loop ends too and we
            // persist whatever strokes we managed to record.
            pumpJob?.cancel()
            saveCurrentTake()
        }

        // Pitch / metrics pump.
        pumpJob = viewModelScope.launch {
            engine.metricsFlow().collect { m ->
                val now = (SystemClock.elapsedRealtime() - startMs) / 1000f - countInSec

                // History strip.
                if (now >= -countInSec) {
                    historyDeque.addLast(HistorySample(now, m.amplitude, m.evenness, m.strokeOnset))
                    val cutoff = now - HISTORY_WINDOW_SEC
                    while (historyDeque.isNotEmpty() && historyDeque.first().tSec < cutoff) {
                        historyDeque.removeFirst()
                    }
                    _history.value = historyDeque.toList()
                }

                if (_state.value != State.PLAYING) return@collect
                if (m.isSilent) return@collect

                // Accumulate into the current bucket.
                bucketEvenSum += m.evenness
                bucketToneSum += m.toneQuality
                bucketPeakRms = maxOf(bucketPeakRms, m.amplitude)
                bucketCount++

                // Maintain rolling early/late buffers — these capture
                // the first and last ~140 ms of each stroke for
                // attack/release scoring.
                bucketEarlyRmsBuf.addLast(m.amplitude)
                if (bucketEarlyRmsBuf.size > ATTACK_FRAMES) bucketEarlyRmsBuf.removeFirst()
                bucketLateRmsBuf.addLast(m.amplitude)
                if (bucketLateRmsBuf.size > RELEASE_FRAMES) bucketLateRmsBuf.removeFirst()
                // Note: early buf "freezes" once we've passed the ATTACK
                // window — see closeBucket which uses whichever frames
                // fell into the first ATTACK_FRAMES of the stroke.
                // We re-do the early buffer cleanly each new bucket.
            }
        }
    }

    fun stop() {
        if (_state.value == State.IDLE || _state.value == State.FINISHED) return
        // Force immediate transition; clock job will tear down on its
        // next iteration.
        _state.value = State.FINISHED
        clockJob?.cancel()
        pumpJob?.cancel()
        saveCurrentTake()
    }

    override fun onCleared() {
        super.onCleared()
        clockJob?.cancel()
        pumpJob?.cancel()
    }

    // ── Internals ────────────────────────────────────────────────────

    private fun resetAccumulators() {
        bucketEvenSum = 0f; bucketToneSum = 0f; bucketCount = 0
        bucketPeakRms = 0f
        bucketEarlyRmsBuf.clear(); bucketLateRmsBuf.clear()
        bucketStartSec = 0f
    }

    /** Close the active stroke's accumulator into a [BowStrokeResult]
     *  and reset for the next one. */
    private fun closeBucket(nextIdx: Int, finalNow: Float) {
        val finishingIdx = _strokeIndex.value
        if (finishingIdx < 0 || bucketCount == 0) {
            // No data captured (e.g. the stroke was entirely silent).
            // Still emit a placeholder so the strokes list length matches
            // the strokes-played counter — the summary will treat it as
            // a missed stroke.
            if (finishingIdx >= 0) {
                _strokes.value = _strokes.value + emptyResult(finishingIdx)
            }
            resetAccumulators()
            return
        }
        val avgEven  = bucketEvenSum / bucketCount
        val avgTone  = bucketToneSum / bucketCount

        // Attack quality: how cleanly did the early window approach the
        // dynamic target?  Score 1.0 when the early-window peak ≈ target,
        // drops as the early peak under- or over-shoots.
        val targetRms = drill.dynamic.targetRms
        val earlyPeak = bucketEarlyRmsBuf.maxOrNull() ?: 0f
        val attackQuality = (1f - ((earlyPeak - targetRms).absoluteValue / targetRms))
            .coerceIn(0f, 1f)

        val latePeak = bucketLateRmsBuf.maxOrNull() ?: 0f
        // Release quality: did the late window taper smoothly?  We check
        // late-vs-overall peak — a clean release sits at 30–70 % of peak.
        val releaseRatio = if (bucketPeakRms > 0f) latePeak / bucketPeakRms else 0f
        val releaseQuality = when {
            releaseRatio in 0.30f..0.75f -> 1f
            releaseRatio < 0.30f         -> (releaseRatio / 0.30f).coerceIn(0f, 1f)  // dropped off too fast
            else                         -> (1f - (releaseRatio - 0.75f) / 0.25f).coerceIn(0f, 1f)
        }

        val dynAcc = (1f - ((bucketPeakRms - targetRms).absoluteValue / targetRms))
            .coerceIn(0f, 1f)

        val rating = BowRating.fromComponents(avgEven, attackQuality, releaseQuality, dynAcc)
        val direction = if (finishingIdx % 2 == 0) BowDirection.DOWN else BowDirection.UP

        _strokes.value = _strokes.value + BowStrokeResult(
            index           = finishingIdx,
            direction       = direction,
            durationSec     = drill.strokeSec,
            evenness        = avgEven,
            toneAvg         = avgTone,
            peakRms         = bucketPeakRms,
            attackQuality   = attackQuality,
            releaseQuality  = releaseQuality,
            dynamicAccuracy = dynAcc,
            rating          = rating
        )
        resetAccumulators()
    }

    private fun emptyResult(index: Int) = BowStrokeResult(
        index           = index,
        direction       = if (index % 2 == 0) BowDirection.DOWN else BowDirection.UP,
        durationSec     = drill.strokeSec,
        evenness        = 0f,
        toneAvg         = 0f,
        peakRms         = 0f,
        attackQuality   = 0f,
        releaseQuality  = 0f,
        dynamicAccuracy = 0f,
        rating          = BowRating.POOR
    )

    private fun saveCurrentTake() {
        if (_savedSessionId.value != null) return
        if (saveJob?.isActive == true) return
        // Close any in-flight bucket so the user gets credit for the
        // partial last stroke they were still on when stop() fired.
        if (_strokeIndex.value >= 0 && bucketCount > 0) {
            closeBucket(_strokeIndex.value + 1, finalNow = _elapsedSec.value)
        }
        val finalStrokes = _strokes.value
        val drillSpec = drill
        val elapsed = _elapsedSec.value.coerceAtLeast(0f).coerceAtMost(drill.totalDurationSec)
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val summary = BowScoring.summarize(drillSpec, finalStrokes)
                val session = BowSession(
                    sessionId    = UUID.randomUUID().toString(),
                    drill        = drillSpec,
                    startedAtMs  = System.currentTimeMillis() - (elapsed * 1000).toLong(),
                    durationSec  = elapsed,
                    strokes      = finalStrokes,
                    summary      = summary
                )
                sessionRepo.save(session)
                _savedSessionId.value = session.sessionId
            } catch (e: Exception) {
                android.util.Log.e("BowDrillVM", "Failed to save bow drill session", e)
            }
        }
    }
}
