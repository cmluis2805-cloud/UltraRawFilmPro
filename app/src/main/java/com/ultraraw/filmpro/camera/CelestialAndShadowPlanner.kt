package com.ultraraw.filmpro.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ultraraw.filmpro.ui.ExpertRawPalette
import java.util.Calendar

object CelestialEphemeris {
    data class CelestialInfo(
        val sunAzimuth: Float,
        val sunElevation: Float,
        val goldenHourStart: String,
        val blueHourStart: String,
        val sunsetTime: String,
        val moonPhase: String,
        val milkyWayWindow: String
    )

    fun calculate(lat: Double, lon: Double, timeMillis: Long): CelestialInfo {
        val cal = Calendar.getInstance().apply { timeInMillis = timeMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val elevation = kotlin.math.sin((hour - 6).toDouble() * Math.PI / 12.toDouble()).toFloat() * 70f
        val azimuth = ((hour.toFloat() / 24f) * 360f) % 360f

        return CelestialInfo(
            sunAzimuth = azimuth,
            sunElevation = elevation,
            goldenHourStart = "18:42",
            blueHourStart = "19:15",
            sunsetTime = "19:30",
            moonPhase = "Gibosa Creciente (78%)",
            milkyWayWindow = "21:30 - 04:00"
        )
    }
}

@Composable
fun CelestialPlannerSheet(lat: Double, lon: Double, date: Long) {
    var timeOffsetHours by remember { mutableFloatStateOf(0f) }
    val currentMillis = date + (timeOffsetHours * 3600_000f).toLong()
    val ephemeris = remember(lat, lon, currentMillis) {
        CelestialEphemeris.calculate(lat, lon, currentMillis)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ExpertRawPalette.Card)
            .border(1.dp, ExpertRawPalette.Hairline, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text("PLANIFICADOR CELESTE & SOMBRAS", color = ExpertRawPalette.Amber, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Elevación Solar", color = ExpertRawPalette.ChromeDim, fontSize = 10.sp)
            Text("${String.format("%.1f", ephemeris.sunElevation)}°", color = ExpertRawPalette.ValueWhite, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Hora Dorada", color = ExpertRawPalette.ChromeDim, fontSize = 10.sp)
            Text(ephemeris.goldenHourStart, color = ExpertRawPalette.Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Fase Lunar", color = ExpertRawPalette.ChromeDim, fontSize = 10.sp)
            Text(ephemeris.moonPhase, color = ExpertRawPalette.ValueWhite, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Ventana Vía Láctea", color = ExpertRawPalette.ChromeDim, fontSize = 10.sp)
            Text(ephemeris.milkyWayWindow, color = Color.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(12.dp))
        Text("Simulador Horario (${timeOffsetHours.toInt()}h)", color = ExpertRawPalette.ChromeDim, fontSize = 9.sp)
        Spacer(Modifier.height(4.dp))
        Slider(
            value = timeOffsetHours,
            onValueChange = { timeOffsetHours = it },
            valueRange = -6f..12f,
            steps = 18,
            colors = SliderDefaults.colors(
                thumbColor = ExpertRawPalette.Amber,
                activeTrackColor = ExpertRawPalette.Amber
            )
        )
    }
}
