package com.cellomusic.app.export

import android.content.Context

/**
 * User-facing style choices for PDF score export.
 *
 * Each entry is a self-contained visual identity — ink colour, stroke
 * character, and typography.  The actual Paint kit is built in
 * [ScorePdfPaintKit.forStyle], which keeps this enum purely declarative
 * (name + description for the Settings picker).
 */
enum class ScorePdfStyle(
    val displayName: String,
    val description: String
) {
    CLASSIC(
        "Classic",
        "Clean engraved look — pure black ink, traditional serif title."
    ),
    SKETCHY_PEN(
        "Sketchy Pen",
        "Hand-drawn feel — slightly jittered strokes, soft off-black ink."
    ),
    BLUEPRINT(
        "Blueprint",
        "Technical-drawing look in steel-blue ink — modern and precise."
    ),
    PARCHMENT(
        "Parchment",
        "Warm sepia ink, as if drawn on aged manuscript paper."
    ),
    MINIMALIST(
        "Minimalist",
        "Hairline strokes on faint grey staff — airy and understated."
    );

    companion object {
        val DEFAULT = CLASSIC

        fun fromKey(key: String?): ScorePdfStyle =
            values().firstOrNull { it.name == key } ?: DEFAULT
    }
}

/**
 * Persistent knobs for PDF export.  Follows the [VibratoPrefs] pattern:
 * singleton object, SharedPreferences "cellomusic_prefs", each value has
 * a matching getter/setter with a default.
 */
object PdfExportPrefs {

    private const val PREFS = "cellomusic_prefs"

    private const val KEY_STYLE = "pdf_export_style"
    private const val KEY_WATERMARK = "pdf_export_watermark"

    const val DEFAULT_WATERMARK_ENABLED = true

    fun getStyle(ctx: Context): ScorePdfStyle {
        val key = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_STYLE, null)
        return ScorePdfStyle.fromKey(key)
    }

    fun setStyle(ctx: Context, style: ScorePdfStyle) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_STYLE, style.name).apply()
    }

    fun isWatermarkEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_WATERMARK, DEFAULT_WATERMARK_ENABLED)

    fun setWatermarkEnabled(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_WATERMARK, enabled).apply()
    }
}
