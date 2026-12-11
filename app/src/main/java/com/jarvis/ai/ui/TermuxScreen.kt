package com.jarvis.ai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.termux.TermuxCheck
import com.jarvis.ai.termux.TermuxScripts
import com.jarvis.ai.ui.panels.GlassPanel
import com.jarvis.ai.ui.theme.JarvisColors

@Composable
fun TermuxScreen(
    check: TermuxCheck,
    onOpenPermissions: () -> Unit,
    onTest: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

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
            Text("TERMUX", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace, fontSize = 16.sp)
            TextButton(onClick = onBack) {
                Text("← BACK", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace)
            }
        }

        GlassPanel(title = "CONNECTION CHECK", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CheckRow(
                    label = "Termux app",
                    ok = check.termuxInstalled,
                    okText = "Installed",
                    badText = "Missing"
                )
                CheckRow(
                    label = "Termux:API (optional)",
                    ok = check.apiInstalled,
                    okText = "Installed",
                    badText = "Not installed"
                )
                CheckRow(
                    label = "Run permission",
                    ok = check.runPermission,
                    okText = "Granted",
                    badText = "Not granted"
                )
            }
        }

        GlassPanel(title = "SETUP", modifier = Modifier.fillMaxWidth()) {
            Text(
                "1. Install Termux from F-Droid (not the Play Store).\n" +
                        "2. Optional: install Termux:API from F-Droid.\n" +
                        "3. Tap OPEN PERMISSIONS and allow \"Run commands in Termux environment\".\n" +
                        "4. Tap COPY SETUP, open Termux, long-press and paste, then press Enter.\n" +
                        "5. Come back here and tap TEST.",
                color = JarvisColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }

        GlassPanel(title = "APPROVED SCRIPTS", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TermuxScripts.ALL.forEach { script ->
                    Text(
                        "${script.title}: ${script.description}",
                        color = JarvisColors.TextDim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }
                Text(
                    "JARVIS only runs these fixed scripts, and only after you confirm.",
                    color = JarvisColors.TextDim,
                    fontSize = 11.sp
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenPermissions) {
                Text("OPEN PERMISSIONS", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
            OutlinedButton(onClick = {
                clipboard.setText(AnnotatedString(TermuxScripts.SETUP_COMMANDS))
                copied = true
            }) {
                Text("COPY SETUP", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
            OutlinedButton(onClick = onTest, enabled = check.ready) {
                Text("TEST", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        }

        if (copied) {
            Text(
                "Setup commands copied. Open Termux, paste them, and press Enter.",
                color = JarvisColors.Success,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun CheckRow(label: String, ok: Boolean, okText: String, badText: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = JarvisColors.TextDim, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        Text(
            if (ok) okText else badText,
            color = if (ok) JarvisColors.Success else JarvisColors.Warning,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp
        )
    }
}
