package com.goldlist.eink.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goldlist.eink.logic.NotepadParser
import com.goldlist.eink.logic.NotepadStatus
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.ui.components.EInkCardBox
import com.goldlist.eink.ui.components.EInkPrimaryButton
import com.goldlist.eink.ui.components.EInkSecondaryButton
import com.goldlist.eink.ui.components.EInkSmallButton
import com.goldlist.eink.ui.components.EInkTextField
import com.goldlist.eink.ui.components.EInkTopBar
import com.goldlist.eink.ui.i18n.AppStrings
import com.goldlist.eink.ui.theme.EInkColors

private val EInkDoneColor = Color(0xFF555555)

@Composable
fun NotepadScreen(
    notebookId: String,
    state: GoldlistState,
    strings: AppStrings,
    onBack: () -> Unit,
    onAddNotepadWords: (String) -> Unit,
    onSaveNotepadRawText: (String) -> Unit,
    onToggleNotepadLine: (Int) -> Unit
) {
    val notebook = state.notebooks.firstOrNull { it.id == notebookId } ?: return
    var quickNotepadInput by remember { mutableStateOf("") }
    var rawEditMode by remember { mutableStateOf(false) }
    var rawEditText by remember { mutableStateOf("") }

    val notepadLines = NotepadParser.parse(notebook.notepadText)
    val queuedCount = notepadLines.count { it.status == NotepadStatus.QUEUED }
    val doneCount = notepadLines.count { it.status == NotepadStatus.DONE }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
            .imePadding()
    ) {
        EInkTopBar(
            title = strings.notepadScreenTitle,
            subtitle = notebook.name,
            backLabel = strings.back,
            onBack = onBack
        )

        if (rawEditMode) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.notepadRawHint,
                    style = MaterialTheme.typography.bodyMedium
                )
                EInkTextField(
                    value = rawEditText,
                    onValueChange = { rawEditText = it },
                    label = strings.notepadScreenTitle.uppercase(),
                    placeholder = strings.notepadAddPlaceholder,
                    minLines = 12
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EInkSecondaryButton(
                        text = strings.cancel,
                        onClick = { rawEditMode = false },
                        modifier = Modifier.weight(1f)
                    )
                    EInkPrimaryButton(
                        text = strings.save,
                        onClick = {
                            onSaveNotepadRawText(rawEditText)
                            rawEditMode = false
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkTextField(
                        value = quickNotepadInput,
                        onValueChange = { quickNotepadInput = it },
                        label = strings.notepadAddLabel,
                        placeholder = strings.notepadAddPlaceholder,
                        minLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    EInkSmallButton(
                        text = strings.addButton,
                        enabled = quickNotepadInput.isNotBlank(),
                        selected = quickNotepadInput.isNotBlank(),
                        onClick = {
                            onAddNotepadWords(quickNotepadInput)
                            quickNotepadInput = ""
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.notepadStats(queuedCount, doneCount),
                        style = MaterialTheme.typography.labelSmall
                    )
                    EInkSmallButton(
                        text = strings.notepadEditRaw,
                        onClick = {
                            rawEditText = notebook.notepadText
                            rawEditMode = true
                        }
                    )
                }

                if (notepadLines.isEmpty()) {
                    EInkCardBox {
                        Text(text = strings.notepadEmptyTitle, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = strings.notepadEmptyBody, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    EInkCardBox(borderWidth = 1.5.dp) {
                        notepadLines.forEachIndexed { idx, line ->
                            val isDone = line.status == NotepadStatus.DONE
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleNotepadLine(line.index) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = line.status.symbol,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDone) EInkDoneColor else EInkColors.Black
                                    )
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = if (isDone) FontWeight.Normal else FontWeight.SemiBold,
                                        color = if (isDone) EInkDoneColor else EInkColors.Black,
                                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                )
                            }
                            if (idx < notepadLines.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}
