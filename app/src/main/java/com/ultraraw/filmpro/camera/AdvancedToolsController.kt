package com.ultraraw.filmpro.camera

import android.content.Context
import android.hardware.camera2.CameraManager
import android.os.Build

object AdvancedToolsController {
    fun setTorchStrength(context: Context, level: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            try {
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val cameraId = cm.cameraIdList.firstOrNull() ?: return
                cm.turnOnTorchWithStrengthLevel(cameraId, level.coerceAtLeast(1))
            } catch (_: Throwable) {}
        }
    }
}
