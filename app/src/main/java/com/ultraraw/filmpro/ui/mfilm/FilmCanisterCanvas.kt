package com.ultraraw.filmpro.ui.mfilm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.ultraraw.filmpro.film.MFilmStock

@Composable
fun FilmCanister3D(
    stock: MFilmStock,
    scale: Float = 1.0f,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            val canisterW = w * 0.72f * scale
            val canisterH = h * 0.82f * scale
            val left = cx - canisterW / 2f
            val top = cy - canisterH / 2f

            // 1. Eje / Pivote metálico superior
            val spoolW = canisterW * 0.28f
            val spoolH = canisterH * 0.10f
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF4A4E51), Color(0xFFE2E6EA), Color(0xFF4A4E51))
                ),
                topLeft = Offset(cx - spoolW / 2f, top - spoolH),
                size = Size(spoolW, spoolH)
            )

            // 2. Tapa metálica superior
            val capH = canisterH * 0.08f
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF7A7F83), Color(0xFFF0F4F8), Color(0xFF7A7F83))
                ),
                topLeft = Offset(left - 2f, top),
                size = Size(canisterW + 4f, capH)
            )

            // 3. Cuerpo cilíndrico de la lata de película con degradado cilíndrico
            val bodyTop = top + capH
            val bodyH = canisterH - (capH * 2f)
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.Black.copy(alpha = 0.7f),
                        stock.canisterPrimaryColor,
                        Color.White.copy(alpha = 0.45f),
                        stock.canisterPrimaryColor,
                        Color.Black.copy(alpha = 0.9f)
                    )
                ),
                topLeft = Offset(left, bodyTop),
                size = Size(canisterW, bodyH)
            )

            // Perforaciones (sprockets) a la derecha
            val sprocketW = 4.dp.toPx()
            val sprocketH = 10.dp.toPx()
            val sprocketX = left + canisterW - sprocketW - 6.dp.toPx()
            for (i in 0..4) {
                val sy = bodyTop + 8.dp.toPx() + (i * 12.dp.toPx())
                if (sy < bodyTop + bodyH - 10.dp.toPx()) {
                    drawRect(
                        color = Color(0xFF070605),
                        topLeft = Offset(sprocketX, sy),
                        size = Size(sprocketW, sprocketH)
                    )
                }
            }

            // 4. Tapa metálica inferior
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF4A4E51), Color(0xFFB0B5B9), Color(0xFF4A4E51))
                ),
                topLeft = Offset(left - 2f, top + canisterH - capH),
                size = Size(canisterW + 4f, capH)
            )

            // Brillo de selección si está activo
            if (isSelected) {
                drawRect(
                    color = Color(0xFFFFD600),
                    topLeft = Offset(left - 3f, top - spoolH - 3f),
                    size = Size(canisterW + 6f, canisterH + spoolH + 6f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
    }
}
