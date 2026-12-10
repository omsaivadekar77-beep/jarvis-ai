package com.jarvis.ai.ui.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.LogEntry
import com.jarvis.ai.LogKind
import com.jarvis.ai.SystemStatus
import com.jarvis.ai.ui.theme.JarvisColors

@Composable
fun GlassPanel(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(JarvisColors.Panel)
            .border(1.dp, JarvisColors.ElectricBlue.copy(alpha = 0.5f), shape)
            .padding(12.dp)
    ) {
        Text(
            text = title,
            color = JarvisColors.ElectricBlue,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        content()
    }
}

@Composable
fun CommandLogPanel(logs: List<LogEntry>, modifier: Modifier = Modifier) {
    GlassPanel(title = "COMMAND LOG", modifier = modifier) {
        val listState = rememberLazyListState()
        LaunchedEffect(logs.size) {
            if (logs.isNotEmpty()) listState.animateScrollToItem(logs.size - 1)
        }
        if (logs.isEmpty()) {
            Text("No activity yet.", color = JarvisColors.TextDim, fontSize = 12.sp)
        }
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(logs, key = { it.id }) { entry ->
                val color = when (entry.kind) {
                    LogKind.USER -> JarvisColors.TextPrimary
                    LogKind.JARVIS -> JarvisColors.IceBlue
                    LogKind.SYSTEM -> JarvisColors.TextDim
                    LogKind.PROCESSING -> JarvisColors.Warning
                    LogKind.SUCCESS -> JarvisColors.Success
                    LogKind.ERROR -> JarvisColors.Error
                }
                Column {
                    Text(
                        text = "[${entry.time}] ${entry.kind.name}",
                        color = JarvisColors.TextDim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                    Text(
                        text = entry.text,
                        color = color,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun SystemStatusPanel(status: SystemStatus, modifier: Modifier = Modifier) {
    GlassPanel(title = "SYSTEM STATUS", modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusRow("JARVIS", "Online", JarvisColors.Success)
            StatusRow(
                "Gemini", status.geminiStatus,
                if (status.geminiStatus == "Key saved") JarvisColors.Success else JarvisColors.Warning
            )
            StatusRow(
                "Microphone",
                if (status.micGranted) "Permitted" else "Denied",
                if (status.micGranted) JarvisColors.Success else JarvisColors.Error
            )
            StatusRow("Voice", status.voiceStatus, JarvisColors.Warning)
            StatusRow(
                "Battery",
                if (status.batteryPercent >= 0) {
                    "${status.batteryPercent}%" + if (status.charging) " ⚡" else ""
                } else "Unavailable",
                JarvisColors.TextPrimary
            )
            StatusRow("CPU", status.cpuInfo.ifBlank { "Unavailable" }, JarvisColors.TextPrimary)
            StatusRow(
                "RAM",
                if (status.ramTotalMb > 0) "${status.ramUsedMb} / ${status.ramTotalMb} MB" else "Unavailable",
                JarvisColors.TextPrimary
            )
            StatusRow("Network", status.network, JarvisColors.TextPrimary)
            StatusRow("Termux", status.termuxStatus, JarvisColors.Warning)
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = JarvisColors.TextDim, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        Text(value, color = valueColor, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
    }
}
