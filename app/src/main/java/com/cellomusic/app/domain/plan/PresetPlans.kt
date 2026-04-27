package com.cellomusic.app.domain.plan

/**
 * Curated practice plans shipped with the app, spanning skill level
 * (Beginner / Intermediate / Advanced / All-levels) × situation
 * (Warm-up, Daily, Before lesson, Before concert, Cool-down,
 * Sight-reading, Technique focus, Audition prep, Micro, Recovery,
 * Mental).
 *
 * Each plan's blocks weave in the in-app tools and coach modules
 * where they fit pedagogically:
 *   · METRONOME via the existing `bpm` field — auto-starts on the
 *     runner when the block begins.
 *   · TUNER for the opening tuning block of every plan.
 *   · DRONE for sustained-pitch intonation drills.
 *   · DB_METER for monitoring loud passages and hearing safety.
 *   · BOW_COACH for long-tone evenness work.
 *   · VIBRATO_TRAINER for pulse / width drills.
 *   · INTONATION_REVIEW for score-aligned tuning take-throughs.
 *
 * Plans are categorised so the plan list can group + filter them.
 * Adding a plan = appending one entry to [ALL] (or the per-level
 * helper lists), nothing else to wire.
 */
object PresetPlans {

    // ─────────────────────────────────────────────────────────────────
    // BEGINNER
    // ─────────────────────────────────────────────────────────────────

    val BEGINNER_WARMUP = PracticePlan(
        id = "preset_beg_warmup_5",
        name = "Beginner Warm-Up",
        subtitle = "Wake the bow, the ear, and the left hand.",
        description = "Five minutes of gentle warm-up suitable for your first " +
            "year or two of cello.  Focus on posture and a clean open-string sound.",
        level = SkillLevel.BEGINNER,
        situation = PracticeSituation.WARMUP,
        blocks = listOf(
            PracticeBlock(
                title = "Tune up", hint = "Use the Tuner.  C, G, D, A — get them ringing.",
                category = "GENERAL", targetMinutes = 1,
                tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Open-string long tones",
                hint = "Whole bows on each open string. Listen for a smooth, even sound.",
                category = "BOW_TECHNIQUE", targetMinutes = 2,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "First-position D scale",
                hint = "One bow per note at 60 bpm. Keep the elbow easy.",
                category = "SCALES", targetMinutes = 2, bpm = 60
            )
        )
    )

    val BEGINNER_DAILY = PracticePlan(
        id = "preset_beg_daily_15",
        name = "Beginner Daily Practice",
        subtitle = "A balanced 15 minutes for early students.",
        description = "Tune, warm up, scales, then your current piece. Short " +
            "and steady — every day matters more than every minute.",
        level = SkillLevel.BEGINNER,
        situation = PracticeSituation.DAILY,
        blocks = listOf(
            PracticeBlock(
                title = "Tune up", hint = "Tuner first — get the open strings clean.",
                category = "GENERAL", targetMinutes = 1, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Long tones",
                hint = "Two minutes of slow, even open-string bows.",
                category = "BOW_TECHNIQUE", targetMinutes = 2,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "D major scale, slow",
                hint = "One octave at 60 bpm. Match each finger to the string above.",
                category = "SCALES", targetMinutes = 3, bpm = 60
            ),
            PracticeBlock(
                title = "Drone-along intonation",
                hint = "Open the Drone in D and play your scale alongside it.",
                category = "INTONATION", targetMinutes = 3,
                tool = BlockTool.DRONE, toolNote = "D"
            ),
            PracticeBlock(
                title = "Today's piece",
                hint = "Pick the trickiest line and play it three times slowly.",
                category = "MEMORIZATION", targetMinutes = 5
            ),
            PracticeBlock(
                title = "End on a favourite",
                hint = "One easy phrase you love. Leave smiling.",
                category = "GENERAL", targetMinutes = 1
            )
        )
    )

    val BEGINNER_BEFORE_LESSON = PracticePlan(
        id = "preset_beg_lesson_15",
        name = "Beginner Lesson Prep",
        subtitle = "Right before your next lesson.",
        description = "A focused 15 minutes to be ready for your teacher: " +
            "tune, scale in the lesson key, then the piece you've been working on.",
        level = SkillLevel.BEGINNER,
        situation = PracticeSituation.BEFORE_LESSON,
        blocks = listOf(
            PracticeBlock(
                title = "Tune precisely", hint = "Tuner — within ±5 cents on every string.",
                category = "GENERAL", targetMinutes = 2, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Lesson-key scale",
                hint = "One octave, slow.  60 bpm.  Listen for clean intervals.",
                category = "SCALES", targetMinutes = 4, bpm = 60
            ),
            PracticeBlock(
                title = "Lesson piece — slow",
                hint = "Play the whole piece at half tempo. Don't stop for mistakes.",
                category = "MEMORIZATION", targetMinutes = 5
            ),
            PracticeBlock(
                title = "Lesson piece — at tempo",
                hint = "One run at the right speed. Relax the bow arm.",
                category = "MEMORIZATION", targetMinutes = 4
            )
        )
    )

    val BEGINNER_SIGHT_READING = PracticePlan(
        id = "preset_beg_sight_10",
        name = "Beginner Sight-Reading",
        subtitle = "Ten minutes of fresh notation.",
        description = "Open three short pieces you've never played and read " +
            "them through slowly.  Mistakes are fine — keep going.",
        level = SkillLevel.BEGINNER,
        situation = PracticeSituation.SIGHT_READING,
        blocks = listOf(
            PracticeBlock(
                title = "Tune", hint = "Quick tune-up before reading.",
                category = "GENERAL", targetMinutes = 1, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "First piece",
                hint = "Slow.  Don't rewind.  Eyes ahead.",
                category = "SIGHT_READING", targetMinutes = 3, bpm = 50
            ),
            PracticeBlock(
                title = "Second piece",
                hint = "A bit faster if you can.  Keep the pulse steady.",
                category = "SIGHT_READING", targetMinutes = 3, bpm = 60
            ),
            PracticeBlock(
                title = "Third piece",
                hint = "One you find harder. Go slowly enough to keep going.",
                category = "SIGHT_READING", targetMinutes = 3, bpm = 50
            )
        )
    )

    // ─────────────────────────────────────────────────────────────────
    // INTERMEDIATE
    // ─────────────────────────────────────────────────────────────────

    val INTERMEDIATE_WARMUP = PracticePlan(
        id = "preset_int_warmup_8",
        name = "Intermediate Warm-Up",
        subtitle = "Bow, scale, double-stops.",
        description = "Eight minutes that wake the bow arm, set the ear, and " +
            "loosen the left hand for two-octave work.",
        level = SkillLevel.INTERMEDIATE,
        situation = PracticeSituation.WARMUP,
        blocks = listOf(
            PracticeBlock(
                title = "Tune", hint = "Open strings + check the perfect fifths.",
                category = "GENERAL", targetMinutes = 1, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Long tones with bow coach",
                hint = "Aim for evenness above 80%.  Watch the strip.",
                category = "BOW_TECHNIQUE", targetMinutes = 3,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "Two-octave G major scale",
                hint = "72 bpm.  Two notes per bow on the way up, slurred 4 down.",
                category = "SCALES", targetMinutes = 2, bpm = 72
            ),
            PracticeBlock(
                title = "Open-string double stops",
                hint = "G+D, D+A, A+E — long bows. Tune the fifth by ear.",
                category = "INTONATION", targetMinutes = 2
            )
        )
    )

    val INTERMEDIATE_DAILY = PracticePlan(
        id = "preset_int_daily_25",
        name = "Intermediate Daily Practice",
        subtitle = "A complete 25-minute routine.",
        description = "A balanced session: tune, bow work, scales & arpeggios, " +
            "etude, repertoire, and a few minutes of sight-reading to close.",
        level = SkillLevel.INTERMEDIATE,
        situation = PracticeSituation.DAILY,
        blocks = listOf(
            PracticeBlock(
                title = "Tune", hint = "Tuner first.",
                category = "GENERAL", targetMinutes = 1, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Bow drill",
                hint = "8-second long tones on G string at mf — chase 90% evenness.",
                category = "BOW_TECHNIQUE", targetMinutes = 4,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "Scales — two octaves",
                hint = "Today's key, ascending and descending.  72 bpm.",
                category = "SCALES", targetMinutes = 4, bpm = 72
            ),
            PracticeBlock(
                title = "Arpeggios",
                hint = "Same key.  Hear the harmony under each shape.",
                category = "SCALES", targetMinutes = 3, bpm = 72
            ),
            PracticeBlock(
                title = "Etude",
                hint = "One technical study.  Just the tricky passage.",
                category = "GENERAL", targetMinutes = 5, bpm = 80
            ),
            PracticeBlock(
                title = "Repertoire",
                hint = "Musical intent first, accuracy second.",
                category = "MEMORIZATION", targetMinutes = 6
            ),
            PracticeBlock(
                title = "Sight-read to close",
                hint = "A new short piece.  Eyes ahead.",
                category = "SIGHT_READING", targetMinutes = 2, bpm = 60
            )
        )
    )

    val INTERMEDIATE_BEFORE_LESSON = PracticePlan(
        id = "preset_int_lesson_25",
        name = "Intermediate Lesson Prep",
        subtitle = "Be ready for your teacher.",
        description = "Twenty-five minutes focused on the etude + lesson piece, " +
            "with a quick scale in the relevant key.",
        level = SkillLevel.INTERMEDIATE,
        situation = PracticeSituation.BEFORE_LESSON,
        blocks = listOf(
            PracticeBlock(
                title = "Tune precisely", hint = "Tuner — every string within ±3 cents.",
                category = "GENERAL", targetMinutes = 2, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Scale in the lesson key",
                hint = "Two octaves, clean shifts.  80 bpm.",
                category = "SCALES", targetMinutes = 4, bpm = 80
            ),
            PracticeBlock(
                title = "Etude — problem passage",
                hint = "Slow.  Hands separately if it helps.",
                category = "INTONATION", targetMinutes = 7, bpm = 70
            ),
            PracticeBlock(
                title = "Lesson piece — slow run",
                hint = "Half tempo.  Stop only at hard spots.",
                category = "MEMORIZATION", targetMinutes = 6
            ),
            PracticeBlock(
                title = "Lesson piece — at tempo",
                hint = "One musical, complete pass.",
                category = "MEMORIZATION", targetMinutes = 6
            )
        )
    )

    val INTERMEDIATE_BEFORE_CONCERT = PracticePlan(
        id = "preset_int_concert_40",
        name = "Pre-Concert Routine",
        subtitle = "Performance day — confidence over reps.",
        description = "Forty minutes designed for the day of a concert: " +
            "warm up gently, run problem spots once, then a single full " +
            "performance pass.  Don't over-practice.",
        level = SkillLevel.INTERMEDIATE,
        situation = PracticeSituation.BEFORE_CONCERT,
        blocks = listOf(
            PracticeBlock(
                title = "Tune carefully", hint = "Open strings + first finger checks.",
                category = "GENERAL", targetMinutes = 2, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Gentle bow warm-up",
                hint = "Long tones.  Don't fight the arm.",
                category = "BOW_TECHNIQUE", targetMinutes = 5,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "Concert key scale",
                hint = "Two octaves, gentle.  72 bpm.",
                category = "SCALES", targetMinutes = 3, bpm = 72
            ),
            PracticeBlock(
                title = "Problem spots — once each",
                hint = "Three or four passages.  No more than two takes per spot.",
                category = "INTONATION", targetMinutes = 12
            ),
            PracticeBlock(
                title = "Intonation Review run",
                hint = "Open Intonation Review on the concert piece.  See how it sat.",
                category = "INTONATION", targetMinutes = 8,
                tool = BlockTool.INTONATION_REVIEW
            ),
            PracticeBlock(
                title = "Full performance pass",
                hint = "Pretend the audience is here. Don't restart.",
                category = "MEMORIZATION", targetMinutes = 10
            )
        )
    )

    val INTERMEDIATE_TECHNIQUE = PracticePlan(
        id = "preset_int_tech_30",
        name = "Technique Focus",
        subtitle = "Bow · Intonation · Vibrato.",
        description = "Half an hour of pure technique work, rotating through " +
            "the three coaches.  Ideal between repertoire-heavy days.",
        level = SkillLevel.INTERMEDIATE,
        situation = PracticeSituation.TECHNIQUE_FOCUS,
        blocks = listOf(
            PracticeBlock(
                title = "Tune", hint = "Quick tuner check.",
                category = "GENERAL", targetMinutes = 1, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Bow Coach drill",
                hint = "Long-Tone Drill — G string, mf, 8s × 8 strokes.",
                category = "BOW_TECHNIQUE", targetMinutes = 8,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "Drone intonation",
                hint = "Drone on D — play the D major scale slowly against it.",
                category = "INTONATION", targetMinutes = 8,
                tool = BlockTool.DRONE, toolNote = "D"
            ),
            PracticeBlock(
                title = "Vibrato pulses",
                hint = "Vibrato Trainer — pulse drill on each finger.",
                category = "VIBRATO", targetMinutes = 8,
                tool = BlockTool.VIBRATO_TRAINER
            ),
            PracticeBlock(
                title = "Free integration",
                hint = "Apply what you just worked on to one phrase from your piece.",
                category = "MEMORIZATION", targetMinutes = 5
            )
        )
    )

    val INTERMEDIATE_COOL_DOWN = PracticePlan(
        id = "preset_int_cool_5",
        name = "Cool-Down",
        subtitle = "Five minutes to close the practice.",
        description = "End the session on something good.  Soft long tones, " +
            "a favourite phrase, no judgement.",
        level = SkillLevel.INTERMEDIATE,
        situation = PracticeSituation.COOL_DOWN,
        blocks = listOf(
            PracticeBlock(
                title = "Soft long tones",
                hint = "Quiet open strings.  Watch the bow arm relax.",
                category = "BOW_TECHNIQUE", targetMinutes = 2
            ),
            PracticeBlock(
                title = "Favourite phrase",
                hint = "Whatever you most enjoy playing right now.",
                category = "GENERAL", targetMinutes = 3
            )
        )
    )

    // ─────────────────────────────────────────────────────────────────
    // ADVANCED
    // ─────────────────────────────────────────────────────────────────

    val ADVANCED_WARMUP = PracticePlan(
        id = "preset_adv_warmup_10",
        name = "Advanced Warm-Up",
        subtitle = "Comprehensive pre-practice prep.",
        description = "Ten minutes of focused scales, double-stops and bow work " +
            "to put the instrument and the player on the same page.",
        level = SkillLevel.ADVANCED,
        situation = PracticeSituation.WARMUP,
        blocks = listOf(
            PracticeBlock(
                title = "Tune precisely", hint = "Open strings + harmonics check.",
                category = "GENERAL", targetMinutes = 1, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Bow Coach long tones",
                hint = "All four strings, mf.  Aim for 90%+ evenness.",
                category = "BOW_TECHNIQUE", targetMinutes = 3,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "Three-octave scale",
                hint = "Today's key.  Slurred 4 + 4.  84 bpm.",
                category = "SCALES", targetMinutes = 3, bpm = 84
            ),
            PracticeBlock(
                title = "Double-stop scale",
                hint = "Thirds or sixths in the same key.  Slowly, listening.",
                category = "INTONATION", targetMinutes = 3
            )
        )
    )

    val ADVANCED_DAILY = PracticePlan(
        id = "preset_adv_daily_45",
        name = "Advanced Daily Practice",
        subtitle = "Full pro-style routine.",
        description = "A 45-minute session: warm-up, scales, etude, repertoire " +
            "deep work, and a closing musical pass.",
        level = SkillLevel.ADVANCED,
        situation = PracticeSituation.DAILY,
        blocks = listOf(
            PracticeBlock(
                title = "Tune", hint = "Open strings + first-finger fifths.",
                category = "GENERAL", targetMinutes = 2, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Bow long-tone drill",
                hint = "Long-Tone Drill — D string, f, 12s × 4 strokes.",
                category = "BOW_TECHNIQUE", targetMinutes = 6,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "Three-octave scales & arpeggios",
                hint = "Today's key.  Various bowings.  84 bpm.",
                category = "SCALES", targetMinutes = 8, bpm = 84
            ),
            PracticeBlock(
                title = "Double-stops",
                hint = "Thirds, sixths, octaves.  Drone in the key.",
                category = "INTONATION", targetMinutes = 6,
                tool = BlockTool.DRONE
            ),
            PracticeBlock(
                title = "Etude",
                hint = "Today's study.  Trouble spots first, then a clean pass.",
                category = "GENERAL", targetMinutes = 8, bpm = 80
            ),
            PracticeBlock(
                title = "Repertoire — deep work",
                hint = "Slow, isolating, thinking.  No mindless run-throughs.",
                category = "MEMORIZATION", targetMinutes = 12
            ),
            PracticeBlock(
                title = "Closing musical pass",
                hint = "One full, expressive run of something you love.",
                category = "GENERAL", targetMinutes = 3
            )
        )
    )

    val ADVANCED_BEFORE_CONCERT = PracticePlan(
        id = "preset_adv_concert_60",
        name = "Concert-Day Performance Sim",
        subtitle = "60-minute pre-recital routine.",
        description = "A focused hour the day of a concert.  Build heat slowly, " +
            "use the Intonation Review for the actual programme, then a single " +
            "full simulation under performance conditions.",
        level = SkillLevel.ADVANCED,
        situation = PracticeSituation.BEFORE_CONCERT,
        blocks = listOf(
            PracticeBlock(
                title = "Tune", hint = "Tuner first.",
                category = "GENERAL", targetMinutes = 2, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Gentle bow warm-up",
                hint = "Don't grind. Long, quiet tones.",
                category = "BOW_TECHNIQUE", targetMinutes = 5,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "Scale in concert key",
                hint = "Three octaves at performance tempo.",
                category = "SCALES", targetMinutes = 5, bpm = 84
            ),
            PracticeBlock(
                title = "Programme — problem spots",
                hint = "Three or four passages.  Two takes max each.",
                category = "INTONATION", targetMinutes = 18
            ),
            PracticeBlock(
                title = "Intonation Review take",
                hint = "Open the Intonation Review on the concert score.",
                category = "INTONATION", targetMinutes = 12,
                tool = BlockTool.INTONATION_REVIEW
            ),
            PracticeBlock(
                title = "Full performance pass",
                hint = "Hall lights on. Don't restart for any reason.",
                category = "MEMORIZATION", targetMinutes = 15
            ),
            PracticeBlock(
                title = "Settle",
                hint = "Put the instrument down. You're ready.",
                category = "GENERAL", targetMinutes = 3
            )
        )
    )

    val ADVANCED_AUDITION_PREP = PracticePlan(
        id = "preset_adv_audition_30",
        name = "Audition Excerpts",
        subtitle = "Pin-point excerpt work.",
        description = "Half an hour rotating through the standard cello excerpts " +
            "you're preparing.  Tempo discipline, intonation, then a clean take.",
        level = SkillLevel.ADVANCED,
        situation = PracticeSituation.AUDITION_PREP,
        blocks = listOf(
            PracticeBlock(
                title = "Tune", hint = "Be ruthless.",
                category = "GENERAL", targetMinutes = 1, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Excerpt 1 — slow",
                hint = "Half tempo.  Every shift, every string crossing.",
                category = "INTONATION", targetMinutes = 6, bpm = 60
            ),
            PracticeBlock(
                title = "Excerpt 1 — at tempo",
                hint = "Two clean takes.  Stop only if obviously wrong.",
                category = "MEMORIZATION", targetMinutes = 4
            ),
            PracticeBlock(
                title = "Excerpt 2 — slow",
                hint = "Same drill.",
                category = "INTONATION", targetMinutes = 6, bpm = 60
            ),
            PracticeBlock(
                title = "Excerpt 2 — at tempo",
                hint = "Two takes.",
                category = "MEMORIZATION", targetMinutes = 4
            ),
            PracticeBlock(
                title = "Intonation Review on the excerpt",
                hint = "Open the Intonation Review and see how it really sat.",
                category = "INTONATION", targetMinutes = 6,
                tool = BlockTool.INTONATION_REVIEW
            ),
            PracticeBlock(
                title = "Closing pass",
                hint = "One excerpt, full performance.",
                category = "MEMORIZATION", targetMinutes = 3
            )
        )
    )

    val ADVANCED_SLOW_PRACTICE = PracticePlan(
        id = "preset_adv_slow_30",
        name = "Slow Practice Session",
        subtitle = "Under-tempo deep work.",
        description = "Half an hour at 50–70% tempo.  Catches the things fast " +
            "playing hides.  Ideal for the day after a heavy rehearsal.",
        level = SkillLevel.ADVANCED,
        situation = PracticeSituation.TECHNIQUE_FOCUS,
        blocks = listOf(
            PracticeBlock(
                title = "Tune", hint = "Quick tuner pass.",
                category = "GENERAL", targetMinutes = 1, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "Bow under tempo",
                hint = "Long tones at half speed. Bow Coach: chase 95% evenness.",
                category = "BOW_TECHNIQUE", targetMinutes = 6,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "Scale at half tempo",
                hint = "Three octaves, 50 bpm.  Hear every interval.",
                category = "SCALES", targetMinutes = 6, bpm = 50
            ),
            PracticeBlock(
                title = "Repertoire under tempo",
                hint = "Half tempo throughout.  No restarts.",
                category = "MEMORIZATION", targetMinutes = 12
            ),
            PracticeBlock(
                title = "One pass at tempo",
                hint = "See what stayed.  Resist the urge to chase fast.",
                category = "MEMORIZATION", targetMinutes = 5
            )
        )
    )

    // ─────────────────────────────────────────────────────────────────
    // ALL LEVELS
    // ─────────────────────────────────────────────────────────────────

    val QUICK_WARMUP = PracticePlan(
        id = "preset_warmup_5",
        name = "Quick Warm-Up",
        subtitle = "Five-minute classic.",
        description = "A short pre-practice warm-up.  Free the arm, set the ear, " +
            "wake the left hand.",
        level = SkillLevel.ALL_LEVELS,
        situation = PracticeSituation.WARMUP,
        blocks = listOf(
            PracticeBlock(
                title = "Bow long tones",
                hint = "Whole bows on open D.  Listen for a steady, clean sound.",
                category = "BOW_TECHNIQUE", targetMinutes = 1,
                tool = BlockTool.BOW_COACH
            ),
            PracticeBlock(
                title = "C major scale",
                hint = "Two octaves, slowly.  One bow per note at 60 bpm.",
                category = "SCALES", targetMinutes = 2, bpm = 60
            ),
            PracticeBlock(
                title = "Open-string intonation",
                hint = "Tune each finger against the open string above.  Listen for beats.",
                category = "INTONATION", targetMinutes = 2,
                tool = BlockTool.DRONE
            )
        )
    )

    val MICRO_PRACTICE = PracticePlan(
        id = "preset_micro_3",
        name = "Micro-Practice",
        subtitle = "Three minutes is better than zero.",
        description = "When you really only have a moment.  One scale, one " +
            "phrase, done.  Streak preserved.",
        level = SkillLevel.ALL_LEVELS,
        situation = PracticeSituation.MICRO,
        blocks = listOf(
            PracticeBlock(
                title = "Tune", hint = "Even just the A.",
                category = "GENERAL", targetMinutes = 1, tool = BlockTool.TUNER
            ),
            PracticeBlock(
                title = "One scale",
                hint = "Whatever's on your mind right now.",
                category = "SCALES", targetMinutes = 1, bpm = 72
            ),
            PracticeBlock(
                title = "One phrase you love",
                hint = "End on a high.",
                category = "GENERAL", targetMinutes = 1
            )
        )
    )

    val RECOVERY_DAY = PracticePlan(
        id = "preset_recovery_10",
        name = "Recovery Day",
        subtitle = "Light hands. Quiet bow.",
        description = "Ten gentle minutes for after a heavy rehearsal or when " +
            "the arm feels tired.  Loud playing is forbidden — watch the dB Meter.",
        level = SkillLevel.ALL_LEVELS,
        situation = PracticeSituation.RECOVERY,
        blocks = listOf(
            PracticeBlock(
                title = "Sound-level check",
                hint = "Open dB Meter.  Stay below 75 dB throughout.",
                category = "GENERAL", targetMinutes = 1,
                tool = BlockTool.DB_METER
            ),
            PracticeBlock(
                title = "Quiet long tones",
                hint = "Whisper-quiet open strings.  Long bows.",
                category = "BOW_TECHNIQUE", targetMinutes = 3
            ),
            PracticeBlock(
                title = "Drone-along scale",
                hint = "Drone on G.  Scale in G slowly, mp.",
                category = "INTONATION", targetMinutes = 3,
                tool = BlockTool.DRONE, toolNote = "G"
            ),
            PracticeBlock(
                title = "One favourite phrase",
                hint = "Soft and easy.  Put the cello down feeling kind.",
                category = "GENERAL", targetMinutes = 3
            )
        )
    )

    val MENTAL_PRACTICE = PracticePlan(
        id = "preset_mental_15",
        name = "Mental Practice",
        subtitle = "No instrument required.",
        description = "Fifteen minutes of score-only work.  Listen to a " +
            "recording, mark passages, hear the music in your head.  Counts " +
            "in your journal — your mind is the instrument too.",
        level = SkillLevel.ALL_LEVELS,
        situation = PracticeSituation.MENTAL,
        blocks = listOf(
            PracticeBlock(
                title = "Listen — full piece",
                hint = "A trusted recording, score in hand.",
                category = "MEMORIZATION", targetMinutes = 6
            ),
            PracticeBlock(
                title = "Mark the score",
                hint = "Bowings, breaths, anything that surprised you.",
                category = "MEMORIZATION", targetMinutes = 4
            ),
            PracticeBlock(
                title = "Visualise a tricky passage",
                hint = "Eyes closed.  Hear it perfectly, fingers moving silently.",
                category = "MEMORIZATION", targetMinutes = 5
            )
        )
    )

    // ─────────────────────────────────────────────────────────────────
    // Catalogue
    // ─────────────────────────────────────────────────────────────────

    val ALL: List<PracticePlan> = listOf(
        // Beginner
        BEGINNER_WARMUP, BEGINNER_DAILY, BEGINNER_BEFORE_LESSON, BEGINNER_SIGHT_READING,
        // Intermediate
        INTERMEDIATE_WARMUP, INTERMEDIATE_DAILY, INTERMEDIATE_BEFORE_LESSON,
        INTERMEDIATE_BEFORE_CONCERT, INTERMEDIATE_TECHNIQUE, INTERMEDIATE_COOL_DOWN,
        // Advanced
        ADVANCED_WARMUP, ADVANCED_DAILY, ADVANCED_BEFORE_CONCERT,
        ADVANCED_AUDITION_PREP, ADVANCED_SLOW_PRACTICE,
        // All levels
        QUICK_WARMUP, MICRO_PRACTICE, RECOVERY_DAY, MENTAL_PRACTICE
    )

    fun byId(id: String): PracticePlan? = ALL.firstOrNull { it.id == id }

    /** Filter plans by skill level.  ALL_LEVELS plans always pass through;
     *  passing [SkillLevel.ALL_LEVELS] returns the entire catalogue. */
    fun forLevel(level: SkillLevel): List<PracticePlan> =
        if (level == SkillLevel.ALL_LEVELS) ALL
        else ALL.filter { it.level == level || it.level == SkillLevel.ALL_LEVELS }

    /** Group a plan list by [PracticeSituation], preserving the
     *  enum's [PracticeSituation.groupOrder] for stable section
     *  ordering on the list screen. */
    fun groupBySituation(plans: List<PracticePlan>): List<Pair<PracticeSituation, List<PracticePlan>>> =
        plans.groupBy { it.situation }
            .toList()
            .sortedBy { it.first.groupOrder }
}
