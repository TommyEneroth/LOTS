package com.cellomusic.app.ui.plan

import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.cellomusic.app.R
import com.cellomusic.app.data.db.AppDatabase
import com.cellomusic.app.data.repository.PracticePlanRepository
import com.cellomusic.app.domain.plan.PracticeBlock
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

/**
 * Create or edit a user-authored practice plan.
 *
 * Nav arg `planId` (String?, nullable):
 *   · null / absent → create mode.  Editor starts with one empty block.
 *   · `"user_<n>"`  → edit mode.  Loads the existing plan and pre-fills
 *     every field; Save calls `repo.update` instead of `repo.insert`.
 *   · `"preset_…"` → editor refuses.  Presets are read-only so students
 *     can always get back to the shipped defaults; the list offers
 *     "Duplicate" on presets as the escape hatch.
 *
 * State model:
 *   · Name + description live directly on the bound EditTexts (scraped
 *     on Save).
 *   · Blocks live in a MutableList<BlockDraft> that tracks each row's
 *     current edit values.  The block-row UI is rebuilt on add/remove/
 *     reorder — cheap because the list is short and the views are
 *     simple LinearLayouts.
 *
 * Validation on Save: name non-blank, at least one block, every block
 * has a title and > 0 target minutes.  Failures surface as Toasts and
 * Save stays enabled so the student doesn't lose their work.
 */
class PracticePlanEditorFragment : Fragment() {

    /**
     * Mutable editor state for one block row.  Mirrors [PracticeBlock]
     * but with `var`s because the text/number fields change as the
     * student types.  Converted to an immutable PracticeBlock on Save.
     */
    private data class BlockDraft(
        var title: String = "",
        var hint: String = "",
        var category: String = CATEGORIES[0],
        var targetMinutes: Int = 3,
        var bpm: Int = 0
    )

    private lateinit var planRepo: PracticePlanRepository

    /** Id of the plan being edited, or null when creating. */
    private var editingPlanId: String? = null

    /** Scrollable dynamic list of block rows.  Source of truth on Save. */
    private val drafts = mutableListOf<BlockDraft>()

    // View refs — populated in onViewCreated.
    private lateinit var etName: EditText
    private lateinit var etDescription: EditText
    private lateinit var blocksContainer: LinearLayout
    private lateinit var tvTitle: TextView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return inflater.inflate(R.layout.fragment_practice_plan_editor, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        planRepo = PracticePlanRepository(
            AppDatabase.getInstance(requireContext().applicationContext).practicePlanDao()
        )

        etName = view.findViewById(R.id.et_plan_name)
        etDescription = view.findViewById(R.id.et_plan_description)
        blocksContainer = view.findViewById(R.id.blocks_container)
        tvTitle = view.findViewById(R.id.tv_editor_title)

        view.findViewById<MaterialButton>(R.id.btn_add_block).setOnClickListener {
            drafts.add(BlockDraft())
            renderBlocks()
        }
        view.findViewById<MaterialButton>(R.id.btn_cancel).setOnClickListener {
            findNavController().popBackStack()
        }
        view.findViewById<MaterialButton>(R.id.btn_save).setOnClickListener { savePlan() }

        // Decide create-vs-edit based on the nav arg.
        val incomingId = arguments?.getString("planId")
        if (incomingId.isNullOrEmpty()) {
            enterCreateMode()
        } else if (planRepo.isUserPlanId(incomingId)) {
            enterEditMode(incomingId)
        } else {
            // Someone tried to edit a shipped preset.  Bounce out with a
            // hint — duplicating a preset is the supported workflow.
            Toast.makeText(requireContext(),
                "Presets are read-only — duplicate to customise.",
                Toast.LENGTH_LONG).show()
            findNavController().popBackStack()
        }
    }

    // ── Modes ──────────────────────────────────────────────────────────

    private fun enterCreateMode() {
        editingPlanId = null
        tvTitle.text = "✦  NEW PLAN  ✦"
        if (drafts.isEmpty()) drafts.add(BlockDraft())
        renderBlocks()
    }

    private fun enterEditMode(planId: String) {
        editingPlanId = planId
        tvTitle.text = "✦  EDIT PLAN  ✦"
        viewLifecycleOwner.lifecycleScope.launch {
            val plan = planRepo.findById(planId)
            if (plan == null) {
                Toast.makeText(requireContext(), "Plan not found", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
                return@launch
            }
            etName.setText(plan.name)
            etDescription.setText(plan.description)
            drafts.clear()
            if (plan.blocks.isEmpty()) {
                drafts.add(BlockDraft())
            } else {
                plan.blocks.forEach { b ->
                    drafts.add(
                        BlockDraft(
                            title = b.title,
                            hint = b.hint,
                            category = if (b.category in CATEGORIES) b.category else CATEGORIES[0],
                            targetMinutes = b.targetMinutes.coerceAtLeast(1),
                            bpm = b.bpm.coerceAtLeast(0)
                        )
                    )
                }
            }
            renderBlocks()
        }
    }

    // ── Save ───────────────────────────────────────────────────────────

    private fun savePlan() {
        val name = etName.text?.toString()?.trim().orEmpty()
        val description = etDescription.text?.toString()?.trim().orEmpty()

        if (name.isBlank()) {
            Toast.makeText(requireContext(), "Give the plan a name first.", Toast.LENGTH_SHORT).show()
            etName.requestFocus()
            return
        }
        if (drafts.isEmpty()) {
            Toast.makeText(requireContext(), "Add at least one block.", Toast.LENGTH_SHORT).show()
            return
        }
        for ((idx, d) in drafts.withIndex()) {
            if (d.title.isBlank()) {
                Toast.makeText(requireContext(),
                    "Block ${idx + 1}: title is required.", Toast.LENGTH_SHORT).show()
                return
            }
            if (d.targetMinutes <= 0) {
                Toast.makeText(requireContext(),
                    "Block ${idx + 1}: minutes must be > 0.", Toast.LENGTH_SHORT).show()
                return
            }
        }

        val blocks = drafts.map { d ->
            PracticeBlock(
                title = d.title.trim(),
                hint = d.hint.trim(),
                category = d.category,
                targetMinutes = d.targetMinutes,
                bpm = d.bpm.coerceAtLeast(0)
            )
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val editing = editingPlanId
            if (editing == null) {
                planRepo.insert(name, description, blocks)
                Toast.makeText(requireContext(), "Plan saved.", Toast.LENGTH_SHORT).show()
            } else {
                val ok = planRepo.update(editing, name, description, blocks)
                Toast.makeText(requireContext(),
                    if (ok) "Plan updated." else "Couldn't save — plan missing.",
                    Toast.LENGTH_SHORT).show()
            }
            findNavController().popBackStack()
        }
    }

    // ── Block rows ─────────────────────────────────────────────────────

    /**
     * Rebuild the block-row UI from [drafts].  Called on add/remove/
     * reorder.  Text changes bind directly into the BlockDraft via
     * TextWatchers, so re-renders don't lose in-progress edits unless
     * the containing row is removed.
     */
    private fun renderBlocks() {
        blocksContainer.removeAllViews()
        for (idx in drafts.indices) {
            blocksContainer.addView(buildBlockCard(idx))
        }
    }

    private fun buildBlockCard(index: Int): View {
        val ctx = requireContext()
        val draft = drafts[index]

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(ctx, R.drawable.bg_oak_panel)
            setPadding(dp(12), dp(10), dp(12), dp(12))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(8)
            layoutParams = lp
        }

        // Top row: "BLOCK n" label on the left, small up/down/delete on the right.
        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            layoutParams = lp
        }
        topRow.addView(TextView(ctx).apply {
            text = "BLOCK ${index + 1}"
            textSize = 11f
            setTypeface(Typeface.SERIF, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            letterSpacing = 0.18f
            val lp = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            layoutParams = lp
        })
        // Up / Down / Delete — compact emoji-style buttons.
        topRow.addView(iconLinkButton("▲") {
            if (index > 0) {
                val tmp = drafts[index]; drafts[index] = drafts[index - 1]; drafts[index - 1] = tmp
                renderBlocks()
            }
        })
        topRow.addView(iconLinkButton("▼") {
            if (index < drafts.size - 1) {
                val tmp = drafts[index]; drafts[index] = drafts[index + 1]; drafts[index + 1] = tmp
                renderBlocks()
            }
        })
        topRow.addView(iconLinkButton("✕") {
            drafts.removeAt(index)
            if (drafts.isEmpty()) drafts.add(BlockDraft())
            renderBlocks()
        })
        card.addView(topRow)

        // Title
        card.addView(fieldLabel("Title"))
        card.addView(plainEditText(
            current = draft.title,
            hint = "e.g., Long Tones",
            singleLine = true,
            capSentences = true,
            onChange = { draft.title = it }
        ))

        // Hint
        card.addView(fieldLabel("Hint (optional)"))
        card.addView(plainEditText(
            current = draft.hint,
            hint = "e.g., Whole bows on open D. Steady sound.",
            singleLine = false,
            capSentences = true,
            onChange = { draft.hint = it }
        ))

        // Minutes + BPM side-by-side.
        val minutesBpm = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(6)
            layoutParams = lp
        }
        minutesBpm.addView(numberField(
            label = "Minutes",
            current = draft.targetMinutes.toString(),
            hint = "3",
            onChange = { draft.targetMinutes = it.toIntOrNull()?.coerceAtLeast(0) ?: 0 },
            weight = 1f,
            endMargin = dp(6)
        ))
        minutesBpm.addView(numberField(
            label = "BPM (0 = off)",
            current = if (draft.bpm > 0) draft.bpm.toString() else "",
            hint = "0",
            onChange = { draft.bpm = it.toIntOrNull()?.coerceIn(0, 300) ?: 0 },
            weight = 1f,
            startMargin = dp(6)
        ))
        card.addView(minutesBpm)

        // Category — Spinner lets users pick from the shared category
        // list so each block's journal row slots into the same analytics.
        card.addView(fieldLabel("Category"))
        card.addView(categorySpinner(draft))

        return card
    }

    // ── Field helpers ──────────────────────────────────────────────────

    private fun fieldLabel(text: String): TextView {
        val ctx = requireContext()
        return TextView(ctx).apply {
            this.text = text
            textSize = 10f
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            typeface = Typeface.SERIF
            letterSpacing = 0.08f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(6)
            layoutParams = lp
        }
    }

    private fun plainEditText(
        current: String,
        hint: String,
        singleLine: Boolean,
        capSentences: Boolean,
        onChange: (String) -> Unit
    ): EditText {
        val ctx = requireContext()
        return EditText(ctx).apply {
            setText(current)
            this.hint = hint
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory))
            setHintTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            textSize = 14f
            typeface = Typeface.SERIF
            setPadding(dp(4), dp(4), dp(4), dp(4))
            var inputFlags = InputType.TYPE_CLASS_TEXT
            if (capSentences) inputFlags = inputFlags or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            if (!singleLine) inputFlags = inputFlags or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            inputType = inputFlags
            isSingleLine = singleLine
            if (singleLine) filters = arrayOf(InputFilter.LengthFilter(60))
            setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { onChange(s?.toString().orEmpty()) }
            })
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            layoutParams = lp
        }
    }

    private fun numberField(
        label: String,
        current: String,
        hint: String,
        onChange: (String) -> Unit,
        weight: Float,
        startMargin: Int = 0,
        endMargin: Int = 0
    ): View {
        val ctx = requireContext()
        val wrap = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
            lp.marginStart = startMargin
            lp.marginEnd = endMargin
            layoutParams = lp
        }
        wrap.addView(fieldLabel(label))
        wrap.addView(EditText(ctx).apply {
            setText(current)
            this.hint = hint
            setTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory))
            setHintTextColor(ContextCompat.getColor(ctx, R.color.aged_ivory_dim))
            textSize = 16f
            typeface = Typeface.SERIF
            inputType = InputType.TYPE_CLASS_NUMBER
            isSingleLine = true
            filters = arrayOf(InputFilter.LengthFilter(4))
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO)
            addTextChangedListener { s -> onChange(s?.toString().orEmpty()) }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            layoutParams = lp
        })
        return wrap
    }

    private fun categorySpinner(draft: BlockDraft): Spinner {
        val ctx = requireContext()
        return Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, CATEGORIES)
            setSelection(CATEGORIES.indexOf(draft.category).coerceAtLeast(0))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: android.widget.AdapterView<*>, v: View?, pos: Int, id: Long) {
                    draft.category = CATEGORIES[pos]
                }
                override fun onNothingSelected(p: android.widget.AdapterView<*>) {}
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(2)
            layoutParams = lp
        }
    }

    /** Compact gold-text glyph button used for the row reorder + delete controls. */
    private fun iconLinkButton(glyph: String, onClick: () -> Unit): TextView {
        val ctx = requireContext()
        return TextView(ctx).apply {
            text = glyph
            textSize = 16f
            setTextColor(ContextCompat.getColor(ctx, R.color.antique_gold))
            setPadding(dp(10), dp(4), dp(10), dp(4))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun dp(value: Int): Int {
        val density = resources.displayMetrics.density
        return (value * density + 0.5f).toInt()
    }

    companion object {
        /**
         * Canonical category list — must match the strings used by the
         * Journal and PresetPlans so every per-category analytic rolls
         * up consistently across the app.
         */
        private val CATEGORIES = listOf(
            "GENERAL",
            "SCALES",
            "INTONATION",
            "BOW_TECHNIQUE",
            "VIBRATO",
            "MEMORIZATION",
            "SIGHT_READING"
        )
    }
}
