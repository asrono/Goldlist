package com.goldlist.eink.logic

import com.goldlist.eink.model.AppLanguage
import com.goldlist.eink.model.AppSettings
import com.goldlist.eink.model.DayAgendaSection
import com.goldlist.eink.model.DayBucketKind
import com.goldlist.eink.model.DayCellStatus
import com.goldlist.eink.model.DistillationResult
import com.goldlist.eink.model.GoldlistCard
import com.goldlist.eink.model.GoldlistList
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.model.LearnedEntry
import com.goldlist.eink.model.ListStatus
import com.goldlist.eink.model.MatrixDayCell
import com.goldlist.eink.model.Notebook
import com.goldlist.eink.model.StageTaskGroup
import com.goldlist.eink.platform.currentEpochDay
import com.goldlist.eink.platform.currentTimeMillis
import com.goldlist.eink.platform.formatShortDate
import kotlin.math.max

object GoldlistEngine {

    fun todayEpochDay(): Long = currentEpochDay()

    /**
     * ISO-8601 day of week: 1 = Monday .. 7 = Sunday.
     * Epoch day 0 (1970-01-01) was Thursday (4).
     */
    fun dayOfWeekIso(epochDay: Long): Int =
        ((((epochDay + 3L) % 7L) + 7L) % 7L).toInt() + 1

    /**
     * ISO-8601 week number of the year (1..53) for the week containing [epochDay].
     */
    fun isoWeekOfYear(epochDay: Long): Int {
        val dow = dayOfWeekIso(epochDay) // 1=Mon..7=Sun
        val thursday = epochDay + (4 - dow).toLong()
        val isoYear = civilYearFromEpochDay(thursday)
        val jan1 = epochDayFromJan1(isoYear)
        return ((thursday - jan1) / 7L).toInt() + 1
    }

    private fun floorDivPos(a: Long, b: Long): Long =
        if (a >= 0L) a / b else (a - b + 1L) / b

    private fun civilYearFromEpochDay(epochDay: Long): Int {
        val z = epochDay + 719468L
        val era = floorDivPos(z, 146097L)
        val doe = (z - era * 146097L).toInt()
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era.toInt() * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val month = mp + if (mp < 10) 3 else -9
        return y + if (month <= 2) 1 else 0
    }

    private fun epochDayFromJan1(year: Int): Long {
        val yAdj = year - 1L
        val era = floorDivPos(yAdj, 400L)
        val yoe = yAdj - era * 400L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + 306L
        return era * 146097L + doe - 719468L
    }

    fun isStudyDay(epochDay: Long, studyDays: Set<Int>): Boolean {
        val active = studyDays.ifEmpty { setOf(1, 2, 3, 4, 5, 6, 7) }
        return dayOfWeekIso(epochDay) in active
    }

    /**
     * Advances [epochDay] to the earliest day >= [epochDay] that is an active study day.
     */
    fun snapToStudyDay(epochDay: Long, studyDays: Set<Int>): Long {
        val active = studyDays.ifEmpty { setOf(1, 2, 3, 4, 5, 6, 7) }
        var day = epochDay
        for (i in 0 until 7) {
            if (dayOfWeekIso(day) in active) return day
            day++
        }
        return epochDay
    }

    fun countMissedStudyDays(
        fromExclusive: Long,
        toExclusive: Long,
        studyDays: Set<Int>
    ): Int {
        if (toExclusive <= fromExclusive + 1L) return 0
        var count = 0
        var d = fromExclusive + 1L
        while (d < toExclusive) {
            if (isStudyDay(d, studyDays)) count++
            d++
        }
        return count
    }

    fun firstMissedStudyDayAfter(epochDay: Long, studyDays: Set<Int>): Long =
        snapToStudyDay(epochDay + 1L, studyDays)

    fun formatListName(
        dateEpochDay: Long,
        sameDayIndex: Int,
        language: AppLanguage,
        todayEpochDay: Long = todayEpochDay()
    ): String {
        val base = formatShortDate(dateEpochDay, language, todayEpochDay)
        return if (sameDayIndex > 1) "$base ($sameDayIndex)" else base
    }

    fun formatListName(
        list: GoldlistList,
        language: AppLanguage,
        todayEpochDay: Long = todayEpochDay()
    ): String = formatListName(list.dateEpochDay, list.sameDayIndex, language, todayEpochDay)

    fun effectiveDueEpochDay(list: GoldlistList, waitDays: Int): Long =
        list.dueEpochDay ?: ((list.sealedEpochDay ?: list.scheduleAnchorEpochDay) + waitDays)

    fun minCatchUpRestDays(settings: AppSettings): Int =
        max(0, settings.waitDays - settings.maxMissedDays)

    fun daysRemaining(
        list: GoldlistList,
        waitDays: Int,
        todayEpochDay: Long = todayEpochDay()
    ): Int {
        if (list.status != ListStatus.RESTING) return 0
        return max(0, (effectiveDueEpochDay(list, waitDays) - todayEpochDay).toInt())
    }

    fun isNaturallyReady(
        list: GoldlistList,
        waitDays: Int,
        todayEpochDay: Long = todayEpochDay()
    ): Boolean {
        if (list.status != ListStatus.RESTING || list.cards.isEmpty()) return false
        return todayEpochDay >= effectiveDueEpochDay(list, waitDays)
    }

    fun isReadyToDistill(
        list: GoldlistList,
        settings: AppSettings,
        todayEpochDay: Long = todayEpochDay(),
        notebookPaused: Boolean = false
    ): Boolean {
        if (notebookPaused) return false
        if (list.status != ListStatus.RESTING || list.cards.isEmpty()) return false
        return settings.allowEarlyDistillation || isNaturallyReady(list, settings.waitDays, todayEpochDay)
    }

    fun shouldAutoPause(
        notebook: Notebook,
        settings: AppSettings,
        todayEpochDay: Long = todayEpochDay()
    ): Boolean {
        if (notebook.pausedSinceEpochDay != null) return false
        val lastAct = notebook.lastActivityEpochDay ?: return false
        val missedStudyDays = countMissedStudyDays(lastAct, todayEpochDay, settings.studyDays)
        return missedStudyDays > settings.maxMissedDays
    }

    fun effectivePausedSince(
        notebook: Notebook,
        settings: AppSettings,
        todayEpochDay: Long = todayEpochDay()
    ): Long? =
        notebook.pausedSinceEpochDay
            ?: if (shouldAutoPause(notebook, settings, todayEpochDay)) {
                firstMissedStudyDayAfter(notebook.lastActivityEpochDay!!, settings.studyDays)
            } else {
                null
            }

    fun isNotebookPaused(
        notebook: Notebook,
        settings: AppSettings,
        todayEpochDay: Long = todayEpochDay()
    ): Boolean = effectivePausedSince(notebook, settings, todayEpochDay) != null

    fun pausedDurationDays(
        notebook: Notebook,
        settings: AppSettings,
        todayEpochDay: Long = todayEpochDay()
    ): Int {
        val since = effectivePausedSince(notebook, settings, todayEpochDay) ?: return 0
        return max(0, (todayEpochDay - since).toInt())
    }

    fun applyAutoPauses(
        state: GoldlistState,
        todayEpochDay: Long = todayEpochDay(),
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState {
        var changed = false
        val updatedNotebooks = state.notebooks.map { nb ->
            if (shouldAutoPause(nb, state.settings, todayEpochDay)) {
                changed = true
                nb.copy(
                    pausedSinceEpochDay = firstMissedStudyDayAfter(nb.lastActivityEpochDay!!, state.settings.studyDays),
                    updatedAtMillis = nowMillis
                )
            } else {
                nb
            }
        }
        return if (changed) state.copy(notebooks = updatedNotebooks) else state
    }

    fun pauseNotebook(
        state: GoldlistState,
        notebookId: String,
        todayEpochDay: Long = todayEpochDay(),
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState =
        state.copy(
            notebooks = state.notebooks.map { nb ->
                if (nb.id == notebookId && nb.pausedSinceEpochDay == null) {
                    nb.copy(
                        pausedSinceEpochDay = todayEpochDay,
                        updatedAtMillis = nowMillis
                    )
                } else {
                    nb
                }
            }
        )

    fun resumeNotebook(
        state: GoldlistState,
        notebookId: String,
        todayEpochDay: Long = todayEpochDay(),
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState {
        val nb = state.notebooks.firstOrNull { it.id == notebookId } ?: return state
        val pausedSince = effectivePausedSince(nb, state.settings, todayEpochDay) ?: return state
        val shiftDays = max(0L, todayEpochDay - pausedSince)

        val updatedNotebooks = state.notebooks.map { existing ->
            if (existing.id == notebookId) {
                existing.copy(
                    pausedSinceEpochDay = null,
                    lastActivityEpochDay = todayEpochDay,
                    lastHeadlistEpochDay = todayEpochDay - 1L,
                    updatedAtMillis = nowMillis
                )
            } else {
                existing
            }
        }

        val updatedLists = state.lists.map { list ->
            if (list.notebookId != notebookId) {
                list
            } else {
                when (list.status) {
                    ListStatus.RESTING -> {
                        val oldDue = effectiveDueEpochDay(list, state.settings.waitDays)
                        val shiftedDue = snapToStudyDay(oldDue + shiftDays, state.settings.studyDays)
                        list.copy(
                            dueEpochDay = shiftedDue,
                            scheduleAnchorEpochDay = list.scheduleAnchorEpochDay + shiftDays,
                            updatedAtMillis = nowMillis
                        )
                    }
                    ListStatus.DRAFT -> {
                        list.copy(
                            dateEpochDay = todayEpochDay,
                            sameDayIndex = 1,
                            scheduleAnchorEpochDay = todayEpochDay,
                            updatedAtMillis = nowMillis
                        )
                    }
                    ListStatus.COMPLETED -> list
                }
            }
        }

        return state.copy(
            notebooks = updatedNotebooks,
            lists = updatedLists
        )
    }

    /**
     * Returns missed STUDY days before [todayEpochDay] (at most [maxMissedDays], oldest first).
     * Non-study days (e.g. Saturday/Sunday when disabled) are skipped cleanly.
     */
    fun missedHeadlistDates(
        state: GoldlistState,
        notebookId: String,
        todayEpochDay: Long = todayEpochDay()
    ): List<Long> {
        val nb = state.notebooks.firstOrNull { it.id == notebookId } ?: return emptyList()
        if (isNotebookPaused(nb, state.settings, todayEpochDay)) return emptyList()
        val lastHeadlist = nb.lastHeadlistEpochDay ?: return emptyList()
        if (lastHeadlist >= todayEpochDay - 1L) return emptyList()
        if (state.settings.maxMissedDays <= 0) return emptyList()

        val sealedHeadlistDays = state.lists
            .filter { it.notebookId == notebookId && it.stage == 0 && it.status != ListStatus.DRAFT }
            .map { it.dateEpochDay }
            .toSet()

        val missed = mutableListOf<Long>()
        var d = lastHeadlist + 1L
        while (d < todayEpochDay) {
            if (isStudyDay(d, state.settings.studyDays) && d !in sealedHeadlistDays) {
                missed.add(d)
            }
            d++
        }
        return missed.takeLast(state.settings.maxMissedDays)
    }

    fun nextHeadlistDate(
        state: GoldlistState,
        notebookId: String,
        todayEpochDay: Long = todayEpochDay()
    ): Long = missedHeadlistDates(state, notebookId, todayEpochDay).firstOrNull() ?: todayEpochDay

    /**
     * Groups all notebook tasks into clear day-by-day sections:
     * 1. MISSED days (oldest first) — each missed day with an uncreated Headlist or overdue distillations
     * 2. TODAY — always included when active, separating NEW LIST and each distillation stage (D1, D2, ...)
     * 3. UPCOMING days (chronological) — future days with resting distillations AND/OR study days
     *    within [AppSettings.maxAdvanceDays] where the learner can prepare a Headlist in advance
     */
    fun buildDayAgenda(
        state: GoldlistState,
        notebookId: String,
        todayEpochDay: Long = todayEpochDay()
    ): List<DayAgendaSection> {
        val nb = state.notebooks.firstOrNull { it.id == notebookId } ?: return emptyList()
        val isPaused = isNotebookPaused(nb, state.settings, todayEpochDay)
        val nbLists = state.lists.filter { it.notebookId == notebookId }

        val draftsByDay = nbLists
            .filter { it.status == ListStatus.DRAFT }
            .associateBy { it.dateEpochDay }

        val sealedHeadlistDays = nbLists
            .filter { it.stage == 0 && it.status != ListStatus.DRAFT }
            .map { it.dateEpochDay }
            .toSet()

        val restingByDueDay = nbLists
            .filter { it.status == ListStatus.RESTING && it.cards.isNotEmpty() }
            .groupBy { effectiveDueEpochDay(it, state.settings.waitDays) }

        val missedHeadlistSet = missedHeadlistDates(state, notebookId, todayEpochDay).toSet()

        val advanceStudyDays: Set<Long> = if (!isPaused && state.settings.maxAdvanceDays > 0) {
            (1..state.settings.maxAdvanceDays)
                .map { todayEpochDay + it.toLong() }
                .filter { isStudyDay(it, state.settings.studyDays) }
                .toSet()
        } else {
            emptySet()
        }

        fun buildStageGroups(dayLists: List<GoldlistList>): List<StageTaskGroup> =
            dayLists
                .groupBy { it.stage }
                .toSortedMap()
                .map { (stage, lists) ->
                    val isFinal = stage >= state.settings.maxDistillations
                    val labelNum = if (isFinal) stage else stage + 1
                    StageTaskGroup(
                        stageLabelNumber = labelNum,
                        isFinalCheck = isFinal,
                        lists = lists.sortedBy { it.dateEpochDay }
                    )
                }

        val sections = mutableListOf<DayAgendaSection>()

        // 1. MISSED days (< today)
        if (!isPaused) {
            val missedDays = buildSet {
                addAll(missedHeadlistSet)
                restingByDueDay.keys.filter { it < todayEpochDay }.forEach { add(it) }
                draftsByDay.keys.filter { it < todayEpochDay }.forEach { add(it) }
            }.sorted()

            missedDays.forEach { day ->
                val dayResting = restingByDueDay[day].orEmpty()
                val draft = draftsByDay[day]
                val completedHeadlist = day in sealedHeadlistDays
                val needsHeadlist = !completedHeadlist && (day in missedHeadlistSet || draft != null)
                if (needsHeadlist || dayResting.isNotEmpty()) {
                    sections.add(
                        DayAgendaSection(
                            epochDay = day,
                            kind = DayBucketKind.MISSED,
                            isRestDay = !isStudyDay(day, state.settings.studyDays),
                            needsNewHeadlist = needsHeadlist,
                            headlistCompleted = completedHeadlist,
                            existingDraft = draft,
                            stageGroups = buildStageGroups(dayResting)
                        )
                    )
                }
            }

            // 2. TODAY
            val todayResting = restingByDueDay[todayEpochDay].orEmpty()
            val todayDraft = draftsByDay[todayEpochDay]
            val todayDoneHeadlist = todayEpochDay in sealedHeadlistDays
            val todayIsRest = !isStudyDay(todayEpochDay, state.settings.studyDays)
            sections.add(
                DayAgendaSection(
                    epochDay = todayEpochDay,
                    kind = DayBucketKind.TODAY,
                    isRestDay = todayIsRest,
                    needsNewHeadlist = !todayDoneHeadlist && (!todayIsRest || todayDraft != null),
                    headlistCompleted = todayDoneHeadlist,
                    existingDraft = todayDraft,
                    stageGroups = buildStageGroups(todayResting)
                )
            )
        }

        // 3. UPCOMING days (> today, or all resting days when paused)
        val upcomingDays = buildSet {
            restingByDueDay.keys
                .filter { if (isPaused) true else it > todayEpochDay }
                .forEach { add(it) }
            if (!isPaused) {
                addAll(advanceStudyDays)
                draftsByDay.keys.filter { it > todayEpochDay }.forEach { add(it) }
                sealedHeadlistDays.filter { it > todayEpochDay }.forEach { add(it) }
            }
        }.sorted()

        upcomingDays.forEach { day ->
            val dayResting = restingByDueDay[day].orEmpty()
            val draft = if (isPaused) null else draftsByDay[day]
            val completedHeadlist = day in sealedHeadlistDays
            val canPlanAhead = !isPaused && !completedHeadlist && (day in advanceStudyDays || draft != null)
            if (canPlanAhead || completedHeadlist || dayResting.isNotEmpty()) {
                sections.add(
                    DayAgendaSection(
                        epochDay = day,
                        kind = DayBucketKind.UPCOMING,
                        isRestDay = !isStudyDay(day, state.settings.studyDays),
                        needsNewHeadlist = canPlanAhead,
                        headlistCompleted = completedHeadlist,
                        existingDraft = draft,
                        stageGroups = buildStageGroups(dayResting)
                    )
                )
            }
        }

        return sections
    }

    /**
     * Builds a dynamic calendar matrix (7 columns Mon..Sun, variable week rows),
     * starting as small as possible (just 1 week if no lists exist yet, otherwise from
     * the current week on row 0 down to the week of the earliest list in this notebook).
     *
     * Each day with a sealed Headlist reports:
     * - [MatrixDayCell.distillationsDone]: completed distillation rounds (0..maxDistillations)
     * - [MatrixDayCell.learnedWords] / [MatrixDayCell.totalWords]: discrete integer words learned
     *   out of that day's original Headlist size (rendered as Pacman slices with dotted dividers).
     */
    fun buildProgressCalendar(
        state: GoldlistState,
        notebookId: String,
        todayEpochDay: Long = todayEpochDay()
    ): List<List<MatrixDayCell>> {
        val nbLists = state.lists
            .filter { it.notebookId == notebookId && it.status != ListStatus.DRAFT }

        val listsByOriginDay = nbLists.groupBy { it.dateEpochDay }

        val todayDow = dayOfWeekIso(todayEpochDay) // 1..7
        val currentWeekMonday = todayEpochDay - (todayDow - 1).toLong()

        val earliestDay = listsByOriginDay.keys.minOrNull()
        val earliestWeekMonday = if (earliestDay != null && earliestDay < currentWeekMonday) {
            val eDow = dayOfWeekIso(earliestDay)
            earliestDay - (eDow - 1).toLong()
        } else {
            currentWeekMonday
        }

        val weekCount = (((currentWeekMonday - earliestWeekMonday) / 7L).toInt() + 1).coerceAtLeast(1)

        // Row 0 = most recent (current) week at top, scrolling down to the oldest week
        return (0 until weekCount).map { weeksAgo ->
            val weekMonday = currentWeekMonday - (weeksAgo * 7L)
            (0 until 7).map { dowIdx ->
                val day = weekMonday + dowIdx.toLong()
                val dayLists = listsByOriginDay[day].orEmpty()
                buildProgressCell(
                    day = day,
                    todayEpochDay = todayEpochDay,
                    studyDays = state.settings.studyDays,
                    defaultListSize = state.settings.defaultListSize,
                    dayLists = dayLists
                )
            }
        }
    }

    private fun buildProgressCell(
        day: Long,
        todayEpochDay: Long,
        studyDays: Set<Int>,
        defaultListSize: Int,
        dayLists: List<GoldlistList>
    ): MatrixDayCell {
        if (dayLists.isNotEmpty()) {
            val restingList = dayLists
                .filter { it.status == ListStatus.RESTING }
                .maxByOrNull { it.stage }

            val distillationsDone = if (restingList != null) {
                restingList.stage
            } else {
                (dayLists.maxOfOrNull { it.stage } ?: 0) + 1
            }

            val remainingWords = restingList?.cards?.size ?: 0
            val explicitOriginal = dayLists.maxOfOrNull { it.originalCardCount } ?: 0
            val totalWords = when {
                // Once recorded, always honor the exact word count entered on that day
                // regardless of later changes to settings.defaultListSize.
                explicitOriginal > 0 ->
                    max(explicitOriginal, remainingWords)
                // Legacy stage-0 list that has not been distilled yet: its current cards ARE the original count.
                restingList != null && restingList.stage == 0 ->
                    max(restingList.cards.size, 1)
                // Fallback only for legacy already-distilled lists missing originalCardCount.
                else -> {
                    val largestSeen = dayLists.maxOfOrNull { it.cards.size } ?: 0
                    max(defaultListSize.coerceAtLeast(1), max(largestSeen, remainingWords))
                }
            }
            val learnedWords = (totalWords - remainingWords).coerceIn(0, totalWords)

            return MatrixDayCell(
                epochDay = day,
                status = DayCellStatus.HAS_LIST,
                isToday = day == todayEpochDay,
                distillationsDone = distillationsDone,
                learnedWords = learnedWords,
                totalWords = totalWords
            )
        }

        val status = when {
            day > todayEpochDay -> DayCellStatus.FUTURE
            !isStudyDay(day, studyDays) -> DayCellStatus.REST_DAY
            else -> DayCellStatus.EMPTY
        }
        return MatrixDayCell(
            epochDay = day,
            status = status,
            isToday = day == todayEpochDay
        )
    }

    fun createNotebook(
        state: GoldlistState,
        name: String,
        nowMillis: Long = currentTimeMillis()
    ): Pair<GoldlistState, Notebook> {
        val cleanName = name.trim()
        val notebook = Notebook(
            name = cleanName,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
        return state.copy(notebooks = state.notebooks + notebook) to notebook
    }

    fun renameNotebook(
        state: GoldlistState,
        notebookId: String,
        newName: String,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return state
        return state.copy(
            notebooks = state.notebooks.map {
                if (it.id == notebookId) it.copy(name = cleanName, updatedAtMillis = nowMillis) else it
            }
        )
    }

    fun addNotepadWords(
        state: GoldlistState,
        notebookId: String,
        input: String,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState {
        if (input.isBlank()) return state
        return state.copy(
            notebooks = state.notebooks.map { nb ->
                if (nb.id == notebookId) {
                    nb.copy(
                        notepadText = NotepadParser.addWords(nb.notepadText, input),
                        notepadUpdatedAtMillis = nowMillis,
                        updatedAtMillis = nowMillis
                    )
                } else {
                    nb
                }
            }
        )
    }

    fun setNotepadRawText(
        state: GoldlistState,
        notebookId: String,
        rawText: String,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState =
        state.copy(
            notebooks = state.notebooks.map { nb ->
                if (nb.id == notebookId) {
                    nb.copy(
                        notepadText = NotepadParser.normalizeText(rawText),
                        notepadUpdatedAtMillis = nowMillis,
                        updatedAtMillis = nowMillis
                    )
                } else {
                    nb
                }
            }
        )

    fun markNotepadWordDone(
        state: GoldlistState,
        notebookId: String,
        wordText: String,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState =
        state.copy(
            notebooks = state.notebooks.map { nb ->
                if (nb.id == notebookId) {
                    val updated = NotepadParser.markDone(nb.notepadText, wordText)
                    if (updated != nb.notepadText) {
                        nb.copy(
                            notepadText = updated,
                            notepadUpdatedAtMillis = nowMillis,
                            updatedAtMillis = nowMillis
                        )
                    } else {
                        nb
                    }
                } else {
                    nb
                }
            }
        )

    fun toggleNotepadLine(
        state: GoldlistState,
        notebookId: String,
        index: Int,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState =
        state.copy(
            notebooks = state.notebooks.map { nb ->
                if (nb.id == notebookId) {
                    nb.copy(
                        notepadText = NotepadParser.toggleLineAt(nb.notepadText, index),
                        notepadUpdatedAtMillis = nowMillis,
                        updatedAtMillis = nowMillis
                    )
                } else {
                    nb
                }
            }
        )

    fun deleteNotepadLine(
        state: GoldlistState,
        notebookId: String,
        index: Int,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState =
        state.copy(
            notebooks = state.notebooks.map { nb ->
                if (nb.id == notebookId) {
                    nb.copy(
                        notepadText = NotepadParser.deleteLineAt(nb.notepadText, index),
                        notepadUpdatedAtMillis = nowMillis,
                        updatedAtMillis = nowMillis
                    )
                } else {
                    nb
                }
            }
        )

    fun deleteNotebook(
        state: GoldlistState,
        notebookId: String,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState {
        val removedListIds = state.lists.filter { it.notebookId == notebookId }.map { it.id }
        val removedLearnedIds = state.learned.filter { it.notebookId == notebookId }.map { it.id }

        val newDeletions = buildMap {
            putAll(state.deletedIds)
            put(notebookId, nowMillis)
            removedListIds.forEach { put(it, nowMillis) }
            removedLearnedIds.forEach { put(it, nowMillis) }
        }

        return state.copy(
            notebooks = state.notebooks.filterNot { it.id == notebookId },
            lists = state.lists.filterNot { it.notebookId == notebookId },
            learned = state.learned.filterNot { it.notebookId == notebookId },
            deletedIds = newDeletions
        )
    }

    fun updateSettings(
        state: GoldlistState,
        settings: AppSettings,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState {
        val prev = state.settings
        val validStudyDays = settings.studyDays.filter { it in 1..7 }.toSet()
            .ifEmpty { setOf(1, 2, 3, 4, 5, 6, 7) }
        val syncableChanged =
            prev.language != settings.language ||
                prev.defaultListSize != settings.defaultListSize ||
                prev.waitDays != settings.waitDays ||
                prev.maxMissedDays != settings.maxMissedDays ||
                prev.maxAdvanceDays != settings.maxAdvanceDays ||
                prev.maxDistillations != settings.maxDistillations ||
                prev.studyDays != validStudyDays ||
                prev.allowEarlyDistillation != settings.allowEarlyDistillation ||
                prev.aiModelTier != settings.aiModelTier ||
                prev.nativeLanguageName != settings.nativeLanguageName ||
                prev.interests != settings.interests

        return state.copy(
            settings = settings.copy(
                defaultListSize = settings.defaultListSize.coerceIn(1, 50),
                waitDays = settings.waitDays.coerceIn(0, 60),
                maxMissedDays = settings.maxMissedDays.coerceIn(0, 7),
                maxAdvanceDays = settings.maxAdvanceDays.coerceIn(0, 14),
                maxDistillations = settings.maxDistillations.coerceIn(1, 10),
                studyDays = validStudyDays,
                updatedAtMillis = if (syncableChanged) nowMillis else prev.updatedAtMillis
            )
        )
    }

    fun nextListNumber(state: GoldlistState, notebookId: String): Int {
        val maxExisting = state.lists
            .filter { it.notebookId == notebookId }
            .maxOfOrNull { it.number } ?: 0
        return maxExisting + 1
    }

    /**
     * Returns an existing draft for [targetDate], or creates a new one if no sealed Headlist
     * already exists for [targetDate] (enforcing max 1 Headlist per day).
     * Returns `null` for the list if that day already has a completed/sealed Headlist.
     */
    fun getOrCreateDraftHeadlist(
        state: GoldlistState,
        notebookId: String,
        todayEpochDay: Long = todayEpochDay(),
        nowMillis: Long = currentTimeMillis(),
        preferredDateEpochDay: Long? = null
    ): Pair<GoldlistState, GoldlistList?> {
        val targetDate = preferredDateEpochDay ?: nextHeadlistDate(state, notebookId, todayEpochDay)

        val existingForDate = state.lists.firstOrNull {
            it.notebookId == notebookId && it.status == ListStatus.DRAFT && it.dateEpochDay == targetDate
        }
        if (existingForDate != null) {
            return state to existingForDate
        }

        val alreadySealedForDate = state.lists.any {
            it.notebookId == notebookId &&
                it.stage == 0 &&
                it.status != ListStatus.DRAFT &&
                it.dateEpochDay == targetDate
        }
        if (alreadySealedForDate) {
            return state to null
        }

        val newDraft = GoldlistList(
            notebookId = notebookId,
            number = nextListNumber(state, notebookId),
            dateEpochDay = targetDate,
            sameDayIndex = 1,
            scheduleAnchorEpochDay = targetDate,
            stage = 0,
            status = ListStatus.DRAFT,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
        return state.copy(lists = state.lists + newDraft) to newDraft
    }

    fun addCardToDraft(
        state: GoldlistState,
        listId: String,
        nativeSentence: String,
        targetSentence: String,
        keywordTarget: String = "",
        keywordNative: String = "",
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState {
        val card = GoldlistCard(
            nativeSentence = nativeSentence.trim(),
            targetSentence = targetSentence.trim(),
            keywordTarget = keywordTarget.trim(),
            keywordNative = keywordNative.trim()
        )
        return state.copy(
            lists = state.lists.map { list ->
                if (list.id == listId && list.status == ListStatus.DRAFT) {
                    list.copy(cards = list.cards + card, updatedAtMillis = nowMillis)
                } else {
                    list
                }
            }
        )
    }

    fun updateCardInDraft(
        state: GoldlistState,
        listId: String,
        card: GoldlistCard,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState =
        state.copy(
            lists = state.lists.map { list ->
                if (list.id == listId && list.status == ListStatus.DRAFT) {
                    list.copy(
                        updatedAtMillis = nowMillis,
                        cards = list.cards.map { existing ->
                            if (existing.id == card.id) {
                                card.copy(
                                    nativeSentence = card.nativeSentence.trim(),
                                    targetSentence = card.targetSentence.trim(),
                                    keywordTarget = card.keywordTarget.trim(),
                                    keywordNative = card.keywordNative.trim()
                                )
                            } else {
                                existing
                            }
                        }
                    )
                } else {
                    list
                }
            }
        )

    fun removeCardFromDraft(
        state: GoldlistState,
        listId: String,
        cardId: String,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState =
        state.copy(
            lists = state.lists.map { list ->
                if (list.id == listId && list.status == ListStatus.DRAFT) {
                    list.copy(
                        cards = list.cards.filterNot { it.id == cardId },
                        updatedAtMillis = nowMillis
                    )
                } else {
                    list
                }
            }
        )

    fun deleteDraft(
        state: GoldlistState,
        listId: String,
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState =
        state.copy(
            lists = state.lists.filterNot { it.id == listId && it.status == ListStatus.DRAFT },
            deletedIds = state.deletedIds + (listId to nowMillis)
        )

    fun sealHeadlist(
        state: GoldlistState,
        listId: String,
        todayEpochDay: Long = todayEpochDay(),
        nowMillis: Long = currentTimeMillis()
    ): GoldlistState {
        val draft = state.lists.firstOrNull {
            it.id == listId && it.status == ListStatus.DRAFT && it.cards.isNotEmpty()
        } ?: return state

        val minRest = minCatchUpRestDays(state.settings)
        val idealDue = draft.scheduleAnchorEpochDay + state.settings.waitDays.toLong()
        val rawDue = max(idealDue, todayEpochDay + minRest.toLong())
        val actualDue = if (state.settings.waitDays == 0) {
            rawDue
        } else {
            snapToStudyDay(rawDue, state.settings.studyDays)
        }

        val updatedLists = state.lists.map { list ->
            if (list.id == listId) {
                list.copy(
                    status = ListStatus.RESTING,
                    sealedEpochDay = todayEpochDay,
                    dueEpochDay = actualDue,
                    originalCardCount = list.cards.size,
                    updatedAtMillis = nowMillis
                )
            } else {
                list
            }
        }

        val updatedNotebooks = state.notebooks.map { nb ->
            if (nb.id == draft.notebookId) {
                // Advance/vacation lists protect against auto-pause up through their date
                val activityDay = max(todayEpochDay, draft.dateEpochDay)
                val nextLastActivity = max(nb.lastActivityEpochDay ?: activityDay, activityDay)
                val nextLastHeadlist = if (draft.dateEpochDay <= todayEpochDay) {
                    max(nb.lastHeadlistEpochDay ?: draft.dateEpochDay, draft.dateEpochDay)
                } else {
                    nb.lastHeadlistEpochDay ?: todayEpochDay
                }
                nb.copy(
                    lastActivityEpochDay = nextLastActivity,
                    lastHeadlistEpochDay = nextLastHeadlist,
                    updatedAtMillis = nowMillis
                )
            } else {
                nb
            }
        }

        return state.copy(
            notebooks = updatedNotebooks,
            lists = updatedLists
        )
    }

    fun recordDistillationDecision(
        state: GoldlistState,
        listId: String,
        cardId: String,
        knewIt: Boolean,
        todayEpochDay: Long = todayEpochDay(),
        nowMillis: Long = currentTimeMillis()
    ): Pair<GoldlistState, DistillationResult?> {
        val targetList = state.lists.firstOrNull { it.id == listId && it.status == ListStatus.RESTING }
            ?: return state to null

        val updatedDecisions = targetList.pendingDecisions + (cardId to knewIt)
        val allDecided = targetList.cards.all { it.id in updatedDecisions }

        if (!allDecided) {
            val updatedState = state.copy(
                lists = state.lists.map {
                    if (it.id == listId) {
                        it.copy(pendingDecisions = updatedDecisions, updatedAtMillis = nowMillis)
                    } else {
                        it
                    }
                }
            )
            return updatedState to null
        }

        val knownCards = targetList.cards.filter { updatedDecisions[it.id] == true }
        val forgottenCards = targetList.cards.filter { updatedDecisions[it.id] == false }

        val newLearned = knownCards.map { card ->
            LearnedEntry(
                notebookId = targetList.notebookId,
                card = card,
                learnedEpochDay = todayEpochDay,
                learnedAtStage = targetList.stage
            )
        }

        val isFinalStage = targetList.stage >= state.settings.maxDistillations
        val minRest = minCatchUpRestDays(state.settings)

        // Preserve the exact word count originally entered on that day, even if defaultListSize changes later.
        val inheritedOriginalCount = when {
            targetList.originalCardCount > 0 -> targetList.originalCardCount
            targetList.stage == 0 && targetList.cards.isNotEmpty() -> targetList.cards.size
            else -> {
                val siblingOriginal = state.lists
                    .filter { it.notebookId == targetList.notebookId && it.dateEpochDay == targetList.dateEpochDay }
                    .maxOfOrNull { it.originalCardCount } ?: 0
                if (siblingOriginal > 0) siblingOriginal
                else max(targetList.cards.size, state.settings.defaultListSize)
            }
        }

        val nextList: GoldlistList? = if (!isFinalStage && forgottenCards.isNotEmpty()) {
            val nextStage = targetList.stage + 1
            val idealDue = targetList.scheduleAnchorEpochDay + (nextStage + 1L) * state.settings.waitDays.toLong()
            val rawDue = max(idealDue, todayEpochDay + minRest.toLong())
            val actualDue = if (state.settings.waitDays == 0) {
                rawDue
            } else {
                snapToStudyDay(rawDue, state.settings.studyDays)
            }

            GoldlistList(
                notebookId = targetList.notebookId,
                number = targetList.number,
                dateEpochDay = targetList.dateEpochDay,
                sameDayIndex = targetList.sameDayIndex,
                scheduleAnchorEpochDay = targetList.scheduleAnchorEpochDay,
                dueEpochDay = actualDue,
                originalCardCount = inheritedOriginalCount,
                stage = nextStage,
                status = ListStatus.RESTING,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis,
                sealedEpochDay = todayEpochDay,
                cards = forgottenCards
            )
        } else {
            null
        }

        val updatedLists = state.lists.map { list ->
            if (list.id == listId) {
                list.copy(
                    status = ListStatus.COMPLETED,
                    originalCardCount = if (list.originalCardCount > 0) list.originalCardCount else inheritedOriginalCount,
                    pendingDecisions = emptyMap(),
                    updatedAtMillis = nowMillis
                )
            } else {
                list
            }
        } + listOfNotNull(nextList)

        val updatedNotebooks = state.notebooks.map { nb ->
            if (nb.id == targetList.notebookId) {
                val nextLastActivity = max(nb.lastActivityEpochDay ?: todayEpochDay, todayEpochDay)
                nb.copy(
                    lastActivityEpochDay = nextLastActivity,
                    distillationDays = nb.distillationDays + todayEpochDay,
                    updatedAtMillis = nowMillis
                )
            } else {
                nb
            }
        }

        val nextWaitDays = if (nextList != null && nextList.dueEpochDay != null) {
            max(0, (nextList.dueEpochDay - todayEpochDay).toInt())
        } else {
            state.settings.waitDays
        }

        val result = DistillationResult(
            notebookId = targetList.notebookId,
            listDateEpochDay = targetList.dateEpochDay,
            sameDayIndex = targetList.sameDayIndex,
            completedStage = targetList.stage,
            learnedCount = knownCards.size,
            forwardedCount = forgottenCards.size,
            isFinalRound = isFinalStage,
            nextStage = nextList?.stage,
            nextWaitDays = nextWaitDays
        )

        val finalState = state.copy(
            notebooks = updatedNotebooks,
            lists = updatedLists,
            learned = state.learned + newLearned
        )
        return finalState to result
    }
}
