package com.goldlist.eink

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.goldlist.eink.data.GoldlistRepository
import com.goldlist.eink.logic.GoldlistEngine
import com.goldlist.eink.ui.AppScreen
import com.goldlist.eink.ui.GoldlistApp
import com.goldlist.eink.ui.NavigationController
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private lateinit var repository: GoldlistRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE),
            navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.WHITE)
        )

        repository = GoldlistRepository(filesDir)
        var initialState = repository.load()
        var startScreen: AppScreen = AppScreen.Home

        // Handle Android Share ("Delen -> Goldlist") directly into the first notebook's Notepad
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val targetNotebook = initialState.notebooks.firstOrNull()
            if (sharedText.isNotEmpty() && targetNotebook != null) {
                initialState = GoldlistEngine.addNotepadWords(initialState, targetNotebook.id, sharedText)
                repository.save(initialState)
                startScreen = AppScreen.Notepad(targetNotebook.id)
            }
        }

        setContent {
            val navController = remember { NavigationController(startScreen) }
            BackHandler(enabled = navController.canGoBack()) {
                navController.goBack()
            }
            GoldlistApp(
                initialState = initialState,
                navController = navController,
                onPersist = { newState ->
                    ioExecutor.execute {
                        repository.save(newState)
                    }
                }
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdown()
    }
}
