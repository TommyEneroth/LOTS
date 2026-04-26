package com.cellomusic.app.ui.intonation

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
import com.cellomusic.app.audio.intonation.IntonationRating
import com.cellomusic.app.audio.intonation.NoteIntonationResult
import com.cellomusic.app.databinding.FragmentIntonationSummaryBinding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Read-only summary screen.  Shown after a take ends and from the
 * history list.  Renders:
 *   · Total score (0..100) and grade tag.
 *   · Five-band counter row: in-tune / slight / off / very-off / missed.
 *   · Mean abs/signed cents tagline.
 *   · Score-coloured note ribbon (the same view the trainer uses live).
 *   · Up-to-five "notes to revisit" — worst-rated bins ordered by
 *     median-cents magnitude, with an in-line jump button that scrolls
 *     the ribbon to that note.
 *   · Action row: Export PDF, Practice Again.
 */
class IntonationSummaryFragment : Fragment() {

    private var _binding: FragmentIntonationSummaryBinding? = null
    private val binding get() = _binding!!
    private val vm: IntonationSummaryViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentIntonationSummaryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val sessionId = arguments?.getString("sessionId") ?: return
        vm.load(sessionId)

        binding.btnExportPdf.setOnClickListener { vm.exportPdf() }
        binding.btnPracticeAgain.setOnClickListener {
            val rowId = vm.scoreRowId.value ?: return@setOnClickListener
            val args = Bundle().apply { putLong("scoreId", rowId) }
            findNavController().navigate(
                R.id.action_summary_to_intonation_trainer, args
            )
        }
        binding.scoreView.onNoteTap = { noteId ->
            // Tap a coloured note in the ribbon → highlight that note's
            // entry in the worst-list, if it's there.  Cheap because the
            // worst-list is at most five rows deep.
            for (i in 0 until binding.listWorst.childCount) {
                val row = binding.listWorst.getChildAt(i)
                row.alpha = if (row.tag == noteId) 1f else 0.5f
            }
        }

        observe()
    }

    private fun observe() {
        viewLifecycleOwner.lifecycleScope.launch {
            vm.session.collect { s ->
                if (s == null) return@collect
                binding.tvScoreTitle.text = s.scoreTitle
                val date = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault())
                    .format(Date(s.startedAtMs))
                binding.tvMetadata.text = buildString {
                    append(date)
                    if (!s.composer.isNullOrBlank()) append(" · ").append(s.composer)
                    append(" · ").append(s.metronomeBpm).append(" bpm")
                    append(" · %.0fs".format(s.durationSec))
                }
                binding.tvScoreValue.text = if (s.summary.notesScored == 0) "—"
                                            else s.summary.score.toString()
                binding.tvGrade.text = s.summary.grade
                binding.tvInTune.text = s.summary.notesInTune.toString()
                binding.tvSlight.text  = s.summary.notesSlightlyOff.toString()
                binding.tvOff.text     = s.summary.notesOff.toString()
                binding.tvVeryOff.text = s.summary.notesVeryOff.toString()
                binding.tvMissed.text  = s.summary.notesMissed.toString()
                binding.tvAvgCents.text = if (s.summary.notesScored == 0) "No notes scored"
                else "Average %.0f¢ off · trend %s%.0f¢".format(
                    s.summary.meanAbsCents,
                    if (s.summary.meanSignedCents >= 0) "+" else "",
                    s.summary.meanSignedCents
                )

                binding.scoreView.setRatings(vm.ratingsMap)
                fillWorstList(s.noteResults)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.timeline.collect { tl ->
                binding.scoreView.setTimeline(tl)
                binding.scoreView.setNow(-1f)  // post mode
                binding.scoreView.setRatings(vm.ratingsMap)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.shareIntent.collect { intent ->
                if (intent != null) {
                    vm.consumeShareIntent()
                    runCatching { startActivity(intent) }
                }
            }
        }
    }

    private fun fillWorstList(results: List<NoteIntonationResult>) {
        binding.listWorst.removeAllViews()
        // Order: VERY_OFF first, then OFF, then SLIGHTLY_OFF, then MISSED;
        // within each band, by absolute median descending.  Cap at five.
        val ranked = results
            .filter { it.rating != IntonationRating.IN_TUNE }
            .sortedWith(compareBy(
                { -bandWeight(it.rating) },
                { -if (it.centsOffsetMedian.isNaN()) 0f else kotlin.math.abs(it.centsOffsetMedian) }
            ))
            .take(5)
        if (ranked.isEmpty()) {
            val tv = TextView(requireContext()).apply {
                text = "Nothing flagged.  Beautiful work."
                textSize = 12f
                setTextColor(resources.getColor(R.color.aged_ivory_dim, null))
                typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
                setPadding(0, dp(8), 0, dp(8))
            }
            binding.listWorst.addView(tv)
            return
        }
        for (r in ranked) {
            binding.listWorst.addView(buildWorstRow(r))
        }
    }

    private fun bandWeight(r: IntonationRating): Int = when (r) {
        IntonationRating.VERY_OFF     -> 4
        IntonationRating.OFF          -> 3
        IntonationRating.SLIGHTLY_OFF -> 2
        IntonationRating.MISSED       -> 1
        IntonationRating.IN_TUNE      -> 0
    }

    private fun buildWorstRow(r: NoteIntonationResult): View {
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = androidx.core.content.ContextCompat.getDrawable(
                requireContext(), R.drawable.bg_oak_panel
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4) }
            tag = r.noteId
        }
        val gold = resources.getColor(R.color.antique_gold, null)
        val ivory = resources.getColor(R.color.aged_ivory, null)
        val dim = resources.getColor(R.color.aged_ivory_dim, null)

        row.addView(TextView(requireContext()).apply {
            text = "m. ${r.measureNumber}"
            textSize = 11f
            setTextColor(dim)
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
            layoutParams = LinearLayout.LayoutParams(dp(48), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        row.addView(TextView(requireContext()).apply {
            text = r.noteLabel
            textSize = 13f
            setTextColor(ivory)
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        row.addView(TextView(requireContext()).apply {
            val centsText = if (r.centsOffsetMedian.isNaN()) "—"
            else "%s%.0f¢".format(if (r.centsOffsetMedian >= 0) "+" else "", r.centsOffsetMedian)
            text = "$centsText · ${r.rating.label}"
            textSize = 12f
            setTextColor(gold)
            typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.NORMAL)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        return row
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
