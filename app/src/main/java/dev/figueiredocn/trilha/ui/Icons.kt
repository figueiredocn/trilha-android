package dev.figueiredocn.trilha.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Ícones do Trilha (os mesmos desenhos SVG do app do PC). */
object Ic {
    private fun fill(name: String, d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(d), fill = SolidColor(Color.Black)).build()

    private fun line(name: String, d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(
            addPathNodes(d), fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()

    val Play = fill("play", "M8 5v14l11-7z")
    val Pause = fill("pause", "M7 5h4v14H7zM13 5h4v14h-4z")
    val Prev = fill("prev", "M7 5h2v14H7zM20 5v14L10 12z")
    val Next = fill("next", "M15 5h2v14h-2zM4 5v14l10-7z")
    val Heart = fill("heart", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z")
    val MoreH = fill("more", "M5 10.2a1.8 1.8 0 1 1 0 3.6 1.8 1.8 0 0 1 0-3.6zM12 10.2a1.8 1.8 0 1 1 0 3.6 1.8 1.8 0 0 1 0-3.6zM19 10.2a1.8 1.8 0 1 1 0 3.6 1.8 1.8 0 0 1 0-3.6z")
    val MoreV = fill("morev", "M12 3.2a1.8 1.8 0 1 1 0 3.6 1.8 1.8 0 0 1 0-3.6zM12 10.2a1.8 1.8 0 1 1 0 3.6 1.8 1.8 0 0 1 0-3.6zM12 17.2a1.8 1.8 0 1 1 0 3.6 1.8 1.8 0 0 1 0-3.6z")

    val HeartLine = line("heartl", "M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z")
    val Search = line("search", "M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM20 20l-4-4")
    val Queue = line("queue", "M4 6h16M4 12h10M4 18h7M17 15l3 3-3 3")
    val Home = line("home", "M4 11l8-7 8 7v9h-5v-6H9v6H4z")
    val Lists = line("lists", "M4 6h12M4 12h12M4 18h8M18 14v6M15 17h6")
    val Gear = line("gear", "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2")
    val Down = line("down", "M6 9l6 6 6-6")
    val Radio = line("radio", "M12 10a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM7.8 7.8a6 6 0 0 0 0 8.4M16.2 7.8a6 6 0 0 1 0 8.4M5 5a10 10 0 0 0 0 14M19 5a10 10 0 0 1 0 14")
    val Plus = line("plus", "M12 5v14M5 12h14")
    val Trash = line("trash", "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13")
    val Check = line("check", "M5 12l5 5 9-10")
    val Close = line("close", "M6 6l12 12M18 6L6 18")
    val Back = line("back", "M15 6l-6 6 6 6")
    val Doc = line("doc", "M6 3h9l4 4v14H6zM14 3v5h5M9 13h7M9 17h7")
    val Timer = line("timer", "M12 5a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 9v4l2.5 2M9 2h6")
    val Download = line("download", "M12 4v11M7 10l5 5 5-5M5 20h14")
    val Drag = line("drag", "M5 9h14M5 15h14")
}
