package com.cellomusic.app.ui.plan

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.repository.PracticePlanRepository
import com.cellomusic.app.domain.plan.PracticePlan
import com.cellomusic.app.domain.plan.PresetPlans
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Lists the shipped presets plus user-authored plans.  Tapping a card
 * opens the runner with the plan's unified id (preset_… or user_…)
 * as a nav argument.
 *
 * Plans hang off two sources:
 *   · [PresetPlans.ALL] — in-memory, shipped with the app, read-only.
 *   · [PracticePlanRepository.getUserPlans] — Room-backed user plans,
 *     reactive Flow so edits/deletes refresh the list immediately.
 *
 * Cards are LinearLayouts built programmatically rather than a
 * RecyclerView adapter — the list is short (typically < 20 plans) and
 * the layout costs nothing to re-inflate on each emission.
 */
class PracticePlanListFragment : Fragment() {

    private lateinit var planRepo: PracticePlanRepository

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_practice_plan_list, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val db = AppDatabase.getInstance(requireContext().applicationContext)
        planRepo = PracticePlanRepository(db.practicePlanDao())

        val container = view.findViewById<LinearLayout>(R.id.plan_list_container)
        // Observe the Flow of user plans; re-render on every emission so
        // edits/deletes from the editor fragment propagate back.
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                planRepo.getUserPlans().collect { userPlans ->
                    renderList(container, userPlans)
                }
            }
        }
    }

    private fun renderList(container: LinearLayout, userPlans: List<PracticePlan>) {
        container.removeAllViews()

        // ── Shipped presets (always visible) ──
        container.addView(buildCategoryHeader("SHIPPED PRESETS"))
        for (plan in PresetPlans.ALL) {
            container.addView(buildPlanCard(plan, isUserPlan = false))
        }

        // ── User-authored plans ──
        container.addView(buildCategoryHeader("YOUR PLANS"))
        if (userPlans.isEmpty()) {
            container.addView(buildEmptyState())
        } else {
            for (plan in userPlans) {
                container.addView(buildPlanCard(plan, isUserPlan = true))
            }
        }
        container.addView(buildNewPlanButton())
    }

    // ── Headers & empty state ──────────────────────────────────────────

    private fun buildCategoryHeader(label: String): View {
        val ctx = requireContext()
        return TextView(ctx).apply {
            text = label
            textSize = 11f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            letterSpacing = 0.2f
            gravity = Gravity.CENTER_HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(18)
            lp.bottomMargin = dp(4)
            layoutParams = lp
        }
    }

    private fun buildEmptyState(): View {
        val ctx = requireContext()
        return TextView(ctx).apply {
            text = "No plans yet — tap below to build one."
            textSize = 12f
            typeface = Typeface.SERIF
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            gravity = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(10)
            lp.bottomMargin = dp(4)
            layoutParams = lp
        }
    }

    private fun buildNewPlanButton(): View {
        val ctx = requireContext()
        return MaterialButton(ctx).apply {
            text = "✧  Create your own plan  ✧"
            textSize = 14f
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            isAllCaps = false
            letterSpacing = 0.06f
            cornerRadius = dp(6)
            // Outline style rather than filled so the "Start Plan" buttons
            // stay the dominant call-to-action for established plans.
            strokeWidth = dp(1)
            strokeColor = ContextCompat.getColorStateList(ctx, R.color.antique_gold)
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            gravity = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            )
            lp.topMargin = dp(14)
            layoutParams = lp
            setOnClickListener {
                try {
                    findNavController().navigate(
                        R.id.action_plan_list_to_plan_editor,
                        bundleOf("planId" to null as String?)
                    )
                } catch (_: IllegalArgumentException) { /* stale nav */ }
            }
        }
    }

    // ── Plan cards ─────────────────────────────────────────────────────

    private fun buildPlanCard(plan: PracticePlan, isUserPlan: Boolean): View {
        val ctx = requireContext()

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(ctx, R.drawable.bg_oak_panel)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(10)
            layoutParams = lp
        }

        // Plan name
        card.addView(TextView(ctx).apply {
            text = plan.name
            textSize = 17f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            letterSpacing = 0.04f
        })

        // Duration chip
        card.addView(TextView(ctx).apply {
            text = "${plan.totalMinutes} min · ${plan.blocks.size} blocks"
            textSize = 11f
            typeface = Typeface.SERIF
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            letterSpacing = 0.08f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(2)
            layoutParams = lp
        })

        // Description (may be blank for minimal user plans — hide to avoid empty space)
        if (plan.description.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = plan.description
                textSize = 13f
                typeface = Typeface.SERIF
                setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory))
                setLineSpacing(dp(2).toFloat(), 1f)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = dp(8)
                layoutParams = lp
            })
        }

        // Block preview — one line per block showing title · minutes
        if (plan.blocks.isNotEmpty()) {
            val blockSummary = plan.blocks.joinToString(separator = "\n") { b ->
                val bpmPart = if (b.bpm > 0) " · ${b.bpm} bpm" else ""
                "•  ${b.title}  —  ${b.targetMinutes} min$bpmPart"
            }
            card.addView(TextView(ctx).apply {
                text = blockSummary
                textSize = 12f
                typeface = Typeface.SERIF
                setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
                setLineSpacing(dp(3).toFloat(), 1f)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = dp(8)
                layoutParams = lp
            })
        }

        // Start button
        val canStart = plan.blocks.isNotEmpty()
        card.addView(MaterialButton(ctx).apply {
            text = if (canStart) "▶  Start Plan" else "Add blocks before starting"
            textSize = 14f
            setTextColor(ContextCompat.getColor(ctx, R.color.oak_deep))
            isAllCaps = false
            letterSpacing = 0.04f
            cornerRadius = dp(6)
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            gravity = Gravity.CENTER
            isEnabled = canStart
            alpha = if (canStart) 1f else 0.5f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            )
            lp.topMargin = dp(12)
            layoutParams = lp
            setOnClickListener {
                try {
                    findNavController().navigate(
                        R.id.action_plan_list_to_plan_runner,
                        bundleOf("planId" to plan.id)
                    )
                } catch (_: IllegalArgumentException) { /* stale nav */ }
            }
        })

        // Secondary actions for user plans only.  Presets are read-only.
        if (isUserPlan) {
            card.addView(buildUserPlanActions(plan))
        }

        return card
    }

    /** Edit | Duplicate | Delete row for user-authored plans. */
    private fun buildUserPlanActions(plan: PracticePlan): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(8)
            layoutParams = lp
        }

        fun linkButton(label: String, onClick: () -> Unit) =
            TextView(ctx).apply {
                text = label
                textSize = 12f
                typeface = Typeface.SERIF
                setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
                letterSpacing = 0.08f
                setPadding(dp(10), dp(6), dp(10), dp(6))
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }

        row.addView(linkButton("✎ Edit") {
            try {
                findNavController().navigate(
                    R.id.action_plan_list_to_plan_editor,
                    bundleOf("planId" to plan.id)
                )
            } catch (_: IllegalArgumentException) { /* stale nav */ }
        })
        row.addView(linkButton("Duplicate") {
            viewLifecycleOwner.lifecycleScope.launch {
                planRepo.insert(
                    name = "${plan.name} (copy)",
                    description = plan.description,
                    blocks = plan.blocks
                )
            }
        })
        row.addView(linkButton("Delete") { confirmDelete(plan) })

        return row
    }

    private fun confirmDelete(plan: PracticePlan) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete this plan?")
            .setMessage("\"${plan.name}\" will be permanently removed. Journal entries from past runs are kept.")
            .setPositiveButton("Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    planRepo.delete(plan.id)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun dp(value: Int): Int {
        val density = resources.displayMetrics.density
        return (value * density + 0.5f).toInt()
    }
}
