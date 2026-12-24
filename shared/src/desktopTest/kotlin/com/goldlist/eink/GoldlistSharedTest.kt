package com.goldlist.eink

import com.goldlist.eink.data.GeminiSentenceClient
import com.goldlist.eink.data.GoldlistRepository
import com.goldlist.eink.logic.GoldlistEngine
import com.goldlist.eink.logic.NotepadParser
import com.goldlist.eink.logic.NotepadStatus
import com.goldlist.eink.logic.SentenceMatcher
import com.goldlist.eink.logic.StateMerger
import com.goldlist.eink.model.AiModelTier
import com.goldlist.eink.model.AppLanguage
import com.goldlist.eink.model.AppSettings
import com.goldlist.eink.model.DayBucketKind
import com.goldlist.eink.model.DayCellStatus
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.model.ListStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoldlistSharedTest {

    @Test
    fun defaultSettingsUseFiveSentencesFourteenDaysAndSixDistillations() {
        val state = GoldlistState()
        assertEquals(5, state.settings.defaultListSize)
        assertEquals(14, state.settings.waitDays)
        assertEquals(6, state.settings.maxDistillations)
        assertFalse(state.settings.allowEarlyDistillation)
    }

    @Test
    fun fullGoldlistLifecycleCompletesAfterSixDistillations() {
        var state = GoldlistState()
        val (s1, notebook) = GoldlistEngine.createNotebook(state, "Spaans", nowMillis = 1000L)
        state = s1

        val (s2, draft) = GoldlistEngine.getOrCreateDraftHeadlist(state, notebook.id, todayEpochDay = 100L, nowMillis = 1001L)
        state = s2
        val draftId = draft!!.id

        state = GoldlistEngine.addCardToDraft(state, draftId, "Ik mis mijn vrienden.", "Echo de menos a mis amigos.", nowMillis = 1002L)
        state = GoldlistEngine.addCardToDraft(state, draftId, "Het regent vandaag.", "Hoy llueve.", nowMillis = 1003L)
        state = GoldlistEngine.sealHeadlist(state, draftId, todayEpochDay = 100L, nowMillis = 1004L)

        val sealed = state.lists.first { it.id == draftId }
        assertEquals(ListStatus.RESTING, sealed.status)
        assertFalse(GoldlistEngine.isReadyToDistill(sealed, state.settings, todayEpochDay = 113L))
        assertEquals(1, GoldlistEngine.daysRemaining(sealed, state.settings.waitDays, todayEpochDay = 113L))
        assertTrue(GoldlistEngine.isReadyToDistill(sealed, state.settings, todayEpochDay = 114L))

        val card1 = sealed.cards[0]
        val card2 = sealed.cards[1]
        val (s3, rPartial) = GoldlistEngine.recordDistillationDecision(state, sealed.id, card2.id, knewIt = true, todayEpochDay = 114L)
        assertNull(rPartial)
        val (s4, r0) = GoldlistEngine.recordDistillationDecision(s3, sealed.id, card1.id, knewIt = false, todayEpochDay = 114L)
        state = s4

        assertNotNull(r0)
        assertEquals(1, r0!!.learnedCount)
        assertEquals(1, r0.forwardedCount)
        assertFalse(r0.isFinalRound)
        assertEquals(1, r0.nextStage)
        assertEquals(1, state.learned.size)

        // Advance stages 1 -> 2 -> 3 -> 4 -> 5 -> 6
        var day = 128L
        for (expectedNextStage in 2..6) {
            val currentList = state.lists.first { it.status == ListStatus.RESTING }
            val (nextState, res) = GoldlistEngine.recordDistillationDecision(state, currentList.id, card1.id, knewIt = false, todayEpochDay = day)
            state = nextState
            assertEquals(expectedNextStage, res!!.nextStage)
            assertFalse(res.isFinalRound)
            day += 14L
        }

        // Stage 6 is the final distillation — finishes cleanly with no next list
        val finalStageList = state.lists.first { it.status == ListStatus.RESTING }
        assertEquals(6, finalStageList.stage)
        val (finalState, finalRes) = GoldlistEngine.recordDistillationDecision(state, finalStageList.id, card1.id, knewIt = false, todayEpochDay = day)
        assertTrue(finalRes!!.isFinalRound)
        assertNull(finalRes.nextStage)
        assertTrue(finalState.lists.none { it.status == ListStatus.RESTING })
    }

    @Test
    fun legacySchemaV2MigratesDefaultThreeDistillationsToSix() {
        val oldJson = """{"schemaVersion":2,"settings":{"maxDistillations":3,"defaultListSize":5},"notebooks":[],"lists":[],"learned":[],"silverQueue":[]}"""
        val restored = GoldlistRepository.deserialize(oldJson)
        assertEquals(6, restored.settings.maxDistillations)
    }

    @Test
    fun geminiPromptSpecifiesEightSentencesMaxTwelveWordsAndThreeGeneralFirst() {
        val prompt = GeminiSentenceClient.buildPrompt(
            query = "echar de menos",
            nativeLanguage = "Nederlands",
            targetLanguage = "Spaans",
            interests = listOf("natuurkunde", "koffie"),
            uiLanguage = AppLanguage.NL
        )
        assertTrue(prompt.contains("EXACTLY 8"))
        assertTrue(prompt.contains("MAXIMUM 12 WORDS"))
        assertTrue(prompt.contains("Items 1, 2, and 3: GENERAL"))
        assertTrue(prompt.contains("Items 4, 5, 6, 7, and 8"))
        assertTrue(prompt.contains("natuurkunde, koffie"))
    }

    @Test
    fun sentenceMatcherHandlesCaseQuotesAndTrailingPunctuation() {
        assertTrue(SentenceMatcher.matches("echo de menos a mis amigos", "Echo de menos a mis amigos."))
        assertTrue(SentenceMatcher.matches("  It’s   fine! ", "It's fine"))
        assertTrue(SentenceMatcher.matches("¿Cómo estás?", "Cómo estás"))
        assertFalse(SentenceMatcher.matches("Echo de menos a mi amigo", "Echo de menos a mis amigos."))

        val fb = SentenceMatcher.evaluate("Echo de menos a mi ", "Echo de menos a mis amigos.")
        assertFalse(fb.isMatch)
        assertEquals("mis", fb.firstMismatchExpectedWord)
    }

    @Test
    fun repositoryStripsSecretsWhenSerializingForCloudSync() {
        val state = GoldlistState(
            settings = AppSettings(
                language = AppLanguage.NL,
                defaultListSize = 5,
                aiModelTier = AiModelTier.PRO,
                geminiApiKey = "AIza-SECRET-KEY",
                githubToken = "ghp_SECRET_TOKEN",
                githubGistId = "gist-123",
                interests = listOf("natuurkunde", "koffie")
            )
        )

        val cloudJson = GoldlistRepository.serialize(state, includeSecrets = false).toString()
        assertFalse(cloudJson.contains("AIza-SECRET-KEY"))
        assertFalse(cloudJson.contains("ghp_SECRET_TOKEN"))
        assertTrue(cloudJson.contains("natuurkunde"))

        val localJson = GoldlistRepository.serialize(state, includeSecrets = true).toString()
        val restored = GoldlistRepository.deserialize(localJson)
        assertEquals("AIza-SECRET-KEY", restored.settings.geminiApiKey)
        assertEquals("ghp_SECRET_TOKEN", restored.settings.githubToken)
        assertEquals("gist-123", restored.settings.githubGistId)
        assertEquals(listOf("natuurkunde", "koffie"), restored.settings.interests)
    }

    @Test
    fun stateMergerCombinesNotebooksListsDeletionsAndPreservesLocalSecrets() {
        // Shared base state on phone & laptop
        val (baseWithSpanish, spanishNb) = GoldlistEngine.createNotebook(
            GoldlistState(
                settings = AppSettings(
                    geminiApiKey = "PHONE_GEMINI",
                    githubToken = "PHONE_GH",
                    interests = listOf("fietsen"),
                    updatedAtMillis = 100L
                )
            ),
            "Spaans",
            nowMillis = 100L
        )

        // Phone creates a Headlist in Spanish
        val (phone1, phoneDraft) = GoldlistEngine.getOrCreateDraftHeadlist(baseWithSpanish, spanishNb.id, nowMillis = 200L)
        val phoneState = GoldlistEngine.addCardToDraft(
            phone1,
            phoneDraft!!.id,
            "Ik drink koffie.",
            "Tomo café.",
            nowMillis = 201L
        )

        // Laptop independently adds German notebook and updates interests (newer timestamp)
        val laptopBase = baseWithSpanish.copy(
            settings = baseWithSpanish.settings.copy(
                geminiApiKey = "LAPTOP_GEMINI",
                githubToken = "LAPTOP_GH"
            )
        )
        val (laptop1, germanNb) = GoldlistEngine.createNotebook(laptopBase, "Duits", nowMillis = 300L)
        val laptopState = GoldlistEngine.updateSettings(
            laptop1,
            laptop1.settings.copy(interests = listOf("fietsen", "natuurkunde")),
            nowMillis = 350L
        )

        // Merge on phone
        val mergedOnPhone = StateMerger.merge(phoneState, laptopState)
        assertEquals(2, mergedOnPhone.notebooks.size)
        assertEquals(setOf("Spaans", "Duits"), mergedOnPhone.notebooks.map { it.name }.toSet())
        assertEquals(1, mergedOnPhone.lists.size)
        assertEquals("Tomo café.", mergedOnPhone.lists.first().cards.first().targetSentence)
        // Interests updated from newer laptop settings, while phone's local secrets remain untouched!
        assertEquals(listOf("fietsen", "natuurkunde"), mergedOnPhone.settings.interests)
        assertEquals("PHONE_GEMINI", mergedOnPhone.settings.geminiApiKey)
        assertEquals("PHONE_GH", mergedOnPhone.settings.githubToken)

        // Deleting German notebook on laptop propagates tombstone on next merge
        val laptopAfterDelete = GoldlistEngine.deleteNotebook(mergedOnPhone, germanNb.id, nowMillis = 500L)
        val mergedAfterDelete = StateMerger.merge(mergedOnPhone, laptopAfterDelete)
        assertEquals(1, mergedAfterDelete.notebooks.size)
        assertEquals("Spaans", mergedAfterDelete.notebooks.first().name)
    }

    @Test
    fun missedDaysBackdateNewListsAndResyncToFourteenDayRhythm() {
        var state = GoldlistState() // waitDays = 14, maxMissedDays = 2
        val (s0, nb) = GoldlistEngine.createNotebook(state, "Spaans", nowMillis = 100L)
        state = s0

        // Day 100: create & seal Headlist for Day 100 (due Day 114)
        val (s1, d100) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = 100L)
        state = GoldlistEngine.addCardToDraft(s1, d100!!.id, "Hallo.", "Hola.")
        state = GoldlistEngine.sealHeadlist(state, d100.id, todayEpochDay = 100L)
        assertEquals(100L, state.lists.first().dateEpochDay)
        assertEquals(114L, state.lists.first().dueEpochDay)

        // User forgets Day 101 and Day 102 (2 full missed days <= maxMissedDays 2)
        // Returns on Day 103: should NOT be auto-paused, and missed dates = [101, 102]
        assertFalse(GoldlistEngine.isNotebookPaused(state.notebooks.first(), state.settings, todayEpochDay = 103L))
        assertEquals(listOf(101L, 102L), GoldlistEngine.missedHeadlistDates(state, nb.id, todayEpochDay = 103L))

        // First new list on Day 103 gets name of Day 101, due Day 115 (12 days from Day 103!)
        val (s2, d101) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = 103L)
        assertEquals(101L, d101!!.dateEpochDay)
        state = GoldlistEngine.addCardToDraft(s2, d101.id, "Tot ziens.", "Adiós.")
        state = GoldlistEngine.sealHeadlist(state, d101.id, todayEpochDay = 103L)
        val sealed101 = state.lists.first { it.id == d101.id }
        assertEquals(115L, sealed101.dueEpochDay)
        assertEquals(12, GoldlistEngine.daysRemaining(sealed101, state.settings.waitDays, todayEpochDay = 103L))

        // Next list on Day 103 gets Day 102, due Day 116 (13 days from Day 103)
        val (s3, d102) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = 103L)
        assertEquals(102L, d102!!.dateEpochDay)
        state = GoldlistEngine.addCardToDraft(s3, d102.id, "Bedankt.", "Gracias.")
        state = GoldlistEngine.sealHeadlist(state, d102.id, todayEpochDay = 103L)
        assertEquals(116L, state.lists.first { it.id == d102.id }.dueEpochDay)

        // Third list on Day 103 gets Day 103 (today!), due Day 117 (14 days)
        val (s4, d103) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = 103L)
        assertEquals(103L, d103!!.dateEpochDay)
        state = GoldlistEngine.addCardToDraft(s4, d103.id, "Ja.", "Sí.")
        state = GoldlistEngine.sealHeadlist(state, d103.id, todayEpochDay = 103L)

        // Max 1 Headlist per day: requesting another list for Day 103 returns null!
        val (_, d103Second) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = 103L, preferredDateEpochDay = 103L)
        assertNull(d103Second)

        // Planning ahead for vacation (Day 104, 1 day ahead) works cleanly and is due Day 118!
        val (sAdv, d104) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = 103L, preferredDateEpochDay = 104L)
        assertNotNull(d104)
        assertEquals(104L, d104!!.dateEpochDay)
        state = GoldlistEngine.addCardToDraft(sAdv, d104.id, "Vakantie.", "Vacaciones.")
        state = GoldlistEngine.sealHeadlist(state, d104.id, todayEpochDay = 103L)
        assertEquals(118L, state.lists.first { it.id == d104.id }.dueEpochDay)

        // Late distillation resync: Day 100 list was due Day 114, distilled 2 days late on Day 116
        // Next D2 slot snaps right back to Day 100 + 2*14 = Day 128 (12 days from Day 116!)
        val list100 = state.lists.first { it.id == d100.id }
        val (s5, res) = GoldlistEngine.recordDistillationDecision(
            state,
            list100.id,
            list100.cards.first().id,
            knewIt = false,
            todayEpochDay = 116L
        )
        assertNotNull(res)
        assertEquals(12, res!!.nextWaitDays)
        val d1List = s5.lists.first { it.stage == 1 && it.dateEpochDay == 100L }
        assertEquals(128L, d1List.dueEpochDay)
    }

    @Test
    fun autoPauseTriggersAfterExceedingMaxMissedDaysAndResumeShiftsSchedule() {
        var state = GoldlistState() // maxMissedDays = 2
        val (s0, nb) = GoldlistEngine.createNotebook(state, "Duits", nowMillis = 100L)
        val (s1, d100) = GoldlistEngine.getOrCreateDraftHeadlist(s0, nb.id, todayEpochDay = 100L)
        state = GoldlistEngine.addCardToDraft(s1, d100!!.id, "Hoi.", "Hallo.")
        state = GoldlistEngine.sealHeadlist(state, d100.id, todayEpochDay = 100L)

        // Day 104: missed 101, 102, 103 (3 full days > maxMissedDays 2) -> auto-pauses since Day 101!
        assertTrue(GoldlistEngine.shouldAutoPause(state.notebooks.first(), state.settings, todayEpochDay = 104L))
        state = GoldlistEngine.applyAutoPauses(state, todayEpochDay = 104L)
        assertEquals(101L, state.notebooks.first().pausedSinceEpochDay)
        assertEquals(3, GoldlistEngine.pausedDurationDays(state.notebooks.first(), state.settings, todayEpochDay = 104L))

        // Resume on Day 106 (5 days paused since Day 101):
        // Resting list due Day 114 shifts +5 -> Day 119, while its display date stays Day 100!
        state = GoldlistEngine.resumeNotebook(state, nb.id, todayEpochDay = 106L)
        assertNull(state.notebooks.first().pausedSinceEpochDay)
        val shifted = state.lists.first { it.id == d100.id }
        assertEquals(100L, shifted.dateEpochDay)
        assertEquals(119L, shifted.dueEpochDay)
        assertEquals(105L, shifted.scheduleAnchorEpochDay)
        // Next new Headlist starts fresh on today (Day 106)
        assertEquals(106L, GoldlistEngine.nextHeadlistDate(state, nb.id, todayEpochDay = 106L))
    }

    @Test
    fun studyDaysSkipWeekendsForMissedDaysAutoPauseAndDueSnap() {
        // Epoch day 1 = Fri (5), 2 = Sat (6), 3 = Sun (7), 4 = Mon (1), 5 = Tue (2)
        assertEquals(5, GoldlistEngine.dayOfWeekIso(1L))
        assertEquals(6, GoldlistEngine.dayOfWeekIso(2L))
        assertEquals(7, GoldlistEngine.dayOfWeekIso(3L))
        assertEquals(1, GoldlistEngine.dayOfWeekIso(4L))

        val weekdaysOnly = setOf(1, 2, 3, 4, 5)
        var state = GoldlistState(
            settings = AppSettings(
                waitDays = 14,
                maxMissedDays = 1,
                studyDays = weekdaysOnly
            )
        )
        val (s0, nb) = GoldlistEngine.createNotebook(state, "Spaans", nowMillis = 100L)
        val (s1, dFri) = GoldlistEngine.getOrCreateDraftHeadlist(s0, nb.id, todayEpochDay = 1L)
        state = GoldlistEngine.addCardToDraft(s1, dFri!!.id, "Hoi.", "Hola.")
        state = GoldlistEngine.sealHeadlist(state, dFri.id, todayEpochDay = 1L)

        // Returning on Monday (day 4): Sat & Sun are off-days -> 0 missed days, NOT auto-paused!
        assertFalse(GoldlistEngine.shouldAutoPause(state.notebooks.first(), state.settings, todayEpochDay = 4L))
        assertTrue(GoldlistEngine.missedHeadlistDates(state, nb.id, todayEpochDay = 4L).isEmpty())
        assertEquals(4L, GoldlistEngine.nextHeadlistDate(state, nb.id, todayEpochDay = 4L))

        // Returning on Tuesday (day 5): only Monday (day 4) missed -> 1 missed day <= maxMissedDays(1)
        assertFalse(GoldlistEngine.shouldAutoPause(state.notebooks.first(), state.settings, todayEpochDay = 5L))
        assertEquals(listOf(4L), GoldlistEngine.missedHeadlistDates(state, nb.id, todayEpochDay = 5L))

        // Snapping Saturday (day 2) forward lands on Monday (day 4)
        assertEquals(4L, GoldlistEngine.snapToStudyDay(2L, weekdaysOnly))
    }

    @Test
    fun progressCalendarStartsCompactAndTracksDistillationsAndLearnedWordSlices() {
        // Epoch day 20811 = Thu 2026-12-24 (ISO 4)
        val today = 20811L
        val wednesday = today - 1L
        val tuesday = today - 2L
        val sunday = today - 4L // ISO 7 (off-day)
        val fridayTomorrow = today + 1L

        var state = GoldlistState(
            settings = AppSettings(
                defaultListSize = 5,
                waitDays = 14,
                studyDays = setOf(1, 2, 3, 4, 5)
            )
        )
        val (s0, nb) = GoldlistEngine.createNotebook(state, "Duits", nowMillis = 100L)
        state = s0

        // Empty notebook starts as compact as possible: just 1 week (current week)
        val emptyCalendar = GoldlistEngine.buildProgressCalendar(state, nb.id, todayEpochDay = today)
        assertEquals(1, emptyCalendar.size)
        assertEquals(7, emptyCalendar.first().size)
        assertTrue(emptyCalendar.first().any { it.isToday })

        // Seal a 5-word Headlist two weeks ago -> calendar grows to 3 weeks (current week on row 0)
        val twoWeeksAgo = today - 14L
        val (s1, dOld) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = twoWeeksAgo, preferredDateEpochDay = twoWeeksAgo)
        state = s1
        repeat(5) { idx ->
            state = GoldlistEngine.addCardToDraft(state, dOld!!.id, "NL $idx", "DE $idx")
        }
        state = GoldlistEngine.sealHeadlist(state, dOld!!.id, todayEpochDay = twoWeeksAgo)

        // Before distillation: 0 distillations, 0/5 words learned
        val beforeDistill = GoldlistEngine.buildProgressCalendar(state, nb.id, todayEpochDay = today)
        assertEquals(3, beforeDistill.size)
        assertTrue(beforeDistill.first().any { it.isToday })
        val oldCellBefore = beforeDistill.flatten().first { it.epochDay == twoWeeksAgo }
        assertEquals(DayCellStatus.HAS_LIST, oldCellBefore.status)
        assertEquals(0, oldCellBefore.distillationsDone)
        assertEquals(0, oldCellBefore.learnedWords)
        assertEquals(5, oldCellBefore.totalWords)

        // Run D1 on twoWeeksAgo list: 2 words known, 3 carried forward to D1
        val oldCards = state.lists.first { it.id == dOld.id }.cards
        oldCards.forEachIndexed { idx, card ->
            state = GoldlistEngine.recordDistillationDecision(
                state = state,
                listId = dOld.id,
                cardId = card.id,
                knewIt = idx < 2,
                todayEpochDay = today
            ).first
        }

        // Also seal a 4-word list on Tuesday (0 distillations, 0/4 learned)
        val (s2, dTue) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = tuesday, preferredDateEpochDay = tuesday)
        state = s2
        repeat(4) { idx ->
            state = GoldlistEngine.addCardToDraft(state, dTue!!.id, "Di $idx", "DE Di $idx")
        }
        state = GoldlistEngine.sealHeadlist(state, dTue!!.id, todayEpochDay = tuesday)

        val calendar = GoldlistEngine.buildProgressCalendar(state, nb.id, todayEpochDay = today)
        val cellsByDay = calendar.flatten().associateBy { it.epochDay }

        // Two weeks ago: 1 distillation done, 2/5 learned (originalCardCount inherited cleanly!)
        val oldCellAfter = cellsByDay[twoWeeksAgo]!!
        assertEquals(DayCellStatus.HAS_LIST, oldCellAfter.status)
        assertEquals(1, oldCellAfter.distillationsDone)
        assertEquals(2, oldCellAfter.learnedWords)
        assertEquals(5, oldCellAfter.totalWords)

        // Tuesday: sealed list with 0 distillations and 0/4 learned
        val tueCell = cellsByDay[tuesday]!!
        assertEquals(DayCellStatus.HAS_LIST, tueCell.status)
        assertEquals(0, tueCell.distillationsDone)
        assertEquals(0, tueCell.learnedWords)
        assertEquals(4, tueCell.totalWords)

        // Later lowering defaultListSize from 5 -> 3 must NOT alter past days' slice counts!
        val loweredState = GoldlistEngine.updateSettings(
            state,
            state.settings.copy(defaultListSize = 3)
        )
        val loweredByDay = GoldlistEngine.buildProgressCalendar(loweredState, nb.id, todayEpochDay = today)
            .flatten()
            .associateBy { it.epochDay }
        assertEquals(5, loweredByDay[twoWeeksAgo]!!.totalWords)
        assertEquals(2, loweredByDay[twoWeeksAgo]!!.learnedWords)
        assertEquals(4, loweredByDay[tuesday]!!.totalWords)
        assertEquals(0, loweredByDay[tuesday]!!.learnedWords)

        // Wednesday (no list, study day) -> EMPTY; Sunday (off-day) -> REST_DAY; Friday -> FUTURE
        assertEquals(DayCellStatus.EMPTY, cellsByDay[wednesday]!!.status)
        assertEquals(DayCellStatus.EMPTY, cellsByDay[today]!!.status)
        assertTrue(cellsByDay[today]!!.isToday)
        assertEquals(DayCellStatus.REST_DAY, cellsByDay[sunday]!!.status)
        assertEquals(DayCellStatus.FUTURE, cellsByDay[fridayTomorrow]!!.status)

        // ISO week-of-year checks (2026-01-01 is Thu = W1, 2026-12-24 is Thu = W52, 2026-12-31 is Thu = W53)
        assertEquals(52, GoldlistEngine.isoWeekOfYear(20811L)) // Thu 2026-12-24
        assertEquals(53, GoldlistEngine.isoWeekOfYear(20818L)) // Thu 2026-12-31
        assertEquals(1, GoldlistEngine.isoWeekOfYear(20454L))  // Thu 2026-01-01
        assertEquals(1, GoldlistEngine.isoWeekOfYear(20451L))  // Mon 2025-12-29 (ISO W1 of 2026)
        assertEquals(44, GoldlistEngine.isoWeekOfYear(20752L)) // Mon 2026-10-26
    }

    @Test
    fun notepadParsesStatusSymbolsMarksDoneAndMergesAcrossDevices() {
        val raw = """
            echar de menos
            [ ] madrugar
            ✓ dar la lata
            - al fin y al cabo
        """.trimIndent()

        val normalized = NotepadParser.normalizeText(raw)
        val lines = NotepadParser.parse(normalized)
        assertEquals(4, lines.size)
        assertEquals(NotepadStatus.QUEUED, lines[0].status)
        assertEquals("echar de menos", lines[0].text)
        assertEquals(NotepadStatus.QUEUED, lines[1].status)
        assertEquals("madrugar", lines[1].text)
        assertEquals(NotepadStatus.DONE, lines[2].status)
        assertEquals("dar la lata", lines[2].text)
        assertEquals(NotepadStatus.QUEUED, lines[3].status)
        assertEquals("al fin y al cabo", lines[3].text)

        // Marking a word done flips ☐ -> ✓ in place while keeping old words visible
        val afterDone = NotepadParser.markDone(normalized, "echar de menos")
        val afterLines = NotepadParser.parse(afterDone)
        assertEquals(NotepadStatus.DONE, afterLines[0].status)
        assertEquals("✓ echar de menos", afterLines[0].format())
        assertEquals(2, NotepadParser.queuedLines(afterDone).size)

        // Two-device merge: phone caught "la tetera" (☐), laptop marked "madrugar" (✓) and caught "el vaso" (☐)
        val phonePad = NotepadParser.addWords(afterDone, "la tetera")
        val laptopPad = NotepadParser.addWords(NotepadParser.markDone(afterDone, "madrugar"), "el vaso")
        val merged = NotepadParser.mergeTexts(phonePad, laptopPad)
        val mergedLines = NotepadParser.parse(merged)
        val byWord = mergedLines.associateBy { it.text }
        assertEquals(NotepadStatus.QUEUED, byWord["la tetera"]!!.status)
        assertEquals(NotepadStatus.QUEUED, byWord["el vaso"]!!.status)
        assertEquals(NotepadStatus.DONE, byWord["madrugar"]!!.status)
        assertEquals(NotepadStatus.DONE, byWord["echar de menos"]!!.status)
    }

    @Test
    fun dayAgendaSeparatesMissedDaysTodayAndUpcomingByStage() {
        // Epoch day 20811 = Thu 2026-12-24
        val today = 20811L
        val yesterday = today - 1L // Wed Dec 23 (missed!)
        val twoWeeksBeforeYesterday = yesterday - 14L // Wed Dec 9 (due yesterday!)
        val twoWeeksBeforeToday = today - 14L // Thu Dec 10 (due today -> D1!)
        val fourWeeksBeforeToday = today - 28L // Thu Nov 26 (D1 due today -> D2!)

        var state = GoldlistState(
            settings = AppSettings(
                waitDays = 14,
                maxMissedDays = 2,
                maxAdvanceDays = 0,
                studyDays = setOf(1, 2, 3, 4, 5)
            )
        )
        val (s0, nb) = GoldlistEngine.createNotebook(state, "Spaans", nowMillis = 100L)
        state = s0

        // Create lists:
        // 1) Nov 26 -> sealed Nov 26, distilled Dec 10 -> D1 due Today (D2 task!)
        val (s1, dNov26) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = fourWeeksBeforeToday)
        state = GoldlistEngine.addCardToDraft(s1, dNov26!!.id, "A", "B")
        state = GoldlistEngine.sealHeadlist(state, dNov26.id, todayEpochDay = fourWeeksBeforeToday)
        val nov26CardId = state.lists.first { it.id == dNov26.id }.cards.first().id
        state = GoldlistEngine.recordDistillationDecision(state, dNov26.id, nov26CardId, knewIt = false, todayEpochDay = twoWeeksBeforeToday).first

        // 2) Dec 9 -> due Yesterday (D1 overdue on yesterday!)
        val (s2, dDec9) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = twoWeeksBeforeYesterday, preferredDateEpochDay = twoWeeksBeforeYesterday)
        state = GoldlistEngine.addCardToDraft(s2, dDec9!!.id, "C", "D")
        state = GoldlistEngine.sealHeadlist(state, dDec9.id, todayEpochDay = twoWeeksBeforeYesterday)

        // 3) Dec 10 -> due Today (D1 due today!)
        val (s3, dDec10) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = twoWeeksBeforeToday, preferredDateEpochDay = twoWeeksBeforeToday)
        state = GoldlistEngine.addCardToDraft(s3, dDec10!!.id, "E", "F")
        state = GoldlistEngine.sealHeadlist(state, dDec10.id, todayEpochDay = twoWeeksBeforeToday)

        // 4) Tue Dec 22 -> sealed Dec 22 (due Jan 5 -> UPCOMING!), so Wed Dec 23 is missed!
        val tueDec22 = today - 2L
        val (s4, dDec22) = GoldlistEngine.getOrCreateDraftHeadlist(state, nb.id, todayEpochDay = tueDec22, preferredDateEpochDay = tueDec22)
        state = GoldlistEngine.addCardToDraft(s4, dDec22!!.id, "G", "H")
        state = GoldlistEngine.sealHeadlist(state, dDec22.id, todayEpochDay = tueDec22)

        val agenda = GoldlistEngine.buildDayAgenda(state, nb.id, todayEpochDay = today)
        assertEquals(3, agenda.size)

        // Card 0: MISSED (Wed Dec 23) has BOTH its own NEW LIST task AND its own D1 task!
        val missedSec = agenda[0]
        assertEquals(DayBucketKind.MISSED, missedSec.kind)
        assertEquals(yesterday, missedSec.epochDay)
        assertTrue(missedSec.needsNewHeadlist)
        assertEquals(listOf(1), missedSec.stageGroups.map { it.stageLabelNumber })

        // Card 1: TODAY (Thu Dec 24) has NEW LIST + separate D1 and D2 stage groups!
        val todaySec = agenda[1]
        assertEquals(DayBucketKind.TODAY, todaySec.kind)
        assertEquals(today, todaySec.epochDay)
        assertTrue(todaySec.needsNewHeadlist)
        assertEquals(listOf(1, 2), todaySec.stageGroups.map { it.stageLabelNumber })

        // Card 2: UPCOMING (Jan 5) has D1 resting list
        val upcomingSec = agenda[2]
        assertEquals(DayBucketKind.UPCOMING, upcomingSec.kind)
        assertEquals(tueDec22 + 14L, upcomingSec.epochDay)
        assertEquals(listOf(1), upcomingSec.stageGroups.map { it.stageLabelNumber })
    }

    @Test
    fun geminiResponseParserExtractsSuggestionsAndSkipsThoughtParts() {
        val fakeResponse = """
        {
          "candidates": [
            {
              "content": {
                "parts": [
                  { "thought": true, "text": "Thinking about physics sentences..." },
                  {
                    "text": "```json\n{\"suggestions\": [{\"nativeSentence\": \"De golven breken op de kust.\", \"targetSentence\": \"Las olas rompen en la costa.\", \"keywordNative\": \"breken\", \"keywordTarget\": \"rompen\", \"topic\": \"Natuurkunde\"}]}\n```"
                  }
                ]
              }
            }
          ]
        }
        """.trimIndent()

        val parsed = GeminiSentenceClient.parseGeminiResponse(fakeResponse)
        assertEquals(1, parsed.size)
        assertEquals("De golven breken op de kust.", parsed[0].nativeSentence)
        assertEquals("Las olas rompen en la costa.", parsed[0].targetSentence)
        assertEquals("Natuurkunde", parsed[0].topic)
    }
}
