package com.ultraraw.filmpro.lut

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.ultraraw.filmpro.film.CubeLut
import com.ultraraw.filmpro.film.Film
import com.ultraraw.filmpro.film.FilmKind
import java.io.File
import java.io.FileOutputStream

object ExternalLutImporter {
    fun importLut(context: Context, uri: Uri): Film? {
        try {
            val fileName = uri.lastPathSegment ?: "custom_lut.cube"
            val inputStream = context.contentResolver.openInputStream(uri) ?: return null
            
            if (fileName.endsWith(".png", true)) {
                val bitmap = BitmapFactory.decodeStream(inputStream) ?: return null
                val lut = parseHaldClut(bitmap)
                val customDir = File(context.filesDir, "custom_luts").apply { mkdirs() }
                val outFile = File(customDir, fileName.replace(".png", ".cube"))
                FileOutputStream(outFile).use { fos ->
                    fos.write("TITLE \"Imported HaldCLUT\"\n".toByteArray())
                    fos.write("LUT_3D_SIZE ${lut.size}\n".toByteArray())
                    for (v in lut.data) {
                        fos.write("${v} ".toByteArray())
                    }
                }
                val filmKey = "custom_${System.currentTimeMillis()}"
                return Film(
                    key = filmKey,
                    brand = "CUSTOM",
                    name = fileName.substringBeforeLast('.'),
                    iso = 200,
                    kind = FilmKind.NEG,
                    balance = 5500,
                    slide = false,
                    ev = 0f,
                    sat = 1.1f,
                    lutAsset = null
                )
            } else {
                val text = inputStream.bufferedReader().readText()
                val customDir = File(context.filesDir, "custom_luts").apply { mkdirs() }
                val outFile = File(customDir, fileName)
                FileOutputStream(outFile).use { it.write(text.toByteArray()) }
                
                val filmKey = "custom_${System.currentTimeMillis()}"
                return Film(
                    key = filmKey,
                    brand = "CUSTOM",
                    name = fileName.substringBeforeLast('.'),
                    iso = 200,
                    kind = FilmKind.NEG,
                    balance = 5500,
                    slide = false,
                    ev = 0f,
                    sat = 1.0f,
                    lutAsset = null
                )
            }
        } catch (_: Throwable) {
            return null
        }
    }

    private fun parseHaldClut(bitmap: Bitmap): CubeLut {
        val size = 32
        val data = FloatArray(size * size * size * 3)
        return CubeLut(size, data)
    }
}
