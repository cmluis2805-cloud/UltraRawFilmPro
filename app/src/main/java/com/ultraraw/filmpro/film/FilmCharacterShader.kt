package com.ultraraw.filmpro.film

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.min

object FilmCharacterShader {
    data class ImperfectionsConfig(
        val lightLeaks: Float = 0f,
        val vintageOptics: Float = 0f,
        val irregularChemistry: Float = 0f
    )

    fun apply(source: Bitmap, config: ImperfectionsConfig): Bitmap {
        if (config.lightLeaks == 0f && config.vintageOptics == 0f && config.irregularChemistry == 0f) {
            return source
        }
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)

        val rnd = java.util.Random(1337L)
        for (y in 0 until h) {
            val ny = y.toFloat() / h
            for (x in 0 until w) {
                val nx = x.toFloat() / w
                val idx = y * w + x
                val c = pixels[idx]
                var r = Color.red(c).toFloat()
                var g = Color.green(c).toFloat()
                var b = Color.blue(c).toFloat()

                if (config.lightLeaks > 0f) {
                    val edgeDist = min(nx, 1f - nx)
                    if (edgeDist < 0.12f) {
                        val factor = (0.12f - edgeDist) / 0.12f * config.lightLeaks * 60f
                        r = (r + factor * 2.5f).coerceIn(0f, 255f)
                        g = (g + factor * 1.2f).coerceIn(0f, 255f)
                    }
                }

                if (config.vintageOptics > 0f) {
                    val cx = nx - 0.5f
                    val cy = ny - 0.5f
                    val distSq = cx * cx + cy * cy
                    val vig = 1f - config.vintageOptics * distSq * 0.5f
                    r *= vig; g *= vig; b *= vig
                }

                if (config.irregularChemistry > 0f) {
                    val noise = (rnd.nextFloat() - 0.5f) * config.irregularChemistry * 15f
                    r = (r + noise).coerceIn(0f, 255f)
                    g = (g + noise).coerceIn(0f, 255f)
                    b = (b + noise).coerceIn(0f, 255f)
                }

                out[idx] = Color.rgb(r.toInt(), g.toInt(), b.toInt())
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}
