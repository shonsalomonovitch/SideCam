package com.tomicam.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

enum class Glyph { PLAY, SETTINGS, STAR, AUDIO, MUTE, MOVE, FRAME, QUALITY, PIP, HIDE, CAMERA, BACK, ZOOM, EXIT }

@Composable
fun IconGlyph(glyph: Glyph, modifier: Modifier = Modifier, tint: Color = Accent, size: Int = 25) {
    Canvas(modifier.size(size.dp)) {
        scale(this.size.width / 24f, this.size.height / 24f, Offset.Zero) {
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(tint, Offset(x1, y1), Offset(x2, y2), 1.7f, StrokeCap.Round)
            fun rect(x: Float, y: Float, w: Float, h: Float) =
                drawRoundRect(tint, Offset(x, y), Size(w, h), CornerRadius(2f), style = Stroke(1.7f))
            fun path(vararg points: Pair<Float, Float>) {
                val shape = Path().apply {
                    moveTo(points.first().first, points.first().second)
                    points.drop(1).forEach { lineTo(it.first, it.second) }
                }
                drawPath(shape, tint, style = Stroke(1.7f, cap = StrokeCap.Round))
            }
            when (glyph) {
                Glyph.PLAY -> path(8f to 4f, 20f to 12f, 8f to 20f, 8f to 4f)
                Glyph.SETTINGS -> {
                    (6..18 step 6).forEach { y -> line(3f, y.toFloat(), 21f, y.toFloat()) }
                    listOf(8f to 6f, 16f to 12f, 10f to 18f).forEach {
                        drawCircle(Background, 3f, Offset(it.first, it.second))
                        drawCircle(tint, 3f, Offset(it.first, it.second), style = Stroke(1.5f))
                    }
                }
                Glyph.STAR -> path(12f to 3f, 15f to 9f, 22f to 10f, 17f to 15f, 18f to 22f,
                    12f to 19f, 6f to 22f, 7f to 15f, 2f to 10f, 9f to 9f, 12f to 3f)
                Glyph.AUDIO, Glyph.MUTE -> {
                    path(3f to 9f, 7f to 9f, 12f to 5f, 12f to 19f, 7f to 15f, 3f to 15f, 3f to 9f)
                    if (glyph == Glyph.AUDIO) {
                        drawArc(tint, -40f, 80f, false, Offset(9f, 6f), Size(10f, 12f), style = Stroke(1.7f))
                        drawArc(tint, -40f, 80f, false, Offset(8f, 3f), Size(15f, 18f), style = Stroke(1.7f))
                    } else {
                        line(16f, 9f, 22f, 15f); line(22f, 9f, 16f, 15f)
                    }
                }
                Glyph.MOVE -> {
                    line(12f, 3f, 12f, 21f); line(3f, 12f, 21f, 12f)
                    path(9f to 6f, 12f to 3f, 15f to 6f)
                    path(9f to 18f, 12f to 21f, 15f to 18f)
                    path(6f to 9f, 3f to 12f, 6f to 15f)
                    path(18f to 9f, 21f to 12f, 18f to 15f)
                }
                Glyph.FRAME -> {
                    rect(2f, 5f, 20f, 14f); line(6f, 8f, 6f, 16f); line(18f, 8f, 18f, 16f)
                }
                Glyph.QUALITY -> {
                    line(5f, 19f, 5f, 15f); line(10f, 19f, 10f, 11f)
                    line(15f, 19f, 15f, 7f); line(20f, 19f, 20f, 3f)
                }
                Glyph.PIP -> {
                    rect(2f, 4f, 20f, 16f); rect(12f, 12f, 7f, 5f)
                }
                Glyph.HIDE -> line(5f, 12f, 19f, 12f)
                Glyph.CAMERA -> { rect(2f, 6f, 14f, 12f); path(16f to 10f, 22f to 7f, 22f to 17f, 16f to 14f) }
                Glyph.BACK -> path(14f to 5f, 7f to 12f, 14f to 19f)
                Glyph.EXIT -> { line(6f, 6f, 18f, 18f); line(6f, 18f, 18f, 6f) }
                Glyph.ZOOM -> {
                    drawCircle(tint, 6f, Offset(10f, 10f), style = Stroke(1.7f))
                    line(14.5f, 14.5f, 21f, 21f)
                    line(7f, 10f, 13f, 10f); line(10f, 7f, 10f, 13f)
                }
            }
        }
    }
}
