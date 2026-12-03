package com.tongyan.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

object TyIcons {
    val Home = stroke("M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5.5v-6.5h-5V21H4a1 1 0 0 1-1-1z")
    val Wallet = stroke("M2.5 6.5A2 2 0 0 1 4.5 4.5h15a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2h-15a2 2 0 0 1-2-2zM2.5 9.5h19M15.5 14.5h3")
    val Game = stroke("M6 7h12a3.5 3.5 0 0 1 3.5 3.5v3A3.5 3.5 0 0 1 18 17H6a3.5 3.5 0 0 1-3.5-3.5v-3A3.5 3.5 0 0 1 6 7zM8 10v4M6 12h4", circle(15.5f, 11f, 0.7f), circle(17.5f, 13f, 0.7f))
    val Room = stroke(circle(9f, 8f, 3.2f), "M3 20c0-3.2 2.7-5.5 6-5.5s6 2.3 6 5.5", circle(16.8f, 9.2f, 2.3f), "M16.5 14.2c2.5 0 4.5 1.8 4.5 4.5")
    val Back = stroke("M19 12H5M12 19l-7-7 7-7")
    val Chevron = stroke("M9 18l6-6-6-6")
    val Plus = stroke("M12 5v14M5 12h14")
    val Check = stroke("M20 6 9 17l-5-5")
    val Close = stroke("M18 6 6 18M6 6l12 12")
    val Moon = stroke("M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z")
    val Sun = stroke(circle(12f, 12f, 4f), "M12 2.5v2M12 19.5v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2.5 12h2M19.5 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
    val Wifi = stroke("M5 12.6a10 10 0 0 1 14 0M8.5 16.1a5 5 0 0 1 7 0", circle(12f, 19.2f, 0.8f))
    val Refresh = stroke("M21 12a9 9 0 1 1-2.6-6.4L21 8M21 3v5h-5")
}

private fun circle(cx: Float, cy: Float, r: Float) =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

private fun stroke(vararg paths: String): ImageVector = ImageVector.Builder(
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    for (p in paths) {
        addPath(
            pathData = addPathNodes(p),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.95f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
}.build()
