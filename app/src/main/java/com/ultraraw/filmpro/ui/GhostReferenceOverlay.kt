package com.ultraraw.filmpro.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class GhostReferenceManager {
    var guideBitmap by mutableStateOf<Bitmap?>(null)
    var opacity by mutableFloatStateOf(0.4f)
    var edgeTraceEnabled by mutableStateOf(false)
    var isVisible by mutableStateOf(true)

    fun clear() {
        guideBitmap = null
    }
}

@Composable
fun GhostReferenceControlBar(
    manager: GhostReferenceManager,
    onPickGallery: () -> Unit,
    onCaptureCurrent: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ExpertRawPalette.Card)
            .border(1.dp, ExpertRawPalette.Hairline, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text("REFERENCIA FANTASMA (CALCO)", color = ExpertRawPalette.Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ExpertRawPalette.AmberTrack)
                    .clickable(onClick = onPickGallery)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("📁 Cargar Galería", color = ExpertRawPalette.Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ExpertRawPalette.AmberTrack)
                    .clickable(onClick = onCaptureCurrent)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("📸 Capturar Guía", color = ExpertRawPalette.Amber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (manager.guideBitmap != null) {
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Opacidad: ${(manager.opacity * 100).toInt()}%", color = ExpertRawPalette.ChromeDim, fontSize = 9.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (manager.edgeTraceEnabled) ExpertRawPalette.Amber else ExpertRawPalette.CardPressed)
                            .clickable { manager.edgeTraceEnabled = !manager.edgeTraceEnabled }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("CONTORNOS", color = if (manager.edgeTraceEnabled) Color.Black else ExpertRawPalette.ChromeDim, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (manager.isVisible) ExpertRawPalette.CardPressed else ExpertRawPalette.Amber)
                            .clickable { manager.isVisible = !manager.isVisible }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(if (manager.isVisible) "👁 Ocultar" else "👁 Mostrar", color = if (manager.isVisible) ExpertRawPalette.ValueWhite else Color.Black, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFFF5252).copy(alpha = 0.3f))
                            .clickable { manager.clear() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("✕", color = Color(0xFFFF5252), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Slider(
                value = manager.opacity,
                onValueChange = { manager.opacity = it },
                valueRange = 0.1f..0.8f,
                colors = SliderDefaults.colors(
                    thumbColor = ExpertRawPalette.Amber,
                    activeTrackColor = ExpertRawPalette.Amber
                )
            )
        }
    }
}
