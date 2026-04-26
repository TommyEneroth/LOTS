package com.cellomusic.app.ui.intonation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cellomusic.app.audio.intonation.IntonationAligner
import com.cellomusic.app.audio.intonation.IntonationAnalyzer
import com.cellomusic.app.audio.intonation.IntonationSession
import com.cellomusic.app.audio.intonation.IntonationTrainer
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.repository.IntonationSessionRepository
import com.cellomusic.app.data.repository.ScoreRepository
import com.cellomusic.app.domain.model.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * ViewModel for the active intonation-review take.
 *
 * Loads the score on construction (or via [load]), wires up the
 * [IntonationTrainer], and translates its raw flows into UI-friendly
 * shapes:
 *   · A bounded `(timeSec, cents)` deque the trace view consumes.
 *   · A name→rating map the score-overlay view consumes.
 *   · Plain-language hint text below the score row.
 *
 * On stop / completion, persists the finished [IntonationSession] via
 * [IntonationSessionRepository] and exposes its `sessionId` so the
 * fragment can navigate to the summary screen.
 */
class IntonationTrainerViewModel(application: Application) : AndroidViewModel(application) {

    enum class LoadState { LOADING, READY, NOT_FOUND }

    private val ctx get() = getApplication<Application>().applicationContext
    private val scoreRepo: ScoreRepository = ScoreRepository(ctx)
    private val sessionRepo: IntonationSessionRepository =
        IntonationSessionRepository.get(ctx)

    private val _loadState = MutableStateFlow(LoadState.LOADING)
    val loadState: StateFlow<LoadState> = _loadState

    private val _score = MutableStateFlow<Score?>(null)
    val score: StateFlow<Score?> = _score

    private var trainer: IntonationTrainer? = null

    private val _state = MutableStateFlow(IntonationTrainer.State.IDLE)
    val state: StateFlow<IntonationTrainer.State> = _state

    private val _elapsedSec = MutableStateFlow(0f)
    val elapsedSec: StateFlow<Float> = _elapsedSec

    /** Bounded deque of (timeSec, cents) for the trace view.  We keep
     *  ~6 seconds worth so even at a 50 Hz analysis rate we cap at 300
     *  entries — comfortably cheap to redraw. */
    private val _trace = MutableStateFlow<List<Pair<Float, Float>>>(emptyList())
    val trace: StateFlow<List<Pair<Float, Float>>> = _trace
    private val traceDeque = ArrayDeque<Pair<Float, Float>>()
    private val TRACE_WINDOW_SEC = 6f

    /** Latest live ratings keyed by noteId — drives the score overlay. */
    private val _ratings = MutableStateFlow<Map<String, com.cellomusic.app.audio.intonation.IntonationRating>>(emptyMap())
    val ratings: StateFlow<Map<String, com.cellomusic.app.audio.intonation.IntonationRating>> = _ratings

    /** Plain-language hint, e.g. "A little flat — push the finger forward". */
    private val _hint = MutableStateFlow("Tap Start to begin")
    val hint: StateFlow<String> = _hint

    /** UUID of the session that was just saved.  The fragment observes
     *  this and navigates to the summary screen when it goes non-null.
     *  Cleared after navigation via [consumeSavedSession]. */
    private val _savedSessionId = MutableStateFlow<String?>(null)
    val savedSessionId: StateFlow<String?> = _savedSessionId

    private var pumpJob: Job? = null
    /** In-flight save coroutine.  Both `vm.stop()` and the pumpJob's
     *  state collector route through `save()`, so without this guard a
     *  natural Stop fires the save twice.  We keep one Job at a time;
     *  if it's active, the second caller is a no-op. */
    private var saveJob: Job? = null

    // What's currently loaded.  Used to decide whether `load` is a no-op,
    // a fast in-place tempo swap, or a full DB-backed cold load.
    private var loadedScoreId: Long = -1L
    private var loadedUserBpm: Int? = null

    /** Load the score by its Room id, then build the trainer. */
    fun load(scoreEntityId: Long, userBpmOverride: Int? = null) {
        // Same score + same tempo as we already have? Nothing to do.
        if (_loadState.value == LoadState.READY
            && trainer != null
            && loadedScoreId == scoreEntityId
            && loadedUserBpm == userBpmOverride
        ) return

        // Stop any active take before swapping the trainer out — leaving
        // the old TunerEngine and pumpJob alive across a reload races on
        // the mic and crashes the analyzer when a stray sample arrives.
        teardownActiveTake()
        _loadState.value = LoadState.LOADING
        viewModelScope.launch(Dispatchers.IO) {
            val db = AppDatabase.getInstance(ctx)
            val entity = db.scoreDao().getScoreById(scoreEntityId)
            if (entity == null) {
                _loadState.value = LoadState.NOT_FOUND
                return@launch
            }
            val score = scoreRepo.loadScore(entity)
            if (score == null) {
                _loadState.value = LoadState.NOT_FOUND
                return@launch
            }
            _score.value = score
            trainer = IntonationTrainer(ctx, score, partIndex = 0, userBpm = userBpmOverride)
            loadedScoreId = scoreEntityId
            loadedUserBpm = userBpmOverride
            _loadState.value = LoadState.READY
        }
    }

    /**
     * Apply a tempo change without re-reading the score from Room.
     *
     * Rebuilds the [IntonationTrainer] in place against the cached
     * [Score] so the new BPM actually drives the timeline.  Falls back
     * to a full [load] if the score isn't cached yet (e.g. first call).
     *
     * Deliberately skips toggling [loadState], so the fragment's
     * READY-branch UI doesn't flash through "Loading…" for a one-shot
     * tempo nudge.  The fragment is responsible for refreshing any
     * timeline-derived views after this call returns.
     */
    fun applyBpm(scoreEntityId: Long, userBpmOverride: Int?) {
        val cached = _score.value
        if (_loadState.value != LoadState.READY
            || cached == null
            || loadedScoreId != scoreEntityId
            || trainer == null
        ) {
            load(scoreEntityId, userBpmOverride)
            return
        }
        if (loadedUserBpm == userBpmOverride) return
        teardownActiveTake()
        trainer = IntonationTrainer(ctx, cached, partIndex = 0, userBpm = userBpmOverride)
        loadedUserBpm = userBpmOverride
    }

    /** Cancel any in-flight take and reset all live flows.  Called both
     *  on a fresh [load] and on every tempo swap so the next [start]
     *  begins from a known-clean state. */
    private fun teardownActiveTake() {
        pumpJob?.cancel(); pumpJob = null
        trainer?.stop()
        trainer = null
        _state.value = IntonationTrainer.State.IDLE
        _elapsedSec.value = 0f
        traceDeque.clear()
        _trace.value = emptyList()
        _ratings.value = emptyMap()
        _hint.value = "Tap Start to begin"
    }

    fun timeline(): List<IntonationAligner.ExpectedNote> =
        trainer?.timeline ?: emptyList()

    /** Lookup the expected note covering wall-clock `t` seconds. */
    fun expectedAt(t: Float): IntonationAligner.ExpectedNote? =
        trainer?.expectedAt(t)

    fun totalDurationSec(): Float = trainer?.totalDurationSec ?: 0f

    fun effectiveBpm(): Int = trainer?.effectiveBpm ?: 80
    fun tempoSource(): String = trainer?.tempoSource ?: "score"

    fun start() {
        if (_state.value == IntonationTrainer.State.PLAYING ||
            _state.value == IntonationTrainer.State.COUNTING_IN) return
        // Coming back from FINISHED — replace the trainer so the analyzer
        // starts from a clean slate.  Otherwise the previous take's bins
        // would bleed into the new run and the saved session would be a
        // mash-up of two attempts.
        if (_state.value == IntonationTrainer.State.FINISHED) {
            val cached = _score.value
            if (cached != null) {
                teardownActiveTake()
                trainer = IntonationTrainer(ctx, cached, partIndex = 0, userBpm = loadedUserBpm)
            }
        }
        val t = trainer ?: return
        traceDeque.clear()
        _trace.value = emptyList()
        _ratings.value = emptyMap()
        t.start(viewModelScope)
        pumpJob = viewModelScope.launch {
            // Combine flows manually — `combine` would emit on every
            // sub-flow update which is fine, but we also want a single
            // place to compute hint text from the latest expected note.
            launch { t.state.collectLatest { _state.value = it; if (it == IntonationTrainer.State.FINISHED) save(t) } }
            launch { t.elapsedSec.collectLatest { _elapsedSec.value = it } }
            launch { t.latestSample.collectLatest { sample ->
                if (sample != null && !sample.centsFromExpected.isNaN()) {
                    traceDeque.addLast(sample.timeSec to sample.centsFromExpected)
                    val cutoff = sample.timeSec - TRACE_WINDOW_SEC
                    while (traceDeque.isNotEmpty() && traceDeque.first().first < cutoff) {
                        traceDeque.removeFirst()
                    }
                    _trace.value = traceDeque.toList()
                    _hint.value = buildHint(sample, t)
                }
            } }
            launch { t.liveBins.collectLatest { bins -> _ratings.value = bins.associate { it.noteId to it.currentRating } } }
        }
    }

    fun stop() {
        val t = trainer ?: return
        if (_state.value == IntonationTrainer.State.IDLE ||
            _state.value == IntonationTrainer.State.FINISHED) return
        t.stop()
        save(t)
    }

    private fun save(t: IntonationTrainer) {
        // Guard against double-save: both the explicit stop() and the
        // pumpJob's state collector (which fires when the trainer flips
        // to FINISHED) call into here.  The Boolean check on
        // _savedSessionId alone is racy because both calls happen on the
        // main thread before either coroutine has run, so we also gate
        // on whether a save Job is already in flight.
        if (_savedSessionId.value != null) return
        if (saveJob?.isActive == true) return
        saveJob = viewModelScope.launch(Dispatchers.IO) {
            // Wrap in try/catch so a serialisation or IO failure surfaces
            // as a logcat warning instead of crashing the app — the
            // analyzer can produce Float.NaN entries for unplayed notes
            // and we want any future fragility here to fail soft.
            try {
                val session = t.buildSession()
                // Even an empty session is saved — gives the user feedback
                // that the take registered, and lets them delete it.
                sessionRepo.save(session)
                _savedSessionId.value = session.sessionId
            } catch (e: Exception) {
                android.util.Log.e(
                    "IntonationTrainerVM",
                    "Failed to save intonation session", e
                )
            }
        }
    }

    fun consumeSavedSession() { _savedSessionId.value = null }

    override fun onCleared() {
        super.onCleared()
        trainer?.stop()
        pumpJob?.cancel()
    }

    private fun buildHint(sample: IntonationTrainer.Sample, t: IntonationTrainer): String {
        val expected = t.expectedAt(sample.timeSec) ?: return "—"
        if (expected.isRest) return "(rest — wait for the next note)"
        val cents = sample.centsFromExpected
        return when {
            kotlin.math.abs(cents) < 8f -> "✓ In tune (${expected.label})"
            cents < -40f                 -> "Very flat on ${expected.label} — much higher"
            cents < -20f                 -> "Flat on ${expected.label} — push finger up"
            cents < -8f                  -> "A little flat on ${expected.label}"
            cents > 40f                  -> "Very sharp on ${expected.label} — much lower"
            cents > 20f                  -> "Sharp on ${expected.label} — pull finger back"
            else                         -> "A little sharp on ${expected.label}"
        }
    }
}
