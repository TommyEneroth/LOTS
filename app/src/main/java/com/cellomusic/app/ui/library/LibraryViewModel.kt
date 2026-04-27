package com.cellomusic.app.ui.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cellomusic.app.audio.RecordingManager
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.db.entity.FolderEntity
import com.cellomusic.app.data.db.entity.ScoreEntity
import com.cellomusic.app.data.repository.FolderRepository
import com.cellomusic.app.data.repository.ScoreRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class LibraryViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = ScoreRepository(app)
    private val db = AppDatabase.getInstance(app)
    private val folderRepo = FolderRepository(db.folderDao(), db.scoreDao())

    private val _searchQuery = MutableStateFlow("")
    private val _importStatus = MutableStateFlow<String?>(null)
    val importStatus: StateFlow<String?> = _importStatus

    /** Non-null while an OMR job is running; contains the latest progress message. */
    private val _omrProgress = MutableStateFlow<String?>(null)
    val omrProgress: StateFlow<String?> = _omrProgress

    // ── Folder navigation ────────────────────────────────────────────
    //
    // currentFolderId: null = root level.  The library list shows the
    // folders directly under this id, plus the scores in this folder.
    // Search overrides folder navigation — when the user types a query
    // we surface matches across the whole library (folders are still
    // listed but not relevant to "find any score by title").
    private val _currentFolderId = MutableStateFlow<Long?>(null)
    val currentFolderId: StateFlow<Long?> = _currentFolderId

    /** Breadcrumb path from root → current folder.  Empty list = at root. */
    private val _breadcrumb = MutableStateFlow<List<FolderEntity>>(emptyList())
    val breadcrumb: StateFlow<List<FolderEntity>> = _breadcrumb

    /** Folders directly under the current folder. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val foldersInCurrent: StateFlow<List<FolderEntity>> = _currentFolderId
        .flatMapLatest { folderRepo.foldersIn(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Depth of the current folder (0 = root, 1 = nested).  Drives the
     *  "Create folder here" affordance — sub-folders can't host more
     *  folders. */
    private val _currentDepth = MutableStateFlow(0)
    val currentDepth: StateFlow<Int> = _currentDepth

    @OptIn(ExperimentalCoroutinesApi::class)
    val scores: StateFlow<List<ScoreEntity>> = combine(
        _searchQuery.debounce(300L),
        _currentFolderId
    ) { query, folderId -> query to folderId }
        .flatMapLatest { (query, folderId) ->
            when {
                query.isNotBlank()  -> repository.searchScores(query)   // search spans the whole library
                else                -> db.scoreDao().getScoresInFolder(folderId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun search(query: String) {
        _searchQuery.value = query
    }

    fun navigateToFolder(folderId: Long?) {
        _currentFolderId.value = folderId
        viewModelScope.launch { refreshBreadcrumb(folderId) }
    }

    /** Pop one level off the breadcrumb — used by the back arrow / system back. */
    fun navigateUp(): Boolean {
        val crumbs = _breadcrumb.value
        if (crumbs.isEmpty()) return false   // already at root
        val parent = crumbs.dropLast(1).lastOrNull()?.id
        navigateToFolder(parent)
        return true
    }

    private suspend fun refreshBreadcrumb(folderId: Long?) {
        if (folderId == null) {
            _breadcrumb.value = emptyList()
            _currentDepth.value = 0
            return
        }
        val cur = folderRepo.byId(folderId)
        if (cur == null) {
            // Folder vanished — fall back to root cleanly.
            _breadcrumb.value = emptyList()
            _currentDepth.value = 0
            _currentFolderId.value = null
            return
        }
        val parent = cur.parentId?.let { folderRepo.byId(it) }
        _breadcrumb.value = listOfNotNull(parent, cur)
        _currentDepth.value = if (cur.parentId == null) 1 else 2
    }

    fun createFolderInCurrent(name: String) = viewModelScope.launch {
        val parentId = _currentFolderId.value
        // Block creation in a sub-folder (depth 1 already; would be depth 2).
        if (_currentDepth.value >= 2) return@launch
        folderRepo.insert(name, parentId)
    }

    fun renameFolder(id: Long, newName: String) = viewModelScope.launch {
        folderRepo.rename(id, newName)
        // Refresh breadcrumb in case the renamed folder is on the path.
        refreshBreadcrumb(_currentFolderId.value)
    }

    fun deleteFolder(id: Long) = viewModelScope.launch {
        folderRepo.delete(id)
        // If we were standing inside the deleted folder, hop up to its
        // (now-also-deleted-or-root) parent so the list doesn't 404.
        if (_currentFolderId.value == id) {
            val target = _breadcrumb.value.dropLast(1).lastOrNull()?.id
            navigateToFolder(target)
        } else {
            refreshBreadcrumb(_currentFolderId.value)
        }
    }

    fun moveScore(scoreId: Long, folderId: Long?) = viewModelScope.launch {
        folderRepo.moveScoreTo(scoreId, folderId)
    }

    /** All folders (any depth) — for the move-to-folder picker. */
    suspend fun allFolders(): List<FolderEntity> = folderRepo.all()

    /** Folder a freshly-imported score should land in.  Snapshot the
     *  [currentFolderId] at the moment the import is kicked off so that
     *  navigating away mid-import still puts the result where the user
     *  was looking when they tapped Import. */
    private fun targetFolderId(): Long? = _currentFolderId.value

    fun importMusicXml(uri: Uri) = viewModelScope.launch {
        _importStatus.value = null
        val result = repository.importMusicXml(uri, targetFolderId())
        _importStatus.value = result.fold(
            onSuccess = { "Score imported successfully" },
            onFailure = { "Import failed: ${it.message}" }
        )
    }

    fun importPdf(uri: Uri) = viewModelScope.launch {
        _omrProgress.value = "Starting PDF import…"
        val result = repository.importPdf(uri, { msg -> _omrProgress.value = msg }, targetFolderId())
        _omrProgress.value = null
        _importStatus.value = result.fold(
            onSuccess = { "PDF imported successfully" },
            onFailure = { "PDF import failed: ${it.message}" }
        )
    }

    fun importPdfViaServer(uri: Uri, serverUrl: String) = viewModelScope.launch {
        _omrProgress.value = "Sending to OMR server…"
        val result = repository.importPdfViaServer(uri, serverUrl, { msg ->
            _omrProgress.value = msg
            android.util.Log.d("OMR", "Progress: $msg")
        }, targetFolderId())
        _omrProgress.value = null
        _importStatus.value = result.fold(
            onSuccess = { "PDF imported via server" },
            onFailure = { e ->
                android.util.Log.e("OMR", "importPdfViaServer failed", e)
                "PDF import failed: ${e.message}"
            }
        )
    }

    fun importJpeg(uri: Uri) = viewModelScope.launch {
        _omrProgress.value = "Starting image import…"
        val result = repository.importJpeg(uri, { msg -> _omrProgress.value = msg }, targetFolderId())
        _omrProgress.value = null
        _importStatus.value = result.fold(
            onSuccess = { "Image imported successfully" },
            onFailure = { "Image import failed: ${it.message}" }
        )
    }

    fun importJpegViaServer(uri: Uri, serverUrl: String) = viewModelScope.launch {
        _omrProgress.value = "Sending to OMR server…"
        val result = repository.importJpegViaServer(uri, serverUrl, { msg ->
            _omrProgress.value = msg
            android.util.Log.d("OMR", "Progress: $msg")
        }, targetFolderId())
        _omrProgress.value = null
        _importStatus.value = result.fold(
            onSuccess = { "Image imported via server" },
            onFailure = { e ->
                android.util.Log.e("OMR", "importJpegViaServer failed", e)
                "Image import failed: ${e.message}"
            }
        )
    }

    fun importMp3(uri: Uri) = viewModelScope.launch {
        _omrProgress.value = "Analysing audio…"
        val result = repository.importMp3(uri, { msg -> _omrProgress.value = msg }, targetFolderId())
        _omrProgress.value = null
        _importStatus.value = result.fold(
            onSuccess = { "MP3 transcribed successfully" },
            onFailure = { "MP3 import failed: ${it.message}" }
        )
    }

    fun importMidi(uri: Uri) = viewModelScope.launch {
        _importStatus.value = "Processing MIDI..."
        val result = repository.importMidi(uri, targetFolderId())
        _importStatus.value = result.fold(
            onSuccess = { "MIDI imported successfully" },
            onFailure = { "MIDI import failed: ${it.message}" }
        )
    }

    // ── Microphone recording → transcription ──────────────────────────────────
    private var recordingManager: RecordingManager? = null

    enum class RecordingState { IDLE, RECORDING }

    private val _recordingState = MutableStateFlow(RecordingState.IDLE)
    val recordingState: StateFlow<RecordingState> = _recordingState

    fun startRecording() {
        if (_recordingState.value == RecordingState.RECORDING) return
        val mgr = RecordingManager(getApplication())
        recordingManager = mgr
        mgr.start("Recording")
        _recordingState.value = RecordingState.RECORDING
    }

    /** Stop recording and immediately transcribe the audio into a new score. */
    fun stopRecordingAndTranscribe() = viewModelScope.launch {
        val mgr = recordingManager ?: return@launch
        recordingManager = null
        _recordingState.value = RecordingState.IDLE
        val uri = mgr.stop() ?: run {
            _importStatus.value = "Recording failed — no audio saved"
            return@launch
        }
        _omrProgress.value = "Transcribing recording…"
        val result = repository.importMp3(uri, { msg -> _omrProgress.value = msg }, targetFolderId())
        _omrProgress.value = null
        _importStatus.value = result.fold(
            onSuccess = { "Recording transcribed successfully" },
            onFailure = { "Transcription failed: ${it.message}" }
        )
    }

    fun cancelRecording() {
        recordingManager?.cancel()
        recordingManager = null
        _recordingState.value = RecordingState.IDLE
    }

    override fun onCleared() {
        super.onCleared()
        recordingManager?.cancel()
    }

    fun deleteScore(entity: ScoreEntity) = viewModelScope.launch {
        repository.deleteScore(entity)
    }

    fun toggleFavorite(entity: ScoreEntity) = viewModelScope.launch {
        repository.setFavorite(entity.id, !entity.isFavorite)
    }

    fun renameScore(entity: ScoreEntity, newTitle: String, newComposer: String?) = viewModelScope.launch {
        repository.renameScore(entity.id, newTitle, newComposer)
    }
}
