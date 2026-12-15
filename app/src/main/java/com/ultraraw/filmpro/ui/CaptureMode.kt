package com.ultraraw.filmpro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class CaptureMode(val label: String) {
    IMAGE("IMAGEN"),
    PORTRAIT("RETRATO"),
    MFILM("M-FILM"),
    PANORAMA("PANORÁMICA");

    companion object {
        val IMAGE_MODE = IMAGE
        val PORTRAIT_MODE = PORTRAIT
        val MFILM_MODE = MFILM
        val PANORAMA_MODE = PANORAMA
    }
}

@Composable
fun CaptureModeSelector(
    currentMode: CaptureMode,
    onModeChanged: (CaptureMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xCC1A1A1A))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CaptureMode.entries.forEach { mode ->
            val selected = mode == currentMode
            val bgColor by animateColorAsState(
                targetValue = if (selected) Color(0xFFFFD600) else Color.Transparent,
                label = "modeBg"
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) Color(0xFF000000) else Color(0xCCFFFFFF),
                label = "modeText"
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgColor)
                    .clickable { onModeChanged(mode) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.label,
                    color = textColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
