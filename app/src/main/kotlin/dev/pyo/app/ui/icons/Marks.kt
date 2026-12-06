package dev.pyo.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// Pyo's own marks, as the dashboard draws them.

object Marks {
    /** The Pyo duck (pyo dash/public/favicon.svg). */
    val Pyo: ImageVector by lazy {
        ImageVector.Builder("Pyo", 24.dp, 24.dp, 24f, 24f)
            .addPath(addPathNodes("M4.15 6.02C5.14 2.95 7.63 1 10.8 1C14.65 1 17.36 3.85 17.64 7.7C17.68 9.96 18.72 10.73 20.08 11.59C21.57 12.5 22.57 13.36 22.52 14.58C22.48 16.3 20.31 17.48 17.82 17.43C14.87 17.43 12.61 15.85 11.93 13.22C11.89 13.04 11.75 12.91 11.75 13.13C11.48 15.53 13.92 18.65 17.36 18.65C18.72 18.7 19.94 18.34 20.94 17.66C19.85 20.6 16.23 22.95 11.93 22.95C6.73 22.95 2.52 19.47 2.52 14.94C2.52 12.68 3.92 11.32 3.87 9.74C2.65 9.42 1.43 8.83 1.43 7.79C1.43 6.79 2.88 6.34 4.15 6.02ZM7.31 6.98C7.31 7.35 7.01 7.65 6.64 7.65C6.26 7.65 5.96 7.35 5.96 6.98C5.96 6.6 6.26 6.3 6.64 6.3C7.01 6.3 7.31 6.6 7.31 6.98ZM10.48 6.98C10.48 7.35 10.18 7.65 9.8 7.65C9.43 7.65 9.13 7.35 9.13 6.98C9.13 6.6 9.43 6.3 9.8 6.3C10.18 6.3 10.48 6.6 10.48 6.98Z"), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd)
            .build()
    }

    /** The project mark: three pointy-top hexagons (pyo dash ProjectIcon), outlined. */
    val Project: ImageVector by lazy { project(filled = false) }

    /** The project mark, filled, for the open tab. */
    val ProjectFill: ImageVector by lazy { project(filled = true) }

    /** GitHub's octocat, the same Simple Icons path the dashboard uses. */
    val GitHub: ImageVector by lazy {
        ImageVector.Builder("GitHub", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                addPathNodes("M12 .297c-6.63 0-12 5.373-12 12 0 5.303 3.438 9.8 8.205 11.385.6.113.82-.258.82-.577 0-.285-.01-1.04-.015-2.04-3.338.724-4.042-1.61-4.042-1.61C4.422 18.07 3.633 17.7 3.633 17.7c-1.087-.744.084-.729.084-.729 1.205.084 1.838 1.236 1.838 1.236 1.07 1.835 2.809 1.305 3.495.998.108-.776.417-1.305.76-1.605-2.665-.3-5.466-1.332-5.466-5.93 0-1.31.465-2.38 1.235-3.22-.135-.303-.54-1.523.105-3.176 0 0 1.005-.322 3.3 1.23.96-.267 1.98-.399 3-.405 1.02.006 2.04.138 3 .405 2.28-1.552 3.285-1.23 3.285-1.23.645 1.653.24 2.873.12 3.176.765.84 1.23 1.91 1.23 3.22 0 4.61-2.805 5.625-5.475 5.92.42.36.81 1.096.81 2.22 0 1.606-.015 2.896-.015 3.286 0 .315.21.69.825.57C20.565 22.092 24 17.592 24 12.297c0-6.627-5.373-12-12-12"),
                fill = SolidColor(Color.Black),
            )
            .build()
    }
}

private fun project(filled: Boolean): ImageVector {
    val sq = sqrt(3f)
    val width = 80f
    val step = 112f
    val topX = 128f
    val row = step * sq / 2f
    val topY = 128f - (row + 2f * width / sq + 16f) / 2f + 8f + width / sq
    val centres = listOf(topX to topY, topX - step / 2f to topY + row, topX + step / 2f to topY + row)
    val b = ImageVector.Builder(if (filled) "ProjectFill" else "Project", 24.dp, 24.dp, 256f, 256f)
    val w = if (filled) width + 8f else width
    for ((cx, cy) in centres) {
        val r = w / sq
        val draw: PathBuilder.() -> Unit = {
            listOf(-90, -30, 30, 90, 150, 210).forEachIndexed { i, deg ->
                val a = Math.toRadians(deg.toDouble())
                val x = cx + r * cos(a).toFloat()
                val y = cy + r * sin(a).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        if (filled) b.path(fill = SolidColor(Color.Black), pathBuilder = draw)
        else b.path(stroke = SolidColor(Color.Black), strokeLineWidth = 16f, strokeLineJoin = StrokeJoin.Round, pathBuilder = draw)
    }
    return b.build()
}
