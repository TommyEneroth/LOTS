package com.cellomusic.app.ui.intonation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.db.entity.IntonationSessionEntity
import com.cellomusic.app.data.db.entity.ScoreEntity
import com.cellomusic.app.data.repository.IntonationSessionRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Backs [IntonationHomeFragment].  Joins three streams:
 *
 *   1. all locally imported scores → score picker list,
 *   2. all intonation sessions → recent-history list (newest first),
 *   3. best-per-score sessions → "best %" badge on each score row.
 *
 * The combine + stateIn pair makes the home screen reactive without
 * each row having to peer into the DB itself.
 */
class IntonationHomeViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx get() = getApplication<Application>().applicationContext
    private val sessionsRepo = IntonationSessionRepository.get(ctx)
    private val scoreDao = AppDatabase.getInstance(ctx).scoreDao()

    /** Bundles everything the home screen needs, packed into a single
     *  state object so the fragment's collector only fires once per
     *  meaningful change. */
    data class HomeState(
        val scores: List<ScoreEntity> = emptyList(),
        val sessions: List<IntonationSessionEntity> = emptyList(),
        /** scoreId (UUID, not row id) → best summary for that score. */
        val bestByScoreId: Map<String, IntonationSessionEntity> = emptyMap()
    )

    val state: StateFlow<HomeState> = combine(
        scoreDao.getAllScores(),
        sessionsRepo.all,
        sessionsRepo.bestPerScore
    ) { scores, sessions, best ->
        HomeState(
            scores = scores,
            sessions = sessions,
            bestByScoreId = best.associateBy { it.scoreId }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
}
