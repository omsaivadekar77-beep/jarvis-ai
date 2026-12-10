package com.jarvis.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.CoreState
import com.jarvis.ai.InputMode
import com.jarvis.ai.ui.theme.JarvisColors

@Composable
fun BottomBar(
    mode: InputMode,
    coreState: CoreState,
    textDraft: String,
    partialText: String,
    speaking: Boolean,
    continuous: Boolean,
    onModeChange: (InputMode) -> Unit,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onMicPressed: () -> Unit,
    onStopSpeaking: () -> Unit,
    onToggleContinuous: () -> Unit,
    onClearLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (partialText.isNotBlank()) {
            Text(
                text = partialText,
                color = JarvisColors.IceBlue,
                fontFamily = FontFamily.Monospace,
                fontStyle = FontStyle.Italic,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (mode == InputMode.VOICE) {
            MicButton(active = coreState == CoreState.LISTENING, onClick = onMicPressed)
            Text(
                text = when (coreState) {
                    CoreState.LISTENING -> "LISTENING..."
                    CoreState.PROCESSING -> "THINKING..."
                    CoreState.SPEAKING -> "SPEAKING"
                    CoreState.IDLE -> "TAP TO SPEAK"
                },
                color = JarvisColors.TextDim,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = onTextChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Command JARVIS...", color = JarvisColors.TextDim) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedButton(
                    onClick = onSend,
                    border = BorderStroke(1.dp, JarvisColors.ElectricBlue)
                ) {
                    Text("SEND", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onClearLog) {
                Text("CLEAR", color = JarvisColors.TextDim, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
            if (mode == InputMode.VOICE) {
                OutlinedButton(
                    onClick = onToggleContinuous,
                    border = BorderStroke(
                        1.dp,
                        if (continuous) JarvisColors.Success else JarvisColors.TextDim
                    )
                ) {
                    Text(
                        text = if (continuous) "CONVO ON" else "CONVO OFF",
                        color = if (continuous) JarvisColors.Success else JarvisColors.TextDim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }
            if (speaking) {
                OutlinedButton(
                    onClick = onStopSpeaking,
                    border = BorderStroke(1.dp, JarvisColors.Error)
                ) {
                    Text("STOP", color = JarvisColors.Error, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
            OutlinedButton(
                onClick = {
                    onModeChange(if (mode == InputMode.VOICE) InputMode.TEXT else InputMode.VOICE)
                },
                border = BorderStroke(1.dp, JarvisColors.ElectricBlue.copy(alpha = 0.6f))
            ) {
                Text(
                    text = if (mode == InputMode.VOICE) "TEXT" else "VOICE",
                    color = JarvisColors.ElectricBlue,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun MicButton(active: Boolean, onClick: () -> Unit) {
    val ring: Color = if (active) JarvisColors.IceBlue else JarvisColors.ElectricBlue
    Box(
        modifier = Modifier
            .size(84.dp)
            .shadow(if (active) 24.dp else 12.dp, CircleShape, ambientColor = ring, spotColor = ring)
            .clip(CircleShape)
            .background(JarvisColors.Background)
            .border(2.dp, ring, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Mic,
            contentDescription = "Speak to JARVIS",
            tint = ring,
            modifier = Modifier.size(36.dp)
        )
    }
}
