package com.cellomusic.app.ui.hub

import android.graphics.Typeface
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Landing page shown post-splash.  Acts as the central directory for
 * every feature in the app: picking any tile navigates directly, so
 * individual feature screens don't need to advertise sibling tools.
 *
 * Visual language is "concert programme":
 *   · Magazine-style masthead — italic serif title, all-caps tagline,
 *     contextual greeting + date line.
 *   · Sections introduced by an italic serif label sandwiched between
 *     two short gold rules (— Practice —).
 *   · Compact horizontal tiles: a 24dp gold line pictogram on the left,
 *     bold serif title and italic subtitle stacked on the right.
 *   · Resume-last-practice card carries a left gold accent bar so it
 *     reads as "current item" rather than another tile.
 *
 * All tile content is declarative: adding a feature is one line in
 * [sections].
 */
class HubFragment : Fragment() {

    private data class Tile(
        @param:DrawableRes val icon: Int,
        val title: String,
        val subtitle: String,
        @param:IdRes val actionId: Int
    )

    private data class Section(
        val header: String,
        val tiles: List<Tile>
    )

    /**
     * Single source of truth for the hub menu.  Order = user-facing
     * order; categories steer discoverability.
     */
    private val sections: List<Section> by lazy {
        listOf(
            Section(
                header = "Practice",
                tiles = listOf(
                    Tile(R.drawable.ic_hub_library,    "Library",        "open a score",
                        R.id.action_hub_to_library),
                    Tile(R.drawable.ic_hub_scale,      "Scale Trainer",  "guided drills",
                        R.id.action_hub_to_scale_trainer),
                    Tile(R.drawable.ic_hub_plans,      "Practice Plans", "warm-ups & routines",
                        R.id.action_hub_to_plan_list),
                    Tile(R.drawable.ic_hub_journal,    "Journal",        "log & review sessions",
                        R.id.action_hub_to_journal)
                )
            ),
            Section(
                header = "Tools",
                tiles = listOf(
                    Tile(R.drawable.ic_hub_metronome,  "Metronome",      "tap tempo & clicks",
                        R.id.action_hub_to_metronome),
                    Tile(R.drawable.ic_hub_tuner,      "Tuner",          "check intonation",
                        R.id.action_hub_to_tuner),
                    Tile(R.drawable.ic_hub_drone,      "Drone",          "sustained reference pitch",
                        R.id.action_hub_to_drone),
                    Tile(R.drawable.ic_hub_decibel,    "dB Meter",       "monitor practice volume",
                        R.id.action_hub_to_decibel)
                )
            ),
            Section(
                header = "Coach",
                tiles = listOf(
                    Tile(R.drawable.ic_hub_bow,        "Bow Coach",         "live bow-pressure feedback",
                        R.id.action_hub_to_bow_coach),
                    Tile(R.drawable.ic_hub_vibrato,    "Vibrato Trainer",   "pulse & width drills",
                        R.id.action_hub_to_vibrato),
                    Tile(R.drawable.ic_hub_intonation, "Intonation Review", "score-aligned tuning",
                        R.id.action_hub_to_intonation)
                )
            ),
            Section(
                header = "Configuration",
                tiles = listOf(
                    Tile(R.drawable.ic_hub_settings,   "Settings",       "preferences & export",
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

        // Date line — formatted upfront, always renders even if the
        // greeting helper is still computing.
        view.findViewById<TextView>(R.id.tv_date).text = formatDateLine()

        // Initial greeting uses zero-context (time of day only); the
        // collector below upgrades to the personalised version once the
        // journal + gamification flows have emitted.
        view.findViewById<TextView>(R.id.tv_greeting).text =
            HubGreeting.greet(HubGreeting.nowContext())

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
        observeContextualGreeting(view.findViewById(R.id.tv_greeting))
    }

    // ── Date line ──────────────────────────────────────────────────────
    /** "SATURDAY · APRIL 26, 2026". */
    private fun formatDateLine(): String {
        val fmt = SimpleDateFormat("EEEE · MMMM d, yyyy", Locale.getDefault())
        return fmt.format(System.currentTimeMillis()).uppercase(Locale.getDefault())
    }

    // ── Personalised greeting ──────────────────────────────────────────
    //
    // Pulls a [HubGreeting.Context] out of the journal + gamification repos
    // and replaces the time-of-day fallback with something contextual.
    // Off the critical path — the screen renders immediately with the
    // simple greeting and upgrades when this completes.
    private fun observeContextualGreeting(greetingView: TextView) {
        viewLifecycleOwner.lifecycleScope.launch {
            val ctx = withContext(Dispatchers.IO) { buildGreetingContext() }
            greetingView.text = HubGreeting.greet(ctx)
        }
    }

    private suspend fun buildGreetingContext(): HubGreeting.Context {
        val app = requireContext().applicationContext
        val db = AppDatabase.getInstance(app)
        val sessionDao = db.practiceSessionDao()
        val gamificationDao = db.gamificationDao()

        // Single-row read of the gamification profile.  Note: this is
        // the DAO method, not the repository — the repo wraps it but
        // we don't need any of the wrapper's Flow plumbing here.
        val profile = gamificationDao.getProfileSync()

        // Sessions in the last 7 days = "this week" for greeting purposes
        // (a calendar-week view would land flat each Monday; rolling
        // 7-day matches how players actually feel about their week).
        val now = System.currentTimeMillis()
        val weekAgo = now - 7L * 86_400_000L
        val sessionsThisWeek = sessionDao.countSessionsInRange(weekAgo, now)

        // Most-recent session — `getRecent(1)` returns a Flow; collect
        // the first emission so we don't keep an active subscription
        // open after the greeting renders.
        val mostRecent = sessionDao.getRecent(1).first().firstOrNull()

        val daysSinceLastPractice: Int? = mostRecent?.let {
            ((now - it.timestampMs) / 86_400_000L).toInt()
        }
        val minutesSinceLastSession: Long? = mostRecent?.let {
            (now - it.timestampMs) / 60_000L
        }

        return HubGreeting.nowContext(
            streakDays              = profile?.currentStreakDays ?: 0,
            daysSinceLastPractice   = daysSinceLastPractice,
            minutesSinceLastSession = minutesSinceLastSession,
            sessionsThisWeek        = sessionsThisWeek,
            lastSessionPiece        = mostRecent?.pieceName?.takeIf { it.isNotBlank() }
        )
    }

    // ── "Resume last practice" row ──────────────────────────────────────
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
     * "Resume last practice" card.  Visually distinct from the regular
     * tiles via a left gold accent bar — reads as "current item" rather
     * than "yet another menu entry".
     */
    private fun buildResumeCard(
        session: PracticeSessionEntity,
        scoreDao: com.cellomusic.app.data.db.dao.ScoreDao
    ): View {
        val ctx = requireContext()

        val outer = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ContextCompat.getDrawable(ctx, R.drawable.bg_hub_tile)
            isClickable = true
            isFocusable = true
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.bottomMargin = dp(8)
            layoutParams = lp
            setOnClickListener {
                viewLifecycleOwner.lifecycleScope.launch {
                    navigateToResumeTarget(session, scoreDao)
                }
            }
        }

        // Left gold accent bar — 3dp wide, full card height.
        outer.addView(View(ctx).apply {
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            layoutParams = LinearLayout.LayoutParams(dp(3), LinearLayout.LayoutParams.MATCH_PARENT)
        })

        // Renamed from `text` because Kotlin's apply-block scope resolves
        // a captured local `val text` ahead of the receiver's `text`
        // property — assigning `text = "…"` inside a TextView.apply
        // block then errors with "val cannot be reassigned".
        val textColumn = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }

        textColumn.addView(TextView(ctx).apply {
            text = "↻  CONTINUE WHERE YOU LEFT OFF"
            textSize = 9f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            letterSpacing = 0.24f
            includeFontPadding = false
        })

        textColumn.addView(TextView(ctx).apply {
            text = session.pieceName.ifBlank { "Last session" }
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

        val relative = DateUtils.getRelativeTimeSpanString(
            session.timestampMs,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
        )
        textColumn.addView(TextView(ctx).apply {
            text = "$relative  ·  ${session.durationMin} min"
            textSize = 11f
            setTypeface(Typeface.SERIF, Typeface.ITALIC)
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            includeFontPadding = false
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(1)
            layoutParams = lp
        })

        outer.addView(textColumn)
        return outer
    }

    private suspend fun navigateToResumeTarget(
        session: PracticeSessionEntity,
        scoreDao: com.cellomusic.app.data.db.dao.ScoreDao
    ) {
        val nav = findNavController()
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
        try { nav.navigate(R.id.action_hub_to_journal) }
        catch (_: IllegalArgumentException) { /* stale nav */ }
    }

    // ── Section header — italic serif "— Practice —" ────────────────
    //
    // The decorative dashes do the visual lifting (they read as a
    // section break in printed programmes), so the label itself stays
    // unobtrusive italic serif rather than hard caps.
    private fun buildSectionHeader(label: String): View {
        val ctx = requireContext()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(14)
            lp.bottomMargin = dp(6)
            layoutParams = lp
        }
        container.addView(makeRule())
        container.addView(TextView(ctx).apply {
            text = "—  $label  —"
            textSize = 13f
            setTypeface(Typeface.SERIF, Typeface.ITALIC)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            setPadding(dp(8), 0, dp(8), 0)
        })
        container.addView(makeRule())
        return container
    }

    private fun makeRule(): View {
        val ctx = requireContext()
        return View(ctx).apply {
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.antique_gold_dim))
            layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f)
        }
    }

    /**
     * Two-column grid of compact tiles.  An odd last tile gets a dummy
     * spacer on the right so widths stay consistent across rows.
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

    /**
     * Compact horizontal tile.  Layout:
     *
     *   ┌─────────────────────────────┐
     *   │ [icon] Title                │
     *   │        italic subtitle      │
     *   └─────────────────────────────┘
     */
    private fun buildTileCard(tile: Tile): View {
        val ctx = requireContext()

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ContextCompat.getDrawable(ctx, R.drawable.bg_hub_tile)
            setPadding(dp(10), dp(10), dp(8), dp(10))
            isClickable = true
            isFocusable = true
            // Min height keeps 1- and 2-line subtitles producing the
            // same card height across the row.
            minimumHeight = dp(64)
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

        // Pictogram on the left — 26dp tinted gold from the vector
        // drawable's own tint attribute.
        card.addView(ImageView(ctx).apply {
            setImageResource(tile.icon)
            val size = dp(26)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = dp(10)
            }
        })

        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
        }

        textCol.addView(TextView(ctx).apply {
            text = tile.title
            textSize = 13f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })

        textCol.addView(TextView(ctx).apply {
            text = tile.subtitle
            textSize = 10f
            setTypeface(Typeface.SERIF, Typeface.ITALIC)
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            includeFontPadding = false
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(2)
            layoutParams = lp
        })

        card.addView(textCol)
        return card
    }

    private fun dp(value: Int): Int {
        val density = resources.displayMetrics.density
        return (value * density + 0.5f).toInt()
    }
}
