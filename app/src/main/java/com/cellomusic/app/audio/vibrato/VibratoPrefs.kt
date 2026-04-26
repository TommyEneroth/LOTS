package com.cellomusic.app.audio.vibrato

import android.content.Context

/**
 * Thin wrapper over the shared `cellomusic_prefs` [android.content.SharedPreferences]
 * for the two knobs that visibly affect the vibrato trainer's behaviour:
 *
 *   · analysisRateHz — how often TunerEngine emits a pitch reading.
 *     Default 10 is good for the tuner; the vibrato trainer benefits from
 *     20 so it can resolve 6 Hz oscillations without aliasing.  Cap at
 *     50; above that the FFT starts overlapping tightly with little gain.
 *
 *   · windowSec — the rolling-window length the analyzer uses to compute
 *     rate/width/regularity.  Longer = steadier but laggier.  2.0 is the
 *     default; 1.5 feels snappier once the student is hitting the beat.
 *
 * Kept deliberately small (no DataStore, no Flow) — the trainer reads the
 * values once on start, and the values are low-frequency in every sense.
 */
object VibratoPrefs {

    private const val PREFS = "cellomusic_prefs"
    private const val KEY_RATE = "vibrato_analysis_rate_hz"
    private const val KEY_WINDOW = "vibrato_window_sec"

    const val DEFAULT_RATE_HZ = 10
    const val DEFAULT_WINDOW_SEC = 2.0f

    const val MIN_RATE_HZ = 10
    const val MAX_RATE_HZ = 50

    const val MIN_WINDOW_SEC = 1.0f
    const val MAX_WINDOW_SEC = 3.0f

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

    fun getWindowSec(ctx: Context): Float {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getFloat(KEY_WINDOW, DEFAULT_WINDOW_SEC)
        return raw.coerceIn(MIN_WINDOW_SEC, MAX_WINDOW_SEC)
    }

    fun setWindowSec(ctx: Context, value: Float) {
        val clamped = value.coerceIn(MIN_WINDOW_SEC, MAX_WINDOW_SEC)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_WINDOW, clamped).apply()
    }
}
