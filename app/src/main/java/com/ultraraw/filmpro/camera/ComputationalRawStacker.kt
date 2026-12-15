package com.ultraraw.filmpro.camera

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

object ComputationalRawStacker {

    enum class StackMode {
        PURE_RAW,
        SUPER_RESOLUTION,
        ASTRO_NIGHT,
        LINEAR_HDR
    }

    suspend fun stackBitmaps(
        bitmaps: List<Bitmap>,
        mode: StackMode
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (bitmaps.isEmpty()) return@withContext null
        if (bitmaps.size == 1 || mode == StackMode.PURE_RAW) return@withContext bitmaps.first()

        val ref = bitmaps.first()
        val w = ref.width
        val h = ref.height
        val size = w * h

        val accumR = FloatArray(size)
        val accumG = FloatArray(size)
        val accumB = FloatArray(size)
        val weights = FloatArray(size)

        for (bmp in bitmaps) {
            val px = IntArray(size)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            for (i in 0 until size) {
                val c = px[i]
                val r = ((c shr 16) and 0xFF).toFloat()
                val g = ((c shr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()

                accumR[i] += r
                accumG[i] += g
                accumB[i] += b
                weights[i] += 1f
            }
        }

        val outPixels = IntArray(size)
        for (i in 0 until size) {
            val div = max(1f, weights[i])
            val ri = (accumR[i] / div).coerceIn(0f, 255f).toInt()
            val gi = (accumG[i] / div).coerceIn(0f, 255f).toInt()
            val bi = (accumB[i] / div).coerceIn(0f, 255f).toInt()
            outPixels[i] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
        }

        Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }
}
