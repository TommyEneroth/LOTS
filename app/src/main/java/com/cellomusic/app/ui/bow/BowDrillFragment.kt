package com.cellomusic.app.ui.bow

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
import com.cellomusic.app.audio.bow.BowDirection
import com.cellomusic.app.audio.bow.BowDrill
import com.cellomusic.app.audio.bow.BowDynamic
import com.cellomusic.app.audio.bow.BowRating
import com.cellomusic.app.audio.bow.BowString
import com.cellomusic.app.databinding.FragmentBowDrillBinding
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Long-Tone Drill screen.
 *
 * Picker chips for {string, dynamic, stroke length, stroke count} feed
 * a [BowDrill] which the [BowDrillViewModel] paces and grades.  Live
 * UI:
 *   · Direction glyph (∨ down-bow / ∧ up-bow) flips per stroke.
 *   · Pacing label + progress bar drive the bow speed.
 *   · BowHistoryView shows the same scrolling strip as the free-play screen.
 *   · Stroke rail fills in left-to-right with rating chips as each
 *     stroke closes; tap a chip to peek at the per-stroke stats.
 *
 * On natural completion or manual stop the VM saves a [BowSession] and
 * the fragment navigates to the summary screen.
 */
class BowDrillFragment : Fragment() {

    private var _binding: FragmentBowDrillBinding? = null
    private val binding get() = _binding!!
    private val vm: BowDrillViewModel by viewModels()

    private val requestMic = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) vm.start() }

    // Picker selections (resolved into BowDrill on Start).
    private var pickedString = BowString.G
    private var pickedDynamic = BowDynamic.MEZZO_FORTE
    private var pickedStrokeSec = 6f
    private var pickedStrokeCount = 8

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBowDrillBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        buildPicker()

        binding.btnStartStop.setOnClickListener { onStartStopClicked() }

        observeVm()
    }

    private fun buildPicker() {
        // Strings — show all four open strings.
        for (s in BowString.values()) {
            val chip = makeChip("${s.label} string", checked = s == pickedString)
            chip.setOnClickListener {
                pickedString = s
                refreshChipStates(binding.chipsString, s.ordinal)
            }
            binding.chipsString.addView(chip)
        }
        // Dynamics.
        for (d in BowDynamic.values()) {
            val chip = makeChip("${d.mark}  ${d.label}", checked = d == pickedDynamic)
            chip.setOnClickListener {
                pickedDynamic = d
                refreshChipStates(binding.chipsDynamic, d.ordinal)
            }
            binding.chipsDynamic.addView(chip)
        }
        // Stroke lengths in seconds.
        val lengths = listOf(4f, 6f, 8f, 12f)
        for ((i, sec) in lengths.withIndex()) {
            val chip = makeChip("${sec.toInt()}s", checked = sec == pickedStrokeSec)
            chip.setOnClickListener {
                pickedStrokeSec = sec
                refreshChipStates(binding.chipsLength, i)
            }
            binding.chipsLength.addView(chip)
        }
        // Stroke counts.
        val counts = listOf(4, 8, 12, 16)
        for ((i, c) in counts.withIndex()) {
            val chip = makeChip("$c", checked = c == pickedStrokeCount)
            chip.setOnClickListener {
                pickedStrokeCount = c
                refreshChipStates(binding.chipsCount, i)
            }
            binding.chipsCount.addView(chip)
        }
    }

    private fun makeChip(text: String, checked: Boolean): Chip {
        val chip = Chip(requireContext())
        chip.text = text
        chip.isCheckable = true
        chip.isChecked = checked
        chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.aged_ivory))
        return chip
    }

    /** ChipGroup's singleSelection handles toggling visually, but binding
     *  changes via click listeners means we need to keep the underlying
     *  isChecked state in sync ourselves. */
    private fun refreshChipStates(group: com.google.android.material.chip.ChipGroup, selectedIdx: Int) {
        for (i in 0 until group.childCount) {
            (group.getChildAt(i) as? Chip)?.isChecked = i == selectedIdx
        }
    }

    private fun onStartStopClicked() {
        val state = vm.state.value
        if (state == BowDrillViewModel.State.PLAYING ||
            state == BowDrillViewModel.State.COUNT_IN) {
            vm.stop()
            return
        }
        // IDLE or FINISHED → begin a fresh take.
        vm.setDrill(
            BowDrill(
                string       = pickedString,
                dynamic      = pickedDynamic,
                strokeSec    = pickedStrokeSec,
                strokeTarget = pickedStrokeCount
            )
        )
        if (ContextCompat.checkSelfPermission(
                requireContext(), Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED) {
            vm.start()
        } else {
            requestMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun observeVm() {
        viewLifecycleOwner.lifecycleScope.launch {
            vm.state.collect { state ->
                binding.btnStartStop.text = when (state) {
                    BowDrillViewModel.State.IDLE      -> "▶  Start"
                    BowDrillViewModel.State.COUNT_IN  -> "Counting in…"
                    BowDrillViewModel.State.PLAYING   -> "■  Stop"
                    BowDrillViewModel.State.FINISHED  -> "↻  Restart"
                }
                val pickerEnabled = state == BowDrillViewModel.State.IDLE ||
                                    state == BowDrillViewModel.State.FINISHED
                setPickerEnabled(pickerEnabled)
                if (state == BowDrillViewModel.State.IDLE) {
                    binding.tvDirection.text = ""
                    binding.tvPacingLabel.text = "Pick a drill and tap Start"
                    binding.progressStroke.progress = 0
                    binding.bowHistory.reset()
                    binding.strokesRail.removeAllViews()
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            vm.elapsedSec.collect { sec ->
                val drill = vm.currentDrill()
                val total = drill.totalDurationSec.coerceAtLeast(0.001f)
                val effective = sec.coerceAtLeast(0f)
                binding.tvClock.text = "%.1f / %.1f s".format(effective, total)
                binding.progressStroke.progress =
                    ((effective / total) * 1000f).toInt().coerceIn(0, 1000)

                if (sec < 0f) {
                    // Count-in — show beats remaining.
                    val beatsLeft = kotlin.math.ceil(-sec / (drill.strokeSec / 4f)).toInt()
                    binding.tvDirection.text = beatsLeft.coerceAtLeast(1).toString()
                    binding.tvPacingLabel.text = "Get the bow on the string"
                }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            vm.direction.collect { dir ->
                if (vm.state.value != BowDrillViewModel.State.PLAYING) return@collect
                binding.tvDirection.text = if (dir == BowDirection.DOWN) "∨" else "∧"
                val drill = vm.currentDrill()
                val idx = vm.strokeIndex.value + 1
                val target = drill.strokeTarget
                binding.tvPacingLabel.text =
                    if (dir == BowDirection.DOWN) "Stroke $idx / $target — DOWN-BOW"
                    else                          "Stroke $idx / $target — UP-BOW"
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            vm.history.collect { samples ->
                val last = samples.lastOrNull() ?: return@collect
                binding.bowHistory.push(last.tSec, last.amp, last.even, last.onset)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            vm.strokes.collect { strokes ->
                rebuildStrokeRail(strokes)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            vm.savedSessionId.collect { id ->
                if (id != null) {
                    vm.consumeSavedSession()
                    val args = Bundle().apply { putString("sessionId", id) }
                    findNavController().navigate(
                        R.id.action_bow_drill_to_summary, args
                    )
                }
            }
        }
    }

    private fun setPickerEnabled(enabled: Boolean) {
        binding.chipsString.isEnabled = enabled
        binding.chipsDynamic.isEnabled = enabled
        binding.chipsLength.isEnabled = enabled
        binding.chipsCount.isEnabled = enabled
        for (group in listOf(binding.chipsString, binding.chipsDynamic,
                             binding.chipsLength, binding.chipsCount)) {
            for (i in 0 until group.childCount) group.getChildAt(i).isEnabled = enabled
        }
    }

    private fun rebuildStrokeRail(strokes: List<com.cellomusic.app.audio.bow.BowStrokeResult>) {
        val rail = binding.strokesRail
        rail.removeAllViews()
        if (strokes.isEmpty()) return
        val ctx = requireContext()
        val pad = (ctx.resources.displayMetrics.density * 4).toInt()
        for (s in strokes) {
            val tv = android.widget.TextView(ctx).apply {
                text = "${s.index + 1}"
                setTextColor(ContextCompat.getColor(ctx, R.color.oak_deep))
                textSize = 12f
                typeface = android.graphics.Typeface.SERIF
                setBackgroundColor(colorFor(s.rating))
                setPadding(pad * 3, pad, pad * 3, pad)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.marginEnd = pad
                layoutParams = lp
            }
            rail.addView(tv)
        }
    }

    /** Per-rating fill colour for the stroke chips.  Reuses Intonation's
     *  colour scheme so the two coaches' summaries look related. */
    private fun colorFor(rating: BowRating): Int = when (rating) {
        BowRating.EXCELLENT  -> Color.parseColor("#4CAF50")  // tuner_green_bright
        BowRating.GOOD       -> Color.parseColor("#C9A84C")  // antique_gold
        BowRating.FAIR       -> Color.parseColor("#F57F17")  // tuner_yellow
        BowRating.NEEDS_WORK -> Color.parseColor("#C62828")  // tuner_red
        BowRating.POOR       -> Color.parseColor("#7A1B1B")
    }

    override fun onPause() {
        super.onPause()
        // Stop only if actively running — pausing the screen between
        // takes shouldn't drop a finished session before the user
        // navigates to the summary.
        val s = vm.state.value
        if (s == BowDrillViewModel.State.PLAYING ||
            s == BowDrillViewModel.State.COUNT_IN) {
            vm.stop()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
