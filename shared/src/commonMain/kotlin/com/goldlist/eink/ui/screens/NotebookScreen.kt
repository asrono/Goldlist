package com.goldlist.eink.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goldlist.eink.logic.GoldlistEngine
import com.goldlist.eink.model.DayAgendaSection
import com.goldlist.eink.model.DayBucketKind
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.platform.formatShortDate
import com.goldlist.eink.ui.components.EInkBadge
import com.goldlist.eink.ui.components.EInkCardBox
import com.goldlist.eink.ui.components.EInkDialog
import com.goldlist.eink.ui.components.EInkPrimaryButton
import com.goldlist.eink.ui.components.EInkSecondaryButton
import com.goldlist.eink.ui.components.EInkShape
import com.goldlist.eink.ui.components.EInkTextField
import com.goldlist.eink.ui.components.EInkTopBar
import com.goldlist.eink.ui.i18n.AppStrings
import com.goldlist.eink.ui.theme.EInkColors

@Composable
fun NotebookScreen(
    notebookId: String,
    state: GoldlistState,
    strings: AppStrings,
    onBack: () -> Unit,
    onOpenHeadlistEditor: (preferredDateEpochDay: Long?) -> Unit,
    onStartDistillation: (String) -> Unit,
    onPauseNotebook: () -> Unit,
    onResumeNotebook: () -> Unit,
    onOpenLearnedWords: () -> Unit,
    onRenameNotebook: (String) -> Unit,
    onDeleteNotebook: () -> Unit
) {
    val notebook = state.notebooks.firstOrNull { it.id == notebookId } ?: return
    val today = GoldlistEngine.todayEpochDay()
    val lang = state.settings.language
    val isPaused = GoldlistEngine.isNotebookPaused(notebook, state.settings, today)
    val pausedSince = GoldlistEngine.effectivePausedSince(notebook, state.settings, today)
    val pausedDays = GoldlistEngine.pausedDurationDays(notebook, state.settings, today)

    var showManageDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var renameText by remember(notebook.name) { mutableStateOf(notebook.name) }
    var restingInfoDays by remember { mutableStateOf<Int?>(null) }

    val agendaSections = GoldlistEngine.buildDayAgenda(state, notebookId, today)
    val dueNowSections = agendaSections.filter { it.kind != DayBucketKind.UPCOMING }
    val upcomingSections = agendaSections.filter { it.kind == DayBucketKind.UPCOMING }
    val learnedCount = state.learned.count { it.notebookId == notebookId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
            .imePadding()
    ) {
        EInkTopBar(
            title = notebook.name,
            backLabel = strings.back,
            onBack = onBack,
            secondaryActionLabel = if (!isPaused) strings.pauseNotebookButton else null,
            onSecondaryAction = if (!isPaused) onPauseNotebook else null,
            actionLabel = strings.manage,
            onAction = { showManageDialog = true }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isPaused) {
                EInkCardBox(borderWidth = 2.5.dp) {
                    Text(
                        text = strings.pausedCardTitle,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val bodyText = if (pausedDays > 0 && pausedSince != null) {
                        strings.pausedCardBodyWithShift(
                            formatShortDate(pausedSince, lang, today),
                            pausedDays
                        )
                    } else {
                        strings.pausedCardBodyToday
                    }
                    Text(
                        text = bodyText,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    EInkPrimaryButton(
                        text = if (pausedDays > 0) {
                            strings.resumeButtonWithShift(pausedDays)
                        } else {
                            strings.resumeButtonSimple
                        },
                        onClick = onResumeNotebook,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Missed days & Today — each in its own clearly framed Day Card
            dueNowSections.forEach { section ->
                DayAgendaCard(
                    section = section,
                    today = today,
                    state = state,
                    isPaused = isPaused,
                    strings = strings,
                    onCreateOrContinueList = { epochDay ->
                        onOpenHeadlistEditor(epochDay)
                    },
                    onStartDistillation = onStartDistillation,
                    onShowRestingInfo = { daysLeft -> restingInfoDays = daysLeft }
                )
            }

            // Crisp divider before Upcoming Days
            if (upcomingSections.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        thickness = 1.5.dp,
                        color = EInkColors.Black
                    )
                    Text(
                        text = "  ${strings.agendaUpcomingDivider}  ",
                        style = MaterialTheme.typography.labelSmall
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        thickness = 1.5.dp,
                        color = EInkColors.Black
                    )
                }

                upcomingSections.forEach { section ->
                    DayAgendaCard(
                        section = section,
                        today = today,
                        state = state,
                        isPaused = isPaused,
                        strings = strings,
                        onCreateOrContinueList = { epochDay ->
                            onOpenHeadlistEditor(epochDay)
                        },
                        onStartDistillation = onStartDistillation,
                        onShowRestingInfo = { daysLeft -> restingInfoDays = daysLeft }
                    )
                }
            }
        }
    }

    if (restingInfoDays != null) {
        val d = restingInfoDays!!
        EInkDialog(
            title = strings.restingInfoTitle,
            onDismiss = { restingInfoDays = null }
        ) {
            Text(
                text = strings.restingInfoBody(d, state.settings.waitDays),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))
            EInkPrimaryButton(
                text = strings.ok,
                onClick = { restingInfoDays = null },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showManageDialog) {
        EInkDialog(
            title = notebook.name,
            onDismiss = { showManageDialog = false }
        ) {
            EInkSecondaryButton(
                text = strings.manageLearnedWords(learnedCount),
                onClick = {
                    showManageDialog = false
                    onOpenLearnedWords()
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            EInkSecondaryButton(
                text = strings.rename,
                onClick = {
                    showManageDialog = false
                    renameText = notebook.name
                    showRenameDialog = true
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            EInkSecondaryButton(
                text = strings.delete,
                onClick = {
                    showManageDialog = false
                    showDeleteConfirm = true
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            EInkPrimaryButton(
                text = strings.cancel,
                onClick = { showManageDialog = false },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showRenameDialog) {
        EInkDialog(
            title = strings.renameNotebookTitle,
            onDismiss = { showRenameDialog = false }
        ) {
            EInkTextField(
                value = renameText,
                onValueChange = { renameText = it },
                label = strings.notebookNameLabel,
                singleLine = true
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EInkSecondaryButton(
                    text = strings.cancel,
                    onClick = { showRenameDialog = false },
                    modifier = Modifier.weight(1f)
                )
                EInkPrimaryButton(
                    text = strings.save,
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        onRenameNotebook(renameText.trim())
                        showRenameDialog = false
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showDeleteConfirm) {
        EInkDialog(
            title = strings.deleteNotebookTitle,
            onDismiss = { showDeleteConfirm = false }
        ) {
            Text(
                text = strings.deleteNotebookConfirm(notebook.name),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EInkSecondaryButton(
                    text = strings.cancel,
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                EInkPrimaryButton(
                    text = strings.delete,
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteNotebook()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DayAgendaCard(
    section: DayAgendaSection,
    today: Long,
    state: GoldlistState,
    isPaused: Boolean,
    strings: AppStrings,
    onCreateOrContinueList: (Long) -> Unit,
    onStartDistillation: (String) -> Unit,
    onShowRestingInfo: (Int) -> Unit
) {
    val lang = state.settings.language
    val dowIdx = (GoldlistEngine.dayOfWeekIso(section.epochDay) - 1).coerceIn(0, 6)
    val dowLabel = strings.weekdayShortHeaders[dowIdx]
    val shortDate = formatShortDate(section.epochDay, lang, today)
    val dayTitle = "$dowLabel $shortDate"

    val isToday = section.kind == DayBucketKind.TODAY
    val isMissed = section.kind == DayBucketKind.MISSED
    val borderWidth = if (isToday || isMissed) 2.5.dp else 1.5.dp

    val headerBg = if (isToday) EInkColors.Black else EInkColors.White
    val headerFg = if (isToday) EInkColors.White else EInkColors.Black

    val rightTag: String = when {
        isPaused -> strings.pausedBadge
        isToday && section.isRestDay -> "${strings.dayTagToday} · ${strings.dayTagRestDay}"
        isToday -> strings.dayTagToday
        isMissed -> strings.dayTagMissed
        else -> {
            val delta = (section.epochDay - today).toInt()
            if (delta == 1) strings.dayTagTomorrow else strings.dayTagInDays(delta)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EInkColors.White, EInkShape)
            .border(borderWidth, EInkColors.Black, EInkShape)
    ) {
        // Day Header Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = dayTitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = headerFg
                )
            )
            if (isMissed) {
                EInkBadge(text = rightTag, inverted = true)
            } else {
                Text(
                    text = rightTag,
                    style = MaterialTheme.typography.labelSmall.copy(color = headerFg)
                )
            }
        }
        if (!isToday) {
            HorizontalDivider(thickness = if (isMissed) 2.dp else 1.5.dp, color = EInkColors.Black)
        }

        // Internal sub-sections separated by crisp horizontal dividers:
        // 1) NEW LIST section (for MISSED, TODAY, and UPCOMING advance-planning days — max 1 per day!)
        var renderedSubSectionCount = 0
        val showNewListBlock = section.needsNewHeadlist || section.headlistCompleted || isToday
        if (showNewListBlock) {
            renderedSubSectionCount++
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.taskSectionNewList,
                    style = MaterialTheme.typography.labelSmall
                )

                when {
                    section.needsNewHeadlist -> {
                        val draft = section.existingDraft
                        val isUpcoming = section.kind == DayBucketKind.UPCOMING
                        val btnText = when {
                            draft != null -> strings.continueListForDate(
                                GoldlistEngine.formatListName(draft, lang, today),
                                draft.cards.size,
                                state.settings.defaultListSize
                            )
                            isUpcoming -> strings.planAheadListForDate(shortDate)
                            else -> strings.newListForDate(shortDate)
                        }
                        if (isUpcoming) {
                            EInkSecondaryButton(
                                text = btnText,
                                onClick = { onCreateOrContinueList(section.epochDay) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            EInkPrimaryButton(
                                text = btnText,
                                onClick = { onCreateOrContinueList(section.epochDay) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    section.headlistCompleted -> {
                        Text(
                            text = strings.headlistDoneForDay(shortDate),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }

                    isToday && section.isRestDay -> {
                        Text(
                            text = strings.restDayNoTasksNote,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        // 2) Distillation sub-sections: D1, D2, D3, ... each cleanly separated!
        section.stageGroups.forEach { group ->
            if (renderedSubSectionCount > 0) {
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
            }
            renderedSubSectionCount++

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.taskSectionStage(group.stageLabelNumber, group.isFinalCheck),
                    style = MaterialTheme.typography.labelSmall
                )

                group.lists.forEachIndexed { idx, list ->
                    val isReady = GoldlistEngine.isReadyToDistill(list, state.settings, today, isPaused)
                    val isNaturalReady = GoldlistEngine.isNaturallyReady(list, state.settings.waitDays, today)
                    val daysLeft = GoldlistEngine.daysRemaining(list, state.settings.waitDays, today)
                    val originDate = GoldlistEngine.formatListName(list, lang, today)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(if (isReady && !isPaused) 1.5.dp else 1.dp, EInkColors.Black, EInkShape)
                            .then(
                                if (isPaused) {
                                    Modifier
                                } else {
                                    Modifier.clickable {
                                        if (isReady) {
                                            onStartDistillation(list.id)
                                        } else {
                                            onShowRestingInfo(daysLeft)
                                        }
                                    }
                                }
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.fromListDate(originDate),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = strings.sentencesCount(list.cards.size),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (!isPaused) {
                            when {
                                isNaturalReady -> EInkBadge(text = strings.distillAction, inverted = true)
                                isReady -> EInkBadge(text = strings.earlyDistillTag, inverted = false)
                                else -> Text(
                                    text = strings.restingDaysLeft(daysLeft),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                    if (idx < group.lists.lastIndex) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }
        }

        // Calm confirmation when Today has everything completed and zero distillations left
        if (isToday && !section.needsNewHeadlist && section.headlistCompleted && section.stageGroups.isEmpty()) {
            HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
            Text(
                text = strings.todayAllDoneNote,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}
