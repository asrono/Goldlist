package com.goldlist.eink.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goldlist.eink.logic.GoldlistEngine
import com.goldlist.eink.logic.NotepadParser
import com.goldlist.eink.model.AiErrorCode
import com.goldlist.eink.model.AiGenerationOutcome
import com.goldlist.eink.model.AiModelTier
import com.goldlist.eink.model.AiSentenceSuggestion
import com.goldlist.eink.model.AppSettings
import com.goldlist.eink.model.GoldlistCard
import com.goldlist.eink.model.GoldlistList
import com.goldlist.eink.platform.generateAiSentences
import com.goldlist.eink.ui.components.EInkBadge
import com.goldlist.eink.ui.components.EInkCardBox
import com.goldlist.eink.ui.components.EInkDialog
import com.goldlist.eink.ui.components.EInkPaginator
import com.goldlist.eink.ui.components.EInkPrimaryButton
import com.goldlist.eink.ui.components.EInkSecondaryButton
import com.goldlist.eink.ui.components.EInkShape
import com.goldlist.eink.ui.components.EInkSmallButton
import com.goldlist.eink.ui.components.EInkTextField
import com.goldlist.eink.ui.components.EInkTopBar
import com.goldlist.eink.ui.i18n.AppStrings
import com.goldlist.eink.ui.theme.EInkColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil

private const val DRAFT_CARDS_PER_PAGE = 3

private enum class InputMode { MANUAL, AI }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeadlistEditorScreen(
    notebookName: String,
    notepadText: String,
    draft: GoldlistList,
    settings: AppSettings,
    strings: AppStrings,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onMarkNotepadWordDone: (String) -> Unit,
    onAddCard: (nativeSentence: String, targetSentence: String, keywordTarget: String, keywordNative: String) -> Unit,
    onUpdateCard: (GoldlistCard) -> Unit,
    onDeleteCard: (String) -> Unit,
    onSealList: () -> Unit,
    onDiscardDraft: () -> Unit
) {
    val targetListSize = settings.defaultListSize
    val today = GoldlistEngine.todayEpochDay()
    val minRest = GoldlistEngine.minCatchUpRestDays(settings)
    val previewDueDay = kotlin.math.max(
        draft.scheduleAnchorEpochDay + settings.waitDays.toLong(),
        today + minRest.toLong()
    )
    val effectiveWaitDays = kotlin.math.max(0, (previewDueDay - today).toInt())
    val draftTitle = GoldlistEngine.formatListName(draft, settings.language, today)
    val queuedNotepadWords = NotepadParser.queuedLines(notepadText)
    val scope = rememberCoroutineScope()

    var reviewMode by remember(draft.id) {
        mutableStateOf(draft.cards.size >= targetListSize)
    }
    var inputMode by remember(draft.id) {
        mutableStateOf(
            if (queuedNotepadWords.isNotEmpty()) InputMode.AI else InputMode.MANUAL
        )
    }
    var editingCard by remember { mutableStateOf<GoldlistCard?>(null) }

    var nativeSentence by remember { mutableStateOf("") }
    var targetSentence by remember { mutableStateOf("") }
    var keywordTarget by remember { mutableStateOf("") }
    var keywordNative by remember { mutableStateOf("") }
    var showKeywords by remember { mutableStateOf(false) }

    var aiQuery by remember { mutableStateOf("") }
    var activeNotepadWord by remember { mutableStateOf<String?>(null) }
    var aiLoading by remember { mutableStateOf(false) }
    var aiErrorCode by remember { mutableStateOf<AiErrorCode?>(null) }
    var aiErrorDetail by remember { mutableStateOf("") }
    var aiSuggestions by remember { mutableStateOf<List<AiSentenceSuggestion>>(emptyList()) }

    var reviewPage by remember { mutableIntStateOf(0) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    fun loadCardForEditing(card: GoldlistCard) {
        editingCard = card
        nativeSentence = card.nativeSentence
        targetSentence = card.targetSentence
        keywordTarget = card.keywordTarget
        keywordNative = card.keywordNative
        showKeywords = card.keywordTarget.isNotBlank() || card.keywordNative.isNotBlank()
        inputMode = InputMode.MANUAL
        reviewMode = false
    }

    fun clearForm() {
        editingCard = null
        nativeSentence = ""
        targetSentence = ""
        keywordTarget = ""
        keywordNative = ""
        showKeywords = false
    }

    fun triggerAiGeneration() {
        val q = aiQuery.trim()
        if (q.isEmpty() || aiLoading) return
        aiQuery = q
        aiLoading = true
        aiErrorCode = null
        aiErrorDetail = ""
        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                generateAiSentences(
                    apiKey = settings.geminiApiKey,
                    tier = settings.aiModelTier,
                    query = q,
                    nativeLanguage = settings.effectiveNativeLanguage(),
                    targetLanguage = notebookName,
                    interests = settings.interests,
                    uiLanguage = settings.language
                )
            }
            aiLoading = false
            when (outcome) {
                is AiGenerationOutcome.Success -> {
                    aiSuggestions = outcome.suggestions
                }
                is AiGenerationOutcome.Error -> {
                    aiErrorCode = outcome.code
                    aiErrorDetail = outcome.detail
                }
            }
        }
    }

    fun stageNotepadWordForAi(word: String) {
        if (activeNotepadWord.equals(word, ignoreCase = true)) {
            activeNotepadWord = null
            return
        }
        activeNotepadWord = word
        aiQuery = word
        aiSuggestions = emptyList()
        aiErrorCode = null
        aiErrorDetail = ""
    }

    fun stageNotepadWordForManual(word: String) {
        if (activeNotepadWord.equals(word, ignoreCase = true)) {
            if (keywordTarget.equals(word, ignoreCase = true)) {
                keywordTarget = ""
            }
            activeNotepadWord = null
            return
        }
        val prev = activeNotepadWord
        activeNotepadWord = word
        if (keywordTarget.isBlank() || (prev != null && keywordTarget.equals(prev, ignoreCase = true))) {
            keywordTarget = word
        }
    }

    fun markSelectedNotepadWordUsed() {
        val word = activeNotepadWord ?: return
        onMarkNotepadWordDone(word)
        if (aiQuery.trim().equals(word, ignoreCase = true)) {
            aiQuery = ""
            aiSuggestions = emptyList()
        }
        activeNotepadWord = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
            .imePadding()
    ) {
        EInkTopBar(
            title = draftTitle,
            subtitle = "${draft.cards.size} / $targetListSize",
            backLabel = strings.back,
            onBack = onBack,
            actionLabel = strings.delete,
            onAction = { showDiscardConfirm = true }
        )

        if (!reviewMode) {
            if (editingCard == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkSmallButton(
                        text = strings.modeManual,
                        selected = inputMode == InputMode.MANUAL,
                        onClick = { inputMode = InputMode.MANUAL },
                        modifier = Modifier.weight(1f)
                    )
                    EInkSmallButton(
                        text = strings.modeAi,
                        selected = inputMode == InputMode.AI,
                        onClick = { inputMode = InputMode.AI },
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
            }

            if (inputMode == InputMode.MANUAL || editingCard != null) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val heading = if (editingCard != null) {
                        strings.editSentenceTitle
                    } else {
                        strings.addSentenceTitle(draft.cards.size + 1, targetListSize)
                    }
                    Text(text = heading, style = MaterialTheme.typography.titleLarge)

                    if (editingCard == null && queuedNotepadWords.isNotEmpty()) {
                        NotepadQueueStrip(
                            queuedWords = queuedNotepadWords,
                            activeWord = activeNotepadWord,
                            enabled = true,
                            strings = strings,
                            onSelectWord = { stageNotepadWordForManual(it) },
                            onMarkSelectedUsed = { markSelectedNotepadWordUsed() }
                        )
                    }

                    EInkTextField(
                        value = nativeSentence,
                        onValueChange = { nativeSentence = it },
                        label = strings.nativeSentenceLabel,
                        placeholder = strings.nativeSentencePlaceholder,
                        minLines = 2
                    )

                    EInkTextField(
                        value = targetSentence,
                        onValueChange = { targetSentence = it },
                        label = strings.targetSentenceLabel,
                        placeholder = strings.targetSentencePlaceholder,
                        minLines = 2
                    )

                    EInkSmallButton(
                        text = if (showKeywords) strings.optionalKeywordToggleHide else strings.optionalKeywordToggleShow,
                        onClick = { showKeywords = !showKeywords }
                    )

                    if (showKeywords) {
                        EInkTextField(
                            value = keywordNative,
                            onValueChange = { keywordNative = it },
                            label = strings.keywordNativeLabel,
                            placeholder = strings.keywordNativePlaceholder,
                            singleLine = true
                        )
                        EInkTextField(
                            value = keywordTarget,
                            onValueChange = { keywordTarget = it },
                            label = strings.keywordTargetLabel,
                            placeholder = strings.keywordTargetPlaceholder,
                            singleLine = true
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val canSubmit = nativeSentence.isNotBlank() && targetSentence.isNotBlank()
                    EInkPrimaryButton(
                        text = if (editingCard != null) strings.updateSentenceButton else strings.addSentenceButton,
                        enabled = canSubmit,
                        onClick = {
                            val currentEdit = editingCard
                            if (currentEdit != null) {
                                onUpdateCard(
                                    currentEdit.copy(
                                        nativeSentence = nativeSentence,
                                        targetSentence = targetSentence,
                                        keywordTarget = keywordTarget,
                                        keywordNative = keywordNative
                                    )
                                )
                                clearForm()
                                reviewMode = true
                            } else {
                                val newCount = draft.cards.size + 1
                                onAddCard(nativeSentence, targetSentence, keywordTarget, keywordNative)
                                activeNotepadWord?.let { onMarkNotepadWordDone(it) }
                                activeNotepadWord = null
                                clearForm()
                                if (newCount >= targetListSize) {
                                    reviewMode = true
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (editingCard != null) {
                        EInkSecondaryButton(
                            text = strings.cancel,
                            onClick = {
                                clearForm()
                                reviewMode = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (draft.cards.isNotEmpty()) {
                        EInkSecondaryButton(
                            text = strings.reviewAndSealButton(draft.cards.size, targetListSize),
                            onClick = { reviewMode = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                val tierLabel = when (settings.aiModelTier) {
                    AiModelTier.CHEAP -> strings.aiTierCheapLabel
                    AiModelTier.PRO -> strings.aiTierProLabel
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (queuedNotepadWords.isNotEmpty()) {
                        NotepadQueueStrip(
                            queuedWords = queuedNotepadWords,
                            activeWord = activeNotepadWord,
                            enabled = !aiLoading,
                            strings = strings,
                            onSelectWord = { stageNotepadWordForAi(it) },
                            onMarkSelectedUsed = { markSelectedNotepadWordUsed() }
                        )
                    }

                    Text(
                        text = "${settings.effectiveNativeLanguage()} ↔ $notebookName  ·  $tierLabel",
                        style = MaterialTheme.typography.labelSmall
                    )

                    if (settings.interests.isNotEmpty()) {
                        Text(
                            text = strings.aiActiveInterestsPrefix(settings.interests.joinToString(", ")),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Text(
                            text = strings.aiNoInterestsHint,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    EInkTextField(
                        value = aiQuery,
                        onValueChange = {
                            aiQuery = it
                            if (!it.trim().equals(activeNotepadWord, ignoreCase = true)) {
                                activeNotepadWord = null
                            }
                        },
                        label = strings.aiQueryLabel,
                        placeholder = strings.aiQueryPlaceholder,
                        singleLine = true
                    )

                    EInkPrimaryButton(
                        text = when {
                            aiLoading -> strings.aiGeneratingStatus
                            aiSuggestions.isNotEmpty() -> strings.aiRegenerateButton
                            else -> strings.aiGenerateButton
                        },
                        enabled = aiQuery.isNotBlank() && !aiLoading,
                        onClick = { triggerAiGeneration() },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (aiErrorCode != null) {
                        val errMsg = when (aiErrorCode!!) {
                            AiErrorCode.MISSING_API_KEY -> strings.aiErrMissingKey
                            AiErrorCode.UNAUTHORIZED -> strings.aiErrUnauthorized
                            AiErrorCode.RATE_LIMITED -> strings.aiErrRateLimited
                            AiErrorCode.NETWORK -> strings.aiErrNetwork
                            AiErrorCode.PARSE_FAILED -> strings.aiErrParse
                            AiErrorCode.HTTP_ERROR -> strings.aiErrGeneric(aiErrorDetail)
                        }
                        EInkCardBox(borderWidth = 2.dp) {
                            Text(text = errMsg, style = MaterialTheme.typography.bodyMedium)
                            if (aiErrorCode == AiErrorCode.MISSING_API_KEY || aiErrorCode == AiErrorCode.UNAUTHORIZED) {
                                Spacer(modifier = Modifier.height(10.dp))
                                EInkSecondaryButton(
                                    text = strings.aiOpenSettings,
                                    onClick = onOpenSettings,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    if (aiSuggestions.isNotEmpty()) {
                        aiSuggestions.forEachIndexed { idx, suggestion ->
                            EInkCardBox(borderWidth = 1.5.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    if (suggestion.topic.isNotBlank()) {
                                        EInkBadge(text = suggestion.topic.uppercase(), inverted = false)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = suggestion.nativeSentence,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = suggestion.targetSentence,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    EInkSmallButton(
                                        text = strings.aiUseAndEdit,
                                        onClick = {
                                            nativeSentence = suggestion.nativeSentence
                                            targetSentence = suggestion.targetSentence
                                            keywordNative = suggestion.keywordNative
                                            keywordTarget = suggestion.keywordTarget
                                            showKeywords = suggestion.keywordNative.isNotBlank() || suggestion.keywordTarget.isNotBlank()
                                            inputMode = InputMode.MANUAL
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    EInkSmallButton(
                                        text = strings.aiAddDirect,
                                        selected = true,
                                        onClick = {
                                            val newCount = draft.cards.size + 1
                                            onAddCard(
                                                suggestion.nativeSentence,
                                                suggestion.targetSentence,
                                                suggestion.keywordTarget,
                                                suggestion.keywordNative
                                            )
                                            activeNotepadWord?.let { onMarkNotepadWordDone(it) }
                                            activeNotepadWord = null
                                            aiQuery = ""
                                            aiSuggestions = emptyList()
                                            if (newCount >= targetListSize) {
                                                reviewMode = true
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    if (draft.cards.isNotEmpty()) {
                        EInkSecondaryButton(
                            text = strings.reviewAndSealButton(draft.cards.size, targetListSize),
                            onClick = { reviewMode = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        } else {
            val cards = draft.cards
            val totalPages = if (cards.isEmpty()) 1 else ceil(cards.size / DRAFT_CARDS_PER_PAGE.toDouble()).toInt()
            val safePage = reviewPage.coerceIn(0, totalPages - 1)
            if (safePage != reviewPage) reviewPage = safePage
            val pageCards = cards.drop(safePage * DRAFT_CARDS_PER_PAGE).take(DRAFT_CARDS_PER_PAGE)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EInkCardBox(borderWidth = 2.dp) {
                        Text(
                            text = strings.reviewProgressLabel(cards.size, targetListSize),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        EInkProgressBar(current = cards.size, target = targetListSize)
                        Spacer(modifier = Modifier.height(8.dp))
                        if (cards.size >= targetListSize) {
                            Text(
                                text = strings.listFullNote,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Text(
                            text = strings.readOnceHint(effectiveWaitDays),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    pageCards.forEachIndexed { idx, card ->
                        val globalIdx = safePage * DRAFT_CARDS_PER_PAGE + idx + 1
                        EInkCardBox {
                            Text(
                                text = "$globalIdx. ${card.nativeSentence}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = card.targetSentence,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            if (card.keywordNative.isNotBlank() || card.keywordTarget.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = listOf(card.keywordNative, card.keywordTarget)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" — "),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EInkSmallButton(
                                    text = strings.edit,
                                    onClick = { loadCardForEditing(card) }
                                )
                                EInkSmallButton(
                                    text = strings.delete,
                                    onClick = { onDeleteCard(card.id) }
                                )
                            }
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    EInkPaginator(
                        currentPage = safePage,
                        totalPages = totalPages,
                        prevLabel = strings.prev,
                        nextLabel = strings.next,
                        onPageChange = { reviewPage = it }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        EInkSecondaryButton(
                            text = strings.backToAddingButton,
                            onClick = {
                                clearForm()
                                reviewMode = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        EInkPrimaryButton(
                            text = strings.sealListButton(effectiveWaitDays),
                            enabled = cards.isNotEmpty(),
                            onClick = onSealList,
                            modifier = Modifier.weight(1.3f)
                        )
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        EInkDialog(
            title = strings.discardDraftButton,
            onDismiss = { showDiscardConfirm = false }
        ) {
            Text(
                text = strings.discardDraftConfirm,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EInkSecondaryButton(
                    text = strings.cancel,
                    onClick = { showDiscardConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                EInkPrimaryButton(
                    text = strings.delete,
                    onClick = {
                        showDiscardConfirm = false
                        onDiscardDraft()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun EInkProgressBar(
    current: Int,
    target: Int
) {
    val safeTarget = target.coerceAtLeast(1)
    if (safeTarget <= 12) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (i in 0 until safeTarget) {
                val filled = i < current
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(12.dp)
                        .background(if (filled) EInkColors.Black else EInkColors.White, EInkShape)
                        .border(1.5.dp, EInkColors.Black, EInkShape)
                )
            }
        }
    } else {
        val ratio = (current.toFloat() / safeTarget.toFloat()).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .background(EInkColors.White, EInkShape)
                .border(1.5.dp, EInkColors.Black, EInkShape)
        ) {
            if (ratio > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(ratio)
                        .height(12.dp)
                        .background(EInkColors.Black)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotepadQueueStrip(
    queuedWords: List<com.goldlist.eink.logic.NotepadLine>,
    activeWord: String?,
    enabled: Boolean,
    strings: AppStrings,
    onSelectWord: (String) -> Unit,
    onMarkSelectedUsed: () -> Unit
) {
    EInkCardBox(borderWidth = 1.5.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = strings.notepadQueueHeader(queuedWords.size),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.weight(1f)
            )
            if (activeWord != null) {
                EInkSmallButton(
                    text = strings.notepadMarkUsed,
                    selected = true,
                    enabled = enabled,
                    onClick = onMarkSelectedUsed
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            queuedWords.take(8).forEach { line ->
                val isActive = activeWord.equals(line.text, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .background(
                            if (isActive) EInkColors.Black else EInkColors.White,
                            EInkShape
                        )
                        .border(1.5.dp, EInkColors.Black, EInkShape)
                        .clickable(enabled = enabled) {
                            onSelectWord(line.text)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "☐ ${line.text}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = if (isActive) EInkColors.White else EInkColors.Black
                        )
                    )
                }
            }
        }
    }
}
