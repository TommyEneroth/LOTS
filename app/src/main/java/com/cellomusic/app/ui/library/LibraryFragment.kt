package com.cellomusic.app.ui.library

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.cellomusic.app.R
import com.cellomusic.app.data.db.entity.FolderEntity
import com.cellomusic.app.data.db.entity.ScoreEntity
import com.cellomusic.app.databinding.FragmentLibraryBinding
import com.cellomusic.app.ui.library.adapter.LibraryAdapter
import com.cellomusic.app.ui.library.adapter.LibraryItem
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Library list with two-level folder organisation.
 *
 * Layout: a fixed breadcrumb bar at the top + a single RecyclerView
 * below that mixes folder rows and score rows.  Folders sort to the
 * top of the list; tapping one navigates the VM into that folder and
 * the breadcrumb + list refresh.
 *
 * The breadcrumb's "✦  New folder" link creates a child of the current
 * folder.  At depth 2 (already inside a sub-folder) the link is hidden
 * because creating a third level would break the two-level invariant
 * the [FolderRepository] enforces.
 */
class LibraryFragment : Fragment() {

    private var _binding: FragmentLibraryBinding? = null
    private val binding get() = _binding!!
    private val viewModel: LibraryViewModel by viewModels()
    private lateinit var adapter: LibraryAdapter

    /** Cached child counts for folder rows — refreshed each time the
     *  folders list emits.  Kept as a Map so the adapter's binder can
     *  look up "items in this folder" without launching its own
     *  coroutine per row. */
    private val folderChildCounts = mutableMapOf<Long, Int>()

    private val pickMusicXml = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? -> uri?.let { viewModel.importMusicXml(it) } }

    private val pickPdf = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        val serverUrl = requireContext()
            .getSharedPreferences("cellomusic_prefs", Context.MODE_PRIVATE)
            .getString("omr_server_url", "") ?: ""
        if (serverUrl.isNotEmpty()) viewModel.importPdfViaServer(uri, serverUrl)
        else                        viewModel.importPdf(uri)
    }

    private val pickJpeg = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        val serverUrl = requireContext()
            .getSharedPreferences("cellomusic_prefs", Context.MODE_PRIVATE)
            .getString("omr_server_url", "") ?: ""
        if (serverUrl.isNotEmpty()) viewModel.importJpegViaServer(uri, serverUrl)
        else                        viewModel.importJpeg(uri)
    }

    private val pickMidi = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? -> uri?.let { viewModel.importMidi(it) } }

    private val pickMp3 = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? -> uri?.let { viewModel.importMp3(it) } }

    /** Back-press: pop a level out of the current folder before the
     *  default behaviour (popBackStack) takes over. */
    private lateinit var backCallback: OnBackPressedCallback

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentLibraryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        setupBreadcrumb()
        setupFab()
        setupMenu()

        // Hardware back: navigate up one folder level if possible.
        // Must be initialised BEFORE observeViewModel — that call kicks
        // off the breadcrumb collector, which fires immediately with the
        // initial StateFlow value and calls renderBreadcrumb() on the
        // first emission.  renderBreadcrumb touches backCallback.isEnabled,
        // so the callback has to exist by then.
        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                if (!viewModel.navigateUp()) {
                    isEnabled = false
                    requireActivity().onBackPressedDispatcher.onBackPressed()
                }
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        observeViewModel()
    }

    private fun setupRecyclerView() {
        adapter = LibraryAdapter(
            onScoreClick      = { entity -> openScore(entity) },
            onScoreLongClick  = { entity -> showScoreOptions(entity) },
            onFolderClick     = { folder -> viewModel.navigateToFolder(folder.id) },
            onFolderLongClick = { folder -> showFolderOptions(folder) },
            childCountFor     = { folderId -> folderChildCounts[folderId] ?: 0 }
        )
        binding.recyclerScores.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@LibraryFragment.adapter
        }
    }

    private fun setupBreadcrumb() {
        binding.tvCrumbBack.setOnClickListener { viewModel.navigateToFolder(null) }
        binding.tvCrumbParent.setOnClickListener {
            val parent = viewModel.breadcrumb.value.dropLast(1).lastOrNull()
            viewModel.navigateToFolder(parent?.id)
        }
        binding.btnNewFolder.setOnClickListener { showCreateFolderDialog() }
    }

    private fun setupMenu() {
        val menuHost: MenuHost = requireActivity()
        menuHost.addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: android.view.Menu, inflater: android.view.MenuInflater) {
                inflater.inflate(R.menu.library_menu, menu)
                val searchItem = menu.findItem(R.id.action_search)
                val searchView = searchItem?.actionView as? androidx.appcompat.widget.SearchView
                searchView?.setOnQueryTextListener(object : androidx.appcompat.widget.SearchView.OnQueryTextListener {
                    override fun onQueryTextSubmit(query: String?) = true
                    override fun onQueryTextChange(newText: String?): Boolean {
                        viewModel.search(newText ?: "")
                        return true
                    }
                })
            }

            override fun onMenuItemSelected(item: android.view.MenuItem): Boolean {
                return when (item.itemId) {
                    R.id.action_settings -> {
                        findNavController().navigate(R.id.action_library_to_settings)
                        true
                    }
                    else -> false
                }
            }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)
    }

    private fun setupFab() {
        binding.fabImport.setOnClickListener { showImportDialog() }
        binding.fabRecord.setOnClickListener {
            when (viewModel.recordingState.value) {
                LibraryViewModel.RecordingState.IDLE -> viewModel.startRecording()
                LibraryViewModel.RecordingState.RECORDING -> viewModel.stopRecordingAndTranscribe()
            }
        }
    }

    private fun showImportDialog() {
        val options = arrayOf(
            "Import MusicXML",
            "Import PDF",
            "Import JPEG/Photo",
            "Import MIDI",
            "Import MP3 (audio transcription)",
            "Take Photo"
        )
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Import Score")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> pickMusicXml.launch("application/xml")
                    1 -> pickPdf.launch("application/pdf")
                    2 -> pickJpeg.launch("image/jpeg")
                    3 -> pickMidi.launch("*/*")
                    4 -> pickMp3.launch("audio/*")
                    5 -> openCamera()
                }
            }
            .show()
    }

    private fun openCamera() {
        findNavController().navigate(R.id.action_library_to_import)
    }

    private fun observeViewModel() {
        // Combine folders + scores into a single LibraryItem list and
        // refresh the back-button enabled state every time depth changes.
        //
        // Rendering the list comes FIRST so even a transient DB error in
        // the per-folder count fetch never takes the screen down — the
        // counts just show as "0 items" until the next emission.
        viewLifecycleOwner.lifecycleScope.launch {
            combine(viewModel.foldersInCurrent, viewModel.scores) { folders, scores ->
                folders to scores
            }.collect { (folders, scores) ->
                val items = mutableListOf<LibraryItem>().apply {
                    folders.mapTo(this) { LibraryItem.FolderRow(it) }
                    scores.mapTo(this)  { LibraryItem.ScoreRow(it) }
                }
                adapter.submitList(items)

                val empty = items.isEmpty()
                binding.tvEmpty.visibility = if (empty) View.VISIBLE else View.GONE
                binding.recyclerScores.visibility = if (empty) View.GONE else View.VISIBLE

                // Refresh child-count cache asynchronously — folder rows
                // re-render once notifyItemRangeChanged kicks in.  We
                // never let a count failure take the list down, so the
                // whole section is wrapped in a try.
                try {
                    val all = viewModel.allFolders()
                    val newCounts = mutableMapOf<Long, Int>()
                    for (f in folders) {
                        val subCount = all.count { it.parentId == f.id }
                        val scoreCount = countScoresIn(f.id)
                        newCounts[f.id] = subCount + scoreCount
                    }
                    folderChildCounts.clear()
                    folderChildCounts.putAll(newCounts)
                    if (folders.isNotEmpty()) {
                        adapter.notifyItemRangeChanged(0, folders.size)
                    }
                } catch (e: Exception) {
                    android.util.Log.w("LibraryFragment",
                        "Folder count refresh failed", e)
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            combine(viewModel.breadcrumb, viewModel.currentDepth) { b, d -> b to d }
                .collect { (crumbs, depth) -> renderBreadcrumb(crumbs, depth) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.omrProgress.collect { progress ->
                if (progress != null) {
                    binding.omrProgressOverlay.visibility = View.VISIBLE
                    binding.tvOmrTitle.text = "Transcribing Audio…"
                    binding.tvOmrStep.text = progress
                } else if (viewModel.recordingState.value == LibraryViewModel.RecordingState.IDLE) {
                    binding.omrProgressOverlay.visibility = View.GONE
                    binding.tvOmrTitle.text = "Recognising Score…"
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.importStatus.collect { status ->
                status?.let {
                    android.widget.Toast.makeText(requireContext(), it,
                        android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.recordingState.collect { state ->
                when (state) {
                    LibraryViewModel.RecordingState.RECORDING -> {
                        binding.fabRecord.backgroundTintList =
                            android.content.res.ColorStateList.valueOf(
                                android.graphics.Color.parseColor("#FF5555"))
                        binding.fabRecord.setImageResource(android.R.drawable.ic_media_pause)
                        binding.tvOmrTitle.text = "Recording… tap ⏹ to stop"
                        binding.omrProgressOverlay.visibility = View.VISIBLE
                        binding.tvOmrStep.text = ""
                    }
                    LibraryViewModel.RecordingState.IDLE -> {
                        binding.fabRecord.backgroundTintList =
                            android.content.res.ColorStateList.valueOf(
                                android.graphics.Color.parseColor("#CC3333"))
                        binding.fabRecord.setImageResource(android.R.drawable.presence_audio_online)
                    }
                }
            }
        }
    }

    /** Count scores in a folder for the row badge.  Uses the one-shot
     *  COUNT query on ScoreDao so we don't subscribe to a Flow per
     *  visible folder per emission. */
    private suspend fun countScoresIn(folderId: Long): Int =
        com.cellomusic.app.data.db.AppDatabase
            .getInstance(requireContext().applicationContext)
            .scoreDao()
            .countScoresIn(folderId)

    private fun renderBreadcrumb(crumbs: List<FolderEntity>, depth: Int) {
        // "Home" is always shown.  Disable the click target if we're
        // already at root (no-op tap is rude).
        binding.tvCrumbBack.text = if (crumbs.isEmpty()) "Home" else "◂  Home"
        binding.tvCrumbBack.isEnabled = crumbs.isNotEmpty()

        when (depth) {
            0 -> {
                // Root level — only Home + New folder.
                binding.tvCrumbSep1.visibility = View.GONE
                binding.tvCrumbParent.visibility = View.GONE
                binding.tvCrumbSep2.visibility = View.GONE
                binding.tvCrumbCurrent.text = ""
                binding.tvCrumbCurrent.visibility = View.GONE
                binding.btnNewFolder.visibility = View.VISIBLE
            }
            1 -> {
                // Inside a root folder — Home › <current> + New folder.
                binding.tvCrumbSep1.visibility = View.VISIBLE
                binding.tvCrumbParent.visibility = View.GONE
                binding.tvCrumbSep2.visibility = View.GONE
                binding.tvCrumbCurrent.text = crumbs.last().name
                binding.tvCrumbCurrent.visibility = View.VISIBLE
                // Sub-folders allowed here — surface "New folder".
                binding.btnNewFolder.visibility = View.VISIBLE
            }
            else -> {
                // Inside a sub-folder — Home › <parent> › <current>.
                // Two-level depth limit means no more "New folder" here.
                binding.tvCrumbSep1.visibility = View.VISIBLE
                binding.tvCrumbParent.text = crumbs.dropLast(1).last().name
                binding.tvCrumbParent.visibility = View.VISIBLE
                binding.tvCrumbSep2.visibility = View.VISIBLE
                binding.tvCrumbCurrent.text = crumbs.last().name
                binding.tvCrumbCurrent.visibility = View.VISIBLE
                binding.btnNewFolder.visibility = View.GONE
            }
        }
        backCallback.isEnabled = depth > 0
    }

    private fun openScore(entity: ScoreEntity) {
        findNavController().navigate(
            R.id.action_library_to_viewer,
            bundleOf("scoreId" to entity.id)
        )
    }

    // ── Score long-press menu ──────────────────────────────────────────
    private fun showScoreOptions(entity: ScoreEntity) {
        val options = arrayOf(
            "✏️ Rename",
            if (entity.isFavorite) "★ Remove from Favorites" else "☆ Add to Favorites",
            "📁 Move to folder…",
            "🗑 Delete Score"
        )
        android.app.AlertDialog.Builder(requireContext())
            .setTitle(entity.title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showRenameDialog(entity)
                    1 -> viewModel.toggleFavorite(entity)
                    2 -> showMoveScoreDialog(entity)
                    3 -> confirmDelete(entity)
                }
            }
            .show()
    }

    private fun showMoveScoreDialog(entity: ScoreEntity) {
        viewLifecycleOwner.lifecycleScope.launch {
            val all = viewModel.allFolders()
            // Build a flat picker — "Root" first, then each folder
            // labelled with its path so the user can tell sub-folders
            // apart from their parents at a glance.
            val labels = mutableListOf("(Root — no folder)")
            val ids: MutableList<Long?> = mutableListOf(null)
            for (f in all) {
                val parent = f.parentId?.let { pid -> all.firstOrNull { it.id == pid } }
                val label = if (parent == null) f.name else "${parent.name}  ›  ${f.name}"
                labels += label
                ids += f.id
            }
            // Mark the current folder so the user sees where the score
            // already sits.  Doesn't disable — a "move to same place"
            // is just a no-op.
            val currentIndex = ids.indexOf(entity.folderId).coerceAtLeast(0)
            android.app.AlertDialog.Builder(requireContext())
                .setTitle("Move ${entity.title}")
                .setSingleChoiceItems(labels.toTypedArray(), currentIndex) { dlg, which ->
                    viewModel.moveScore(entity.id, ids[which])
                    dlg.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun showRenameDialog(entity: ScoreEntity) {
        val dp = resources.displayMetrics.density
        val padding = (20 * dp).toInt()
        val paddingSmall = (8 * dp).toInt()

        val etTitle = android.widget.EditText(requireContext()).apply {
            setText(entity.title)
            selectAll()
            hint = "Score title"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        val etComposer = android.widget.EditText(requireContext()).apply {
            setText(entity.composer ?: "")
            hint = "Composer (optional)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }

        val container = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(padding, paddingSmall, padding, paddingSmall)
            addView(android.widget.TextView(context).apply {
                text = "Title"
                textSize = 12f
                setTextColor(android.graphics.Color.GRAY)
            })
            addView(etTitle)
            addView(android.widget.TextView(context).apply {
                text = "Composer"
                textSize = 12f
                setTextColor(android.graphics.Color.GRAY)
                setPadding(0, paddingSmall, 0, 0)
            })
            addView(etComposer)
        }

        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Edit Score Info")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val newTitle = etTitle.text.toString().trim()
                val newComposer = etComposer.text.toString().trim()
                if (newTitle.isNotEmpty()) {
                    viewModel.renameScore(entity, newTitle, newComposer.ifEmpty { null })
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
            .also {
                etTitle.postDelayed({
                    etTitle.requestFocus()
                    etTitle.setSelection(etTitle.text.length)
                    val imm = requireContext().getSystemService(
                        android.content.Context.INPUT_METHOD_SERVICE
                    ) as android.view.inputmethod.InputMethodManager
                    imm.showSoftInput(etTitle, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                }, 100)
            }
    }

    private fun confirmDelete(entity: ScoreEntity) {
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Delete Score")
            .setMessage("Delete '${entity.title}'? This cannot be undone.")
            .setPositiveButton("Delete") { _, _ -> viewModel.deleteScore(entity) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ── Folder dialogs ─────────────────────────────────────────────────

    private fun showCreateFolderDialog() {
        val input = android.widget.EditText(requireContext()).apply {
            hint = "Folder name"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val container = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
            addView(input)
        }
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("New folder")
            .setView(container)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) viewModel.createFolderInCurrent(name)
            }
            .setNegativeButton("Cancel", null)
            .show()
            .also {
                input.postDelayed({
                    input.requestFocus()
                    val imm = requireContext().getSystemService(
                        android.content.Context.INPUT_METHOD_SERVICE
                    ) as android.view.inputmethod.InputMethodManager
                    imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                }, 100)
            }
    }

    private fun showFolderOptions(folder: FolderEntity) {
        val options = arrayOf("✏️ Rename", "🗑 Delete folder")
        android.app.AlertDialog.Builder(requireContext())
            .setTitle(folder.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showRenameFolderDialog(folder)
                    1 -> confirmDeleteFolder(folder)
                }
            }
            .show()
    }

    private fun showRenameFolderDialog(folder: FolderEntity) {
        val input = android.widget.EditText(requireContext()).apply {
            setText(folder.name)
            selectAll()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val container = android.widget.LinearLayout(requireContext()).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
            addView(input)
        }
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Rename folder")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) viewModel.renameFolder(folder.id, name)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteFolder(folder: FolderEntity) {
        // Be explicit: the folder vanishes but no scores are lost — they
        // hop up to the parent (or root if this was a root folder).
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("Delete folder?")
            .setMessage("\"${folder.name}\" will be removed. Any scores inside it stay in the library, just at the parent level.")
            .setPositiveButton("Delete") { _, _ -> viewModel.deleteFolder(folder.id) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        viewModel.cancelRecording()
        _binding = null
    }
}
