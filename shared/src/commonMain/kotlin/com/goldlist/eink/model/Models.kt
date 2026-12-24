package com.goldlist.eink.model

import com.goldlist.eink.platform.currentTimeMillis
import com.goldlist.eink.platform.randomUuid

enum class AppLanguage(val code: String, val nativeLabel: String) {
    EN("en", "English"),
    NL("nl", "Nederlands"),
    DE("de", "Deutsch");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN

        fun fromSystemLocale(languageCode: String?): AppLanguage =
            when (languageCode?.lowercase()) {
                "nl" -> NL
                "de" -> DE
                else -> EN
            }
    }
}

enum class AiModelTier(val code: String, val primaryModelId: String, val fallbackModelId: String) {
    CHEAP("cheap", "gemini-2.5-flash-lite", "gemini-flash-latest"),
    PRO("pro", "gemini-2.5-pro", "gemini-pro-latest");

    companion object {
        fun fromCode(code: String?): AiModelTier =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: CHEAP
    }
}

data class AiSentenceSuggestion(
    val nativeSentence: String,
    val targetSentence: String,
    val keywordNative: String = "",
    val keywordTarget: String = "",
    val topic: String = ""
)

sealed interface AiGenerationOutcome {
    data class Success(val suggestions: List<AiSentenceSuggestion>, val usedModel: String) : AiGenerationOutcome
    data class Error(val code: AiErrorCode, val detail: String = "") : AiGenerationOutcome
}

enum class AiErrorCode {
    MISSING_API_KEY,
    UNAUTHORIZED,
    RATE_LIMITED,
    NETWORK,
    PARSE_FAILED,
    HTTP_ERROR
}

sealed interface SyncOutcome {
    data class Success(
        val mergedState: GoldlistState,
        val gistId: String,
        val syncedAtMillis: Long
    ) : SyncOutcome

    data class Error(val code: SyncErrorCode, val detail: String = "") : SyncOutcome
}

enum class SyncErrorCode {
    MISSING_TOKEN,
    UNAUTHORIZED,
    NOT_FOUND,
    NETWORK,
    HTTP_ERROR,
    PARSE_FAILED
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.EN,
    val defaultListSize: Int = 5,
    val waitDays: Int = 14,
    val maxMissedDays: Int = 2,
    val maxAdvanceDays: Int = 3,
    val maxDistillations: Int = 6,
    val studyDays: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7), // ISO 1=Mon..7=Sun
    val allowEarlyDistillation: Boolean = false,
    val aiModelTier: AiModelTier = AiModelTier.CHEAP,
    val geminiApiKey: String = "", // Device-local secret, never synced to Gist
    val nativeLanguageName: String = "",
    val interests: List<String> = emptyList(),
    val githubToken: String = "", // Device-local secret, never synced to Gist
    val githubGistId: String = "", // Device-local discovered/saved Gist ID
    val autoSync: Boolean = true,
    val updatedAtMillis: Long = 0L
) {
    fun effectiveNativeLanguage(): String =
        nativeLanguageName.trim().ifEmpty { language.nativeLabel }

    fun hasGitHubSyncConfigured(): Boolean = githubToken.isNotBlank()
}

enum class ListStatus {
    DRAFT,
    RESTING,
    COMPLETED;

    companion object {
        fun fromName(name: String?): ListStatus =
            entries.firstOrNull { it.name == name } ?: DRAFT
    }
}

data class Notebook(
    val id: String = randomUuid(),
    val name: String,
    val createdAtMillis: Long = currentTimeMillis(),
    val updatedAtMillis: Long = createdAtMillis,
    val lastActivityEpochDay: Long? = null,
    val lastHeadlistEpochDay: Long? = null,
    val pausedSinceEpochDay: Long? = null,
    val distillationDays: Set<Long> = emptySet(),
    val notepadText: String = "",
    val notepadUpdatedAtMillis: Long = 0L
)

enum class DayCellStatus {
    FUTURE,
    REST_DAY,
    EMPTY,
    HAS_LIST // Has a sealed Headlist for this day — uses learnedWords/totalWords & distillationsDone
}

data class MatrixDayCell(
    val epochDay: Long,
    val status: DayCellStatus,
    val isToday: Boolean,
    val distillationsDone: Int = 0,
    val learnedWords: Int = 0,
    val totalWords: Int = 0
)

enum class DayBucketKind {
    MISSED,
    TODAY,
    UPCOMING
}

data class StageTaskGroup(
    val stageLabelNumber: Int, // 1 for D1 (Headlist -> D1), 2 for D2 (D1 -> D2), etc.
    val isFinalCheck: Boolean,
    val lists: List<GoldlistList>
)

data class DayAgendaSection(
    val epochDay: Long,
    val kind: DayBucketKind,
    val isRestDay: Boolean,
    val needsNewHeadlist: Boolean,
    val headlistCompleted: Boolean,
    val existingDraft: GoldlistList?,
    val stageGroups: List<StageTaskGroup>
)

data class GoldlistCard(
    val id: String = randomUuid(),
    val nativeSentence: String,
    val targetSentence: String,
    val keywordTarget: String = "",
    val keywordNative: String = ""
)

data class GoldlistList(
    val id: String = randomUuid(),
    val notebookId: String,
    val number: Int,
    val dateEpochDay: Long = 0L, // Calendar day this Headlist represents (its display name)
    val sameDayIndex: Int = 1, // 1 for first list of that day, 2 for "(2)", etc.
    val scheduleAnchorEpochDay: Long = dateEpochDay, // Rhythm anchor; shifts on pause resume
    val dueEpochDay: Long? = null, // Exact unlock day for RESTING lists
    val originalCardCount: Int = 0, // Card count when Headlist was sealed (for exact N-slice Pacman)
    val stage: Int = 0, // 0 = Headlist, 1 = D1, ..., 6 = D6
    val status: ListStatus = ListStatus.DRAFT,
    val createdAtMillis: Long = currentTimeMillis(),
    val updatedAtMillis: Long = createdAtMillis,
    val sealedEpochDay: Long? = null,
    val cards: List<GoldlistCard> = emptyList(),
    val pendingDecisions: Map<String, Boolean> = emptyMap()
)

data class LearnedEntry(
    val id: String = randomUuid(),
    val notebookId: String,
    val card: GoldlistCard,
    val learnedEpochDay: Long,
    val learnedAtStage: Int
)

data class DistillationResult(
    val notebookId: String,
    val listDateEpochDay: Long,
    val sameDayIndex: Int,
    val completedStage: Int,
    val learnedCount: Int,
    val forwardedCount: Int,
    val isFinalRound: Boolean,
    val nextStage: Int?,
    val nextWaitDays: Int
)

data class GoldlistState(
    val settings: AppSettings = AppSettings(),
    val notebooks: List<Notebook> = emptyList(),
    val lists: List<GoldlistList> = emptyList(),
    val learned: List<LearnedEntry> = emptyList(),
    val deletedIds: Map<String, Long> = emptyMap()
)
