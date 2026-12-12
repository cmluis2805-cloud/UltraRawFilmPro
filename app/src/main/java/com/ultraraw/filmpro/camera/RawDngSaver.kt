package com.ultraraw.filmpro.camera

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.media.Image
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RawDngSaver(private val context: Context) {

    fun save(
        image: Image,
        result: TotalCaptureResult,
        characteristics: CameraCharacteristics,
        jpegOrientation: Int
    ): Uri {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val displayName = "URAW_${timestamp}.dng"
        try {
            val (out, uri) = openOutput(displayName)
            out.use { os ->
                val dng = DngCreator(characteristics, result)
                try {
                    dng.setOrientation(degreesToDngOrientation(jpegOrientation))
                    dng.setDescription("UltraRaw Film Pro | RAW_SENSOR | pure DNG")
                    dng.writeImage(os, image)
                } finally {
                    dng.close()
                }
            }
            return uri
        } finally {
            // La Image se libera siempre, incluso si falla MediaStore o el write.
            try { image.close() } catch (_: Throwable) {}
        }
    }

    private fun degreesToDngOrientation(deg: Int): Int = when (((deg % 360) + 360) % 360) {
        90 -> android.media.ExifInterface.ORIENTATION_ROTATE_90
        180 -> android.media.ExifInterface.ORIENTATION_ROTATE_180
        270 -> android.media.ExifInterface.ORIENTATION_ROTATE_270
        else -> android.media.ExifInterface.ORIENTATION_NORMAL
    }

    private fun openOutput(displayName: String): Pair<OutputStream, Uri> {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/x-adobe-dng")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/UltraRawFilmPro")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("No se pudo crear entrada MediaStore")
        val os = resolver.openOutputStream(uri) ?: throw IllegalStateException("No se pudo abrir OutputStream")
        val wrapped = object : OutputStream() {
            override fun write(b: Int) = os.write(b)
            override fun write(b: ByteArray) = os.write(b)
            override fun write(b: ByteArray, off: Int, len: Int) = os.write(b, off, len)
            override fun flush() = os.flush()
            override fun close() {
                try { os.close() } finally {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                        try { resolver.update(uri, done, null, null) } catch (_: Throwable) {}
                    }
                }
            }
        }
        return wrapped to uri
    }
}
