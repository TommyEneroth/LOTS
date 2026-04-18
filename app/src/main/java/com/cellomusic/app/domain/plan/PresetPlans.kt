package com.cellomusic.app.domain.plan

/**
 * Ships three curated practice plans: a 5-minute quick warm-up, a
 * 20-minute daily routine, and a 30-minute lesson-prep drill.
 *
 * The three lengths cover the common "I only have 5 minutes" / "this is my
 * daily practice" / "my lesson is in 30 minutes" situations.  Categories
 * (SCALES / INTONATION / BOW_TECHNIQUE / MEMORIZATION / SIGHT_READING /
 * GENERAL) match the Journal's category strings so each logged block rolls
 * into the same per-category analytics the rest of the app uses.
 */
object PresetPlans {

    val QUICK_WARMUP = PracticePlan(
        id = "preset_warmup_5",
        name = "Quick Warm-Up (5 min)",
        description = "A short pre-practice warm-up. Free the arm, set the " +
            "ear, wake the left hand.",
        blocks = listOf(
            PracticeBlock(
                title = "Bow Long Tones",
                hint = "Whole bows on open D. Listen for a steady, clean sound.",
                category = "BOW_TECHNIQUE",
                targetMinutes = 1,
                bpm = 0
            ),
            PracticeBlock(
                title = "C Major Scale",
                hint = "Two octaves, slowly. One bow per note at 60 bpm.",
                category = "SCALES",
                targetMinutes = 2,
                bpm = 60
            ),
            PracticeBlock(
                title = "Open-String Intonation",
                hint = "Tune each finger against the open string above. Listen for beats.",
                category = "INTONATION",
                targetMinutes = 2,
                bpm = 0
            )
        )
    )

    val DAILY_ROUTINE = PracticePlan(
        id = "preset_daily_20",
        name = "Daily Routine (20 min)",
        description = "A balanced 20-minute session covering bow, left hand, " +
            "and musicianship.",
        blocks = listOf(
            PracticeBlock(
                title = "Bow Long Tones",
                hint = "Four bows on each open string. Think rich, warm sound.",
                category = "BOW_TECHNIQUE",
                targetMinutes = 2,
                bpm = 0
            ),
            PracticeBlock(
                title = "Scales",
                hint = "Pick a key and run a 2-octave scale. Ascending AND descending.",
                category = "SCALES",
                targetMinutes = 3,
                bpm = 72
            ),
            PracticeBlock(
                title = "Arpeggios",
                hint = "Same key as the scale. Hear the harmony under the shape.",
                category = "SCALES",
                targetMinutes = 3,
                bpm = 72
            ),
            PracticeBlock(
                title = "Etude",
                hint = "Tackle one technical study — just the tricky section if short on time.",
                category = "GENERAL",
                targetMinutes = 5,
                bpm = 80
            ),
            PracticeBlock(
                title = "Repertoire",
                hint = "Your current piece. Musical intent first, accuracy second.",
                category = "MEMORIZATION",
                targetMinutes = 5,
                bpm = 0
            ),
            PracticeBlock(
                title = "Free Play",
                hint = "Improvise, noodle, or sight-read. End on something that feels good.",
                category = "SIGHT_READING",
                targetMinutes = 2,
                bpm = 0
            )
        )
    )

    val LESSON_PREP = PracticePlan(
        id = "preset_lesson_30",
        name = "Lesson Prep (30 min)",
        description = "A focused run-through before the lesson: warm-up, " +
            "technique, lesson piece, cool-down.",
        blocks = listOf(
            PracticeBlock(
                title = "Warm-Up",
                hint = "Long bows + a scale in the key of today's piece.",
                category = "BOW_TECHNIQUE",
                targetMinutes = 3,
                bpm = 0
            ),
            PracticeBlock(
                title = "Scales & Arpeggios",
                hint = "Same key as the piece. Two octaves, clean shifts.",
                category = "SCALES",
                targetMinutes = 5,
                bpm = 80
            ),
            PracticeBlock(
                title = "Etude Focus",
                hint = "The technical passage you struggled with last week.",
                category = "INTONATION",
                targetMinutes = 10,
                bpm = 80
            ),
            PracticeBlock(
                title = "Lesson Piece",
                hint = "Full run + isolate any bar you're not sure about.",
                category = "MEMORIZATION",
                targetMinutes = 10,
                bpm = 0
            ),
            PracticeBlock(
                title = "Cool-Down",
                hint = "A favourite phrase, played beautifully. Leave feeling good.",
                category = "GENERAL",
                targetMinutes = 2,
                bpm = 0
            )
        )
    )

    val ALL: List<PracticePlan> = listOf(QUICK_WARMUP, DAILY_ROUTINE, LESSON_PREP)

    fun byId(id: String): PracticePlan? = ALL.firstOrNull { it.id == id }
}
