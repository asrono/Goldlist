package com.goldlist.eink.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.goldlist.eink.data.GoldlistRepository
import com.goldlist.eink.ui.GoldlistApp
import com.goldlist.eink.ui.NavigationController
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.GeneralPath
import java.awt.geom.Line2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.Executors

private fun resolveDesktopStorageDir(): File {
    val appData = System.getenv("APPDATA")
    return if (!appData.isNullOrBlank()) {
        File(appData, "Goldlist")
    } else {
        File(System.getProperty("user.home"), ".goldlist")
    }
}

/**
 * Renders Option A (Classic Ingot — 20% smaller minimalist notebook with centered gold bar)
 * onto a crisp 256x256 icon for the Windows title bar & taskbar.
 */
private fun createGoldlistWindowIcon(): BufferedImage {
    val size = 256
    val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

    val scale = size / 108.0
    g.scale(scale, scale)

    // Rounded white tile background with crisp black border
    val bg = RoundRectangle2D.Double(4.0, 4.0, 100.0, 100.0, 20.0, 20.0)
    g.color = Color.WHITE
    g.fill(bg)
    g.color = Color.BLACK
    g.stroke = BasicStroke(2.2f)
    g.draw(bg)

    // 20% smaller minimalist notebook (x:33..75, y:28..80)
    val book = RoundRectangle2D.Double(33.0, 28.0, 42.0, 52.0, 4.0, 4.0)
    g.color = Color.WHITE
    g.fill(book)
    g.color = Color.BLACK
    g.stroke = BasicStroke(3.2f, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_ROUND)
    g.draw(book)

    // Spine
    g.stroke = BasicStroke(3.0f)
    g.draw(Line2D.Double(40.5, 28.0, 40.5, 80.0))

    // Ruled lines above & below
    g.stroke = BasicStroke(2.4f, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER)
    g.draw(Line2D.Double(46.5, 38.0, 68.5, 38.0))
    g.draw(Line2D.Double(46.5, 70.0, 63.5, 70.0))

    // Cute beveled gold bar in the center
    val ingot = GeneralPath().apply {
        moveTo(48.0, 47.0)
        lineTo(67.0, 47.0)
        lineTo(70.0, 60.0)
        lineTo(45.0, 60.0)
        closePath()
    }
    g.color = Color(0xF4, 0xC4, 0x30)
    g.fill(ingot)

    val highlight = GeneralPath().apply {
        moveTo(50.0, 49.5)
        lineTo(65.0, 49.5)
        lineTo(66.5, 53.5)
        lineTo(48.5, 53.5)
        closePath()
    }
    g.color = Color(0xFF, 0xE6, 0x80)
    g.fill(highlight)

    g.color = Color.BLACK
    g.stroke = BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
    g.draw(ingot)

    // Glint
    g.color = Color.WHITE
    g.stroke = BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
    g.draw(Line2D.Double(51.5, 51.5, 56.5, 51.5))

    g.dispose()
    return img
}

fun main() {
    val storageDir = resolveDesktopStorageDir()
    val repository = GoldlistRepository(storageDir)
    val initialState = repository.load()
    val ioExecutor = Executors.newSingleThreadExecutor()

    application {
        val navController = remember { NavigationController() }
        val iconPainter = remember { createGoldlistWindowIcon().toPainter() }
        val windowState = rememberWindowState(
            size = DpSize(500.dp, 820.dp),
            position = WindowPosition.Aligned(Alignment.Center)
        )

        Window(
            onCloseRequest = {
                ioExecutor.shutdown()
                exitApplication()
            },
            state = windowState,
            title = "Goldlist",
            icon = iconPainter,
            onKeyEvent = { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    navController.goBack()
                } else {
                    false
                }
            }
        ) {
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
}
