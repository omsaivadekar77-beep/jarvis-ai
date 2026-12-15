package com.jarvis.ai.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.CoreState
import com.jarvis.ai.InputMode
import com.jarvis.ai.JarvisProfile
import com.jarvis.ai.JarvisUiState
import com.jarvis.ai.JarvisViewModel
import com.jarvis.ai.LogEntry
import com.jarvis.ai.LogKind
import com.jarvis.ai.Screen
import com.jarvis.ai.ui.BottomBar
import com.jarvis.ai.ui.ConfirmBar
import com.jarvis.ai.ui.HomePanel
import com.jarvis.ai.ui.JarvisCore
import com.jarvis.ai.ui.panels.GlassPanel
import com.jarvis.ai.ui.theme.JarvisColors

/** Command Centre: the home screen, laid out like the original JARVIS web dashboard. */
@Composable
fun DashboardScreen(
    ui: JarvisUiState,
    viewModel: JarvisViewModel,
    onNavigate: (Screen) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PageHeading()
            HomePanel(ownerName = JarvisProfile.OWNER_NAME, modifier = Modifier.fillMaxWidth())
            GlassPanel(title = "AI CORE OVERVIEW", modifier = Modifier.fillMaxWidth()) {
                JarvisCore(state = ui.coreState, modifier = Modifier.fillMaxWidth().height(260.dp))
            }
            LiveFeed(logs = ui.logs, onClear = viewModel::clearLog)
            ActiveAgents(onNavigate = onNavigate, onResearch = { viewModel.setInputMode(InputMode.TEXT) })
            QuickCommands(onNavigate = onNavigate, onNewChat = { viewModel.setInputMode(InputMode.TEXT) })
            SystemMonitor(status = ui.status)
            MemoryInsights(notes = ui.notes.size, turns = ui.transcriptView.size, onNavigate = onNavigate)
            LlmStatus(ui = ui, onNavigate = onNavigate)
            SetupProgress(ui = ui)
        }
        ui.pendingAction?.let { action ->
            ConfirmBar(
                question = action.question,
                onYes = { viewModel.confirmPending(true) },
                onNo = { viewModel.confirmPending(false) }
            )
        }
        TalkDock(ui = ui, viewModel = viewModel)
    }
}

@Composable
private fun PageHeading() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "PERSONAL AI OPERATING SYSTEM",
            color = JarvisColors.ElectricBlue,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            letterSpacing = 1.5.sp
        )
        Text(
            "Command Centre",
            color = JarvisColors.TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp
        )
        Text(
            "Your intelligence system is standing by.",
            color = JarvisColors.TextDim,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun LiveFeed(logs: List<LogEntry>, onClear: () -> Unit) {
    GlassPanel(title = "LIVE INTELLIGENCE FEED", modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (logs.isEmpty()) {
                Text("No activity yet.", color = JarvisColors.TextDim, fontSize = 11.sp)
            }
            logs.takeLast(6).reversed().forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = entry.text,
                        color = kindColor(entry.kind),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(entry.time, color = JarvisColors.TextDim, fontSize = 9.sp)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("MONITORING EVENTS", color = JarvisColors.TextDim, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                TextButton(onClick = onClear) {
                    Text("CLEAR LOG", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun ActiveAgents(onNavigate: (Screen) -> Unit, onResearch: () -> Unit) {
    GlassPanel(title = "ACTIVE AGENTS", modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AgentCard("Coding Agent", "Project generation", "⌘", Modifier.weight(1f)) { onNavigate(Screen.BUILDER) }
                AgentCard("Research Agent", "AI conversation", "⌕", Modifier.weight(1f)) {
                    onResearch()
                    onNavigate(Screen.MAIN)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AgentCard("Memory Agent", "Saved notes", "▤", Modifier.weight(1f)) { onNavigate(Screen.MEMORY) }
                AgentCard("App Agent", "Installed apps", "▦", Modifier.weight(1f)) { onNavigate(Screen.APPS) }
            }
        }
    }
}

@Composable
private fun AgentCard(title: String, subtitle: String, symbol: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color(0x33091A2C))
            .border(1.dp, JarvisColors.ElectricBlue.copy(alpha = 0.3f), shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(symbol, color = JarvisColors.ElectricBlue, fontSize = 18.sp)
        Text(title, color = JarvisColors.TextPrimary, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text(subtitle, color = JarvisColors.TextDim, fontSize = 9.sp)
    }
}

@Composable
private fun QuickCommands(onNavigate: (Screen) -> Unit, onNewChat: () -> Unit) {
    GlassPanel(title = "QUICK COMMANDS", modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickButton("◉  Start new chat") { onNewChat() }
            QuickButton("⌘  Build an application") { onNavigate(Screen.BUILDER) }
            QuickButton("▦  Open apps") { onNavigate(Screen.APPS) }
            QuickButton("◈  Change colour") { onNavigate(Screen.SETTINGS) }
        }
    }
}

@Composable
private fun QuickButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
    }
}

@Composable
private fun SystemMonitor(status: com.jarvis.ai.SystemStatus) {
    val ramFraction = if (status.ramTotalMb > 0) status.ramUsedMb.toFloat() / status.ramTotalMb else 0f
    val battery = status.batteryPercent
    GlassPanel(title = "SYSTEM MONITOR", modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    status.cpuInfo.ifBlank { "Unavailable" },
                    color = JarvisColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    textAlign = TextAlign.Center
                )
                Text("CPU", color = JarvisColors.TextDim, fontSize = 8.sp)
            }
            RingGauge(
                fraction = ramFraction,
                value = "${(ramFraction * 100).toInt()}%",
                label = "RAM ${status.ramUsedMb}/${status.ramTotalMb} MB",
                modifier = Modifier.weight(1f)
            )
            RingGauge(
                fraction = if (battery >= 0) battery / 100f else 0f,
                value = if (battery >= 0) "$battery%" else "--",
                label = if (status.charging) "CHARGING" else "BATTERY",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun RingGauge(fraction: Float, value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(78.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 6.dp.toPx()
                drawArc(
                    color = JarvisColors.TextDim.copy(alpha = 0.25f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = JarvisColors.ElectricBlue,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Text(
                value,
                color = JarvisColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }
        Text(label, color = JarvisColors.TextDim, fontSize = 8.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MemoryInsights(notes: Int, turns: Int, onNavigate: (Screen) -> Unit) {
    GlassPanel(title = "MEMORY INSIGHTS", modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "$notes saved notes  ·  $turns conversation turns",
                color = JarvisColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
            Text(
                "Notes are used in replies only when relevant. Passwords are never saved.",
                color = JarvisColors.TextDim,
                fontSize = 9.sp
            )
            OutlinedButton(onClick = { onNavigate(Screen.MEMORY) }) {
                Text("OPEN MEMORY", fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun LlmStatus(ui: JarvisUiState, onNavigate: (Screen) -> Unit) {
    GlassPanel(title = "LLM STATUS", modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusLine("Google Gemini", ui.status.geminiStatus)
            StatusLine("Termux bridge", ui.status.termuxStatus)
            StatusLine("Voice engine", ui.status.voiceStatus)
            OutlinedButton(onClick = { onNavigate(Screen.SETTINGS) }, modifier = Modifier.fillMaxWidth()) {
                Text("MANAGE CONNECTION", fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    val good = value.startsWith("Key saved") || value.startsWith("Ready") || value == "Listening" || value == "Speaking"
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = JarvisColors.TextDim, fontSize = 11.sp)
        Text(
            value,
            color = if (good) JarvisColors.Success else JarvisColors.Warning,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun SetupProgress(ui: JarvisUiState) {
    GlassPanel(title = "SETUP PROGRESS", modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SetupRow("Connect Gemini AI", ui.keySaved)
            SetupRow("Voice engine ready", ui.ttsReady)
            SetupRow("Termux bridge", ui.status.termuxStatus.startsWith("Ready"))
            SetupRow("First app built", ui.builderProjects.isNotEmpty())
        }
    }
}

@Composable
private fun SetupRow(label: String, done: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = JarvisColors.TextPrimary, fontSize = 11.sp)
        Text(
            if (done) "DONE" else "PENDING",
            color = if (done) JarvisColors.Success else JarvisColors.Warning,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp
        )
    }
}

/** Bottom dock: TALK and TYPE, as in the web design. Text mode shows the full input bar. */
@Composable
private fun TalkDock(ui: JarvisUiState, viewModel: JarvisViewModel) {
    if (ui.inputMode == InputMode.TEXT) {
        BottomBar(
            mode = ui.inputMode,
            coreState = ui.coreState,
            textDraft = ui.textDraft,
            partialText = ui.partialText,
            speaking = ui.speaking,
            continuous = ui.continuous,
            onModeChange = viewModel::setInputMode,
            onTextChange = viewModel::onTextDraftChanged,
            onSend = viewModel::sendTextCommand,
            onMicPressed = viewModel::onMicPressed,
            onStopSpeaking = viewModel::onStopSpeaking,
            onToggleContinuous = viewModel::toggleContinuous,
            onClearLog = viewModel::clearLog
        )
        return
    }
    val listening = ui.coreState == CoreState.LISTENING
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (ui.partialText.isNotBlank()) {
            Text(
                ui.partialText,
                color = JarvisColors.IceBlue,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = viewModel::onMicPressed,
                modifier = Modifier.weight(1f).height(54.dp),
                border = BorderStroke(1.dp, JarvisColors.ElectricBlue)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (listening) "LISTENING..." else "TALK TO JARVIS",
                        color = JarvisColors.ElectricBlue,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Text(
                        if (listening) "Speak now" else "Tap to speak",
                        color = JarvisColors.TextDim,
                        fontSize = 9.sp
                    )
                }
            }
            OutlinedButton(
                onClick = { viewModel.setInputMode(InputMode.TEXT) },
                modifier = Modifier.height(54.dp)
            ) {
                Text("TYPE", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
            if (ui.speaking) {
                OutlinedButton(
                    onClick = viewModel::onStopSpeaking,
                    modifier = Modifier.height(54.dp),
                    border = BorderStroke(1.dp, JarvisColors.Error)
                ) {
                    Text("STOP", color = JarvisColors.Error, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }
    }
}

private fun kindColor(kind: LogKind): Color = when (kind) {
    LogKind.USER -> JarvisColors.TextPrimary
    LogKind.JARVIS -> JarvisColors.IceBlue
    LogKind.SYSTEM -> JarvisColors.TextDim
    LogKind.PROCESSING -> JarvisColors.Warning
    LogKind.SUCCESS -> JarvisColors.Success
    LogKind.ERROR -> JarvisColors.Error
}
