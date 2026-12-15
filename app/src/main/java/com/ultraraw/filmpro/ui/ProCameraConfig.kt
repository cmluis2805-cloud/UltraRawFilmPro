package com.ultraraw.filmpro.ui

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

/**
 * Modelos de datos y estados para la configuración profesional de la cámara.
 *
 * Estética de referencia: Samsung Expert RAW / One UI.
 *   · Negro OLED puro en el lienzo (#000000)
 *   · Tarjetas translúcidas #1A1A1A
 *   · Acento ámbar #FFD600 para parámetros manuales y herramientas activas
 */

/** Paleta única de la app (Expert RAW + esteroides). */
object ExpertRawPalette {
    val OledBlack = Color(0xFF000000)
    val Card = Color(0xFF1A1A1A)
    val CardTranslucent = Color(0xE61A1A1A)
    val CardPressed = Color(0xFF242424)
    val Amber = Color(0xFFFFD600)
    val AmberSoft = Color(0x33FFD600)
    val AmberTrack = Color(0xFF3A3200)
    val Hairline = Color(0xFF2B2B2B)
    val HairlineSoft = Color(0xFF1F1F1F)
    val Chrome = Color(0xFF7C7C7C)
    val ChromeDim = Color(0xFF4E4E4E)
    val ValueWhite = Color(0xFFEDEDED)
    val Steel = Color(0xFFBFC4C9)
    val SteelDark = Color(0xFF5A5F63)
    val Danger = Color(0xFFFF5252)
}

/** Relación de aspecto del encuadre (el visor base siempre es 3:4). */
enum class AspectRatioMode(val label: String, val ratio: Float) {
    THREE_FOUR("3:4", 3f / 4f),
    FOUR_THREE("4:3", 4f / 3f),
    ONE_ONE("1:1", 1f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    CINEMA("2.39:1", 2.39f)
}

/** Preferencias de captura que viven en la hoja Campo/RAW. */
data class CapturePrefs(
    val timerSeconds: Int = 0,          // 0 = sin temporizador
    val rawPlusJpeg: Boolean = false,   // false = solo RAW
    val hapticsEnabled: Boolean = true,
    val halationEnabled: Boolean = true,
    val aebShots: Int = 1,              // 1 = Sencillo, 3 = AEB 3 tomas, 5 = AEB 5 tomas
    val flashMode: Int = 0,             // 0 = OFF, 1 = AUTO, 2 = FILL, 3 = TORCH
    val redNightVision: Boolean = false // Filtro rojo monocromático
)

sealed class CameraSceneMode {
    object CALLE : CameraSceneMode() {
        const val ACCENT_COLOR = "#E60012" // Leica Red
        const val FOCUS_TYPE = "ZoneFocus"
    }
    object PAISAJE : CameraSceneMode() {
        const val ACCENT_COLOR = "#FF6B00" // Hasselblad Orange
        val FEATURES = listOf("Level", "Histogram")
    }
    object RETRATO : CameraSceneMode() {
        const val FEATURE = "GoldenSpiral"
    }
    object ASTRO : CameraSceneMode() {
        const val MODE = "RedMonochromeNightVision"
    }
    object MAESTRO : CameraSceneMode() {
        const val TYPE = "PureManual"
    }
    object MEDIO_FORMATO_1_1 : CameraSceneMode() {
        const val VIEWFINDER = "Square"
    }
    object CINE_2_39_1 : CameraSceneMode() {
        val FEATURES = listOf("AnamorphicBars", "180DegreeRule")
    }
    object MACRO_ESTUDIO : CameraSceneMode() {
        const val MAGNIFICATION = "2x/4x"
    }
    object MONOCHROM : CameraSceneMode() {
        const val ZONES = "AnselAdams11Zones"
    }
}

data class HudToolsState(
    val showHistogram: Boolean = true,
    val showFocusPeaking: Boolean = true,
    val showZebras: Boolean = true,
    val showHorizonLevel: Boolean = true,
    val showGridGuides: Boolean = true,
    val showTelemetry: Boolean = true,
    val pureViewfinderMode: Boolean = false, // Botón maestro para apagar todo el HUD
    val showExposureMeter: Boolean = false   // Exposímetro EV en el visor
) {
    companion object {
        /** Visor limpio: la vista de cámara nace sin capas HUD. */
        val CLEAN = HudToolsState(
            showHistogram = false,
            showFocusPeaking = false,
            showZebras = false,
            showHorizonLevel = false,
            showGridGuides = false,
            showTelemetry = false,
            pureViewfinderMode = false,
            showExposureMeter = false
        )
    }
}

data class Recipe(
    val name: String,
    val sceneMode: CameraSceneMode,
    val hudConfig: HudToolsState,
    var isFavorite: Boolean = false
)

data class FavoritesAndPresetsState(
    val favoriteFilms: MutableList<String> = mutableListOf(),
    val favoriteModes: MutableList<CameraSceneMode> = mutableListOf(),
    val favoriteHudCombos: MutableList<HudToolsState> = mutableListOf(),
    val favoriteRecipes: MutableList<Recipe> = mutableListOf(),
    val savedRecipes: MutableList<Recipe> = mutableListOf()
) {
    init {
        savedRecipes.add(Recipe("Rápido Familiar", CameraSceneMode.CALLE, HudToolsState(showHistogram = true, showFocusPeaking = false, showZebras = false, showHorizonLevel = false, showGridGuides = false, showTelemetry = false)))
        savedRecipes.add(Recipe("Calle Nocturna", CameraSceneMode.ASTRO, HudToolsState(showHistogram = true, showFocusPeaking = true, showZebras = true, showHorizonLevel = false, showGridGuides = false, showTelemetry = true)))
        savedRecipes.add(Recipe("Paisaje Dorado", CameraSceneMode.PAISAJE, HudToolsState(showHistogram = true, showFocusPeaking = false, showZebras = true, showHorizonLevel = true, showGridGuides = true, showTelemetry = true)))
    }
}

/**
 * Estado de Compose para la configuración de la cámara.
 */
@Stable
class ProCameraConfigViewModel {
    var currentMode by mutableStateOf<CameraSceneMode>(CameraSceneMode.CALLE)
    var hudState by mutableStateOf(HudToolsState.CLEAN)
    var favoritesState by mutableStateOf(FavoritesAndPresetsState())
    var aspectRatio by mutableStateOf(AspectRatioMode.THREE_FOUR)
    var capturePrefs by mutableStateOf(CapturePrefs())
    var toolsTab by mutableStateOf(0)

    fun resetToNaturalShot() {
        currentMode = CameraSceneMode.CALLE
        hudState = HudToolsState.CLEAN
        aspectRatio = AspectRatioMode.THREE_FOUR
        capturePrefs = CapturePrefs()
    }
}
