package com.cellomusic.app.ui.bow

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
import com.cellomusic.app.audio.bow.BowDirection
import com.cellomusic.app.audio.bow.BowRating
import com.cellomusic.app.audio.bow.BowSession
import com.cellomusic.app.databinding.FragmentBowDrillSummaryBinding
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * After-take summary for a Long-Tone Drill session.
 *
 * Loads the [BowSession] from disk via [BowDrillSummaryViewModel], then
 * renders the score, headline metrics, per-band counts, and a
 * per-stroke breakdown.  Mirrors the Intonation Review summary layout
 * for visual continuity across coaches.
 */
class BowDrillSummaryFragment : Fragment() {

    private var _binding: FragmentBowDrillSummaryBinding? = null
    private val binding get() = _binding!!
    private val vm: BowDrillSummaryViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBowDrillSummaryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val sid = arguments?.getString("sessionId")
        if (sid == null) {
            binding.tvDrillTitle.text = "Session not found"
            return
        }
        vm.load(sid)

        binding.btnBack.setOnClickListener { findNavController().popBackStack() }
        binding.btnTryAgain.setOnClickListener {
            // Pop the summary off the stack and immediately push the
            // drill fragment again — gives the user a fresh picker
            // instead of dropping them back on the Coach landing page.
            val nav = findNavController()
            nav.popBackStack()                       // → Bow Coach
            nav.navigate(R.id.bowDrillFragment)      // → Drill picker
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.session.collect { s -> s?.let { render(it) } }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            vm.notFound.collect { nf ->
                if (nf) binding.tvDrillTitle.text = "Session not found"
            }
        }
    }

    private fun render(s: BowSession) {
        binding.tvDrillTitle.text = s.drill.title
        binding.tvScore.text = s.summary.score.toString()
        binding.tvGrade.text = s.summary.grade
        binding.tvAvgEvenness.text = "${(s.summary.avgEvenness * 100).roundToInt()}%"
        binding.tvAvgDynamic.text  = "${(s.summary.avgDynamicAccuracy * 100).roundToInt()}%"
        binding.tvStrokeCount.text = "${s.summary.strokesPlayed} / ${s.summary.strokesTarget}"

        binding.tvBandExcellent.text = "Excellent — ${s.summary.excellent}"
        binding.tvBandGood.text      = "Good — ${s.summary.good}"
        binding.tvBandFair.text      = "Fair — ${s.summary.fair}"
        binding.tvBandNeeds.text     = "Needs work — ${s.summary.needsWork}"
        binding.tvBandPoor.text      = "Poor — ${s.summary.poor}"

        renderStrokes(s)
    }

    private fun renderStrokes(s: BowSession) {
        val list = binding.strokesList
        list.removeAllViews()
        val ctx = requireContext()
        val pad = (ctx.resources.displayMetrics.density * 6).toInt()
        for (st in s.strokes) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, pad / 2, 0, pad / 2)
            }
            // Index + direction glyph.
            val arrow = if (st.direction == BowDirection.DOWN) "∨" else "∧"
            val tag = TextView(ctx).apply {
                text = "${st.index + 1}  $arrow"
                setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory))
                textSize = 13f
                typeface = Typeface.SERIF
                setPadding(pad, 0, pad * 2, 0)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
            }
            row.addView(tag)

            // Stats column.
            val stats = TextView(ctx).apply {
                val ev = (st.evenness * 100).roundToInt()
                val tn = (st.toneAvg * 100).roundToInt()
                val at = (st.attackQuality * 100).roundToInt()
                val rl = (st.releaseQuality * 100).roundToInt()
                text = "evenness $ev%   tone $tn%   attack $at%   release $rl%"
                setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
                textSize = 11f
                typeface = Typeface.SERIF
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
            }
            row.addView(stats)

            // Rating chip.
            val chip = TextView(ctx).apply {
                text = st.rating.label
                setTextColor(Color.parseColor("#1C0E07"))   // oak_deep
                textSize = 11f
                typeface = Typeface.SERIF
                setBackgroundColor(colorFor(st.rating))
                setPadding(pad * 2, pad / 2, pad * 2, pad / 2)
            }
            row.addView(chip)

            list.addView(row)
        }
    }

    private fun colorFor(rating: BowRating): Int = when (rating) {
        BowRating.EXCELLENT  -> Color.parseColor("#4CAF50")
        BowRating.GOOD       -> Color.parseColor("#C9A84C")
        BowRating.FAIR       -> Color.parseColor("#F57F17")
        BowRating.NEEDS_WORK -> Color.parseColor("#C62828")
        BowRating.POOR       -> Color.parseColor("#7A1B1B")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
