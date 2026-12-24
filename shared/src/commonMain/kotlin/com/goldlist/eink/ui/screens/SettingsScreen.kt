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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goldlist.eink.logic.GoldlistEngine
import com.goldlist.eink.model.AiModelTier
import com.goldlist.eink.model.AppLanguage
import com.goldlist.eink.model.AppSettings
import com.goldlist.eink.ui.components.EInkCardBox
import com.goldlist.eink.ui.components.EInkPrimaryButton
import com.goldlist.eink.ui.components.EInkShape
import com.goldlist.eink.ui.components.EInkSmallButton
import com.goldlist.eink.ui.components.EInkStepperRow
import com.goldlist.eink.ui.components.EInkTextField
import com.goldlist.eink.ui.components.EInkTopBar
import com.goldlist.eink.ui.i18n.AppStrings
import com.goldlist.eink.ui.theme.EInkColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    strings: AppStrings,
    syncStatusText: String?,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onBack: () -> Unit
) {
    var showApiKey by remember { mutableStateOf(false) }
    var showGithubToken by remember { mutableStateOf(false) }
    var newInterestText by remember { mutableStateOf("") }

    fun addInterest() {
        val parts = newInterestText
            .split(",", ";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) return
        val existingLower = settings.interests.map { it.lowercase() }.toSet()
        val toAdd = parts.filter { it.lowercase() !in existingLower }
        if (toAdd.isNotEmpty()) {
            onUpdateSettings(settings.copy(interests = settings.interests + toAdd))
        }
        newInterestText = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EInkColors.White)
            .imePadding()
    ) {
        EInkTopBar(
            title = strings.settings,
            backLabel = strings.back,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Language selector (EN / NL / DE)
            EInkCardBox {
                Text(
                    text = strings.settingsLanguageHeader,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        EInkSmallButton(
                            text = lang.nativeLabel,
                            selected = settings.language == lang,
                            onClick = { onUpdateSettings(settings.copy(language = lang)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Sync (Private GitHub Gist)
            EInkCardBox {
                Text(
                    text = strings.settingsSyncHeader,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.settingsSyncSub,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkTextField(
                        value = settings.githubToken,
                        onValueChange = { onUpdateSettings(settings.copy(githubToken = it.trim())) },
                        label = strings.githubTokenLabel,
                        placeholder = strings.githubTokenPlaceholder,
                        singleLine = true,
                        visualTransformation = if (showGithubToken) VisualTransformation.None else PasswordVisualTransformation(),
                        capitalization = KeyboardCapitalization.None,
                        modifier = Modifier.weight(1f)
                    )
                    EInkSmallButton(
                        text = if (showGithubToken) strings.hideKey else strings.showKey,
                        onClick = { showGithubToken = !showGithubToken }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.githubTokenHint,
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "${strings.githubGistIdLabel}: ${
                        settings.githubGistId.ifBlank { strings.githubGistIdAuto }
                    }",
                    style = MaterialTheme.typography.labelSmall
                )

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.autoSyncLabel,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.autoSyncSub,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    EInkSmallButton(
                        text = if (settings.autoSync) strings.onLabel else strings.offLabel,
                        selected = settings.autoSync,
                        onClick = { onUpdateSettings(settings.copy(autoSync = !settings.autoSync)) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                EInkPrimaryButton(
                    text = if (isSyncing) strings.syncingLabel else strings.syncNowButton,
                    enabled = settings.hasGitHubSyncConfigured() && !isSyncing,
                    onClick = onSyncNow,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!syncStatusText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = syncStatusText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            // 3. AI Assistant Settings (Cheap vs Pro + Gemini API Key + Native Language)
            EInkCardBox {
                Text(
                    text = strings.settingsAiHeader,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = strings.aiModelTierLabel,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AiTierOptionCard(
                        title = strings.aiTierCheapLabel,
                        subtitle = strings.aiTierCheapSub,
                        selected = settings.aiModelTier == AiModelTier.CHEAP,
                        onClick = { onUpdateSettings(settings.copy(aiModelTier = AiModelTier.CHEAP)) }
                    )
                    AiTierOptionCard(
                        title = strings.aiTierProLabel,
                        subtitle = strings.aiTierProSub,
                        selected = settings.aiModelTier == AiModelTier.PRO,
                        onClick = { onUpdateSettings(settings.copy(aiModelTier = AiModelTier.PRO)) }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkTextField(
                        value = settings.geminiApiKey,
                        onValueChange = { onUpdateSettings(settings.copy(geminiApiKey = it.trim())) },
                        label = strings.geminiApiKeyLabel,
                        placeholder = strings.geminiApiKeyPlaceholder,
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        capitalization = KeyboardCapitalization.None,
                        modifier = Modifier.weight(1f)
                    )
                    EInkSmallButton(
                        text = if (showApiKey) strings.hideKey else strings.showKey,
                        onClick = { showApiKey = !showApiKey }
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.geminiApiKeyHint,
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                Spacer(modifier = Modifier.height(12.dp))

                EInkTextField(
                    value = settings.nativeLanguageName,
                    onValueChange = { onUpdateSettings(settings.copy(nativeLanguageName = it)) },
                    label = strings.nativeLanguageLabel,
                    placeholder = "${settings.language.nativeLabel} (${strings.nativeLanguagePlaceholder})",
                    singleLine = true
                )
            }

            // 4. Interests List
            EInkCardBox {
                Text(
                    text = strings.interestsHeader,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.interestsSub,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EInkTextField(
                        value = newInterestText,
                        onValueChange = { newInterestText = it },
                        label = strings.addInterestLabel,
                        placeholder = strings.addInterestPlaceholder,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    EInkSmallButton(
                        text = strings.addButton,
                        enabled = newInterestText.isNotBlank(),
                        selected = newInterestText.isNotBlank(),
                        onClick = { addInterest() }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                if (settings.interests.isEmpty()) {
                    Text(
                        text = strings.noInterestsYet,
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        settings.interests.forEach { interest ->
                            Box(
                                modifier = Modifier
                                    .background(EInkColors.White, EInkShape)
                                    .border(1.5.dp, EInkColors.Black, EInkShape)
                                    .clickable {
                                        onUpdateSettings(
                                            settings.copy(
                                                interests = settings.interests.filterNot { it == interest }
                                            )
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "$interest  ×",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }
                }
            }

            // 5. Goldlist Rules
            EInkCardBox {
                Text(
                    text = strings.settingsRulesHeader,
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.height(8.dp))

                EInkStepperRow(
                    label = strings.settingListSizeLabel,
                    subtitle = strings.settingListSizeSub,
                    valueText = settings.defaultListSize.toString(),
                    canDecrement = settings.defaultListSize > 1,
                    canIncrement = settings.defaultListSize < 50,
                    onDecrement = {
                        onUpdateSettings(settings.copy(defaultListSize = settings.defaultListSize - 1))
                    },
                    onIncrement = {
                        onUpdateSettings(settings.copy(defaultListSize = settings.defaultListSize + 1))
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 10, 15, 20).forEach { preset ->
                        EInkSmallButton(
                            text = preset.toString(),
                            selected = settings.defaultListSize == preset,
                            onClick = { onUpdateSettings(settings.copy(defaultListSize = preset)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                Spacer(modifier = Modifier.height(8.dp))

                EInkStepperRow(
                    label = strings.settingWaitDaysLabel,
                    subtitle = strings.settingWaitDaysSub,
                    valueText = strings.daysShort(settings.waitDays),
                    canDecrement = settings.waitDays > 0,
                    canIncrement = settings.waitDays < 60,
                    onDecrement = {
                        onUpdateSettings(settings.copy(waitDays = settings.waitDays - 1))
                    },
                    onIncrement = {
                        onUpdateSettings(settings.copy(waitDays = settings.waitDays + 1))
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(7, 14, 21).forEach { preset ->
                        EInkSmallButton(
                            text = strings.daysShort(preset),
                            selected = settings.waitDays == preset,
                            onClick = { onUpdateSettings(settings.copy(waitDays = preset)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                Spacer(modifier = Modifier.height(8.dp))

                EInkStepperRow(
                    label = strings.settingMaxMissedLabel,
                    subtitle = strings.settingMaxMissedSub(GoldlistEngine.minCatchUpRestDays(settings)),
                    valueText = strings.daysShort(settings.maxMissedDays),
                    canDecrement = settings.maxMissedDays > 0,
                    canIncrement = settings.maxMissedDays < 7,
                    onDecrement = {
                        onUpdateSettings(settings.copy(maxMissedDays = settings.maxMissedDays - 1))
                    },
                    onIncrement = {
                        onUpdateSettings(settings.copy(maxMissedDays = settings.maxMissedDays + 1))
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                Spacer(modifier = Modifier.height(8.dp))

                EInkStepperRow(
                    label = strings.settingMaxAdvanceLabel,
                    subtitle = strings.settingMaxAdvanceSub,
                    valueText = strings.daysShort(settings.maxAdvanceDays),
                    canDecrement = settings.maxAdvanceDays > 0,
                    canIncrement = settings.maxAdvanceDays < 14,
                    onDecrement = {
                        onUpdateSettings(settings.copy(maxAdvanceDays = settings.maxAdvanceDays - 1))
                    },
                    onIncrement = {
                        onUpdateSettings(settings.copy(maxAdvanceDays = settings.maxAdvanceDays + 1))
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = strings.settingStudyDaysLabel,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = strings.settingStudyDaysSub,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    strings.weekdayShortHeaders.forEachIndexed { idx, label ->
                        val isoDow = idx + 1
                        val isSelected = isoDow in settings.studyDays
                        val canDisable = settings.studyDays.size > 1
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 42.dp)
                                .background(
                                    if (isSelected) EInkColors.Black else EInkColors.White,
                                    EInkShape
                                )
                                .border(1.5.dp, EInkColors.Black, EInkShape)
                                .clickable {
                                    val nextDays = if (isSelected) {
                                        if (canDisable) settings.studyDays - isoDow else settings.studyDays
                                    } else {
                                        settings.studyDays + isoDow
                                    }
                                    onUpdateSettings(settings.copy(studyDays = nextDays))
                                }
                                .padding(horizontal = 2.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isSelected) EInkColors.White else EInkColors.Black
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val everyDay = setOf(1, 2, 3, 4, 5, 6, 7)
                    val weekdays = setOf(1, 2, 3, 4, 5)
                    EInkSmallButton(
                        text = strings.presetEveryDay,
                        selected = settings.studyDays == everyDay,
                        onClick = { onUpdateSettings(settings.copy(studyDays = everyDay)) },
                        modifier = Modifier.weight(1f)
                    )
                    EInkSmallButton(
                        text = strings.presetWeekdays,
                        selected = settings.studyDays == weekdays,
                        onClick = { onUpdateSettings(settings.copy(studyDays = weekdays)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                Spacer(modifier = Modifier.height(8.dp))

                EInkStepperRow(
                    label = strings.settingDistillationsLabel,
                    subtitle = strings.settingDistillationsSub,
                    valueText = settings.maxDistillations.toString(),
                    canDecrement = settings.maxDistillations > 1,
                    canIncrement = settings.maxDistillations < 10,
                    onDecrement = {
                        onUpdateSettings(settings.copy(maxDistillations = settings.maxDistillations - 1))
                    },
                    onIncrement = {
                        onUpdateSettings(settings.copy(maxDistillations = settings.maxDistillations + 1))
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = EInkColors.Black)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.settingEarlyDistillLabel,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.settingEarlyDistillSub,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    EInkSmallButton(
                        text = if (settings.allowEarlyDistillation) strings.onLabel else strings.offLabel,
                        selected = settings.allowEarlyDistillation,
                        onClick = {
                            onUpdateSettings(
                                settings.copy(allowEarlyDistillation = !settings.allowEarlyDistillation)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AiTierOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) EInkColors.Black else EInkColors.White
    val fg = if (selected) EInkColors.White else EInkColors.Black
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg, EInkShape)
            .border(if (selected) 2.dp else 1.5.dp, EInkColors.Black, EInkShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                color = fg,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium.copy(color = fg)
        )
    }
}
