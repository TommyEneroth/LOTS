package com.cellomusic.app.audio.intonation

import android.content.Context

/**
 * Thin wrapper over the shared `cellomusic_prefs` SharedPreferences for
 * the knobs that visibly change the Intonation Review behaviour.
 *
 * Mirrors [com.cellomusic.app.audio.vibrato.VibratoPrefs]'s shape on
 * purpose — same file, same coerce-on-read pattern, no DataStore /
 * Flow ceremony.  These values are read once on each session start.
 *
 * Keys:
 *   · analysisRateHz — TunerEngine emit rate.  20 Hz is the sweet spot
 *     for tracking 8th notes at moderato; below that, fast passages get
 *     coarse attack-time stamps, above 30 the FFT windows over-overlap
 *     and contribute little new information.
 *   · clickWhilePlaying — whether the trainer should play a metronome
 *     click track aligned to the timeline.  Off by default (most students
 *     want their own metronome on the desk).
 *   · countInBeats — silent count-in beats before the timeline starts.
 *     Default 4 — gives the student a moment to set up the bow.
 *   · graceWindowMs — how late an attack can be before we count it as a
 *     legitimate read.  Above this, the early portion of the note window
 *     looks "missed" — useful for honest scoring of late entrances.
 */
object IntonationPrefs {

    private const val PREFS = "cellomusic_prefs"
    private const val KEY_RATE = "intonation_analysis_rate_hz"
    private const val KEY_CLICK = "intonation_click_while_playing"
    private const val KEY_COUNTIN = "intonation_count_in_beats"
    private const val KEY_GRACE = "intonation_grace_window_ms"

    const val DEFAULT_RATE_HZ = 20
    const val MIN_RATE_HZ = 10
    const val MAX_RATE_HZ = 50

    const val DEFAULT_CLICK = false

    const val DEFAULT_COUNTIN = 4
    const val MIN_COUNTIN = 0
    const val MAX_COUNTIN = 8

    const val DEFAULT_GRACE_MS = 250
    const val MIN_GRACE_MS = 0
    const val MAX_GRACE_MS = 800

    fun getAnalysisRateHz(ctx: Context): Int {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_RATE, DEFAULT_RATE_HZ)
        return raw.coerceIn(MIN_RATE_HZ, MAX_RATE_HZ)
    }

    fun setAnalysisRateHz(ctx: Context, value: Int) {
        val clamped = value.coerceIn(MIN_RATE_HZ, MAX_RATE_HZ)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_RATE, clamped).apply()
    }

    fun getClickWhilePlaying(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_CLICK, DEFAULT_CLICK)

    fun setClickWhilePlaying(ctx: Context, value: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_CLICK, value).apply()
    }

    fun getCountInBeats(ctx: Context): Int {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_COUNTIN, DEFAULT_COUNTIN)
        return raw.coerceIn(MIN_COUNTIN, MAX_COUNTIN)
    }

    fun setCountInBeats(ctx: Context, value: Int) {
        val clamped = value.coerceIn(MIN_COUNTIN, MAX_COUNTIN)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_COUNTIN, clamped).apply()
    }

    fun getGraceWindowMs(ctx: Context): Int {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_GRACE, DEFAULT_GRACE_MS)
        return raw.coerceIn(MIN_GRACE_MS, MAX_GRACE_MS)
    }

    fun setGraceWindowMs(ctx: Context, value: Int) {
        val clamped = value.coerceIn(MIN_GRACE_MS, MAX_GRACE_MS)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_GRACE, clamped).apply()
    }
}
