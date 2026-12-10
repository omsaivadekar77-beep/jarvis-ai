package com.jarvis.ai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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

@Composable
fun SettingsScreen(
    ui: JarvisUiState,
    onKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onSave: () -> Unit,
    onRemoveKey: () -> Unit,
    onTest: () -> Unit,
    onClearMemory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "SETTINGS",
                color = JarvisColors.ElectricBlue,
                fontFamily = FontFamily.Monospace,
                fontSize = 16.sp
            )
            TextButton(onClick = onBack) {
                Text("← BACK", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace)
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
                    OutlinedButton(onClick = onSave) {
                        Text("SAVE", fontFamily = FontFamily.Monospace)
                    }
                    OutlinedButton(onClick = onTest, enabled = ui.keySaved && !ui.busy) {
                        Text("TEST", fontFamily = FontFamily.Monospace)
                    }
                    TextButton(onClick = onRemoveKey, enabled = ui.keySaved) {
                        Text("REMOVE KEY", fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        GlassPanel(title = "MEMORY", modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onClearMemory) {
                Text("CLEAR CONVERSATION MEMORY", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            }
        }
    }
}
