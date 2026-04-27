package com.cellomusic.app.ui.library.adapter

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.cellomusic.app.data.db.entity.FolderEntity
import com.cellomusic.app.data.db.entity.ScoreEntity
import com.cellomusic.app.databinding.ItemFolderRowBinding
import com.cellomusic.app.databinding.ItemScoreRowBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One adapter, two row types — folders first, then scores.  Lets the
 * library show a single mixed list while keeping each row's existing
 * visual treatment.
 *
 * Items are passed in pre-sorted: folders sorted by lower-cased name
 * (the DAO does this), then scores in their existing order
 * (most-recently-opened first).  The fragment composes the list from
 * the two underlying Flows on each emission.
 */
class LibraryAdapter(
    private val onScoreClick: (ScoreEntity) -> Unit,
    private val onScoreLongClick: (ScoreEntity) -> Unit,
    private val onFolderClick: (FolderEntity) -> Unit,
    private val onFolderLongClick: (FolderEntity) -> Unit,
    /** How many direct children (subfolders + scores) are in [folderId];
     *  used for the row's "6 items" badge.  May return 0 while the
     *  count is still being fetched. */
    private val childCountFor: (folderId: Long) -> Int
) : ListAdapter<LibraryItem, RecyclerView.ViewHolder>(DiffCallback) {

    companion object {
        private const val VT_FOLDER = 0
        private const val VT_SCORE  = 1
    }

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is LibraryItem.FolderRow -> VT_FOLDER
        is LibraryItem.ScoreRow  -> VT_SCORE
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VT_FOLDER -> FolderViewHolder(ItemFolderRowBinding.inflate(inflater, parent, false))
            VT_SCORE  -> ScoreViewHolder(ItemScoreRowBinding.inflate(inflater, parent, false))
            else      -> error("Unknown view type $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is LibraryItem.FolderRow -> (holder as FolderViewHolder).bind(item.folder)
            is LibraryItem.ScoreRow  -> (holder as ScoreViewHolder).bind(item.score)
        }
    }

    // ── Folder row ──────────────────────────────────────────────────────
    inner class FolderViewHolder(private val binding: ItemFolderRowBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(folder: FolderEntity) {
            binding.tvFolderName.text = folder.name
            val n = childCountFor(folder.id)
            binding.tvFolderMeta.text = when (n) {
                0 -> "empty"
                1 -> "1 item"
                else -> "$n items"
            }
            binding.root.setOnClickListener { onFolderClick(folder) }
            binding.root.setOnLongClickListener { onFolderLongClick(folder); true }
        }
    }

    // ── Score row (logic copied from the previous standalone ScoreAdapter) ──
    inner class ScoreViewHolder(private val binding: ItemScoreRowBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(entity: ScoreEntity) {
            binding.tvTitle.text = entity.title
            binding.tvComposer.text = entity.composer ?: ""
            binding.tvComposer.visibility = if (entity.composer.isNullOrBlank()) View.GONE else View.VISIBLE

            val measText = if (entity.measureCount > 0) "${entity.measureCount} meas." else ""
            val dateText = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                .format(Date(entity.dateAdded))
            binding.tvMeasures.text = measText
            binding.tvDate.text = if (measText.isNotEmpty()) "· $dateText" else dateText

            binding.ivFavorite.visibility = if (entity.isFavorite) View.VISIBLE else View.GONE
            binding.omrSpinner.visibility =
                if (entity.omrStatus == "PROCESSING") View.VISIBLE else View.GONE

            val (label, color) = badgeInfo(entity.sourceType)
            binding.tvTypeBadge.text = label
            val dp = binding.root.context.resources.displayMetrics.density
            val bg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 10f * dp
                setColor(color)
            }
            binding.tvTypeBadge.background = bg

            binding.root.setOnClickListener { onScoreClick(entity) }
            binding.root.setOnLongClickListener { onScoreLongClick(entity); true }
        }

        private fun badgeInfo(sourceType: String): Pair<String, Int> = when (sourceType) {
            "MUSICXML"          -> "XML"  to Color.parseColor("#1B5E20")
            "PDF_OMR", "PDF"    -> "PDF"  to Color.parseColor("#B71C1C")
            "JPEG_OMR", "PHOTO" -> "IMG"  to Color.parseColor("#4A148C")
            "MIDI"              -> "MID"  to Color.parseColor("#0D47A1")
            "MP3_TRANSCRIPTION" -> "♪"   to Color.parseColor("#E65100")
            else                -> "?"    to Color.parseColor("#37474F")
        }
    }

    // ── DiffUtil ────────────────────────────────────────────────────────
    object DiffCallback : DiffUtil.ItemCallback<LibraryItem>() {
        override fun areItemsTheSame(old: LibraryItem, new: LibraryItem): Boolean = when {
            old is LibraryItem.FolderRow && new is LibraryItem.FolderRow ->
                old.folder.id == new.folder.id
            old is LibraryItem.ScoreRow  && new is LibraryItem.ScoreRow  ->
                old.score.id == new.score.id
            else -> false
        }

        override fun areContentsTheSame(old: LibraryItem, new: LibraryItem): Boolean = old == new
    }
}

/** Sealed family of rows the library can show.  Folders come first in
 *  the list; scores follow.  Emitted as one flat `List<LibraryItem>`
 *  to the adapter so DiffUtil handles inserts/removes cleanly across
 *  both row types. */
sealed class LibraryItem {
    data class FolderRow(val folder: FolderEntity) : LibraryItem()
    data class ScoreRow(val score: ScoreEntity) : LibraryItem()
}
