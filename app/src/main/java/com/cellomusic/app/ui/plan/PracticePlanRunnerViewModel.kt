package com.cellomusic.app.ui.plan

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cellomusic.app.audio.metronome.MetronomeEngine
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.repository.AchievementRepository
import com.cellomusic.app.data.repository.GamificationRepository
import com.cellomusic.app.data.repository.JournalRepository
import com.cellomusic.app.data.repository.PracticePlanRepository
import com.cellomusic.app.data.repository.StreakResult
import com.cellomusic.app.domain.achievement.AchievementCatalog
import com.cellomusic.app.domain.gamification.LevelTitles
import com.cellomusic.app.domain.plan.PracticeBlock
import com.cellomusic.app.domain.plan.PracticePlan
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Runs a [PracticePlan]: counts time on the active block, auto-starts/stops
 * the embedded metronome whenever the block's bpm changes, and — on finish
 * — logs every sufficiently-long block as its own journal session so the
 * student's category analytics, XP, and streak all respond.
 *
 * Gamification is applied ONCE across the whole plan (single streak bump,
 * single level-up notification) rather than per-block, because a plan is
 * conceptually one practice session even though each block lives in its
 * own journal row.
 */
class PracticePlanRunnerViewModel(app: Application) : AndroidViewModel(app) {

    /** Events the fragment surfaces as toasts. */
    sealed class PlanEvent {
        data class PlanSaved(val totalMinutes: Int, val xpEarned: Int, val blocksLogged: Int) : PlanEvent()
        data class LevelUp(val newLevel: Int, val title: String) : PlanEvent()
        data class StreakAdvanced(val newStreak: Int, val isMilestone: Boolean) : PlanEvent()
        data class StreakSaved(val newStreak: Int) : PlanEvent()
        data class AchievementsUnlocked(val defs: List<AchievementCatalog.Def>) : PlanEvent()
        object NothingToSave : PlanEvent()
    }

    private val db = AppDatabase.getInstance(app)
    private val journalRepo = JournalRepository(db.practiceSessionDao())
    private val gamificationRepo = GamificationRepository(db.gamificationDao())
    private val achievementRepo = AchievementRepository(
        db.achievementDao(), db.practiceSessionDao(), db.gamificationDao()
    )
    private val planRepo = PracticePlanRepository(db.practicePlanDao())

    private val engine = MetronomeEngine()
    val beatState: StateFlow<MetronomeEngine.BeatState> = engine.beatState

    // ── Plan state ──
    private val _plan = MutableStateFlow<PracticePlan?>(null)
    val plan: StateFlow<PracticePlan?> = _plan

    private val _currentBlockIdx = MutableStateFlow(0)
    val currentBlockIdx: StateFlow<Int> = _currentBlockIdx

    /** Milliseconds spent on the block the user is on right now. */
    private val _currentBlockElapsedMs = MutableStateFlow(0L)
    val currentBlockElapsedMs: StateFlow<Long> = _currentBlockElapsedMs

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning

    /** True once finishPlan() has committed — UI switches to a summary. */
    private val _isFinished = MutableStateFlow(false)
    val isFinished: StateFlow<Boolean> = _isFinished

    private val _events = MutableSharedFlow<PlanEvent>(extraBufferCapacity = 5)
    val events: SharedFlow<PlanEvent> = _events

    /** Accumulated ms per block, index-aligned with plan.blocks. */
    private val blockElapsedMs = mutableMapOf<Int, Long>()

    /** Wall-clock millis when the CURRENT run began (null if paused/stopped). */
    private var runSegmentStartMs: Long? = null

    init {
        viewModelScope.launch { gamificationRepo.ensureProfile() }

        // Tick the active block's elapsed counter ~5x / second while running.
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(200)
                val startedAt = runSegmentStartMs
                if (_isRunning.value && startedAt != null) {
                    val idx = _currentBlockIdx.value
                    val base = blockElapsedMs[idx] ?: 0L
                    _currentBlockElapsedMs.value = base + (System.currentTimeMillis() - startedAt)
                }
            }
        }
    }

    /**
     * Load any plan — shipped preset *or* user-authored — by its
     * unified domain id.  Suspends because user plans require a
     * database hit; presets resolve in memory.  Returns false if no
     * match in either pool.
     */
    suspend fun loadPlanById(planId: String): Boolean {
        val p = planRepo.findById(planId) ?: return false
        loadPlan(p)
        return true
    }

    fun loadPlan(p: PracticePlan) {
        engine.stop()
        _plan.value = p
        _currentBlockIdx.value = 0
        _currentBlockElapsedMs.value = 0L
        _isRunning.value = false
        _isFinished.value = false
        blockElapsedMs.clear()
        runSegmentStartMs = null
    }

    /** Play / pause. */
    fun togglePlay() {
        if (_plan.value == null || _isFinished.value) return
        if (_isRunning.value) pause() else resume()
    }

    private fun resume() {
        val p = _plan.value ?: return
        val block = p.blocks.getOrNull(_currentBlockIdx.value) ?: return
        if (block.bpm > 0) {
            engine.setTimeSignature(4, 4)
            engine.setBpm(block.bpm)
            engine.start()
        } else {
            engine.stop()
        }
        runSegmentStartMs = System.currentTimeMillis()
        _isRunning.value = true
    }

    private fun pause() {
        engine.stop()
        flushElapsed()
        _isRunning.value = false
    }

    /** Fold the in-flight wall-clock segment into the current block's stored ms. */
    private fun flushElapsed() {
        val startedAt = runSegmentStartMs ?: return
        val idx = _currentBlockIdx.value
        val base = blockElapsedMs[idx] ?: 0L
        val delta = System.currentTimeMillis() - startedAt
        blockElapsedMs[idx] = base + delta
        _currentBlockElapsedMs.value = blockElapsedMs[idx] ?: 0L
        runSegmentStartMs = null
    }

    /** Jump to block index `target`, flushing any accumulated time on the one we leave. */
    private fun switchTo(target: Int) {
        val p = _plan.value ?: return
        if (target < 0 || target >= p.blocks.size) return
        val wasRunning = _isRunning.value
        if (wasRunning) flushElapsed()
        _currentBlockIdx.value = target
        _currentBlockElapsedMs.value = blockElapsedMs[target] ?: 0L
        if (wasRunning) {
            // Auto-start metronome on the new block if it demands one.
            val block = p.blocks[target]
            if (block.bpm > 0) {
                engine.setBpm(block.bpm)
                engine.start()
            } else {
                engine.stop()
            }
            runSegmentStartMs = System.currentTimeMillis()
        }
    }

    fun nextBlock() {
        val p = _plan.value ?: return
        val next = _currentBlockIdx.value + 1
        if (next >= p.blocks.size) {
            // Past the last block — treat as finish.
            finishPlan()
        } else {
            switchTo(next)
        }
    }

    fun previousBlock() {
        switchTo(_currentBlockIdx.value - 1)
    }

    /**
     * End the plan and write it to the journal + gamification.  Safe to
     * call at any point — only blocks with ≥ 30 s of logged time become
     * journal rows.
     */
    fun finishPlan() = viewModelScope.launch {
        val p = _plan.value ?: return@launch
        if (_isFinished.value) return@launch
        if (_isRunning.value) {
            engine.stop()
            flushElapsed()
            _isRunning.value = false
        }
        _isFinished.value = true

        // Filter out trivial blocks (< 30 s) — a pause-and-skip shouldn't
        // pollute the journal with 2-second rows.
        val loggable: List<Pair<PracticeBlock, Long>> =
            p.blocks.mapIndexedNotNull { i, block ->
                val ms = blockElapsedMs[i] ?: 0L
                if (ms >= 30_000L) block to ms else null
            }

        if (loggable.isEmpty()) {
            _events.emit(PlanEvent.NothingToSave)
            return@launch
        }

        val oldLevel = gamificationRepo.getProfile().first()?.currentLevel ?: 0

        var lastSavedTimestamp: Long = System.currentTimeMillis()
        var totalMinutes = 0
        for ((block, ms) in loggable) {
            // Round-up: any started minute counts. Mirrors ScaleTrainerVM.
            val minutes = max(1, ((ms + 30_000L) / 60_000L).toInt())
            totalMinutes += minutes
            val session = journalRepo.saveSession(
                pieceName = "Plan: ${p.name} — ${block.title}",
                notes = block.hint,
                durationMin = minutes,
                selfEval = 4,
                category = block.category,
                bpm = block.bpm
            )
            lastSavedTimestamp = session.timestampMs
        }

        // XP once per plan, not per block — a plan is one practice session.
        val basePoints = totalMinutes * 10
        val leveledUp = gamificationRepo.addSessionPoints(totalMinutes)
        val streak = gamificationRepo.updateStreak()

        var streakBonus = 0
        when (streak) {
            is StreakResult.Continued -> {
                _events.emit(PlanEvent.StreakAdvanced(streak.newStreak, streak.isMilestone))
                if (streak.isMilestone) {
                    streakBonus = gamificationRepo.addStreakMilestoneBonus(streak.newStreak)
                }
            }
            is StreakResult.Saved -> {
                _events.emit(PlanEvent.StreakSaved(streak.newStreak))
                if (streak.isMilestone) {
                    streakBonus = gamificationRepo.addStreakMilestoneBonus(streak.newStreak)
                }
            }
            is StreakResult.Started -> {
                _events.emit(PlanEvent.StreakAdvanced(streak.newStreak, false))
            }
            is StreakResult.SameDay, is StreakResult.Reset -> { /* no-op */ }
        }

        if (leveledUp) {
            val newLevel = gamificationRepo.getProfile().first()?.currentLevel ?: oldLevel
            _events.emit(PlanEvent.LevelUp(newLevel, LevelTitles.titleFor(newLevel)))
        }

        val unlocked = try {
            achievementRepo.evaluateAfterSession(lastSavedTimestamp)
        } catch (_: Throwable) { emptyList() }
        if (unlocked.isNotEmpty()) {
            _events.emit(PlanEvent.AchievementsUnlocked(unlocked))
        }

        _events.emit(PlanEvent.PlanSaved(totalMinutes, basePoints + streakBonus, loggable.size))

        // Home-screen widget mirrors XP/streak.
        com.cellomusic.app.widget.PracticeWidgetProvider.requestUpdate(getApplication())
    }

    /**
     * Abandon the plan without logging.  Used when the user hits Cancel or
     * navigates away mid-plan without pressing Finish.
     */
    fun discard() {
        engine.stop()
        _isRunning.value = false
        runSegmentStartMs = null
    }

    /**
     * True if any block has meaningful accumulated time — used by the
     * fragment's back-press guard to decide whether to warn the user
     * before popping back to the plan list.  Uses the same 30 s threshold
     * as [finishPlan] so a quick scroll-through won't trigger the dialog.
     */
    fun hasAnyElapsedTime(): Boolean {
        // Include any in-flight segment on the active block.
        val startedAt = runSegmentStartMs
        val activeSegmentMs = if (_isRunning.value && startedAt != null)
            System.currentTimeMillis() - startedAt else 0L
        val activeBlockMs = (blockElapsedMs[_currentBlockIdx.value] ?: 0L) + activeSegmentMs
        if (activeBlockMs >= 30_000L) return true
        return blockElapsedMs.any { (idx, ms) ->
            idx != _currentBlockIdx.value && ms >= 30_000L
        }
    }

    override fun onCleared() {
        engine.stop()
        super.onCleared()
    }
}
