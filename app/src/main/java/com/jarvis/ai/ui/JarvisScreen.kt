package com.jarvis.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.CoreState
import com.jarvis.ai.JarvisProfile
import com.jarvis.ai.JarvisViewModel
import com.jarvis.ai.LogEntry
import com.jarvis.ai.PendingAction
import com.jarvis.ai.Screen
import com.jarvis.ai.SystemStatus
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
            Header(
                screen = ui.screen,
                onApps = { if (ui.screen == Screen.APPS) viewModel.setScreen(Screen.MAIN) else viewModel.showApps() },
                onBuilder = { if (ui.screen == Screen.BUILDER) viewModel.setScreen(Screen.MAIN) else viewModel.showBuilder() },
                onTermux = { if (ui.screen == Screen.TERMUX) viewModel.setScreen(Screen.MAIN) else viewModel.showTermux() },
                onSettings = {
                    viewModel.setScreen(if (ui.screen == Screen.SETTINGS) Screen.MAIN else Screen.SETTINGS)
                }
            )

            when (ui.screen) {
                Screen.SETTINGS -> SettingsScreen(
                    ui = ui,
                    onKeyChange = viewModel::onKeyDraftChanged,
                    onModelChange = viewModel::onModelDraftChanged,
                    onSave = viewModel::saveSettings,
                    onRemoveKey = viewModel::removeKey,
                    onTest = viewModel::testConnection,
                    onVoiceSelect = viewModel::selectVoice,
                    onRateChange = viewModel::setSpeechRate,
                    onLanguageSelect = viewModel::selectSttLanguage,
                    onTestVoice = viewModel::testVoice,
                    onRememberChange = viewModel::setRememberConversation,
                    onUseNotesChange = viewModel::setUseNotes,
                    onAccentSelect = viewModel::setAccent,
                    onOpenMemory = viewModel::openMemory,
                    onOpenTermux = viewModel::showTermux,
                    onOpenPermissions = viewModel::openAppPermissionSettings,
                    onBack = { viewModel.setScreen(Screen.MAIN) },
                    modifier = Modifier.weight(1f)
                )

                Screen.MEMORY -> MemoryScreen(
                    ui = ui,
                    onBack = { viewModel.setScreen(Screen.SETTINGS) },
                    onDraftChange = viewModel::onMemoryDraftChanged,
                    onSaveNote = viewModel::saveMemoryDraft,
                    onDeleteNote = viewModel::deleteNote,
                    onRememberChange = viewModel::setRememberConversation,
                    onUseNotesChange = viewModel::setUseNotes,
                    onClearConversation = viewModel::clearConversation,
                    onClearAll = viewModel::clearAllMemory,
                    modifier = Modifier.weight(1f)
                )

                Screen.APPS -> AppsScreen(
                    apps = ui.apps,
                    search = ui.appSearch,
                    onSearch = viewModel::setAppSearch,
                    onLaunch = viewModel::launchFromList,
                    onBack = { viewModel.setScreen(Screen.MAIN) },
                    modifier = Modifier.weight(1f)
                )

                Screen.TERMUX -> TermuxScreen(
                    check = ui.termuxCheck,
                    onOpenPermissions = viewModel::openAppPermissionSettings,
                    onTest = viewModel::testTermux,
                    onBack = { viewModel.setScreen(Screen.MAIN) },
                    modifier = Modifier.weight(1f)
                )

                Screen.BUILDER -> BuilderScreen(
                    ui = ui,
                    onBack = { viewModel.setScreen(Screen.MAIN) },
                    onRequestChange = viewModel::setBuilderRequest,
                    onBuild = viewModel::buildApp,
                    onSelectProject = viewModel::openProject,
                    onSelectFile = viewModel::selectFile,
                    onEditorChange = viewModel::onEditorChange,
                    onSave = viewModel::saveFile,
                    onPreview = viewModel::requestPreview,
                    onExport = viewModel::requestExport,
                    onErrorLogChange = viewModel::onErrorLogChange,
                    onFix = viewModel::fixWithJarvis,
                    onConfirm = viewModel::confirmPending,
                    onClosePreview = viewModel::closePreview,
                    onPreviewError = viewModel::onPreviewError,
                    modifier = Modifier.weight(1f)
                )

                Screen.MAIN -> {
                    HomePanel(
                        ownerName = JarvisProfile.OWNER_NAME,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        val wide = maxWidth >= 720.dp
                        if (wide) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CommandLogPanel(logs = ui.logs, modifier = Modifier.weight(1f).fillMaxSize())
                                JarvisCore(state = ui.coreState, modifier = Modifier.weight(1.4f).fillMaxSize())
                                SystemStatusPanel(status = ui.status, modifier = Modifier.weight(1f).fillMaxSize())
                            }
                        } else {
                            CompactLayout(ui.logs, ui.coreState, ui.status)
                        }
                    }

                    ui.pendingAction?.let { action: PendingAction ->
                        ConfirmBar(
                            question = action.question,
                            onYes = { viewModel.confirmPending(true) },
                            onNo = { viewModel.confirmPending(false) }
                        )
                    }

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
                }
            }
        }
    }
}

/** Small-screen layout: the core stays visible, log and status become tabs. */
@Composable
private fun CompactLayout(logs: List<LogEntry>, coreState: CoreState, status: SystemStatus) {
    var tab by remember { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        JarvisCore(state = coreState, modifier = Modifier.fillMaxWidth().height(240.dp))
        TabRow(
            selectedTabIndex = tab,
            containerColor = Color.Transparent,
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
private fun Header(
    screen: Screen,
    onApps: () -> Unit,
    onBuilder: () -> Unit,
    onTermux: () -> Unit,
    onSettings: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "J.A.R.V.I.S.",
                color = JarvisColors.ElectricBlue,
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
                letterSpacing = 3.sp
            )
            Text(text = "● ONLINE", color = JarvisColors.Success, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavButton("APPS", active = screen == Screen.APPS, onClick = onApps)
            NavButton("BUILDER", active = screen == Screen.BUILDER, onClick = onBuilder)
            NavButton("TERMUX", active = screen == Screen.TERMUX, onClick = onTermux)
            NavButton(
                "SETTINGS",
                active = screen == Screen.SETTINGS || screen == Screen.MEMORY,
                onClick = onSettings
            )
        }
    }
}

@Composable
private fun NavButton(label: String, active: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            label,
            color = if (active) JarvisColors.IceBlue else JarvisColors.ElectricBlue,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp
        )
    }
}
