package com.cellomusic.app.audio.vibrato

/**
 * Beginner vibrato curriculum.
 *
 * A short, opinionated ladder.  Each step defines the target oscillation
 * rate (Hz) and width (cents), the drone note (if the step expects the
 * bow on the string), and the pass threshold: "stay on target for this
 * many seconds continuously".
 *
 * Steps are intentionally ordered from easiest physical motion → to full
 * applied vibrato.  A teacher would teach roughly this sequence in the
 * first few lessons on vibrato; the app's job is to give the student a
 * quantitative mirror between those lessons.
 */
data class VibratoExercise(
    val id: String,
    val title: String,
    val summary: String,                 // one-liner shown on the card
    val instructions: String,            // longer multi-line guidance
    val droneNote: DroneNote?,           // null = silent motion drill
    val targetRateHz: Double,
    val targetWidthCents: Double,
    /** Allowed deviation from the targets for a sample to count as "on". */
    val rateToleranceHz: Double = 0.8,
    val widthToleranceCents: Double = 12.0,
    /** Continuous on-target time to pass. */
    val holdSeconds: Double = 8.0,
    /** If true, rate/width are not evaluated — only the phone's
     *  accelerometer-derived rocking motion matters.  Out of scope for
     *  the first version; kept here so the data model is future-proof. */
    val silentMotionOnly: Boolean = false
) {
    enum class DroneNote(val label: String, val frequencyHz: Double) {
        C2("C2", 65.41),
        G2("G2", 98.00),
        D3("D3", 146.83),
        A3("A3", 220.00)
    }
}

object VibratoCurriculum {

    /** The ordered ladder.  Adding a step = adding one entry. */
    val STEPS: List<VibratoExercise> = listOf(
        VibratoExercise(
            id = "rock_free",
            title = "1. Free Rocking",
            summary = "Feel the motion — no target rate yet",
            instructions = """
                Hold a stopped note on your A string (e.g. second-finger B).
                Bow a steady long tone and gently rock your fingertip back
                and forth.  Don't worry about speed or width — just feel
                the motion, through the pitch, not off it.

                This step passes as soon as we detect a clear oscillation
                of any rate.
            """.trimIndent(),
            droneNote = VibratoExercise.DroneNote.A3,
            targetRateHz = 4.0,
            targetWidthCents = 20.0,
            rateToleranceHz = 3.0,          // wide on purpose
            widthToleranceCents = 40.0,
            holdSeconds = 4.0
        ),
        VibratoExercise(
            id = "pulse_4hz",
            title = "2. Slow Pulse — 4 Hz",
            summary = "Lock the rate to four per second",
            instructions = """
                Still on A-string, second finger.  Aim for four oscillations
                per second — one on each sixteenth-note at 60 BPM.  The
                target line in the graph shows the ideal sine wave; match
                its rate, don't worry about amplitude yet.
            """.trimIndent(),
            droneNote = VibratoExercise.DroneNote.A3,
            targetRateHz = 4.0,
            targetWidthCents = 18.0,
            holdSeconds = 6.0
        ),
        VibratoExercise(
            id = "pulse_5hz",
            title = "3. Standard Pulse — 5 Hz",
            summary = "The bread-and-butter cello rate",
            instructions = """
                Five oscillations per second — the 'default' cello vibrato
                most repertoire expects.  Keep the centerline on the drone;
                aim for ±20 cents of swing.
            """.trimIndent(),
            droneNote = VibratoExercise.DroneNote.D3,
            targetRateHz = 5.0,
            targetWidthCents = 20.0,
            holdSeconds = 8.0
        ),
        VibratoExercise(
            id = "pulse_6hz",
            title = "4. Quick Pulse — 6 Hz",
            summary = "Speed without losing shape",
            instructions = """
                Six oscillations per second.  This is the top of beginner
                territory — don't let the motion collapse into a twitch.
                Stay symmetric.
            """.trimIndent(),
            droneNote = VibratoExercise.DroneNote.G2,
            targetRateHz = 6.0,
            targetWidthCents = 18.0,
            holdSeconds = 6.0
        ),
        VibratoExercise(
            id = "width_narrow",
            title = "5. Narrow Width",
            summary = "Subtle ±10 cent swing",
            instructions = """
                Keep the rate around 5 Hz but narrow the swing — ±10 cents
                only.  This is the sound used in delicate lyric passages
                and is harder than wide vibrato, not easier.
            """.trimIndent(),
            droneNote = VibratoExercise.DroneNote.D3,
            targetRateHz = 5.0,
            targetWidthCents = 10.0,
            widthToleranceCents = 6.0,
            holdSeconds = 6.0
        ),
        VibratoExercise(
            id = "width_wide",
            title = "6. Wide Width",
            summary = "Romantic ±35 cent swing",
            instructions = """
                Broaden the swing to ±35 cents while keeping the pulse
                steady.  Used in expressive romantic passages.  Watch that
                the centerline stays on the pitch — wider swings make
                drift much easier to hear.
            """.trimIndent(),
            droneNote = VibratoExercise.DroneNote.G2,
            targetRateHz = 5.0,
            targetWidthCents = 35.0,
            widthToleranceCents = 12.0,
            holdSeconds = 6.0
        )
    )

    fun byId(id: String): VibratoExercise? = STEPS.firstOrNull { it.id == id }
}
