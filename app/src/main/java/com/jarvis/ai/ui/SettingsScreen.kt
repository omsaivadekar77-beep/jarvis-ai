package com.jarvis.ai.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.JarvisUiState
import com.jarvis.ai.ui.panels.GlassPanel
import com.jarvis.ai.ui.theme.JarvisColors

private val LANGUAGE_OPTIONS = listOf(
    "en-IN" to "English (India)",
    "en-US" to "English (US)",
    "hi-IN" to "Hindi",
    "mr-IN" to "Marathi"
)

@Composable
fun SettingsScreen(
    ui: JarvisUiState,
    onKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onSave: () -> Unit,
    onRemoveKey: () -> Unit,
    onTest: () -> Unit,
    onVoiceSelect: (String) -> Unit,
    onRateChange: (Float) -> Unit,
    onLanguageSelect: (String) -> Unit,
    onTestVoice: () -> Unit,
    onRememberChange: (Boolean) -> Unit,
    onUseNotesChange: (Boolean) -> Unit,
    onAccentSelect: (Int) -> Unit,
    onOpenMemory: () -> Unit,
    onOpenTermux: () -> Unit,
    onOpenPermissions: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SETTINGS", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace, fontSize = 16.sp)
            TextButton(onClick = onBack) {
                Text("← BACK", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace)
            }
        }

        GlassPanel(title = "VOICE", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (ui.ttsReady) "Voice engine ready" else "Voice engine starting...",
                    color = if (ui.ttsReady) JarvisColors.Success else JarvisColors.Warning,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
                Text(
                    "Choose a voice. Android does not label voices by gender, so pick the one you like best.",
                    color = JarvisColors.TextDim,
                    fontSize = 11.sp
                )
                if (ui.voices.isEmpty()) {
                    Text(
                        "No voices found. Install one in Android Settings > General management > Text-to-speech output.",
                        color = JarvisColors.Warning,
                        fontSize = 11.sp
                    )
                } else {
                    Box(modifier = Modifier.fillMaxWidth().height(200.dp)) {
                        LazyColumn {
                            items(ui.voices) { name ->
                                val selected = name == ui.voiceName
                                Text(
                                    text = (if (selected) "● " else "○ ") + name,
                                    color = if (selected) JarvisColors.ElectricBlue else JarvisColors.TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    modifier = Modifier.fillMaxWidth().clickable { onVoiceSelect(name) }.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
                Text(
                    "Speaking speed: ${"%.2f".format(ui.speechRate)}x",
                    color = JarvisColors.TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
                Slider(
                    value = ui.speechRate,
                    onValueChange = onRateChange,
                    valueRange = 0.7f..1.4f,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Listening language", color = JarvisColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                LANGUAGE_OPTIONS.forEach { (tag, label) ->
                    val selected = tag == ui.sttLanguage
                    TextButton(onClick = { onLanguageSelect(tag) }) {
                        Text(
                            text = (if (selected) "● " else "○ ") + label,
                            color = if (selected) JarvisColors.ElectricBlue else JarvisColors.TextDim,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
                OutlinedButton(onClick = onTestVoice, enabled = ui.ttsReady) {
                    Text("TEST VOICE", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
            }
        }

        GlassPanel(title = "GEMINI CONNECTION", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (ui.keySaved) "Key saved: ${ui.keyHint}" else "No key saved",
                    color = if (ui.keySaved) JarvisColors.Success else JarvisColors.Warning,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = ui.keyDraft,
                    onValueChange = onKeyChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("New Gemini API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                OutlinedTextField(
                    value = ui.modelDraft,
                    onValueChange = onModelChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Model name") },
                    singleLine = true
                )
                Text(
                    "Get a free key at aistudio.google.com/apikey. The key is stored only on this phone.",
                    color = JarvisColors.TextDim,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onSave) { Text("SAVE", fontFamily = FontFamily.Monospace) }
                    OutlinedButton(onClick = onTest, enabled = ui.keySaved && !ui.busy) {
                        Text("TEST", fontFamily = FontFamily.Monospace)
                    }
                    TextButton(onClick = onRemoveKey, enabled = ui.keySaved) {
                        Text("REMOVE KEY", fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        GlassPanel(title = "MEMORY AND PRIVACY", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Remember conversation", color = JarvisColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    Switch(checked = ui.rememberConversation, onCheckedChange = onRememberChange)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Use saved notes", color = JarvisColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    Switch(checked = ui.useNotes, onCheckedChange = onUseNotesChange)
                }
                OutlinedButton(onClick = onOpenMemory) {
                    Text("OPEN MEMORY MANAGER (${ui.notes.size} notes)", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }

        GlassPanel(title = "HOLOGRAPHIC THEME", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                JarvisColors.ACCENTS.forEachIndexed { index, (name, color) ->
                    val selected = index == ui.accentIndex
                    TextButton(onClick = { onAccentSelect(index) }) {
                        Text(
                            text = (if (selected) "● " else "○ ") + name,
                            color = color,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
                Text(
                    "Restart JARVIS to apply a new colour.",
                    color = JarvisColors.TextDim,
                    fontSize = 11.sp
                )
            }
        }

        GlassPanel(title = "PERMISSIONS AND CONNECTIONS", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenPermissions) {
                    Text("OPEN APP PERMISSIONS (MICROPHONE, TERMUX)", fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                }
                OutlinedButton(onClick = onOpenTermux) {
                    Text("OPEN TERMUX SETUP", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }

        GlassPanel(title = "ABOUT JARVIS", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("JARVIS AI · version 1.2.0", color = JarvisColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                Text(
                    "JARVIS asks before opening banking or payment apps, running Termux scripts, " +
                            "previewing a generated app, or exporting a project.",
                    color = JarvisColors.TextDim,
                    fontSize = 11.sp
                )
                Text(
                    "Your Gemini key and saved notes stay on this phone. They are never written into the app file.",
                    color = JarvisColors.TextDim,
                    fontSize = 11.sp
                )
            }
        }
    }
}
