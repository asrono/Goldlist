package com.goldlist.eink.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.ui.components.EInkCardBox
import com.goldlist.eink.ui.components.EInkPaginator
import com.goldlist.eink.ui.components.EInkTopBar
import com.goldlist.eink.ui.i18n.AppStrings
import com.goldlist.eink.ui.theme.EInkColors
import kotlin.math.ceil

private const val LEARNED_CARDS_PER_PAGE = 4

@Composable
fun LearnedWordsScreen(
    notebookId: String,
    state: GoldlistState,
    strings: AppStrings,
    onBack: () -> Unit
) {
    val notebook = state.notebooks.firstOrNull { it.id == notebookId } ?: return
    var learnedPage by remember(notebookId) { mutableIntStateOf(0) }

    val learnedItems = state.learned
        .filter { it.notebookId == notebookId }
        .reversed()

    val totalPages = if (learnedItems.isEmpty()) 1 else ceil(learnedItems.size / LEARNED_CARDS_PER_PAGE.toDouble()).toInt()
    val safePage = learnedPage.coerceIn(0, totalPages - 1)
    if (safePage != learnedPage) learnedPage = safePage
    val pageItems = learnedItems.drop(safePage * LEARNED_CARDS_PER_PAGE).take(LEARNED_CARDS_PER_PAGE)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
    ) {
        EInkTopBar(
            title = strings.learnedScreenTitle,
            subtitle = "${notebook.name} · ${strings.learnedCount(learnedItems.size)}",
            backLabel = strings.back,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (learnedItems.isEmpty()) {
                EInkCardBox {
                    Text(text = strings.emptyLearnedTitle, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = strings.emptyLearnedBody, style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    pageItems.forEach { entry ->
                        EInkCardBox {
                            Text(
                                text = entry.card.nativeSentence,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = entry.card.targetSentence,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.learnedAtStageLabel(strings.stageLabel(entry.learnedAtStage)),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            EInkPaginator(
                currentPage = safePage,
                totalPages = totalPages,
                prevLabel = strings.prev,
                nextLabel = strings.next,
                onPageChange = { learnedPage = it }
            )
        }
    }
}
