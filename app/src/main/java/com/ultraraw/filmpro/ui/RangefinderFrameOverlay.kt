package com.ultraraw.filmpro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun RangefinderFrameOverlay(
    mode: String,
    modifier: Modifier = Modifier
) {
    if (mode == "OFF") return
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val factor = if (mode == "35mm") 0.75f else 0.55f
        val fw = w * factor
        val fh = h * factor
        val left = (w - fw) / 2f
        val top = (h - fh) / 2f

        drawRect(Color.Black.copy(alpha = 0.25f))
        drawRect(
            color = Color.Black.copy(alpha = 0.0f),
            topLeft = Offset(left, top),
            size = Size(fw, fh)
        )

        val frameColor = Color.White.copy(alpha = 0.85f)
        val stroke = 1.2.dp.toPx()

        drawRect(
            color = frameColor,
            topLeft = Offset(left, top),
            size = Size(fw, fh),
            style = Stroke(stroke)
        )

        val markLen = 16.dp.toPx()
        drawLine(frameColor, Offset(left, top - 6.dp.toPx()), Offset(left, top + markLen), stroke * 1.5f)
        drawLine(frameColor, Offset(left - 6.dp.toPx(), top), Offset(left + markLen, top), stroke * 1.5f)
        drawLine(frameColor, Offset(left + fw, top - 6.dp.toPx()), Offset(left + fw, top + markLen), stroke * 1.5f)
        drawLine(frameColor, Offset(left + fw + 6.dp.toPx(), top), Offset(left + fw - markLen, top), stroke * 1.5f)
        drawLine(frameColor, Offset(left, top + fh + 6.dp.toPx()), Offset(left, top + fh - markLen), stroke * 1.5f)
        drawLine(frameColor, Offset(left - 6.dp.toPx(), top + fh), Offset(left + markLen, top + fh), stroke * 1.5f)
        drawLine(frameColor, Offset(left + fw, top + fh + 6.dp.toPx()), Offset(left + fw, top + fh - markLen), stroke * 1.5f)
        drawLine(frameColor, Offset(left + fw + 6.dp.toPx(), top + fh), Offset(left + fw - markLen, top + fh), stroke * 1.5f)
    }
}
