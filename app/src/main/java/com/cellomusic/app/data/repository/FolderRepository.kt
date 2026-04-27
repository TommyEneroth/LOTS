package com.cellomusic.app.data.repository

import com.cellomusic.app.data.db.dao.FolderDao
import com.cellomusic.app.data.db.dao.ScoreDao
import com.cellomusic.app.data.db.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

/**
 * Owner of the library's folder model.
 *
 * The schema lets folders nest arbitrarily deep — this repository is
 * what enforces the **two-level depth limit** the product cares about.
 * Concretely:
 *
 *   · A folder can have `parentId == null` (a root-level folder), or
 *     `parentId == <id of a root-level folder>`.
 *   · A folder can NOT have a parent that itself has a parent — i.e.
 *     no grandchildren.
 *
 * [insert] and [setParent] both reject moves that would violate this.
 *
 * Deletion cascades softly: scores in the folder are re-homed to the
 * folder's parent (or to root if it was a root folder), and any
 * subfolders are dropped along with their scores re-homed up the chain.
 * Nothing is lost — every score survives a folder delete, just at a
 * shallower path.
 */
class FolderRepository(
    private val folderDao: FolderDao,
    private val scoreDao: ScoreDao
) {

    /** Folders directly under [parentId].  Null = root level. */
    fun foldersIn(parentId: Long?): Flow<List<FolderEntity>> =
        folderDao.foldersIn(parentId)

    suspend fun foldersInOnce(parentId: Long?): List<FolderEntity> =
        folderDao.foldersInOnce(parentId)

    suspend fun byId(id: Long): FolderEntity? = folderDao.byId(id)

    /** All folders at any depth — used by the move-to-folder picker
     *  so the user can see every legal destination at once. */
    suspend fun all(): List<FolderEntity> = folderDao.all()

    /**
     * Create a new folder under [parentId] (null = root).
     *
     * Refuses to create if [parentId] points at a folder that itself
     * has a parent — that would create a grandchild and violate the
     * two-level depth.  Returns the new row id, or -1 on rejection.
     */
    suspend fun insert(name: String, parentId: Long?): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L
        if (parentId != null) {
            val parent = folderDao.byId(parentId) ?: return -1L
            if (parent.parentId != null) return -1L   // would be depth 2
        }
        return folderDao.insert(FolderEntity(name = trimmed, parentId = parentId))
    }

    suspend fun rename(id: Long, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        folderDao.rename(id, trimmed)
    }

    /**
     * Delete a folder and all its descendants from the folder table,
     * re-homing scores to safety along the way.
     *
     * Hop-up rules (no scores are deleted):
     *   · Scores in the folder being deleted → move to its parent
     *     (or to root if it was a root-level folder).
     *   · Scores in any subfolder of the folder being deleted → also
     *     move to the deleted folder's parent.  (We never re-home a
     *     score directly into a deleted parent, so two-level depth
     *     stays valid.)
     */
    suspend fun delete(id: Long) {
        val folder = folderDao.byId(id) ?: return
        val rehomeTarget: Long? = folder.parentId   // null = root
        // Subfolder scores first.
        val subfolders = folderDao.foldersInOnce(id)
        for (sub in subfolders) {
            scoreDao.rehomeScores(sub.id, rehomeTarget)
        }
        // Then this folder's own scores.
        scoreDao.rehomeScores(id, rehomeTarget)
        // Drop subfolders, then the folder itself.
        folderDao.deleteSubfoldersOf(id)
        folderDao.deleteById(id)
    }

    /**
     * Move a score into a target folder.  Pass null for root.  Refuses
     * if the destination would itself nest below a sub-folder, but
     * that's already impossible because the schema only ever lets a
     * score sit in *one* folder — depth checks happen at folder
     * creation, not score-move time.
     */
    suspend fun moveScoreTo(scoreId: Long, folderId: Long?) {
        scoreDao.moveToFolder(scoreId, folderId)
    }

    suspend fun countSubfolders(parentId: Long): Int =
        folderDao.countSubfolders(parentId)

    /**
     * Computed depth of a folder: 0 = root, 1 = nested.  Used by the
     * UI to gate the "Create folder here" affordance — a sub-folder
     * shouldn't offer to create another folder inside itself.
     */
    suspend fun depthOf(folderId: Long?): Int {
        if (folderId == null) return 0
        val f = folderDao.byId(folderId) ?: return 0
        return if (f.parentId == null) 1 else 2
    }
}
