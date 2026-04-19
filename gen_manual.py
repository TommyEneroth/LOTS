"""Generate manual.pdf for Lord of the Strings — April 2026 update."""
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
def bullet(txt): return Paragraph(f"\u2022 {txt}", styles["MyBullet"])
def note(txt):  return Paragraph(txt, styles["SmallNote"])

doc = SimpleDocTemplate(
    r"C:\Users\famil\CelloMusicApp\manual.pdf",
    pagesize=A4,
    leftMargin=25*mm, rightMargin=25*mm,
    topMargin=20*mm, bottomMargin=20*mm,
)

story = []
P = lambda t, s="Body": Paragraph(t, styles[s])

# ── Title ────────────────────────────────────────────────────────
story.append(P("Lord of the Strings", "DocTitle"))
story.append(P("User Manual", "DocSub"))
story.append(P(
    "This manual provides instructions for setting up the Lord of the Strings "
    "environment and using its features.", "Body"))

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
story.append(bullet(f"{b('2. Open in Android Studio:')} Select File \u2192 Open and navigate to the project folder."))
story.append(bullet(f"{b('3. Sync and Build:')} Wait for Gradle to finish syncing, then click Run to install the app on your device."))

story.append(P("C. Setting up the OMR Server", "H2"))
story.append(P(
    "To use advanced score scanning (PDF/JPEG), you must host the companion server:", "Body"))
story.append(bullet(f"{b('1.')} Navigate to Server Folder: <font face='Courier'>cd server</font>."))
story.append(bullet(f"{b('2.')} Install Dependencies: <font face='Courier'>pip install -r requirements.txt</font>."))
story.append(bullet(f"{b('3.')} Run Server: <font face='Courier'>python omr_server.py</font> (default port 5000)."))
story.append(bullet(f"{b('4.')} Connect App: In the Android app, go to Settings (gear icon) and enter your server\u2019s IP address "
                     "(e.g., http://192.168.1.x:5000). Tap {b('Test Connection')} to verify."))
story.append(note(
    f"{b('Docker alternative:')} Run <font face='Courier'>docker build -t omr-server ./server</font> then "
    "<font face='Courier'>docker run -p 5000:5000 omr-server</font>."))

# ═══════════════════════════════════════════════════════════════════
# 2. Using the App
# ═══════════════════════════════════════════════════════════════════
story.append(P("2. Using the App", "H1"))

# Splash
story.append(P("Splash Screen", "H2"))
story.append(P(
    "When the app launches, a full-screen splash screen appears with ambient cello music "
    "(\u201CSovereign Timber\u201D). A randomly selected inspirational quote from a famous "
    "cellist is displayed near the top of the screen \u2014 drawn from 20 quotes by artists "
    "such as Pablo Casals, Yo-Yo Ma, Jacqueline du Pr\u00e9, Mstislav Rostropovich, and others. "
    "Tap anywhere to enter the app.", "Body"))

# Library
story.append(P("Score Library &amp; Importing", "H2"))
story.append(bullet(f"{b('View Library:')} The main screen lists all saved scores with badges indicating their source (PDF, XML, MIDI, etc.). Toggle between grid and list views."))
story.append(bullet(f"{b('Import MusicXML:')} This is the recommended method for the highest notation fidelity. Tap the + button and select a .musicxml or .xml file."))
story.append(bullet(f"{b('Import MIDI:')} Tap + and select a .mid file. The app parses it into editable notation."))
story.append(bullet(f"{b('Scan Scores:')} Tap + and choose Camera or PDF. If the OMR server is configured in Settings, the app will automatically process the image into digital notation."))
story.append(bullet(f"{b('Built-in Library:')} The app ships with Bach Cello Suites Nos. 1 and 4 in MIDI format, ready to play."))
story.append(bullet(f"{b('Search &amp; Sort:')} Use the search bar and sort options (title, date, favorites) to organize your collection."))

# Score Viewer
story.append(P("Score Viewer &amp; Playback", "H2"))
story.append(bullet(f"{b('Navigation:')} Use pinch-to-zoom and pan gestures to move around the music. Rotate your device for landscape mode with wider score view."))
story.append(bullet(f"{b('Playback:')} Tap play to hear the score rendered via the built-in CelloSynthesizer \u2014 a custom PCM audio engine producing cello-like tones in real time. A playback cursor highlights the current note, and the screen auto-scrolls to keep upcoming notes in view."))
story.append(bullet(f"{b('Speed Control:')} Adjust the playback tempo with the speed slider."))
story.append(bullet(f"{b('Editing:')} Select any note to change its pitch, duration, or clef. You can also delete notes or add articulations."))
story.append(bullet(f"{b('Fingering Advisor:')} Enable this to see suggested cello fingerings and position markers (Roman numerals I\u2013IV)."))

# Tuner
story.append(P("Cello Tuner", "H2"))
story.append(P(
    "Tap the Tuner tab in the bottom navigation. The needle gauge uses Harmonic Product "
    "Spectrum (HPS) to accurately detect low cello frequencies including C2 (65 Hz). "
    "The display shows the detected note name and cents deviation.", "Body"))
story.append(bullet(f"{b('Reference Tones:')} Tap the string icons (C2, G2, D3, A3) to hear a reference tone from the speaker."))
story.append(bullet(f"{b('Visual Feedback:')} Green = in tune (\u00b15 cents), yellow = close, red = far."))

# Metronome
story.append(P("Metronome", "H2"))
story.append(P(
    "Set your BPM (20\u2013300) and time signature. The metronome uses sample-accurate "
    "timing to ensure zero drift during long practice sessions. Visual beat indicators "
    "highlight the current beat with accent differentiation.", "Body"))

# Drone
story.append(P("Drone Tone Generator", "H2"))
story.append(P("The Drone screen produces sustained cello-like tones for intonation practice:", "Body"))
story.append(bullet(f"{b('Note Selection:')} Choose from C, G, D, or A (matching the four cello strings)."))
story.append(bullet(f"{b('Volume:')} Adjust the drone volume with the slider."))
story.append(bullet(f"{b('Intonation Feedback:')} Play your cello alongside the drone. The app listens via the microphone and shows real-time feedback with emoji indicators and cents deviation."))
story.append(bullet(f"{b('Hold Timer:')} Tracks how long you sustain a note within \u00b110 cents of the target."))
story.append(bullet(f"{b('Decibel Meter:')} Tap the link to open the SPL meter for monitoring your practice volume."))

# Decibel Meter
story.append(P("Decibel Meter", "H2"))
story.append(P(
    "Accessible from the Drone screen. Measures real-time sound pressure level (SPL) "
    "with current, peak, and average dB readings. Color-coded zones warn you about hearing safety:", "Body"))
story.append(bullet("Below 55 dB: Very quiet (green)"))
story.append(bullet("55\u201370 dB: Comfortable (green)"))
story.append(bullet("70\u201380 dB: Moderate \u2014 OK for practice (yellow)"))
story.append(bullet("80\u201385 dB: Loud \u2014 take breaks (orange)"))
story.append(bullet("85\u201395 dB: Too loud! Protect your hearing (red)"))
story.append(bullet("95+ dB: DANGER \u2014 stop immediately (dark red)"))

# Practice Journal
story.append(P("Practice Journal", "H2"))
story.append(P(
    "The Journal tab opens a tabbed interface with three sections:", "Body"))

story.append(P(f"{b('Session Tab')}", "Body"))
story.append(P(
    "Log your practice sessions with duration, the score you practiced, a category "
    "(Technique, Repertoire, Sight-reading, Theory, Performance, Improvisation, Warm-up, or Ensemble), "
    "and free-text notes. Each session earns XP toward your gamification level.", "Body"))

story.append(P(f"{b('Goals Tab')}", "Body"))
story.append(P(
    "Create practice goals (e.g., \u201CPractice 30 minutes daily\u201D or \u201CLearn 2 new "
    "pieces this week\u201D). Track your progress with visual indicators. Mark goals "
    "complete or delete them as needed.", "Body"))

story.append(P(f"{b('Stats Tab')}", "Body"))
story.append(bullet(f"{b('Streak Badge:')} Prominent display of your current and all-time longest streak, with grace-day support (missing one day does not break your streak)."))
story.append(bullet(f"{b('Level Progress:')} A circular arc showing your XP progress toward the next level. Your cello-themed rank title (e.g. \u201CApprentice\u201D, \u201CVirtuoso\u201D, \u201CMaestro\u201D) is shown alongside the level number."))
story.append(bullet(f"{b('Daily Goal Ring:')} A compact gold circular ring showing today\u2019s XP vs. your personal daily target. The target auto-adjusts based on your rolling 7-day average, so beginners and advanced players both see a meaningful goal. An outer glow ring appears when you exceed 100%."))
story.append(bullet(f"{b('Weekly &amp; Monthly Summaries:')} Cards showing total practice time, session count, and week-over-week or month-over-month comparisons."))
story.append(bullet(f"{b('Category Breakdown:')} Visual chart of how your practice time distributes across categories (Technique, Repertoire, etc.)."))
story.append(bullet(f"{b('Calendar Heatmap:')} A GitHub-style grid showing your daily practice intensity over the last 3 months. Monday-first week layout with fixed gold-tier thresholds \u2014 even a single session lights up the cell. Tap any day for a detail popup."))
story.append(bullet(f"{b('Achievements:')} A grid of 25 unlockable badges (e.g. \u201CFirst Note\u201D, \u201CWeek Warrior\u201D, \u201CCenturion\u201D, \u201CMaestro\u201D). Unlocked badges glow gold; locked ones are dimmed with a lock icon."))
story.append(bullet(f"{b('Tempo Graph:')} A line chart tracking your tempo improvement for each score over time. Use the piece selector to switch between scores."))

# Gamification
story.append(P("Gamification &amp; Rewards", "H2"))
story.append(P(
    "The app tracks your practice progress with a comprehensive gamification system:", "Body"))
story.append(bullet(f"{b('XP &amp; Levels:')} Earn experience points for each logged session. Base XP = minutes \u00d7 10. Level up as you accumulate XP (each level = 1000 XP)."))
story.append(bullet(f"{b('Level Titles:')} Each level carries a cello-themed title that changes in tiers: "
                     "Beginner (Lv 0), Novice (1\u20134), Apprentice (5\u20139), Journeyman (10\u201319), "
                     "Artisan (20\u201329), Virtuoso (30\u201349), Maestro (50\u201374), Grand Maestro (75\u201399), "
                     "and Legendary (100+). Tier transitions trigger extra-large firework celebrations."))
story.append(bullet(f"{b('Streaks:')} Practice daily to build a streak. A single grace day is allowed \u2014 "
                     "missing one day won\u2019t break it. The app tracks both your current and all-time longest streak."))
story.append(bullet(f"{b('Streak Bonuses:')} Sessions logged during an active streak earn bonus XP (streak \u00d7 5, capped at 250)."))
story.append(bullet(f"{b('Comeback Bonus:')} If you\u2019ve been away for 3+ days, your first session back earns a 500 XP welcome-back bonus with a special notification."))
story.append(bullet(f"{b('Variety Bonus:')} Your first session in a new practice category each week (Mon\u2013Sun) earns 200 bonus XP, encouraging a balanced practice routine."))
story.append(bullet(f"{b('Daily Goal Ring:')} A personal daily target auto-tunes from your 7-day rolling average. Exceeding the target shows a bright glow ring and \u201cTarget met\u201d message."))
story.append(bullet(f"{b('Achievements:')} 25 unlockable achievements spanning practice milestones, streak goals, tempo targets, and more. Recently unlocked badges display a \u201cNEW\u201d indicator."))
story.append(bullet(f"{b('Fireworks:')} Celebratory particle animations play when you level up (5 fireworks) or cross a tier boundary (8 fireworks)."))

# Recording
story.append(P("Recording &amp; Playback", "H2"))
story.append(P(
    "Record your practice directly in the app. The recording engine captures microphone "
    "audio and can transcribe it into notation using pitch detection. Recorded sessions "
    "can be played back with an inline audio player directly from the journal history.", "Body"))

# Exporting
story.append(P("Exporting Work", "H2"))
story.append(bullet(f"{b('Formats:')} Export edited scores to MIDI, MusicXML, or PDF."))
story.append(bullet(f"{b('PDF Professional Layout:')} Exported PDFs include the title, composer, instrument label, and correct key signatures."))

# Settings
story.append(P("Settings", "H2"))
story.append(bullet(f"{b('OMR Server URL:')} Enter the address of your OMR server for cloud-based score scanning."))
story.append(bullet(f"{b('Test Connection:')} Verify that the server is reachable and healthy. A color-coded status indicator shows the result."))
story.append(bullet(f"{b('On-device OMR:')} If no server URL is configured, the app falls back to on-device processing (lower accuracy but works offline)."))

# ═══════════════════════════════════════════════════════════════════
# 3. Navigation Reference
# ═══════════════════════════════════════════════════════════════════
story.append(P("3. Navigation Reference", "H1"))
story.append(P(
    "The bottom navigation bar provides quick access to five main screens:", "Body"))
story.append(bullet(f"{b('Library')} \u2014 Your score collection. Long-press a score for options (delete, favorite, export)."))
story.append(bullet(f"{b('Tuner')} \u2014 Chromatic cello tuner with reference tones."))
story.append(bullet(f"{b('Metronome')} \u2014 Configurable BPM and time signature."))
story.append(bullet(f"{b('Drone')} \u2014 Sustained tones for intonation practice, with link to Decibel Meter."))
story.append(bullet(f"{b('Journal')} \u2014 Practice logging, goals, statistics, and gamification."))
story.append(Spacer(1, 8))
story.append(P(
    f"{b('Additional screens:')} Settings (accessible from Library toolbar), Score Viewer "
    "(tap any score), Import (+ button in Library).", "Body"))

# ── Build ────────────────────────────────────────────────────────
doc.build(story)
print("manual.pdf generated.")
