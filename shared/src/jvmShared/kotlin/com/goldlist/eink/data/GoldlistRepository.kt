package com.goldlist.eink.data

import com.goldlist.eink.model.AiModelTier
import com.goldlist.eink.model.AppLanguage
import com.goldlist.eink.model.AppSettings
import com.goldlist.eink.model.GoldlistCard
import com.goldlist.eink.model.GoldlistList
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.model.LearnedEntry
import com.goldlist.eink.model.ListStatus
import com.goldlist.eink.model.Notebook
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

class GoldlistRepository(private val storageDir: File) {

    private val dataFile = File(storageDir, "goldlist_state.json")
    private val backupFile = File(storageDir, "goldlist_state.json.bak")
    private val tempFile = File(storageDir, "goldlist_state.json.tmp")

    @Synchronized
    fun load(): GoldlistState {
        val defaultLang = AppLanguage.fromSystemLocale(Locale.getDefault().language)
        val fallbackState = GoldlistState(settings = AppSettings(language = defaultLang))

        for (candidate in listOf(dataFile, backupFile)) {
            if (!candidate.exists()) continue
            try {
                val content = candidate.readText(Charsets.UTF_8)
                if (content.isNotBlank()) {
                    return deserialize(content, defaultLang)
                }
            } catch (_: Exception) {
                // Try backup if primary file was corrupted
            }
        }
        return fallbackState
    }

    @Synchronized
    fun save(state: GoldlistState) {
        if (!storageDir.exists()) {
            storageDir.mkdirs()
        }
        val jsonText = serialize(state, includeSecrets = true).toString(2)
        tempFile.writeText(jsonText, Charsets.UTF_8)
        if (dataFile.exists()) {
            dataFile.copyTo(backupFile, overwrite = true)
        }
        if (!tempFile.renameTo(dataFile)) {
            dataFile.writeText(jsonText, Charsets.UTF_8)
            tempFile.delete()
        }
    }

    companion object {
        fun serialize(state: GoldlistState, includeSecrets: Boolean = true): JSONObject {
            val root = JSONObject()
            root.put("schemaVersion", 4)

            val interestsArray = JSONArray()
            state.settings.interests.forEach { interestsArray.put(it) }

            val studyDaysArray = JSONArray()
            state.settings.studyDays.sorted().forEach { studyDaysArray.put(it) }

            val settingsJson = JSONObject().apply {
                put("language", state.settings.language.code)
                put("defaultListSize", state.settings.defaultListSize)
                put("waitDays", state.settings.waitDays)
                put("maxMissedDays", state.settings.maxMissedDays)
                put("maxAdvanceDays", state.settings.maxAdvanceDays)
                put("maxDistillations", state.settings.maxDistillations)
                put("studyDays", studyDaysArray)
                put("allowEarlyDistillation", state.settings.allowEarlyDistillation)
                put("aiModelTier", state.settings.aiModelTier.code)
                put("nativeLanguageName", state.settings.nativeLanguageName)
                put("interests", interestsArray)
                put("updatedAtMillis", state.settings.updatedAtMillis)
                if (includeSecrets) {
                    put("geminiApiKey", state.settings.geminiApiKey)
                    put("githubToken", state.settings.githubToken)
                    put("githubGistId", state.settings.githubGistId)
                    put("autoSync", state.settings.autoSync)
                }
            }
            root.put("settings", settingsJson)

            val notebooksArray = JSONArray()
            state.notebooks.forEach { nb ->
                val distDaysArr = JSONArray()
                nb.distillationDays.sorted().forEach { distDaysArr.put(it) }
                notebooksArray.put(
                    JSONObject().apply {
                        put("id", nb.id)
                        put("name", nb.name)
                        put("createdAtMillis", nb.createdAtMillis)
                        put("updatedAtMillis", nb.updatedAtMillis)
                        if (nb.lastActivityEpochDay != null) put("lastActivityEpochDay", nb.lastActivityEpochDay)
                        if (nb.lastHeadlistEpochDay != null) put("lastHeadlistEpochDay", nb.lastHeadlistEpochDay)
                        if (nb.pausedSinceEpochDay != null) put("pausedSinceEpochDay", nb.pausedSinceEpochDay)
                        put("distillationDays", distDaysArr)
                        put("notepadText", nb.notepadText)
                        put("notepadUpdatedAtMillis", nb.notepadUpdatedAtMillis)
                    }
                )
            }
            root.put("notebooks", notebooksArray)

            val listsArray = JSONArray()
            state.lists.forEach { list ->
                val cardsArray = JSONArray()
                list.cards.forEach { cardsArray.put(serializeCard(it)) }

                val decisionsObj = JSONObject()
                list.pendingDecisions.forEach { (cardId, knewIt) ->
                    decisionsObj.put(cardId, knewIt)
                }

                listsArray.put(
                    JSONObject().apply {
                        put("id", list.id)
                        put("notebookId", list.notebookId)
                        put("number", list.number)
                        put("dateEpochDay", list.dateEpochDay)
                        put("sameDayIndex", list.sameDayIndex)
                        put("scheduleAnchorEpochDay", list.scheduleAnchorEpochDay)
                        if (list.dueEpochDay != null) put("dueEpochDay", list.dueEpochDay)
                        put("originalCardCount", list.originalCardCount)
                        put("stage", list.stage)
                        put("status", list.status.name)
                        put("createdAtMillis", list.createdAtMillis)
                        put("updatedAtMillis", list.updatedAtMillis)
                        if (list.sealedEpochDay != null) {
                            put("sealedEpochDay", list.sealedEpochDay)
                        }
                        put("cards", cardsArray)
                        put("pendingDecisions", decisionsObj)
                    }
                )
            }
            root.put("lists", listsArray)

            val learnedArray = JSONArray()
            state.learned.forEach { entry ->
                learnedArray.put(
                    JSONObject().apply {
                        put("id", entry.id)
                        put("notebookId", entry.notebookId)
                        put("card", serializeCard(entry.card))
                        put("learnedEpochDay", entry.learnedEpochDay)
                        put("learnedAtStage", entry.learnedAtStage)
                    }
                )
            }
            root.put("learned", learnedArray)

            val deletedObj = JSONObject()
            state.deletedIds.forEach { (id, ts) ->
                deletedObj.put(id, ts)
            }
            root.put("deletedIds", deletedObj)

            return root
        }

        fun deserialize(jsonText: String, defaultLanguage: AppLanguage = AppLanguage.EN): GoldlistState {
            val root = JSONObject(jsonText)
            val schemaVersion = root.optInt("schemaVersion", 1)

            val sObj = root.optJSONObject("settings")
            val settings = if (sObj != null) {
                val interests = mutableListOf<String>()
                val intArr = sObj.optJSONArray("interests")
                if (intArr != null) {
                    for (i in 0 until intArr.length()) {
                        val item = intArr.optString(i, "").trim()
                        if (item.isNotEmpty()) interests.add(item)
                    }
                }
                val studyDays = mutableSetOf<Int>()
                val sdArr = sObj.optJSONArray("studyDays")
                if (sdArr != null) {
                    for (i in 0 until sdArr.length()) {
                        val d = sdArr.optInt(i, -1)
                        if (d in 1..7) studyDays.add(d)
                    }
                }
                val validStudyDays = studyDays.ifEmpty { setOf(1, 2, 3, 4, 5, 6, 7) }

                val rawDistillations = sObj.optInt("maxDistillations", 6)
                val migratedDistillations = if (schemaVersion < 3 && rawDistillations == 3) 6 else rawDistillations
                AppSettings(
                    language = AppLanguage.fromCode(sObj.optString("language", defaultLanguage.code)),
                    defaultListSize = sObj.optInt("defaultListSize", 5).coerceIn(1, 50),
                    waitDays = sObj.optInt("waitDays", 14).coerceIn(0, 60),
                    maxMissedDays = sObj.optInt("maxMissedDays", 2).coerceIn(0, 7),
                    maxAdvanceDays = sObj.optInt("maxAdvanceDays", 3).coerceIn(0, 14),
                    maxDistillations = migratedDistillations.coerceIn(1, 10),
                    studyDays = validStudyDays,
                    allowEarlyDistillation = sObj.optBoolean("allowEarlyDistillation", false),
                    aiModelTier = AiModelTier.fromCode(sObj.optString("aiModelTier", AiModelTier.CHEAP.code)),
                    geminiApiKey = sObj.optString("geminiApiKey", ""),
                    nativeLanguageName = sObj.optString("nativeLanguageName", ""),
                    interests = interests,
                    githubToken = sObj.optString("githubToken", ""),
                    githubGistId = sObj.optString("githubGistId", ""),
                    autoSync = sObj.optBoolean("autoSync", true),
                    updatedAtMillis = sObj.optLong("updatedAtMillis", 0L)
                )
            } else {
                AppSettings(language = defaultLanguage)
            }

            val notebooks = mutableListOf<Notebook>()
            val nbArr = root.optJSONArray("notebooks") ?: JSONArray()
            for (i in 0 until nbArr.length()) {
                val obj = nbArr.getJSONObject(i)
                val created = obj.optLong("createdAtMillis", 0L)
                val distDays = mutableSetOf<Long>()
                val ddArr = obj.optJSONArray("distillationDays")
                if (ddArr != null) {
                    for (j in 0 until ddArr.length()) {
                        distDays.add(ddArr.optLong(j))
                    }
                }
                notebooks.add(
                    Notebook(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        createdAtMillis = created,
                        updatedAtMillis = obj.optLong("updatedAtMillis", created),
                        lastActivityEpochDay = obj.optNullableLong("lastActivityEpochDay"),
                        lastHeadlistEpochDay = obj.optNullableLong("lastHeadlistEpochDay"),
                        pausedSinceEpochDay = obj.optNullableLong("pausedSinceEpochDay"),
                        distillationDays = distDays,
                        notepadText = obj.optString("notepadText", ""),
                        notepadUpdatedAtMillis = obj.optLong("notepadUpdatedAtMillis", 0L)
                    )
                )
            }

            val lists = mutableListOf<GoldlistList>()
            val listArr = root.optJSONArray("lists") ?: JSONArray()
            for (i in 0 until listArr.length()) {
                val obj = listArr.getJSONObject(i)
                val cards = mutableListOf<GoldlistCard>()
                val cArr = obj.optJSONArray("cards") ?: JSONArray()
                for (j in 0 until cArr.length()) {
                    cards.add(deserializeCard(cArr.getJSONObject(j)))
                }

                val decisions = mutableMapOf<String, Boolean>()
                val dObj = obj.optJSONObject("pendingDecisions")
                if (dObj != null) {
                    val keys = dObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        decisions[key] = dObj.getBoolean(key)
                    }
                }

                val created = obj.optLong("createdAtMillis", 0L)
                val sealedDay = obj.optNullableLong("sealedEpochDay")
                val fallbackEpochDay = sealedDay ?: (if (created > 0L) created / 86_400_000L else 0L)
                val dateDay = obj.optNullableLong("dateEpochDay") ?: fallbackEpochDay
                val anchorDay = obj.optNullableLong("scheduleAnchorEpochDay") ?: dateDay
                val stage = obj.optInt("stage", 0)
                val status = ListStatus.fromName(obj.optString("status", "DRAFT"))
                val dueDay = obj.optNullableLong("dueEpochDay")
                    ?: if (status == ListStatus.RESTING && sealedDay != null) sealedDay + settings.waitDays else null

                lists.add(
                    GoldlistList(
                        id = obj.getString("id"),
                        notebookId = obj.getString("notebookId"),
                        number = obj.optInt("number", 1),
                        dateEpochDay = dateDay,
                        sameDayIndex = obj.optInt("sameDayIndex", 1).coerceAtLeast(1),
                        scheduleAnchorEpochDay = anchorDay,
                        dueEpochDay = dueDay,
                        originalCardCount = obj.optInt("originalCardCount", 0),
                        stage = stage,
                        status = status,
                        createdAtMillis = created,
                        updatedAtMillis = obj.optLong("updatedAtMillis", created),
                        sealedEpochDay = sealedDay,
                        cards = cards,
                        pendingDecisions = decisions
                    )
                )
            }

            val learned = mutableListOf<LearnedEntry>()
            val lArr = root.optJSONArray("learned") ?: JSONArray()
            for (i in 0 until lArr.length()) {
                val obj = lArr.getJSONObject(i)
                learned.add(
                    LearnedEntry(
                        id = obj.getString("id"),
                        notebookId = obj.getString("notebookId"),
                        card = deserializeCard(obj.getJSONObject("card")),
                        learnedEpochDay = obj.optLong("learnedEpochDay", 0L),
                        learnedAtStage = obj.optInt("learnedAtStage", 0)
                    )
                )
            }

            val deletedIds = mutableMapOf<String, Long>()
            val delObj = root.optJSONObject("deletedIds")
            if (delObj != null) {
                val keys = delObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    deletedIds[key] = delObj.optLong(key, 0L)
                }
            }

            return GoldlistState(
                settings = settings,
                notebooks = notebooks,
                lists = lists,
                learned = learned,
                deletedIds = deletedIds
            )
        }

        private fun JSONObject.optNullableLong(key: String): Long? =
            if (has(key) && !isNull(key)) optLong(key) else null

        private fun serializeCard(card: GoldlistCard): JSONObject =
            JSONObject().apply {
                put("id", card.id)
                put("nativeSentence", card.nativeSentence)
                put("targetSentence", card.targetSentence)
                put("keywordTarget", card.keywordTarget)
                put("keywordNative", card.keywordNative)
            }

        private fun deserializeCard(obj: JSONObject): GoldlistCard =
            GoldlistCard(
                id = obj.getString("id"),
                nativeSentence = obj.optString("nativeSentence", ""),
                targetSentence = obj.optString("targetSentence", ""),
                keywordTarget = obj.optString("keywordTarget", ""),
                keywordNative = obj.optString("keywordNative", "")
            )
    }
}
