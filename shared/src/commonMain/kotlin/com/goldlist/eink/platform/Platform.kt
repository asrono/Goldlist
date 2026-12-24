package com.goldlist.eink.platform

import com.goldlist.eink.model.AiGenerationOutcome
import com.goldlist.eink.model.AiModelTier
import com.goldlist.eink.model.AppLanguage
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.model.SyncOutcome

expect fun randomUuid(): String
expect fun currentEpochDay(): Long
expect fun currentTimeMillis(): Long
expect fun formatTimeHm(epochMillis: Long): String
expect fun formatShortDate(epochDay: Long, language: AppLanguage, referenceEpochDay: Long = currentEpochDay()): String

expect fun generateAiSentences(
    apiKey: String,
    tier: AiModelTier,
    query: String,
    nativeLanguage: String,
    targetLanguage: String,
    interests: List<String>,
    uiLanguage: AppLanguage
): AiGenerationOutcome

expect fun syncStateWithGitHubGist(
    localState: GoldlistState
): SyncOutcome
