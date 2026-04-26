package com.cellomusic.app.export

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.sin

/**
 * Path-based, hand-drawn versions of the basic music primitives
 * (noteheads, stems, ledger lines, rests, clef glyph).  Used only by
 * the Sketchy Pen style, which wants shapes that *look* handwritten,
 * not merely perfect shapes with jitter layered on top.
 *
 * Design notes:
 *   · All shapes are drawn via [Canvas.drawPath] so the paint's
 *     pathEffect (corner smoothing + small jitter) actually applies —
 *     Canvas.drawOval does not reliably honour pathEffect on a FILL
 *     paint, which is why the original sketchy style looked merely
 *     blurred.  Explicit paths give us control.
 *   · Perturbations are deterministic functions of position so the
 *     same score exports identically every time.  No Random() state.
 *   · Noteheads get a real engraver's tilt (~-20°) — classic notes
 *     are tilted ovals, so respecting that simultaneously makes the
 *     look more authentic *and* more distinct from the Classic style.
 */
internal object ScorePdfHandDrawn {

    /** Engraver's tilt for noteheads — top-right corner higher than
     *  top-left by roughly 20°.  Matches standard music engraving. */
    private const val NOTEHEAD_TILT_DEG = -20f

    /**
     * Filled or outlined notehead as a tilted ellipse with slightly
     * perturbed bezier control points, so each head has a small unique
     * "ink pooling" irregularity.  Call [paint] with Style.FILL for
     * quarter/eighth, Style.STROKE for half/whole (caller's choice).
     */
    fun notehead(
        canvas: Canvas,
        cx: Float, cy: Float,
        rx: Float, ry: Float,
        paint: Paint,
    ) {
        canvas.save()
        canvas.rotate(NOTEHEAD_TILT_DEG, cx, cy)

        val seed = cx * 31f + cy * 17f
        // Small perturbation — enough to read as hand-drawn, not enough
        // to make the notehead look wrong or unreadable on staff lines.
        val amp = minOf(rx, ry) * 0.08f
        // Bezier constant for approximating a quarter of a circle/ellipse.
        val k = 0.5522847f
        val ckx = rx * k
        val cky = ry * k

        val path = Path().apply {
            moveTo(cx - rx + jitter(seed,     amp), cy + jitter(seed + 1, amp))
            cubicTo(
                cx - rx + jitter(seed + 2, amp), cy - cky + jitter(seed + 3, amp),
                cx - ckx + jitter(seed + 4, amp), cy - ry + jitter(seed + 5, amp),
                cx + jitter(seed + 6, amp),       cy - ry
            )
            cubicTo(
                cx + ckx + jitter(seed + 7, amp), cy - ry + jitter(seed + 8, amp),
                cx + rx + jitter(seed + 9, amp),  cy - cky + jitter(seed + 10, amp),
                cx + rx,                          cy + jitter(seed + 11, amp)
            )
            cubicTo(
                cx + rx + jitter(seed + 12, amp), cy + cky + jitter(seed + 13, amp),
                cx + ckx + jitter(seed + 14, amp), cy + ry + jitter(seed + 15, amp),
                cx + jitter(seed + 16, amp),      cy + ry
            )
            cubicTo(
                cx - ckx + jitter(seed + 17, amp), cy + ry + jitter(seed + 18, amp),
                cx - rx + jitter(seed + 19, amp),  cy + cky + jitter(seed + 20, amp),
                cx - rx + jitter(seed,        amp), cy + jitter(seed + 1, amp)
            )
            close()
        }
        canvas.drawPath(path, paint)
        canvas.restore()
    }

    /**
     * Stem as a quadratic bezier with a small sideways bow.  The bow
     * direction depends on stem orientation — slight right-curve for
     * stem-down, slight left-curve for stem-up — which matches how
     * human pen strokes naturally fall when drawn top-to-bottom.
     */
    fun stem(canvas: Canvas, x: Float, yStart: Float, yEnd: Float, paint: Paint) {
        val len = yEnd - yStart
        // Tiny lateral bow: ~0.3pt at 35pt stem length.
        val bow = if (len > 0) 0.35f else -0.35f
        val path = Path().apply {
            moveTo(x, yStart)
            quadTo(x + bow, yStart + len * 0.5f, x + jitter(x + yEnd, 0.2f), yEnd)
        }
        canvas.drawPath(path, paint)
    }

    /**
     * Ledger line drawn as a very shallow arc — looks like a quick
     * horizontal pen-flick rather than a ruled line.
     */
    fun ledgerLine(canvas: Canvas, x1: Float, x2: Float, y: Float, paint: Paint) {
        val midX = (x1 + x2) * 0.5f
        val bow = 0.35f  // upward arch of ~0.35pt
        val path = Path().apply {
            moveTo(x1 + jitter(y, 0.15f), y)
            quadTo(midX, y - bow, x2 + jitter(y + 1, 0.15f), y)
        }
        canvas.drawPath(path, paint)
    }

    /**
     * Clef rendered with a "traced twice" look — the base paint, then
     * a very thin offset re-stroke — giving the impression the pen
     * wobbled and the writer corrected their line.  We can't swap the
     * underlying music-font glyph itself, so the double-trace + the
     * style's italicised typeface is how we sell "hand-drawn clef".
     */
    fun clef(canvas: Canvas, glyph: String, x: Float, baselineY: Float, paint: Paint) {
        // First pass — slight offset down-right.
        canvas.drawText(glyph, x + 0.35f, baselineY + 0.45f, paint)
        // Second pass — at the intended position.  Same paint, so both
        // layers inherit the pathEffect jitter; the offset layer reads
        // as "pen settling into place."
        canvas.drawText(glyph, x, baselineY, paint)
    }

    /**
     * Quarter rest as a single continuous path (instead of four
     * disconnected line segments, which reset pathEffect state between
     * each call).  Continuous path lets the jitter flow naturally
     * through the zig-zag like an actual pen stroke.
     */
    fun quarterRest(canvas: Canvas, x: Float, staffTop: Float, sp: Float, paint: Paint) {
        val mid = staffTop + sp * 2f
        val path = Path().apply {
            moveTo(x + sp * 0.3f,  mid - sp * 1.2f)
            lineTo(x - sp * 0.2f,  mid - sp * 0.5f)
            lineTo(x + sp * 0.35f, mid)
            lineTo(x - sp * 0.1f,  mid + sp * 0.6f)
            lineTo(x + sp * 0.2f,  mid + sp * 1.1f)
        }
        canvas.drawPath(path, paint)
    }

    /**
     * Deterministic pseudo-random perturbation in roughly [-amp, +amp],
     * derived from a scalar seed.  No actual Random() involved — same
     * seed always produces the same output, so a given score looks
     * identical on re-export.
     */
    private fun jitter(seed: Float, amp: Float): Float =
        sin(seed * 12.9898 + 78.233).toFloat() * amp
}
