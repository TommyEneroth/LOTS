package com.cellomusic.app.ui.hub

import java.util.Calendar

/**
 * Generates the personal greeting line that sits under the Hub title.
 *
 * Picks from a layered set of contextual templates:
 *
 *   · **Special date** (Bach's birthday, New Year, equinox …) — most
 *     specific; fires only on the matching date.
 *   · **Practice history** (just-finished, mid-streak, returning after
 *     a gap) — fires when the journal has something interesting to say.
 *   · **Day + time** (Monday morning, Friday night, weekend afternoon).
 *   · **Time + season** (winter morning, summer evening) — the
 *     evergreen fallback.
 *
 * The first applicable template wins.  All copy is short — under ~50
 * characters — so the greeting line never wraps on a phone.
 *
 * Designed to be called once per Hub render; the input [Context] should
 * be assembled by the fragment from the journal + gamification repos.
 */
object HubGreeting {

    /**
     * Snapshot of everything the greeting code needs.  All optional
     * fields default to a value that disables the corresponding
     * template — so a brand-new install (no journal data, no streak)
     * still gets a sensible time-of-day fallback.
     */
    data class Context(
        val hour: Int,                                  // 0..23
        val dayOfWeek: Int,                             // Calendar.SUNDAY..SATURDAY
        val month: Int,                                 // Calendar.JANUARY..DECEMBER
        val day: Int,                                   // 1..31
        val streakDays: Int = 0,
        val daysSinceLastPractice: Int? = null,         // null = no previous session
        val minutesSinceLastSession: Long? = null,      // null = no previous session
        val sessionsThisWeek: Int = 0,
        val lastSessionPiece: String? = null
    )

    fun greet(ctx: Context): String =
        specialDate(ctx)
            ?: practiceHistory(ctx)
            ?: dayAndTime(ctx)
            ?: timeAndSeason(ctx)

    // ── Layer 1: special calendar dates ──────────────────────────────
    private fun specialDate(c: Context): String? = when {
        c.month == Calendar.JANUARY  && c.day == 1  -> "A new year, a fresh stave."
        c.month == Calendar.MARCH    && c.day == 21 -> "Happy birthday to Bach. ♪"
        c.month == Calendar.OCTOBER  && c.day == 7  -> "Yo-Yo Ma was born today — go play."
        c.month == Calendar.MARCH    && c.day == 14 -> "π day — long phrases, irrational repeats."
        c.month == Calendar.APRIL    && c.day == 1  -> "Try a piece in 7/8 — no joke."
        c.month == Calendar.JUNE     && c.day == 21 -> "Solstice — long evenings, longer phrases."
        c.month == Calendar.DECEMBER && c.day == 21 -> "Solstice quiet — make it gentle."
        c.month == Calendar.DECEMBER && c.day == 25 -> "Festive bowing today."
        c.month == Calendar.DECEMBER && c.day == 31 -> "Last practice of the year. ✦"
        else -> null
    }

    // ── Layer 2: practice history ────────────────────────────────────
    private fun practiceHistory(c: Context): String? {
        // Just finished a session within the last hour — coax one more pass.
        c.minutesSinceLastSession?.let { mins ->
            if (mins in 0..60) {
                val piece = c.lastSessionPiece?.takeIf { it.isNotBlank() }
                return if (piece != null) "Back so soon? Another pass at $piece?"
                else                     "One more pass?"
            }
        }
        // Returning after a real gap.
        c.daysSinceLastPractice?.let { days ->
            return when (days) {
                in 30..Int.MAX_VALUE -> "Welcome back — it's been a while."
                in 14..29            -> "It's been two weeks. Start gently."
                in 7..13             -> "A week away — ease back in."
                in 3..6              -> "Welcome back — quick warm-up first."
                else                 -> null
            }
        }
        // Mid-streak — celebrate it.
        if (c.streakDays >= 30) return "Day ${c.streakDays} — extraordinary."
        if (c.streakDays >= 14) return "Day ${c.streakDays} of your streak. Keep it going."
        if (c.streakDays >= 7)  return "A full week — day ${c.streakDays}."
        if (c.streakDays >= 3)  return "Day ${c.streakDays}. The habit is forming."
        // Active week (lots of sessions but not a streak per se).
        if (c.sessionsThisWeek >= 5) return "Five sessions this week — you're on fire."
        return null
    }

    // ── Layer 3: day-of-week + time-of-day ──────────────────────────
    private fun dayAndTime(c: Context): String? {
        val isWeekend = c.dayOfWeek == Calendar.SATURDAY || c.dayOfWeek == Calendar.SUNDAY
        val morning   = c.hour in 5..11
        val afternoon = c.hour in 12..17
        val evening   = c.hour in 18..22
        return when {
            c.dayOfWeek == Calendar.MONDAY    && morning   -> "Monday morning — start with a slow scale."
            c.dayOfWeek == Calendar.FRIDAY    && evening   -> "Friday evening — play something you love."
            c.dayOfWeek == Calendar.SATURDAY  && morning   -> "A leisurely Saturday morning. Take your time."
            c.dayOfWeek == Calendar.SUNDAY    && morning   -> "Sunday morning — the cello is patient."
            c.dayOfWeek == Calendar.SUNDAY    && evening   -> "Quiet Sunday evening. A short session?"
            isWeekend                          && afternoon -> "Weekend afternoon — try a long piece."
            else -> null
        }
    }

    // ── Layer 4: evergreen time + season fallback ───────────────────
    private fun timeAndSeason(c: Context): String {
        val timeOfDay = when (c.hour) {
            in 5..11  -> "morning"
            in 12..17 -> "afternoon"
            in 18..22 -> "evening"
            else      -> "late-night"
        }
        return when {
            timeOfDay == "morning"   -> "Good morning — pick your next practice."
            timeOfDay == "afternoon" -> "Good afternoon — a few minutes of cello?"
            timeOfDay == "evening"   -> "Good evening — the strings are waiting."
            else                     -> "Quiet hours. Make it gentle."
        } + seasonalGarnish(c.month)
    }

    /** Tiny seasonal flavour appended to evergreen greetings.  Empty
     *  string most of the year so it stays subtle. */
    private fun seasonalGarnish(month: Int): String = when (month) {
        Calendar.DECEMBER, Calendar.JANUARY, Calendar.FEBRUARY -> ""
        Calendar.JUNE, Calendar.JULY, Calendar.AUGUST          -> ""
        else                                                    -> ""
    }

    /** Convenience builder that pulls calendar fields from [java.util.Calendar.getInstance]. */
    fun nowContext(
        streakDays: Int = 0,
        daysSinceLastPractice: Int? = null,
        minutesSinceLastSession: Long? = null,
        sessionsThisWeek: Int = 0,
        lastSessionPiece: String? = null
    ): Context {
        val cal = Calendar.getInstance()
        return Context(
            hour                    = cal.get(Calendar.HOUR_OF_DAY),
            dayOfWeek               = cal.get(Calendar.DAY_OF_WEEK),
            month                   = cal.get(Calendar.MONTH),
            day                     = cal.get(Calendar.DAY_OF_MONTH),
            streakDays              = streakDays,
            daysSinceLastPractice   = daysSinceLastPractice,
            minutesSinceLastSession = minutesSinceLastSession,
            sessionsThisWeek        = sessionsThisWeek,
            lastSessionPiece        = lastSessionPiece
        )
    }
}
