package com.cellomusic.app.audio.vibrato

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Online vibrato analyzer.
 *
 * Consumes a stream of (timeSec, cents) pitch samples and — over a rolling
 * window — estimates three numbers that beginners (and, honestly, most
 * advanced players) want to see:
 *
 *   · rateHz     — oscillations per second.  Cello vibrato sits in the
 *                  4–7 Hz range; at the 10 Hz TunerEngine sample rate we
 *                  can resolve up to ~5 Hz cleanly and still get a usable
 *                  estimate up to ~7 Hz.  For higher rates we'd need to
 *                  raise ANALYSIS_RATE_HZ, but that's a later problem.
 *   · widthCents — half peak-to-peak excursion, i.e. the ± swing around
 *                  the target pitch.  Typical cello vibrato: ±15–40 cents.
 *   · regularity — 0..1, 1 = perfectly periodic.  Computed from the
 *                  coefficient of variation of half-cycle intervals.
 *
 * Also surfaces two beginner-diagnostic flags:
 *   · driftCents — the centerline's offset from 0 (the target note).
 *                  Non-zero means the student is rocking *off* the pitch
 *                  rather than *through* it.
 *   · symmetry   — 0..1, ratio of upward vs downward excursion.  1 = the
 *                  oscillation is symmetric about the centerline; <1
 *                  means it's lop-sided (the classic "only goes flat"
 *                  beginner mistake).
 *
 * The analyzer is deliberately stateless-per-call on [analyze]; call it
 * whenever you want the latest metrics and pass the ring buffer you're
 * maintaining upstream.  This keeps it unit-testable without mocking
 * time.
 */
class VibratoAnalyzer(
    /** Rolling window length in seconds.  ~2 s comfortably contains 8–14
     *  cycles at beginner vibrato rates, which is enough for a stable
     *  rate/width estimate without lagging the display. */
    val windowSec: Double = 2.0,
    /** Minimum excursion (cents) before we call it "vibrato" at all.
     *  Below this we report confidence=0 and let the UI show "—".  Picks
     *  up bona-fide intention without latching onto finger tremor. */
    val minWidthCents: Double = 5.0,
    /** Zero-crossing hysteresis as a fraction of peak amplitude.
     *  Prevents noise near the centerline from adding spurious crossings. */
    private val hysteresisFrac: Double = 0.25
) {

    data class Sample(val timeSec: Double, val cents: Double)

    data class Metrics(
        val rateHz: Double,        // 0 if confidence == 0
        val widthCents: Double,    // half peak-to-peak
        val regularity: Double,    // 0..1
        val symmetry: Double,      // 0..1  (1 = perfectly balanced)
        val driftCents: Double,    // centerline offset from target
        val confidence: Double     // 0..1  — gate for the rate/width numbers
    ) {
        companion object {
            val EMPTY = Metrics(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
    }

    /**
     * Compute metrics over the most recent samples whose timestamps fall
     * within `windowSec` of the newest sample.  Caller typically maintains
     * a bounded deque and just hands us the full thing.
     */
    fun analyze(samples: List<Sample>): Metrics {
        if (samples.size < 8) return Metrics.EMPTY

        val tEnd = samples.last().timeSec
        val tStart = tEnd - windowSec
        val win = samples.dropWhile { it.timeSec < tStart }
        if (win.size < 8) return Metrics.EMPTY

        // Centerline = simple mean of the window.  Good enough for the
        // beginner case where the player is trying to hold one pitch;
        // for a moving legato line we'd switch to a low-pass filter.
        val drift = win.sumOf { it.cents } / win.size
        val residual = win.map { it.cents - drift }

        // Peak-to-peak amplitude → width.
        val maxR = residual.max()
        val minR = residual.min()
        val peakToPeak = maxR - minR
        val width = peakToPeak / 2.0

        // If the swing is tiny, bail: no vibrato, no estimates.
        if (width < minWidthCents) {
            return Metrics(
                rateHz = 0.0,
                widthCents = width,
                regularity = 0.0,
                symmetry = 0.0,
                driftCents = drift,
                confidence = 0.0
            )
        }

        // Symmetry: how balanced are the up-excursions vs. down-excursions?
        // A perfect sine has mean |x+| / mean |x-| = 1.
        val upMean   = residual.filter { it > 0 }.let { if (it.isEmpty()) 0.0 else it.average() }
        val downMean = residual.filter { it < 0 }.let { if (it.isEmpty()) 0.0 else -it.average() }
        val symmetry = if (max(upMean, downMean) <= 0.0) 0.0
                       else minOf(upMean, downMean) / max(upMean, downMean)

        // Zero-crossings with hysteresis.  Linearly interpolate the
        // crossing time between bracketing samples for better rate
        // precision than the 100 ms sample grid alone would allow.
        val hys = width * hysteresisFrac
        val crossTimes = mutableListOf<Double>()
        var armedSign = 0     // +1 = last confirmed side was above, -1 = below
        for (i in residual.indices) {
            val v = residual[i]
            val side = when {
                v >  hys -> +1
                v < -hys -> -1
                else     ->  0
            }
            if (side == 0 || side == armedSign) continue
            if (armedSign != 0) {
                // Find the zero-crossing time by linear interp between
                // the previous sample and this one.  We want residual == 0.
                val pIdx = (i - 1).coerceAtLeast(0)
                val tA = win[pIdx].timeSec
                val vA = residual[pIdx]
                val tB = win[i].timeSec
                val vB = residual[i]
                val tCross = if (vB != vA) {
                    tA + (0.0 - vA) / (vB - vA) * (tB - tA)
                } else tB
                crossTimes.add(tCross)
            }
            armedSign = side
        }

        val duration = win.last().timeSec - win.first().timeSec
        val rate = if (crossTimes.size >= 2 && duration > 0)
            (crossTimes.size / 2.0) / duration
        else 0.0

        // Regularity from coefficient of variation of half-cycle intervals.
        val halfCycles = crossTimes.zipWithNext { a, b -> b - a }
        val regularity = if (halfCycles.size >= 3) {
            val m = halfCycles.average()
            val v = halfCycles.sumOf { (it - m) * (it - m) } / halfCycles.size
            val sd = sqrt(v)
            val cv = if (m > 0) sd / m else 1.0
            // Map CV: 0 → 1.0, 0.5 → 0.0.  Real vibrato rarely hits CV<0.05;
            // noisy beginners often run 0.3–0.6.
            (1.0 - (cv / 0.5)).coerceIn(0.0, 1.0)
        } else 0.0

        // Confidence ramps up with width (above the gate) and with having
        // enough crossings to trust the rate estimate.
        val widthConf = ((width - minWidthCents) / 15.0).coerceIn(0.0, 1.0)
        val cycleConf = (crossTimes.size / 8.0).coerceIn(0.0, 1.0)
        val confidence = widthConf * cycleConf

        return Metrics(
            rateHz = rate,
            widthCents = width,
            regularity = regularity,
            symmetry = symmetry,
            driftCents = drift,
            confidence = confidence
        )
    }

    /** Plain-language feedback for the current state.  One string at a
     *  time so the UI doesn't become a wall of diagnostics.  Ordered by
     *  priority: gate → drift → symmetry → regularity → rate → width. */
    fun feedback(metrics: Metrics, targetRateHz: Double, targetWidthCents: Double): String {
        if (metrics.confidence <= 0.0) return "Start rocking your finger gently"
        if (abs(metrics.driftCents) > 15) {
            return if (metrics.driftCents > 0) "Anchor the pitch — you're drifting sharp"
                   else                         "Anchor the pitch — you're drifting flat"
        }
        if (metrics.symmetry < 0.55)
            return "Rock through the pitch, not just one side"
        if (metrics.regularity < 0.4)
            return "Aim for a steadier pulse"
        val rateDelta = metrics.rateHz - targetRateHz
        if (abs(rateDelta) > 1.2)
            return if (rateDelta > 0) "Slow the pulse a little" else "Speed up the pulse a little"
        val widthDelta = metrics.widthCents - targetWidthCents
        if (abs(widthDelta) > targetWidthCents * 0.6)
            return if (widthDelta > 0) "Narrow the swing a touch" else "Widen the swing a touch"
        return "Nicely steady — keep it going"
    }
}
