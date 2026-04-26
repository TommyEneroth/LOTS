"""Generate architecture.pdf for Lord of the Strings — April 2026 update.

Run from the repo root:  python gen_architecture.py
Writes architecture.pdf next to this script.

This refresh tracks the move to a Hub-first navigation model, the addition of
the Bow / Vibrato / Intonation coaches, the Scale Trainer and Practice Plans,
the PDF style options (Classic / Sketchy Pen / PaintKit + watermark), and the
Room schema bump to v7 with the IntonationSession table.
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
def bullet(text): return Paragraph(f"• {text}", styles["MyBullet"])

# Cell paragraph styles — using Paragraph instead of bare strings is what
# makes Table cells actually word-wrap at the column boundary.  Without
# this, ReportLab pushes long text past the cell edge and clips it.
_cell_body = ParagraphStyle(
    "CellBody", parent=styles["Normal"],
    fontSize=9, leading=11, spaceAfter=0
)
_cell_header = ParagraphStyle(
    "CellHeader", parent=_cell_body, fontName="Helvetica-Bold"
)

def make_table(data, col_widths=None):
    wrapped = []
    for row_idx, row in enumerate(data):
        wrapped_row = []
        for cell in row:
            if isinstance(cell, str):
                style = _cell_header if row_idx == 0 else _cell_body
                wrapped_row.append(Paragraph(cell, style))
            else:
                wrapped_row.append(cell)
        wrapped.append(wrapped_row)
    t = Table(wrapped, colWidths=col_widths)
    t.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, 0), HexColor("#E8E0D0")),
        ("GRID", (0, 0), (-1, -1), 0.5, HexColor("#CCCCCC")),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("TOPPADDING", (0, 0), (-1, -1), 3),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 3),
    ]))
    return t

OUTPUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "architecture.pdf")
doc = SimpleDocTemplate(
    OUTPUT,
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
    f"{b('Android App:')} Built with Kotlin, organised around a Hub menu (Practice / Tools / Coach / "
    "More). Owns a 10-entity Room SQLite database (v7), real-time pitch detection (HPS), score "
    "playback via CelloSynthesizer, a Scale &amp; Arpeggio Trainer, Practice Plans with a "
    "warm-up builder, three live audio coaches (Bow, Vibrato, Intonation), a gamified practice "
    "journal with achievements and daily XP goals, inline recording playback, music notation "
    "rendering and PDF export with selectable visual styles."))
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
    "The Use Case Overview diagram (Sparx: 01 Use Cases) identifies two actors and the user-facing "
    "use cases below."))

story.append(P("Actors", "H3"))
story.append(bullet(f"{b('Cellist')} — The primary user (musician)."))
story.append(bullet(f"{b('OMR Server')} — External system for optical music recognition."))

story.append(P("Use Cases", "H3"))
uc_data = [
    ["Use Case", "Description"],
    ["Score Library", "Browse, search, sort, favourite, and manage imported scores."],
    ["View & Edit Score", "View rendered notation; edit pitch, duration, clef, articulations."],
    ["Play Score", "Playback via CelloSynthesizer with cursor tracking and auto-scroll."],
    ["Export Score", "Export to MIDI, MusicXML, or PDF with selectable visual style and watermark."],
    ["Tune Cello", "Chromatic tuner with HPS pitch detection and reference tones."],
    ["Use Metronome", "Configurable BPM/time-signature metronome with tempo logging."],
    ["Play Drone Tone", "Sustained cello tones for intonation practice with feedback."],
    ["Run Scale Trainer", "Walk through a scale/arpeggio drill rendered as real notation; Listen mode plays it back."],
    ["Run Practice Plan", "Step through an ordered routine of exercises, scales, scores and rests."],
    ["Author Practice Plan", "Build a custom plan in the Plan Editor."],
    ["Coach: Bow", "Live bow-pressure / consistency feedback."],
    ["Coach: Vibrato", "Live oscilloscope of pitch deviation with rate and depth read-out and curriculum levels."],
    ["Coach: Intonation Review", "Score-aligned per-note tuning feedback with rating bands and an exportable PDF report."],
    ["Log Practice Session", "Record duration, piece, category, notes, and optional audio."],
    ["Track Gamification", "Earn XP, level up, maintain streaks, unlock achievements."],
    ["Manage Practice Goals", "Create, track, and complete practice goals."],
    ["View Statistics", "Calendar heatmap, tempo graph, weekly/monthly summaries."],
    ["Log Health & Strain", "Break reminders and session health logging."],
    ["Scan Score (OMR)", "Camera or PDF scan sent to OMR server for recognition."],
    ["Configure Settings", "OMR server URL, PDF style, coach analysis prefs, on-device fallback."],
    ["Record Practice Audio", "Capture microphone audio as .m4a during practice."],
    ["Play Back Recording", "Inline audio player for recorded sessions in journal."],
]
story.append(make_table(uc_data, [140, 310]))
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
    "Navigation uses the AndroidX Navigation Component on a single nav graph. The post-splash "
    "landing destination is the {} — a vertical menu of grid sections, each tile firing an "
    "explicit nav action.".format(b("Hub")), "Body"))
story.append(P(
    "The Hub is organised into four sections, populated programmatically from a Section / Tile "
    "spec inside HubFragment so adding a feature is a one-liner:", "Body"))
story.append(bullet(f"{b('Practice')} — Library, Scale Trainer, Practice Plans, Journal."))
story.append(bullet(f"{b('Tools')} — Metronome, Tuner, Drone, dB Meter."))
story.append(bullet(f"{b('Coach')} — Bow Coach, Vibrato Trainer, Intonation Review."))
story.append(bullet(f"{b('More')} — Settings."))
story.append(P(
    "Additional UI affordances on top of the Hub:", "Body"))
story.append(bullet(f"{b('Resume last practice')} row at the top of the Hub to jump back to the last-used feature."))
story.append(bullet(f"{b('Home-screen shortcuts')} (long-press the launcher icon) for Warm-Up, Metronome and Journal."))
story.append(bullet(f"{b('NavigationRail')} replaces the vertical Hub on screens ≥ sw600dp."))
story.append(bullet(f"{b('Splash screen')} plays ambient cello music and shows a random cellist quote before the Hub."))

# 3.2 Fragments & ViewModels
story.append(P("3.2 Fragments &amp; ViewModels", "H2"))
story.append(P("Sparx diagrams: UI Fragments &amp; ViewModels (04 UI Layer)."))

frag_data = [
    ["Fragment", "ViewModel", "Responsibility"],
    ["SplashFragment", "—", "Splash screen with cellist quotes and ambient music"],
    ["HubFragment", "—", "Post-splash landing menu — Section / Tile builder"],
    ["LibraryFragment", "LibraryViewModel", "Score library grid/list, search, sort, import trigger"],
    ["ScoreViewerFragment", "ScoreViewerViewModel", "Notation display, playback, editing, fingering advisor"],
    ["ImportFragment", "—", "Camera/file import, OMR server communication"],
    ["TunerFragment", "TunerViewModel", "Chromatic tuner with gauge and reference tones"],
    ["MetronomeFragment", "MetronomeViewModel", "BPM control, beat indicators, tempo logging"],
    ["DroneFragment", "DroneViewModel", "Drone tone generator with intonation feedback"],
    ["DecibelMeterFragment", "—", "SPL meter with color-coded safety zones"],
    ["ScaleTrainerFragment", "ScaleTrainerViewModel", "Scale / arpeggio drill rendered as notation, Listen playback"],
    ["PracticePlanListFragment", "PracticePlanListViewModel", "Browse built-in and user-authored plans"],
    ["PracticePlanEditorFragment", "PracticePlanEditorViewModel", "Build a custom ordered plan"],
    ["PracticePlanRunnerFragment", "PracticePlanRunnerViewModel", "Walk through a plan step-by-step (back-guarded)"],
    ["JournalHostFragment", "—", "Tab host for Session / Goals / Stats tabs"],
    ["PracticeJournalFragment", "PracticeJournalViewModel", "Session logging, recording, gamification events"],
    ["GoalsFragment", "GoalsViewModel", "Goal creation, tracking, completion"],
    ["StatsFragment", "StatsViewModel", "Heatmap, graphs, achievements, daily goal ring"],
    ["BowAnalyticsFragment", "BowAnalyticsViewModel", "Bow Coach — live bow-pressure feedback"],
    ["VibratoFragment", "VibratoViewModel", "Vibrato Trainer — oscilloscope, rate / depth, curriculum"],
    ["IntonationHomeFragment", "IntonationHomeViewModel", "Intonation Review — score picker, history, best-per-score"],
    ["IntonationTrainerFragment", "IntonationTrainerViewModel", "Active take — notation cursor, trace, ribbon, tempo"],
    ["IntonationSummaryFragment", "IntonationSummaryViewModel", "Per-take results, coloured score, revisit list, PDF export"],
    ["SettingsFragment", "—", "OMR, PDF style, vibrato/intonation coach prefs"],
]
story.append(make_table(frag_data, [140, 140, 170]))
story.append(Spacer(1, 6))

# 3.3 Custom Views
story.append(P("3.3 Custom Views", "H2"))
story.append(P("Sparx diagram: Custom Views (04 UI Layer). High-performance custom View components:"))
story.append(bullet(f"{b('ScoreCanvasView')} — Full notation rendering with pinch-zoom, pan, playback cursor, and auto-scroll. Reused by the Score Viewer, Scale Trainer, Intonation trainer and summary screens."))
story.append(bullet(f"{b('TunerGaugeView')} — Animated needle gauge for pitch deviation (cents)."))
story.append(bullet(f"{b('BeatIndicatorView')} — Visual metronome beat indicator with accent highlighting."))
story.append(bullet(f"{b('CalendarHeatmapView')} — 3-month Monday-first heatmap with fixed-threshold gold tiers (1/20/45/75/120 min). Cell size scales to portrait width. Timezone-safe local-day bucketing. Tap for day details."))
story.append(bullet(f"{b('TempoGraphView')} — Line chart plotting tempo improvement over time per score."))
story.append(bullet(f"{b('LevelProgressView')} — XP progress bar with cello-themed level titles. Shows streak and lifetime hours."))
story.append(bullet(f"{b('FireworksOverlayView')} — Particle animation triggered on level-ups, streak milestones, and achievement unlocks."))
story.append(bullet(f"{b('XpBurstView')} — Gold serif text overlay that rises and fades on every session save. Carries bonus context (\"Streak saved!\", \"Welcome back!\")."))
story.append(bullet(f"{b('StreakBadgeView')} — Prominent streak badge on Stats tab with pulse animation."))
story.append(bullet(f"{b('AchievementGridView')} — Grid of 25 achievement icons. Locked = dimmed, unlocked = gold glow."))
story.append(bullet(f"{b('DailyGoalRingView')} — Circular progress ring: today's XP vs. auto-computed target."))
story.append(bullet(f"{b('CategoryBreakdownView')} — Horizontal stacked bar of practice minutes per category this month."))
story.append(bullet(f"{b('DecibelBarView')} — Real-time SPL bar with color-coded safety zones."))
story.append(bullet(f"{b('PracticeLogAdapter')} — Session list with tap-to-expand inline recording player."))
story.append(bullet(f"{b('VibratoOscilloscopeView')} — Scrolling waveform of pitch deviation around the centre frequency. A clean sine indicates a controlled vibrato."))
story.append(bullet(f"{b('IntonationTraceView')} — Scrolling 6-second window of cents deviation drawn over the expected pitch line, used inside the Intonation trainer."))
story.append(bullet(f"{b('IntonationScoreView')} — Horizontal note ribbon for the Intonation trainer / summary, each cell coloured by the current rating band."))

# 3.4 Domain Model
story.append(P("3.4 Domain Model", "H2"))
story.append(P("Sparx diagram: Score Domain Model (02 Domain Model). Core classes:"))

dm_data = [
    ["Class", "Type", "Description"],
    ["Score", "Class", "Root object: title, composer, parts, tempos"],
    ["Part", "Class", "Instrument part within a score (contains measures)"],
    ["Measure", "Class", "Single bar: music elements, time / key signature, optional tempo mark"],
    ["MusicElement", "Sealed", "Base type for Note, ChordNote, Rest"],
    ["Note", "Class", "Pitched note with duration, ties, articulations, fingering, staff"],
    ["ChordNote", "Class", "Stacked notes sharing a stem; trainer scores the top voice"],
    ["Rest", "Class", "Rest element with duration"],
    ["Pitch", "Class", "Step / octave / alter, with toMidiNote() and toFrequency()"],
    ["Fingering", "Class", "Cello fingering: finger number, string, position"],
    ["TempoMark", "Class", "Tempo indication (BPM, beat unit, optional text)"],
    ["TimeSignature", "Class", "Beats per measure and beat unit"],
    ["KeySignature", "Class", "Key with sharps/flats count"],
    ["LevelTitles", "Object", "Cello-themed tier names: Beginner → Legendary"],
    ["AchievementCatalog", "Object", "25 achievement definitions with evaluate() lambdas"],
    ["StreakResult", "Sealed class", "Variants: Started, SameDay, Continued, Saved, Reset"],
    ["IntonationSession", "Class", "One Intonation Review take: notes scored, BPM, summary"],
    ["NoteIntonationResult", "Class", "Per-note rating: cents stats, attack offset, sample count, band"],
    ["IntonationSummary", "Class", "Aggregate of one session: counts per band, mean cents, 0–100 score, grade"],
    ["IntonationRating", "Enum", "IN_TUNE / SLIGHTLY_OFF / OFF / VERY_OFF / MISSED"],
    ["IntonationAligner.ExpectedNote", "Class", "Pre-computed timeline entry: measure, tick, expected Hz, start/end seconds"],
]
story.append(make_table(dm_data, [150, 70, 230]))
story.append(Spacer(1, 6))

# 3.5 Data Layer
story.append(P("3.5 Data Layer", "H2"))
story.append(P("Sparx diagrams: Entity Relationship Diagram, DAO &amp; Repository Classes (03 Data Layer)."))
story.append(P("Room Database v7 — cello_music_db with 10 entities:"))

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
    ["PracticePlanEntity", "User-authored practice plans (steps stored as JSON)"],
    ["IntonationSessionEntity", "Intonation Review sessions: scoreId, BPM, summary fields, JSON path"],
]
story.append(make_table(entity_data, [140, 310]))
story.append(Spacer(1, 6))
story.append(P(
    "Migration path: v3 → v4 (adds 6 journal tables), v4 → v5 (adds achievements), "
    "v5 → v6 (adds practice plans), v6 → v7 (adds intonation_sessions). The "
    "IntonationSessionRepository writes the heavy per-note JSON to filesDir/intonation/&lt;id&gt;.json "
    "and stores a denormalised summary row in Room so the history list is O(1)."))

story.append(P("DAO Interfaces", "H3"))
story.append(P(
    "Each entity is accessed via a dedicated Room DAO interface: "
    f"{b('ScoreDao')}, {b('PracticeSessionDao')}, {b('PracticeGoalDao')}, "
    f"{b('GamificationDao')}, {b('TempoLogDao')}, {b('MeasurePracticeDao')}, "
    f"{b('HealthLogDao')}, {b('AchievementDao')}, {b('PracticePlanDao')}, {b('IntonationSessionDao')}. "
    "All DAOs are exposed by the AppDatabase singleton."))

story.append(P("Repositories", "H3"))
story.append(P(
    f"{b('ScoreRepository')}, {b('JournalRepository')}, {b('GoalRepository')}, "
    f"{b('GamificationRepository')}, {b('TempoRepository')}, {b('HealthRepository')}, "
    f"{b('AchievementRepository')}, {b('PracticePlanRepository')}, {b('IntonationSessionRepository')}. "
    "Repositories encapsulate DAO access and provide coroutine-safe APIs to ViewModels."))

# 3.6 Audio & Processing Engines
story.append(P("3.6 Audio &amp; Processing Engines", "H2"))
story.append(P("Sparx diagram: Audio &amp; Processing Services (05 Services)."))
story.append(bullet(f"{b('TunerEngine')} — AudioRecord-based real-time pitch detection using a custom radix-2 DIF FFT and Harmonic Product Spectrum (HPS) algorithm. Delegates spectral analysis to {b('HpsProcessor')}. Uses {b('NoteFrequencyUtil')} for frequency-to-note mapping. Optimised for low cello frequencies (C2 = 65 Hz). Analysis rate is configurable via prefs so the Vibrato and Intonation coaches can dial latency vs. CPU."))
story.append(bullet(f"{b('MetronomeEngine')} — AudioTrack-based sample-accurate metronome with zero-drift timing across long sessions."))
story.append(bullet(f"{b('ScorePlayer / MidiScoreEncoder')} — Converts the internal Score model into MIDI-like events for playback via CelloSynthesizer. setTempoMultiplier and setTranspose run off the main thread via controlScope.launch with reencodeMutex to prevent concurrent rebuilds and ANR. {b('StandardMidiFileWriter')} handles SMF export."))
story.append(bullet(f"{b('CelloSynthesizer')} — Real-time PCM audio synthesis engine. Renders sine-wave cello tones via AudioTrack.write() on a background coroutine. AudioTrack lifecycle is owned by the renderLoop (not the caller) to eliminate the write-after-release native race that caused SIGSEGV on rapid tempo changes."))
story.append(bullet(f"{b('RecordingManager')} — Captures microphone audio as .m4a files. Recording path is held in pendingRecordingPath between Stop Rec and Save so the file is never orphaned."))
story.append(bullet(f"{b('Drone Generator (in DroneFragment)')} — Synthesises sustained cello-like tones using a 7-harmonic overtone series (weights: 0.45, 0.25, 0.15, 0.08, 0.04, 0.02, 0.01) with adjustable volume."))
story.append(bullet(f"{b('CelloFingeringAdvisor')} — Suggests fingerings and position markers (I–IV) for cello notation."))
story.append(bullet(f"{b('VibratoAnalyzer')} — Consumes TunerEngine pitch samples while the user holds a sustained note; estimates vibrato rate (Hz) and depth (cents) from the pitch envelope. Curriculum bands defined in {b('VibratoCurriculum')}."))
story.append(bullet(f"{b('IntonationAligner')} — Pre-trainer pass that walks the cello part of a Score and produces a flat tick-ordered list of ExpectedNote entries with absolute start/stop times in seconds at the chosen tempo. Honours global and per-measure tempo marks; skips the continuation half of tied notes by extending the previous bin."))
story.append(bullet(f"{b('IntonationAnalyzer')} — Online accumulator that bins TunerEngine samples against the ExpectedNote timeline (binary search by startSec). Pitch-class folds octave errors so a wrong-octave attack is graded as an in-tune finger landing rather than a 1200-cent miss. Reduces every bin to a NoteIntonationResult on finish() with a per-band rating."))
story.append(bullet(f"{b('IntonationScoring')} — Reduces a list of NoteIntonationResults into an IntonationSummary: per-band counts, mean signed/abs cents, and a 0–100 weighted score (1.0 IN_TUNE / 0.75 SLIGHTLY_OFF / 0.40 OFF / 0.10 VERY_OFF / 0.0 MISSED)."))
story.append(bullet(f"{b('IntonationTrainer')} — Session coordinator. Owns a TunerEngine, the ExpectedNote timeline, and the wall-clock since Start. Drives the IDLE → COUNTING_IN → PLAYING → FINISHED state machine; emits StateFlow streams for elapsed seconds, latest sample, live bins (rating snapshot per note) and final session."))

# 3.7 Score Import Pipeline
story.append(P("3.7 Score Import Pipeline", "H2"))
story.append(P("Multiple import paths (Sparx sequence: Score Import Sequence):"))
story.append(bullet(f"{b('MusicXML')} — Parsed by {b('MusicXmlParser')} into the internal Score model (highest fidelity)."))
story.append(bullet(f"{b('MIDI')} — Parsed by {b('MidiFileParser')}."))
story.append(bullet(f"{b('Camera/PDF via OMR')} — Image captured by CameraX or PDF file sent to the OMR server via {b('OmrServerClient')}. On-device fallback via {b('OmrProcessor')} (lower accuracy). Returned MusicXML is ingested locally."))
story.append(bullet(f"{b('Built-in MIDI library')} — Bach Cello Suites Nos. 1 and 4 bundled in assets."))

# 3.8 Export
story.append(P("3.8 Export", "H2"))
story.append(P(
    f"{b('ScoreExporter')} supports MIDI, MusicXML, and PDF export with professional layout (title, "
    "composer, instrument label, key signatures). The PDF path now selects between three "
    "renderer styles via {} and an optional watermark flag:".format(b("PdfExportPrefs"))))
story.append(bullet(f"{b('Classic')} — crisp engraved look (default)."))
story.append(bullet(f"{b('Sketchy Pen')} — hand-drawn ink lines, implemented in {b('ScorePdfHandDrawn')}."))
story.append(bullet(f"{b('PaintKit')} — painterly textured rendering, implemented in {b('ScorePdfPaintKit')}."))
story.append(bullet(f"{b('Watermark toggle')} — adds a subtle Lord of the Strings watermark."))
story.append(P(
    f"{b('IntonationReportPdf')} produces the per-session Intonation Review report directly with "
    "Android's PdfDocument + Canvas API: A4 multi-page layout with header, large 0–100 score, five "
    "colour-coded band cards, average-cents tendency line and a paginated revisit table."))

# 3.9 Gamification Engine
story.append(P("3.9 Gamification Engine", "H2"))
story.append(P("The gamification system provides motivation and feedback across every practice session:"))
story.append(bullet(f"{b('XP &amp; Levels:')} 10 XP per minute practiced. Level = totalPoints / 10,000. Each level has a cello-themed title (Novice at 1, Virtuoso at 20, Legendary at 100+). Level-up toasts distinguish same-tier from new-tier transitions (bigger celebration with 8 fireworks)."))
story.append(bullet(f"{b('Streaks:')} Consecutive practice days tracked via StreakResult sealed class. Two-day grace window (\"streak saver\") forgives a single missed day. Milestones at 3, 7, 14, 30, 60, 100, 180, 365 days award scaled bonus XP."))
story.append(bullet(f"{b('Comeback Bonus:')} +500 XP flat when returning after a 3+ day gap. Read before updateStreak() mutates lastPracticeDateMs."))
story.append(bullet(f"{b('Variety Bonus:')} +200 XP when the session's category hasn't appeared in the last 7 days. Checked before session insert so the count isn't polluted."))
story.append(bullet(f"{b('Daily Goal Ring:')} Circular progress ring on Stats tab. Target = 7-day rolling average minutes × 10, rounded to nearest 50, floored at 100 XP. Needs ≥ 2 practice days in last week for a meaningful target; otherwise shows placeholder."))
story.append(bullet(f"{b('25 Achievements:')} AchievementCatalog defines Defs with evaluate(stats) lambdas. AchievementRepository evaluates after every save and persists unlocks. Grid shown on Stats tab."))

# 3.10 Coach Engines
story.append(P("3.10 Coach Engines", "H2"))
story.append(P(
    "The Coach section sits on top of the same audio infrastructure as the Tuner. Each coach owns "
    "a TunerEngine instance and a domain-specific analyser:"))
story.append(bullet(f"{b('Bow Coach')} — live bow-pressure / consistency feedback shown in the BowAnalyticsFragment."))
story.append(bullet(f"{b('Vibrato Trainer')} — VibratoAnalyzer estimates rate and depth from the pitch envelope, VibratoCurriculum defines guided drill levels, VibratoPrefs stores per-user analysis-rate and target-band overrides."))
story.append(bullet(f"{b('Intonation Review')} — Trainer / Aligner / Analyzer / Scoring decomposed for clarity (see 3.6). The trainer fragment embeds a ScoreCanvasView so the student reads from real notation; pressing Stop or playing through to the end persists a session via IntonationSessionRepository (file + Room row) and the summary fragment shows the result with optional PDF export."))

# ═══════════════════════════════════════════════════════════════════
# 4. OMR Server
# ═══════════════════════════════════════════════════════════════════
story.append(P("4. OMR Server Architecture (Backend)", "H1"))
story.append(P(
    "The server is designed for high-latency, high-accuracy processing of musical scores. Deployable via Docker."))
story.append(bullet(f"{b('Processing Pipeline:')} Receives a Base64 PDF or image via the /omr endpoint. If it is a PDF, pdf2image (Poppler) renders pages into 300 DPI PNG images."))
story.append(bullet(f"{b('Symbol Recognition:')} The oemer Engine performs binarisation, staff-line detection, and symbol classification."))
story.append(bullet(f"{b('Data Assembly:')} Individual page results are merged, and measures are renumbered into a single coherent MusicXML document before being returned to the client."))
story.append(bullet(f"{b('Health Check:')} GET /health endpoint for connectivity validation from the app Settings screen."))

# ═══════════════════════════════════════════════════════════════════
# 5. Component Architecture
# ═══════════════════════════════════════════════════════════════════
story.append(P("5. Component Architecture", "H1"))
story.append(P("Sparx diagram: Component Architecture (06 Component Architecture). "
               "The Android app is decomposed into the following logical components:"))
story.append(bullet(f"{b('UI Layer')} — HubFragment + Section/Tile spec, Fragments, ViewModels, Adapters, Custom Views"))
story.append(bullet(f"{b('Domain Layer')} — Score model, Intonation domain (ExpectedNote, NoteIntonationResult, IntonationSession, IntonationRating), LevelTitles, AchievementCatalog"))
story.append(bullet(f"{b('Data Layer')} — Room database (v7, 10 entities), DAOs, repositories, migrations 3→4 / 4→5 / 5→6 / 6→7"))
story.append(bullet(f"{b('Audio Services')} — TunerEngine, MetronomeEngine, CelloSynthesizer, DroneGenerator, VibratoAnalyzer, IntonationAligner / Analyzer / Scoring / Trainer"))
story.append(bullet(f"{b('Import / Export')} — MusicXmlParser, MidiFileParser, ScoreExporter (multi-style PDF), ScorePdfHandDrawn, ScorePdfPaintKit, IntonationReportPdf, StandardMidiFileWriter"))
story.append(bullet(f"{b('OMR Pipeline')} — OmrServerClient, OmrProcessor, CameraX integration"))
story.append(bullet(f"{b('Practice Routines')} — Scale Trainer, Practice Plans (list / editor / runner), Resume-last-practice"))
story.append(bullet(f"{b('Gamification Engine')} — GamificationRepository, AchievementRepository, streak/bonus logic"))
story.append(bullet(f"{b('Android Platform')} — Navigation Component, Room, AudioRecord, AudioTrack, CameraX, FileProvider"))

# ═══════════════════════════════════════════════════════════════════
# 6. Deployment Architecture
# ═══════════════════════════════════════════════════════════════════
story.append(P("6. Deployment Architecture", "H1"))
story.append(P("Sparx diagram: Deployment Architecture (06 Component Architecture)."))

deploy_data = [
    ["Node / Artifact", "Description"],
    ["Android Device", "User's phone or tablet running Android 8.0+ (API 26)"],
    ["LordOfTheStrings.apk", "Kotlin Android application (single-activity, MVVM, Hub-first nav)"],
    ["Room SQLite DB", "Local cello_music_db (v7, 10 entities) on device storage"],
    ["filesDir/intonation/", "Per-session JSON blobs for Intonation Review takes"],
    ["FileProvider", "Authority ${applicationId}.fileprovider — shares exported PDFs (Score PDF, Intonation Report)"],
    ["OMR Server Host", "Cloud or LAN server running the Flask OMR service"],
    ["Flask OMR Service", "Python Flask app exposing /omr and /health endpoints"],
    ["oemer Engine", "ML-based optical music recognition library on server"],
]
story.append(make_table(deploy_data, [140, 310]))
story.append(Spacer(1, 6))

# ═══════════════════════════════════════════════════════════════════
# 7. UI Theme
# ═══════════════════════════════════════════════════════════════════
story.append(P("7. UI Theme Architecture", "H1"))
story.append(P("The app uses two distinct visual themes:"))
story.append(bullet(f"{b('Black/Dark Theme (Library, Score Viewer)')} — Deep blacks (#0A0A0A) with light text for comfortable score reading."))
story.append(bullet(f"{b('Dark Oak Antique Theme (Hub, Tools, Coach, Journal, Settings)')} — Warm wood tones (#2C1810 base) with antique gold (#C9A84C) and aged ivory (#F4E4C1) accents, evoking the aesthetic of classical instruments. The Intonation Report PDF mirrors this palette so the exported report looks of a piece with the in-app summary."))

# ═══════════════════════════════════════════════════════════════════
# 8. Splash Screen
# ═══════════════════════════════════════════════════════════════════
story.append(P("8. Splash Screen", "H1"))
story.append(P(
    'The app launches with a fullscreen Splash Screen that plays "Sovereign Timber" (MP3 from assets) '
    "as ambient cello music. A random cellist quote (20 entries from Jacqueline du Pré, Pablo Casals, "
    "Yo-Yo Ma, Rostropovich, and others) is displayed in ivory/gold serif text at the top of the screen. "
    "Tapping anywhere dismisses the splash and navigates to the Hub."))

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
story.append(P("10. Data Flow: Practice Session Save with Gamification", "H1"))
story.append(P("Sparx sequence: Practice Session with Gamification Sequence (01 Use Cases)."))
story.append(P("1. User fills the session form (piece, duration, rating, category, notes) and optionally records audio."))
story.append(P("2. Variety bonus eligibility is checked (category count in last 7 days) before the session is inserted."))
story.append(P("3. Session row is inserted via JournalRepository. Health strain is logged if reported."))
story.append(P("4. Days since last practice is read (for comeback bonus) before updateStreak() mutates the timestamp."))
story.append(P("5. Base XP (duration × 10) is awarded. Streak is updated, returning a StreakResult."))
story.append(P("6. Bonuses are awarded: comeback (+500 if gap ≥ 3 days), variety (+200 if fresh category), streak milestone (scaled)."))
story.append(P("7. Goal progress is refreshed; completed goals award +1000 bonus."))
story.append(P("8. AchievementRepository evaluates all 25 definitions against post-save stats."))
story.append(P("9. UI events emitted: SessionSaved (XP burst), LevelUp (with title/tier), StreakAdvanced/Saved, ComebackBonus, VarietyBonus, AchievementsUnlocked, GoalCompleted. Fireworks fire for major events."))

# ═══════════════════════════════════════════════════════════════════
# 11. Data Flow: Intonation Review Take
# ═══════════════════════════════════════════════════════════════════
story.append(P("11. Data Flow: Intonation Review Take", "H1"))
story.append(P("From score-pick to persisted session and PDF export:"))
story.append(P(
    "1. User picks a score in IntonationHomeFragment. The selected scoreId (Long, Room rowId) is "
    "passed via the navigation argument bundle to IntonationTrainerFragment."))
story.append(P(
    "2. IntonationTrainerViewModel.load() reads the score from Room, hydrates it into the in-memory "
    "Score model, and constructs an IntonationTrainer (which builds the ExpectedNote timeline via "
    "IntonationAligner against the chosen BPM)."))
story.append(P(
    "3. The fragment hands the freshly-loaded Score to ScoreCanvasView for notation rendering, "
    "and seeds the trace / ribbon with the timeline."))
story.append(P(
    "4. On Start: a configurable count-in window plays (silent). The trainer flips IDLE → "
    "COUNTING_IN → PLAYING and launches a TunerEngine on Dispatchers.IO. Each pitch sample is "
    "binned by IntonationAnalyzer against the ExpectedNote at that timestamp; live bins drive the "
    "ribbon, the latest sample drives the trace and the hint line."))
story.append(P(
    "5. Tempo +/- between takes calls IntonationTrainerViewModel.applyBpm(): tears down the active "
    "take cleanly (cancels pumpJob, stops TunerEngine), rebuilds the trainer in-place against the "
    "cached Score with the new BPM, and refreshes the timeline-derived views."))
story.append(P(
    "6. On Stop or natural FINISHED: trainer.stop() cancels the audio loop. The VM serialises the "
    "save through a single tracked Job (so the explicit stop and the state-collector-driven save "
    "can't double-write). buildSession() runs analyzer.finish(), summarises with "
    "IntonationScoring, writes the per-note JSON to filesDir/intonation/&lt;id&gt;.json, and "
    "inserts the denormalised summary row."))
story.append(P(
    "7. The fragment observes savedSessionId and navigates to IntonationSummaryFragment, which "
    "shows the score, bands, coloured score and revisit list — and an Export PDF action that "
    "produces an Intonation Report via IntonationReportPdf and shares it through the FileProvider."))

# ═══════════════════════════════════════════════════════════════════
# 12. Data Flow: Vibrato Trainer Session
# ═══════════════════════════════════════════════════════════════════
story.append(P("12. Data Flow: Vibrato Trainer Session", "H1"))
story.append(P(
    "1. User opens Hub → Coach → Vibrato Trainer. VibratoFragment requests RECORD_AUDIO."))
story.append(P(
    "2. On Start, VibratoViewModel launches a TunerEngine (analysis rate from VibratoPrefs) and "
    "feeds samples into VibratoAnalyzer."))
story.append(P(
    "3. VibratoAnalyzer maintains a windowed pitch buffer, estimates the centre frequency, and "
    "emits rate (Hz) and depth (cents) along with a stream of deviation samples."))
story.append(P(
    "4. VibratoOscilloscopeView draws the deviation waveform; the read-out shows live rate /"
    " depth; the curriculum (VibratoCurriculum) supplies the target band for the active drill."))
story.append(P(
    "5. On Stop the audio loop is cancelled and the user can advance the drill or change settings."))

# ═══════════════════════════════════════════════════════════════════
# Appendix A: Sparx EA Diagram Index
# ═══════════════════════════════════════════════════════════════════
story.append(PageBreak())
story.append(P("Appendix A: Sparx Enterprise Architect Diagram Index", "H1"))
story.append(P(
    "The Sparx EA model under the \"CelloMusicApp (Lord of the Strings)\" package now covers the "
    "Hub, Coach and Practice Plan additions:"))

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
    ["01 Use Cases", "Intonation Review Take Sequence", "Sequence"],
    ["01 Use Cases", "Vibrato Trainer Session Sequence", "Sequence"],
    ["01 Use Cases", "Practice Plan Run Sequence", "Sequence"],
    ["02 Domain Model", "Score Domain Model", "Class"],
    ["02 Domain Model", "Intonation Domain Model", "Class"],
    ["03 Data Layer", "Entity Relationship Diagram (v7)", "Class"],
    ["03 Data Layer", "DAO & Repository Classes", "Class"],
    ["04 UI Layer", "UI Fragments & ViewModels", "Class"],
    ["04 UI Layer", "Custom Views", "Class"],
    ["04 UI Layer", "Hub Section / Tile Spec", "Class"],
    ["05 Services", "Audio & Processing Services", "Class"],
    ["05 Services", "Coach Engines (Bow / Vibrato / Intonation)", "Class"],
    ["06 Component Architecture", "Component Architecture", "Component"],
    ["06 Component Architecture", "Deployment Architecture", "Deployment"],
    ["07 Navigation", "Navigation Flow (Hub-first)", "Activity"],
]
story.append(make_table(diag_data, [140, 230, 80]))
story.append(Spacer(1, 10))
story.append(Paragraph(
    "The Navigation Flow diagram covers the full screen graph: Splash Screen → Hub → "
    "Practice (Library / Score Viewer / Import / Scale Trainer / Practice Plan list, editor, "
    "runner / Journal) · Tools (Tuner / Metronome / Drone / dB Meter) · Coach (Bow Coach / "
    "Vibrato Trainer / Intonation home, trainer, summary) · More (Settings), with Resume-last-"
    "practice short-circuiting straight back into the last destination.",
    styles["SmallBody"]))

# ── Build ──
doc.build(story)
print(f"architecture.pdf generated at {OUTPUT}.")
