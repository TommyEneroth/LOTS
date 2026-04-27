package com.cellomusic.app.ui.bow.view

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

/**
 * Rolling time-history strip for the Bow Coach.
 *
 * Two synchronised traces over a fixed-length window (default 10s):
 *   · Amplitude — drawn as a filled gold area against the baseline.
 *     Lets the student see attack envelopes, sustain shape, and
 *     bow-change dips at a glance.
 *   · Evenness — drawn as a thin ivory line across the upper band.
 *     The closer to the top the line sits, the steadier the tone.
 *
 * Each tick the fragment calls [push] with the latest sample.  The view
 * keeps an internal ring buffer sized to roughly [windowSec] × emit-rate
 * so we never grow unbounded.
 *
 * Stroke onsets are flagged as small gold pins along the bottom — gives
 * the student a visual count of bow changes and a sense of stroke
 * timing relative to the amplitude envelope.
 */
class BowHistoryView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val dp = context.resources.displayMetrics.density

    private var windowSec: Float = 10f
    /** Latest sample = (relSec, amplitude 0..1, evenness 0..1, isOnset). */
    private val samples = ArrayDeque<Sample>()
    private data class Sample(val tSec: Float, val amp: Float, val even: Float, val onset: Boolean)
    /** Wall-clock anchor used to translate absolute timestamps into the
     *  rolling -windowSec..0 axis. */
    private var nowSec: Float = 0f

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#140A05")  // very dark oak
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#3C2010")
        strokeWidth = 1f * dp
    }
    private val centerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#8A6E2A")  // antique_gold_dim
        strokeWidth = 1.2f * dp
    }
    private val ampFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#80C9A84C")   // antique_gold @ 50 % alpha
    }
    private val ampStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#C9A84C")
        strokeWidth = 1.5f * dp
    }
    private val evenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#F4E4C1")  // aged_ivory
        strokeWidth = 2f * dp
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val onsetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#D4A42A")  // brass
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C8B89A")  // aged_ivory_dim
        textSize = 10f * dp
        textAlign = Paint.Align.LEFT
    }

    /** Push a new sample at the given wall-clock second.  The view keeps
     *  only the last [windowSec] seconds; older samples are dropped.   */
    fun push(tSec: Float, amplitude: Float, evenness: Float, strokeOnset: Boolean) {
        nowSec = tSec
        samples.addLast(Sample(tSec, amplitude.coerceIn(0f, 1f), evenness.coerceIn(0f, 1f), strokeOnset))
        val cutoff = tSec - windowSec
        while (samples.isNotEmpty() && samples.first().tSec < cutoff) samples.removeFirst()
        invalidate()
    }

    /** Wipe the buffer — called on Stop and on drill restart. */
    fun reset() {
        samples.clear()
        nowSec = 0f
        invalidate()
    }

    /** Change the displayed window length (default 10s). */
    fun setWindowSec(seconds: Float) {
        windowSec = seconds.coerceAtLeast(2f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padL = 28f * dp
        val padR = 12f * dp
        val padT = 10f * dp
        val padB = 18f * dp
        val plotW = w - padL - padR
        val plotH = h - padT - padB
        val baseY = padT + plotH

        canvas.drawRoundRect(0f, 0f, w, h, 6f * dp, 6f * dp, bgPaint)

        // Vertical gridlines every 1 second — gives a reading of "how
        // long was that stroke" without an explicit scale label.
        var t = 0f
        while (t <= windowSec) {
            val x = padL + (1f - t / windowSec) * plotW
            canvas.drawLine(x, padT, x, baseY, gridPaint)
            t += 1f
        }
        // Horizontal half-line — the visual midpoint of the amplitude
        // envelope.  Helps spot whether amplitude is hovering low /
        // mid / high without staring at the actual numbers.
        canvas.drawLine(padL, padT + plotH * 0.5f, padL + plotW, padT + plotH * 0.5f, gridPaint)

        if (samples.isEmpty()) {
            labelPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("waiting for sound…", padL + plotW / 2f, padT + plotH / 2f, labelPaint)
            labelPaint.textAlign = Paint.Align.LEFT
        } else {
            // ── Amplitude envelope (filled area against the baseline) ──
            // We treat amplitude 1.0 as the top of the plot, but most
            // playing sits in the lower 30 % of normalised RMS, so visually
            // boost by a fixed gain (×3) for legibility — the same scale
            // the existing volume readout in the fragment uses.
            val ampGain = 3f
            val areaPath = Path()
            val linePath = Path()
            var first = true
            for (s in samples) {
                val tRel = -(nowSec - s.tSec).coerceAtLeast(0f)   // -windowSec..0
                val x = padL + (1f - (-tRel / windowSec).coerceIn(0f, 1f)) * plotW
                val ampFraction = (s.amp * ampGain).coerceIn(0f, 1f)
                val yAmp = baseY - ampFraction * plotH
                if (first) {
                    areaPath.moveTo(x, baseY)
                    areaPath.lineTo(x, yAmp)
                    linePath.moveTo(x, yAmp)
                    first = false
                } else {
                    areaPath.lineTo(x, yAmp)
                    linePath.lineTo(x, yAmp)
                }
            }
            // Close the area back down to the baseline at the right edge.
            val lastX = padL + plotW
            areaPath.lineTo(lastX, baseY)
            areaPath.close()
            canvas.drawPath(areaPath, ampFillPaint)
            canvas.drawPath(linePath, ampStrokePaint)

            // ── Evenness line (ivory) — sits across the upper band so it
            //    doesn't fight the amplitude fill for visual space. ──
            val evenPath = Path()
            var firstE = true
            for (s in samples) {
                val tRel = -(nowSec - s.tSec).coerceAtLeast(0f)
                val x = padL + (1f - (-tRel / windowSec).coerceIn(0f, 1f)) * plotW
                // Map evenness 0..1 to the top 50 % of the plot.
                val yEven = padT + (1f - s.even) * plotH * 0.45f
                if (firstE) { evenPath.moveTo(x, yEven); firstE = false }
                else        evenPath.lineTo(x, yEven)
            }
            canvas.drawPath(evenPath, evenPaint)

            // ── Stroke-onset pins along the bottom ──
            for (s in samples) {
                if (!s.onset) continue
                val tRel = -(nowSec - s.tSec).coerceAtLeast(0f)
                val x = padL + (1f - (-tRel / windowSec).coerceIn(0f, 1f)) * plotW
                canvas.drawRect(x - 1f * dp, baseY - 4f * dp, x + 1f * dp, baseY, onsetPaint)
            }
        }

        // Y-axis label for the evenness band ("100 %" near top, "0" at
        // the centerline).
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("even", padL - 4f * dp, padT + 8f * dp, labelPaint)
        canvas.drawText("amp",  padL - 4f * dp, baseY - 4f * dp, labelPaint)
        labelPaint.textAlign = Paint.Align.LEFT

        // Time axis hint at the bottom.
        val leftLabel = "-${windowSec.toInt()}s"
        canvas.drawText(leftLabel, padL, h - 4f * dp, labelPaint)
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("now", padL + plotW, h - 4f * dp, labelPaint)
        labelPaint.textAlign = Paint.Align.LEFT
    }
}
