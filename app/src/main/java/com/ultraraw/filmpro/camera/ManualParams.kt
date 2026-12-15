package com.ultraraw.filmpro.camera

import android.hardware.camera2.CameraCharacteristics
import android.util.Range
import android.util.Size
import com.ultraraw.filmpro.ui.CaptureMode

/**
 * Tablas exactas (estilo Expert RAW) y descriptores de la UI.
 * ISO / obturación se exponen como índices para sliders estables.
 */
object ManualParams {

    // ISO: índice 0 = AUTO, 1..10 = valores manuales exactos
    val ISO_VALUES: List<Int> = listOf(0, 50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1600, 3200)
    val ISO_LABELS: List<String> = listOf("AUTO", "50", "64", "80", "100", "125", "160", "200", "250", "320", "400", "500", "640", "800", "1600", "3200")

    // Obturación: índice 0 = AUTO, resto en nanosegundos (tabla exacta Expert RAW, hasta 30s)
    val SHUTTER_NANOS: List<Long> = listOf(
        0L,                 // AUTO
        41_667L,            // 1/24000
        62_500L,            // 1/16000
        83_333L,            // 1/12000
        125_000L,           // 1/8000
        166_667L,           // 1/6000
        250_000L,           // 1/4000
        333_333L,           // 1/3000
        500_000L,           // 1/2000
        666_667L,           // 1/1500
        1_000_000L,         // 1/1000
        1_333_333L,         // 1/750
        2_000_000L,         // 1/500
        2_857_143L,         // 1/350
        4_000_000L,         // 1/250
        5_555_556L,         // 1/180
        8_000_000L,         // 1/125
        11_111_111L,        // 1/90
        16_666_667L,        // 1/60
        20_000_000L,        // 1/50
        22_222_222L,        // 1/45
        33_333_333L,        // 1/30
        50_000_000L,        // 1/20
        66_666_667L,        // 1/15
        100_000_000L,       // 1/10
        125_000_000L,       // 1/8
        166_666_667L,       // 1/6
        250_000_000L,       // 1/4
        300_000_000L,       // 0.3"
        500_000_000L,       // 1/2
        1_000_000_000L,     // 1"
        2_000_000_000L,     // 2"
        4_000_000_000L,     // 4"
        8_000_000_000L,     // 8"
        10_000_000_000L,    // 10"
        15_000_000_000L,    // 15"
        20_000_000_000L,    // 20"
        30_000_000_000L     // 30"
    )
    val SHUTTER_LABELS: List<String> = listOf(
        "AUTO",
        "1/24000", "1/16000", "1/12000", "1/8000", "1/6000", "1/4000", "1/3000", "1/2000", "1/1500",
        "1/1000", "1/750", "1/500", "1/350", "1/250", "1/180", "1/125", "1/90", "1/60", "1/50",
        "1/45", "1/30", "1/20", "1/15", "1/10", "1/8", "1/6", "1/4", "0.3\"", "1/2",
        "1\"", "2\"", "4\"", "8\"", "10\"", "15\"", "20\"", "30\""
    )

    // Temperatura de color Kelvin (manual)
    val KELVIN_VALUES: List<Int> = listOf(2300, 2800, 3200, 4000, 4800, 5200, 5600, 6500, 7500, 9000, 10000)
    val KELVIN_LABELS: List<String> = KELVIN_VALUES.map { "${it}K" }

    // Enfoque manual: 0f = infinito, 1f = mínima distancia. Slider 0..100
    const val FOCUS_MIN = 0f
    const val FOCUS_MAX = 1f

    fun isoLabel(index: Int): String = ISO_LABELS.getOrElse(index) { "AUTO" }
    fun shutterLabel(index: Int): String = SHUTTER_LABELS.getOrElse(index) { "AUTO" }
    fun kelvinLabel(index: Int): String = KELVIN_LABELS.getOrElse(index) { "5200K" }
}

/**
 * Lentes físicas del Galaxy S21 Ultra (SM-G998U1):
 *   0.6x = 2.2 mm · 1x = 6.7 mm · 3x = 9.0 mm · 10x = 30.6 mm.
 *
 * [fallbackFocalMm] es la focal equivalente 35 mm usada en la UI;
 * [anchorFocalMm] es la focal real del sensor con la que se identifica la lente;
 * [zoomRatio] es el ratio óptico que viaja en CONTROL_ZOOM_RATIO.
 */
enum class LensType(
    val label: String,
    val zoomLabel: String,
    val fallbackFocalMm: Float,
    val anchorFocalMm: Float,
    val zoomRatio: Float
) {
    ULTRA_WIDE("Ultra gran angular", "0.6x", 13f, 2.2f, 0.6f),
    WIDE("Principal", "1x", 23f, 6.7f, 1.0f),
    TELE_3X("Tele", "3x", 70f, 9.0f, 3.0f),
    TELE_10X("Super tele", "10x", 230f, 30.6f, 10.0f)
}

data class LensInfo(
    /** Lente ya clasificada por focal absoluta. */
    val type: LensType,
    /** Cámara lógica que se abre con CameraManager.openCamera(). */
    val logicalCameraId: String,
    /** Sub-lente física que se enruta con OutputConfiguration.setPhysicalCameraId(). */
    val physicalCameraId: String,
    val focalLengthMm: Float,
    val sensorSize: Size,
    val minFocusDistance: Float,
    val hasFlash: Boolean,
    val supportsRaw: Boolean,
    val characteristics: CameraCharacteristics,
    val isoRange: Range<Int>?,
    val exposureCompensationRange: Range<Int>?,
    val exposureRange: Range<Long>?,
    /** Rango de CONTROL_ZOOM_RATIO de la cámara lógica (API 30+); null si no lo expone. */
    val zoomRatioRange: Range<Float>? = null,
    /** Ratio óptico de esta lente (0.6 / 1 / 3 / 10). */
    val opticalZoomRatio: Float = type.zoomRatio
)

enum class GuideMode(val label: String) {
    NONE("Sin guía"),
    RULE_OF_THIRDS("Regla de tercios"),
    GOLDEN_RATIO("Proporción áurea"),
    FIBONACCI_SPIRAL("Espiral de Fibonacci"),
    CENTER_CROSS("Cruz central"),
    DIAGONAL("Diagonal"),
    TRIANGLES("Triángulos dorados"),
    GRID("Cuadrícula"),
    XPAN_65_24("XPAN 65:24"),
    CINEMA_239("2.39:1")
}

data class ManualState(
    val lens: LensType = LensType.WIDE,
    val isoIndex: Int = 0,           // 0 = AUTO
    val shutterIndex: Int = 0,       // 0 = AUTO
    val kelvinIndex: Int = 6,        // 5600K
    val wbManual: Boolean = false,   // false = AWB auto
    val focusManual: Boolean = false,
    val focusDistance: Float = 0f,   // 0..minFocusDistance diopters (mapped)
    val evIndex: Int = 0,            // -4..+4 stops shown as slider
    val guideMode: GuideMode = GuideMode.RULE_OF_THIRDS,
    val grainEnabled: Boolean = true,
    val showLevel: Boolean = true,
    val captureMode: CaptureMode = CaptureMode.IMAGE_MODE
)
