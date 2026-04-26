package com.cellomusic.app.ui.vibrato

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
import com.cellomusic.app.audio.vibrato.VibratoCurriculum
import com.cellomusic.app.databinding.FragmentVibratoBinding
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

/**
 * Beginner vibrato trainer.  Flow:
 *   1. Pick a curriculum step (chips at the bottom).
 *   2. (Optional) tap Drone to play the target open-string reference.
 *   3. Tap Start.  Play a long tone and rock your finger.
 *   4. The graph overlays your pitch against the target sine.  Metrics
 *      (rate, width, steadiness) and a plain-language hint update live.
 *   5. When the student holds the target for the step's required seconds,
 *      the progress bar fills and the step marks as passed.
 *
 * Permission handling mirrors TunerFragment / DroneFragment for
 * consistency.
 */
class VibratoFragment : Fragment() {

    private var _binding: FragmentVibratoBinding? = null
    private val binding get() = _binding!!
    private val vm: VibratoViewModel by viewModels()

    private val requestMic = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) vm.start() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVibratoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        buildStepChips()

        binding.btnStartStop.setOnClickListener {
            if (vm.isRunning.value) {
                vm.stop()
            } else {
                if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                    vm.start()
                } else {
                    requestMic.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
        binding.btnDrone.setOnClickListener { vm.toggleDrone() }

        observeState()
    }

    /** Rebuild the chip group from the curriculum.  Each chip carries
     *  the step id in its [View.setTag] so the click handler can look it
     *  up without capturing the loop variable. */
    private fun buildStepChips() {
        binding.chipsSteps.removeAllViews()
        for ((index, step) in VibratoCurriculum.STEPS.withIndex()) {
            val chip = Chip(requireContext()).apply {
                text = step.title
                isCheckable = true
                isChecked = index == 0
                tag = step.id
            }
            chip.setOnClickListener {
                val id = chip.tag as? String ?: return@setOnClickListener
                vm.selectExercise(id)
            }
            binding.chipsSteps.addView(chip)
        }
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            vm.exercise.collect { ex ->
                binding.tvStepTitle.text = ex.title
                binding.tvStepSummary.text = ex.summary
                binding.tvInstructions.text = ex.instructions
                binding.scope.setTarget(
                    rateHz = ex.targetRateHz.toFloat(),
                    widthCents = ex.targetWidthCents.toFloat(),
                    bandCents = ex.widthToleranceCents.toFloat()
                )
                binding.progressHold.max = (ex.holdSeconds * 100).toInt()
                binding.tvHold.text = "Hold on target: 0.0 / %.1f s".format(ex.holdSeconds)
                // Keep the chip selection in sync if the exercise was
                // changed programmatically (e.g. on pass → next step).
                for (i in 0 until binding.chipsSteps.childCount) {
                    val c = binding.chipsSteps.getChildAt(i) as? Chip ?: continue
                    c.isChecked = (c.tag as? String) == ex.id
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.isRunning.collect { running ->
                binding.btnStartStop.text = if (running) "Stop" else "Start"
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.droneOn.collect { on ->
                binding.btnDrone.text = if (on) "Drone ●" else "Drone"
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.metrics.collect { m ->
                binding.tvRate.text = if (m.confidence <= 0) "—" else "%.1f".format(m.rateHz)
                binding.tvWidth.text = if (m.confidence <= 0) "—" else "%.0f".format(m.widthCents)
                binding.tvSteadiness.text = if (m.confidence <= 0) "—" else "%.0f%%".format(m.regularity * 100)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.trace.collect { t -> binding.scope.setTrace(t) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.windowSecFlow.collect { sec -> binding.scope.setWindowSec(sec) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.feedback.collect { binding.tvFeedback.text = it }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.holdSeconds.collect { sec ->
                val ex = vm.exercise.value
                binding.progressHold.progress = (sec * 100).toInt()
                binding.tvHold.text = "Hold on target: %.1f / %.1f s".format(sec, ex.holdSeconds)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.passed.collect { passed ->
                if (passed) {
                    binding.tvFeedback.text = "✓  Passed — try the next step"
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
