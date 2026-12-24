package com.oratakashi.wwm.guard.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Drawn for this app: thin outlines on a 24 dp grid, like the Fluent ones. */
object GuardIcons {
    val Home = icon("Home", "M4 11L12 4L20 11V19A1 1 0 0 1 19 20H15V14H9V20H5A1 1 0 0 1 4 19Z")
    val History = icon("History", "M4 5V9H8", "M4.6 9A8 8 0 1 1 4 12", "M12 8V12L15 14")
    val Settings = icon("Settings", "M18.4 10.2L20.6 10.3L20.6 13.7L18.4 13.8L17.7 15.3L19.3 16.9L16.9 19.3L15.3 17.7L13.8 18.4L13.7 20.6L10.3 20.6L10.2 18.4L8.7 17.7L7.1 19.3L4.7 16.9L6.3 15.3L5.6 13.8L3.4 13.7L3.4 10.3L5.6 10.2L6.3 8.7L4.7 7.1L7.1 4.7L8.7 6.3L10.2 5.6L10.3 3.4L13.7 3.4L13.8 5.6L15.3 6.3L16.9 4.7L19.3 7.1L17.7 8.7Z", "M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12")
    val Back = icon("Back", "M20 12H4", "M10 6L4 12L10 18")
    val Delete = icon("Delete", "M5 7H19", "M9.5 7V4.5H14.5V7", "M7 7L7.8 19.5H16.2L17 7", "M10.5 10.5V16", "M13.5 10.5V16")
    val Check = icon("Check", "M5 12.5L10 17.5L19 7.5")
    val Shield = icon("Shield", "M12 3L19 6V11C19 15.5 16.2 19.4 12 21C7.8 19.4 5 15.5 5 11V6Z", "M8.8 12L11.2 14.4L15.4 9.8")
    val Moon = icon("Moon", "M19.5 14.5A8 8 0 1 1 9.5 4.5A6.5 6.5 0 0 0 19.5 14.5Z")
    val Bank = icon("Bank", "M4 9.5L12 4.5L20 9.5Z", "M6.5 9.5V16.5", "M12 9.5V16.5", "M17.5 9.5V16.5", "M4 19.5H20", "M5 16.5H19")
    val Account = icon("Account", "M8 8A4 4 0 1 0 16 8A4 4 0 1 0 8 8", "M4.5 20C4.5 16.5 7.5 14.5 12 14.5C16.5 14.5 19.5 16.5 19.5 20")
    val Bell = icon("Bell", "M6 16.5V11A6 6 0 0 1 18 11V16.5L19.5 18H4.5Z", "M10 20.5H14")
    val Play = icon("Play", "M8 5.5L18 12L8 18.5Z")
    val Replay = icon("Replay", "M4 5V9H8", "M4.6 9A8 8 0 1 1 4 12")

    // Marks that sit in a filled circle (`FluentStatusIcon`).
    val Info = icon("Info", "M12 11V17", "M12 7V7.1")
    val Important = icon("Important", "M12 6.5V13", "M12 17V17.1")
    val Dismiss = icon("Dismiss", "M8 8L16 16", "M16 8L8 16")
    val Pause = icon("Pause", "M9.5 8V16", "M14.5 8V16")
    val Clock = icon("Clock", "M12 6.5V12.5L16 14.5")

    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (p in paths) {
                addPath(
                    addPathNodes(p),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.5f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
