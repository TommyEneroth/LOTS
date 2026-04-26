package com.cellomusic.app.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.cellomusic.app.audio.intonation.IntonationRating
import com.cellomusic.app.audio.intonation.IntonationSession
import com.cellomusic.app.audio.intonation.NoteIntonationResult
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders an [IntonationSession] as a printable PDF report.
 *
 * Same Canvas + [PdfDocument] approach used by [PracticeReportExporter] and
 * [ScoreExporter]; staying inside Android's built-in PDF API means no extra
 * dependency footprint, and the output is identical regardless of device.
 *
 * Layout per page (A4):
 *   · Header — app brand, score title, composer, take metadata, gold rule.
 *   · Score block — large 0..100 score, grade tag, summary tagline.
 *   · Five band cards — IN_TUNE / SLIGHT / OFF / VERY_OFF / MISSED.
 *   · Notes-to-revisit table — every non-IN_TUNE note, ordered by severity.
 *     Spills onto additional pages if the take is long.
 *   · Footer — page number and date.
 *
 * All public state lives behind one entry point ([write]) so a caller never
 * sees half-rendered scaffolding.  Side-effect free aside from writing the
 * given output file.
 */
object IntonationReportPdf {

    // ── Page geometry (A4) ─────────────────────────────────────────────
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN_L = 40f
    private const val MARGIN_R = 40f
    private const val MARGIN_TOP = 40f
    private const val MARGIN_BOT = 40f
    private val CONTENT_W get() = PAGE_W - MARGIN_L - MARGIN_R

    // ── Brand palette (matches values/colors.xml) ─────────────────────
    private val COLOR_GOLD     = Color.parseColor("#C9A84C")
    private val COLOR_GOLD_DIM = Color.parseColor("#8A6E2A")
    private val COLOR_INK      = Color.parseColor("#1C0E07")
    private val COLOR_MUTED    = Color.parseColor("#666666")
    private val COLOR_RULE     = Color.parseColor("#D0C7B4")
    private val COLOR_PANEL_BG = Color.parseColor("#FFF8E8")

    // Rating colours match IntonationScoreView so screen and PDF agree.
    private val COLOR_IN_TUNE      = Color.parseColor("#4CAF50")
    private val COLOR_SLIGHTLY_OFF = Color.parseColor("#C9A84C")
    private val COLOR_OFF          = Color.parseColor("#F57F17")
    private val COLOR_VERY_OFF     = Color.parseColor("#C62828")
    private val COLOR_MISSED       = Color.parseColor("#7A6B52")

    /** Render [session] to [outFile].  Caller is responsible for placing
     *  the file somewhere sharable (e.g. cacheDir + FileProvider). */
    fun write(context: Context, session: IntonationSession, outFile: File) {
        FileOutputStream(outFile).use { out ->
            val doc = PdfDocument()
            renderAllPages(doc, session)
            doc.writeTo(out)
            doc.close()
        }
    }

    // ── Top-level page layout ─────────────────────────────────────────

    private fun renderAllPages(doc: PdfDocument, s: IntonationSession) {
        // Page 1: header + score + bands + (start of) revisit list.
        var pageNum = 1
        val first = startPage(doc, pageNum)
        var y = MARGIN_TOP
        y = drawHeader(first.canvas, s, y) + 16f
        y = drawScoreBlock(first.canvas, s, y) + 16f
        y = drawBandRow(first.canvas, s, y) + 18f
        y = drawAvgCentsLine(first.canvas, s, y) + 12f

        val ranked = rankedRevisits(s.noteResults)
        var index = 0
        if (ranked.isEmpty()) {
            drawAllInTuneCallout(first.canvas, y)
            drawFooter(first.canvas, pageNum, s)
            doc.finishPage(first)
            return
        }

        y = drawSectionTitle(first.canvas, "NOTES TO REVISIT", y)
        y = drawRevisitTableHeader(first.canvas, y)
        val pageBottom = PAGE_H - MARGIN_BOT - 18f
        while (index < ranked.size && y + ROW_HEIGHT < pageBottom) {
            y = drawRevisitRow(first.canvas, ranked[index], y, index)
            index++
        }
        drawFooter(first.canvas, pageNum, s)
        doc.finishPage(first)

        // Continuation pages, if needed.
        while (index < ranked.size) {
            pageNum++
            val cont = startPage(doc, pageNum)
            var cy = MARGIN_TOP
            cy = drawContHeader(cont.canvas, s, cy) + 12f
            cy = drawSectionTitle(cont.canvas, "NOTES TO REVISIT (CONT.)", cy)
            cy = drawRevisitTableHeader(cont.canvas, cy)
            val cBot = PAGE_H - MARGIN_BOT - 18f
            while (index < ranked.size && cy + ROW_HEIGHT < cBot) {
                cy = drawRevisitRow(cont.canvas, ranked[index], cy, index)
                index++
            }
            drawFooter(cont.canvas, pageNum, s)
            doc.finishPage(cont)
        }
    }

    private fun startPage(doc: PdfDocument, n: Int): PdfDocument.Page {
        val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, n).create()
        return doc.startPage(info)
    }

    // ── Header ─────────────────────────────────────────────────────────

    private fun drawHeader(canvas: Canvas, s: IntonationSession, topY: Float): Float {
        val title = serif(22f, bold = true).apply { color = COLOR_INK }
        canvas.drawText("Lord of the Strings", MARGIN_L, topY + 18f, title)

        val sub = serif(11f, italic = true).apply { color = COLOR_GOLD_DIM }
        canvas.drawText("Intonation Review", MARGIN_L, topY + 34f, sub)

        val dateFmt = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.ENGLISH)
        val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED; textSize = 9f; textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(dateFmt.format(Date(s.startedAtMs)),
            PAGE_W - MARGIN_R, topY + 18f, rangePaint)

        val tempoLabel = "${s.metronomeBpm} bpm · ${s.tempoSource}"
        val tempoPaint = Paint(rangePaint).apply {
            color = COLOR_GOLD; textSize = 10f; isFakeBoldText = true
        }
        canvas.drawText(tempoLabel, PAGE_W - MARGIN_R, topY + 34f, tempoPaint)

        // Score title + composer line below brand
        val scorePaint = serif(15f, bold = true).apply { color = COLOR_INK }
        canvas.drawText(s.scoreTitle, MARGIN_L, topY + 56f, scorePaint)
        if (!s.composer.isNullOrBlank()) {
            val cPaint = serif(11f, italic = true).apply { color = COLOR_MUTED }
            val titleW = scorePaint.measureText(s.scoreTitle)
            canvas.drawText(" · ${s.composer}", MARGIN_L + titleW, topY + 56f, cPaint)
        }

        // Gold divider
        val divider = Paint().apply { color = COLOR_GOLD; strokeWidth = 1.2f }
        canvas.drawLine(MARGIN_L, topY + 66f, PAGE_W - MARGIN_R, topY + 66f, divider)

        return topY + 72f
    }

    private fun drawContHeader(canvas: Canvas, s: IntonationSession, topY: Float): Float {
        val title = serif(13f, bold = true).apply { color = COLOR_INK }
        canvas.drawText("Intonation Review · ${s.scoreTitle}", MARGIN_L, topY + 14f, title)
        val divider = Paint().apply { color = COLOR_GOLD; strokeWidth = 1f }
        canvas.drawLine(MARGIN_L, topY + 22f, PAGE_W - MARGIN_R, topY + 22f, divider)
        return topY + 26f
    }

    // ── Score block ────────────────────────────────────────────────────

    private fun drawScoreBlock(canvas: Canvas, s: IntonationSession, topY: Float): Float {
        val blockH = 84f
        val rect = RectF(MARGIN_L, topY, PAGE_W - MARGIN_R, topY + blockH)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PANEL_BG; style = Paint.Style.FILL
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GOLD_DIM; style = Paint.Style.STROKE; strokeWidth = 0.7f
        }
        canvas.drawRoundRect(rect, 4f, 4f, fill)
        canvas.drawRoundRect(rect, 4f, 4f, border)

        val scoreText = if (s.summary.notesScored == 0) "—" else s.summary.score.toString()
        val scorePaint = serif(48f, bold = true).apply {
            color = COLOR_GOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(scoreText, MARGIN_L + 60f, topY + 56f, scorePaint)

        val outOf = serif(11f, italic = true).apply {
            color = COLOR_GOLD_DIM
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("/ 100", MARGIN_L + 60f, topY + 70f, outOf)

        // Grade + tagline on the right of the score block
        val gradePaint = serif(20f, bold = true).apply { color = COLOR_INK }
        canvas.drawText(s.summary.grade, MARGIN_L + 130f, topY + 32f, gradePaint)

        val taglinePaint = serif(11f).apply { color = COLOR_MUTED }
        val tagline = if (s.summary.notesScored == 0) "No notes scored."
        else "${s.summary.notesScored} notes scored · ${"%.0fs".format(s.durationSec)} take"
        canvas.drawText(tagline, MARGIN_L + 130f, topY + 50f, taglinePaint)

        val tagline2 = if (s.summary.notesScored == 0) ""
        else "${s.summary.notesInTune} of ${s.summary.notesScored} in tune · " +
                "${pct(s.summary.notesInTune, s.summary.notesScored)}%"
        canvas.drawText(tagline2, MARGIN_L + 130f, topY + 66f, taglinePaint)

        return topY + blockH
    }

    // ── Band cards ─────────────────────────────────────────────────────

    private data class Band(val label: String, val count: Int, val tagline: String, val color: Int)

    private fun drawBandRow(canvas: Canvas, s: IntonationSession, topY: Float): Float {
        val bands = listOf(
            Band("In tune",     s.summary.notesInTune,      "≤ 10¢",   COLOR_IN_TUNE),
            Band("Slightly",    s.summary.notesSlightlyOff, "10–20¢",  COLOR_SLIGHTLY_OFF),
            Band("Off",         s.summary.notesOff,         "20–40¢",  COLOR_OFF),
            Band("Very off",    s.summary.notesVeryOff,     "> 40¢",   COLOR_VERY_OFF),
            Band("Missed",      s.summary.notesMissed,      "no pitch", COLOR_MISSED)
        )
        val gap = 6f
        val cardW = (CONTENT_W - 4 * gap) / 5f
        val cardH = 60f
        var x = MARGIN_L
        for (b in bands) {
            drawBandCard(canvas, x, topY, cardW, cardH, b)
            x += cardW + gap
        }
        return topY + cardH
    }

    private fun drawBandCard(
        canvas: Canvas, x: Float, y: Float, w: Float, h: Float, b: Band
    ) {
        val rect = RectF(x, y, x + w, y + h)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = b.color; style = Paint.Style.STROKE; strokeWidth = 1.2f
        }
        canvas.drawRoundRect(rect, 4f, 4f, border)

        // Coloured strip on the left edge
        val strip = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = b.color; style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(x, y, x + 4f, y + h), 4f, 4f, strip)

        val countPaint = serif(22f, bold = true).apply {
            color = COLOR_INK; textAlign = Paint.Align.CENTER
        }
        canvas.drawText(b.count.toString(), x + w / 2f, y + 26f, countPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = b.color; textSize = 8.5f; isFakeBoldText = true
            letterSpacing = 0.10f; textAlign = Paint.Align.CENTER
        }
        canvas.drawText(b.label.uppercase(), x + w / 2f, y + 42f, labelPaint)

        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED; textSize = 8f; textAlign = Paint.Align.CENTER
        }
        canvas.drawText(b.tagline, x + w / 2f, y + 54f, tagPaint)
    }

    // ── Average cents line ────────────────────────────────────────────

    private fun drawAvgCentsLine(canvas: Canvas, s: IntonationSession, topY: Float): Float {
        val paint = serif(11f).apply { color = COLOR_INK }
        val text = if (s.summary.notesScored == 0) "No notes scored."
        else "Average %.1f¢ off · trend %s%.1f¢ %s".format(
            s.summary.meanAbsCents,
            if (s.summary.meanSignedCents >= 0) "+" else "",
            s.summary.meanSignedCents,
            if (s.summary.meanSignedCents > 3f) "(tendency: sharp)"
            else if (s.summary.meanSignedCents < -3f) "(tendency: flat)"
            else "(centered)"
        )
        canvas.drawText(text, MARGIN_L, topY + 12f, paint)
        return topY + 16f
    }

    // ── Section titles ────────────────────────────────────────────────

    private fun drawSectionTitle(canvas: Canvas, title: String, topY: Float): Float {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GOLD_DIM; textSize = 10f; isFakeBoldText = true
            letterSpacing = 0.14f
        }
        canvas.drawText(title, MARGIN_L, topY + 12f, paint)
        val rule = Paint().apply { color = COLOR_RULE; strokeWidth = 0.6f }
        canvas.drawLine(MARGIN_L, topY + 16f, PAGE_W - MARGIN_R, topY + 16f, rule)
        return topY + 22f
    }

    // ── Revisit table ─────────────────────────────────────────────────

    private const val ROW_HEIGHT = 16f

    /** Column x-positions (cumulative offsets from MARGIN_L). */
    private val COL_RANK_X    = MARGIN_L + 4f
    private val COL_MEASURE_X = MARGIN_L + 36f
    private val COL_NOTE_X    = MARGIN_L + 86f
    private val COL_CENTS_X   = MARGIN_L + 152f
    private val COL_BAND_X    = MARGIN_L + 222f
    private val COL_DUR_X     = MARGIN_L + 332f
    private val COL_CONF_X    = MARGIN_L + 402f

    private fun drawRevisitTableHeader(canvas: Canvas, topY: Float): Float {
        val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GOLD_DIM; textSize = 8.5f; isFakeBoldText = true
            letterSpacing = 0.10f
        }
        canvas.drawText("#",        COL_RANK_X,    topY + 10f, hp)
        canvas.drawText("MEASURE",  COL_MEASURE_X, topY + 10f, hp)
        canvas.drawText("NOTE",     COL_NOTE_X,    topY + 10f, hp)
        canvas.drawText("MEDIAN",   COL_CENTS_X,   topY + 10f, hp)
        canvas.drawText("RATING",   COL_BAND_X,    topY + 10f, hp)
        canvas.drawText("DUR",      COL_DUR_X,     topY + 10f, hp)
        canvas.drawText("CONF",     COL_CONF_X,    topY + 10f, hp)
        val rule = Paint().apply { color = COLOR_RULE; strokeWidth = 0.4f }
        canvas.drawLine(MARGIN_L, topY + 14f, PAGE_W - MARGIN_R, topY + 14f, rule)
        return topY + 18f
    }

    private fun drawRevisitRow(
        canvas: Canvas, r: NoteIntonationResult, topY: Float, index: Int
    ): Float {
        // Zebra striping for readability across long lists
        if (index % 2 == 1) {
            val stripe = Paint().apply { color = Color.parseColor("#FBF6E8") }
            canvas.drawRect(MARGIN_L, topY, PAGE_W - MARGIN_R, topY + ROW_HEIGHT, stripe)
        }

        val text = serif(10f).apply { color = COLOR_INK }
        val muted = serif(10f).apply { color = COLOR_MUTED }

        canvas.drawText("${index + 1}", COL_RANK_X, topY + 11f, muted)
        canvas.drawText("m. ${r.measureNumber}", COL_MEASURE_X, topY + 11f, muted)
        canvas.drawText(r.noteLabel, COL_NOTE_X, topY + 11f,
            serif(10f, bold = true).apply { color = COLOR_INK })

        val centsText = if (r.centsOffsetMedian.isNaN()) "—"
        else "%s%.0f¢".format(if (r.centsOffsetMedian >= 0) "+" else "", r.centsOffsetMedian)
        canvas.drawText(centsText, COL_CENTS_X, topY + 11f, text)

        // Coloured rating chip
        val chipColor = bandColor(r.rating)
        val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = chipColor; style = Paint.Style.FILL
        }
        val chipRect = RectF(COL_BAND_X, topY + 2f, COL_BAND_X + 100f, topY + 14f)
        canvas.drawRoundRect(chipRect, 3f, 3f, chipPaint)
        val chipText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 8.5f; isFakeBoldText = true
            textAlign = Paint.Align.CENTER; letterSpacing = 0.08f
        }
        canvas.drawText(r.rating.label.uppercase(),
            COL_BAND_X + 50f, topY + 11f, chipText)

        canvas.drawText("%.1fs".format(r.durationSec), COL_DUR_X, topY + 11f, muted)
        canvas.drawText("%.0f%%".format(r.confidenceMean * 100f), COL_CONF_X, topY + 11f, muted)

        return topY + ROW_HEIGHT
    }

    private fun drawAllInTuneCallout(canvas: Canvas, topY: Float) {
        val rect = RectF(MARGIN_L, topY, PAGE_W - MARGIN_R, topY + 60f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EAF6EA"); style = Paint.Style.FILL
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IN_TUNE; style = Paint.Style.STROKE; strokeWidth = 1f
        }
        canvas.drawRoundRect(rect, 4f, 4f, fill)
        canvas.drawRoundRect(rect, 4f, 4f, border)
        val title = serif(14f, bold = true).apply {
            color = COLOR_IN_TUNE; textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Nothing flagged — beautiful work.",
            PAGE_W / 2f, topY + 26f, title)
        val sub = serif(10f, italic = true).apply {
            color = COLOR_MUTED; textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Every scored note landed within the IN_TUNE band.",
            PAGE_W / 2f, topY + 46f, sub)
    }

    // ── Footer ────────────────────────────────────────────────────────

    private fun drawFooter(canvas: Canvas, pageNum: Int, s: IntonationSession) {
        val rule = Paint().apply { color = COLOR_RULE; strokeWidth = 0.5f }
        val y = PAGE_H - MARGIN_BOT
        canvas.drawLine(MARGIN_L, y, PAGE_W - MARGIN_R, y, rule)

        val left = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED; textSize = 8f
        }
        canvas.drawText("Lord of the Strings · Intonation Review",
            MARGIN_L, y + 12f, left)

        val right = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED; textSize = 8f; textAlign = Paint.Align.RIGHT
        }
        val sessId = s.sessionId.take(8)
        canvas.drawText("page $pageNum · session $sessId",
            PAGE_W - MARGIN_R, y + 12f, right)
    }

    // ── Helpers ───────────────────────────────────────────────────────

    private fun rankedRevisits(results: List<NoteIntonationResult>): List<NoteIntonationResult> =
        results
            .filter { it.rating != IntonationRating.IN_TUNE }
            .sortedWith(compareBy(
                { -bandWeight(it.rating) },
                { -if (it.centsOffsetMedian.isNaN()) 0f else kotlin.math.abs(it.centsOffsetMedian) }
            ))

    private fun bandWeight(r: IntonationRating): Int = when (r) {
        IntonationRating.VERY_OFF     -> 4
        IntonationRating.OFF          -> 3
        IntonationRating.SLIGHTLY_OFF -> 2
        IntonationRating.MISSED       -> 1
        IntonationRating.IN_TUNE      -> 0
    }

    private fun bandColor(r: IntonationRating): Int = when (r) {
        IntonationRating.IN_TUNE      -> COLOR_IN_TUNE
        IntonationRating.SLIGHTLY_OFF -> COLOR_SLIGHTLY_OFF
        IntonationRating.OFF          -> COLOR_OFF
        IntonationRating.VERY_OFF     -> COLOR_VERY_OFF
        IntonationRating.MISSED       -> COLOR_MISSED
    }

    private fun pct(part: Int, total: Int): Int =
        if (total == 0) 0 else (part * 100f / total).toInt()

    private fun serif(size: Float, bold: Boolean = false, italic: Boolean = false): Paint {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold           -> Typeface.BOLD
            italic         -> Typeface.ITALIC
            else           -> Typeface.NORMAL
        }
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = size
            typeface = Typeface.create(Typeface.SERIF, style)
            isFakeBoldText = bold
        }
    }
}
