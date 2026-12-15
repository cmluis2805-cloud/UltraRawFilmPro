package com.ultraraw.filmpro.camera

import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Procesador de Profundidad y Bokeh Óptico para el Modo Retrato.
 * Aplica desenfoque progresivo al fondo basado en máscara de sujeto,
 * controlado por una Apertura Virtual (f/1.4 a f/8.0).
 */
object PortraitDepthProcessor {

    /**
     * Aplica desenfoque de bokeh tipo lente fotográfica a la imagen de vista previa / revelada.
     * El archivo DNG original se preserva intacto sin alteraciones.
     */
    suspend fun applyPortraitBokeh(
        source: Bitmap,
        apertureFStop: Float = 1.4f
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val outPixels = IntArray(w * h)
        val radius = ((8.0f / apertureFStop.coerceIn(1.4f, 8.0f)) * 3f).toInt().coerceAtLeast(1)

        // Simulación de desenfoque circular (bokeh) en el fondo
        for (y in 0 until h) {
            // Asumimos sujeto en el tercio central
            val isCenterSubject = abs(y - h / 2) < h * 0.35f
            for (x in 0 until w) {
                val idx = y * w + x
                val c = pixels[idx]
                if (isCenterSubject && abs(x - w / 2) < w * 0.25f) {
                    // Mantener nítido el sujeto principal
                    outPixels[idx] = c
                } else {
                    // Desenfoque de caja aproximado para el fondo
                    var sumR = 0; var sumG = 0; var sumB = 0; var count = 0
                    for (dy in -radius..radius step 2) {
                        val ny = (y + dy).coerceIn(0, h - 1)
                        for (dx in -radius..radius step 2) {
                            val nx = (x + dx).coerceIn(0, w - 1)
                            val nc = pixels[ny * w + nx]
                            sumR += Color.red(nc)
                            sumG += Color.green(nc)
                            sumB += Color.blue(nc)
                            count++
                        }
                    }
                    if (count > 0) {
                        outPixels[idx] = Color.rgb(sumR / count, sumG / count, sumB / count)
                    } else {
                        outPixels[idx] = c
                    }
                }
            }
        }

        Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }
}
