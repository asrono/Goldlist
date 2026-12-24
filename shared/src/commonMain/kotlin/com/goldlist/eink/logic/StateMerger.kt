package com.goldlist.eink.logic

import com.goldlist.eink.model.GoldlistList
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.model.LearnedEntry
import com.goldlist.eink.model.ListStatus
import com.goldlist.eink.model.Notebook
import kotlin.math.max

/**
 * Conflict-safe two-way merger for synchronizing [GoldlistState] across devices
 * (e.g. Bigme HiBreak Pro and Windows laptop) via a private GitHub Gist.
 *
 * Security invariant: device-local secrets ([geminiApiKey], [githubToken], [githubGistId], [autoSync])
 * are always preserved from [local] and never overwritten by [remote].
 */
object StateMerger {

    fun merge(local: GoldlistState, remote: GoldlistState): GoldlistState {
        // 1. Merge tombstones (keep latest deletion timestamp per ID)
        val mergedDeletions = mutableMapOf<String, Long>()
        mergedDeletions.putAll(local.deletedIds)
        remote.deletedIds.forEach { (id, ts) ->
            val existing = mergedDeletions[id]
            if (existing == null || ts > existing) {
                mergedDeletions[id] = ts
            }
        }

        // 2. Merge syncable settings (newer updatedAtMillis wins), always preserving local secrets
        val remoteSettingsNewer = remote.settings.updatedAtMillis > local.settings.updatedAtMillis
        val winningSyncSettings = if (remoteSettingsNewer) remote.settings else local.settings
        val mergedSettings = winningSyncSettings.copy(
            geminiApiKey = local.settings.geminiApiKey,
            githubToken = local.settings.githubToken,
            githubGistId = local.settings.githubGistId,
            autoSync = local.settings.autoSync
        )

        // 3. Merge notebooks (union distillationDays across devices)
        val notebooksById = linkedMapOf<String, Notebook>()
        (local.notebooks + remote.notebooks).forEach { nb ->
            val deletedAt = mergedDeletions[nb.id]
            if (deletedAt != null && deletedAt >= nb.updatedAtMillis) return@forEach
            val existing = notebooksById[nb.id]
            if (existing == null) {
                notebooksById[nb.id] = nb
            } else {
                val newer = if (nb.updatedAtMillis > existing.updatedAtMillis) nb else existing
                val older = if (newer === nb) existing else nb
                val notepadNewer = if (nb.notepadUpdatedAtMillis >= existing.notepadUpdatedAtMillis) nb else existing
                val notepadOlder = if (notepadNewer === nb) existing else nb
                val mergedNotepad = NotepadParser.mergeTexts(notepadNewer.notepadText, notepadOlder.notepadText)
                notebooksById[nb.id] = newer.copy(
                    distillationDays = older.distillationDays + newer.distillationDays,
                    notepadText = mergedNotepad,
                    notepadUpdatedAtMillis = max(nb.notepadUpdatedAtMillis, existing.notepadUpdatedAtMillis)
                )
            }
        }
        val activeNotebookIds = notebooksById.keys
        val mergedNotebooks = notebooksById.values.sortedBy { it.createdAtMillis }

        // 4. Merge lists
        val listsById = linkedMapOf<String, GoldlistList>()
        (local.lists + remote.lists).forEach { list ->
            if (list.notebookId !in activeNotebookIds) return@forEach
            val deletedAt = mergedDeletions[list.id]
            if (deletedAt != null && deletedAt >= list.updatedAtMillis) return@forEach

            val existing = listsById[list.id]
            if (existing == null) {
                listsById[list.id] = list
            } else {
                listsById[list.id] = mergeList(existing, list)
            }
        }
        val mergedLists = listsById.values.sortedWith(
            compareBy<GoldlistList> { it.createdAtMillis }.thenBy { it.number }.thenBy { it.stage }
        )

        // 5. Merge learned entries (union by id)
        val learnedById = linkedMapOf<String, LearnedEntry>()
        (local.learned + remote.learned).forEach { entry ->
            if (entry.notebookId !in activeNotebookIds) return@forEach
            if (entry.id in mergedDeletions) return@forEach
            if (entry.id !in learnedById) {
                learnedById[entry.id] = entry
            }
        }
        val mergedLearned = learnedById.values.sortedBy { it.learnedEpochDay }

        return GoldlistState(
            settings = mergedSettings,
            notebooks = mergedNotebooks,
            lists = mergedLists,
            learned = mergedLearned,
            deletedIds = mergedDeletions
        )
    }

    private fun mergeList(a: GoldlistList, b: GoldlistList): GoldlistList {
        val rankA = statusRank(a.status)
        val rankB = statusRank(b.status)

        // Lifecycle progression is monotonic: DRAFT -> RESTING -> COMPLETED
        if (rankA != rankB) {
            return if (rankA > rankB) a else b
        }

        val newer = if (b.updatedAtMillis > a.updatedAtMillis) b else a
        val older = if (newer === b) a else b

        // If both devices recorded partial distillation progress on the same RESTING list, union decisions
        return if (newer.status == ListStatus.RESTING) {
            newer.copy(
                pendingDecisions = older.pendingDecisions + newer.pendingDecisions,
                updatedAtMillis = max(a.updatedAtMillis, b.updatedAtMillis)
            )
        } else {
            newer
        }
    }

    private fun statusRank(status: ListStatus): Int = when (status) {
        ListStatus.DRAFT -> 0
        ListStatus.RESTING -> 1
        ListStatus.COMPLETED -> 2
    }
}
