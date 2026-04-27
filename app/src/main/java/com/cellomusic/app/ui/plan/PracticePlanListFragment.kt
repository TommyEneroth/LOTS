package com.cellomusic.app.ui.plan

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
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
import com.cellomusic.app.domain.plan.PracticeSituation
import com.cellomusic.app.domain.plan.PresetPlans
import com.cellomusic.app.domain.plan.SkillLevel
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Lists the shipped presets plus user-authored plans, organised so the
 * student can think about *the situation* ("I have a lesson tonight",
 * "I have ten minutes") rather than scanning a flat list.
 *
 * Layout:
 *   1. A chip row at the top — All / Beginner / Intermediate / Advanced.
 *   2. Sections grouped by [PracticeSituation] (Warm-up, Daily, Before
 *      lesson, Before concert, …).  Sections collapse to nothing if the
 *      filter has no plans for them, so the screen stays compact.
 *   3. A "Your plans" section at the bottom with the user-authored set
 *      and the "Create your own plan" CTA.
 *
 * Plan cards carry small badges:
 *   · Level (Beginner / Intermediate / Advanced / All levels)
 *   · Total minutes + block count
 *   · Estimated XP for a clean run
 */
class PracticePlanListFragment : Fragment() {

    private lateinit var planRepo: PracticePlanRepository

    /** Currently-selected level filter.  Survives config change via
     *  the fragment retaining state, but resets if the fragment is
     *  destroyed — same as the chip group's own state. */
    private var levelFilter: SkillLevel = SkillLevel.ALL_LEVELS

    /** Cached most-recent user plans emission so re-rendering after a
     *  filter change doesn't have to wait for the Flow to re-emit. */
    private var lastUserPlans: List<PracticePlan> = emptyList()

    private lateinit var listContainer: LinearLayout

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_practice_plan_list, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val db = AppDatabase.getInstance(requireContext().applicationContext)
        planRepo = PracticePlanRepository(db.practicePlanDao())

        listContainer = view.findViewById(R.id.plan_list_container)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                planRepo.getUserPlans().collect { userPlans ->
                    lastUserPlans = userPlans
                    rebuild()
                }
            }
        }
    }

    /** Re-render the list using the current [levelFilter] and
     *  [lastUserPlans].  Cheap — the list is short. */
    private fun rebuild() {
        listContainer.removeAllViews()

        // Filter chips at the top.
        listContainer.addView(buildLevelChips())

        // Preset plans, filtered by level then grouped by situation.
        val filtered = PresetPlans.forLevel(levelFilter)
        val grouped = PresetPlans.groupBySituation(filtered)
        for ((situation, plans) in grouped) {
            listContainer.addView(buildSectionHeader(situation.label, "${plans.size}"))
            for (plan in plans) {
                listContainer.addView(buildPlanCard(plan, isUserPlan = false))
            }
        }

        // User-authored plans.
        listContainer.addView(buildSectionHeader("Your plans", "${lastUserPlans.size}"))
        if (lastUserPlans.isEmpty()) {
            listContainer.addView(buildEmptyState())
        } else {
            for (plan in lastUserPlans) {
                listContainer.addView(buildPlanCard(plan, isUserPlan = true))
            }
        }
        listContainer.addView(buildNewPlanButton())
    }

    // ── Level filter chips ──────────────────────────────────────────────
    //
    // Implemented as a HorizontalScrollView of TextViews rather than a
    // ChipGroup because the rest of the app uses simple TextView chips
    // for filter rows and we want consistent visual weight.
    private fun buildLevelChips(): View {
        val ctx = requireContext()
        val scroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(8)
            layoutParams = lp
        }
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Order chips so the most common picks (All → Beginner → … →
        // Advanced) read left to right.
        val options = listOf(
            SkillLevel.ALL_LEVELS,
            SkillLevel.BEGINNER,
            SkillLevel.INTERMEDIATE,
            SkillLevel.ADVANCED
        )
        for (level in options) {
            row.addView(buildLevelChip(level))
        }
        scroll.addView(row)
        return scroll
    }

    private fun buildLevelChip(level: SkillLevel): View {
        val ctx = requireContext()
        val isSelected = level == levelFilter
        return TextView(ctx).apply {
            text = level.label
            textSize = 12f
            typeface = Typeface.SERIF
            isAllCaps = false
            letterSpacing = 0.04f
            setTextColor(ContextCompat.getColor(
                ctx,
                if (isSelected) R.color.oak_deep else R.color.aged_ivory
            ))
            setBackgroundResource(
                if (isSelected) R.drawable.bg_level_chip_selected
                else            R.drawable.bg_level_chip
            )
            setPadding(dp(14), dp(6), dp(14), dp(6))
            isClickable = true
            isFocusable = true
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = dp(6)
            layoutParams = lp
            setOnClickListener {
                if (levelFilter != level) {
                    levelFilter = level
                    rebuild()
                }
            }
        }
    }

    // ── Section header — "Warm-up · 4 plans" ───────────────────────────
    private fun buildSectionHeader(label: String, countBadge: String): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(18)
            lp.bottomMargin = dp(2)
            layoutParams = lp
        }
        row.addView(TextView(ctx).apply {
            text = "—  $label"
            textSize = 13f
            setTypeface(Typeface.SERIF, Typeface.ITALIC)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        })
        row.addView(TextView(ctx).apply {
            text = countBadge
            textSize = 10f
            typeface = Typeface.SERIF
            letterSpacing = 0.16f
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold_dim))
            setPadding(dp(8), 0, dp(2), 0)
        })
        return row
    }

    private fun buildEmptyState(): View {
        val ctx = requireContext()
        return TextView(ctx).apply {
            text = "No plans yet — tap below to build one."
            textSize = 12f
            setTypeface(Typeface.SERIF, Typeface.ITALIC)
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
            setPadding(dp(14), dp(12), dp(14), dp(12))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(8)
            layoutParams = lp
        }

        // Optional subtitle (eyebrow above the title).
        if (!plan.subtitle.isNullOrBlank()) {
            card.addView(TextView(ctx).apply {
                text = plan.subtitle
                textSize = 10f
                setTypeface(Typeface.SERIF, Typeface.ITALIC)
                setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold_dim))
                includeFontPadding = false
                letterSpacing = 0.06f
            })
        }

        // Plan name.
        card.addView(TextView(ctx).apply {
            text = plan.name
            textSize = 16f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            letterSpacing = 0.04f
            includeFontPadding = false
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(2)
            layoutParams = lp
        })

        // Meta row — level chip + duration + XP preview.
        card.addView(buildMetaRow(plan))

        // Description (skip on minimal user plans).
        if (plan.description.isNotBlank()) {
            card.addView(TextView(ctx).apply {
                text = plan.description
                textSize = 12f
                setTypeface(Typeface.SERIF, Typeface.ITALIC)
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

        // Block preview — first three blocks only, plus a "+N more" if
        // truncated.  Keeps cards from dominating the list when a plan
        // has many blocks.
        if (plan.blocks.isNotEmpty()) {
            val visibleBlocks = plan.blocks.take(3)
            val summary = visibleBlocks.joinToString(separator = "\n") { b ->
                val parts = mutableListOf<String>()
                if (b.bpm > 0) parts += "${b.bpm} bpm"
                b.tool?.let { parts += "→ ${it.label}" }
                val tail = if (parts.isNotEmpty()) "  ·  ${parts.joinToString(" · ")}" else ""
                "•  ${b.title}  —  ${b.targetMinutes} min$tail"
            }
            val more = plan.blocks.size - visibleBlocks.size
            val text = if (more > 0) "$summary\n•  + $more more" else summary
            card.addView(TextView(ctx).apply {
                this.text = text
                textSize = 11f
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

        // Start button.
        val canStart = plan.blocks.isNotEmpty()
        card.addView(MaterialButton(ctx).apply {
            text = if (canStart) "▶  Start Plan" else "Add blocks before starting"
            textSize = 13f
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
                dp(46)
            )
            lp.topMargin = dp(10)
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

        if (isUserPlan) {
            card.addView(buildUserPlanActions(plan))
        }

        return card
    }

    /** Level chip + duration + XP preview, in a compact horizontal row. */
    private fun buildMetaRow(plan: PracticePlan): View {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(4)
            layoutParams = lp
        }
        // Level mini-chip.
        row.addView(TextView(ctx).apply {
            text = plan.level.label
            textSize = 10f
            setTypeface(Typeface.SERIF, Typeface.ITALIC)
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory))
            letterSpacing = 0.06f
            setBackgroundResource(R.drawable.bg_level_chip)
            setPadding(dp(8), dp(2), dp(8), dp(2))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = dp(8)
            layoutParams = lp
        })
        // Duration · blocks · XP.
        row.addView(TextView(ctx).apply {
            val mins = plan.totalMinutes
            val blocks = plan.blocks.size
            val xp = plan.estimatedXp
            text = "$mins min  ·  $blocks blocks  ·  ≈ $xp XP"
            textSize = 11f
            typeface = Typeface.SERIF
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            letterSpacing = 0.04f
        })
        return row
    }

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
