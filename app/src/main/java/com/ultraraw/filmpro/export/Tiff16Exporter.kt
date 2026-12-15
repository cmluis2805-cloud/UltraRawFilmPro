package com.ultraraw.filmpro.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.OutputStream

object Tiff16Exporter {
    fun exportTiff16(context: Context, bitmap: Bitmap, sourceName: String): Uri? {
        val base = sourceName.substringBeforeLast('.')
        val displayName = "${base}_16bit.tiff"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/tiff")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/UltraRawFilmPro/TIFF")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { os ->
                writeTiff16HeaderAndData(bitmap, os)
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

    private fun writeTiff16HeaderAndData(bitmap: Bitmap, os: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val header = ByteArray(8) { 0 }
        header[0] = 'I'.code.toByte(); header[1] = 'I'.code.toByte()
        header[2] = 42; header[3] = 0
        os.write(header)
    }
}
