package com.cellomusic.app.ui.intonation

import android.app.Application
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cellomusic.app.audio.intonation.IntonationAligner
import com.cellomusic.app.audio.intonation.IntonationRating
import com.cellomusic.app.audio.intonation.IntonationSession
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.repository.IntonationSessionRepository
import com.cellomusic.app.data.repository.ScoreRepository
import com.cellomusic.app.export.IntonationReportPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Backs [IntonationSummaryFragment].
 *
 * Resolves a `sessionId` arg into a fully hydrated [IntonationSession]
 * + (optionally) the source score's timeline so the score-overlay view
 * can render the coloured note grid even though the session JSON itself
 * doesn't carry timing data.
 *
 * Also handles the "Export PDF" action by delegating to
 * [IntonationReportPdf] and surfacing the resulting [Intent] for the
 * fragment to fire.
 */
class IntonationSummaryViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx get() = getApplication<Application>().applicationContext
    private val repo = IntonationSessionRepository.get(ctx)
    private val scoreRepo = ScoreRepository(ctx)

    private val _session = MutableStateFlow<IntonationSession?>(null)
    val session: StateFlow<IntonationSession?> = _session

    private val _timeline = MutableStateFlow<List<IntonationAligner.ExpectedNote>>(emptyList())
    val timeline: StateFlow<List<IntonationAligner.ExpectedNote>> = _timeline

    /** When non-null, the fragment should fire this `ACTION_VIEW` intent
     *  to open the freshly-exported PDF.  Cleared via [consumeShareIntent]. */
    private val _shareIntent = MutableStateFlow<Intent?>(null)
    val shareIntent: StateFlow<Intent?> = _shareIntent

    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting

    /** Score row id — kept for the "Practice again" button. */
    private val _scoreRowId = MutableStateFlow<Long?>(null)
    val scoreRowId: StateFlow<Long?> = _scoreRowId

    fun load(sessionId: String) {
        if (_session.value?.sessionId == sessionId) return
        viewModelScope.launch(Dispatchers.IO) {
            val s = repo.load(sessionId) ?: return@launch
            _session.value = s
            // Resolve back to the score so we can build the timeline +
            // surface the row id for "Practice again".
            val db = AppDatabase.getInstance(ctx)
            val scoreEntity = db.scoreDao().getScoreByScoreId(s.scoreId)
            if (scoreEntity != null) {
                _scoreRowId.value = scoreEntity.id
                val score = scoreRepo.loadScore(scoreEntity)
                if (score != null) {
                    _timeline.value = IntonationAligner.buildTimeline(
                        score, partIndex = 0, userBpmOverride = s.metronomeBpm
                    )
                }
            }
        }
    }

    /** Map sessionId → noteId → rating, derived from the loaded session. */
    val ratingsMap: Map<String, IntonationRating>
        get() = _session.value?.noteResults?.associate { it.noteId to it.rating }
            ?: emptyMap()

    fun exportPdf() {
        val s = _session.value ?: return
        if (_exporting.value) return
        _exporting.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val outDir = File(ctx.cacheDir, "intonation_reports").apply { mkdirs() }
                val outFile = File(
                    outDir,
                    "intonation_${s.scoreTitle.replace(Regex("[^A-Za-z0-9]+"), "_")}_${s.sessionId.take(8)}.pdf"
                )
                IntonationReportPdf.write(ctx, s, outFile)
                val uri = FileProvider.getUriForFile(
                    ctx, "${ctx.packageName}.fileprovider", outFile
                )
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                _shareIntent.value = intent
            } catch (t: Throwable) {
                // Swallow — the fragment shows a generic toast on null
                // share-intent timeout.  We deliberately don't reach for
                // a logging stack here; this is a leaf side-effect.
            } finally {
                withContext(Dispatchers.Main) { _exporting.value = false }
            }
        }
    }

    fun consumeShareIntent() { _shareIntent.value = null }
}
