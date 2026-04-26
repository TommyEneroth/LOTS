package com.cellomusic.app.ui.intonation.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.cellomusic.app.audio.intonation.IntonationAligner
import com.cellomusic.app.audio.intonation.IntonationRating

/**
 * Coloured note-grid overlay of an intonation session.
 *
 * Not a full music renderer — draws a left-to-right ribbon of small
 * coloured rectangles, one per scored note, with measure markers above.
 * The heavy lifting (real staff notation) is reserved for the PDF report
 * and the existing ScoreViewer.  Here we want the student to see "where
 * it went off" at a glance, both during the take and on the summary
 * screen.
 *
 * Two modes:
 *   · LIVE — pass the timeline + a `liveBins` list, the view colours the
 *     bins that already have data and leaves the rest grey.  A vertical
 *     playhead shows the current position.
 *   · POST — pass the timeline + the *finished* per-note results; every
 *     bin is coloured by its final rating.  Tapping a bin emits the
 *     note's `noteId` via [onNoteTap].
 *
 * The live mode auto-scrolls so the playhead stays roughly centred; the
 * post mode is non-interactive scrolling (caller wraps in a HorizontalScrollView).
 */
class IntonationScoreView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val dp = context.resources.displayMetrics.density

    /** Width per second of timeline.  60 dp/s gives readable rectangles
     *  for a moderato piece without the view becoming silly-wide. */
    private var pxPerSec: Float = 60f * dp

    private var timeline: List<IntonationAligner.ExpectedNote> = emptyList()
    private var ratings: Map<String, IntonationRating> = emptyMap()
    private var nowSec: Float = -1f   // -1 = post mode (no playhead)

    var onNoteTap: ((noteId: String) -> Unit)? = null

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#140A05")
    }
    private val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#3C2010")
        strokeWidth = 1f * dp
    }
    private val measureTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C8B89A")
        textSize = 9f * dp
    }
    private val noteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val noteStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#0A0A0A")
        strokeWidth = 1f * dp
    }
    private val noteLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1C0E07")
        textSize = 9f * dp
        textAlign = Paint.Align.CENTER
    }
    private val playheadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#C9A84C")
        strokeWidth = 2.5f * dp
    }

    fun setTimeline(timeline: List<IntonationAligner.ExpectedNote>) {
        this.timeline = timeline
        requestLayout()
        invalidate()
    }

    fun setRatings(ratings: Map<String, IntonationRating>) {
        this.ratings = ratings
        invalidate()
    }

    /** Set to -1 to hide the playhead (post mode). */
    fun setNow(nowSec: Float) {
        this.nowSec = nowSec
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalSec = timeline.maxOfOrNull { it.endSec } ?: 0f
        val w = (totalSec * pxPerSec + 16f * dp).toInt().coerceAtLeast(
            MeasureSpec.getSize(widthMeasureSpec)
        )
        val h = (60f * dp).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_UP && timeline.isNotEmpty()) {
            val t = (event.x - 8f * dp) / pxPerSec
            val hit = timeline.firstOrNull { !it.isRest && t in it.startSec..it.endSec }
            if (hit != null) {
                onNoteTap?.invoke(hit.noteId)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padL = 8f * dp

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        if (timeline.isEmpty()) return

        // Measure bars: vertical lines + a number label across the top.
        var lastMeasure = -1
        for (en in timeline) {
            if (en.measureNumber == lastMeasure) continue
            lastMeasure = en.measureNumber
            val x = padL + en.startSec * pxPerSec
            canvas.drawLine(x, 0f, x, h, measurePaint)
            canvas.drawText(en.measureNumber.toString(), x + 2f * dp, 10f * dp, measureTextPaint)
        }

        // Notes — bottom-aligned ribbon, ~36 dp tall.
        val ribbonTop = h - 36f * dp
        val ribbonBot = h - 6f * dp
        for (en in timeline) {
            if (en.isRest) continue
            val xA = padL + en.startSec * pxPerSec
            val xB = padL + en.endSec * pxPerSec
            val rating = ratings[en.noteId]
            noteFill.color = colorForRating(rating, played = nowSec < 0f || en.endSec <= nowSec)
            canvas.drawRect(xA + 1f, ribbonTop, xB - 1f, ribbonBot, noteFill)
            canvas.drawRect(xA + 1f, ribbonTop, xB - 1f, ribbonBot, noteStroke)
            if ((xB - xA) > 18f * dp) {
                canvas.drawText(en.label, (xA + xB) / 2f, ribbonBot - 4f * dp, noteLabelPaint)
            }
        }

        // Playhead.
        if (nowSec >= 0f) {
            val xNow = padL + nowSec * pxPerSec
            canvas.drawLine(xNow, 0f, xNow, h, playheadPaint)
        }
    }

    /** Map rating → fill colour.  Unrated bins (live mode, future) read
     *  as muted oak; the playhead-passed ones tinted by their rating. */
    private fun colorForRating(rating: IntonationRating?, played: Boolean): Int {
        if (!played || rating == null) return Color.parseColor("#3C2010")
        return when (rating) {
            IntonationRating.IN_TUNE      -> Color.parseColor("#4CAF50")
            IntonationRating.SLIGHTLY_OFF -> Color.parseColor("#C9A84C")
            IntonationRating.OFF          -> Color.parseColor("#F57F17")
            IntonationRating.VERY_OFF     -> Color.parseColor("#C62828")
            IntonationRating.MISSED       -> Color.parseColor("#5C3A1E")
        }
    }
}
