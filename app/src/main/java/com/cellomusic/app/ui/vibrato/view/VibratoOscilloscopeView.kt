package com.cellomusic.app.ui.vibrato.view

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/**
 * Rolling oscilloscope: time on X (newest on the right), cents deviation
 * from the player's own centerline on Y, and a ghost target sine overlay
 * showing the step's goal rate & width.
 *
 * Deliberately barebones — no interaction, no animations beyond the
 * invalidate-on-setTrace tick.  The point is legibility at a glance.
 */
class VibratoOscilloscopeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val dp = context.resources.displayMetrics.density

    // Axis scale.  Fixed so visual width == real width; cleaner than
    // auto-scaling, which makes "wide" and "narrow" look the same.
    private var windowSec: Float = 2.0f
    private var yRangeCents: Float = 50f

    private var trace: List<Pair<Float, Float>> = emptyList()   // (relSec, cents)
    private var targetRateHz: Float = 5f
    private var targetWidthCents: Float = 20f
    private var targetBandCents: Float = 10f                    // shaded band shown on Y axis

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
        strokeWidth = 1.5f * dp
    }
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#223030A0")  // muted blue, low alpha
    }
    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#80C9A84C")  // gold, half alpha
        strokeWidth = 2f * dp
        pathEffect = DashPathEffect(floatArrayOf(6f * dp, 4f * dp), 0f)
    }
    private val tracePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#F4E4C1")  // aged_ivory
        strokeWidth = 2.5f * dp
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C8B89A")
        textSize = 10f * dp
        textAlign = Paint.Align.LEFT
    }

    fun setTrace(trace: List<Pair<Float, Float>>) {
        this.trace = trace
        invalidate()
    }

    /** Caller sets these when the exercise changes. */
    fun setTarget(rateHz: Float, widthCents: Float, bandCents: Float) {
        this.targetRateHz = rateHz
        this.targetWidthCents = widthCents
        this.targetBandCents = bandCents
        // Auto-grow the Y range if the target width would clip.
        this.yRangeCents = maxOf(50f, widthCents * 1.6f, bandCents * 2f)
        invalidate()
    }

    /** Update the X-axis window.  Called by the fragment whenever the
     *  analyzer's window length changes (Settings knob). */
    fun setWindowSec(seconds: Float) {
        this.windowSec = seconds.coerceAtLeast(0.5f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padL = 28f * dp
        val padR = 12f * dp
        val padT = 12f * dp
        val padB = 18f * dp
        val plotW = w - padL - padR
        val plotH = h - padT - padB
        val cy = padT + plotH / 2f

        // Background.
        canvas.drawRoundRect(0f, 0f, w, h, 6f * dp, 6f * dp, bgPaint)

        // Grid: light gridlines every 10 cents and every 0.5 s.
        val gridStepCents = 10f
        var g = -yRangeCents
        while (g <= yRangeCents) {
            val y = cy - (g / yRangeCents) * (plotH / 2f)
            canvas.drawLine(padL, y, padL + plotW, y, gridPaint)
            if (g.toInt() % 20 == 0) {
                labelPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("${g.toInt()}", padL - 4f * dp, y + 3f * dp, labelPaint)
            }
            g += gridStepCents
        }
        labelPaint.textAlign = Paint.Align.LEFT

        var t = -windowSec
        while (t <= 0f) {
            val x = padL + (1f - (-t / windowSec)) * plotW
            canvas.drawLine(x, padT, x, padT + plotH, gridPaint)
            t += 0.5f
        }

        // Shaded target band (±bandCents around the centerline).
        val yTop = cy - (targetBandCents / yRangeCents) * (plotH / 2f)
        val yBot = cy + (targetBandCents / yRangeCents) * (plotH / 2f)
        canvas.drawRect(padL, yTop, padL + plotW, yBot, bandPaint)

        // Centerline (0 cents = the note the player is holding).
        canvas.drawLine(padL, cy, padL + plotW, cy, centerLinePaint)

        // Ghost target sine at the step's rate & width.  Phase 0 at the
        // right edge (now).  Helps the student visually match the pulse.
        val sinePath = Path()
        val steps = 120
        for (i in 0..steps) {
            val frac = i.toFloat() / steps
            val relSec = -windowSec * (1f - frac)   // from -window to 0
            val y = cy + (targetWidthCents *
                    sin(2.0 * PI * targetRateHz * relSec).toFloat() /
                    yRangeCents) * (plotH / 2f) * -1f
            val x = padL + frac * plotW
            if (i == 0) sinePath.moveTo(x, y) else sinePath.lineTo(x, y)
        }
        canvas.drawPath(sinePath, targetPaint)

        // The player's pitch trace.
        if (trace.size >= 2) {
            val path = Path()
            var started = false
            for ((relSec, cents) in trace) {
                val clipped = cents.coerceIn(-yRangeCents, yRangeCents)
                val x = padL + (1f - (-relSec / windowSec).coerceIn(0f, 1f)) * plotW
                val y = cy - (clipped / yRangeCents) * (plotH / 2f)
                if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
            }
            canvas.drawPath(path, tracePaint)
        } else {
            labelPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("waiting for pitch…", padL + plotW / 2f, cy - 6f * dp, labelPaint)
            labelPaint.textAlign = Paint.Align.LEFT
        }

        // Axis hint at the bottom.  Uses a compact "-1.5s" style so the
        // user can read the current window length at a glance.
        val leftLabel = if (windowSec == windowSec.toInt().toFloat()) "-${windowSec.toInt()}s"
                        else                                          "-%.1fs".format(windowSec)
        canvas.drawText(leftLabel, padL, h - 4f * dp, labelPaint)
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("now", padL + plotW, h - 4f * dp, labelPaint)
        labelPaint.textAlign = Paint.Align.LEFT
    }
}
