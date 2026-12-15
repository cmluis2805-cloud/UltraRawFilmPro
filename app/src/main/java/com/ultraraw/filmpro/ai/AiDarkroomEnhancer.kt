package com.ultraraw.filmpro.ai

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object AiDarkroomEnhancer {
    /**
     * Aplica reducción de ruido cromático inteligente en sombras (Bilateral Filter simulado)
     * preservando bordes nítidos y texturas analógicas.
     */
    suspend fun denoiseShadows(source: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val c = pixels[idx]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val luma = (0.299f * r + 0.587f * g + 0.114f * b)

                if (luma < 60f) {
                    val avgR = (r * 2 + Color.red(pixels[(y.coerceIn(1, h - 2)) * w + (x - 1).coerceIn(0, w - 1)])) / 3
                    val avgG = (g * 2 + Color.green(pixels[(y.coerceIn(1, h - 2)) * w + (x - 1).coerceIn(0, w - 1)])) / 3
                    val avgB = (b * 2 + Color.blue(pixels[(y.coerceIn(1, h - 2)) * w + (x - 1).coerceIn(0, w - 1)])) / 3
                    out[idx] = Color.rgb(avgR, avgG, avgB)
                } else {
                    out[idx] = c
                }
            }
        }
        Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}
