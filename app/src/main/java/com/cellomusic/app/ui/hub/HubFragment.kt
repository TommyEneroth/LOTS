package com.cellomusic.app.ui.hub

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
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
                        R.id.action_hub_to_drone)
                )
            ),
            Section(
                header = "COACH",
                tiles = listOf(
                    Tile("🎻", "Bow Coach", "Live bow-pressure feedback",
                        R.id.action_hub_to_bow_coach),
                    Tile("📊", "dB Meter", "Monitor practice volume",
                        R.id.action_hub_to_decibel)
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
        for (section in sections) {
            container.addView(buildSectionHeader(section.header))
            container.addView(buildTileGrid(section.tiles))
        }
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
