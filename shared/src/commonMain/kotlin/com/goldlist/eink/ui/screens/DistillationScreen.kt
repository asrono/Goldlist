package com.goldlist.eink.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goldlist.eink.logic.GoldlistEngine
import com.goldlist.eink.logic.SentenceMatcher
import com.goldlist.eink.model.AppLanguage
import com.goldlist.eink.model.DistillationResult
import com.goldlist.eink.model.GoldlistList
import com.goldlist.eink.ui.components.EInkCardBox
import com.goldlist.eink.ui.components.EInkPrimaryButton
import com.goldlist.eink.ui.components.EInkSecondaryButton
import com.goldlist.eink.ui.components.EInkTextField
import com.goldlist.eink.ui.components.EInkTopBar
import com.goldlist.eink.ui.i18n.AppStrings
import com.goldlist.eink.ui.theme.EInkColors

private enum class CardPhase {
    PROMPT,
    REVEALED,
    RETYPE
}

@Composable
fun DistillationScreen(
    list: GoldlistList?,
    language: AppLanguage,
    maxDistillations: Int,
    result: DistillationResult?,
    strings: AppStrings,
    onRecordDecision: (cardId: String, knewIt: Boolean) -> Unit,
    onExit: () -> Unit
) {
    if (result != null) {
        DistillationSummaryView(
            result = result,
            strings = strings,
            onDone = onExit
        )
        return
    }

    if (list == null) {
        onExit()
        return
    }

    val nextCard = list.cards.firstOrNull { it.id !in list.pendingDecisions }
    if (nextCard == null) {
        onExit()
        return
    }

    val currentIndex = list.pendingDecisions.size + 1
    val totalCards = list.cards.size
    val isFinal = list.stage >= maxDistillations
    val dateTitle = GoldlistEngine.formatListName(list, language)
    val stageTitle = "$dateTitle  ·  ${strings.distillationArrow(list.stage, isFinal)}"

    var phase by remember(nextCard.id) { mutableStateOf(CardPhase.PROMPT) }
    var retypeInput by remember(nextCard.id) { mutableStateOf("") }

    LaunchedEffect(nextCard.id) {
        phase = CardPhase.PROMPT
        retypeInput = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
            .imePadding()
    ) {
        EInkTopBar(
            title = stageTitle,
            subtitle = strings.cardProgress(currentIndex, totalCards),
            backLabel = strings.pause,
            onBack = onExit
        )

        when (phase) {
            CardPhase.PROMPT -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.height(12.dp))

                    EInkCardBox(borderWidth = 2.dp) {
                        Text(
                            text = strings.nativePromptHeader,
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (nextCard.keywordNative.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = nextCard.keywordNative,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = nextCard.nativeSentence,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 23.sp,
                                lineHeight = 32.sp
                            )
                        )
                    }

                    EInkPrimaryButton(
                        text = strings.showAnswer,
                        onClick = { phase = CardPhase.REVEALED },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            CardPhase.REVEALED -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EInkCardBox(borderWidth = 1.dp) {
                            Text(
                                text = strings.nativePromptHeader,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = nextCard.nativeSentence,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp)
                            )
                        }

                        EInkCardBox(borderWidth = 2.5.dp) {
                            Text(
                                text = strings.targetAnswerHeader,
                                style = MaterialTheme.typography.labelSmall
                            )
                            if (nextCard.keywordTarget.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = nextCard.keywordTarget,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = nextCard.targetSentence,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 23.sp,
                                    lineHeight = 32.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EInkPrimaryButton(
                            text = strings.iKnewIt,
                            onClick = { onRecordDecision(nextCard.id, true) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        EInkSecondaryButton(
                            text = strings.notYetRetype,
                            onClick = {
                                retypeInput = ""
                                phase = CardPhase.RETYPE
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            CardPhase.RETYPE -> {
                val feedback = SentenceMatcher.evaluate(retypeInput, nextCard.targetSentence)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = strings.retypeInstruction,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    EInkCardBox(borderWidth = 2.dp) {
                        Text(
                            text = nextCard.nativeSentence,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = nextCard.targetSentence,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 20.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }

                    EInkTextField(
                        value = retypeInput,
                        onValueChange = { retypeInput = it },
                        label = strings.retypeFieldLabel,
                        placeholder = strings.retypePlaceholder,
                        minLines = 2
                    )

                    val statusLine = when {
                        feedback.isMatch -> strings.retypeMatchOk
                        feedback.firstMismatchExpectedWord != null ->
                            strings.retypeCheckWord(feedback.firstMismatchExpectedWord)
                        else -> strings.retypeKeepTyping
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = if (feedback.isMatch) FontWeight.Bold else FontWeight.Normal
                        )
                    )

                    EInkPrimaryButton(
                        text = strings.saveAndContinue,
                        enabled = feedback.isMatch,
                        onClick = { onRecordDecision(nextCard.id, false) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun DistillationSummaryView(
    result: DistillationResult,
    strings: AppStrings,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
    ) {
        EInkTopBar(title = strings.distillationCompleteTitle)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            EInkCardBox(borderWidth = 2.dp) {
                Text(
                    text = strings.summaryLearned(result.learnedCount),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(12.dp))
                when {
                    result.forwardedCount == 0 -> {
                        Text(
                            text = strings.summaryAllLearned,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    result.isFinalRound -> {
                        Text(
                            text = strings.summaryFinishedFinal(result.forwardedCount),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    result.nextStage != null -> {
                        Text(
                            text = strings.summaryMovedNext(
                                result.forwardedCount,
                                result.nextStage,
                                result.nextWaitDays
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            EInkPrimaryButton(
                text = strings.backToNotebook,
                onClick = onDone,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
