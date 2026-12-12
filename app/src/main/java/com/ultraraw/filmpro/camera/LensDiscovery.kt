package com.ultraraw.filmpro.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Log
import android.util.Range
import android.util.Size
import kotlin.math.abs

/**
 * Descubre las lentes físicas del Galaxy S21 Ultra (SM-G998U1, Android 15).
 *
 * Estrategia real de Samsung:
 *  1. Se recorren las cámaras traseras de [CameraManager.getCameraIdList].
 *  2. Las que declaran [CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA]
 *     son cámaras lógicas: su [CameraCharacteristics.getPhysicalCameraIds] contiene las
 *     sub-lentes reales (ultra gran angular, principal, tele 3x y periscopio 10x).
 *  3. Cada sub-lente se clasifica por su focal absoluta:
 *     2.2 mm = 0.6x · 6.7 mm = 1x · 9.0 mm = 3x · 30.6 mm = 10x.
 *  4. Se guarda el par (logicalCameraId, physicalCameraId): la sesión se abre en la cámara
 *     lógica y se enruta a la sub-lente con OutputConfiguration.setPhysicalCameraId().
 */
class LensDiscovery(context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val tag = "LensDiscovery"

    data class DiscoveryResult(
        val lenses: List<LensInfo>,
        val logicalBackId: String
    )

    /** Candidato: una sub-lente física vista a través de su cámara lógica. */
    private data class Candidate(
        val logicalId: String,
        val physicalId: String,
        val characteristics: CameraCharacteristics
    )

    fun discover(): DiscoveryResult {
        val backIds = cameraManager.cameraIdList.filter { isBackCamera(it) }
        if (backIds.isEmpty()) {
            Log.w(tag, "No hay cámaras traseras")
            return DiscoveryResult(emptyList(), "0")
        }

        // Cámaras lógicas traseras con sub-lentes, ordenadas por riqueza de sensores.
        val logicalBacks = backIds.mapNotNull { id ->
            val chars = characteristicsOrNull(id) ?: return@mapNotNull null
            val physicals = chars.physicalCameraIds
            if (isLogicalMultiCamera(chars) && physicals.isNotEmpty()) id to physicals else null
        }.sortedByDescending { it.second.size }

        val logicalBackId = logicalBacks.firstOrNull()?.first ?: pickPlainBackId(backIds)

        Log.i(
            tag,
            "Traseras=$backIds lógicas=${logicalBacks.map { "${it.first}->${it.second}" }} primaria=$logicalBackId"
        )

        // physicalId -> candidato (se prefiere la lógica más completa).
        val candidates = LinkedHashMap<String, Candidate>()

        for ((logicalId, physicalIds) in logicalBacks) {
            for (physicalId in physicalIds.sorted()) {
                val physicalChars = characteristicsOrNull(physicalId)
                if (physicalChars == null) {
                    Log.w(tag, "Sin características para la sub-lente física $physicalId (lógica $logicalId)")
                    continue
                }
                candidates.putIfAbsent(physicalId, Candidate(logicalId, physicalId, physicalChars))
            }
            // La cámara lógica también puede aportar la principal si el HAL no expone
            // características de las sub-lentes.
            characteristicsOrNull(logicalId)?.let { logicalChars ->
                candidates.putIfAbsent(logicalId, Candidate(logicalId, logicalId, logicalChars))
            }
        }

        // Traseras independientes que no cuelgan de ninguna cámara lógica.
        for (id in backIds) {
            if (candidates.containsKey(id)) continue
            val chars = characteristicsOrNull(id) ?: continue
            if (isLogicalMultiCamera(chars) || chars.physicalCameraIds.isNotEmpty()) continue
            candidates[id] = Candidate(id, id, chars)
        }

        val discovered = candidates.values.mapNotNull { candidate -> toLensInfo(candidate) }

        // Una lente por tipo: la focal más cercana al ancla de Samsung.
        val best = LensType.entries.mapNotNull { type ->
            discovered.filter { it.type == type }
                .minByOrNull { abs(it.focalLengthMm - type.anchorFocalMm) }
        }.sortedBy { it.opticalZoomRatio }

        val finalList = best.ifEmpty {
            Log.w(tag, "Sin sub-lentes clasificables: se usa la cámara lógica como principal")
            listOfNotNull(fallbackWide(logicalBackId))
        }

        Log.i(
            tag,
            "Lentes descubiertas: " +
                finalList.joinToString(" ") {
                    "${it.type.zoomLabel}:logical=${it.logicalCameraId} physical=${it.physicalCameraId} " +
                        "@${it.focalLengthMm}mm raw=${it.supportsRaw} zoom=${it.opticalZoomRatio}"
                }
        )
        return DiscoveryResult(finalList, logicalBackId)
    }

    private fun toLensInfo(candidate: Candidate): LensInfo? {
        val chars = candidate.characteristics
        val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        if (focalLengths == null || focalLengths.isEmpty()) return null
        val focal = focalLengths.min()
        val type = classifyLens(focal)
        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val rawSize = pixelArray?.let { Size(it.width, it.height) }
            ?: activeArray?.let { Size(it.width(), it.height()) }
            ?: Size(4000, 3000)
        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

        return LensInfo(
            type = type,
            logicalCameraId = candidate.logicalId,
            physicalCameraId = candidate.physicalId,
            focalLengthMm = focal,
            sensorSize = rawSize,
            minFocusDistance = minFocus,
            hasFlash = hasFlash && type == LensType.WIDE,
            supportsRaw = supportsRaw(chars),
            characteristics = chars,
            isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
            exposureCompensationRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE),
            exposureRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
            zoomRatioRange = zoomRangeOf(candidate.logicalId),
            opticalZoomRatio = type.zoomRatio
        )
    }

    private fun fallbackWide(logicalBackId: String): LensInfo? {
        val chars = characteristicsOrNull(logicalBackId) ?: return null
        val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.minOrNull() ?: 6.7f
        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        return LensInfo(
            type = LensType.WIDE,
            logicalCameraId = logicalBackId,
            physicalCameraId = logicalBackId,
            focalLengthMm = focal,
            sensorSize = pixelArray?.let { Size(it.width, it.height) } ?: Size(4000, 3000),
            minFocusDistance = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f,
            hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
            supportsRaw = supportsRaw(chars),
            characteristics = chars,
            isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
            exposureCompensationRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE),
            exposureRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
            zoomRatioRange = zoomRangeOf(logicalBackId),
            opticalZoomRatio = LensType.WIDE.zoomRatio
        )
    }

    private fun pickPlainBackId(backIds: List<String>): String {
        // Preferimos la trasera que no es ultra gran angular (focal mayor).
        return backIds.maxByOrNull { id ->
            characteristicsOrNull(id)
                ?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                ?.minOrNull() ?: 0f
        } ?: backIds.first()
    }

    private fun isBackCamera(id: String): Boolean {
        val chars = characteristicsOrNull(id) ?: return false
        return chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
    }

    private fun isLogicalMultiCamera(chars: CameraCharacteristics): Boolean {
        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: return false
        return caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
    }

    private fun characteristicsOrNull(id: String): CameraCharacteristics? = try {
        cameraManager.getCameraCharacteristics(id)
    } catch (t: Throwable) {
        // Las sub-lentes que no están en cameraIdList no se pueden inspeccionar directamente.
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

    /**
     * Clasificación por focal absoluta del sensor (no por 35 mm equivalente):
     * en el S21 Ultra la focal de la sub-lente identifica la lente sin ambigüedad.
     */
    private fun classifyLens(focalMm: Float): LensType = when {
        focalMm <= 4.0f -> LensType.ULTRA_WIDE   // ~2.2 mm
        focalMm <= 7.8f -> LensType.WIDE         // ~6.7 mm
        focalMm <= 16.0f -> LensType.TELE_3X     // ~9.0 mm
        else -> LensType.TELE_10X                // ~30.6 mm
    }
}
