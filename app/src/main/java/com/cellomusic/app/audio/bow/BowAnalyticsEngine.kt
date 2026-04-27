package com.cellomusic.app.audio.bow

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.jtransforms.fft.FloatFFT_1D
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Captures microphone audio and emits [BowMetrics] at ~43 Hz
 * (HOP=1024 samples / 44100 Hz).
 *
 * Bow technique is read from three streams of evidence:
 *
 *   · **RMS amplitude** — overall loudness.  Very low → under-bowed
 *     (too little contact / speed); very high → loud, possibly forced.
 *   · **Spectral Centroid** — the "centre of mass" of the magnitude
 *     spectrum.  High SC + moderate amplitude = lots of high-frequency
 *     noise = over-bowed (scratchy) tone.
 *   · **Tone evenness** — coefficient of variation σ(RMS)/μ(RMS) over
 *     a rolling 1.5s window.  This is the metric teachers actually
 *     grade long-tone practice on: how steady is the sound?  Low CV
 *     (≈ 0.04) means a near-perfectly even tone; high CV (≥ 0.25)
 *     means a wobbly, surging stroke.
 *
 * Stroke-onset detection sits alongside the per-frame metrics: the
 * smoothed amplitude envelope is watched for sharp re-attacks (current
 * RMS > 1.5× the EMA, with a 150 ms refractory window).  Drill mode
 * uses these onset events to slice the audio stream into per-stroke
 * segments and grade each one independently.
 *
 * Outputs:
 *   · pressureScore: -1.0 = far too light, 0.0 = ideal, +1.0 = too heavy
 *   · toneQuality: 0.0 = poor, 1.0 = excellent (1 - |pressureScore|)
 *   · evenness: 0.0 = very uneven, 1.0 = rock-steady tone
 *   · evennessCV: raw σ/μ value backing `evenness` (for diagnostic use)
 *   · strokeOnset: true on the single frame a new stroke is detected
 */
class BowAnalyticsEngine {

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val FFT_SIZE = 2048
        private const val HOP = 1024
        // Spectral centroid thresholds (normalised 0–1 relative to Nyquist)
        private const val SC_IDEAL_MAX = 0.18f   // below this = clean tone
        private const val SC_HEAVY_THRESH = 0.30f // above this = over-bowed
        // RMS thresholds (normalised 0–1 for 16-bit PCM)
        private const val RMS_SILENT = 0.008f
        private const val RMS_LIGHT = 0.035f

        // Evenness window — number of frames covered by the rolling RMS
        // buffer.  At HOP=1024 / 44.1 kHz we emit ~43 frames/s, so 64
        // frames ≈ 1.5 s of recent audio.
        private const val EVENNESS_WINDOW = 64
        // Sensitivity: a CV of 0.20 (20 % variation) maps to evenness 0.
        // Beginner students typically sit at 0.10–0.25 on long tones;
        // advanced players reach < 0.05.
        private const val EVENNESS_CV_FOR_ZERO = 0.20f

        // Stroke detection — current RMS must exceed
        // ATTACK_RATIO * smoothedRMS to fire, with a refractory window
        // of REFRACTORY_FRAMES between consecutive onsets.  ~6 frames at
        // 43 Hz = 140 ms — suppresses double-counting an attack while
        // still catching fast détaché.
        private const val ATTACK_RATIO = 1.5f
        private const val REFRACTORY_FRAMES = 6
        private const val ENVELOPE_ALPHA = 0.10f
    }

    data class BowMetrics(
        val pressureScore: Float,   // -1..+1; 0 = ideal
        val toneQuality: Float,     // 0..1
        val amplitude: Float,       // 0..1 normalised RMS
        val evenness: Float,        // 0..1; 1 = rock-steady
        val evennessCV: Float,      // raw σ/μ (for diagnostics)
        val strokeOnset: Boolean,   // true on the frame a new stroke begins
        val isSilent: Boolean
    )

    private val fft = FloatFFT_1D(FFT_SIZE.toLong())
    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5f * (1.0 - Math.cos(2.0 * Math.PI * i / (FFT_SIZE - 1)))).toFloat()
    }

    fun metricsFlow(): Flow<BowMetrics> = flow {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return@flow   // device cannot honour this config
        val bufSize = maxOf(minBuf, HOP * 4)
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, bufSize
        )
        // If construction failed (permission missing, hardware unavailable) we
        // must NOT call startRecording — that throws IllegalStateException and
        // used to crash the fragment.  Bail quietly instead; the VM will just
        // keep isRunning=true but emit nothing, and the fragment's Stop still
        // works to clear state.
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return@flow
        }
        record.startRecording()

        val pcm16 = ShortArray(HOP)
        val ringBuf = FloatArray(FFT_SIZE)
        var ringPos = 0

        // Rolling RMS buffer for the evenness CV calculation.  Plain
        // circular array — we only need mean & std of the last N values.
        val rmsRing = FloatArray(EVENNESS_WINDOW)
        var rmsRingPos = 0
        var rmsRingFilled = 0

        // Stroke detection envelope state.
        var smoothedRms = 0f
        var refractory = 0

        try {
            while (true) {
                // Cooperatively yield cancellation so stop() ends the loop
                // promptly rather than waiting for another mic read.
                currentCoroutineContext().ensureActive()

                val read = record.read(pcm16, 0, HOP)
                // Negative values are AudioRecord error codes (ERROR,
                // ERROR_BAD_VALUE, ERROR_INVALID_OPERATION, ERROR_DEAD_OBJECT).
                // Spinning on `continue` used to peg the CPU without ever
                // recovering — break out instead so the fragment can restart.
                if (read < 0) break
                if (read == 0) continue

                // Fill ring buffer
                for (i in 0 until read) {
                    ringBuf[ringPos % FFT_SIZE] = pcm16[i] / 32768f
                    ringPos++
                }

                // Build windowed frame (oldest → newest from ring)
                val frame = FloatArray(FFT_SIZE * 2) // interleaved real/imag for JTransforms
                val offset = ringPos % FFT_SIZE
                for (i in 0 until FFT_SIZE) {
                    frame[i] = ringBuf[(offset + i) % FFT_SIZE] * hannWindow[i]
                }

                fft.realForward(frame)

                // RMS from raw PCm16
                var sumSq = 0.0
                for (s in pcm16) sumSq += (s / 32768.0) * (s / 32768.0)
                val rms = sqrt(sumSq / read).toFloat()

                // Spectral centroid from magnitude spectrum
                var weightedSum = 0.0
                var magSum = 0.0
                val halfN = FFT_SIZE / 2
                for (k in 1 until halfN) {
                    val re = frame[k * 2]
                    val im = frame[k * 2 + 1]
                    val mag = sqrt((re * re + im * im).toDouble())
                    weightedSum += k * mag
                    magSum += mag
                }
                val scNorm = if (magSum > 0.0) (weightedSum / magSum / halfN).toFloat() else 0f

                // ── Evenness window update ─────────────────────────────
                rmsRing[rmsRingPos] = rms
                rmsRingPos = (rmsRingPos + 1) % EVENNESS_WINDOW
                if (rmsRingFilled < EVENNESS_WINDOW) rmsRingFilled++

                val (evenness, cv) = computeEvenness(rmsRing, rmsRingFilled)

                // ── Envelope + stroke onset ────────────────────────────
                // Exponential moving average of RMS — smooth enough that
                // attack spikes ride above it, slow enough that a fade
                // doesn't trick us into thinking we just had an onset.
                smoothedRms = if (smoothedRms == 0f) rms
                              else ENVELOPE_ALPHA * rms + (1f - ENVELOPE_ALPHA) * smoothedRms

                val onset = refractory == 0 &&
                            rms > RMS_LIGHT * 0.6f &&
                            smoothedRms > 0f &&
                            rms > smoothedRms * ATTACK_RATIO
                if (onset) refractory = REFRACTORY_FRAMES
                if (refractory > 0) refractory--

                // Classify
                val isSilent = rms < RMS_SILENT
                val pressureScore: Float
                val toneQuality: Float

                when {
                    isSilent -> {
                        pressureScore = 0f
                        toneQuality = 0f
                    }
                    rms < RMS_LIGHT -> {
                        // Under-bowed: not enough contact / speed
                        val depth = 1f - (rms / RMS_LIGHT)
                        pressureScore = -depth.coerceIn(0f, 1f)
                        toneQuality = (1f - depth * 0.8f).coerceIn(0f, 1f)
                    }
                    scNorm > SC_HEAVY_THRESH -> {
                        // Over-bowed: high-frequency noise
                        val depth = ((scNorm - SC_HEAVY_THRESH) / (1f - SC_HEAVY_THRESH)).coerceIn(0f, 1f)
                        pressureScore = depth
                        toneQuality = (1f - depth * 0.9f).coerceIn(0f, 1f)
                    }
                    else -> {
                        // Ideal zone — small residual based on SC distance from centre
                        val centre = (SC_IDEAL_MAX + SC_HEAVY_THRESH) / 2f
                        val dev = (scNorm - centre) / (SC_HEAVY_THRESH - SC_IDEAL_MAX)
                        pressureScore = dev.coerceIn(-0.4f, 0.4f)
                        toneQuality = (1f - abs(pressureScore) * 0.5f).coerceIn(0f, 1f)
                    }
                }

                emit(BowMetrics(
                    pressureScore = pressureScore,
                    toneQuality   = toneQuality,
                    amplitude     = rms.coerceIn(0f, 1f),
                    evenness      = evenness,
                    evennessCV    = cv,
                    strokeOnset   = onset && !isSilent,
                    isSilent      = isSilent
                ))
            }
        } finally {
            // Guard against stop()/release() throwing when the recorder is
            // already uninitialised (happens when startRecording failed
            // earlier in the same process).
            try { record.stop() } catch (_: IllegalStateException) {}
            record.release()
        }
    }
        // CRITICAL: move the entire mic-read + FFT loop off Main.  Without
        // flowOn, the flow body runs on the collector's dispatcher, which is
        // viewModelScope's Main.immediate — blocking AudioRecord.read() on
        // Main freezes the UI the moment Start is pressed.
        .flowOn(Dispatchers.IO)

    /**
     * Coefficient of variation of the rolling RMS buffer, mapped to
     * a 0..1 evenness score.  Returns (evenness, rawCV).
     *
     * Only counts the buffer as meaningful once at least half full —
     * before that the CV is dominated by start-of-stream noise and
     * would otherwise flash a misleading "0% even" on every Start.
     * Returns (0, 0) until then.
     */
    private fun computeEvenness(buf: FloatArray, filled: Int): Pair<Float, Float> {
        if (filled < EVENNESS_WINDOW / 2) return 0f to 0f
        var sum = 0f
        for (i in 0 until filled) sum += buf[i]
        val mean = sum / filled
        if (mean < RMS_SILENT) return 0f to 0f   // ignore silence
        var sqSum = 0f
        for (i in 0 until filled) {
            val d = buf[i] - mean
            sqSum += d * d
        }
        val sd = sqrt((sqSum / filled).toDouble()).toFloat()
        val cv = sd / mean
        // Map CV → evenness: 0.0 → 1.0 (perfect), 0.20+ → 0.0 (poor).
        val evenness = (1f - (cv / EVENNESS_CV_FOR_ZERO)).coerceIn(0f, 1f)
        return evenness to cv
    }
}
