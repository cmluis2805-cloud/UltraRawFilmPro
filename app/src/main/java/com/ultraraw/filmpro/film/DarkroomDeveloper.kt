package com.ultraraw.filmpro.film

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class DngEntry(
    val uri: Uri,
    val name: String,
    val dateAdded: Long,
    val sizeBytes: Long
)

object DarkroomDeveloper {

    private const val PHOTO_PIVOT = 0.11
    private val PHOTO_C0: Double = run {
        val y0 = 1.055 * PHOTO_PIVOT.pow(1.0 / 2.4) - 0.055
        ln(y0 / (1.0 - y0))
    }
    private const val HAL_W = 180
    private const val HAL_H = 120
    private const val GRAIN_GAIN = 1.7320508f

    private val lutCache = LruCache<String, CubeLut>(8)

    fun loadDngBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val src = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                if (w > 0 && h > 0) {
                    val scale = maxDim.toFloat() / max(w, h).toFloat()
                    if (scale < 1f) {
                        decoder.setTargetSize(
                            max(1, (w * scale).toInt()),
                            max(1, (h * scale).toInt())
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun develop(
        context: Context,
        source: Bitmap,
        film: Film,
        grainEnabled: Boolean = true
    ): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val lut = loadLut(context, film)
        val evMul = 2.0.pow(film.ev.toDouble()).toFloat()

        // 1. Convertir entrada a lineal y construir rejilla de halacion 180x120
        val linR = FloatArray(w * h)
        val linG = FloatArray(w * h)
        val linB = FloatArray(w * h)
        val halGrid = FloatArray(HAL_W * HAL_H)
        val halCounts = IntArray(HAL_W * HAL_H)

        for (y in 0 until h) {
            val ny = (y.toFloat() / max(1, h - 1)) * 2f - 1f
            val gy = (y * HAL_H / h).coerceIn(0, HAL_H - 1)
            for (x in 0 until w) {
                val i = y * w + x
                val c = pixels[i]
                val r = srgbToLin(((c shr 16) and 0xFF) / 255f)
                val g = srgbToLin(((c shr 8) and 0xFF) / 255f)
                val b = srgbToLin((c and 0xFF) / 255f)

                val nx = (x.toFloat() / max(1, w - 1)) * 2f - 1f
                val vig = 1f - 0.12f * ((nx * nx + ny * ny) * 0.5f)
                val lr = r * vig * evMul
                val lg = g * vig * evMul
                val lb = b * vig * evMul
                linR[i] = lr
                linG[i] = lg
                linB[i] = lb

                val luma = 0.2126729f * lr + 0.7151522f * lg + 0.0721750f * lb
                val own = max(0f, luma - film.halThr)
                val gx = (x * HAL_W / w).coerceIn(0, HAL_W - 1)
                val gi = gy * HAL_W + gx
                halGrid[gi] += own
                halCounts[gi]++
            }
        }

        for (i in halGrid.indices) {
            if (halCounts[i] > 0) halGrid[i] /= halCounts[i].toFloat()
        }

        // Blur separable [1 2 1]/4 en 180x120 (H luego V)
        val halTmp = FloatArray(HAL_W * HAL_H)
        for (y in 0 until HAL_H) {
            val row = y * HAL_W
            for (x in 0 until HAL_W) {
                val c0 = halGrid[row + max(0, x - 1)]
                val c1 = halGrid[row + x]
                val c2 = halGrid[row + min(HAL_W - 1, x + 1)]
                halTmp[row + x] = (c0 + 2f * c1 + c2) * 0.25f
            }
        }
        for (y in 0 until HAL_H) {
            val y0 = max(0, y - 1) * HAL_W
            val y1 = y * HAL_W
            val y2 = min(HAL_H - 1, y + 1) * HAL_W
            for (x in 0 until HAL_W) {
                halGrid[y1 + x] = (halTmp[y0 + x] + 2f * halTmp[y1 + x] + halTmp[y2 + x]) * 0.25f
            }
        }

        // 2. Finish: halacion + curva photo/parametrica + LUT 3D + grano correlado
        val grainAmt = if (grainEnabled) film.grainAmount() else 0f
        val rnd = java.util.Random(42L)
        val prevRow = FloatArray(w)
        val out = IntArray(w * h)

        val mono = film.mono
        val monoSum = if (mono != null) max(1e-5f, mono[0] + mono[1] + mono[2]) else 1f

        for (y in 0 until h) {
            val fy = (y.toFloat() / max(1, h - 1)) * (HAL_H - 1)
            val gy0 = fy.toInt().coerceIn(0, HAL_H - 1)
            val gy1 = min(HAL_H - 1, gy0 + 1)
            val ty = fy - gy0
            var n0 = 0f; var n1 = 0f; var n2 = 0f; var n3 = 0f

            for (x in 0 until w) {
                val i = y * w + x
                val fx = (x.toFloat() / max(1, w - 1)) * (HAL_W - 1)
                val gx0 = fx.toInt().coerceIn(0, HAL_W - 1)
                val gx1 = min(HAL_W - 1, gx0 + 1)
                val tx = fx - gx0

                val g00 = halGrid[gy0 * HAL_W + gx0]
                val g10 = halGrid[gy0 * HAL_W + gx1]
                val g01 = halGrid[gy1 * HAL_W + gx0]
                val g11 = halGrid[gy1 * HAL_W + gx1]
                val glow = ((g00 * (1f - tx) + g10 * tx) * (1f - ty) +
                    (g01 * (1f - tx) + g11 * tx) * ty) * film.halation

                val rLin = linR[i] + glow * film.halTint[0]
                val gLin = linG[i] + glow * film.halTint[1]
                val bLin = linB[i] + glow * film.halTint[2]

                var rOut: Float
                var gOut: Float
                var bOut: Float

                if (lut != null) {
                    val pr = photoCurve(rLin)
                    val pg = photoCurve(gLin)
                    val pb = photoCurve(bLin)
                    val rgb = sampleLut(lut, pr, pg, pb)
                    rOut = rgb[0]; gOut = rgb[1]; bOut = rgb[2]
                } else {
                    val l = 0.2126729f * rLin + 0.7151522f * gLin + 0.0721750f * bLin
                    var cr = l + (rLin - l) * film.sat
                    var cg = l + (gLin - l) * film.sat
                    var cb = l + (bLin - l) * film.sat
                    if (mono != null || film.kind == FilmKind.BW) {
                        val m = mono ?: floatArrayOf(0.30f, 0.59f, 0.11f)
                        val v = (cr * m[0] + cg * m[1] + cb * m[2]) / monoSum
                        cr = v; cg = v; cb = v
                    }
                    rOut = parametricChannel(cr, film.contrast[0], film.pivot[0], film.black[0], film.white[0])
                    gOut = parametricChannel(cg, film.contrast[1], film.pivot[1], film.black[1], film.white[1])
                    bOut = parametricChannel(cb, film.contrast[2], film.pivot[2], film.black[2], film.white[2])
                }

                if (grainAmt > 0.0001f) {
                    n3 = n2; n2 = n1; n1 = n0
                    n0 = rnd.nextFloat() - 0.5f
                    val hCorr = n0 * 0.65f + n1 * 0.24f + n2 * 0.09f + n3 * 0.02f
                    val nv = prevRow[x]
                    prevRow[x] = n0
                    val g = (hCorr + nv * 0.70710678f) / 1.2247449f
                    val lum = (0.2126729f * rOut + 0.7151522f * gOut + 0.0721750f * bOut).coerceIn(0f, 1f)
                    val mid = (lum * (1f - lum) / 0.25f).coerceIn(0f, 1f)
                    val delta = g * grainAmt * mid * GRAIN_GAIN
                    rOut += delta; gOut += delta; bOut += delta
                }

                val ri = (rOut.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val gi = (gOut.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val bi = (bOut.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                out[i] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }

        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    fun saveDevelopedJpeg(context: Context, bitmap: Bitmap, film: Film, sourceName: String): Uri? {
        val base = sourceName.substringBeforeLast('.')
        val displayName = "${base}_${film.key}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/UltraRawFilmPro")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { os ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, os)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            uri
        } catch (_: Throwable) {
            try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
            null
        }
    }

    private fun loadLut(context: Context, film: Film): CubeLut? {
        val asset = film.lutAsset ?: return null
        lutCache.get(asset)?.let { return it }
        return try {
            val parsed = context.assets.open(asset).bufferedReader().use { CubeParser.parse(it.readText()) }
            lutCache.put(asset, parsed)
            parsed
        } catch (_: Throwable) {
            null
        }
    }

    private fun srgbToLin(c: Float): Float {
        return if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    }

    private fun photoCurve(x: Float): Float {
        val s = ln(max(x.toDouble(), 1e-6) / PHOTO_PIVOT) / ln(2.0)
        val y = PHOTO_C0 + 0.7155 * s + 0.0256 * s * s + 0.0104 * s * s * s
        return (1.0 / (1.0 + exp(-y))).toFloat()
    }

    private fun parametricChannel(lin: Float, contrast: Float, pivot: Float, black: Float, white: Float): Float {
        val s = (ln(max(lin.toDouble(), 1e-5) / 0.18) / ln(2.0)).toFloat()
        val span = max(0.05f, white - black)
        val k = 4f * contrast / span
        val sig = (1.0 / (1.0 + exp((-k * (s - pivot)).toDouble()))).toFloat()
        return (black + (white - black) * sig).coerceIn(0f, 1f)
    }

    private fun sampleLut(lut: CubeLut, r: Float, g: Float, b: Float): FloatArray {
        val n = lut.size
        val maxIdx = n - 1
        val rf = r.coerceIn(0f, 1f) * maxIdx
        val gf = g.coerceIn(0f, 1f) * maxIdx
        val bf = b.coerceIn(0f, 1f) * maxIdx

        val r0 = rf.toInt().coerceIn(0, maxIdx); val r1 = min(maxIdx, r0 + 1); val tr = rf - r0
        val g0 = gf.toInt().coerceIn(0, maxIdx); val g1 = min(maxIdx, g0 + 1); val tg = gf - g0
        val b0 = bf.toInt().coerceIn(0, maxIdx); val b1 = min(maxIdx, b0 + 1); val tb = bf - b0

        fun at(ri: Int, gi: Int, bi: Int, c: Int): Float {
            return lut.data[((bi * n + gi) * n + ri) * 3 + c]
        }

        val out = FloatArray(3)
        for (c in 0..2) {
            val c000 = at(r0, g0, b0, c); val c100 = at(r1, g0, b0, c)
            val c010 = at(r0, g1, b0, c); val c110 = at(r1, g1, b0, c)
            val c001 = at(r0, g0, b1, c); val c101 = at(r1, g0, b1, c)
            val c011 = at(r0, g1, b1, c); val c111 = at(r1, g1, b1, c)

            val c00 = c000 + (c100 - c000) * tr
            val c10 = c010 + (c110 - c010) * tr
            val c01 = c001 + (c101 - c001) * tr
            val c11 = c011 + (c111 - c011) * tr

            val c0 = c00 + (c10 - c00) * tg
            val c1 = c01 + (c11 - c01) * tg
            out[c] = c0 + (c1 - c0) * tb
        }
        return out
    }
}
