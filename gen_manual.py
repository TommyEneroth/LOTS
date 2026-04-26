"""Generate manual.pdf for Lord of the Strings — April 2026 update.

Run from the repo root:  python gen_manual.py
Writes manual.pdf next to this script.
"""
import os
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import mm
from reportlab.lib.colors import HexColor
from reportlab.platypus import (
    SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, PageBreak
)

W, H = A4
styles = getSampleStyleSheet()
gold = HexColor("#8A6E2A")

# Custom styles
styles.add(ParagraphStyle("DocTitle", parent=styles["Title"], fontSize=22,
                          spaceAfter=4, textColor=HexColor("#1A1A1A")))
styles.add(ParagraphStyle("DocSub", parent=styles["Normal"], fontSize=12,
                          textColor=HexColor("#555555"), spaceAfter=20))
styles.add(ParagraphStyle("H1", parent=styles["Heading1"], fontSize=16,
                          spaceBefore=18, spaceAfter=8))
styles.add(ParagraphStyle("H2", parent=styles["Heading2"], fontSize=13,
                          spaceBefore=14, spaceAfter=6))
styles.add(ParagraphStyle("Body", parent=styles["Normal"], fontSize=10,
                          leading=14, spaceAfter=6))
styles.add(ParagraphStyle("MyBullet", parent=styles["Normal"], fontSize=10,
                          leading=14, leftIndent=16, bulletIndent=4,
                          spaceAfter=4))
styles.add(ParagraphStyle("SmallNote", parent=styles["Normal"], fontSize=9,
                          leading=12, textColor=HexColor("#666666"),
                          spaceAfter=4, leftIndent=16))

def b(txt): return f"<b>{txt}</b>"
def i(txt): return f"<i>{txt}</i>"
def bullet(txt): return Paragraph(f"• {txt}", styles["MyBullet"])
def note(txt):  return Paragraph(txt, styles["SmallNote"])

OUTPUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "manual.pdf")
doc = SimpleDocTemplate(
    OUTPUT,
    pagesize=A4,
    leftMargin=25*mm, rightMargin=25*mm,
    topMargin=20*mm, bottomMargin=20*mm,
)

story = []
P = lambda t, s="Body": Paragraph(t, styles[s])

# ── Title ────────────────────────────────────────────────────────
story.append(P("Lord of the Strings", "DocTitle"))
story.append(P("User Manual · April 2026", "DocSub"))
story.append(P(
    "This manual covers installation, navigation, and every feature of the Lord of the Strings "
    "cello practice app. The app is organised around a Hub menu that branches into the Library, "
    "Tools (metronome / tuner / drone / dB meter), Coach (bow / vibrato / intonation), and the "
    "Journal.", "Body"))

# ═══════════════════════════════════════════════════════════════════
# 1. Installation Guide
# ═══════════════════════════════════════════════════════════════════
story.append(P("1. Installation Guide", "H1"))

story.append(P("A. Prerequisites", "H2"))
story.append(bullet(f"{b('Mobile:')} An Android device or emulator running API 26 (Android 8.0) or higher."))
story.append(bullet(f"{b('Development:')} Android Studio Hedgehog (2023.1.1) or newer and JDK 17."))
story.append(bullet(f"{b('Server (Optional for OMR):')} Python 3.10+ and Poppler (for PDF rendering), or Docker."))

story.append(P("B. Setting up the Android App", "H2"))
story.append(bullet(f"{b('1. Clone the Repository:')} <font face='Courier'>git clone https://github.com/tommyeneroth-lab/LordOfTheStrings.git</font>"))
story.append(bullet(f"{b('2. Open in Android Studio:')} Select File → Open and navigate to the project folder."))
story.append(bullet(f"{b('3. Sync and Build:')} Wait for Gradle to finish syncing, then click Run to install the app on your device."))

story.append(P("C. Setting up the OMR Server", "H2"))
story.append(P(
    "To use advanced score scanning (PDF/JPEG), you must host the companion server:", "Body"))
story.append(bullet(f"{b('1.')} Navigate to Server Folder: <font face='Courier'>cd server</font>."))
story.append(bullet(f"{b('2.')} Install Dependencies: <font face='Courier'>pip install -r requirements.txt</font>."))
story.append(bullet(f"{b('3.')} Run Server: <font face='Courier'>python omr_server.py</font> (default port 5000)."))
story.append(bullet(f"{b('4.')} Connect App: In the Android app, go to Settings (Hub → More → Settings) and enter your server’s IP address (e.g., http://192.168.1.x:5000). Tap Test Connection to verify."))
story.append(note(
    f"{b('Docker alternative:')} Run <font face='Courier'>docker build -t omr-server ./server</font> then "
    "<font face='Courier'>docker run -p 5000:5000 omr-server</font>."))

# ═══════════════════════════════════════════════════════════════════
# 2. Navigating the App: the Hub
# ═══════════════════════════════════════════════════════════════════
story.append(P("2. Navigating the App: the Hub", "H1"))
story.append(P(
    "After the splash screen, the app lands on the Hub — a vertical menu of sections, each a "
    "grid of tiles. Tapping a tile opens that feature; the back gesture returns to the Hub.", "Body"))

story.append(P("Hub Sections", "H2"))
story.append(bullet(f"{b('Practice')} — Library, Scale Trainer, Practice Plans, Journal."))
story.append(bullet(f"{b('Tools')} — Metronome, Tuner, Drone, dB Meter."))
story.append(bullet(f"{b('Coach')} — Bow Coach, Vibrato Trainer, Intonation Review."))
story.append(bullet(f"{b('More')} — Settings."))

story.append(P("Resume Last Practice", "H2"))
story.append(P(
    "When you return to the Hub after using a feature, a “Resume last practice” row "
    "appears at the top so you can jump straight back into where you left off.", "Body"))

story.append(P("Home-screen Long-press Shortcuts", "H2"))
story.append(P(
    "Long-press the app icon on your home screen for direct shortcuts to Warm-Up, Metronome, and "
    "Journal — no need to walk through the Hub.", "Body"))

story.append(P("Tablet Layout", "H2"))
story.append(P(
    "On screens 600 dp wide and up (most tablets, landscape phones), the Hub becomes a side "
    "Navigation Rail with the same sections, leaving more vertical room for the active feature.",
    "Body"))

story.append(P("Splash Screen", "H2"))
story.append(P(
    "When the app launches, a full-screen splash plays ambient cello music (“Sovereign Timber”). "
    "A randomly selected inspirational quote from a famous cellist is displayed at the top of the "
    "screen — drawn from 20 quotes by Pablo Casals, Yo-Yo Ma, Jacqueline du Pré, "
    "Mstislav Rostropovich, and others. Tap anywhere to enter the Hub.", "Body"))

# ═══════════════════════════════════════════════════════════════════
# 3. Practice
# ═══════════════════════════════════════════════════════════════════
story.append(P("3. Practice", "H1"))

# Library
story.append(P("Score Library &amp; Importing", "H2"))
story.append(bullet(f"{b('View Library:')} The Library lists all saved scores with badges indicating their source (PDF, XML, MIDI, etc.). Toggle between grid and list views."))
story.append(bullet(f"{b('Import MusicXML:')} Recommended for the highest notation fidelity. Tap the + button and select a .musicxml or .xml file."))
story.append(bullet(f"{b('Import MIDI:')} Tap + and select a .mid file. The app parses it into editable notation."))
story.append(bullet(f"{b('Scan Scores:')} Tap + and choose Camera or PDF. If the OMR server is configured in Settings, the app processes the image into digital notation; otherwise a lower-accuracy on-device fallback is used."))
story.append(bullet(f"{b('Built-in Library:')} The app ships with Bach Cello Suites Nos. 1 and 4 in MIDI format, ready to play."))
story.append(bullet(f"{b('Search &amp; Sort:')} Use the search bar and sort options (title, date, favorites) to organise your collection."))

# Score Viewer
story.append(P("Score Viewer &amp; Playback", "H2"))
story.append(bullet(f"{b('Navigation:')} Use pinch-to-zoom and pan gestures to move around the music. Rotate your device for landscape mode with a wider score view."))
story.append(bullet(f"{b('Playback:')} Tap play to hear the score rendered via the built-in CelloSynthesizer — a custom PCM audio engine producing cello-like tones in real time. A playback cursor highlights the current note, and the screen auto-scrolls to keep upcoming notes in view."))
story.append(bullet(f"{b('Speed Control:')} Adjust the playback tempo with the speed slider."))
story.append(bullet(f"{b('Editing:')} Select any note to change its pitch, duration, or clef. You can also delete notes or add articulations."))
story.append(bullet(f"{b('Fingering Advisor:')} Toggle to see suggested cello fingerings and position markers (Roman numerals I–IV)."))

# Scale Trainer
story.append(P("Scale &amp; Arpeggio Trainer", "H2"))
story.append(P(
    "A library of 270+ scales and arpeggios, rendered as real notation rather than raw note lists. "
    "The trainer plays the drill back through the CelloSynthesizer (“Listen” mode) with a "
    "playback cursor following along; the score auto-scrolls so the next bar is always visible. "
    "Toggle fingerings on or off depending on whether you want a guided or self-led drill.", "Body"))

# Practice Plans
story.append(P("Practice Plans / Warm-Up Builder", "H2"))
story.append(P(
    "Practice Plans are ordered playlists of exercises, scales, scores, and rest periods you run "
    "back-to-back. The app ships with built-in plans (warm-ups in particular), and you can author "
    "your own using the Plan Editor.", "Body"))
story.append(bullet(f"{b('Run a plan:')} Tap a plan in the list to enter the Plan Runner. The runner walks you through each step; the back gesture is guarded so you don’t lose progress mid-run."))
story.append(bullet(f"{b('Author a plan:')} Open the Plan Editor from the plan list to build your own ordered sequence — mix scales, scores, free practice and timed rests."))

# Journal
story.append(P("Practice Journal", "H2"))
story.append(P(
    "The Journal opens a tabbed interface with three sections.", "Body"))

story.append(P(f"{b('Session Tab')}", "Body"))
story.append(P(
    "Log your practice sessions with duration, the score you practiced, a category "
    "(Technique, Repertoire, Sight-reading, Theory, Performance, Improvisation, Warm-up, or Ensemble), "
    "and free-text notes. Each session earns XP toward your gamification level.", "Body"))

story.append(P(f"{b('Goals Tab')}", "Body"))
story.append(P(
    "Create practice goals (e.g., “Practice 30 minutes daily” or “Learn 2 new "
    "pieces this week”). Track your progress with visual indicators. Mark goals "
    "complete or delete them as needed.", "Body"))

story.append(P(f"{b('Stats Tab')}", "Body"))
story.append(bullet(f"{b('Streak Badge:')} Prominent display of your current and all-time longest streak, with grace-day support (missing one day does not break your streak)."))
story.append(bullet(f"{b('Level Progress:')} A circular arc showing your XP progress toward the next level. Your cello-themed rank title (e.g. “Apprentice”, “Virtuoso”, “Maestro”) is shown alongside the level number."))
story.append(bullet(f"{b('Daily Goal Ring:')} A compact gold circular ring showing today’s XP vs. your personal daily target. The target auto-adjusts based on your rolling 7-day average. An outer glow ring appears when you exceed 100%."))
story.append(bullet(f"{b('Weekly &amp; Monthly Summaries:')} Cards showing total practice time, session count, and week-over-week or month-over-month comparisons."))
story.append(bullet(f"{b('Category Breakdown:')} Visual chart of how your practice time distributes across categories (Technique, Repertoire, etc.)."))
story.append(bullet(f"{b('Calendar Heatmap:')} A GitHub-style grid showing your daily practice intensity over the last 3 months. Monday-first week layout with fixed gold-tier thresholds. Tap any day for a detail popup."))
story.append(bullet(f"{b('Achievements:')} A grid of 25 unlockable badges. Unlocked badges glow gold; locked ones are dimmed with a lock icon."))
story.append(bullet(f"{b('Tempo Graph:')} A line chart tracking your tempo improvement for each score over time. Use the piece selector to switch between scores."))

# Gamification
story.append(P("Gamification &amp; Rewards", "H2"))
story.append(P(
    "The app tracks your practice progress with a comprehensive gamification system:", "Body"))
story.append(bullet(f"{b('XP &amp; Levels:')} Earn experience points for each logged session. Base XP = minutes × 10. Level up as you accumulate XP."))
story.append(bullet(f"{b('Level Titles:')} Each level carries a cello-themed title that changes in tiers: "
                     "Beginner (Lv 0), Novice (1–4), Apprentice (5–9), Journeyman (10–19), "
                     "Artisan (20–29), Virtuoso (30–49), Maestro (50–74), Grand Maestro (75–99), "
                     "and Legendary (100+). Tier transitions trigger extra-large firework celebrations."))
story.append(bullet(f"{b('Streaks:')} Practice daily to build a streak. A single grace day is allowed."))
story.append(bullet(f"{b('Streak Bonuses:')} Sessions logged during an active streak earn bonus XP (streak × 5, capped at 250)."))
story.append(bullet(f"{b('Comeback Bonus:')} If you’ve been away for 3+ days, your first session back earns a 500 XP welcome-back bonus."))
story.append(bullet(f"{b('Variety Bonus:')} Your first session in a new practice category each week earns 200 bonus XP."))
story.append(bullet(f"{b('Achievements:')} 25 unlockable achievements spanning practice milestones, streak goals, tempo targets, and more."))
story.append(bullet(f"{b('Fireworks:')} Celebratory particle animations play when you level up or cross a tier boundary."))

# Recording
story.append(P("Recording &amp; Playback", "H2"))
story.append(P(
    "Record your practice directly in the app. The recording engine captures microphone "
    "audio. Recorded sessions can be played back with an inline audio player directly from the "
    "journal history.", "Body"))

# ═══════════════════════════════════════════════════════════════════
# 4. Tools
# ═══════════════════════════════════════════════════════════════════
story.append(P("4. Tools", "H1"))

# Tuner
story.append(P("Cello Tuner", "H2"))
story.append(P(
    "The needle gauge uses Harmonic Product Spectrum (HPS) to accurately detect low cello "
    "frequencies including C2 (65 Hz). The display shows the detected note name and cents "
    "deviation.", "Body"))
story.append(bullet(f"{b('Reference Tones:')} Tap the string icons (C2, G2, D3, A3) to hear a reference tone from the speaker."))
story.append(bullet(f"{b('Visual Feedback:')} Green = in tune (±5 cents), yellow = close, red = far."))

# Metronome
story.append(P("Metronome", "H2"))
story.append(P(
    "Set your BPM (20–300) and time signature. The metronome uses sample-accurate "
    "timing to ensure zero drift during long practice sessions. Visual beat indicators "
    "highlight the current beat with accent differentiation.", "Body"))

# Drone
story.append(P("Drone Tone Generator", "H2"))
story.append(P("The Drone produces sustained cello-like tones for intonation practice:", "Body"))
story.append(bullet(f"{b('Note Selection:')} Choose from C, G, D, or A (matching the four cello strings)."))
story.append(bullet(f"{b('Volume:')} Adjust the drone volume with the slider."))
story.append(bullet(f"{b('Intonation Feedback:')} Play your cello alongside the drone. The app listens via the microphone and shows real-time feedback with emoji indicators and cents deviation."))
story.append(bullet(f"{b('Hold Timer:')} Tracks how long you sustain a note within ±10 cents of the target."))
story.append(bullet(f"{b('Decibel Meter:')} Tap the link to open the SPL meter for monitoring your practice volume."))

# Decibel Meter
story.append(P("dB Meter", "H2"))
story.append(P(
    "Accessible from the Hub or from the Drone screen. Measures real-time sound pressure level "
    "(SPL) with current, peak, and average dB readings. Color-coded zones warn you about hearing "
    "safety:", "Body"))
story.append(bullet("Below 55 dB: Very quiet (green)"))
story.append(bullet("55–70 dB: Comfortable (green)"))
story.append(bullet("70–80 dB: Moderate — OK for practice (yellow)"))
story.append(bullet("80–85 dB: Loud — take breaks (orange)"))
story.append(bullet("85–95 dB: Too loud! Protect your hearing (red)"))
story.append(bullet("95+ dB: DANGER — stop immediately (dark red)"))

# ═══════════════════════════════════════════════════════════════════
# 5. Coach
# ═══════════════════════════════════════════════════════════════════
story.append(P("5. Coach", "H1"))
story.append(P(
    "The Coach section hosts three real-time technique trainers, each pairing live audio "
    "analysis with visual feedback.", "Body"))

# Bow Coach
story.append(P("Bow Coach", "H2"))
story.append(P(
    "Monitors your bow stroke characteristics and visualises bow pressure / consistency in real "
    "time. Use it for long-tone practice, smoothness drills, and to confirm that your bow speed "
    "stays even across the string. Hub → Coach → Bow Coach.", "Body"))

# Vibrato Trainer
story.append(P("Vibrato Trainer", "H2"))
story.append(P(
    "Measures the rate (Hz) and depth (cents) of your vibrato while you sustain a note, and "
    "displays a live oscilloscope of pitch deviation around the centre frequency. Tuned for "
    "beginner-friendly drills: pulse → width → combined.", "Body"))
story.append(bullet(f"{b('Live oscilloscope:')} Scrolling waveform of your pitch deviation. A clean sine shape means an even, well-controlled vibrato; bumpy peaks mean uneven returns."))
story.append(bullet(f"{b('Rate &amp; depth read-out:')} Numeric Hz/cents display so you can target the band that matches the curriculum level (typically 5–7 Hz, ±15–25 cents for an intermediate cellist)."))
story.append(bullet(f"{b('Curriculum levels:')} Step through guided drills that build pulse control first, then width, then combine both into a controlled vibrato."))
story.append(bullet(f"{b('Settings:')} Hub → More → Settings exposes the analysis rate and target band overrides."))

# Intonation Review
story.append(P("Intonation Review", "H2"))
story.append(P(
    "Score-aligned tuning feedback. Pick a score from your Library, the app walks the cello part "
    "at the chosen tempo, and grades each notated pitch against your live mic input. Shows you, "
    "note by note, where you were sharp, flat, or right on — and what to revisit.", "Body"))

story.append(P(f"{b('Home screen')}", "Body"))
story.append(P(
    "Lists every score you have, plus your recent sessions. Each score shows your personal best as "
    "a small badge so you can chase a previous run. Tap a score to enter the trainer; tap a session "
    "to see its summary.", "Body"))

story.append(P(f"{b('Trainer screen')}", "Body"))
story.append(bullet(f"{b('Notation panel:')} A real notation view of the part you’re playing, with a cursor that follows the playhead so you always see what’s coming next."))
story.append(bullet(f"{b('Pitch trace:')} A scrolling line of your pitch deviation in cents over the last few seconds, with the target sitting on the centre line."))
story.append(bullet(f"{b('Score ribbon:')} A horizontal strip showing each note as a coloured cell — green (in tune), gold (slightly off), orange (off), red (very off), grey (missed) — updated live as you play."))
story.append(bullet(f"{b('Tempo controls:')} +/- buttons let you nudge BPM between takes (greyed out during play). The trainer respects the score’s own tempo unless you override it."))
story.append(bullet(f"{b('Count-in:')} A configurable silent count-in (in Settings) gives you bow time before the metronome starts scoring."))
story.append(bullet(f"{b('Hint line:')} A plain-language nudge under the score (“A little flat on D3 — push finger up”) updated from the most recent pitch sample."))
story.append(bullet(f"{b('Start / Stop / Restart:')} Stop ends the take early; the partial result is still saved so you can review it. Restart begins a fresh take."))

story.append(P(f"{b('Summary screen')}", "Body"))
story.append(bullet(f"{b('Score:')} A 0–100 grade with a band label (Excellent / Very good / Good / Fair / Needs work / Rough)."))
story.append(bullet(f"{b('Bands:')} Counts of how many notes landed in each accuracy band, plus your average cents deviation and which way you were leaning (sharp or flat)."))
story.append(bullet(f"{b('Coloured score:')} The full part is rendered with each note tinted by its rating, so you can see your problem spots at a glance."))
story.append(bullet(f"{b('Revisit list:')} The five worst-scored notes, ranked, so you know exactly where to focus next session."))
story.append(bullet(f"{b('Export PDF:')} Generates a shareable Intonation Report PDF (header, score, per-band counts, revisit table) using the same antique-gold theme as the app."))

story.append(P(f"{b('History')}", "Body"))
story.append(P(
    "Past sessions appear on the Intonation home screen sorted newest-first, and per-score on the "
    "library tile. Long-press a session to delete it. Each row shows the score, the date, the "
    "0–100 score, and the grade tag.", "Body"))

# ═══════════════════════════════════════════════════════════════════
# 6. Settings
# ═══════════════════════════════════════════════════════════════════
story.append(P("6. Settings", "H1"))
story.append(P("Hub → More → Settings.", "Body"))

story.append(P("OMR / Server", "H2"))
story.append(bullet(f"{b('OMR Server URL:')} Enter the address of your OMR server for cloud-based score scanning."))
story.append(bullet(f"{b('Test Connection:')} Verify that the server is reachable and healthy. A color-coded status indicator shows the result."))
story.append(bullet(f"{b('On-device OMR:')} If no server URL is configured, the app falls back to on-device processing (lower accuracy but works offline)."))

story.append(P("PDF Export Style", "H2"))
story.append(P(
    "Score exports can be rendered in different visual styles via PdfExportPrefs:", "Body"))
story.append(bullet(f"{b('Classic:')} Crisp engraved look — the default for sharing or printing parts."))
story.append(bullet(f"{b('Sketchy Pen:')} Hand-drawn ink lines, ideal for casual practice notes or annotated copies."))
story.append(bullet(f"{b('PaintKit:')} Painterly, lightly textured rendering for presentation copies."))
story.append(bullet(f"{b('Watermark toggle:')} Adds a subtle Lord of the Strings watermark to exported pages."))

story.append(P("Vibrato Coach", "H2"))
story.append(bullet(f"{b('Analysis rate:')} How often the analyser samples your pitch (higher = more responsive, more CPU)."))
story.append(bullet(f"{b('Target rate / depth bands:')} Override the curriculum's default “good vibrato” bands if your level or style differs."))

story.append(P("Intonation Review", "H2"))
story.append(bullet(f"{b('Analysis rate:')} TunerEngine sample rate while the trainer is running."))
story.append(bullet(f"{b('Count-in beats:')} Number of silent beats before the trainer starts scoring (0 disables)."))

# ═══════════════════════════════════════════════════════════════════
# 7. Quick Reference
# ═══════════════════════════════════════════════════════════════════
story.append(P("7. Quick Reference", "H1"))
story.append(P(
    "Hub tile destinations and what they’re for:", "Body"))
story.append(bullet(f"{b('Library')} — your score collection (long-press for delete / favorite / export)."))
story.append(bullet(f"{b('Scale Trainer')} — 270+ scales and arpeggios as real notation with playback."))
story.append(bullet(f"{b('Practice Plans')} — ordered routines and warm-up builder."))
story.append(bullet(f"{b('Journal')} — logging, goals, statistics, gamification."))
story.append(bullet(f"{b('Metronome')} — BPM 20–300, configurable time signature."))
story.append(bullet(f"{b('Tuner')} — chromatic cello tuner with reference tones."))
story.append(bullet(f"{b('Drone')} — sustained tones for intonation practice."))
story.append(bullet(f"{b('dB Meter')} — SPL meter with safety zones."))
story.append(bullet(f"{b('Bow Coach')} — live bow-pressure feedback."))
story.append(bullet(f"{b('Vibrato Trainer')} — pulse and width drills with live oscilloscope."))
story.append(bullet(f"{b('Intonation Review')} — score-aligned tuning feedback with PDF report."))
story.append(bullet(f"{b('Settings')} — OMR, PDF style, coach prefs."))

# ── Build ────────────────────────────────────────────────────────
doc.build(story)
print(f"manual.pdf generated at {OUTPUT}.")
