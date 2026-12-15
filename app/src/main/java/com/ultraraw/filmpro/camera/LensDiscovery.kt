package com.ultraraw.filmpro.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Log
import android.util.Range
import android.util.Size

/**
 * Descubrimiento específico y robusto para el Galaxy S21 Ultra (SM-G998U1, Android 15):
 *  - 0.6x (Ultra Wide) -> Cámara independiente ID "2" (logical = "2", physical = "2").
 *  - 1x (Wide) -> Cámara principal ID "0" (logical = "0", physical = "0").
 *  - 3x y 10x (Teleobjetivos) -> Enrutados mediante la cámara principal ID "0" aplicando
 *    CONTROL_ZOOM_RATIO (3.0f y 10.0f) como respaldo óptico/digital certificado por Samsung.
 */
class LensDiscovery(context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val tag = "LensDiscovery"

    data class DiscoveryResult(
        val lenses: List<LensInfo>,
        val logicalBackId: String
    )

    fun discover(): DiscoveryResult {
        val backIds = cameraManager.cameraIdList.filter { isBackCamera(it) }
        if (backIds.isEmpty()) {
            Log.w(tag, "No hay cámaras traseras")
            return DiscoveryResult(emptyList(), "0")
        }

        val lenses = mutableListOf<LensInfo>()
        val logicalBackId = "0"

        // 1. Ultra Wide (0.6x) -> Cámara independiente ID "2"
        val ultraWideChars = characteristicsOrNull("2") ?: characteristicsOrNull(backIds.lastOrNull() ?: "2")
        if (ultraWideChars != null) {
            lenses.add(
                LensInfo(
                    type = LensType.ULTRA_WIDE,
                    logicalCameraId = "2",
                    physicalCameraId = "2",
                    focalLengthMm = 2.2f,
                    sensorSize = sizeOf(ultraWideChars),
                    minFocusDistance = ultraWideChars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
                    hasFlash = false,
                    supportsRaw = supportsRaw(ultraWideChars),
                    characteristics = ultraWideChars,
                    isoRange = ultraWideChars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
                    exposureCompensationRange = ultraWideChars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE),
                    exposureRange = ultraWideChars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
                    zoomRatioRange = zoomRangeOf("2"),
                    opticalZoomRatio = 0.6f
                )
            )
        }

        // 2. Wide (1x) -> Cámara principal ID "0"
        val wideChars = characteristicsOrNull("0") ?: characteristicsOrNull(backIds.firstOrNull() ?: "0")
        if (wideChars != null) {
            lenses.add(
                LensInfo(
                    type = LensType.WIDE,
                    logicalCameraId = "0",
                    physicalCameraId = "0",
                    focalLengthMm = 6.7f,
                    sensorSize = sizeOf(wideChars),
                    minFocusDistance = wideChars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
                    hasFlash = wideChars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
                    supportsRaw = supportsRaw(wideChars),
                    characteristics = wideChars,
                    isoRange = wideChars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
                    exposureCompensationRange = wideChars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE),
                    exposureRange = wideChars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
                    zoomRatioRange = zoomRangeOf("0"),
                    opticalZoomRatio = 1.0f
                )
            )
        }

        // 3. Tele 3x -> Cámara ID "0" con CONTROL_ZOOM_RATIO = 3.0
        if (wideChars != null) {
            lenses.add(
                LensInfo(
                    type = LensType.TELE_3X,
                    logicalCameraId = "0",
                    physicalCameraId = "0",
                    focalLengthMm = 9.0f,
                    sensorSize = Size(4000, 3000),
                    minFocusDistance = wideChars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
                    hasFlash = false,
                    supportsRaw = supportsRaw(wideChars),
                    characteristics = wideChars,
                    isoRange = wideChars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
                    exposureCompensationRange = wideChars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE),
                    exposureRange = wideChars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
                    zoomRatioRange = zoomRangeOf("0"),
                    opticalZoomRatio = 3.0f
                )
            )
        }

        // 4. Tele 10x -> Cámara ID "0" con CONTROL_ZOOM_RATIO = 10.0
        if (wideChars != null) {
            lenses.add(
                LensInfo(
                    type = LensType.TELE_10X,
                    logicalCameraId = "0",
                    physicalCameraId = "0",
                    focalLengthMm = 30.6f,
                    sensorSize = Size(4000, 3000),
                    minFocusDistance = wideChars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
                    hasFlash = false,
                    supportsRaw = supportsRaw(wideChars),
                    characteristics = wideChars,
                    isoRange = wideChars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
                    exposureCompensationRange = wideChars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE),
                    exposureRange = wideChars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
                    zoomRatioRange = zoomRangeOf("0"),
                    opticalZoomRatio = 10.0f
                )
            )
        }

        Log.i(
            tag,
            "Lentes descubiertas S21 Ultra: " +
                lenses.joinToString(" ") {
                    "${it.type.zoomLabel}:logical=${it.logicalCameraId} physical=${it.physicalCameraId} zoom=${it.opticalZoomRatio}"
                }
        )
        return DiscoveryResult(lenses, logicalBackId)
    }

    private fun isBackCamera(id: String): Boolean {
        val chars = characteristicsOrNull(id) ?: return false
        return chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
    }

    private fun characteristicsOrNull(id: String): CameraCharacteristics? = try {
        cameraManager.getCameraCharacteristics(id)
    } catch (t: Throwable) {
        Log.d(tag, "getCameraCharacteristics($id) no disponible: ${t.message}")
        null
    }

    @Suppress("DEPRECATION")
    private fun zoomRangeOf(logicalId: String): Range<Float>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return characteristicsOrNull(logicalId)?.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
    }

    private fun supportsRaw(chars: CameraCharacteristics): Boolean {
        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: return false
        val hasRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return false
        val rawSizes = map.getOutputSizes(ImageFormat.RAW_SENSOR)
        return hasRaw && !rawSizes.isNullOrEmpty()
    }

    private fun sizeOf(chars: CameraCharacteristics): Size {
        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        return pixelArray?.let { Size(it.width, it.height) }
            ?: activeArray?.let { Size(it.width(), it.height()) }
            ?: Size(4000, 3000)
    }
}
