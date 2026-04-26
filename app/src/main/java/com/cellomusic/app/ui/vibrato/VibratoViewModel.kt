package com.cellomusic.app.ui.vibrato

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cellomusic.app.audio.tuner.TunerEngine
import com.cellomusic.app.audio.vibrato.VibratoAnalyzer
import com.cellomusic.app.audio.vibrato.VibratoCurriculum
import com.cellomusic.app.audio.vibrato.VibratoExercise
import com.cellomusic.app.audio.vibrato.VibratoPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Holds the live state of a vibrato-training session.
 *
 * Responsibilities (in order of importance):
 *   1. Drive the TunerEngine pitch flow and stash samples in a rolling
 *      window keyed by monotonic time.
 *   2. Rebuild [VibratoAnalyzer.Metrics] on every new pitch sample.
 *   3. Track "seconds on target" so the step can auto-pass.
 *   4. Optionally play a drone reference tone for the current step's
 *      target note.
 *
 * UI state is exposed as StateFlows so the Fragment can just `collect`.
 */
class VibratoViewModel(application: Application) : AndroidViewModel(application) {

    // Engine and analyzer are recreated on every start() so they pick up
    // the current Settings values.  Defaults here are only used before
    // the first start (and as a safe fallback if prefs are ever missing).
    private var tuner: TunerEngine = TunerEngine()
    private var analyzer: VibratoAnalyzer = VibratoAnalyzer()

    // ── Public state ────────────────────────────────────────────────

    private val _exercise = MutableStateFlow(VibratoCurriculum.STEPS.first())
    val exercise: StateFlow<VibratoExercise> = _exercise

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning

    private val _metrics = MutableStateFlow(VibratoAnalyzer.Metrics.EMPTY)
    val metrics: StateFlow<VibratoAnalyzer.Metrics> = _metrics

    /** Relative-time pitch trace for the oscilloscope view.  Values are
     *  residual cents (target-relative), paired with (newest-relative)
     *  seconds in [-windowSec, 0].  Only the last `windowSec` seconds
     *  are kept — older samples are trimmed on each update. */
    private val _trace = MutableStateFlow<List<Pair<Float, Float>>>(emptyList())
    val trace: StateFlow<List<Pair<Float, Float>>> = _trace

    /** Seconds continuously on-target (rate + width within tolerance,
     *  symmetry decent).  Resets to 0 the moment the student slips. */
    private val _holdSeconds = MutableStateFlow(0f)
    val holdSeconds: StateFlow<Float> = _holdSeconds

    private val _feedback = MutableStateFlow("Tap Start and begin rocking gently")
    val feedback: StateFlow<String> = _feedback

    private val _passed = MutableStateFlow(false)
    val passed: StateFlow<Boolean> = _passed

    private val _droneOn = MutableStateFlow(false)
    val droneOn: StateFlow<Boolean> = _droneOn

    /** Current analyzer window in seconds, exposed so the oscilloscope
     *  view's X-axis can match.  Updated at each [start]. */
    private val _windowSecFlow = MutableStateFlow(VibratoPrefs.DEFAULT_WINDOW_SEC)
    val windowSecFlow: StateFlow<Float> = _windowSecFlow

    // ── Internals ───────────────────────────────────────────────────

    private val samples = ArrayDeque<VibratoAnalyzer.Sample>()
    // Mirrors analyzer.windowSec.  Updated in start() when we rebuild the
    // analyzer from the current Settings values, so the trim horizon and
    // the oscilloscope X-axis stay in sync.
    private var windowSec: Double = analyzer.windowSec
    private var sessionStartNs = 0L
    private var tunerJob: Job? = null
    private var droneJob: Job? = null
    private var droneTrack: AudioTrack? = null
    private var droneRunning = false

    // Track "on-target" state for the hold timer.
    private var lastOnTargetTimeSec = -1.0
    private var onTargetAccum = 0.0

    fun selectExercise(id: String) {
        VibratoCurriculum.byId(id)?.let {
            _exercise.value = it
            // Resetting lets the student switch steps without carrying a
            // stale "passed" flag over.
            _holdSeconds.value = 0f
            _passed.value = false
            lastOnTargetTimeSec = -1.0
            onTargetAccum = 0.0
            // If the drone is playing, re-start it on the new note.
            if (droneRunning) {
                stopDrone()
                startDrone()
            }
        }
    }

    fun toggleDrone() { if (droneRunning) stopDrone() else startDrone() }

    fun start() {
        if (_isRunning.value) return
        // Pick up whatever the user currently has configured in Settings.
        // Rebuilding both engine and analyzer is the simplest way to
        // propagate constructor-time parameters without a callback tangle.
        val ctx = getApplication<Application>().applicationContext
        val rateHz = VibratoPrefs.getAnalysisRateHz(ctx)
        val winSec = VibratoPrefs.getWindowSec(ctx).toDouble()
        tuner = TunerEngine(analysisRateHz = rateHz)
        analyzer = VibratoAnalyzer(windowSec = winSec)
        windowSec = winSec
        _windowSecFlow.value = winSec.toFloat()

        _isRunning.value = true
        sessionStartNs = System.nanoTime()
        samples.clear()
        _trace.value = emptyList()
        _metrics.value = VibratoAnalyzer.Metrics.EMPTY
        _holdSeconds.value = 0f
        _passed.value = false
        lastOnTargetTimeSec = -1.0
        onTargetAccum = 0.0
        _feedback.value = "Listening — play a steady note and start rocking"

        tunerJob = viewModelScope.launch(Dispatchers.Default) {
            tuner.pitchFlow().collect { pr ->
                if (pr == null) return@collect
                val t = (System.nanoTime() - sessionStartNs) / 1e9
                // Use the cents-offset from the *nearest* open string as
                // the pitch axis.  Because the student can play any note,
                // this will have big absolute values — but the analyzer
                // centers the window by its own mean, so only the
                // oscillation matters, not the absolute value.
                samples.addLast(VibratoAnalyzer.Sample(t, pr.centsOffset.toDouble()))
                // Trim: keep only `windowSec + a little` of history.
                val cutoff = t - (windowSec + 0.5)
                while (samples.isNotEmpty() && samples.first().timeSec < cutoff) {
                    samples.removeFirst()
                }
                updateDerivedState(t)
            }
        }
    }

    fun stop() {
        tuner.stop()
        tunerJob?.cancel(); tunerJob = null
        _isRunning.value = false
        stopDrone()
    }

    override fun onCleared() {
        super.onCleared()
        stop()
    }

    // ── Drone synthesis (cello-like overtone stack, reused pattern) ─

    private fun startDrone() {
        val ex = _exercise.value
        val note = ex.droneNote ?: return
        droneRunning = true
        _droneOn.value = true

        val sampleRate = 44100
        val bufSize = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setBufferSizeInBytes(bufSize * 4)
            .setTransferMode(AudioTrack.MODE_STREAM).build()
        track.setVolume(0.6f)
        track.play()
        droneTrack = track

        droneJob = viewModelScope.launch(Dispatchers.IO) {
            val chunk = FloatArray(bufSize / 4)
            var phase = 0.0
            val omega = 2.0 * PI * note.frequencyHz / sampleRate
            while (droneRunning) {
                for (i in chunk.indices) {
                    // Same overtone stack as the Drone screen so the
                    // timbre feels consistent across tools.
                    chunk[i] = (sin(phase)     * 0.45 +
                                sin(2 * phase) * 0.25 +
                                sin(3 * phase) * 0.15 +
                                sin(4 * phase) * 0.08 +
                                sin(5 * phase) * 0.04 +
                                sin(6 * phase) * 0.02 +
                                sin(7 * phase) * 0.01).toFloat()
                    phase += omega
                    if (phase > 2 * PI) phase -= 2 * PI
                }
                track.write(chunk, 0, chunk.size, AudioTrack.WRITE_BLOCKING)
            }
        }
    }

    private fun stopDrone() {
        droneRunning = false
        _droneOn.value = false
        droneJob?.cancel(); droneJob = null
        droneTrack?.stop(); droneTrack?.release(); droneTrack = null
    }

    // ── Derived state updates ───────────────────────────────────────

    private fun updateDerivedState(nowSec: Double) {
        val snapshot = samples.toList()
        val m = analyzer.analyze(snapshot)
        _metrics.value = m

        val ex = _exercise.value

        // Build the trace: residual cents vs. relative time, newest at 0.
        val newest = snapshot.last().timeSec
        val drift = m.driftCents
        _trace.value = snapshot.map {
            ((it.timeSec - newest).toFloat()) to ((it.cents - drift).toFloat())
        }

        // Feedback + on-target check.
        _feedback.value = analyzer.feedback(m, ex.targetRateHz, ex.targetWidthCents)

        val onTarget = m.confidence > 0.3 &&
                abs(m.rateHz - ex.targetRateHz) <= ex.rateToleranceHz &&
                abs(m.widthCents - ex.targetWidthCents) <= ex.widthToleranceCents &&
                m.symmetry >= 0.55 &&
                m.regularity >= 0.35

        if (onTarget) {
            if (lastOnTargetTimeSec < 0) lastOnTargetTimeSec = nowSec
            onTargetAccum = nowSec - lastOnTargetTimeSec
        } else {
            lastOnTargetTimeSec = -1.0
            onTargetAccum = 0.0
        }
        _holdSeconds.value = onTargetAccum.toFloat()

        if (!_passed.value && onTargetAccum >= ex.holdSeconds) {
            _passed.value = true
        }
    }
}
