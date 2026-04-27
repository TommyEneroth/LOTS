package com.cellomusic.app.ui.bow

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cellomusic.app.audio.bow.BowAnalyticsEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * ViewModel for the free-play Bow Coach screen.
 *
 * Hosts the live engine flow and surfaces three streams the fragment
 * collects directly:
 *   · `metrics`        — the latest [BowAnalyticsEngine.BowMetrics] frame.
 *   · `history`        — bounded list of recent samples driving the
 *                        scrolling [BowHistoryView].
 *   · `bowChanges`     — count of detected stroke onsets across the
 *                        current session.
 *   · `avgEvenness`    — running mean of evenness (the headline metric).
 *
 * Drill mode lives in a separate ViewModel ([BowDrillViewModel]); this
 * one is intentionally just the meter + history + counters.
 */
class BowAnalyticsViewModel : ViewModel() {

    private val engine = BowAnalyticsEngine()

    private val _metrics = MutableStateFlow<BowAnalyticsEngine.BowMetrics?>(null)
    val metrics: StateFlow<BowAnalyticsEngine.BowMetrics?> = _metrics.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _bowChanges = MutableStateFlow(0)
    val bowChanges: StateFlow<Int> = _bowChanges.asStateFlow()

    private val _avgEvenness = MutableStateFlow(0f)
    val avgEvenness: StateFlow<Float> = _avgEvenness.asStateFlow()

    /** Bounded history for the scrolling strip — (relSec, amp, even, onset).
     *  We keep ~12s of history so the 10s display always has fresh data
     *  on either edge.  At ~43 Hz emit rate that's about 520 entries. */
    data class HistorySample(
        val tSec: Float,
        val amp: Float,
        val even: Float,
        val onset: Boolean
    )
    private val _history = MutableStateFlow<List<HistorySample>>(emptyList())
    val history: StateFlow<List<HistorySample>> = _history.asStateFlow()
    private val historyDeque = ArrayDeque<HistorySample>()
    private val HISTORY_WINDOW_SEC = 12f

    private var engineJob: Job? = null
    private var startMs: Long = 0L
    private var evenSum = 0f
    private var evenSamples = 0

    fun start() {
        if (_isRunning.value) return
        _isRunning.value = true
        _bowChanges.value = 0
        _avgEvenness.value = 0f
        evenSum = 0f
        evenSamples = 0
        historyDeque.clear()
        _history.value = emptyList()
        startMs = SystemClock.elapsedRealtime()

        engineJob = viewModelScope.launch {
            engine.metricsFlow().collect { m ->
                _metrics.value = m
                val tSec = (SystemClock.elapsedRealtime() - startMs) / 1000f

                if (m.strokeOnset) _bowChanges.value++

                // Running mean of evenness, only counting frames with a
                // meaningful tone (silence and ramp-up don't add to the
                // average — otherwise resting between strokes would
                // tank the headline number).
                if (!m.isSilent && m.evenness > 0f) {
                    evenSum += m.evenness
                    evenSamples++
                    _avgEvenness.value = evenSum / evenSamples
                }

                // Push to the rolling history buffer.
                historyDeque.addLast(HistorySample(tSec, m.amplitude, m.evenness, m.strokeOnset))
                val cutoff = tSec - HISTORY_WINDOW_SEC
                while (historyDeque.isNotEmpty() && historyDeque.first().tSec < cutoff) {
                    historyDeque.removeFirst()
                }
                _history.value = historyDeque.toList()
            }
        }
    }

    fun stop() {
        engineJob?.cancel()
        engineJob = null
        _isRunning.value = false
        _metrics.value = null
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}
