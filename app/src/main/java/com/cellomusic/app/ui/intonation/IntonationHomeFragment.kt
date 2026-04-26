package com.cellomusic.app.ui.intonation

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.cellomusic.app.R
import com.cellomusic.app.data.db.entity.IntonationSessionEntity
import com.cellomusic.app.data.db.entity.ScoreEntity
import com.cellomusic.app.databinding.FragmentIntonationHomeBinding
import com.cellomusic.app.databinding.ItemIntonationScoreBinding
import com.cellomusic.app.databinding.ItemIntonationSessionBinding
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Entry point for Intonation Review.  Two stacked lists:
 *
 *   · Top: every imported score.  Tap → trainer with `scoreId` arg.
 *     Each row also shows the user's personal best score for that piece
 *     so they can see at a glance which need work.
 *   · Bottom: every saved session, newest first.  Tap → summary view.
 *
 * Both lists share the home view model's combined state stream.
 */
class IntonationHomeFragment : Fragment() {

    private var _binding: FragmentIntonationHomeBinding? = null
    private val binding get() = _binding!!
    private val vm: IntonationHomeViewModel by viewModels()

    private val scoreAdapter = ScoreAdapter { score ->
        val args = Bundle().apply { putLong("scoreId", score.id) }
        findNavController().navigate(R.id.action_intonation_home_to_trainer, args)
    }
    private val historyAdapter = HistoryAdapter { session ->
        val args = Bundle().apply { putString("sessionId", session.sessionId) }
        findNavController().navigate(R.id.action_intonation_home_to_summary, args)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentIntonationHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.listScores.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = scoreAdapter
            isNestedScrollingEnabled = false
        }
        binding.listHistory.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = historyAdapter
        }

        viewLifecycleOwner.lifecycleScope.launch {
            vm.state.collect { s ->
                scoreAdapter.submit(s.scores, s.bestByScoreId)
                historyAdapter.submit(s.sessions)

                binding.emptyScores.visibility =
                    if (s.scores.isEmpty()) View.VISIBLE else View.GONE
                binding.listScores.visibility =
                    if (s.scores.isEmpty()) View.GONE else View.VISIBLE

                binding.emptyHistory.visibility =
                    if (s.sessions.isEmpty()) View.VISIBLE else View.GONE
                binding.listHistory.visibility =
                    if (s.sessions.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.listScores.adapter = null
        binding.listHistory.adapter = null
        _binding = null
    }

    // ------------------------------------------------------------------
    //  Score picker adapter
    // ------------------------------------------------------------------

    private class ScoreAdapter(
        private val onClick: (ScoreEntity) -> Unit
    ) : RecyclerView.Adapter<ScoreAdapter.VH>() {

        private val items = mutableListOf<ScoreEntity>()
        private var bestMap: Map<String, IntonationSessionEntity> = emptyMap()

        fun submit(scores: List<ScoreEntity>, best: Map<String, IntonationSessionEntity>) {
            items.clear()
            items.addAll(scores.sortedByDescending { it.lastOpened.coerceAtLeast(it.dateAdded) })
            bestMap = best
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemIntonationScoreBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            )
            return VH(b)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.bind(item, bestMap[item.scoreId])
            holder.itemView.setOnClickListener { onClick(item) }
        }

        class VH(val b: ItemIntonationScoreBinding) : RecyclerView.ViewHolder(b.root) {
            fun bind(s: ScoreEntity, best: IntonationSessionEntity?) {
                b.tvScoreTitle.text = s.title
                b.tvScoreMeta.text = buildString {
                    if (!s.composer.isNullOrBlank()) append(s.composer)
                    if (s.measureCount > 0) {
                        if (isNotEmpty()) append(" · ")
                        append(s.measureCount).append(" measures")
                    }
                    if (isEmpty()) append("—")
                }
                if (best != null && best.notesScored > 0) {
                    b.tvBest.text = "Best ${best.score}"
                    b.tvBest.visibility = View.VISIBLE
                } else {
                    b.tvBest.text = ""
                    b.tvBest.visibility = View.GONE
                }
            }
        }
    }

    // ------------------------------------------------------------------
    //  Session history adapter
    // ------------------------------------------------------------------

    private class HistoryAdapter(
        private val onClick: (IntonationSessionEntity) -> Unit
    ) : RecyclerView.Adapter<HistoryAdapter.VH>() {

        private val items = mutableListOf<IntonationSessionEntity>()
        private val dateFmt = SimpleDateFormat("d MMM · HH:mm", Locale.getDefault())

        fun submit(sessions: List<IntonationSessionEntity>) {
            items.clear()
            items.addAll(sessions.sortedByDescending { it.startedAtMs })
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemIntonationSessionBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            )
            return VH(b, dateFmt)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.bind(item)
            holder.itemView.setOnClickListener { onClick(item) }
        }

        class VH(val b: ItemIntonationSessionBinding, val fmt: SimpleDateFormat)
            : RecyclerView.ViewHolder(b.root) {
            fun bind(s: IntonationSessionEntity) {
                b.tvSessionTitle.text = s.scoreTitle
                b.tvSessionMeta.text = buildString {
                    append(fmt.format(Date(s.startedAtMs)))
                    append(" · ").append(s.metronomeBpm).append(" bpm")
                    if (s.notesScored > 0) {
                        append(" · ").append(s.notesScored).append(" notes")
                    }
                }
                if (s.notesScored == 0) {
                    b.tvSessionScore.text = "—"
                    b.tvSessionGrade.text = ""
                } else {
                    b.tvSessionScore.text = s.score.toString()
                    b.tvSessionGrade.text = gradeFor(s.score).uppercase()
                }
            }

            private fun gradeFor(score: Int): String = when {
                score >= 90 -> "Excellent"
                score >= 80 -> "Strong"
                score >= 70 -> "Solid"
                score >= 60 -> "Working"
                score >= 45 -> "Rough"
                else        -> "Tough one"
            }
        }
    }
}
