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

enum class ToneCurveMode(val label: String) {
    LOGISTIC("M-Film Logistic"),
    AGX("AgX Cinematic"),
    SIGMOID("Sigmoid High-DR")
}

enum class PaperProfile(val label: String, val contrastBoost: Float) {
    NONE("Sin perfil de papel", 1.0f),
    GLOSSY("Papel Brillante (Glossy)", 1.15f),
    MATTE("Papel Mate (Matte)", 0.95f),
    BARYTA("Papel Baritado (Baryta)", 1.25f)
}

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
        grainEnabled: Boolean = true,
        curveMode: ToneCurveMode = ToneCurveMode.LOGISTIC,
        paperProfile: PaperProfile = PaperProfile.NONE
    ): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val lut = loadLut(context, film)
        val evMul = 2.0.pow(film.ev.toDouble()).toFloat() * paperProfile.contrastBoost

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
                    val pr = applyCurve(rLin, curveMode)
                    val pg = applyCurve(gLin, curveMode)
                    val pb = applyCurve(bLin, curveMode)
                    val rgb = sampleLut(lut, pr.toDouble(), pg.toDouble(), pb.toDouble())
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

    private fun applyCurve(v: Float, mode: ToneCurveMode): Float {
        return when (mode) {
            ToneCurveMode.LOGISTIC -> photoCurve(v).toFloat()
            ToneCurveMode.AGX -> agxCurve(v)
            ToneCurveMode.SIGMOID -> sigmoidCurve(v)
        }
    }

    private fun agxCurve(x: Float): Float {
        val inVal = x.coerceIn(0f, 1f)
        return (inVal * (2.51f * inVal + 0.03f)) / (inVal * (2.43f * inVal + 0.59f) + 0.14f)
    }

    private fun sigmoidCurve(x: Float): Float {
        val inVal = x.coerceIn(0f, 1f)
        return 1.0f / (1.0f + exp(-6.0f * (inVal - 0.5f)))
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

    private fun photoCurve(v: Float): Double {
        val lin = max(0f, v).toDouble()
        val s = lin * 1.05
        if (s <= 0.0) return 0.0
        val y = 1.055 * s.pow(1.0 / 2.4) - 0.055
        val x = ln(y / (1.0 - y)) - PHOTO_C0
        return (1.0 / (1.0 + exp(-x))).coerceIn(0.0, 1.0)
    }

    private fun parametricChannel(v: Float, contrast: Float, pivot: Float, black: Float, white: Float): Float {
        val norm = ((v - black) / max(1e-5f, white - black)).coerceIn(0f, 1f)
        val shifted = norm - pivot
        val curved = if (shifted >= 0f) {
            pivot + shifted * (1f + contrast * 0.5f)
        } else {
            pivot + shifted * (1f + contrast * 0.3f)
        }
        return curved.coerceIn(0f, 1f)
    }

    private fun sampleLut(lut: CubeLut, r: Double, g: Double, b: Double): FloatArray {
        val size = lut.size
        val maxIdx = size - 1
        val rf = (r * maxIdx).coerceIn(0.0, maxIdx.toDouble()).toFloat()
        val gf = (g * maxIdx).coerceIn(0.0, maxIdx.toDouble()).toFloat()
        val bf = (b * maxIdx).coerceIn(0.0, maxIdx.toDouble()).toFloat()

        val x0 = rf.toInt(); val x1 = min(maxIdx, x0 + 1); val tx = rf - x0
        val y0 = gf.toInt(); val y1 = min(maxIdx, y0 + 1); val ty = gf - y0
        val z0 = bf.toInt(); val z1 = min(maxIdx, z0 + 1); val tz = bf - z0

        fun get(x: Int, y: Int, z: Int): FloatArray {
            val idx = ((z * size + y) * size + x) * 3
            return floatArrayOf(
                lut.data.getOrElse(idx) { 0f },
                lut.data.getOrElse(idx + 1) { 0f },
                lut.data.getOrElse(idx + 2) { 0f }
            )
        }

        val c000 = get(x0, y0, z0); val c100 = get(x1, y0, z0)
        val c010 = get(x0, y1, z0); val c110 = get(x1, y1, z0)
        val c001 = get(x0, y0, z1); val c101 = get(x1, y0, z1)
        val c011 = get(x0, y1, z1); val c111 = get(x1, y1, z1)

        val out = FloatArray(3)
        for (c in 0 until 3) {
            val i00 = c000[c] * (1f - tx) + c100[c] * tx
            val i10 = c010[c] * (1f - tx) + c110[c] * tx
            val i01 = c001[c] * (1f - tx) + c101[c] * tx
            val i11 = c011[c] * (1f - tx) + c111[c] * tx

            val j0 = i00 * (1f - ty) + i10 * ty
            val j1 = i01 * (1f - ty) + i11 * ty

            out[c] = j0 * (1f - tz) + j1 * tz
        }
        return out
    }
}
