package com.cellomusic.app.ui.bow

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cellomusic.app.audio.bow.BowSession
import com.cellomusic.app.data.repository.BowSessionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Loads a finished [BowSession] from disk for the summary screen.
 *
 * Mirrors IntonationSummaryViewModel — single-shot fetch from the
 * repository, surfaced as a nullable StateFlow so the fragment can
 * render a skeleton while loading and then snap to the result.
 */
class BowDrillSummaryViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx get() = getApplication<Application>().applicationContext
    private val repo = BowSessionRepository.get(ctx)

    private val _session = MutableStateFlow<BowSession?>(null)
    val session: StateFlow<BowSession?> = _session

    private val _notFound = MutableStateFlow(false)
    val notFound: StateFlow<Boolean> = _notFound

    fun load(sessionId: String) {
        viewModelScope.launch {
            val s = repo.load(sessionId)
            if (s == null) _notFound.value = true
            else _session.value = s
        }
    }

    fun delete(sessionId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            repo.delete(sessionId)
            onDone()
        }
    }
}
