package com.jarvis.ai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.JarvisUiState
import com.jarvis.ai.memory.MemoryNote
import com.jarvis.ai.ui.panels.GlassPanel
import com.jarvis.ai.ui.theme.JarvisColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryScreen(
    ui: JarvisUiState,
    onBack: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSaveNote: () -> Unit,
    onDeleteNote: (Long) -> Unit,
    onRememberChange: (Boolean) -> Unit,
    onUseNotesChange: (Boolean) -> Unit,
    onClearConversation: () -> Unit,
    onClearAll: () -> Unit,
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
            Text("MEMORY", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace, fontSize = 16.sp)
            TextButton(onClick = onBack) {
                Text("← SETTINGS", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace)
            }
        }

        GlassPanel(title = "PRIVACY", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwitchRow("Remember conversation between sessions", ui.rememberConversation, onRememberChange)
                SwitchRow("Use saved notes in replies", ui.useNotes, onUseNotesChange)
                Text(
                    "Passwords and API keys are never saved. Turning off conversation memory deletes the saved transcript.",
                    color = JarvisColors.TextDim,
                    fontSize = 11.sp
                )
            }
        }

        GlassPanel(title = "SAVED NOTES (${ui.notes.size})", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = ui.memoryDraft,
                    onValueChange = onDraftChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Add a note JARVIS should remember") },
                    minLines = 2
                )
                OutlinedButton(onClick = onSaveNote, enabled = ui.memoryDraft.isNotBlank()) {
                    Text("SAVE NOTE", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                if (ui.notes.isEmpty()) {
                    Text(
                        "Nothing saved yet. Say \"Jarvis, remember that my exam is on Monday\".",
                        color = JarvisColors.TextDim,
                        fontSize = 11.sp
                    )
                }
                ui.notes.forEach { note -> NoteRow(note, onDelete = { onDeleteNote(note.id) }) }
            }
        }

        GlassPanel(title = "CONVERSATION (${ui.transcriptView.size})", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ui.transcriptView.isEmpty()) {
                    Text("No conversation saved yet.", color = JarvisColors.TextDim, fontSize = 12.sp)
                }
                ui.transcriptView.takeLast(50).forEach { turn ->
                    val isUser = turn.role == "user"
                    Text(
                        text = (if (isUser) "You: " else "JARVIS: ") + turn.text,
                        color = if (isUser) JarvisColors.TextPrimary else JarvisColors.IceBlue,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }
                OutlinedButton(onClick = onClearConversation) {
                    Text("CLEAR CONVERSATION", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }

        GlassPanel(title = "DANGER ZONE", modifier = Modifier.fillMaxWidth()) {
            var confirming by remember { mutableStateOf(false) }
            if (!confirming) {
                OutlinedButton(onClick = { confirming = true }) {
                    Text("CLEAR ALL MEMORY", color = JarvisColors.Error, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Delete every note and the saved conversation? This cannot be undone.",
                        color = JarvisColors.Warning,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            onClearAll()
                            confirming = false
                        }) {
                            Text("YES, DELETE", color = JarvisColors.Error, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                        TextButton(onClick = { confirming = false }) {
                            Text("CANCEL", color = JarvisColors.TextDim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteRow(note: MemoryNote, onDelete: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(note.text, color = JarvisColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            Text(
                SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(note.createdAt)),
                color = JarvisColors.TextDim,
                fontSize = 10.sp
            )
        }
        TextButton(onClick = onDelete) {
            Text("DELETE", color = JarvisColors.Error, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = JarvisColors.TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
