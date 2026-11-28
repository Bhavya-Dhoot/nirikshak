package app.nirikshak.ui.doodle

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * One hand-drawn icon set (docs/BRAND.md "Doodle icons"). 24 x 24 grid, 1.7 fineliner stroke, round caps,
 * lines that overshoot and never quite close. Tinted by the Icon composable like any other vector.
 */
object DoodleIcons {
    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    PathParser().parsePathString(it).toNodes(),
                    fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 1.7f,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Magnifier by lazy {
        icon(
            "magnifier",
            "M10.2 3.6 C14.2 3.2 17.4 6.2 17 10.2 C16.7 13.9 13.2 16.5 9.6 15.9 C5.9 15.3 3.6 11.9 4.4 8.4 C5 5.8 7.4 3.9 10.4 3.9 L11.6 4",
            "M15 15.2 L20.8 20.8",
        )
    }
    val Pack by lazy {
        icon(
            "pack",
            "M4.2 6.6 L6 5 L8 6.6 L10 5 L12 6.6 L14 5 L16 6.6 L18 5 L19.8 6.6",
            "M5.2 7 C4.4 10.4 4.6 15.4 5.4 19.8 L18.6 19.6 C19.4 15.4 19.6 10.4 18.8 7",
            "M8.6 11.4 L15.4 11.2 L15.5 15.8 L8.6 16 L8.5 11.5",
        )
    }
    val Seal by lazy {
        icon(
            "seal",
            "M12 3.8 C16.2 3.6 19.6 7.4 19.2 11.6 C18.8 15.8 15.2 18.6 11.4 18.2 C7.4 17.8 4.6 14.2 5 10.4 C5.4 6.8 8.4 3.9 12.2 3.7 L13 3.8",
            "M8.8 17.4 L7.4 21.2 L10.4 19.6 M15.2 17.4 L16.6 21.2 L13.6 19.6",
            "M8.8 11.2 L11 13.4 L15.4 8.6",
        )
    }
    val Leaf by lazy {
        icon(
            "leaf",
            "M5 19 C4 11 9 5 19.6 4.6 C19.6 14 14 19.4 6 19.2 L5 19.4",
            "M4.4 20.2 L13 11.2",
        )
    }
    val Calendar by lazy {
        icon(
            "calendar",
            "M4.4 6.4 L19.6 6.2 L19.8 19.8 L4.2 20 L4.4 6.2",
            "M4.4 10.6 L19.8 10.2 M8.2 3.8 L8.4 7.8 M15.8 3.6 L15.6 7.8",
            "M7.6 14.2 L8.8 14.2 M11.4 14.4 L12.6 14.4 M15.2 14.2 L16.4 14.2",
        )
    }
    val Phone by lazy {
        icon(
            "phone",
            "M7.6 3 L16.8 3 C17.6 3 18 3.5 18 4.2 L17.9 19.8 C17.9 20.6 17.4 21 16.6 21 L7.6 21.1 C6.8 21.1 6.4 20.6 6.4 19.9 L6.5 4.2 C6.5 3.4 6.9 2.9 7.8 3.1",
            "M10.2 18.4 L13.8 18.4",
        )
    }
    val Cloud by lazy {
        icon(
            "cloud",
            "M7.4 18.6 C4.4 18.8 2.8 16.4 3.4 14 C3.9 12 5.6 11.2 7.2 11.4 C7.4 8 10 5.8 13 6.2 C15.6 6.5 17.2 8.4 17.4 10.6 C20 10.6 21.6 12.4 21.2 14.8 C20.9 17.2 19 18.6 16.8 18.6 L7.2 18.7",
        )
    }
    val CloudOff by lazy {
        icon(
            "cloud-off",
            "M7.4 18.6 C4.4 18.8 2.8 16.4 3.4 14 C3.9 12 5.6 11.2 7.2 11.4 C7.4 8 10 5.8 13 6.2 C15.6 6.5 17.2 8.4 17.4 10.6 C20 10.6 21.6 12.4 21.2 14.8 C20.9 17.2 19 18.6 16.8 18.6 L7.2 18.7",
            "M3.4 3.6 L20.8 20.8",
        )
    }
    val Hourglass by lazy {
        icon(
            "hourglass",
            "M6.2 3.6 L17.8 3.4 M6 20.6 L18 20.4",
            "M7.2 3.8 C7.2 9 10.6 10.8 12 12 C13.4 13.2 16.8 15 16.8 20.2",
            "M16.8 3.8 C16.8 9 13.4 10.8 12 12 C10.6 13.2 7.2 15 7.2 20.2",
            "M9.6 18 L14.4 18",
        )
    }
    val Sync by lazy {
        icon(
            "sync",
            "M19.4 10 C18.4 6.2 14.6 4 10.8 5 C8.6 5.6 7 7 6 8.8 M5.4 4.6 L5.8 9.2 L10.4 8.8",
            "M4.6 14 C5.6 17.8 9.4 20 13.2 19 C15.4 18.4 17 17 18 15.2 M18.6 19.4 L18.2 14.8 L13.6 15.2",
        )
    }
    val Check by lazy { icon("check", "M4.2 12.6 L9.6 18 L20.4 5.2") }
    val Cross by lazy { icon("cross", "M5.2 5.4 L18.9 18.9 M18.6 5 L5.4 19.2") }
    val Eye by lazy {
        icon(
            "eye",
            "M2.8 12 C6 6.6 12 5.4 16.6 7.8 C18.6 8.9 20.2 10.4 21.4 12.2 C18.4 17.2 12.4 18.8 7.6 16.6 C5.6 15.6 4 14 2.6 12.1 L3 11.4",
            "M14.6 12 C14.6 13.5 13.4 14.8 12 14.7 C10.5 14.6 9.5 13.4 9.5 12 C9.5 10.6 10.6 9.4 12 9.5 C13.5 9.5 14.6 10.6 14.6 12.1",
        )
    }
    val Camera by lazy {
        icon(
            "camera",
            "M3.6 8.2 L7.6 8 L9.2 5.4 L14.8 5.3 L16.4 7.9 L20.4 8.1 L20.5 19 L3.4 19.2 L3.5 8",
            "M15.6 13.4 C15.6 15.6 13.8 17 12 16.9 C9.9 16.8 8.5 15.2 8.5 13.3 C8.6 11.3 10.2 9.9 12 10 C14 10.1 15.6 11.5 15.6 13.4",
        )
    }
    val Flag by lazy {
        icon(
            "flag",
            "M5.6 21.4 L5.4 3.4",
            "M5.6 4.2 C9 2.6 12 6.2 18.8 4.2 L17 9.2 L19 14 C13 16.2 10 12.2 5.8 14.4",
        )
    }
    val Clock by lazy {
        icon(
            "clock",
            "M12 3.4 C16.8 3.2 20.6 7 20.4 11.8 C20.2 16.6 16.4 20.4 11.6 20.2 C6.8 20 3.4 16.2 3.6 11.4 C3.8 7 7.4 3.5 12.2 3.5 L13 3.6",
            "M12 7.4 L12 12 L15.4 14",
        )
    }
    val Sliders by lazy {
        icon(
            "sliders",
            "M4 7 L20 6.8 M4 12.2 L20.2 12 M3.8 17.2 L20 17",
            "M9 4.6 L9.2 9.2 M15.6 9.8 L15.4 14.4 M8 14.8 L8.2 19.6",
        )
    }
    val Chip by lazy {
        icon(
            "chip",
            "M6.6 6.6 L17.4 6.4 L17.6 17.4 L6.4 17.6 L6.6 6.4",
            "M10 10 L14 10 L14 14 L10 14 L10 9.8",
            "M9.6 3.4 L9.6 6 M14.4 3.6 L14.4 6 M9.6 18 L9.6 20.6 M14.4 18 L14.4 20.4 M3.4 9.6 L6 9.6 M3.6 14.4 L6 14.4 M18 9.6 L20.6 9.6 M18 14.4 L20.4 14.4",
        )
    }
    val Info by lazy {
        icon(
            "info",
            "M12 3.4 C16.8 3.2 20.6 7 20.4 11.8 C20.2 16.6 16.4 20.4 11.6 20.2 C6.8 20 3.4 16.2 3.6 11.4 C3.8 7 7.4 3.5 12.2 3.5 L13 3.6",
            "M12 10.6 L12 16.4 M12 7.4 L12.1 7.8",
        )
    }
    val Warning by lazy {
        icon(
            "warning",
            "M12 3.6 L21 19.8 L3.2 20 L11.8 3.8",
            "M12 9.6 L12 14.4 M12 17 L12.1 17.2",
        )
    }
    val Gallery by lazy {
        icon(
            "gallery",
            "M3.6 5.2 L20.4 5 L20.6 18.8 L3.4 19 L3.6 5",
            "M4 16.4 L9 11.2 L13 15.2 L15.4 12.8 L20.2 17.4",
            "M15.6 8.4 L15.7 8.5",
        )
    }
    val Pencil by lazy {
        icon(
            "pencil",
            "M4.2 19.8 L5 15.6 L16 4.8 L19.4 8.2 L8.4 19 L4.2 19.8",
            "M13.6 7.2 L17 10.6",
        )
    }
    val Translate by lazy {
        icon(
            "translate",
            "M3.6 6 L13 5.8 M8.2 4 L8.4 6 M5.4 10.6 C7 10.6 9.6 9 10.6 6 M6.6 8.8 C7.4 11 9.4 12.4 11.2 12.8",
            "M12 20.4 L15.8 9.6 L19.6 20.2 M13.4 16.8 L18.2 16.6",
        )
    }
    val Arrow by lazy { icon("arrow", "M3.6 12.2 L19.8 11.8 M13.4 5.6 L20.2 11.9 L13.6 18.4") }
}
