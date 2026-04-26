package com.cellomusic.app.export

import android.graphics.Color
import android.graphics.ComposePathEffect
import android.graphics.CornerPathEffect
import android.graphics.DiscretePathEffect
import android.graphics.Paint
import android.graphics.Typeface

/**
 * Bundles every [Paint] the PDF renderer needs, pre-configured for a
 * given [ScorePdfStyle].  Everything visual — ink colour, stroke widths,
 * jitter/path-effects, title typography, optional page background —
 * lives here, so [ScoreExporter.buildScorePdf] can stay oblivious to
 * *which* style is active.
 *
 * Helper draw functions (noteheads, flags, rests, …) occasionally
 * derive a local Paint from one of these base paints (e.g. `Paint(staff)
 * .apply { strokeWidth = 1.3f }`).  That's fine: Paint's copy-ctor
 * preserves colour **and** pathEffect, so sketchy jitter carries over
 * into the derived variants automatically.
 */
data class ScorePdfPaintKit(
    val style: ScorePdfStyle,
    val staffPaint: Paint,
    val notePaint: Paint,
    val textPaint: Paint,
    val thickBarPaint: Paint,
    val titlePaint: Paint,
    val composerPaint: Paint,
    val instPaint: Paint,
    val clefPaint: Paint,
    val timePaint: Paint,
    val footerPaint: Paint,
    val footerRulePaint: Paint,
    val measureNumberPaint: Paint,
    val tempoPaint: Paint,
    val headerRulePaint: Paint,
    /** null = use plain PDF default (white).  Non-null = full-page fill before any drawing. */
    val pageBackgroundColor: Int?,
    /** 0..255.  Used only when watermark display is enabled. */
    val watermarkAlpha: Int,
    /**
     * When true, [ScoreExporter] dispatches to [ScorePdfHandDrawn] for
     * noteheads, stems, ledger lines, rests, and the clef glyph —
     * giving a genuinely hand-drawn shape library instead of the
     * engraved one.  The Sketchy Pen style is the only style that sets
     * this; all others use the standard engraved primitives.
     */
    val isHandDrawn: Boolean = false,
) {

    companion object {

        /** Staff-unit spacing baked into the PDF renderer.  Matches [ScoreExporter.SP]. */
        private const val SP = 10f

        fun forStyle(style: ScorePdfStyle): ScorePdfPaintKit = when (style) {
            ScorePdfStyle.CLASSIC     -> classic()
            ScorePdfStyle.SKETCHY_PEN -> sketchy()
            ScorePdfStyle.BLUEPRINT   -> blueprint()
            ScorePdfStyle.PARCHMENT   -> parchment()
            ScorePdfStyle.MINIMALIST  -> minimalist()
        }

        // ── Classic ─────────────────────────────────────────────────────
        // The baseline — pure black ink, serif title.  Matches the
        // pre-refactor look exactly so existing PDFs remain visually
        // stable for users who never change the setting.
        private fun classic(): ScorePdfPaintKit {
            val ink = Color.BLACK
            val staff = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink; strokeWidth = 0.65f; style = Paint.Style.STROKE
            }
            return ScorePdfPaintKit(
                style = ScorePdfStyle.CLASSIC,
                staffPaint = staff,
                notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; style = Paint.Style.FILL
                },
                textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 1.1f
                },
                thickBarPaint = Paint(staff).apply { strokeWidth = 2.5f },
                titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 24f; isFakeBoldText = true
                    textAlign = Paint.Align.CENTER
                },
                composerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.DKGRAY; textSize = 11f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.RIGHT
                },
                instPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.DKGRAY; textSize = 10f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.LEFT
                },
                clefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 4.4f; textAlign = Paint.Align.LEFT
                },
                timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 2.3f
                    isFakeBoldText = true; textAlign = Paint.Align.CENTER
                },
                footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.GRAY; textSize = 7f; textAlign = Paint.Align.CENTER
                },
                footerRulePaint = Paint(staff).apply {
                    strokeWidth = 0.4f; color = Color.LTGRAY
                },
                measureNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.GRAY; textSize = 7f; textAlign = Paint.Align.LEFT
                },
                tempoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 7.5f; textAlign = Paint.Align.LEFT
                },
                headerRulePaint = Paint(staff).apply { strokeWidth = 0.8f },
                pageBackgroundColor = null,
                watermarkAlpha = 45,
            )
        }

        // ── Sketchy Pen ─────────────────────────────────────────────────
        // Full hand-drawn treatment: [ScoreExporter] dispatches to
        // [ScorePdfHandDrawn] for noteheads/stems/ledger lines/rests so
        // the **shapes** are hand-drawn (tilted ovals, curved stems,
        // wavy ledger strokes) — not perfect shapes blurred after the
        // fact.  The pathEffect here is deliberately subtle: just
        // enough corner softening (CornerPathEffect) and tiny jitter
        // (DiscretePathEffect) to sell "drawn with a pen."  Too much
        // jitter with already-organic geometry produces noise, not
        // handwriting.
        private fun sketchy(): ScorePdfPaintKit {
            val ink = Color.parseColor("#1A1612")
            // CornerPathEffect rounds sharp angles into pen-like curves,
            // then DiscretePathEffect adds a faint nib-chatter texture.
            // Order matters: corners first, texture second.
            val penEffect = ComposePathEffect(
                DiscretePathEffect(2.0f, 0.25f),
                CornerPathEffect(1.2f)
            )
            val staff = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink; strokeWidth = 0.85f; style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                pathEffect = penEffect
            }
            return ScorePdfPaintKit(
                style = ScorePdfStyle.SKETCHY_PEN,
                staffPaint = staff,
                notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; style = Paint.Style.FILL
                    // pathEffect on a FILL paint only works when we
                    // actually drawPath() — which Sketchy does via
                    // ScorePdfHandDrawn.notehead(), so this texture
                    // lands.  Canvas.drawOval would silently drop it.
                    pathEffect = penEffect
                },
                textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 1.1f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                },
                thickBarPaint = Paint(staff).apply { strokeWidth = 2.5f },
                titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 25f; isFakeBoldText = false
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textSkewX = -0.08f
                    textAlign = Paint.Align.CENTER
                },
                composerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#3A2E24"); textSize = 11f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.RIGHT
                },
                instPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#3A2E24"); textSize = 10f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.LEFT
                },
                clefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 4.4f; textAlign = Paint.Align.LEFT
                    // No pathEffect — glyph rasterization ignores it,
                    // so we sell the hand-drawn clef via the double-
                    // trace trick in ScorePdfHandDrawn.clef() instead.
                },
                timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 2.3f
                    isFakeBoldText = true; textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                },
                footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#6A5A4A"); textSize = 7f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.CENTER
                },
                footerRulePaint = Paint(staff).apply {
                    strokeWidth = 0.4f; color = Color.parseColor("#B8A898")
                },
                measureNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#6A5A4A"); textSize = 7f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.LEFT
                },
                tempoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 7.5f; textAlign = Paint.Align.LEFT
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                },
                headerRulePaint = Paint(staff).apply { strokeWidth = 0.9f },
                pageBackgroundColor = null,
                watermarkAlpha = 35,
                isHandDrawn = true,
            )
        }

        // ── Blueprint ──────────────────────────────────────────────────
        // Deep steel-blue ink, monospaced title for the "engineer's
        // drawing" vibe.  Keeps stroke widths standard so the actual
        // music remains fully legible — the colour change alone is
        // enough to land the aesthetic.
        private fun blueprint(): ScorePdfPaintKit {
            val ink = Color.parseColor("#0D3B66")
            val staff = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink; strokeWidth = 0.6f; style = Paint.Style.STROKE
            }
            return ScorePdfPaintKit(
                style = ScorePdfStyle.BLUEPRINT,
                staffPaint = staff,
                notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; style = Paint.Style.FILL
                },
                textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 1.1f
                },
                thickBarPaint = Paint(staff).apply { strokeWidth = 2.5f },
                titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 22f; isFakeBoldText = true
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    letterSpacing = 0.05f
                    textAlign = Paint.Align.CENTER
                },
                composerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#2A5E8E"); textSize = 11f
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.RIGHT
                },
                instPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#2A5E8E"); textSize = 10f
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.LEFT
                },
                clefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 4.4f; textAlign = Paint.Align.LEFT
                },
                timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 2.3f
                    isFakeBoldText = true; textAlign = Paint.Align.CENTER
                },
                footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#4A7AA8"); textSize = 7f
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.CENTER
                },
                footerRulePaint = Paint(staff).apply {
                    strokeWidth = 0.4f; color = Color.parseColor("#7AA3C8")
                },
                measureNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#4A7AA8"); textSize = 7f
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.LEFT
                },
                tempoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 7.5f
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.LEFT
                },
                headerRulePaint = Paint(staff).apply { strokeWidth = 0.8f },
                pageBackgroundColor = null,
                watermarkAlpha = 35,
            )
        }

        // ── Parchment ──────────────────────────────────────────────────
        // Warm sepia ink on a cream-tinted page.  The page fill is
        // painted in startPage() before the watermark; everything else
        // just inherits the sepia palette.  Slightly thicker strokes
        // suggest the viscous flow of iron-gall ink.
        private fun parchment(): ScorePdfPaintKit {
            val ink = Color.parseColor("#4A2E1A")  // sepia / walnut
            val page = Color.parseColor("#F4EADB") // warm cream
            val staff = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink; strokeWidth = 0.8f; style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            return ScorePdfPaintKit(
                style = ScorePdfStyle.PARCHMENT,
                staffPaint = staff,
                notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; style = Paint.Style.FILL
                },
                textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 1.1f
                    typeface = Typeface.SERIF
                },
                thickBarPaint = Paint(staff).apply { strokeWidth = 2.6f },
                titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 24f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                    textAlign = Paint.Align.CENTER
                },
                composerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#6A4226"); textSize = 11f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.RIGHT
                },
                instPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#6A4226"); textSize = 10f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.LEFT
                },
                clefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 4.4f; textAlign = Paint.Align.LEFT
                },
                timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 2.3f
                    isFakeBoldText = true; textAlign = Paint.Align.CENTER
                    typeface = Typeface.SERIF
                },
                footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#7A5238"); textSize = 7f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.CENTER
                },
                footerRulePaint = Paint(staff).apply {
                    strokeWidth = 0.4f; color = Color.parseColor("#B89880")
                },
                measureNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#7A5238"); textSize = 7f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.LEFT
                },
                tempoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 7.5f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    textAlign = Paint.Align.LEFT
                },
                headerRulePaint = Paint(staff).apply { strokeWidth = 1.0f },
                pageBackgroundColor = page,
                watermarkAlpha = 28,  // more subtle against cream
            )
        }

        // ── Minimalist ─────────────────────────────────────────────────
        // Airy hairline staff in faint grey with true-black noteheads.
        // Swaps the serif title for sans-serif and zeroes out the
        // decorative header rule.  Good for students who find the
        // default look busy.
        private fun minimalist(): ScorePdfPaintKit {
            val staffGrey = Color.parseColor("#A0A0A0")
            val ink = Color.BLACK
            val staff = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = staffGrey; strokeWidth = 0.4f; style = Paint.Style.STROKE
            }
            return ScorePdfPaintKit(
                style = ScorePdfStyle.MINIMALIST,
                staffPaint = staff,
                notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; style = Paint.Style.FILL
                },
                textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 1.0f
                    typeface = Typeface.SANS_SERIF
                },
                // Final double-barline is the one place we want emphasis.
                thickBarPaint = Paint(staff).apply {
                    strokeWidth = 2.0f; color = ink
                },
                titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 22f
                    typeface = Typeface.SANS_SERIF
                    letterSpacing = 0.02f
                    textAlign = Paint.Align.CENTER
                },
                composerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#606060"); textSize = 10f
                    typeface = Typeface.SANS_SERIF
                    textAlign = Paint.Align.RIGHT
                },
                instPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#606060"); textSize = 9f
                    typeface = Typeface.SANS_SERIF
                    textAlign = Paint.Align.LEFT
                },
                clefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 4.4f; textAlign = Paint.Align.LEFT
                },
                timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = SP * 2.1f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.SANS_SERIF
                },
                footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#A0A0A0"); textSize = 7f
                    typeface = Typeface.SANS_SERIF
                    textAlign = Paint.Align.CENTER
                },
                // Transparent footer rule keeps the footer text floating clean.
                footerRulePaint = Paint().apply { color = Color.TRANSPARENT },
                measureNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#A0A0A0"); textSize = 7f
                    typeface = Typeface.SANS_SERIF
                    textAlign = Paint.Align.LEFT
                },
                tempoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ink; textSize = 7.5f
                    typeface = Typeface.SANS_SERIF
                    textAlign = Paint.Align.LEFT
                },
                // Transparent header rule → no decorative line under header.
                headerRulePaint = Paint().apply { color = Color.TRANSPARENT },
                pageBackgroundColor = null,
                watermarkAlpha = 25,
            )
        }
    }
}
