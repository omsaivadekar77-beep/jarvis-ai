package com.jarvis.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.JarvisViewModel
import com.jarvis.ai.ui.panels.CommandLogPanel
import com.jarvis.ai.ui.panels.SystemStatusPanel
import com.jarvis.ai.ui.theme.JarvisColors

@Composable
fun JarvisScreen(viewModel: JarvisViewModel) {
    val ui by viewModel.state.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(JarvisColors.DeepBlue.copy(alpha = 0.25f), JarvisColors.Background, JarvisColors.Background)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(12.dp)
        ) {
            Header(online = true)

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val wide = maxWidth >= 720.dp
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CommandLogPanel(
                            logs = ui.logs,
                            modifier = Modifier.weight(1f).fillMaxSize()
                        )
                        JarvisCore(
                            state = ui.coreState,
                            modifier = Modifier.weight(1.4f).fillMaxSize()
                        )
                        SystemStatusPanel(
                            status = ui.status,
                            modifier = Modifier.weight(1f).fillMaxSize()
                        )
                    }
                } else {
                    CompactLayout(ui.logs, ui.coreState, ui.status)
                }
            }

            BottomBar(
                mode = ui.inputMode,
                coreState = ui.coreState,
                textDraft = ui.textDraft,
                onModeChange = viewModel::setInputMode,
                onTextChange = viewModel::onTextDraftChanged,
                onSend = viewModel::sendTextCommand,
                onMicPressed = viewModel::onMicPressed,
                onClearLog = viewModel::clearLog
            )
        }
    }
}

/** Small-screen layout: the core stays visible, log and status become tabs. */
@Composable
private fun CompactLayout(
    logs: List<com.jarvis.ai.LogEntry>,
    coreState: com.jarvis.ai.CoreState,
    status: com.jarvis.ai.SystemStatus
) {
    var tab by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        JarvisCore(
            state = coreState,
            modifier = Modifier.fillMaxWidth().height(240.dp)
        )
        TabRow(
            selectedTabIndex = tab,
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = JarvisColors.ElectricBlue
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }) {
                Text("COMMAND LOG", fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
            }
            Tab(selected = tab == 1, onClick = { tab = 1 }) {
                Text("SYSTEM", fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
            if (tab == 0) {
                CommandLogPanel(logs = logs, modifier = Modifier.fillMaxSize())
            } else {
                SystemStatusPanel(status = status, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun Header(online: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "J.A.R.V.I.S.",
            color = JarvisColors.ElectricBlue,
            fontFamily = FontFamily.Monospace,
            fontSize = 20.sp,
            letterSpacing = 4.sp
        )
        Text(
            text = if (online) "● ONLINE" else "● OFFLINE",
            color = if (online) JarvisColors.Success else JarvisColors.Error,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp
        )
    }
}

