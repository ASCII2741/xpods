/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package io.github.ascii2741.xpods.presentation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Xpods outline icon set: 24dp grid, 1.75 strokes with round caps and joins.
 * Everything is drawn in black so `Icon(tint = ...)` recolours it.
 */
object XpodsIcons {
    val Back: ImageVector by lazy { icon("Back", "M14.5 5.5L8 12l6.5 6.5", autoMirror = true) }

    /** Plain chevron for in-app navigation. */
    val Forward: ImageVector by lazy { icon("Forward", "M9.5 5.5L16 12l-6.5 6.5", autoMirror = true) }

    val Check: ImageVector by lazy { icon("Check", "M5.5 12.5l4.2 4.2L18.5 8") }

    val Close: ImageVector by lazy { icon("Close", "M6.5 6.5l11 11M17.5 6.5l-11 11") }

    val Clear: ImageVector by lazy {
        icon("Clear", circle(12f, 12f, 8.5f) + "M9.3 9.3l5.4 5.4M14.7 9.3l-5.4 5.4")
    }

    /** Eight-tooth gear (outer radius 9.5, root 7.1) around a hub. */
    val Settings: ImageVector by lazy {
        icon(
            "Settings",
            "M10.65 5.03L10.84 2.57A9.5 9.5 0 0 1 13.16 2.57L13.35 5.03A7.1 7.1 0 0 1 15.97 6.11" +
                "L17.85 4.51A9.5 9.5 0 0 1 19.49 6.15L17.89 8.03A7.1 7.1 0 0 1 18.97 10.65" +
                "L21.43 10.84A9.5 9.5 0 0 1 21.43 13.16L18.97 13.35A7.1 7.1 0 0 1 17.89 15.97" +
                "L19.49 17.85A9.5 9.5 0 0 1 17.85 19.49L15.97 17.89A7.1 7.1 0 0 1 13.35 18.97" +
                "L13.16 21.43A9.5 9.5 0 0 1 10.84 21.43L10.65 18.97A7.1 7.1 0 0 1 8.03 17.89" +
                "L6.15 19.49A9.5 9.5 0 0 1 4.51 17.85L6.11 15.97A7.1 7.1 0 0 1 5.03 13.35" +
                "L2.57 13.16A9.5 9.5 0 0 1 2.57 10.84L5.03 10.65A7.1 7.1 0 0 1 6.11 8.03" +
                "L4.51 6.15A9.5 9.5 0 0 1 6.15 4.51L8.03 6.11A7.1 7.1 0 0 1 10.65 5.03Z" +
                circle(12f, 12f, 3f),
        )
    }

    val Play: ImageVector by lazy { icon("Play", PLAY, fills = PLAY) }

    val Pause: ImageVector by lazy { icon("Pause", PAUSE, fills = PAUSE) }

    // Directional icons (back, forward, send, volume, external link) mirror in right-to-left
    // layouts, as Material's AutoMirrored set does.
    val VolumeLow: ImageVector by lazy { icon("VolumeLow", SPEAKER + "M16 9a4.2 4.2 0 0 1 0 6", autoMirror = true) }

    val VolumeHigh: ImageVector by lazy {
        icon("VolumeHigh", SPEAKER + "M16 9a4.2 4.2 0 0 1 0 6M18.5 6.5a8 8 0 0 1 0 11", autoMirror = true)
    }

    val Bolt: ImageVector by lazy { icon("Bolt", "", fills = "M13 3L6 13.5h5L10.5 21L18 10.5h-5Z") }

    /** For links that leave the app only; in-app navigation uses [Forward]. */
    val ExternalLink: ImageVector by lazy {
        icon(
            "ExternalLink",
            "M13.5 4.5h6v6M19.5 4.5L11 13" +
                "M18 14v3.5a2 2 0 0 1-2 2H6.5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2H10",
            autoMirror = true,
        )
    }

    val Privacy: ImageVector by lazy {
        icon("Privacy", "M12 3.5l7 2.5v5.5c0 4.5-3 7.5-7 9c-4-1.5-7-4.5-7-9V6Z" + "M9 12l2.2 2.2L15 10.5")
    }

    val Send: ImageVector by lazy {
        icon("Send", "M20 4L14.5 20L11 13L4 9.5Z" + "M20 4L11 13", autoMirror = true)
    }

    /** Listening mode Off: a struck circle. */
    val ModeOff: ImageVector by lazy { icon("ModeOff", circle(12f, 12f, 8f) + "M6.5 6.5l11 11") }

    /** Listening mode Transparency: a dot with open arcs. */
    val ModeTransparency: ImageVector by lazy {
        icon(
            "ModeTransparency",
            circle(12f, 12f, 2.5f) +
                "M7.2 7.2a6.8 6.8 0 0 0 0 9.6M16.8 7.2a6.8 6.8 0 0 1 0 9.6" +
                "M4.2 4.8a10.5 10.5 0 0 0 0 14.4M19.8 4.8a10.5 10.5 0 0 1 0 14.4",
        )
    }

    /** Listening mode Adaptive: a wave with a spark. */
    val ModeAdaptive: ImageVector by lazy {
        icon("ModeAdaptive", "M3 12c2 0 2-5 4.5-5s2.5 10 5 10s2.5-7 4.5-7s2 2 4 2" + "M18.5 3.5v3M17 5h3")
    }

    /** Listening mode Noise Cancellation: closed concentric rings. */
    val ModeNoiseCancellation: ImageVector by lazy {
        icon(
            "ModeNoiseCancellation",
            circle(12f, 12f, 8.5f) + circle(12f, 12f, 4.8f) + circle(12f, 12f, 1.3f),
            fills = circle(12f, 12f, 1.3f),
        )
    }

    val Heart: ImageVector by lazy {
        icon(
            "Heart",
            "M12 20s-7.5-4.6-7.5-10A4.3 4.3 0 0 1 12 7.4A4.3 4.3 0 0 1 19.5 10c0 5.4-7.5 10-7.5 10Z" +
                "M7.5 12.2h2.3l1.3-2.4l1.8 4.2l1.2-1.8h2.4",
        )
    }

    val Find: ImageVector by lazy {
        icon("Find", circle(12f, 12f, 2.2f) + circle(12f, 12f, 7f) + "M12 2.5V5M12 19v2.5M2.5 12H5M19 12h2.5")
    }

    val Camera: ImageVector by lazy {
        icon(
            "Camera",
            "M4 8.5A1.5 1.5 0 0 1 5.5 7h2l1.3-2h6.4l1.3 2h2A1.5 1.5 0 0 1 20 8.5v9" +
                "A1.5 1.5 0 0 1 18.5 19h-13A1.5 1.5 0 0 1 4 17.5Z" + circle(12f, 13f, 3.3f),
        )
    }

    val Mic: ImageVector by lazy {
        icon("Mic", rrect(9f, 3f, 6f, 11f, 3f) + "M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21")
    }

    val Translate: ImageVector by lazy {
        icon(
            "Translate",
            "M4 5.5h9M8.5 3.5v2M11 5.5c-0.7 4-3.2 7-6.5 8.5M6.5 9c1 2 2.8 3.7 5 4.5" +
                "M12.5 20.5l4-9.5l4 9.5M14 17.5h5",
        )
    }

    val HeadGesture: ImageVector by lazy {
        icon(
            "HeadGesture",
            circle(12f, 9.5f, 4.5f) + "M5 20.5c1-3.4 3.7-5 7-5s6 1.6 7 5" + "M20 5v5M18.2 8.2l1.8 1.8l1.8-1.8",
        )
    }

    val Bluetooth: ImageVector by lazy { icon("Bluetooth", "M7 7.5l10 9l-5 4.5V3l5 4.5l-10 9") }

    /** Draw over other apps: a window on top of another. */
    val Overlay: ImageVector by lazy {
        icon(
            "Overlay",
            rrect(4f, 9f, 11f, 11f, 2.5f) +
                "M9 9V6.5A2.5 2.5 0 0 1 11.5 4h6A2.5 2.5 0 0 1 20 6.5v6a2.5 2.5 0 0 1-2.5 2.5H15",
        )
    }

    val Bell: ImageVector by lazy {
        icon("Bell", "M6.5 16.5V11a5.5 5.5 0 0 1 11 0v5.5l1.5 1.5H5Z" + "M10 20.5h4")
    }

    val Ear: ImageVector by lazy {
        icon(
            "Ear",
            "M7 10a5.5 5.5 0 0 1 11 0c0 3.5-3 4-3 7a3 3 0 0 1-5.7 1.3" +
                "M10 10.5a2.5 2.5 0 0 1 5 0c0 1.2-1.5 1.5-2 2.5",
        )
    }

    val Widget: ImageVector by lazy {
        icon("Widget", rrect(4f, 4f, 7f, 7f, 2f) + rrect(13f, 4f, 7f, 7f, 2f) + rrect(4f, 13f, 16f, 7f, 2f))
    }

    val Terminal: ImageVector by lazy {
        icon("Terminal", rrect(3.5f, 5f, 17f, 14f, 3f) + "M7.5 10l2.5 2.2l-2.5 2.3M12.5 14.5h4")
    }

    val Equalizer: ImageVector by lazy {
        icon(
            "Equalizer",
            "M6 4v3M6 11v9M12 4v9M12 17v3M18 4v2M18 10v10" +
                circle(6f, 9f, 2f) + circle(12f, 15f, 2f) + circle(18f, 8f, 2f),
        )
    }

    val Battery: ImageVector by lazy {
        icon("Battery", rrect(3f, 7.5f, 16f, 9f, 2.5f) + "M21.5 10.5v3", fills = rrect(5.5f, 10f, 7.5f, 4f, 1f))
    }

    val Home: ImageVector by lazy {
        icon("Home", "M4.5 10.5L12 4l7.5 6.5V18a2 2 0 0 1-2 2h-11a2 2 0 0 1-2-2Z" + "M9.5 20v-5.5h5V20")
    }

    /** A stopwatch. */
    val Timer: ImageVector by lazy { icon("Timer", circle(12f, 13.5f, 7.5f) + "M12 9.5v4l2.5 2M9.5 3h5M12 3v3") }
}

private const val PLAY = "M8 5.5v13l10.5-6.5Z"
private val PAUSE = rrect(7f, 5.5f, 3.5f, 13f, 1.2f) + rrect(13.5f, 5.5f, 3.5f, 13f, 1.2f)
private const val SPEAKER = "M4 10v4h3l5 4V6l-5 4Z"
private val Ink = SolidColor(Color.Black)

/** One icon: [strokes] drawn as 1.75 round outlines, [fills] as solid shapes underneath. */
private fun icon(name: String, strokes: String, fills: String = "", autoMirror: Boolean = false): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).apply {
        if (fills.isNotEmpty()) addPath(addPathNodes(fills), fill = Ink)
        if (strokes.isNotEmpty()) {
            addPath(
                addPathNodes(strokes),
                stroke = Ink,
                strokeLineWidth = 1.75f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

/** SVG path for a circle, as two half arcs. */
private fun circle(cx: Float, cy: Float, r: Float): String =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"

/** SVG path for a rounded rectangle, drawn clockwise from the top-left corner. */
private fun rrect(x: Float, y: Float, w: Float, h: Float, r: Float): String =
    "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}" +
        "h${2 * r - w}a$r $r 0 0 1 ${-r} ${-r}v${2 * r - h}a$r $r 0 0 1 $r ${-r}Z"
