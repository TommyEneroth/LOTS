package com.cellomusic.app.ui.intonation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
import com.cellomusic.app.audio.intonation.IntonationTrainer
import com.cellomusic.app.databinding.FragmentIntonationTrainerBinding
import kotlinx.coroutines.launch

/**
 * Active take screen for the Intonation Review coach.
 *
 * Receives a `scoreId` (Long, the Room rowId) via the navigation
 * argument bundle.  Loads the score, builds the trainer, and runs the
 * pitch loop while the user holds the bow.  On stop or end-of-piece
 * the ViewModel persists the session and the fragment navigates to the
 * summary screen.
 *
 * Mic permission flow mirrors VibratoFragment: register a launcher,
 * check on Start, fall through to start() if granted.
 */
class IntonationTrainerFragment : Fragment() {

    private var _binding: FragmentIntonationTrainerBinding? = null
    private val binding get() = _binding!!
    private val vm: IntonationTrainerViewModel by viewModels()

    private var userBpm: Int? = null

    /** Last (measureNumber, elementIndex) we asked the canvas to highlight,
     *  so we can skip redundant invalidations + scroll animations while the
     *  cursor sits inside the same note. */
    private var lastHighlight: Pair<Int, Int> = -1 to -1

    private val requestMic = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) vm.start() }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentIntonationTrainerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val scoreId = arguments?.getLong("scoreId", -1L) ?: -1L
        if (scoreId < 0) {
            binding.tvScoreTitle.text = "No score selected"
            binding.btnStartStop.isEnabled = false
            return
        }
        vm.load(scoreId, userBpm)

        binding.btnStartStop.setOnClickListener { onStartStopClicked() }
        binding.btnBpmMinus.setOnClickListener { adjustBpm(-2) }
        binding.btnBpmPlus.setOnClickListener  { adjustBpm(+2) }
        binding.scoreView.onNoteTap = { /* noop in trainer; summary uses this */ }

        observeState()
    }

    private fun adjustBpm(delta: Int) {
        // Adjusting tempo only takes effect if the trainer is idle —
        // otherwise the timeline the analyzer is binning into would
        // shift mid-take and produce garbage.  The buttons are also
        // visually disabled in this state via the state collector below,
        // but we re-check here as the source of truth.
        if (vm.state.value != IntonationTrainer.State.IDLE &&
            vm.state.value != IntonationTrainer.State.FINISHED) return
        val current = userBpm ?: vm.effectiveBpm()
        val next = (current + delta).coerceIn(30, 240)
        if (next == current) return
        userBpm = next
        val sid = arguments?.getLong("scoreId", -1L) ?: return
        // Rebuild the trainer against the new tempo.  applyBpm uses the
        // cached Score so this is a fast in-memory swap — no DB hit.
        vm.applyBpm(sid, next)
        // Refresh all UI that depends on the freshly-built timeline.
        // The READY collector won't re-fire because applyBpm intentionally
        // doesn't bounce loadState.
        binding.tvBpm.text = "${vm.effectiveBpm()} bpm"
        binding.tvTempoSource.text = "user override"
        binding.trace.setTimeline(vm.timeline())
        binding.scoreView.setTimeline(vm.timeline())
        binding.scoreCanvas.clearSelection()
        lastHighlight = -1 to -1
    }

    private fun onStartStopClicked() {
        val state = vm.state.value
        if (state == IntonationTrainer.State.PLAYING ||
            state == IntonationTrainer.State.COUNTING_IN) {
            vm.stop()
            return
        }
        // IDLE or FINISHED → start a new take (re-load to reset analyzer).
        if (state == IntonationTrainer.State.FINISHED) {
            val sid = arguments?.getLong("scoreId", -1L) ?: return
            vm.load(sid, userBpm)
        }
        if (ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED) {
            vm.start()
        } else {
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            vm.loadState.collect { ls ->
                when (ls) {
                    IntonationTrainerViewModel.LoadState.LOADING -> {
                        binding.tvScoreTitle.text = "Loading score…"
                    }
                    IntonationTrainerViewModel.LoadState.NOT_FOUND -> {
                        binding.tvScoreTitle.text = "Score not found"
                        binding.btnStartStop.isEnabled = false
                    }
                    IntonationTrainerViewModel.LoadState.READY -> {
                        binding.tvScoreTitle.text = vm.score.value?.title ?: "—"
                        binding.tvScoreSubtitle.text = vm.score.value?.composer ?: ""
                        binding.tvBpm.text = "${userBpm ?: vm.effectiveBpm()} bpm"
                        binding.tvTempoSource.text =
                            if (userBpm != null) "user override" else "from score"
                        binding.trace.setTimeline(vm.timeline())
                        binding.scoreView.setTimeline(vm.timeline())
                        // Hand the freshly-loaded score to the notation
                        // canvas so the student can read the part.
                        vm.score.value?.let { binding.scoreCanvas.setScore(it) }
                        lastHighlight = -1 to -1
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.elapsedSec.collect { sec ->
                val total = vm.totalDurationSec().coerceAtLeast(0.001f)
                binding.progressPlay.progress =
                    ((sec.coerceAtLeast(0f) / total) * 1000f).toInt().coerceIn(0, 1000)
                binding.tvClock.text = "%.1f / %.1f s".format(sec.coerceAtLeast(0f), total)
                binding.trace.setNow(sec, vm.trace.value)
                binding.scoreView.setNow(sec)
                // Keep the score ribbon scrolled near the playhead.
                val targetX = (sec * 60 * resources.displayMetrics.density).toInt()
                if (targetX > binding.scoreScroll.scrollX + binding.scoreScroll.width / 2) {
                    binding.scoreScroll.smoothScrollTo(
                        (targetX - binding.scoreScroll.width / 2).coerceAtLeast(0), 0
                    )
                }

                // Notation cursor: highlight + auto-scroll the canvas to the
                // currently sounding note.  Skip when the active element
                // hasn't changed — `scrollToNote` runs an animator so we'd
                // otherwise restart it on every collector tick.
                val expected = vm.expectedAt(sec)
                if (expected != null) {
                    val key = expected.measureNumber to expected.elementIndex
                    if (key != lastHighlight) {
                        binding.scoreCanvas.highlightNote(
                            expected.measureNumber, expected.elementIndex
                        )
                        binding.scoreCanvas.scrollToNote(
                            expected.measureNumber, expected.elementIndex
                        )
                        lastHighlight = key
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.trace.collect { binding.trace.setNow(vm.elapsedSec.value, it) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.ratings.collect { binding.scoreView.setRatings(it) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.hint.collect { binding.tvHint.text = it }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.state.collect { state ->
                binding.btnStartStop.text = when (state) {
                    IntonationTrainer.State.IDLE        -> "Start"
                    IntonationTrainer.State.COUNTING_IN -> "Counting in…"
                    IntonationTrainer.State.PLAYING     -> "Stop"
                    IntonationTrainer.State.FINISHED    -> "Restart"
                }
                // Tempo controls only make sense between takes — changing
                // BPM mid-play would invalidate the timeline the analyzer
                // is binning into.  Greying them out also makes the
                // affordance match the behaviour.
                val active = state == IntonationTrainer.State.PLAYING
                    || state == IntonationTrainer.State.COUNTING_IN
                binding.btnBpmMinus.isEnabled = !active
                binding.btnBpmPlus.isEnabled  = !active
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.savedSessionId.collect { id ->
                if (id != null) {
                    vm.consumeSavedSession()
                    val args = Bundle().apply { putString("sessionId", id) }
                    findNavController().navigate(
                        R.id.action_intonation_trainer_to_summary, args
                    )
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        vm.stop()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
