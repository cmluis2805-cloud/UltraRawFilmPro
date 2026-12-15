package com.ultraraw.filmpro.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ultraraw.filmpro.ai.AiSceneDirector
import com.ultraraw.filmpro.camera.*
import com.ultraraw.filmpro.film.DarkroomDeveloper
import com.ultraraw.filmpro.film.DngEntry
import com.ultraraw.filmpro.film.Film
import com.ultraraw.filmpro.film.FilmCatalog
import com.ultraraw.filmpro.film.FilmKind
import com.ultraraw.filmpro.film.RollState
import com.ultraraw.filmpro.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.absoluteValue
import kotlin.math.min
import kotlin.math.roundToInt

private val CameraYellow = ExpertRawPalette.Amber
private val ChromeDim = ExpertRawPalette.Chrome
private val ChipBg = ExpertRawPalette.Card
private val ChipBorder = ExpertRawPalette.Hairline
private val ValueWhite = ExpertRawPalette.ValueWhite

private enum class ParamKey { ISO, SPEED, EV, FOCUS, WB }

private val SceneModes: List<Pair<CameraSceneMode, String>> = listOf(
    CameraSceneMode.CALLE to "Calle",
    CameraSceneMode.PAISAJE to "Paisaje",
    CameraSceneMode.RETRATO to "Retrato",
    CameraSceneMode.ASTRO to "Astro",
    CameraSceneMode.MAESTRO to "Maestro",
    CameraSceneMode.MEDIO_FORMATO_1_1 to "1:1",
    CameraSceneMode.CINE_2_39_1 to "Cine 2.39",
    CameraSceneMode.MACRO_ESTUDIO to "Macro",
    CameraSceneMode.MONOCHROM to "Monocrom"
)

private val NaturalFilm = Film(
    key = "natural",
    brand = "Ultra Raw",
    name = "Natural",
    iso = 100,
    kind = FilmKind.NEG,
    balance = 5500,
    slide = false,
    ev = 0f,
    sat = 1f,
    contrast = floatArrayOf(0f, 0f, 0f),
    pivot = floatArrayOf(0f, 0f, 0f),
    black = floatArrayOf(0f, 0f, 0f),
    white = floatArrayOf(1f, 1f, 1f),
    hues = emptyList(),
    halation = 0f,
    halThr = 1f,
    halTint = floatArrayOf(1f, 1f, 1f),
    grain = 0f,
    grainSize = 1f,
    mono = null,
    soft = 0f
)

@Composable
fun CameraScreen(
    state: ManualState,
    lenses: List<LensInfo>,
    status: String,
    capturing: Boolean,
    selectedFilm: Film,
    roll: RollState,
    showDarkroom: Boolean,
    darkroomImages: List<DngEntry>,
    onStateChange: (ManualState) -> Unit,
    onCapture: () -> Unit,
    onSelectLens: (LensType) -> Unit,
    onFilmSelected: (Film) -> Unit,
    onToggleGrain: () -> Unit,
    onRollChange: (RollState) -> Unit,
    onOpenDarkroom: () -> Unit,
    onCloseDarkroom: () -> Unit,
    lastPhoto: DngEntry? = null,
    onTapToFocus: ((x: Float, y: Float) -> Unit)? = null,
    preview: @Composable (Modifier) -> Unit
) {
    if (showDarkroom) {
        DarkroomScreen(
            images = darkroomImages,
            initialFilm = selectedFilm,
            onClose = onCloseDarkroom
        )
        return
    }

    val context = LocalContext.current
    val config = remember { ProCameraConfigViewModel() }
    var showOptions by remember { mutableStateOf(false) }
    var captureMode by remember { mutableStateOf(CaptureMode.IMAGE) }
    var showMFilmRollSheet by remember { mutableStateOf(false) }

    var expandedParam by remember { mutableStateOf<ParamKey?>(null) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTrigger by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }

    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    fun tick() {
        if (config.capturePrefs.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun captureWithTimer() {
        val seconds = config.capturePrefs.timerSeconds
        if (seconds <= 0) {
            onCapture()
            return
        }
        if (countdown > 0) return
        scope.launch {
            for (s in seconds downTo 1) {
                countdown = s
                delay(1000L)
            }
            countdown = 0
            onCapture()
        }
    }

    fun applyNaturalShot() {
        captureMode = CaptureMode.IMAGE
        showMFilmRollSheet = false
        config.resetToNaturalShot()
        if (state.grainEnabled) onToggleGrain()
        onStateChange(
            state.copy(
                isoIndex = 0,
                shutterIndex = 0,
                kelvinIndex = 6,
                wbManual = false,
                focusManual = false,
                focusDistance = 0f,
                evIndex = 0,
                guideMode = GuideMode.NONE,
                grainEnabled = false,
                showLevel = false
            )
        )
        onFilmSelected(NaturalFilm)
        expandedParam = null
        tick()
    }

    fun onModeChanged(newMode: CaptureMode) {
        tick()
        captureMode = newMode
        if (newMode == CaptureMode.MFILM) {
            showMFilmRollSheet = true
        } else {
            showMFilmRollSheet = false
            applyNaturalShot()
        }
    }

    val naturalActive = selectedFilm.key == NaturalFilm.key &&
        captureMode == CaptureMode.IMAGE &&
        state.isoIndex == 0 &&
        state.shutterIndex == 0 &&
        state.evIndex == 0 &&
        !state.wbManual &&
        !state.focusManual &&
        !state.grainEnabled &&
        !config.capturePrefs.halationEnabled

    LaunchedEffect(focusTrigger) {
        if (focusTrigger > 0) {
            delay(1200L)
            focusPoint = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ExpertRawPalette.OledBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // ---------- 1. Barra superior EVF Mirrorless (PhotonCamera Style) ----------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ExpertRawPalette.OledBlack)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // RAW / COMP Toggle
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ExpertRawPalette.Card)
                    .border(1.dp, ExpertRawPalette.Hairline, RoundedCornerShape(8.dp))
                    .clickable {
                        tick()
                        val nextComp = !config.capturePrefs.rawPlusJpeg
                        config.capturePrefs = config.capturePrefs.copy(rawPlusJpeg = nextComp)
                        Toast.makeText(context, if (nextComp) "COMP RAW Activo" else "PURE RAW Activo", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (config.capturePrefs.rawPlusJpeg) "COMP RAW" else "PURE RAW",
                    color = CameraYellow,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 2X Double Exposure Toggle
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (DoubleExposureManager.isEnabled) CameraYellow else ExpertRawPalette.Card)
                    .clickable {
                        tick()
                        DoubleExposureManager.isEnabled = !DoubleExposureManager.isEnabled
                        Toast.makeText(context, if (DoubleExposureManager.isEnabled) "Doble Exposición 2X Activada" else "2X Desactivada", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "2X EXP",
                    color = if (DoubleExposureManager.isEnabled) Color.Black else Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.weight(1f))

            // NATURAL Button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (naturalActive) CameraYellow else Color.Transparent)
                    .border(
                        1.dp,
                        if (naturalActive) CameraYellow else CameraYellow.copy(alpha = 0.45f),
                        RoundedCornerShape(50)
                    )
                    .clickable { applyNaturalShot() }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    "NATURAL",
                    color = if (naturalActive) Color.Black else CameraYellow,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.6.sp
                )
            }

            // Visor Puro Toggle
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (config.hudState.pureViewfinderMode) CameraYellow else ExpertRawPalette.Card)
                    .clickable {
                        tick()
                        config.hudState = config.hudState.copy(pureViewfinderMode = !config.hudState.pureViewfinderMode)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("👁", fontSize = 14.sp)
            }

            // Menú ☰ (Abrir panel de herramientas de 5 pestañas)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(ExpertRawPalette.Card)
                    .border(1.dp, if (showOptions) CameraYellow else ExpertRawPalette.Hairline, CircleShape)
                    .clickable {
                        tick()
                        showOptions = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("☰", color = if (showOptions) CameraYellow else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }

        // ---------- 2. Visor 3:4 con IA y Tap-to-Focus ----------
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(ExpertRawPalette.OledBlack)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF050505))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val w = size.width.coerceAtLeast(1)
                            val h = size.height.coerceAtLeast(1)
                            focusPoint = offset
                            focusTrigger++
                            tick()
                            onTapToFocus?.invoke(offset.x / w, offset.y / h)
                        }
                    }
            ) {
                preview(Modifier.fillMaxSize())

                if (!config.hudState.pureViewfinderMode) {
                    val hud = config.hudState
                    if (hud.showGridGuides && state.guideMode != GuideMode.NONE) {
                        GuideOverlay(mode = state.guideMode, modifier = Modifier.fillMaxSize())
                    }
                    if (hud.showZebras) ZebrasOverlay(Modifier.fillMaxSize())
                    if (hud.showFocusPeaking) FocusPeakingOverlay(Modifier.fillMaxSize())
                    if (hud.showHorizonLevel) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            HorizonLevel()
                        }
                    }
                    if (hud.showHistogram) {
                        HistogramOverlay(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .width(112.dp)
                                .height(60.dp)
                        )
                    }

                    // Píldora de Sugerencia del Director de Fotografía IA
                    val aiSuggestion = remember(selectedFilm) {
                        AiSceneDirector.classifyAndRecommend(20f, state.lens)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.8f))
                            .border(1.dp, CameraYellow.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            .clickable {
                                tick()
                                onFilmSelected(aiSuggestion.recommendedFilm)
                                onSelectLens(aiSuggestion.recommendedLens)
                                captureMode = CaptureMode.MFILM
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "✨ ${aiSuggestion.sceneName}",
                                color = CameraYellow,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(CameraYellow)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "APLICAR",
                                    color = Color.Black,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    if (hud.showTelemetry) {
                        Text(
                            if (captureMode == CaptureMode.MFILM) "M-FILM · ${selectedFilm.displayName}" else "DNG · Digital",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 9.sp,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                        )
                    }
                    if (hud.showExposureMeter && !capturing) {
                        HasselbladExposureMeter(
                            exposureValue = state.evIndex.toFloat(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                                .width(196.dp)
                        )
                    }
                }

                if (!config.hudState.pureViewfinderMode) {
                    AspectCropOverlay(
                        mode = config.aspectRatio,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                focusPoint?.let { point ->
                    TapFocusReticle(
                        point = point,
                        trigger = focusTrigger,
                        currentEv = state.evIndex,
                        onEvChange = { ev ->
                            onStateChange(state.copy(evIndex = ev))
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (countdown > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "$countdown",
                            color = CameraYellow,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                if (capturing) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xCC000000))
                            .border(1.dp, CameraYellow.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "GUARDANDO DNG",
                            color = CameraYellow,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                }

                if (config.hudState.pureViewfinderMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .border(1.dp, CameraYellow.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .clickable {
                                config.hudState = config.hudState.copy(pureViewfinderMode = false)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "SALIR DE VISOR PURO ✕",
                            color = CameraYellow,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // ---------- 3. Zona inferior de controles (PhotonCamera Lens Ring & Dials) ----------
        Column(modifier = Modifier.fillMaxWidth().background(ExpertRawPalette.OledBlack)) {
            // Carrusel de Modos (IMAGEN, RETRATO, M-FILM, PANORÁMICA)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CaptureModeSelector(
                    currentMode = captureMode,
                    onModeChanged = { mode -> onModeChanged(mode) }
                )
            }

            if (captureMode == CaptureMode.MFILM && !showMFilmRollSheet) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ExpertRawPalette.Card)
                            .border(1.dp, CameraYellow.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable {
                                tick()
                                showMFilmRollSheet = true
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🎞️ ${selectedFilm.displayName} · 🔴 ${roll.used + 1} / ${roll.capacity}",
                            color = CameraYellow,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Anillo selector de lentes PhotonCamera (13mm 0.6x / 24mm 1x / 70mm 3x / 240mm 10x)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    LensType.ULTRA_WIDE to "13mm 0.6x",
                    LensType.WIDE to "24mm 1x",
                    LensType.TELE_3X to "70mm 3x",
                    LensType.TELE_10X to "240mm 10x"
                ).forEach { (type, label) ->
                    val available = lenses.isEmpty() || lenses.any { it.type == type }
                    val selected = state.lens == type
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color.White else ExpertRawPalette.Card)
                            .border(1.dp, if (selected) Color.White else ExpertRawPalette.Hairline, RoundedCornerShape(12.dp))
                            .clickable {
                                tick()
                                onSelectLens(type)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.Black else ValueWhite,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Diales manuales graduados (ISO, SPEED, EV, FOCUS, WB)
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    ParamChip(
                        label = "ISO",
                        value = ManualParams.isoLabel(state.isoIndex),
                        manual = state.isoIndex != 0,
                        expanded = expandedParam == ParamKey.ISO,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tick()
                            expandedParam = if (expandedParam == ParamKey.ISO) null else ParamKey.ISO
                        }
                    )
                    ParamChip(
                        label = "SPEED",
                        value = ManualParams.shutterLabel(state.shutterIndex),
                        manual = state.shutterIndex != 0,
                        expanded = expandedParam == ParamKey.SPEED,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tick()
                            expandedParam = if (expandedParam == ParamKey.SPEED) null else ParamKey.SPEED
                        }
                    )
                    ParamChip(
                        label = "EV",
                        value = evLabel(state.evIndex),
                        manual = state.evIndex != 0,
                        expanded = expandedParam == ParamKey.EV,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tick()
                            expandedParam = if (expandedParam == ParamKey.EV) null else ParamKey.EV
                        }
                    )
                    ParamChip(
                        label = "FOCUS",
                        value = focusLabel(state),
                        manual = state.focusManual,
                        expanded = expandedParam == ParamKey.FOCUS,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tick()
                            expandedParam = if (expandedParam == ParamKey.FOCUS) null else ParamKey.FOCUS
                        }
                    )
                    ParamChip(
                        label = "WB",
                        value = if (state.wbManual) ManualParams.kelvinLabel(state.kelvinIndex) else "AWB",
                        manual = state.wbManual,
                        expanded = expandedParam == ParamKey.WB,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tick()
                            expandedParam = if (expandedParam == ParamKey.WB) null else ParamKey.WB
                        }
                    )
                }

                expandedParam?.let { key ->
                    Spacer(Modifier.height(4.dp))
                    ParamDialPanel(
                        key = key,
                        state = state,
                        onStateChange = onStateChange,
                        onTick = { tick() }
                    )
                }
            }

            // Fila final: Darkroom thumb · Obturador · Selector rápido de rollo
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    PhotoThumb(lastPhoto = lastPhoto, onClick = onOpenDarkroom)
                }
                MetallicShutterButton(
                    capturing = capturing,
                    blocked = roll.exhausted,
                    onClick = {
                        tick()
                        captureWithTimer()
                    }
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    RollQuickSelector(
                        roll = roll,
                        film = selectedFilm,
                        onRollChange = onRollChange
                    )
                }
            }
        }
    }

    if (showOptions) {
        OptionsSheet(
            config = config,
            state = state,
            status = status,
            selectedFilm = selectedFilm,
            roll = roll,
            onStateChange = onStateChange,
            onFilmSelected = onFilmSelected,
            onToggleGrain = onToggleGrain,
            onRollChange = onRollChange,
            onDismiss = { showOptions = false }
        )
    }

    if (showMFilmRollSheet) {
        MFilmRollBottomSheet(
            selectedFilm = selectedFilm,
            roll = roll,
            state = state,
            config = config,
            onFilmSelected = onFilmSelected,
            onToggleGrain = onToggleGrain,
            onRollChange = onRollChange,
            onDismiss = { showMFilmRollSheet = false }
        )
    }
}

/* ------------------------------------------------------------------ */
/* Carrusel Coverflow 3D Compacto M-Film (Estilo Referencia M-Film)     */
/* ------------------------------------------------------------------ */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MFilmRollBottomSheet(
    selectedFilm: Film,
    roll: RollState,
    state: ManualState,
    config: ProCameraConfigViewModel,
    onFilmSelected: (Film) -> Unit,
    onToggleGrain: () -> Unit,
    onRollChange: (RollState) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeCategory by remember { mutableStateOf(FilmKind.NEG) }
    val haptic = LocalHapticFeedback.current

    val films = FilmCatalog.all.filter { it.kind == activeCategory }
    val initialIndex = films.indexOfFirst { it.key == selectedFilm.key }.coerceAtLeast(0)

    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { films.size }
    )

    LaunchedEffect(pagerState.currentPage) {
        if (films.isNotEmpty()) {
            val currentFilm = films[pagerState.currentPage.coerceIn(0, films.lastIndex)]
            if (currentFilm.key != selectedFilm.key) {
                onFilmSelected(currentFilm)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ExpertRawPalette.OledBlack,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp, bottom = 4.dp)
                    .size(width = 34.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(ExpertRawPalette.Hairline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    FilmKind.NEG to "COLOUR",
                    FilmKind.SLIDE to "SLIDE",
                    FilmKind.BW to "B&W",
                    FilmKind.CINE to "CINE"
                ).forEach { (kind, label) ->
                    val active = kind == activeCategory
                    Text(
                        text = label,
                        color = if (active) CameraYellow else ExpertRawPalette.Chrome,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        modifier = Modifier
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                activeCategory = kind
                            }
                            .padding(vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 110.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) { page ->
                val film = films.getOrNull(page) ?: return@HorizontalPager
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                val scale = (1f - (pageOffset * 0.25f)).coerceIn(0.75f, 1.1f)
                val alpha = (1f - (pageOffset * 0.4f)).coerceIn(0.4f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(85.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                    contentAlignment = Alignment.Center
                ) {
                    CoverflowCanisterView(
                        film = film,
                        selected = page == pagerState.currentPage,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onFilmSelected(film)
                            config.capturePrefs = config.capturePrefs.copy(halationEnabled = film.halation > 0f)
                            onDismiss()
                        }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            val currentFilm = films.getOrNull(pagerState.currentPage) ?: selectedFilm
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${currentFilm.brand} ${currentFilm.name}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ISO ${currentFilm.iso} · ${currentFilm.process}",
                        color = CameraYellow,
                        fontSize = 9.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CameraYellow)
                        .clickable { onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text("CARGAR", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun CoverflowCanisterView(
    film: Film,
    selected: Boolean,
    onClick: () -> Unit
) {
    val canisterColor = filmCanisterColor(film)

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF141311))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) CameraYellow else Color(0xFF2A2825),
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF6B7075), Color(0xFFE2E6EA), Color(0xFF6B7075))
                    )
                )
        )
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF8A8F93), Color(0xFFD4D8DD), Color(0xFF8A8F93))
                    )
                )
        )
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(2.dp))
                .background(canisterColor)
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.width(2.dp), verticalArrangement = Arrangement.SpaceAround) {
                repeat(3) { Box(Modifier.size(width = 2.dp, height = 6.dp).background(Color(0xFF0A0908), RoundedCornerShape(1.dp))) }
            }
            Spacer(Modifier.weight(1f))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${film.iso}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Column(modifier = Modifier.width(2.dp), verticalArrangement = Arrangement.SpaceAround) {
                repeat(3) { Box(Modifier.size(width = 2.dp, height = 6.dp).background(Color(0xFF0A0908), RoundedCornerShape(1.dp))) }
            }
        }
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF5A5F63), Color(0xFFA0A5A9), Color(0xFF5A5F63))
                    )
                )
        )
    }
}

@Composable
private fun SheetFilmCard(
    film: Film,
    selected: Boolean,
    favorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(85.dp)
            .height(110.dp)
            .padding(end = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        CoverflowCanisterView(
            film = film,
            selected = selected,
            onClick = onSelect
        )
    }
}

@Composable
private fun TapFocusReticle(
    point: Offset,
    trigger: Int,
    currentEv: Int,
    onEvChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var isLocked by remember(trigger) { mutableStateOf(false) }
    var evOffset by remember(trigger) { mutableFloatStateOf(currentEv.toFloat()) }
    val alpha = remember { Animatable(1f) }

    LaunchedEffect(trigger) {
        alpha.snapTo(1f)
    }

    Box(
        modifier = modifier
            .pointerInput(trigger) {
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        evOffset = (evOffset - dragAmount * 0.02f).coerceIn(-4f, 4f)
                        onEvChange(evOffset.roundToInt())
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val side = 64.dp.toPx()
            val half = side / 2f
            val cx = point.x.coerceIn(half, size.width - half)
            val cy = point.y.coerceIn(half, size.height - half)
            val paint = if (isLocked) Color(0xFFFF5252) else CameraYellow.copy(alpha = alpha.value)
            val stroke = 1.6.dp.toPx()
            val arm = side * 0.24f

            drawRect(
                color = paint.copy(alpha = paint.alpha * 0.4f),
                topLeft = Offset(cx - half, cy - half),
                size = Size(side, side),
                style = Stroke(1.dp.toPx())
            )
            drawLine(paint, Offset(cx - half, cy - half), Offset(cx - half + arm, cy - half), stroke)
            drawLine(paint, Offset(cx - half, cy - half), Offset(cx - half, cy - half + arm), stroke)
            drawLine(paint, Offset(cx + half, cy - half), Offset(cx + half - arm, cy - half), stroke)
            drawLine(paint, Offset(cx + half, cy - half), Offset(cx + half, cy - half + arm), stroke)
            drawLine(paint, Offset(cx - half, cy + half), Offset(cx - half + arm, cy + half), stroke)
            drawLine(paint, Offset(cx - half, cy + half), Offset(cx - half, cy + half - arm), stroke)
            drawLine(paint, Offset(cx + half, cy + half), Offset(cx + half - arm, cy + half), stroke)
            drawLine(paint, Offset(cx + half, cy + half), Offset(cx + half, cy + half - arm), stroke)
            drawCircle(paint, radius = 2.dp.toPx(), center = Offset(cx, cy))
        }

        val sidePx = 64.dp.value
        val halfPx = sidePx / 2f
        val px = point.x.coerceIn(halfPx, 1000f - halfPx)
        val py = point.y.coerceIn(halfPx, 1000f - halfPx)

        Column(
            modifier = Modifier
                .offset(x = (px + halfPx + 8f).dp, y = (py - halfPx).dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.75f))
                .border(1.dp, if (isLocked) Color(0xFFFF5252) else CameraYellow, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isLocked) "AE/AF LOCKED" else "EV ${String.format("%.1f", evOffset)}",
                color = if (isLocked) Color(0xFFFF5252) else CameraYellow,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (isLocked) "🔓 Desbloquear" else "🔒 Bloquear AE/AF",
                color = Color.White,
                fontSize = 8.sp,
                modifier = Modifier
                    .clickable { isLocked = !isLocked }
                    .padding(2.dp)
            )
        }
    }
}

@Composable
private fun LensPill(label: String, available: Boolean, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(horizontal = 7.dp)
            .size(42.dp)
            .clip(CircleShape)
            .background(if (selected) Color.White else Color.Transparent)
            .border(1.dp, when {
                selected -> Color.White
                available -> ExpertRawPalette.Hairline
                else -> ExpertRawPalette.HairlineSoft
            }, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                selected -> Color.Black
                available -> ValueWhite
                else -> ExpertRawPalette.ChromeDim
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ParamChip(
    label: String,
    value: String,
    manual: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (expanded) ChipBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            color = if (expanded) CameraYellow else ChromeDim,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            color = if (manual || expanded) CameraYellow else ValueWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .height(2.dp)
                .width(if (expanded) 20.dp else 5.dp)
                .clip(CircleShape)
                .background(if (expanded) CameraYellow else Color.Transparent)
        )
    }
}

@Composable
private fun ParamDialPanel(
    key: ParamKey,
    state: ManualState,
    onStateChange: (ManualState) -> Unit,
    onTick: () -> Unit
) {
    val autoActive = when (key) {
        ParamKey.ISO -> state.isoIndex == 0
        ParamKey.SPEED -> state.shutterIndex == 0
        ParamKey.EV -> state.evIndex == 0
        ParamKey.FOCUS -> !state.focusManual
        ParamKey.WB -> !state.wbManual
    }
    val valueLabel = when (key) {
        ParamKey.ISO -> ManualParams.isoLabel(state.isoIndex)
        ParamKey.SPEED -> ManualParams.shutterLabel(state.shutterIndex)
        ParamKey.EV -> evLabel(state.evIndex)
        ParamKey.FOCUS -> focusLabel(state)
        ParamKey.WB -> if (state.wbManual) ManualParams.kelvinLabel(state.kelvinIndex) else "AWB"
    }
    val limits = when (key) {
        ParamKey.ISO -> "50" to "3200"
        ParamKey.SPEED -> "1/24000" to "30\""
        ParamKey.EV -> "-4" to "+4"
        ParamKey.FOCUS -> "∞" to "MACRO"
        ParamKey.WB -> "2300K" to "10000K"
    }
    val onAuto: () -> Unit = {
        onTick()
        onStateChange(
            when (key) {
                ParamKey.ISO -> state.copy(isoIndex = 0)
                ParamKey.SPEED -> state.copy(shutterIndex = 0)
                ParamKey.EV -> state.copy(evIndex = 0)
                ParamKey.FOCUS -> state.copy(focusManual = false)
                ParamKey.WB -> state.copy(wbManual = false)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ExpertRawPalette.CardTranslucent)
            .border(1.dp, ChipBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                key.name,
                color = ChromeDim,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp
            )
            Spacer(Modifier.width(10.dp))
            Text(
                valueLabel,
                color = if (autoActive) ValueWhite else CameraYellow,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            )
            Spacer(Modifier.weight(1f))
            AutoPill(text = "AUTO", active = autoActive, onClick = onAuto)
        }
        Spacer(Modifier.height(2.dp))
        when (key) {
            ParamKey.ISO -> RulerDial(
                value = state.isoIndex.toFloat(),
                range = 0f..ManualParams.ISO_VALUES.lastIndex.toFloat(),
                intervals = ManualParams.ISO_VALUES.lastIndex,
                onValue = {
                    onStateChange(state.copy(isoIndex = it.roundToInt().coerceIn(0, ManualParams.ISO_VALUES.lastIndex)))
                },
                modifier = Modifier.fillMaxWidth().height(54.dp)
            )
            ParamKey.SPEED -> RulerDial(
                value = state.shutterIndex.toFloat(),
                range = 0f..ManualParams.SHUTTER_NANOS.lastIndex.toFloat(),
                intervals = ManualParams.SHUTTER_NANOS.lastIndex,
                onValue = {
                    onStateChange(state.copy(shutterIndex = it.roundToInt().coerceIn(0, ManualParams.SHUTTER_NANOS.lastIndex)))
                },
                modifier = Modifier.fillMaxWidth().height(54.dp)
            )
            ParamKey.EV -> RulerDial(
                value = state.evIndex.toFloat(),
                range = -4f..4f,
                intervals = 8,
                onValue = {
                    onStateChange(state.copy(evIndex = it.roundToInt().coerceIn(-4, 4)))
                },
                modifier = Modifier.fillMaxWidth().height(54.dp)
            )
            ParamKey.FOCUS -> RulerDial(
                value = state.focusDistance,
                range = ManualParams.FOCUS_MIN..ManualParams.FOCUS_MAX,
                intervals = 0,
                onValue = {
                    onStateChange(state.copy(focusManual = true, focusDistance = it.coerceIn(ManualParams.FOCUS_MIN, ManualParams.FOCUS_MAX)))
                },
                modifier = Modifier.fillMaxWidth().height(54.dp)
            )
            ParamKey.WB -> RulerDial(
                value = state.kelvinIndex.toFloat(),
                range = 0f..ManualParams.KELVIN_VALUES.lastIndex.toFloat(),
                intervals = ManualParams.KELVIN_VALUES.lastIndex,
                onValue = {
                    onStateChange(state.copy(wbManual = true, kelvinIndex = it.roundToInt().coerceIn(0, ManualParams.KELVIN_VALUES.lastIndex)))
                },
                modifier = Modifier.fillMaxWidth().height(54.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(limits.first, color = ExpertRawPalette.ChromeDim, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
            Text("desliza la regla", color = ExpertRawPalette.ChromeDim.copy(alpha = 0.7f), fontSize = 8.sp)
            Text(limits.second, color = ExpertRawPalette.ChromeDim, fontSize = 8.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AutoPill(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) CameraYellow else ExpertRawPalette.CardPressed)
            .border(1.dp, if (active) CameraYellow else ChipBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Text(
            text,
            color = if (active) Color.Black else ChromeDim,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun PhotoThumb(lastPhoto: DngEntry?, onClick: () -> Unit) {
    val context = LocalContext.current
    var bitmap by remember(lastPhoto?.uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(lastPhoto?.uri) {
        val entry = lastPhoto ?: return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            DarkroomDeveloper.loadDngBitmap(context, entry.uri, 200)
        }
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(ChipBg)
            .border(1.dp, ChipBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Última foto · abrir Cuarto Oscuro",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text("RAW", color = ExpertRawPalette.ChromeDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RollQuickSelector(roll: RollState, film: Film, onRollChange: (RollState) -> Unit) {
    var open by remember { mutableStateOf(false) }

    Box {
        Column(
            modifier = Modifier
                .width(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ExpertRawPalette.Card.copy(alpha = 0.6f))
                .border(1.dp, ChipBorder, RoundedCornerShape(12.dp))
                .clickable { open = true }
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(filmCanisterColor(film)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "${film.iso}",
                    color = Color.Black,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                if (roll.enabled) roll.label else "ROLLO",
                color = when {
                    roll.exhausted -> Danger
                    roll.enabled -> CameraYellow
                    else -> ChromeDim
                },
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }

        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(ExpertRawPalette.Card)
        ) {
            DropdownMenuItem(
                text = { Text(if (roll.enabled) "Carrete activo" else "Carrete libre", color = ValueWhite) },
                onClick = {
                    onRollChange(roll.copy(enabled = !roll.enabled))
                    open = false
                }
            )
            listOf(12, 24, 36).forEach { cap ->
                DropdownMenuItem(
                    text = {
                        Text(
                            "$cap exposiciones",
                            color = if (roll.enabled && roll.capacity == cap) CameraYellow else ValueWhite
                        )
                    },
                    onClick = {
                        onRollChange(roll.copy(enabled = true, capacity = cap, used = min(roll.used, cap)))
                        open = false
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Nuevo carrete", color = Color(0xFFFF8A80)) },
                onClick = {
                    onRollChange(roll.copy(used = 0))
                    open = false
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionsSheet(
    config: ProCameraConfigViewModel,
    state: ManualState,
    status: String,
    selectedFilm: Film,
    roll: RollState,
    onStateChange: (ManualState) -> Unit,
    onFilmSelected: (Film) -> Unit,
    onToggleGrain: () -> Unit,
    onRollChange: (RollState) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filmCategory by remember { mutableStateOf<FilmKind?>(null) }

    val hud = config.hudState
    val favs = config.favoritesState
    val prefs = config.capturePrefs

    fun applySceneMode(mode: CameraSceneMode) {
        config.currentMode = mode
        config.hudState = when (mode) {
            CameraSceneMode.ASTRO -> hud.copy(showHistogram = true, showZebras = true, showHorizonLevel = true)
            CameraSceneMode.PAISAJE -> hud.copy(showGridGuides = true, showHorizonLevel = true)
            CameraSceneMode.MACRO_ESTUDIO -> hud.copy(showFocusPeaking = true)
            CameraSceneMode.MONOCHROM -> hud.copy(showHistogram = true)
            CameraSceneMode.CINE_2_39_1 -> hud.copy(showGridGuides = true)
            else -> hud
        }
        val guide = when (mode) {
            CameraSceneMode.RETRATO -> GuideMode.GOLDEN_RATIO
            CameraSceneMode.CINE_2_39_1 -> GuideMode.CINEMA_239
            CameraSceneMode.MEDIO_FORMATO_1_1 -> GuideMode.CENTER_CROSS
            CameraSceneMode.PAISAJE -> GuideMode.RULE_OF_THIRDS
            else -> null
        }
        if (guide != null && guide != state.guideMode) {
            onStateChange(state.copy(guideMode = guide))
        }
    }

    fun toggleFavoriteMode(mode: CameraSceneMode) {
        val list = favs.favoriteModes.toMutableList()
        if (!list.remove(mode)) list.add(mode)
        config.favoritesState = favs.copy(favoriteModes = list)
    }

    fun toggleFavoriteFilm(film: Film) {
        val list = favs.favoriteFilms.toMutableList()
        if (!list.remove(film.key)) list.add(film.key)
        config.favoritesState = favs.copy(favoriteFilms = list)
    }

    fun toggleFavoriteRecipe(name: String) {
        val list = favs.savedRecipes.map {
            if (it.name == name) it.copy(isFavorite = !it.isFavorite) else it
        }.toMutableList()
        config.favoritesState = favs.copy(savedRecipes = list)
    }

    fun applyRecipe(recipe: Recipe) {
        config.currentMode = recipe.sceneMode
        config.hudState = recipe.hudConfig
    }

    fun saveCurrentRecipe() {
        val next = Recipe(
            name = "Receta ${favs.savedRecipes.size + 1}",
            sceneMode = config.currentMode,
            hudConfig = config.hudState
        )
        config.favoritesState = favs.copy(savedRecipes = (favs.savedRecipes + next).toMutableList())
    }

    fun selectFilm(film: Film) {
        onFilmSelected(film)
        config.capturePrefs = config.capturePrefs.copy(halationEnabled = film.halation > 0f)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ExpertRawPalette.OledBlack,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 8.dp, bottom = 6.dp)
                    .size(width = 34.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(ExpertRawPalette.Hairline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "HERRAMIENTAS",
                        color = ValueWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Text("Expert RAW · Ultra Raw Film Pro", color = ChromeDim, fontSize = 9.sp)
                }
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(ChipBg)
                        .border(1.dp, ChipBorder, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = ValueWhite, fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(Modifier.padding(horizontal = 16.dp)) {
                ExpertTabStrip(
                    tabs = listOf(
                        "★ Recetas/Modos",
                        "Películas (${FilmCatalog.all.size})",
                        "Exposición/Enfoque",
                        "Encuadre/Nivel",
                        "Campo/RAW"
                    ),
                    selectedIndex = config.toolsTab,
                    onSelect = { config.toolsTab = it }
                )
            }
            Spacer(Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                when (config.toolsTab) {
                    0 -> {
                        SectionTitle("★ RECETAS Y MODOS · ${SceneModes.size}")
                        Text(
                            "Los 9 modos de la casa y tus presets guardados.",
                            color = ExpertRawPalette.ChromeDim,
                            fontSize = 10.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        SceneModes.chunked(3).forEach { row ->
                            Row(modifier = Modifier.fillMaxWidth()) {
                                row.forEach { (mode, label) ->
                                    ModeChip(
                                        label = label,
                                        selected = config.currentMode == mode,
                                        favorite = favs.favoriteModes.contains(mode),
                                        modifier = Modifier.weight(1f),
                                        onSelect = { applySceneMode(mode) },
                                        onFavorite = { toggleFavoriteMode(mode) }
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                repeat(3 - row.size) {
                                    Spacer(Modifier.weight(1f))
                                    Spacer(Modifier.width(8.dp))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        SectionTitle("PRESETS · ${favs.savedRecipes.size}")
                        favs.savedRecipes.forEach { recipe ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ChipBg)
                                    .border(1.dp, ChipBorder, RoundedCornerShape(12.dp))
                                    .clickable { applyRecipe(recipe) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(recipe.name, color = ValueWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(sceneLabel(recipe.sceneMode), color = ChromeDim, fontSize = 9.sp)
                                }
                                Text(
                                    "★",
                                    color = if (recipe.isFavorite) CameraYellow else ExpertRawPalette.ChromeDim,
                                    fontSize = 15.sp,
                                    modifier = Modifier
                                        .clickable { toggleFavoriteRecipe(recipe.name) }
                                        .padding(horizontal = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        PrimaryAction("GUARDAR ESTADO ACTUAL COMO RECETA") { saveCurrentRecipe() }
                    }
                    1 -> {
                        SectionTitle("PELÍCULAS · ${FilmCatalog.all.size}")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            CategoryChip(
                                label = "Todas (${FilmCatalog.all.size})",
                                selected = filmCategory == null,
                                onClick = { filmCategory = null }
                            )
                            FilmKind.entries.forEach { kind ->
                                CategoryChip(
                                    label = "${kind.label} (${FilmCatalog.byCategory[kind]?.size ?: 0})",
                                    selected = filmCategory == kind,
                                    onClick = { filmCategory = kind }
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))

                        val favoriteFilmKeys = favs.favoriteFilms.toSet()
                        val films = (filmCategory?.let { FilmCatalog.byCategory[it].orEmpty() } ?: FilmCatalog.all)
                            .sortedByDescending { favoriteFilmKeys.contains(it.key) }
                        LazyRow {
                            items(films, key = { it.key }) { film ->
                                SheetFilmCard(
                                    film = film,
                                    selected = film.key == selectedFilm.key,
                                    favorite = favoriteFilmKeys.contains(film.key),
                                    onSelect = { selectFilm(film) },
                                    onToggleFavorite = { toggleFavoriteFilm(film) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(selectedFilm.label, color = CameraYellow, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

                        Spacer(Modifier.height(10.dp))
                        PrimaryAction("EXPLORAR BOTES 3D (M-FILM)") {
                            onDismiss()
                        }

                        SectionTitle("QUÍMICA")
                        HudSwitchRow("Grano analógico", state.grainEnabled) { onToggleGrain() }
                        HudSwitchRow("Halación (halation)", prefs.halationEnabled) { enabled ->
                            config.capturePrefs = config.capturePrefs.copy(halationEnabled = enabled)
                            onFilmSelected(
                                if (enabled) selectedFilm.copy(halation = selectedFilm.halation.coerceAtLeast(0.3f))
                                else selectedFilm.copy(halation = 0f)
                            )
                        }

                        SectionTitle("CARRETE · ${roll.label}")
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            SelectChip("Libre", roll.enabled.not()) {
                                onRollChange(roll.copy(enabled = false))
                            }
                            listOf(12, 24, 36).forEach { cap ->
                                SelectChip(
                                    label = "$cap",
                                    active = roll.enabled && roll.capacity == cap
                                ) {
                                    onRollChange(
                                        roll.copy(
                                            enabled = true,
                                            capacity = cap,
                                            used = min(roll.used, cap)
                                        )
                                    )
                                }
                            }
                            SelectChip("Nuevo", active = false) { onRollChange(roll.copy(used = 0)) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (roll.enabled) "${roll.remaining} exposiciones restantes de ${roll.capacity}"
                            else "Carrete libre · sin límite de exposiciones",
                            color = ExpertRawPalette.ChromeDim,
                            fontSize = 10.sp
                        )
                    }
                    2 -> {
                        SectionTitle("EXPOSICIÓN / ENFOQUE")
                        Text(
                            "Capas del visor. El acento ámbar marca lo que está activo.",
                            color = ExpertRawPalette.ChromeDim,
                            fontSize = 10.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        HudSwitchRow("Histograma RGB", hud.showHistogram) { config.hudState = hud.copy(showHistogram = it) }
                        HudSwitchRow("Exposímetro EV", hud.showExposureMeter) { config.hudState = hud.copy(showExposureMeter = it) }
                        HudSwitchRow("Focus Peaking", hud.showFocusPeaking) { config.hudState = hud.copy(showFocusPeaking = it) }
                        HudSwitchRow("Cebras (zebras)", hud.showZebras) { config.hudState = hud.copy(showZebras = it) }
                        HudSwitchRow("Visor puro (ocultar todo)", hud.pureViewfinderMode) { config.hudState = hud.copy(pureViewfinderMode = it) }
                    }
                    3 -> {
                        SectionTitle("ENCUADRE / NIVEL")
                        HudSwitchRow("Nivel de horizonte", hud.showHorizonLevel) { config.hudState = hud.copy(showHorizonLevel = it) }
                        HudSwitchRow("Guías de composición", hud.showGridGuides) { config.hudState = hud.copy(showGridGuides = it) }
                        Spacer(Modifier.height(10.dp))
                        GuideChips(selected = state.guideMode, onSelect = { onStateChange(state.copy(guideMode = it)) })

                        SectionTitle("RELACIÓN DE ASPECTO")
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            AspectRatioMode.entries.forEach { mode ->
                                SelectChip(mode.label, config.aspectRatio == mode) { config.aspectRatio = mode }
                            }
                        }
                    }
                    else -> {
                        SectionTitle("HORQUILLADO AEB")
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            SelectChip("Sencillo", prefs.aebShots == 1) { config.capturePrefs = prefs.copy(aebShots = 1) }
                            SelectChip("AEB 3 tomas", prefs.aebShots == 3) { config.capturePrefs = prefs.copy(aebShots = 3) }
                            SelectChip("AEB 5 tomas", prefs.aebShots == 5) { config.capturePrefs = prefs.copy(aebShots = 5) }
                        }

                        SectionTitle("ILUMINACIÓN Y TORCH")
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            listOf(0 to "OFF", 1 to "AUTO", 2 to "RELLENO", 3 to "TORCH").forEach { (mode, label) ->
                                SelectChip(label, prefs.flashMode == mode) { config.capturePrefs = prefs.copy(flashMode = mode) }
                            }
                        }

                        SectionTitle("MODO NOCTURNO ROJO")
                        HudSwitchRow("Visión nocturna roja", prefs.redNightVision) { config.capturePrefs = prefs.copy(redNightVision = it) }

                        SectionTitle("CAPTURA RAW")
                        Row(modifier = Modifier.fillMaxWidth()) {
                            SelectChip("RAW", prefs.rawPlusJpeg.not()) { config.capturePrefs = config.capturePrefs.copy(rawPlusJpeg = false) }
                            SelectChip("RAW + JPG", prefs.rawPlusJpeg) { config.capturePrefs = config.capturePrefs.copy(rawPlusJpeg = true) }
                        }

                        SectionTitle("TEMPORIZADOR")
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            listOf(0, 2, 5, 10).forEach { seconds ->
                                SelectChip(
                                    label = if (seconds == 0) "OFF" else "${seconds}s",
                                    active = prefs.timerSeconds == seconds
                                ) {
                                    config.capturePrefs = config.capturePrefs.copy(timerSeconds = seconds)
                                }
                            }
                        }

                        SectionTitle("HÁPTICA")
                        HudSwitchRow("Vibración táctil", prefs.hapticsEnabled) { config.capturePrefs = config.capturePrefs.copy(hapticsEnabled = it) }
                    }
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}

private fun evLabel(ev: Int): String = if (ev > 0) "+$ev" else "$ev"
private fun focusLabel(state: ManualState): String = if (!state.focusManual) "AF" else if (state.focusDistance <= 0.01f) "∞" else String.format("%.2f", state.focusDistance)
private fun sceneLabel(mode: CameraSceneMode): String = SceneModes.firstOrNull { it.first == mode }?.second ?: "Modo"

private fun filmCanisterColor(f: Film): Color = when {
    f.kind == FilmKind.BW -> Color(0xFF9A9A9A)
    f.brand.contains("Kodak", true) && f.kind == FilmKind.SLIDE -> Color(0xFFE5B842)
    f.brand.contains("Kodak", true) -> Color(0xFFF0B429)
    f.brand.contains("Fuji", true) -> Color(0xFF66BB8A)
    f.brand.contains("CineStill", true) -> Color(0xFF68B0E3)
    f.brand.contains("Agfa", true) -> Color(0xFFE06D53)
    f.brand.contains("Lomo", true) -> Color(0xFFD16BA5)
    f.brand.contains("Rollei", true) -> Color(0xFF8FA3B0)
    else -> Color(0xFFB5A486)
}

@Composable
private fun SectionTitle(text: String) {
    Spacer(Modifier.height(20.dp))
    Text(text, color = ChromeDim, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun PrimaryAction(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ChipBg)
            .border(1.dp, CameraYellow.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = CameraYellow, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, favorite: Boolean, modifier: Modifier = Modifier, onSelect: () -> Unit, onFavorite: () -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ExpertRawPalette.AmberTrack else ChipBg)
            .border(1.dp, if (selected) CameraYellow else ChipBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (selected) CameraYellow else ValueWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("★", color = if (favorite) CameraYellow else ExpertRawPalette.ChromeDim, fontSize = 12.sp, modifier = Modifier.clickable(onClick = onFavorite).padding(horizontal = 4.dp))
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(end = 6.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) CameraYellow else ChipBg)
            .border(1.dp, if (selected) CameraYellow else ChipBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (selected) Color.Black else ChromeDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SelectChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(end = 6.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) CameraYellow else ChipBg)
            .border(1.dp, if (active) CameraYellow else ChipBorder, RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(label, color = if (active) Color.Black else ChromeDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HudSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = ValueWhite, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, colors = yellowSwitchColors())
    }
}

@Composable
private fun yellowSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.Black,
    checkedTrackColor = CameraYellow,
    checkedBorderColor = CameraYellow,
    uncheckedThumbColor = Color(0xFF8A8A8A),
    uncheckedTrackColor = Color(0xFF1E1E1E),
    uncheckedBorderColor = Color(0xFF353535)
)

@Composable
private fun GuideChips(selected: GuideMode, onSelect: (GuideMode) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        GuideMode.entries.forEach { mode ->
            val active = mode == selected
            Box(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) ExpertRawPalette.AmberTrack else ChipBg)
                    .border(1.dp, if (active) CameraYellow else ChipBorder, RoundedCornerShape(9.dp))
                    .clickable { onSelect(mode) }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(mode.label, color = if (active) CameraYellow else ChromeDim, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun AspectCropOverlay(mode: AspectRatioMode, modifier: Modifier = Modifier) {
    if (mode == AspectRatioMode.THREE_FOUR) return
    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val frameRatio = size.width / size.height
        val mask = Color.Black.copy(alpha = 0.66f)
        val line = CameraYellow.copy(alpha = 0.35f)

        if (mode.ratio > frameRatio) {
            val cropHeight = size.width / mode.ratio
            val bar = ((size.height - cropHeight) / 2f).coerceAtLeast(0f)
            drawRect(mask, topLeft = Offset(0f, 0f), size = Size(size.width, bar))
            drawRect(mask, topLeft = Offset(0f, size.height - bar), size = Size(size.width, bar))
            drawLine(line, Offset(0f, bar), Offset(size.width, bar), 1.dp.toPx())
            drawLine(line, Offset(0f, size.height - bar), Offset(size.width, size.height - bar), 1.dp.toPx())
        } else {
            val cropWidth = size.height * mode.ratio
            val bar = ((size.width - cropWidth) / 2f).coerceAtLeast(0f)
            drawRect(mask, topLeft = Offset(0f, 0f), size = Size(bar, size.height))
            drawRect(mask, topLeft = Offset(size.width - bar, 0f), size = Size(bar, size.height))
            drawLine(line, Offset(bar, 0f), Offset(bar, size.height), 1.dp.toPx())
            drawLine(line, Offset(size.width - bar, 0f), Offset(size.width - bar, size.height), 1.dp.toPx())
        }
    }
}

@Composable
fun GuideOverlay(mode: GuideMode, modifier: Modifier = Modifier) {
    if (mode == GuideMode.NONE) return
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val color = Color.White.copy(alpha = 0.55f)
        val stroke = 1.2.dp.toPx(); val bold = 1.6.dp.toPx()
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, sw: Float = stroke) = drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = sw)
        when (mode) {
            GuideMode.NONE -> {}
            GuideMode.RULE_OF_THIRDS -> { val x1 = w / 3f; val x2 = 2 * w / 3f; val y1 = h / 3f; val y2 = 2 * h / 3f; line(x1, 0f, x1, h); line(x2, 0f, x2, h); line(0f, y1, w, y1); line(0f, y2, w, y2) }
            GuideMode.GOLDEN_RATIO -> { val phi = 0.618f; val x1 = w * (1 - phi); val x2 = w * phi; val y1 = h * (1 - phi); val y2 = h * phi; line(x1, 0f, x1, h, bold); line(x2, 0f, x2, h, bold); line(0f, y1, w, y1, bold); line(0f, y2, w, y2, bold) }
            else -> {}
        }
    }
}

@Composable
fun HorizonLevel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var roll by remember { mutableFloatStateOf(0f) }
    DisposableEffect(context) {
        val sm = context.getSystemService(android.content.Context.SENSOR_SERVICE) as android.hardware.SensorManager
        val gravity = sm.getDefaultSensor(android.hardware.Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {
                val ax = event.values.getOrNull(0) ?: 0f
                val ay = event.values.getOrNull(1) ?: 0f
                roll = Math.toDegrees(kotlin.math.atan2(ax.toDouble(), ay.toDouble())).toFloat()
            }
            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
        }
        if (gravity != null) sm.registerListener(listener, gravity, android.hardware.SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
    val leveled = kotlin.math.abs(roll - 90f) < 1.0f || kotlin.math.abs(roll + 90f) < 1.0f
    val color = if (leveled) GreenLevel else Color.White.copy(alpha = 0.85f)
    Canvas(modifier = modifier.fillMaxWidth().height(120.dp)) {
        val cx = size.width / 2f; val cy = size.height / 2f; val len = size.width * 0.38f
        drawContext.transform.rotate(roll - 90f, pivot = Offset(cx, cy))
        drawLine(color, Offset(cx - len, cy), Offset(cx + len, cy), strokeWidth = 2.dp.toPx())
        drawCircle(color, radius = 4.dp.toPx(), center = Offset(cx, cy))
    }
}
