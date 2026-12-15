package com.jarvis.ai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.JarvisViewModel
import com.jarvis.ai.Screen
import com.jarvis.ai.ui.dashboard.DashboardScreen
import com.jarvis.ai.ui.theme.JarvisColors
import kotlinx.coroutines.launch

@Composable
fun JarvisScreen(viewModel: JarvisViewModel) {
    val ui by viewModel.state.collectAsState()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    fun navigate(target: Screen) {
        scope.launch { drawerState.close() }
        when (target) {
            Screen.APPS -> viewModel.showApps()
            Screen.BUILDER -> viewModel.showBuilder()
            Screen.TERMUX -> viewModel.showTermux()
            Screen.MEMORY -> viewModel.openMemory()
            else -> viewModel.setScreen(target)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            DrawerContent(current = ui.screen, onSelect = { navigate(it) })
        }
    ) {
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
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                TopBar(
                    title = screenTitle(ui.screen),
                    onMenu = { scope.launch { drawerState.open() } }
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

                    Screen.MAIN -> DashboardScreen(
                        ui = ui,
                        viewModel = viewModel,
                        onNavigate = { navigate(it) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun screenTitle(screen: Screen): String = when (screen) {
    Screen.MAIN -> "Command Centre"
    Screen.SETTINGS -> "Settings"
    Screen.APPS -> "Apps"
    Screen.TERMUX -> "Termux"
    Screen.BUILDER -> "App Builder"
    Screen.MEMORY -> "Memory"
}

@Composable
private fun TopBar(title: String, onMenu: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onMenu) {
                Text("☰", color = JarvisColors.ElectricBlue, fontSize = 20.sp)
            }
            Column {
                Text(
                    "J.A.R.V.I.S.",
                    color = JarvisColors.ElectricBlue,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    letterSpacing = 3.sp
                )
                Text(
                    "JARVIS SYSTEM / ${title.uppercase()}",
                    color = JarvisColors.TextDim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }
        }
        Text("● ONLINE", color = JarvisColors.Success, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
    }
}

@Composable
private fun DrawerContent(current: Screen, onSelect: (Screen) -> Unit) {
    ModalDrawerSheet(drawerContainerColor = JarvisColors.Background) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text(
                "J.A.R.V.I.S.",
                color = JarvisColors.ElectricBlue,
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
                letterSpacing = 3.sp
            )
            Text("PERSONAL AI INTERFACE", color = JarvisColors.TextDim, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
            Spacer(Modifier.height(24.dp))
            listOf(
                Screen.MAIN to "⌂   Command Centre",
                Screen.BUILDER to "⌘   App Builder",
                Screen.APPS to "▦   Apps",
                Screen.MEMORY to "▤   Memory",
                Screen.TERMUX to "▣   Termux",
                Screen.SETTINGS to "⚙   Settings"
            ).forEach { (screen, label) ->
                TextButton(onClick = { onSelect(screen) }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        label,
                        color = if (current == screen) JarvisColors.IceBlue else JarvisColors.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Text("JARVIS SYSTEMS  ·  V1.2.0", color = JarvisColors.TextDim, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
        }
    }
}
