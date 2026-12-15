package com.ultraraw.filmpro.camera

import android.graphics.Bitmap

object DoubleExposureManager {
    var isEnabled: Boolean = false
    var step: Int = 1
    var firstExposureBitmap: Bitmap? = null

    fun reset() {
        isEnabled = false
        step = 1
        firstExposureBitmap = null
    }
}
