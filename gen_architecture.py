"""Generate architecture.pdf for Lord of the Strings — April 2026 update.
   Fully aligned with all Sparx Enterprise Architect models."""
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

styles.add(ParagraphStyle("DocTitle", parent=styles["Title"], fontSize=22,
                          spaceAfter=4, textColor=HexColor("#1A1A1A")))
styles.add(ParagraphStyle("DocSub", parent=styles["Normal"], fontSize=12,
                          textColor=HexColor("#555555"), spaceAfter=20))
styles.add(ParagraphStyle("H1", parent=styles["Heading1"], fontSize=16,
                          spaceBefore=18, spaceAfter=8))
styles.add(ParagraphStyle("H2", parent=styles["Heading2"], fontSize=13,
                          spaceBefore=14, spaceAfter=6))
styles.add(ParagraphStyle("H3", parent=styles["Heading3"], fontSize=11,
                          spaceBefore=10, spaceAfter=4))
styles.add(ParagraphStyle("Body", parent=styles["Normal"], fontSize=10,
                          leading=14, spaceAfter=6))
styles.add(ParagraphStyle("MyBullet", parent=styles["Normal"], fontSize=10,
                          leading=14, leftIndent=16, bulletIndent=4,
                          spaceAfter=4))
styles.add(ParagraphStyle("SmallBody", parent=styles["Normal"], fontSize=9,
                          leading=12, spaceAfter=4))

def b(text): return f"<b>{text}</b>"
def bullet(text): return Paragraph(f"\u2022 {text}", styles["MyBullet"])

def make_table(data, col_widths=None):
    t = Table(data, colWidths=col_widths)
    t.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, 0), HexColor("#E8E0D0")),
        ("FONTNAME", (0, 0), (-1, 0), "Helvetica-Bold"),
        ("FONTSIZE", (0, 0), (-1, -1), 9),
        ("GRID", (0, 0), (-1, -1), 0.5, HexColor("#CCCCCC")),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("TOPPADDING", (0, 0), (-1, -1), 3),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 3),
    ]))
    return t

doc = SimpleDocTemplate(
    r"C:\Users\famil\CelloMusicApp\architecture.pdf",
    pagesize=A4,
    leftMargin=25*mm, rightMargin=25*mm,
    topMargin=20*mm, bottomMargin=20*mm,
)

story = []
P = lambda t, s="Body": Paragraph(t, styles[s])

# ═══════════════════════════════════════════════════════════════════
# Title
# ═══════════════════════════════════════════════════════════════════
story.append(P("Lord of the Strings", "DocTitle"))
story.append(P("Architecture Documentation", "DocSub"))
story.append(P("April 2026", "DocSub"))
story.append(P(
    "This architecture documentation outlines the technical design of the Lord of the Strings system, "
    "a mobile platform for cello musicians. The system consists of a native Android application and a "
    "specialized Python-based OMR (Optical Music Recognition) server. All models are maintained in "
    "Sparx Enterprise Architect; a diagram index is provided in Appendix A."))
story.append(Spacer(1, 8))

# ═══════════════════════════════════════════════════════════════════
# 1. High-Level System Architecture
# ═══════════════════════════════════════════════════════════════════
story.append(P("1. High-Level System Architecture", "H1"))
story.append(P(
    "The system follows a client-server architecture where the Android app handles real-time audio "
    "processing, practice tracking, and user interaction, while heavy computational tasks (like "
    "image-to-sheet-music conversion) are offloaded to a dedicated server."))
story.append(bullet(
    f"{b('Android App:')} Built with Kotlin, it manages an 8-entity Room SQLite database (v5), real-time "
    "pitch detection (HPS), score playback via CelloSynthesizer, a gamified practice journal with "
    "achievements and daily XP goals, inline recording playback, and music notation rendering."))
story.append(bullet(
    f"{b('OMR Server:')} A Flask-based Python environment that uses the oemer library to process complex "
    "visual data into MusicXML format. Dockerized for easy deployment."))
story.append(bullet(
    f"{b('Communication:')} The app communicates with the server via a REST API (POST /omr) using "
    "Base64-encoded payloads. A health-check endpoint validates connectivity from the Settings screen."))

# ═══════════════════════════════════════════════════════════════════
# 2. Use Cases
# ═══════════════════════════════════════════════════════════════════
story.append(P("2. Use Cases", "H1"))
story.append(P(
    "The Use Case Overview diagram (Sparx: 01 Use Cases) identifies two actors and 16 use cases:"))

story.append(P("Actors", "H3"))
story.append(bullet(f"{b('Cellist')} \u2014 The primary user (musician)."))
story.append(bullet(f"{b('OMR Server')} \u2014 External system for optical music recognition."))

story.append(P("Use Cases", "H3"))
uc_data = [
    ["Use Case", "Description"],
    ["Score Library", "Browse, search, sort, favourite, and manage imported scores."],
    ["View & Edit Score", "View rendered notation; edit pitch, duration, clef, articulations."],
    ["Play Score", "Playback via CelloSynthesizer with cursor tracking and auto-scroll."],
    ["Export Score", "Export to MIDI, MusicXML, or PDF with professional layout."],
    ["Tune Cello", "Chromatic tuner with HPS pitch detection and reference tones."],
    ["Use Metronome", "Configurable BPM/time-signature metronome with tempo logging."],
    ["Play Drone Tone", "Sustained cello tones for intonation practice with feedback."],
    ["Log Practice Session", "Record duration, piece, category, notes, and optional audio."],
    ["Track Gamification", "Earn XP, level up, maintain streaks, unlock achievements."],
    ["Manage Practice Goals", "Create, track, and complete practice goals."],
    ["View Statistics", "Calendar heatmap, tempo graph, weekly/monthly summaries."],
    ["Log Health & Strain", "Break reminders and session health logging."],
    ["Scan Score (OMR)", "Camera or PDF scan sent to OMR server for recognition."],
    ["Configure Settings", "Set OMR server URL, test connection, app preferences."],
    ["Record Practice Audio", "Capture microphone audio as .m4a during practice."],
    ["Play Back Recording", "Inline audio player for recorded sessions in journal."],
]
story.append(make_table(uc_data, [130, 340]))
story.append(Spacer(1, 6))

# ═══════════════════════════════════════════════════════════════════
# 3. Android App Architecture
# ═══════════════════════════════════════════════════════════════════
story.append(P("3. Android App Architecture (Client)", "H1"))
story.append(P(
    "The mobile application is structured using a Model-View-ViewModel (MVVM) pattern with a "
    "single-activity architecture (MainActivity)."))

# 3.1 Navigation
story.append(P("3.1 Navigation &amp; UI Layer", "H2"))
story.append(P(
    "The app uses Android Navigation Component with a BottomNavigationView providing five top-level "
    "destinations:"))
story.append(bullet(f"{b('Library')} \u2014 Score library with grid/list views, search, sort, and import"))
story.append(bullet(f"{b('Tuner')} \u2014 Chromatic cello tuner with HPS pitch detection"))
story.append(bullet(f"{b('Metronome')} \u2014 BPM 20\u2013300, configurable time signature, zero-drift timing"))
story.append(bullet(f"{b('Drone')} \u2014 Sustained cello-tone generator with intonation feedback"))
story.append(bullet(f"{b('Journal')} \u2014 Gamified practice journal with three tabs: Session, Goals, Stats"))
story.append(P(
    "Additional screens accessible via navigation: Splash Screen (with random cellist quotes), "
    "Score Viewer, Import (Camera), Settings, Decibel Meter, Practice Journal detail."))

# 3.2 Fragments & ViewModels
story.append(P("3.2 Fragments &amp; ViewModels", "H2"))
story.append(P("Sparx diagrams: UI Fragments &amp; ViewModels (04 UI Layer)."))

frag_data = [
    ["Fragment", "ViewModel", "Responsibility"],
    ["SplashFragment", "\u2014", "Splash screen with cellist quotes and ambient music"],
    ["LibraryFragment", "LibraryViewModel", "Score library grid/list, search, sort, import trigger"],
    ["ScoreViewerFragment", "ScoreViewerViewModel", "Notation display, playback, editing, fingering advisor"],
    ["ImportFragment", "\u2014", "Camera/file import, OMR server communication"],
    ["TunerFragment", "TunerViewModel", "Chromatic tuner with gauge and reference tones"],
    ["MetronomeFragment", "MetronomeViewModel", "BPM control, beat indicators, tempo logging"],
    ["DroneFragment", "DroneViewModel", "Drone tone generator with intonation feedback"],
    ["DecibelMeterFragment", "\u2014", "SPL meter with color-coded safety zones"],
    ["JournalHostFragment", "\u2014", "Tab host for Session/Goals/Stats tabs"],
    ["PracticeJournalFragment", "PracticeJournalViewModel", "Session logging, recording, gamification events"],
    ["GoalsFragment", "GoalsViewModel", "Goal creation, tracking, completion"],
    ["StatsFragment", "StatsViewModel", "Heatmap, graphs, achievements, daily goal ring"],
    ["SettingsFragment", "\u2014", "OMR server URL, test connection, preferences"],
]
story.append(make_table(frag_data, [135, 135, 200]))
story.append(Spacer(1, 6))

# 3.3 Custom Views
story.append(P("3.3 Custom Views", "H2"))
story.append(P("Sparx diagram: Custom Views (04 UI Layer). High-performance custom View components:"))
story.append(bullet(f"{b('ScoreCanvasView')} \u2014 Full notation rendering with pinch-zoom, pan, playback cursor, and auto-scroll."))
story.append(bullet(f"{b('TunerGaugeView')} \u2014 Animated needle gauge for pitch deviation (cents)."))
story.append(bullet(f"{b('BeatIndicatorView')} \u2014 Visual metronome beat indicator with accent highlighting."))
story.append(bullet(f"{b('CalendarHeatmapView')} \u2014 3-month Monday-first heatmap with fixed-threshold gold tiers (1/20/45/75/120 min). Cell size scales to portrait width. Timezone-safe local-day bucketing. Tap for day details."))
story.append(bullet(f"{b('TempoGraphView')} \u2014 Line chart plotting tempo improvement over time per score."))
story.append(bullet(f"{b('LevelProgressView')} \u2014 XP progress bar with cello-themed level titles (e.g. \"Level 12 \u00b7 Journeyman\"). Shows streak and lifetime hours."))
story.append(bullet(f"{b('FireworksOverlayView')} \u2014 Particle animation triggered on level-ups, streak milestones, and achievement unlocks."))
story.append(bullet(f"{b('XpBurstView')} \u2014 Gold serif text overlay that rises and fades (+220 XP) on every session save. Carries bonus context (\"Streak saved!\", \"Fresh focus!\", \"Welcome back!\")."))
story.append(bullet(f"{b('StreakBadgeView')} \u2014 Prominent streak badge on Stats tab showing current/longest streak with pulse animation."))
story.append(bullet(f"{b('AchievementGridView')} \u2014 Grid of 25 achievement icons. Locked = dimmed, unlocked = gold glow. Tap for details."))
story.append(bullet(f"{b('DailyGoalRingView')} \u2014 Circular progress ring: today's XP vs. auto-computed target (7-day rolling average). Overflow glow ring above 100%."))
story.append(bullet(f"{b('CategoryBreakdownView')} \u2014 Horizontal stacked bar of practice minutes per category this month."))
story.append(bullet(f"{b('DecibelBarView')} \u2014 Real-time SPL bar with color-coded safety zones."))
story.append(bullet(f"{b('PracticeLogAdapter')} \u2014 Session list with tap-to-expand inline recording player (play/pause, seekbar, delete, long-press share)."))

# 3.4 Domain Model
story.append(P("3.4 Domain Model", "H2"))
story.append(P("Sparx diagram: Score Domain Model (02 Domain Model). Core classes:"))

dm_data = [
    ["Class", "Type", "Description"],
    ["Score", "Class", "Root object: title, composer, parts, key/time signatures"],
    ["Part", "Class", "Instrument part within a score (contains measures)"],
    ["Measure", "Class", "Single bar: music elements, time signature, key signature"],
    ["MusicElement", "Abstract", "Base class for all notation elements"],
    ["Note", "Class", "Pitched note with duration, accidentals, articulations"],
    ["ChordNote", "Class", "Additional note stacked in a chord"],
    ["Rest", "Class", "Rest element with duration"],
    ["Pitch", "Class", "Note name, octave, accidental"],
    ["Fingering", "Class", "Cello fingering: finger number, string, position"],
    ["TempoMark", "Class", "Tempo indication (BPM, text label)"],
    ["TimeSignature", "Class", "Beats per measure and beat unit"],
    ["KeySignature", "Class", "Key with sharps/flats count"],
    ["LevelTitles", "Object", "Cello-themed tier names: Beginner \u2192 Legendary"],
    ["AchievementCatalog", "Object", "25 achievement definitions with evaluate() lambdas"],
    ["StreakResult", "Sealed class", "Variants: Started, SameDay, Continued, Saved, Reset"],
]
story.append(make_table(dm_data, [110, 75, 285]))
story.append(Spacer(1, 6))

# 3.5 Data Layer
story.append(P("3.5 Data Layer", "H2"))
story.append(P("Sparx diagrams: Entity Relationship Diagram, DAO &amp; Repository Classes (03 Data Layer)."))
story.append(P("Room Database v5 \u2014 cello_music_db with 8 entities:"))

entity_data = [
    ["Entity", "Purpose"],
    ["ScoreEntity", "Score metadata, file references, favorites"],
    ["PracticeSessionEntity", "Logged sessions: duration, score, notes, recording path, category, BPM"],
    ["PracticeGoalEntity", "User-defined goals (daily minutes, pieces per week, etc.)"],
    ["GamificationEntity", "Single-row XP/level/streak tracker"],
    ["TempoLogEntity", "Tempo snapshots per score over time"],
    ["MeasurePracticeEntity", "Per-measure practice frequency tracking"],
    ["HealthLogEntity", "Break reminders and session health logging"],
    ["AchievementEntity", "Persisted achievement state: ID, unlock timestamp, progress"],
]
story.append(make_table(entity_data, [130, 340]))
story.append(Spacer(1, 6))
story.append(P(
    "Migration path: v3 \u2192 v4 (adds 6 journal tables), v4 \u2192 v5 (adds achievements table)."))

story.append(P("DAO Interfaces", "H3"))
story.append(P(
    "Each entity is accessed via a dedicated Room DAO interface: "
    f"{b('ScoreDao')}, {b('PracticeSessionDao')}, {b('PracticeGoalDao')}, "
    f"{b('GamificationDao')}, {b('TempoLogDao')}, {b('MeasurePracticeDao')}, "
    f"{b('HealthLogDao')}, {b('AchievementDao')}. "
    "All DAOs are injected into their respective repositories via the AppDatabase singleton."))

story.append(P("Repositories", "H3"))
story.append(P(
    f"{b('ScoreRepository')}, {b('JournalRepository')}, {b('GoalRepository')}, "
    f"{b('GamificationRepository')}, {b('TempoRepository')}, {b('HealthRepository')}, "
    f"{b('AchievementRepository')}. "
    "Repositories encapsulate DAO access and provide coroutine-safe APIs to ViewModels."))

# 3.6 Audio & Processing Engines
story.append(P("3.6 Audio &amp; Processing Engines", "H2"))
story.append(P("Sparx diagram: Audio &amp; Processing Services (05 Services)."))
story.append(bullet(f"{b('TunerEngine')} \u2014 AudioRecord-based real-time pitch detection using a custom radix-2 DIF FFT and Harmonic Product Spectrum (HPS) algorithm. Delegates spectral analysis to {b('HpsProcessor')}. Uses {b('NoteFrequencyUtil')} for frequency-to-note mapping. Optimized for low cello frequencies (C2 = 65 Hz)."))
story.append(bullet(f"{b('MetronomeEngine')} \u2014 AudioTrack-based sample-accurate metronome with zero-drift timing across long sessions."))
story.append(bullet(f"{b('ScorePlayer / MidiScoreEncoder')} \u2014 Converts the internal Score model into MIDI-like events for playback via CelloSynthesizer. setTempoMultiplier and setTranspose run off the main thread via controlScope.launch with reencodeMutex to prevent concurrent rebuilds and ANR. {b('StandardMidiFileWriter')} handles SMF export."))
story.append(bullet(f"{b('CelloSynthesizer')} \u2014 Real-time PCM audio synthesis engine. Renders sine-wave cello tones via AudioTrack.write() on a background coroutine. AudioTrack lifecycle is owned by the renderLoop (not the caller) to eliminate the write-after-release native race that caused SIGSEGV on rapid tempo changes."))
story.append(bullet(f"{b('RecordingManager')} \u2014 Captures microphone audio as .m4a files. Recording path is held in pendingRecordingPath between Stop Rec and Save so the file is never orphaned."))
story.append(bullet(f"{b('Drone Generator (in DroneFragment)')} \u2014 Synthesizes sustained cello-like tones using a 7-harmonic overtone series (weights: 0.45, 0.25, 0.15, 0.08, 0.04, 0.02, 0.01) with adjustable volume."))
story.append(bullet(f"{b('CelloFingeringAdvisor')} \u2014 Suggests fingerings and position markers (I\u2013IV) for cello notation."))

# 3.7 Score Import Pipeline
story.append(P("3.7 Score Import Pipeline", "H2"))
story.append(P("Multiple import paths (Sparx sequence: Score Import Sequence):"))
story.append(bullet(f"{b('MusicXML')} \u2014 Parsed by {b('MusicXmlParser')} into the internal Score model (highest fidelity)."))
story.append(bullet(f"{b('MIDI')} \u2014 Parsed by {b('MidiFileParser')}."))
story.append(bullet(f"{b('Camera/PDF via OMR')} \u2014 Image captured by CameraX or PDF file sent to the OMR server via {b('OmrServerClient')}. On-device fallback via {b('OmrProcessor')} (lower accuracy). Returned MusicXML is ingested locally."))
story.append(bullet(f"{b('Built-in MIDI library')} \u2014 Bach Cello Suites Nos. 1 and 4 bundled in assets."))

# 3.8 Export
story.append(P("3.8 Export", "H2"))
story.append(P(
    f"{b('ScoreExporter')} supports MIDI, MusicXML, and PDF export with professional layout (title, composer, "
    "instrument label, key signatures)."))

# 3.9 Gamification Engine
story.append(P("3.9 Gamification Engine", "H2"))
story.append(P("The gamification system provides motivation and feedback across every practice session:"))
story.append(bullet(f"{b('XP &amp; Levels:')} 10 XP per minute practiced. Level = totalPoints / 10,000. Each level has a cello-themed title (Novice at 1, Virtuoso at 20, Legendary at 100+). Level-up toasts distinguish same-tier from new-tier transitions (bigger celebration with 8 fireworks)."))
story.append(bullet(f"{b('Streaks:')} Consecutive practice days tracked via StreakResult sealed class. Two-day grace window (\"streak saver\") forgives a single missed day. Milestones at 3, 7, 14, 30, 60, 100, 180, 365 days award scaled bonus XP."))
story.append(bullet(f"{b('Comeback Bonus:')} +500 XP flat when returning after a 3+ day gap. Read before updateStreak() mutates lastPracticeDateMs."))
story.append(bullet(f"{b('Variety Bonus:')} +200 XP when the session's category hasn't appeared in the last 7 days. Checked before session insert so the count isn't polluted."))
story.append(bullet(f"{b('Daily Goal Ring:')} Circular progress ring on Stats tab. Target = 7-day rolling average minutes \u00d7 10, rounded to nearest 50, floored at 100 XP. Needs \u22652 practice days in last week for a meaningful target; otherwise shows placeholder."))
story.append(bullet(f"{b('25 Achievements:')} AchievementCatalog defines Defs with evaluate(stats) lambdas. Categories: session count, lifetime hours, streak, ratings, practice categories, metronome usage, health logging. AchievementRepository evaluates after every save and persists unlocks. Grid shown on Stats tab."))

# ═══════════════════════════════════════════════════════════════════
# 4. OMR Server
# ═══════════════════════════════════════════════════════════════════
story.append(P("4. OMR Server Architecture (Backend)", "H1"))
story.append(P(
    "The server is designed for high-latency, high-accuracy processing of musical scores. Deployable via Docker."))
story.append(bullet(f"{b('Processing Pipeline:')} Receives a Base64 PDF or image via the /omr endpoint. If it is a PDF, pdf2image (Poppler) renders pages into 300 DPI PNG images."))
story.append(bullet(f"{b('Symbol Recognition:')} The oemer Engine performs binarization, staff line detection, and symbol classification."))
story.append(bullet(f"{b('Data Assembly:')} Individual page results are merged, and measures are renumbered into a single coherent MusicXML document before being returned to the client."))
story.append(bullet(f"{b('Health Check:')} GET /health endpoint for connectivity validation from the app Settings screen."))

# ═══════════════════════════════════════════════════════════════════
# 5. Component Architecture
# ═══════════════════════════════════════════════════════════════════
story.append(P("5. Component Architecture", "H1"))
story.append(P("Sparx diagram: Component Architecture (06 Component Architecture). "
               "The Android app is decomposed into the following logical components:"))
story.append(bullet(f"{b('UI Layer')} \u2014 Fragments, ViewModels, Adapters, Custom Views"))
story.append(bullet(f"{b('Domain Layer')} \u2014 Score model, domain logic, LevelTitles, AchievementCatalog"))
story.append(bullet(f"{b('Data Layer')} \u2014 Room database, entities, DAOs, repositories, migrations"))
story.append(bullet(f"{b('Audio Services')} \u2014 TunerEngine, MetronomeEngine, CelloSynthesizer, DroneGenerator"))
story.append(bullet(f"{b('Import / Export')} \u2014 MusicXmlParser, MidiFileParser, ScoreExporter, StandardMidiFileWriter"))
story.append(bullet(f"{b('OMR Pipeline')} \u2014 OmrServerClient, OmrProcessor, CameraX integration"))
story.append(bullet(f"{b('Gamification Engine')} \u2014 GamificationRepository, AchievementRepository, streak/bonus logic"))
story.append(bullet(f"{b('Android Platform')} \u2014 Navigation Component, Room, AudioRecord, AudioTrack, CameraX"))

# ═══════════════════════════════════════════════════════════════════
# 6. Deployment Architecture
# ═══════════════════════════════════════════════════════════════════
story.append(P("6. Deployment Architecture", "H1"))
story.append(P("Sparx diagram: Deployment Architecture (06 Component Architecture)."))

deploy_data = [
    ["Node / Artifact", "Description"],
    ["Android Device", "User's phone or tablet running Android 8.0+ (API 26)"],
    ["CelloMusicApp", "Kotlin Android application (single-activity, MVVM)"],
    ["Room SQLite DB", "Local cello_music_db (v5, 8 entities) on device storage"],
    ["OMR Server Host", "Cloud or LAN server running the Flask OMR service"],
    ["Flask OMR Service", "Python Flask app exposing /omr and /health endpoints"],
    ["oemer Engine", "ML-based optical music recognition library on server"],
]
story.append(make_table(deploy_data, [130, 340]))
story.append(Spacer(1, 6))

# ═══════════════════════════════════════════════════════════════════
# 7. UI Theme
# ═══════════════════════════════════════════════════════════════════
story.append(P("7. UI Theme Architecture", "H1"))
story.append(P("The app uses two distinct visual themes:"))
story.append(bullet(f"{b('Black/Dark Theme (Library, Score Viewer)')} \u2014 Deep blacks (#0A0A0A) with light text for comfortable score reading."))
story.append(bullet(f"{b('Dark Oak Antique Theme (Tuner, Metronome, Drone, Decibel, Journal, Settings)')} \u2014 Warm wood tones (#2C1810 base) with antique gold (#C9A84C) and aged ivory (#F4E4C1) accents, evoking the aesthetic of classical instruments."))

# ═══════════════════════════════════════════════════════════════════
# 8. Splash Screen
# ═══════════════════════════════════════════════════════════════════
story.append(P("8. Splash Screen", "H1"))
story.append(P(
    'The app launches with a fullscreen Splash Screen that plays "Sovereign Timber" (MP3 from assets) '
    "as ambient cello music. A random cellist quote (20 entries from Jacqueline du Pr\u00e9, Pablo Casals, "
    "Yo-Yo Ma, Rostropovich, and others) is displayed in ivory/gold serif text at the top of the screen. "
    "Tapping anywhere dismisses the splash and navigates to the Library."))

# ═══════════════════════════════════════════════════════════════════
# 9. Data Flow: Score Import
# ═══════════════════════════════════════════════════════════════════
story.append(P("9. Data Flow: Score Import", "H1"))
story.append(P("Sparx sequence: Score Import Sequence (01 Use Cases)."))
story.append(P("1. Capture: User takes a photo via CameraX or selects a PDF/MusicXML/MIDI file."))
story.append(P("2. Transmission: For camera/PDF, the app sends data to the OMR Server URL via OmrServerClient."))
story.append(P("3. Transformation: The Flask OMR Service processes the image via the oemer Engine and returns MusicXML."))
story.append(P("4. Ingestion: MusicXmlParser (or MidiFileParser) converts into the internal Score model, saved to Room SQLite DB."))
story.append(P("5. Display: ScoreCanvasView renders the notation with playback cursor support."))

# ═══════════════════════════════════════════════════════════════════
# 10. Data Flow: Session Save with Gamification
# ═══════════════════════════════════════════════════════════════════
story.append(P("10. Data Flow: Session Save with Gamification", "H1"))
story.append(P("Sparx sequence: Practice Session with Gamification Sequence (01 Use Cases)."))
story.append(P("1. User fills the session form (piece, duration, rating, category, notes) and optionally records audio."))
story.append(P("2. Variety bonus eligibility is checked (category count in last 7 days) before the session is inserted."))
story.append(P("3. Session row is inserted via JournalRepository. Health strain is logged if reported."))
story.append(P("4. Days since last practice is read (for comeback bonus) before updateStreak() mutates the timestamp."))
story.append(P("5. Base XP (duration \u00d7 10) is awarded. Streak is updated, returning a StreakResult."))
story.append(P("6. Bonuses are awarded: comeback (+500 if gap \u22653 days), variety (+200 if fresh category), streak milestone (scaled)."))
story.append(P("7. Goal progress is refreshed; completed goals award +1000 bonus."))
story.append(P("8. AchievementRepository evaluates all 25 definitions against post-save stats."))
story.append(P("9. UI events emitted: SessionSaved (XP burst), LevelUp (with title/tier), StreakAdvanced/Saved, ComebackBonus, VarietyBonus, AchievementsUnlocked, GoalCompleted. Fireworks fire for major events."))

# ═══════════════════════════════════════════════════════════════════
# Appendix A: Sparx EA Diagram Index
# ═══════════════════════════════════════════════════════════════════
story.append(PageBreak())
story.append(P("Appendix A: Sparx Enterprise Architect Diagram Index", "H1"))
story.append(P(
    "The following 17 diagrams are maintained in the Sparx EA model under the "
    "\"CelloMusicApp (Lord of the Strings)\" package:"))

diag_data = [
    ["Package", "Diagram", "Type"],
    ["01 Use Cases", "Use Case Overview", "Use Case"],
    ["01 Use Cases", "Score Import Sequence", "Sequence"],
    ["01 Use Cases", "Score Playback Sequence", "Sequence"],
    ["01 Use Cases", "Cello Tuning Sequence", "Sequence"],
    ["01 Use Cases", "Practice Session with Gamification Sequence", "Sequence"],
    ["01 Use Cases", "Score Editing Sequence", "Sequence"],
    ["01 Use Cases", "Metronome with Tempo Logging Sequence", "Sequence"],
    ["01 Use Cases", "Recording Playback Sequence", "Sequence"],
    ["02 Domain Model", "Score Domain Model", "Class"],
    ["03 Data Layer", "Entity Relationship Diagram", "Class"],
    ["03 Data Layer", "DAO & Repository Classes", "Class"],
    ["04 UI Layer", "UI Fragments & ViewModels", "Class"],
    ["04 UI Layer", "Custom Views", "Class"],
    ["05 Services", "Audio & Processing Services", "Class"],
    ["06 Component Architecture", "Component Architecture", "Component"],
    ["06 Component Architecture", "Deployment Architecture", "Deployment"],
    ["07 Navigation", "Navigation Flow", "Activity"],
]
story.append(make_table(diag_data, [130, 220, 80]))
story.append(Spacer(1, 10))
story.append(Paragraph(
    "The Navigation Flow diagram covers the full screen graph: Splash Screen \u2192 Library \u2192 "
    "Score Viewer / Import (Camera) / Tuner / Metronome / Drone / Decibel Meter / Practice Journal / Settings, "
    "with start and end state nodes.",
    styles["SmallBody"]))

# ── Build ──
doc.build(story)
print("architecture.pdf generated.")
