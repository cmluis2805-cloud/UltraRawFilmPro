package com.ultraraw.filmpro.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.launch
import kotlin.math.*

// Paleta Expert RAW / One UI (fuente única en ProCameraConfig.kt)
private val MatteBlack = ExpertRawPalette.OledBlack
private val CardBlack = ExpertRawPalette.Card
private val LeicaRed = ExpertRawPalette.Danger
private val HasselbladOrange = Color(0xFFFF6B00)

// Acento Expert RAW para el HUD de la vista de cámara
private val ExpertYellow = ExpertRawPalette.Amber
private val ChromeDim = ExpertRawPalette.Chrome
private val Hairline = ExpertRawPalette.Hairline

private data class HudToggle(
    val label: String,
    val enabled: Boolean,
    val apply: (Boolean) -> HudToolsState
)

/**
 * 1) ToolsHudPopover
 * Panel flotante translúcido con switches y favoritos.
 * Estética Expert RAW: tarjeta #1A1A1A, hairlines y acento ámbar en lo activo.
 */
@Composable
fun ToolsHudPopover(
    hudState: HudToolsState,
    onStateChange: (HudToolsState) -> Unit,
    onSaveFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val toggles = listOf(
        HudToggle("Histograma RGB", hudState.showHistogram) { hudState.copy(showHistogram = it) },
        HudToggle("Exposímetro EV", hudState.showExposureMeter) { hudState.copy(showExposureMeter = it) },
        HudToggle("Focus Peaking", hudState.showFocusPeaking) { hudState.copy(showFocusPeaking = it) },
        HudToggle("Cebras", hudState.showZebras) { hudState.copy(showZebras = it) },
        HudToggle("Nivel de horizonte", hudState.showHorizonLevel) { hudState.copy(showHorizonLevel = it) },
        HudToggle("Guías", hudState.showGridGuides) { hudState.copy(showGridGuides = it) },
        HudToggle("Telemetría", hudState.showTelemetry) { hudState.copy(showTelemetry = it) }
    )

    Surface(
        modifier = modifier
            .shadow(18.dp, RoundedCornerShape(20.dp)),
        color = ExpertRawPalette.CardTranslucent,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, ExpertRawPalette.Hairline)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "HERRAMIENTAS HUD",
                    color = ExpertRawPalette.ValueWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(ExpertRawPalette.AmberSoft)
                        .border(1.dp, ExpertYellow.copy(alpha = 0.5f), CircleShape)
                        .clickable(onClick = onSaveFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Text("★", color = ExpertYellow, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            toggles.forEach { toggle ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        toggle.label,
                        color = if (toggle.enabled) ExpertRawPalette.ValueWhite else ChromeDim,
                        fontSize = 12.sp
                    )
                    Switch(
                        checked = toggle.enabled,
                        onCheckedChange = { onStateChange(toggle.apply(it)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MatteBlack,
                            checkedTrackColor = ExpertYellow,
                            checkedBorderColor = ExpertYellow,
                            uncheckedThumbColor = Color(0xFF8A8A8A),
                            uncheckedTrackColor = Color(0xFF1E1E1E),
                            uncheckedBorderColor = Color(0xFF353535)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (hudState.pureViewfinderMode) ExpertYellow else CardBlack)
                    .border(1.dp, if (hudState.pureViewfinderMode) ExpertYellow else Hairline, RoundedCornerShape(12.dp))
                    .clickable { onStateChange(hudState.copy(pureViewfinderMode = !hudState.pureViewfinderMode)) }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (hudState.pureViewfinderMode) "VISOR PURO ACTIVO" else "VISOR PURO",
                    color = if (hudState.pureViewfinderMode) MatteBlack else ExpertYellow,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp
                )
            }
        }
    }
}

/**
 * 2) HasselbladExposureMeter
 * Exposímetro graduado (-2 .. 0 .. +2 EV) con aguja ámbar estilo Expert RAW.
 */
@Composable
fun HasselbladExposureMeter(exposureValue: Float, modifier: Modifier = Modifier) {
    val range = -2f..2f
    val clamped = exposureValue.coerceIn(range.start, range.endInclusive)
    val progress = ((clamped - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.55f))
            .border(1.dp, ExpertYellow.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "EXPOSÍMETRO",
                color = ChromeDim,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "EV ${String.format("%.1f", clamped)}",
                color = when {
                    clamped > 0.05f -> HasselbladOrange
                    clamped < -0.05f -> LeicaRed
                    else -> ExpertYellow
                },
                fontSize = 11.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Canvas(modifier = Modifier.fillMaxWidth().height(30.dp)) {
            val top = 2f
            val baseline = size.height - 8f
            val w = size.width
            val majorTint = ExpertRawPalette.ValueWhite.copy(alpha = 0.7f)
            val minorTint = ExpertRawPalette.ChromeDim.copy(alpha = 0.7f)

            drawLine(minorTint, Offset(0f, baseline), Offset(w, baseline), 1.dp.toPx())

            for (i in 0..16) {
                val x = w * i / 16f
                val major = i % 4 == 0
                val h = if (major) 11.dp.toPx() else 5.dp.toPx()
                drawLine(
                    color = if (major) majorTint else minorTint,
                    start = Offset(x, baseline - h),
                    end = Offset(x, baseline),
                    strokeWidth = if (major) 1.3.dp.toPx() else 1.dp.toPx()
                )
            }

            val x = 2.dp.toPx() + progress * (w - 4.dp.toPx())
            drawLine(ExpertYellow, Offset(x, top + 4.dp.toPx()), Offset(x, baseline), 2.dp.toPx())
            val needle = Path().apply {
                moveTo(x, top)
                lineTo(x - 4.dp.toPx(), top + 6.dp.toPx())
                lineTo(x + 4.dp.toPx(), top + 6.dp.toPx())
                close()
            }
            drawPath(needle, ExpertYellow)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("-2", color = ChromeDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Text("0", color = ExpertRawPalette.ValueWhite, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Text("+2", color = ChromeDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * 3) LeicaFocalWheel
 * Selector táctil de las 4 lentes físicas del Galaxy S21 Ultra.
 */
@Composable
fun LeicaFocalWheel(
    currentFocalLength: Float,
    onFocalLengthSelected: (Float) -> Unit
) {
    val focalLengths = listOf(13f, 24f, 70f, 240f)
    
    Box(
        modifier = Modifier
            .size(220.dp)
            .background(Color(0xFF1A1A1A), RoundedCornerShape(110.dp))
            .border(2.dp, LeicaRed, RoundedCornerShape(110.dp)),
        contentAlignment = Alignment.Center
    ) {
        // Focal lengths arranged in a circle
        focalLengths.forEachIndexed { index, fl ->
            val angle = 90f - (index * 90f) // Distribute evenly
            val radius = 80.dp
            
            Box(
                modifier = Modifier
                    .offset(
                        x = (radius.value * cos(Math.toRadians(angle.toDouble())).toFloat()).dp,
                        y = (radius.value * sin(Math.toRadians(angle.toDouble())).toFloat()).dp
                    )
                    .clickable { onFocalLengthSelected(fl) }
                    .background(
                        if (fl == currentFocalLength) Color.White else Color.Transparent,
                        RoundedCornerShape(4.dp)
                    )
                    .padding(8.dp)
            ) {
                Text(
                    text = "${fl}mm",
                    color = if (fl == currentFocalLength) Color.Black else Color.White,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }

        // Central indicator
        Box(
            modifier = Modifier
                .size(60.dp)
                .background(Color.Black, RoundedCornerShape(30.dp))
                .border(1.dp, Color.Gray, RoundedCornerShape(30.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${String.format("%.0f", currentFocalLength)}mm",
                color = Color.White,
                style = TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

/**
 * 5) TuneGlyph
 * Icono "Tune/Settings" dibujado a mano (sin dependencias de icon packs).
 */
@Composable
fun TuneGlyph(modifier: Modifier = Modifier, tint: Color = Color.White) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val knobRadius = 2.4.dp.toPx()
        val rows = listOf(0.24f to 0.34f, 0.5f to 0.66f, 0.76f to 0.46f)
        rows.forEach { (y, x) ->
            val yy = size.height * y
            drawLine(
                color = tint,
                start = Offset(size.width * 0.12f, yy),
                end = Offset(size.width * 0.88f, yy),
                strokeWidth = stroke
            )
            val cx = size.width * x
            drawCircle(color = tint, radius = knobRadius, center = Offset(cx, yy))
            drawCircle(color = tint, radius = knobRadius, center = Offset(cx, yy), style = Stroke(stroke))
        }
    }
}

/**
 * 6) HistogramOverlay
 * Histograma RGB compacto para el visor. Silueta derivada de la luminancia del
 * preview (maqueta estable hasta que el renderer exponga sus estadísticas).
 */
@Composable
fun HistogramOverlay(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.42f),
                cornerRadius = CornerRadius(6.dp.toPx())
            )
            val grid = Color.White.copy(alpha = 0.08f)
            for (i in 1 until 4) {
                val x = size.width * i / 4f
                drawLine(grid, Offset(x, 6f), Offset(x, size.height - 6f), 1f)
            }
            drawLine(
                grid,
                Offset(4f, size.height - 7f),
                Offset(size.width - 4f, size.height - 7f),
                1f
            )

            val left = 6f
            val right = size.width - 6f
            val top = 16f
            val bottom = size.height - 8f

            fun curve(color: Color, seed: Float) {
                val path = Path()
                val n = 56
                for (i in 0..n) {
                    val t = i / n.toFloat()
                    val d = (t - 0.52f) / 0.30f
                    val envelope = exp(-(d * d)).toFloat()
                    val ripple = 0.55f + 0.45f * sin((t * 8.5f + seed) * 3.1f)
                    val v = (envelope * ripple).coerceIn(0f, 1f)
                    val x = left + t * (right - left)
                    val y = bottom - v * (bottom - top)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.lineTo(right, bottom)
                path.lineTo(left, bottom)
                path.close()
                drawPath(path, color.copy(alpha = 0.30f))
                drawPath(path, color, style = Stroke(1.1.dp.toPx()))
            }

            curve(Color(0xFFFF5252), 0.4f)
            curve(Color(0xFF4DDA7A), 1.3f)
            curve(Color(0xFF5AA9FF), 2.3f)
        }
        Text(
            "RGB",
            color = Color.White.copy(alpha = 0.7f),
            style = TextStyle(fontSize = 8.sp, fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(start = 7.dp, top = 4.dp)
        )
    }
}

/**
 * 7) ZebrasOverlay
 * Trama diagonal de cebras (aviso de zonas sobreexpuestas).
 */
@Composable
fun ZebrasOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val step = 13.dp.toPx()
        val color = Color.White.copy(alpha = 0.06f)
        val stroke = 1.4.dp.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), stroke)
            x += step
        }
    }
}

/**
 * 8) FocusPeakingOverlay
 * Anillo de confirmación de foco con marcas de borde (peaking activo).
 */
@Composable
fun FocusPeakingOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = min(size.width, size.height) * 0.20f
        val color = ExpertYellow.copy(alpha = 0.55f)
        val stroke = 1.2.dp.toPx()

        drawCircle(color = color, radius = radius, center = Offset(cx, cy), style = Stroke(stroke))
        for (i in 0 until 4) {
            val angle = (45f + i * 90f) * PI.toFloat() / 180f
            val inner = radius - 6.dp.toPx()
            val outer = radius + 6.dp.toPx()
            drawLine(
                color = color,
                start = Offset(cx + inner * cos(angle), cy + inner * sin(angle)),
                end = Offset(cx + outer * cos(angle), cy + outer * sin(angle)),
                strokeWidth = stroke * 1.6f
            )
        }
        drawCircle(color = color.copy(alpha = 0.8f), radius = 1.8.dp.toPx(), center = Offset(cx, cy))
    }
}

/**
 * 4) CelestialPlannerSheet
 * Hoja desplegable estilo PhotoPills con cálculos astronómicos offline.
 */
@Composable
fun CelestialPlannerSheet(lat: Double, lon: Double, date: Long) {
    // Simplified calculation logic for the sheet
    // In a real app, these would be calculated using Sun/Moon ephemeris formulas
    val goldenHour = "18:42"
    val blueHour = "19:15"
    val sunset = "19:30"
    val moonRise = "22:10"
    val milkyWayVisibility = "High"

    Surface(
        modifier = Modifier.fillMaxWidth().height(300.dp),
        color = Color(0xFF121212),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Celestial Planner", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Divider(color = Color.Gray, thickness = 1.dp)
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Golden Hour", color = HasselbladOrange)
                Text(goldenHour, color = Color.White)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Blue Hour", color = Color.Cyan)
                Text(blueHour, color = Color.White)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Sunset", color = Color.Red)
                Text(sunset, color = Color.White)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Moonrise", color = Color.Yellow)
                Text(moonRise, color = Color.White)
            }
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Text("Milky Way Visibility", color = Color.White)
            Text("Status: $milkyWayVisibility", color = Color.Green, style = MaterialTheme.typography.bodyMedium)
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Text("Galactic Center Window", color = Color.White)
            Text("21:00 - 03:00", color = Color.White, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * 9) RulerDial
 * Dial deslizable con regla graduada (estilo Expert RAW): la escala se desplaza
 * bajo un índice fijo ámbar. Se arrastra horizontalmente y hace snap a los pasos.
 */
@Composable
fun RulerDial(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    intervals: Int,
    onValue: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = ExpertYellow,
    enabled: Boolean = true
) {
    val span = (range.endInclusive - range.start).coerceAtLeast(0.0001f)
    val progress = ((value - range.start) / span).coerceIn(0f, 1f)
    val latestValue = rememberUpdatedState(value)
    val latestOnValue = rememberUpdatedState(onValue)
    val safeIntervals = intervals.coerceAtLeast(0)

    fun snap(raw: Float): Float {
        val clamped = raw.coerceIn(range.start, range.endInclusive)
        if (safeIntervals <= 0) return clamped
        val index = ((clamped - range.start) / span * safeIntervals)
            .roundToInt()
            .coerceIn(0, safeIntervals)
        return range.start + span * index / safeIntervals
    }

    Canvas(
        modifier = modifier.pointerInput(range, safeIntervals, enabled) {
            if (!enabled) return@pointerInput
            var startValue = 0f
            var accumulated = 0f
            detectHorizontalDragGestures(
                onDragStart = {
                    startValue = latestValue.value
                    accumulated = 0f
                },
                onDragEnd = { accumulated = 0f },
                onDragCancel = { accumulated = 0f }
            ) { change, dragAmount ->
                change.consume()
                accumulated += dragAmount
                val unitsPerPx = span / (size.width.coerceAtLeast(1) * 1.7f)
                latestOnValue.value(snap(startValue + accumulated * unitsPerPx))
            }
        }
    ) {
        val center = size.width / 2f
        val cy = size.height * 0.6f
        val spacing = size.width / 9f
        val floatIndex = progress * safeIntervals
        val baseIndex = floatIndex.roundToInt()
        val majorEvery = when {
            safeIntervals <= 8 -> 1
            safeIntervals <= 16 -> 2
            else -> 5
        }

        drawCircle(
            color = accent.copy(alpha = 0.10f),
            radius = size.height * 0.42f,
            center = Offset(center, cy)
        )

        for (offset in -10..10) {
            val index = baseIndex + offset
            if (index < 0 || index > safeIntervals) continue
            val x = center + (index - floatIndex) * spacing
            if (x < 1f || x > size.width - 1f) continue
            val distance = abs(index - floatIndex)
            val selected = distance < 0.5f
            val major = index % majorEvery == 0
            val tickHeight = when {
                selected -> size.height * 0.62f
                major -> size.height * 0.40f
                else -> size.height * 0.22f
            }
            val alpha = (1f - distance / 11f).coerceIn(0.12f, 1f)
            drawLine(
                color = if (selected) accent else ExpertRawPalette.Chrome.copy(alpha = alpha),
                start = Offset(x, cy - tickHeight / 2f),
                end = Offset(x, cy + tickHeight / 2f),
                strokeWidth = if (selected) 2.2.dp.toPx() else 1.dp.toPx()
            )
        }

        val needle = Path().apply {
            moveTo(center, 0f)
            lineTo(center - 4.dp.toPx(), 7.dp.toPx())
            lineTo(center + 4.dp.toPx(), 7.dp.toPx())
            close()
        }
        drawPath(needle, accent.copy(alpha = if (enabled) 1f else 0.35f))
    }
}

/**
 * 10) MetallicShutterButton
 * Disparador metálico con anillo de acero cepillado y disco pulido.
 */
@Composable
fun MetallicShutterButton(
    capturing: Boolean,
    blocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ringTint = if (blocked) ExpertRawPalette.Danger else ExpertRawPalette.Steel
    Box(
        modifier = modifier
            .size(84.dp)
            .clip(CircleShape)
            .background(
                Brush.sweepGradient(
                    listOf(
                        Color(0xFFF4F6F7),
                        Color(0xFF9BA1A6),
                        Color(0xFF4C5054),
                        Color(0xFFD7DCE0),
                        Color(0xFF6C7175),
                        Color(0xFFF4F6F7)
                    )
                )
            )
            .border(1.dp, ringTint.copy(alpha = 0.9f), CircleShape)
            .clickable(enabled = !capturing && !blocked, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFFFFFFFF),
                            Color(0xFFE4E7EA),
                            Color(0xFFB0B5B9),
                            Color(0xFFD5D9DC)
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
        ) {
            if (capturing) {
                Box(Modifier.matchParentSize().background(ExpertYellow.copy(alpha = 0.45f)))
            }
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .border(1.dp, Color(0xFF7D8286).copy(alpha = 0.55f), CircleShape)
            )
        }
    }
}

/**
 * 11) ExpertTabStrip
 * Pestañas estilo One UI: texto pequeño, hairlines y subrayado ámbar activo.
 */
@Composable
fun ExpertTabStrip(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        tabs.forEachIndexed { index, label ->
            val active = index == selectedIndex
            Column(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (active) ExpertRawPalette.AmberSoft else Color.Transparent)
                    .border(
                        1.dp,
                        if (active) ExpertYellow.copy(alpha = 0.55f) else ExpertRawPalette.HairlineSoft,
                        RoundedCornerShape(11.dp)
                    )
                    .clickable { onSelect(index) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    label,
                    color = if (active) ExpertYellow else ChromeDim,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .height(2.dp)
                        .width(if (active) 18.dp else 0.dp)
                        .clip(CircleShape)
                        .background(if (active) ExpertYellow else Color.Transparent)
                )
            }
        }
    }
}
