package com.cellomusic.app.ui.hub

import android.graphics.Typeface
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.db.entity.PracticeSessionEntity
import com.cellomusic.app.data.repository.JournalRepository
import com.cellomusic.app.domain.plan.PresetPlans
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Landing page shown post-splash.  Acts as the central directory for
 * every feature in the app: picking any tile navigates directly, so
 * individual feature screens don't need to advertise sibling tools.
 *
 * Layout is built programmatically from a [Section] / [Tile] spec so
 * adding or reordering entries stays in one place.  Visually: section
 * headers + 2-column tile grid on oak panels in the house palette.
 */
class HubFragment : Fragment() {

    private data class Tile(
        val icon: String,        // emoji glyph
        val title: String,
        val subtitle: String,
        @param:IdRes val actionId: Int
    )

    private data class Section(
        val header: String,
        val tiles: List<Tile>
    )

    /**
     * Single source of truth for the hub menu.  Adding a feature = adding
     * one line here.  Order = user-facing order; categories steer
     * discoverability — "I want to practice" → Practice, "I want a tool"
     * → Tools, etc.
     */
    private val sections: List<Section> by lazy {
        listOf(
            Section(
                header = "PRACTICE",
                tiles = listOf(
                    Tile("📚", "Library", "Open a score",
                        R.id.action_hub_to_library),
                    Tile("🎵", "Scale Trainer", "Guided drills",
                        R.id.action_hub_to_scale_trainer),
                    Tile("📋", "Practice Plans", "Warm-ups & routines",
                        R.id.action_hub_to_plan_list),
                    Tile("📖", "Journal", "Log & review sessions",
                        R.id.action_hub_to_journal)
                )
            ),
            Section(
                header = "TOOLS",
                tiles = listOf(
                    // 𝄢 = U+1D122 MUSICAL SYMBOL F CLEF — the bass clef, which
                    // is the cello's primary clef.  Rendered via the default
                    // Noto Symbols 2 coverage shipped with modern Android.
                    Tile("\uD834\uDD22", "Metronome", "Tap tempo & clicks",
                        R.id.action_hub_to_metronome),
                    Tile("🎶", "Tuner", "Check intonation",
                        R.id.action_hub_to_tuner),
                    Tile("🎚\uFE0F", "Drone", "Sustained reference pitch",
                        R.id.action_hub_to_drone),
                    Tile("📊", "dB Meter", "Monitor practice volume",
                        R.id.action_hub_to_decibel)
                )
            ),
            Section(
                header = "COACH",
                tiles = listOf(
                    Tile("🎻", "Bow Coach", "Live bow-pressure feedback",
                        R.id.action_hub_to_bow_coach),
                    Tile("〰\uFE0F", "Vibrato Trainer", "Beginner pulse & width drills",
                        R.id.action_hub_to_vibrato),
                    Tile("🎯", "Intonation Review", "Score-aligned tuning feedback",
                        R.id.action_hub_to_intonation)
                )
            ),
            Section(
                header = "CONFIGURATION",
                tiles = listOf(
                    Tile("⚙\uFE0F", "Settings", "Preferences & export",
                        R.id.action_hub_to_settings)
                )
            )
        )
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_hub, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<TextView>(R.id.tv_greeting).text = greeting()

        val container = view.findViewById<LinearLayout>(R.id.hub_sections)
        container.removeAllViews()

        // Slot 0: "Resume last practice" card — populated asynchronously
        // from the journal.  We reserve an empty container now so the card
        // can slide in above the first section header without re-ordering
        // the rest of the menu when the data arrives.
        val resumeSlot = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(resumeSlot)

        for (section in sections) {
            container.addView(buildSectionHeader(section.header))
            container.addView(buildTileGrid(section.tiles))
        }

        observeResumeCard(resumeSlot)
    }

    // ── "Resume last practice" row ──────────────────────────────────────
    //
    // Fetches the most-recent journal entry and surfaces it as a tap-to-
    // resume card at the top of the Hub.  Goals:
    //   · Zero-friction "what was I just doing?" continuation.
    //   · Stays accurate when the student comes back from e.g. Plan Runner
    //     having just logged a new session — the underlying Flow
    //     re-emits, so the card updates without a manual refresh.
    //
    // Navigation target per entry type:
    //   · Journal entry has a scoreId that resolves → open that score.
    //   · Journal entry's pieceName starts with "Plan: <name> — …" and
    //     <name> matches a preset → relaunch that preset in the runner.
    //   · Plan entry with no preset match → jump to Plan list.
    //   · Anything else → open the Journal (best-effort fallback).

    private fun observeResumeCard(slot: LinearLayout) {
        val db = AppDatabase.getInstance(requireContext().applicationContext)
        val journalRepo = JournalRepository(db.practiceSessionDao())
        val scoreDao = db.scoreDao()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                journalRepo.getMostRecentSession().collect { session ->
                    slot.removeAllViews()
                    if (session == null) {
                        slot.visibility = View.GONE
                    } else {
                        slot.addView(buildResumeCard(session, scoreDao))
                        slot.visibility = View.VISIBLE
                    }
                }
            }
        }
    }

    /**
     * Build the single-line resume card.  Tap-handler resolves the nav
     * target lazily (needs a suspend DAO lookup for scoreId), which is
     * fine because it's off the critical path — the card is built
     * immediately with only the info we already have.
     */
    private fun buildResumeCard(
        session: PracticeSessionEntity,
        scoreDao: com.cellomusic.app.data.db.dao.ScoreDao
    ): View {
        val ctx = requireContext()
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(ctx, R.drawable.bg_oak_panel)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            isClickable = true
            isFocusable = true
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(6)
            layoutParams = lp
            setOnClickListener {
                viewLifecycleOwner.lifecycleScope.launch {
                    navigateToResumeTarget(session, scoreDao)
                }
            }
        }

        // "RESUME" eyebrow label.
        card.addView(TextView(ctx).apply {
            text = "↻  RESUME LAST PRACTICE"
            textSize = 10f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            letterSpacing = 0.2f
            includeFontPadding = false
        })

        // Primary line: the piece / block / activity name.
        card.addView(TextView(ctx).apply {
            text = session.pieceName.ifBlank { "Session" }
            textSize = 14f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            includeFontPadding = false
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(2)
            layoutParams = lp
        })

        // Sub-line: relative time + duration.  "2 hours ago · 12 min"
        val relative = DateUtils.getRelativeTimeSpanString(
            session.timestampMs,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
        )
        card.addView(TextView(ctx).apply {
            text = "$relative  ·  ${session.durationMin} min"
            textSize = 11f
            typeface = Typeface.SERIF
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            includeFontPadding = false
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(1)
            layoutParams = lp
        })

        return card
    }

    private suspend fun navigateToResumeTarget(
        session: PracticeSessionEntity,
        scoreDao: com.cellomusic.app.data.db.dao.ScoreDao
    ) {
        val nav = findNavController()
        // 1 — Score-backed entry: open that exact score.  Needs a UUID →
        //     Long-id lookup because ScoreViewer takes the row-id, not the
        //     Score domain model's UUID.
        val uuid = session.scoreId
        if (!uuid.isNullOrEmpty()) {
            val entity = scoreDao.getScoreByScoreId(uuid)
            if (entity != null) {
                try {
                    nav.navigate(
                        R.id.scoreViewerFragment,
                        bundleOf("scoreId" to entity.id)
                    )
                } catch (_: IllegalArgumentException) { /* stale nav */ }
                return
            }
        }
        // 2 — Plan-backed entry: pieceName follows "Plan: <name> — <block>".
        //     If <name> matches a shipped preset, relaunch it; otherwise
        //     drop the user at the plan list.
        val planPrefix = "Plan: "
        if (session.pieceName.startsWith(planPrefix)) {
            val namePart = session.pieceName
                .removePrefix(planPrefix)
                .substringBefore(" — ")
                .trim()
            val preset = PresetPlans.ALL.firstOrNull { it.name == namePart }
            try {
                if (preset != null) {
                    nav.navigate(
                        R.id.practicePlanRunnerFragment,
                        bundleOf("planId" to preset.id)
                    )
                } else {
                    nav.navigate(R.id.action_hub_to_plan_list)
                }
            } catch (_: IllegalArgumentException) { /* stale nav */ }
            return
        }
        // 3 — Fallback: journal (the student can see the row themselves).
        try {
            nav.navigate(R.id.action_hub_to_journal)
        } catch (_: IllegalArgumentException) { /* stale nav */ }
    }

    /** "Good morning — pick your next practice" etc.  Small dose of warmth. */
    private fun greeting(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val timeOfDay = when (hour) {
            in 5..11  -> "Good morning"
            in 12..17 -> "Good afternoon"
            in 18..22 -> "Good evening"
            else      -> "Late-night practice"
        }
        return "$timeOfDay — pick your next practice"
    }

    private fun buildSectionHeader(label: String): View {
        val ctx = requireContext()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(8)
            lp.bottomMargin = dp(4)
            layoutParams = lp
        }
        // Short gold rule on either side of the header, with the label centred.
        container.addView(makeRule())
        container.addView(TextView(ctx).apply {
            text = label
            textSize = 10f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            letterSpacing = 0.24f
            setPadding(dp(10), 0, dp(10), 0)
        })
        container.addView(makeRule())
        return container
    }

    private fun makeRule(): View {
        val ctx = requireContext()
        return View(ctx).apply {
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.antique_gold_dim))
            val lp = LinearLayout.LayoutParams(0, dp(1), 1f)
            layoutParams = lp
        }
    }

    /**
     * Builds a vertical stack of horizontal rows, two tiles per row.
     * An odd last tile gets a dummy invisible tile on its right so
     * sizes stay consistent.
     */
    private fun buildTileGrid(tiles: List<Tile>): View {
        val ctx = requireContext()
        val stack = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        var i = 0
        while (i < tiles.size) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = dp(6)
                layoutParams = lp
            }
            row.addView(buildTileCard(tiles[i]))
            if (i + 1 < tiles.size) {
                row.addView(buildTileCard(tiles[i + 1]))
            } else {
                // Invisible filler so the lone tile stays left-aligned at half width.
                row.addView(View(ctx).apply {
                    val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                    lp.marginStart = dp(6)
                    layoutParams = lp
                })
            }
            stack.addView(row)
            i += 2
        }
        return stack
    }

    private fun buildTileCard(tile: Tile): View {
        val ctx = requireContext()
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(ctx, R.drawable.bg_oak_panel)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true
            isFocusable = true
            // Minimum height so 2-line and 1-line subtitles yield the same-height card.
            minimumHeight = dp(92)
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lp.marginStart = dp(6)
            lp.marginEnd = dp(6)
            layoutParams = lp
            setOnClickListener {
                try {
                    findNavController().navigate(tile.actionId)
                } catch (_: IllegalArgumentException) {
                    // Guard: missing nav action shouldn't crash the app.
                }
            }
        }

        card.addView(TextView(ctx).apply {
            text = tile.icon
            textSize = 22f
            gravity = Gravity.CENTER
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        card.addView(TextView(ctx).apply {
            text = tile.title
            textSize = 13f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            letterSpacing = 0.04f
            gravity = Gravity.CENTER
            includeFontPadding = false
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(4)
            layoutParams = lp
        })

        card.addView(TextView(ctx).apply {
            text = tile.subtitle
            textSize = 10f
            typeface = Typeface.SERIF
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            gravity = Gravity.CENTER
            includeFontPadding = false
            setLineSpacing(dp(1).toFloat(), 1f)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(2)
            layoutParams = lp
        })

        return card
    }

    private fun dp(value: Int): Int {
        val density = resources.displayMetrics.density
        return (value * density + 0.5f).toInt()
    }
}
