package com.cellomusic.app.ui.plan

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
import com.cellomusic.app.domain.plan.BlockTool
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * Runs a selected [com.cellomusic.app.domain.plan.PracticePlan].  Shows the
 * current block, a big MM:SS timer, metronome beat flashes (when the block
 * specifies a bpm), and Prev / Play / Next / Finish controls.
 *
 * On finish — whether by tapping Next past the last block or tapping the
 * explicit Finish Plan button — the VM writes each ≥30s block as its own
 * journal row and credits XP/streak once for the whole plan.
 */
class PracticePlanRunnerFragment : Fragment() {

    private val vm: PracticePlanRunnerViewModel by viewModels()

    private lateinit var tvPlanName: TextView
    private lateinit var tvBlockCounter: TextView
    private lateinit var tvBlockTitle: TextView
    private lateinit var tvBlockHint: TextView
    private lateinit var tvBlockMeta: TextView
    private lateinit var tvTimer: TextView
    private lateinit var tvTimerTarget: TextView
    private lateinit var tvProgressHint: TextView
    private lateinit var btnPrev: MaterialButton
    private lateinit var btnPlay: MaterialButton
    private lateinit var btnNext: MaterialButton
    private lateinit var btnFinish: MaterialButton
    private lateinit var btnOpenTool: MaterialButton
    private lateinit var summaryCard: LinearLayout
    private lateinit var tvSummaryBody: TextView
    private lateinit var btnSummaryDone: MaterialButton
    private lateinit var beatDots: List<View>

    /** Track already-surfaced level-up/streak so we don't toast twice on config change. */
    private var suppressRepeatEvents = false

    /** Back-press guard — prompts before discarding a running plan. */
    private lateinit var backCallback: OnBackPressedCallback

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_practice_plan_runner, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvPlanName = view.findViewById(R.id.tv_plan_name)
        tvBlockCounter = view.findViewById(R.id.tv_block_counter)
        tvBlockTitle = view.findViewById(R.id.tv_block_title)
        tvBlockHint = view.findViewById(R.id.tv_block_hint)
        tvBlockMeta = view.findViewById(R.id.tv_block_meta)
        tvTimer = view.findViewById(R.id.tv_timer)
        tvTimerTarget = view.findViewById(R.id.tv_timer_target)
        tvProgressHint = view.findViewById(R.id.tv_progress_hint)
        btnPrev = view.findViewById(R.id.btn_prev_block)
        btnPlay = view.findViewById(R.id.btn_play_pause)
        btnNext = view.findViewById(R.id.btn_next_block)
        btnFinish = view.findViewById(R.id.btn_finish_plan)
        btnOpenTool = view.findViewById(R.id.btn_open_tool)
        summaryCard = view.findViewById(R.id.summary_card)
        tvSummaryBody = view.findViewById(R.id.tv_summary_body)
        btnSummaryDone = view.findViewById(R.id.btn_summary_done)
        beatDots = listOf(
            view.findViewById(R.id.plan_dot_1),
            view.findViewById(R.id.plan_dot_2),
            view.findViewById(R.id.plan_dot_3),
            view.findViewById(R.id.plan_dot_4)
        )

        // Load the plan from the nav arguments asynchronously — user-
        // authored plans require a database hit, and a preset still
        // resolves in-memory.  Fail soft: pop back if the id is missing
        // or neither pool knows it (stale shortcut, deleted user plan).
        val planId = arguments?.getString("planId")
        if (planId.isNullOrEmpty()) {
            Toast.makeText(requireContext(), "Plan not found", Toast.LENGTH_SHORT).show()
            findNavController().popBackStack()
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            if (!vm.loadPlanById(planId)) {
                Toast.makeText(requireContext(), "Plan not found", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
            }
        }

        // ── Button wiring ──
        btnPlay.setOnClickListener { vm.togglePlay() }
        btnPrev.setOnClickListener { vm.previousBlock() }
        btnNext.setOnClickListener { vm.nextBlock() }
        btnFinish.setOnClickListener { vm.finishPlan() }
        btnSummaryDone.setOnClickListener { leaveRunner() }

        // Tool launcher — visibility + label is set inside
        // updateBlockHeaderAndMeta whenever the active block changes;
        // here we wire the click to look up the *current* block at the
        // moment of the tap (the captured reference would otherwise go
        // stale after a Next).
        btnOpenTool.setOnClickListener { openToolForActiveBlock() }

        // ── Back-press guard ──
        // Without this, hardware back silently loses a running plan's
        // elapsed time.  We only prompt when something's at stake — if the
        // plan's already finished (summary showing) or the user hasn't
        // practised anything yet, back just pops.
        backCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (vm.isFinished.value || !vm.hasAnyElapsedTime()) {
                    leaveRunner()
                } else {
                    showExitConfirmDialog()
                }
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)

        // ── Observe plan / block / timer ──
        viewLifecycleOwner.lifecycleScope.launch {
            vm.plan.collect { p ->
                if (p != null) tvPlanName.text = p.name
                updateBlockHeaderAndMeta()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.currentBlockIdx.collect {
                updateBlockHeaderAndMeta()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.currentBlockElapsedMs.collect { ms ->
                tvTimer.text = formatMs(ms)
                val target = vm.plan.value?.blocks
                    ?.getOrNull(vm.currentBlockIdx.value)?.targetMinutes ?: 0
                val targetMs = target * 60_000L
                tvTimerTarget.text = if (target > 0) "of ${formatMs(targetMs)}" else ""
                // Green-tint the timer once the student has hit the target.
                val color = if (targetMs > 0 && ms >= targetMs)
                    ContextCompat.getColor(requireContext(), R.color.antique_gold)
                else
                    ContextCompat.getColor(requireContext(), R.color.aged_ivory)
                tvTimer.setTextColor(color)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.isRunning.collect { running ->
                btnPlay.text = if (running) "⏸  Pause" else "▶  Start"
                if (!running) clearBeatDots()
            }
        }

        // Hide the runner UI and show summary once the plan is finished.
        viewLifecycleOwner.lifecycleScope.launch {
            vm.isFinished.collect { finished ->
                val runningUi = !finished
                btnPlay.isEnabled = runningUi
                btnPrev.isEnabled = runningUi
                btnNext.isEnabled = runningUi
                btnFinish.isEnabled = runningUi
                if (finished) summaryCard.visibility = View.VISIBLE
            }
        }

        // Beat flashes — only meaningful when a bpm-block is running.
        viewLifecycleOwner.lifecycleScope.launch {
            vm.beatState.collect { state ->
                if (state.isActive) flashBeat(state.beatNumber - 1, state.isDownbeat)
            }
        }

        // Toast on plan events.
        viewLifecycleOwner.lifecycleScope.launch {
            vm.events.collect { e ->
                if (suppressRepeatEvents) return@collect
                val msg = when (e) {
                    is PracticePlanRunnerViewModel.PlanEvent.PlanSaved -> {
                        // Surface the detailed result in the in-screen summary card as well.
                        tvSummaryBody.text =
                            "Logged ${e.blocksLogged} block${if (e.blocksLogged == 1) "" else "s"} · " +
                            "${e.totalMinutes} min · +${e.xpEarned} XP"
                        "✓ Plan logged · +${e.xpEarned} XP"
                    }
                    is PracticePlanRunnerViewModel.PlanEvent.LevelUp ->
                        "⭐ Level ${e.newLevel} — ${e.title}!"
                    is PracticePlanRunnerViewModel.PlanEvent.StreakAdvanced ->
                        if (e.isMilestone) "🔥 ${e.newStreak}-day streak!" else null
                    is PracticePlanRunnerViewModel.PlanEvent.StreakSaved ->
                        "🛟 Streak saved at ${e.newStreak} days"
                    is PracticePlanRunnerViewModel.PlanEvent.AchievementsUnlocked ->
                        "🏆 Unlocked: ${e.defs.joinToString(", ") { it.title }}"
                    PracticePlanRunnerViewModel.PlanEvent.NothingToSave -> {
                        tvSummaryBody.text = "Nothing logged — each block needs ≥ 30 s to count."
                        "No blocks long enough to log"
                    }
                }
                if (!msg.isNullOrEmpty()) {
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /** Refresh the block-specific labels whenever plan or currentBlockIdx changes. */
    private fun updateBlockHeaderAndMeta() {
        val p = vm.plan.value ?: return
        val idx = vm.currentBlockIdx.value.coerceIn(0, p.blocks.lastIndex)
        val block = p.blocks.getOrNull(idx) ?: return
        tvBlockCounter.text = "BLOCK ${idx + 1} OF ${p.blocks.size}"
        tvBlockTitle.text = block.title
        tvBlockHint.text = block.hint
        tvBlockMeta.text = buildString {
            append(block.category.replace('_', ' '))
            append(" · ${block.targetMinutes} MIN")
            if (block.bpm > 0) append(" · ${block.bpm} BPM")
            block.tool?.let { append(" · ${it.label.uppercase()}") }
        }
        val remaining = p.blocks.size - idx - 1
        tvProgressHint.text = when {
            remaining == 0 -> "Last block — Finish Plan when you're done to log it."
            remaining == 1 -> "1 block left after this one."
            else -> "$remaining blocks left after this one."
        }

        // Tool launcher visibility + label.  Hidden when the block has
        // no tool hook (the common case).
        val tool = block.tool
        if (tool == null) {
            btnOpenTool.visibility = View.GONE
        } else {
            btnOpenTool.visibility = View.VISIBLE
            btnOpenTool.text = "◆  Open ${tool.label}"
        }
    }

    /**
     * Map the active block's [BlockTool] to a navigation destination and
     * jump there.  Each target is a sibling fragment in the main nav
     * graph — once the user backs out, we land in the runner with its
     * VM state intact (block timer kept ticking via viewModelScope).
     */
    private fun openToolForActiveBlock() {
        val p = vm.plan.value ?: return
        val idx = vm.currentBlockIdx.value
        val block = p.blocks.getOrNull(idx) ?: return
        val tool = block.tool ?: return
        val destination = when (tool) {
            BlockTool.TUNER             -> R.id.tunerFragment
            BlockTool.DRONE             -> R.id.droneFragment
            BlockTool.DB_METER          -> R.id.decibelMeterFragment
            BlockTool.BOW_COACH         -> R.id.bowAnalyticsFragment
            BlockTool.VIBRATO_TRAINER   -> R.id.vibratoFragment
            BlockTool.INTONATION_REVIEW -> R.id.intonationHomeFragment
        }
        try {
            findNavController().navigate(destination)
        } catch (_: IllegalArgumentException) {
            // Stale nav graph — should never happen, but the rest of
            // the runner shouldn't crash the app over a broken jump.
        }
    }

    // ── Beat dot helpers (mirror the scale-trainer flash behaviour) ──

    private fun flashBeat(beatIdx: Int, isDownbeat: Boolean) {
        clearBeatDots()
        val target = beatDots.getOrNull(beatIdx % beatDots.size) ?: return
        val drawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(
                if (isDownbeat)
                    ContextCompat.getColor(requireContext(), R.color.antique_gold)
                else
                    ContextCompat.getColor(requireContext(), R.color.aged_ivory)
            )
        }
        target.background = drawable
        target.postDelayed({
            if (isAdded) target.background =
                ContextCompat.getDrawable(requireContext(), R.drawable.bg_oak_panel)
        }, 120)
    }

    private fun clearBeatDots() {
        for (d in beatDots) {
            d.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_oak_panel)
        }
    }

    private fun formatMs(ms: Long): String {
        val totalSec = ms / 1000L
        val m = totalSec / 60L
        val s = totalSec % 60L
        return "%02d:%02d".format(m, min(59L, s))
    }

    /**
     * Leave the runner — always goes through this so we disable the back
     * callback first (otherwise popBackStack would re-trigger it).
     */
    private fun leaveRunner() {
        backCallback.isEnabled = false
        findNavController().popBackStack()
    }

    /**
     * Shown when the student tries to back out mid-plan.  Three outcomes:
     *  · Finish & save — credit whatever time was logged
     *  · Discard        — throw it away, no journal row, no XP
     *  · Cancel         — stay put
     */
    private fun showExitConfirmDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Finish this plan?")
            .setMessage("You've practised already. Do you want to log what you've done, or discard it?")
            .setPositiveButton("Finish & save") { _, _ ->
                // finishPlan() switches the UI to the summary card; the
                // student can review the XP breakdown before tapping Done.
                vm.finishPlan()
            }
            .setNegativeButton("Discard") { _, _ ->
                vm.discard()
                leaveRunner()
            }
            .setNeutralButton("Cancel", null)
            .show()
    }

    override fun onPause() {
        super.onPause()
        // Stop the audio when the user backgrounds the screen — the wall-clock
        // timer pauses too (handled by togglePlay state).  Don't auto-discard;
        // the VM keeps block-elapsed totals so returning resumes state.
        if (vm.isRunning.value) vm.togglePlay()
    }
}
