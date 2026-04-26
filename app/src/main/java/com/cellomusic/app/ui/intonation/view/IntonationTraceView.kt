package com.cellomusic.app.ui.intonation.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.cellomusic.app.audio.intonation.IntonationAligner
import com.cellomusic.app.audio.intonation.IntonationTrainer
import kotlin.math.max
import kotlin.math.min

/**
 * Rolling pitch trace, rendered in the dark-oak palette.
 *
 * Layout:
 *   · X axis = time, with a fixed window centred on the current playhead
 *     (default ±2 s).  Past on the left, future on the right.
 *   · Y axis = absolute cents *deviation* from the expected pitch.  ±50
 *     cents fits the typical "off but recoverable" range; bigger
 *     excursions are clipped to the edges with a small triangle to flag
 *     it without rescaling the whole view.
 *   · The expected-note ribbon is drawn as horizontal coloured bars on
 *     the centerline — green for in-tune, yellow/red for already-rated
 *     bins behind the playhead — so the student can see at a glance
 *     which notes were rough.
 *
 * Like [com.cellomusic.app.ui.vibrato.view.VibratoOscilloscopeView] this
 * is a pure View: it takes data via setters, [invalidate]s on change,
 * and never holds references to coroutines or live data.
 */
class IntonationTraceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val dp = context.resources.displayMetrics.density

    private var windowSec: Float = 4f       // total window: 4 seconds (-2 .. +2)
    private val yRangeCents: Float = 60f

    private var nowSec: Float = 0f
    private var timeline: List<IntonationAligner.ExpectedNote> = emptyList()
    private var trace: List<Pair<Float, Float>> = emptyList()  // (timeSec, cents)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#140A05")
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#3C2010")
        strokeWidth = 1f * dp
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#8A6E2A")
        strokeWidth = 1.5f * dp
    }
    private val playheadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#C9A84C")
        strokeWidth = 2f * dp
    }
    private val tracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#F4E4C1")
        strokeWidth = 2.5f * dp
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C8B89A")
        textSize = 10f * dp
        textAlign = Paint.Align.LEFT
    }
    private val noteFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val noteLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1C0E07")
        textSize = 10f * dp
        textAlign = Paint.Align.CENTER
    }
    private val targetBandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#222E7D32")  // tuner_green @ low alpha
    }
    private val outOfBandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#80F4E4C1")
        strokeWidth = 1f * dp
        pathEffect = DashPathEffect(floatArrayOf(4f * dp, 4f * dp), 0f)
    }

    fun setTimeline(timeline: List<IntonationAligner.ExpectedNote>) {
        this.timeline = timeline
        invalidate()
    }

    /** Update the playhead and trace.  `trace` is a deque of recent
     *  (time, cents) pairs; the view will trim to its visible window. */
    fun setNow(nowSec: Float, trace: List<Pair<Float, Float>>) {
        this.nowSec = nowSec
        this.trace = trace
        invalidate()
    }

    fun setWindowSec(seconds: Float) {
        this.windowSec = seconds.coerceAtLeast(2f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padL = 30f * dp
        val padR = 12f * dp
        val padT = 12f * dp
        val padB = 22f * dp
        val plotW = w - padL - padR
        val plotH = h - padT - padB
        val cy = padT + plotH / 2f

        // Background.
        canvas.drawRoundRect(0f, 0f, w, h, 6f * dp, 6f * dp, bgPaint)

        val tStart = nowSec - windowSec / 2f
        val tEnd = nowSec + windowSec / 2f

        // ±10 cent in-tune band.
        val bandPx = (10f / yRangeCents) * (plotH / 2f)
        canvas.drawRect(padL, cy - bandPx, padL + plotW, cy + bandPx, targetBandPaint)

        // Y grid: lines at ±20, ±40 cents.
        for (g in listOf(-40, -20, 20, 40)) {
            val y = cy - (g / yRangeCents) * (plotH / 2f)
            canvas.drawLine(padL, y, padL + plotW, y, gridPaint)
            labelPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("$g", padL - 4f * dp, y + 3f * dp, labelPaint)
        }
        labelPaint.textAlign = Paint.Align.LEFT

        // Centerline (0 cents).
        canvas.drawLine(padL, cy, padL + plotW, cy, centerPaint)

        // Expected-note ribbon — render any bins whose [startSec, endSec)
        // overlaps the visible window.  Draw fills behind the trace so
        // they don't obscure the player's pitch line.
        val ribbonH = 14f * dp
        val ribbonTop = cy - ribbonH / 2f
        for (en in timeline) {
            if (en.endSec < tStart || en.startSec > tEnd) continue
            if (en.isRest) continue
            val xA = padL + ((en.startSec - tStart) / windowSec) * plotW
            val xB = padL + ((en.endSec - tStart) / windowSec) * plotW
            val left = max(xA, padL)
            val right = min(xB, padL + plotW)
            // Past bins fade slightly so the upcoming bins read as "next".
            val alpha = if (en.endSec < nowSec) 110 else 220
            noteFillPaint.color = Color.argb(alpha,
                0xC9.toInt(), 0xA8.toInt(), 0x4C.toInt())
            canvas.drawRect(left, ribbonTop, right, ribbonTop + ribbonH, noteFillPaint)
            // Note label, drawn only if there's room.
            if ((right - left) > 14f * dp) {
                canvas.drawText(en.label, (left + right) / 2f, ribbonTop + ribbonH - 3f * dp, noteLabelPaint)
            }
        }

        // Player's pitch trace.
        if (trace.size >= 2) {
            val path = Path()
            var started = false
            for ((t, cents) in trace) {
                if (t < tStart - 0.1f || t > tEnd + 0.1f) continue
                if (cents.isNaN()) {
                    started = false
                    continue
                }
                val clipped = cents.coerceIn(-yRangeCents, yRangeCents)
                val x = padL + ((t - tStart) / windowSec) * plotW
                val y = cy - (clipped / yRangeCents) * (plotH / 2f)
                if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
            }
            canvas.drawPath(path, tracePaint)
        }

        // Playhead.
        val xNow = padL + ((nowSec - tStart) / windowSec) * plotW
        canvas.drawLine(xNow, padT, xNow, padT + plotH, playheadPaint)

        // Future-zone hatched edge to read as "what's coming".
        canvas.drawLine(xNow, padT, padL + plotW, padT, outOfBandPaint)
        canvas.drawLine(xNow, padT + plotH, padL + plotW, padT + plotH, outOfBandPaint)

        // Axis labels.
        canvas.drawText("-%.1fs".format(windowSec / 2f), padL, h - 4f * dp, labelPaint)
        labelPaint.textAlign = Paint.Align.CENTER
        canvas.drawText("now", padL + plotW / 2f, h - 4f * dp, labelPaint)
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("+%.1fs".format(windowSec / 2f), padL + plotW, h - 4f * dp, labelPaint)
        labelPaint.textAlign = Paint.Align.LEFT
    }
}
