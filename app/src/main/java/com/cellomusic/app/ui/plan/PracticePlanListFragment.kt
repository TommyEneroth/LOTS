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
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
import com.cellomusic.app.domain.plan.PracticePlan
import com.cellomusic.app.domain.plan.PresetPlans
import com.google.android.material.button.MaterialButton

/**
 * Shows the curated list of practice plans.  Tapping a card opens the
 * runner with the preset's id as a nav argument.
 *
 * A RecyclerView would be overkill for three static cards, so the plans
 * are injected as simple styled LinearLayouts into [R.id.plan_list_container].
 */
class PracticePlanListFragment : Fragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_practice_plan_list, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val container = view.findViewById<LinearLayout>(R.id.plan_list_container)
        container.removeAllViews()
        for (plan in PresetPlans.ALL) {
            container.addView(buildPlanCard(plan))
        }
    }

    private fun buildPlanCard(plan: PracticePlan): View {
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

        // Description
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

        // Block preview — one line per block showing title · minutes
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

        // Start button
        card.addView(MaterialButton(ctx).apply {
            text = "▶  Start Plan"
            textSize = 14f
            setTextColor(ContextCompat.getColor(ctx, R.color.oak_deep))
            isAllCaps = false
            letterSpacing = 0.04f
            cornerRadius = dp(6)
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            gravity = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            )
            lp.topMargin = dp(12)
            layoutParams = lp
            setOnClickListener {
                findNavController().navigate(
                    R.id.action_plan_list_to_plan_runner,
                    bundleOf("planId" to plan.id)
                )
            }
        })

        return card
    }

    private fun dp(value: Int): Int {
        val density = resources.displayMetrics.density
        return (value * density + 0.5f).toInt()
    }
}
