package com.ultraraw.filmpro.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text
import com.google.android.gms.wearable.Wearable

class WearMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            WearWatchScreen(
                onSendCommand = { path ->
                    sendWearCommand(path)
                }
            )
        }
    }

    private fun sendWearCommand(path: String) {
        val nodeClient = Wearable.getNodeClient(this)
        nodeClient.connectedNodes.addOnSuccessListener { nodes ->
            nodes.forEach { node ->
                Wearable.getMessageClient(this).sendMessage(node.id, path, null)
            }
        }
    }
}

@Composable
fun WearWatchScreen(onSendCommand: (String) -> Unit) {
    var lensLabel by remember { mutableStateOf("1x") }
    var timerLabel by remember { mutableStateOf("OFF") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                text = "ULTRA RAW · $lensLabel",
                color = Color(0xFFFFD600),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .size(90.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFD600))
                    .clickable { onSendCommand("/cmd/shutter") },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "DISPARAR",
                    color = Color.Black,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF22201C))
                        .border(1.dp, Color(0xFFFFD600), RoundedCornerShape(12.dp))
                        .clickable {
                            lensLabel = when (lensLabel) {
                                "0.6x" -> "1x"
                                "1x" -> "3x"
                                "3x" -> "10x"
                                else -> "0.6x"
                            }
                            onSendCommand("/cmd/lens")
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(text = lensLabel, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF22201C))
                        .border(1.dp, Color(0xFFFF5252), RoundedCornerShape(12.dp))
                        .clickable {
                            timerLabel = when (timerLabel) {
                                "OFF" -> "2s"
                                "2s" -> "5s"
                                "5s" -> "10s"
                                else -> "OFF"
                            }
                            onSendCommand("/cmd/timer")
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(text = timerLabel, color = Color(0xFFFF5252), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
