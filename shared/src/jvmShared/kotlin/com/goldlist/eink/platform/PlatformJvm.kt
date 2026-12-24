package com.goldlist.eink.platform

import com.goldlist.eink.data.GeminiSentenceClient
import com.goldlist.eink.data.GitHubGistSyncClient
import com.goldlist.eink.model.AiGenerationOutcome
import com.goldlist.eink.model.AiModelTier
import com.goldlist.eink.model.AppLanguage
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.model.SyncOutcome
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

actual fun randomUuid(): String = UUID.randomUUID().toString()

actual fun currentEpochDay(): Long = LocalDate.now().toEpochDay()

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun formatTimeHm(epochMillis: Long): String {
    val time = Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
    return time.format(DateTimeFormatter.ofPattern("HH:mm"))
}

actual fun formatShortDate(
    epochDay: Long,
    language: AppLanguage,
    referenceEpochDay: Long
): String {
    val date = LocalDate.ofEpochDay(epochDay)
    val refYear = LocalDate.ofEpochDay(referenceEpochDay).year
    val includeYear = date.year != refYear

    return when (language) {
        AppLanguage.NL -> {
            val months = arrayOf("jan", "feb", "mrt", "apr", "mei", "jun", "jul", "aug", "sep", "okt", "nov", "dec")
            val m = months[date.monthValue - 1]
            if (includeYear) "${date.dayOfMonth} $m ${date.year}" else "${date.dayOfMonth} $m"
        }
        AppLanguage.DE -> {
            val months = arrayOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")
            val m = months[date.monthValue - 1]
            if (includeYear) "${date.dayOfMonth}. $m ${date.year}" else "${date.dayOfMonth}. $m"
        }
        AppLanguage.EN -> {
            val pattern = if (includeYear) "MMM d, yyyy" else "MMM d"
            date.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
        }
    }
}

actual fun generateAiSentences(
    apiKey: String,
    tier: AiModelTier,
    query: String,
    nativeLanguage: String,
    targetLanguage: String,
    interests: List<String>,
    uiLanguage: AppLanguage
): AiGenerationOutcome = GeminiSentenceClient.generateSuggestions(
    apiKey = apiKey,
    tier = tier,
    query = query,
    nativeLanguage = nativeLanguage,
    targetLanguage = targetLanguage,
    interests = interests,
    uiLanguage = uiLanguage
)

actual fun syncStateWithGitHubGist(
    localState: GoldlistState
): SyncOutcome = GitHubGistSyncClient.sync(localState)
