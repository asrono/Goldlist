package com.goldlist.eink.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.goldlist.eink.logic.GoldlistEngine
import com.goldlist.eink.logic.StateMerger
import com.goldlist.eink.model.DistillationResult
import com.goldlist.eink.model.GoldlistState
import com.goldlist.eink.model.SyncErrorCode
import com.goldlist.eink.model.SyncOutcome
import com.goldlist.eink.platform.formatTimeHm
import com.goldlist.eink.platform.syncStateWithGitHubGist
import com.goldlist.eink.ui.i18n.AppStrings
import com.goldlist.eink.ui.i18n.stringsFor
import com.goldlist.eink.ui.screens.DistillationScreen
import com.goldlist.eink.ui.screens.HeadlistEditorScreen
import com.goldlist.eink.ui.screens.HomeScreen
import com.goldlist.eink.ui.screens.LearnedWordsScreen
import com.goldlist.eink.ui.screens.NotebookScreen
import com.goldlist.eink.ui.screens.NotepadScreen
import com.goldlist.eink.ui.screens.SettingsScreen
import com.goldlist.eink.ui.theme.EInkColors
import com.goldlist.eink.ui.theme.EInkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AppScreen {
    data object Home : AppScreen
    data class Settings(val returnTo: AppScreen = Home) : AppScreen
    data class NotebookDetail(val notebookId: String) : AppScreen
    data class Notepad(val notebookId: String) : AppScreen
    data class LearnedWords(val notebookId: String) : AppScreen
    data class HeadlistEditor(
        val notebookId: String,
        val listId: String
    ) : AppScreen
    data class Distillation(val notebookId: String, val listId: String) : AppScreen
}

class NavigationController(initialScreen: AppScreen = AppScreen.Home) {
    var currentScreen by mutableStateOf(initialScreen)
    var distillationResult by mutableStateOf<DistillationResult?>(null)

    fun canGoBack(): Boolean = currentScreen != AppScreen.Home

    fun goBack(): Boolean {
        if (currentScreen == AppScreen.Home) return false
        currentScreen = when (val s = currentScreen) {
            AppScreen.Home -> AppScreen.Home
            is AppScreen.Settings -> s.returnTo
            is AppScreen.NotebookDetail -> AppScreen.Home
            is AppScreen.Notepad -> AppScreen.Home
            is AppScreen.LearnedWords -> AppScreen.NotebookDetail(s.notebookId)
            is AppScreen.HeadlistEditor -> AppScreen.NotebookDetail(s.notebookId)
            is AppScreen.Distillation -> {
                distillationResult = null
                AppScreen.NotebookDetail(s.notebookId)
            }
        }
        return true
    }
}

@Composable
fun GoldlistApp(
    initialState: GoldlistState,
    onPersist: (GoldlistState) -> Unit,
    navController: NavigationController = remember { NavigationController() }
) {
    EInkTheme {
        var state by remember { mutableStateOf(GoldlistEngine.applyAutoPauses(initialState)) }
        var isSyncing by remember { mutableStateOf(false) }
        var syncStatusText by remember { mutableStateOf<String?>(null) }
        var pendingAutoSyncJob by remember { mutableStateOf<Job?>(null) }
        val scope = rememberCoroutineScope()

        val strings = stringsFor(state.settings.language)

        fun formatSyncError(code: SyncErrorCode, detail: String, s: AppStrings): String =
            when (code) {
                SyncErrorCode.MISSING_TOKEN -> s.syncErrMissingToken
                SyncErrorCode.UNAUTHORIZED -> s.syncErrUnauthorized
                SyncErrorCode.NETWORK -> s.syncErrNetwork
                SyncErrorCode.PARSE_FAILED -> s.syncErrParse
                SyncErrorCode.NOT_FOUND, SyncErrorCode.HTTP_ERROR -> s.syncErrGeneric(detail)
            }

        fun runSync(silentErrors: Boolean) {
            val snapshot = state
            if (!snapshot.settings.hasGitHubSyncConfigured() || isSyncing) return
            isSyncing = true
            scope.launch {
                val outcome = withContext(Dispatchers.Default) {
                    syncStateWithGitHubGist(snapshot)
                }
                isSyncing = false
                when (outcome) {
                    is SyncOutcome.Success -> {
                        val latestMerged = StateMerger.merge(state, outcome.mergedState).let { merged ->
                            GoldlistEngine.applyAutoPauses(
                                merged.copy(settings = merged.settings.copy(githubGistId = outcome.gistId))
                            )
                        }
                        state = latestMerged
                        onPersist(latestMerged)
                        syncStatusText = stringsFor(latestMerged.settings.language)
                            .syncedAt(formatTimeHm(outcome.syncedAtMillis))
                    }
                    is SyncOutcome.Error -> {
                        if (!silentErrors) {
                            syncStatusText = formatSyncError(
                                outcome.code,
                                outcome.detail,
                                stringsFor(state.settings.language)
                            )
                        }
                    }
                }
            }
        }

        fun scheduleAutoSync() {
            if (!state.settings.hasGitHubSyncConfigured() || !state.settings.autoSync) return
            pendingAutoSyncJob?.cancel()
            pendingAutoSyncJob = scope.launch {
                delay(2000L)
                runSync(silentErrors = true)
            }
        }

        fun updateState(newState: GoldlistState, triggerSync: Boolean = true) {
            state = newState
            onPersist(newState)
            if (triggerSync) {
                scheduleAutoSync()
            }
        }

        // Persist auto-pause changes if any triggered on startup, and run quiet sync
        LaunchedEffect(Unit) {
            if (state != initialState) {
                onPersist(state)
            }
            if (state.settings.hasGitHubSyncConfigured() && state.settings.autoSync) {
                runSync(silentErrors = true)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(EInkColors.White)
                .systemBarsPadding()
        ) {
            when (val screen = navController.currentScreen) {
                AppScreen.Home -> {
                    HomeScreen(
                        state = state,
                        strings = strings,
                        syncStatusText = syncStatusText,
                        isSyncing = isSyncing,
                        onSyncNow = { runSync(silentErrors = false) },
                        onOpenNotebook = { id -> navController.currentScreen = AppScreen.NotebookDetail(id) },
                        onOpenNotepad = { id -> navController.currentScreen = AppScreen.Notepad(id) },
                        onCreateNotebook = { name ->
                            val (next, created) = GoldlistEngine.createNotebook(state, name)
                            updateState(next)
                            navController.currentScreen = AppScreen.NotebookDetail(created.id)
                        },
                        onOpenSettings = { navController.currentScreen = AppScreen.Settings(AppScreen.Home) }
                    )
                }

                is AppScreen.Settings -> {
                    SettingsScreen(
                        settings = state.settings,
                        strings = strings,
                        syncStatusText = syncStatusText,
                        isSyncing = isSyncing,
                        onSyncNow = { runSync(silentErrors = false) },
                        onUpdateSettings = { updated ->
                            val next = GoldlistEngine.updateSettings(state, updated)
                            val syncableChanged = next.settings.updatedAtMillis != state.settings.updatedAtMillis
                            updateState(next, triggerSync = syncableChanged)
                        },
                        onBack = { navController.currentScreen = screen.returnTo }
                    )
                }

                is AppScreen.NotebookDetail -> {
                    NotebookScreen(
                        notebookId = screen.notebookId,
                        state = state,
                        strings = strings,
                        onBack = { navController.currentScreen = AppScreen.Home },
                        onOpenHeadlistEditor = { preferredDate ->
                            val (next, draft) = GoldlistEngine.getOrCreateDraftHeadlist(
                                state = state,
                                notebookId = screen.notebookId,
                                preferredDateEpochDay = preferredDate
                            )
                            if (draft != null) {
                                updateState(next)
                                navController.currentScreen = AppScreen.HeadlistEditor(
                                    notebookId = screen.notebookId,
                                    listId = draft.id
                                )
                            }
                        },
                        onStartDistillation = { listId ->
                            navController.distillationResult = null
                            navController.currentScreen = AppScreen.Distillation(screen.notebookId, listId)
                        },
                        onPauseNotebook = {
                            updateState(GoldlistEngine.pauseNotebook(state, screen.notebookId))
                        },
                        onResumeNotebook = {
                            updateState(GoldlistEngine.resumeNotebook(state, screen.notebookId))
                        },
                        onOpenLearnedWords = {
                            navController.currentScreen = AppScreen.LearnedWords(screen.notebookId)
                        },
                        onRenameNotebook = { newName ->
                            updateState(GoldlistEngine.renameNotebook(state, screen.notebookId, newName))
                        },
                        onDeleteNotebook = {
                            updateState(GoldlistEngine.deleteNotebook(state, screen.notebookId))
                            navController.currentScreen = AppScreen.Home
                        }
                    )
                }

                is AppScreen.Notepad -> {
                    NotepadScreen(
                        notebookId = screen.notebookId,
                        state = state,
                        strings = strings,
                        onBack = { navController.currentScreen = AppScreen.Home },
                        onAddNotepadWords = { input ->
                            updateState(GoldlistEngine.addNotepadWords(state, screen.notebookId, input))
                        },
                        onSaveNotepadRawText = { raw ->
                            updateState(GoldlistEngine.setNotepadRawText(state, screen.notebookId, raw))
                        },
                        onToggleNotepadLine = { idx ->
                            updateState(GoldlistEngine.toggleNotepadLine(state, screen.notebookId, idx))
                        }
                    )
                }

                is AppScreen.LearnedWords -> {
                    LearnedWordsScreen(
                        notebookId = screen.notebookId,
                        state = state,
                        strings = strings,
                        onBack = { navController.currentScreen = AppScreen.NotebookDetail(screen.notebookId) }
                    )
                }

                is AppScreen.HeadlistEditor -> {
                    val draft = state.lists.firstOrNull { it.id == screen.listId }
                    val notebook = state.notebooks.firstOrNull { it.id == screen.notebookId }
                    if (draft == null || notebook == null) {
                        navController.currentScreen = AppScreen.NotebookDetail(screen.notebookId)
                    } else {
                        HeadlistEditorScreen(
                            notebookName = notebook.name,
                            notepadText = notebook.notepadText,
                            draft = draft,
                            settings = state.settings,
                            strings = strings,
                            onBack = { navController.currentScreen = AppScreen.NotebookDetail(screen.notebookId) },
                            onOpenSettings = { navController.currentScreen = AppScreen.Settings(returnTo = screen) },
                            onMarkNotepadWordDone = { word ->
                                updateState(GoldlistEngine.markNotepadWordDone(state, screen.notebookId, word))
                            },
                            onAddCard = { native, target, kwTarget, kwNative ->
                                updateState(
                                    GoldlistEngine.addCardToDraft(
                                        state,
                                        draft.id,
                                        native,
                                        target,
                                        kwTarget,
                                        kwNative
                                    )
                                )
                            },
                            onUpdateCard = { card ->
                                updateState(GoldlistEngine.updateCardInDraft(state, draft.id, card))
                            },
                            onDeleteCard = { cardId ->
                                updateState(GoldlistEngine.removeCardFromDraft(state, draft.id, cardId))
                            },
                            onSealList = {
                                updateState(GoldlistEngine.sealHeadlist(state, draft.id))
                                navController.currentScreen = AppScreen.NotebookDetail(screen.notebookId)
                            },
                            onDiscardDraft = {
                                updateState(GoldlistEngine.deleteDraft(state, draft.id))
                                navController.currentScreen = AppScreen.NotebookDetail(screen.notebookId)
                            }
                        )
                    }
                }

                is AppScreen.Distillation -> {
                    val targetList = state.lists.firstOrNull { it.id == screen.listId }
                    DistillationScreen(
                        list = targetList,
                        language = state.settings.language,
                        maxDistillations = state.settings.maxDistillations,
                        result = navController.distillationResult,
                        strings = strings,
                        onRecordDecision = { cardId, knewIt ->
                            val (next, result) = GoldlistEngine.recordDistillationDecision(
                                state = state,
                                listId = screen.listId,
                                cardId = cardId,
                                knewIt = knewIt
                            )
                            updateState(next)
                            if (result != null) {
                                navController.distillationResult = result
                            }
                        },
                        onExit = {
                            navController.distillationResult = null
                            navController.currentScreen = AppScreen.NotebookDetail(screen.notebookId)
                        }
                    )
                }
            }
        }
    }
}
