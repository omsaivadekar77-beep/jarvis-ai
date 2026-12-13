package com.jarvis.ai.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.jarvis.ai.JarvisUiState
import com.jarvis.ai.PendingAction
import com.jarvis.ai.builder.ProjectInfo
import com.jarvis.ai.builder.ProjectKind
import com.jarvis.ai.ui.panels.GlassPanel
import com.jarvis.ai.ui.theme.JarvisColors

@Composable
fun BuilderScreen(
    ui: JarvisUiState,
    onBack: () -> Unit,
    onRequestChange: (String) -> Unit,
    onBuild: () -> Unit,
    onSelectProject: (ProjectInfo) -> Unit,
    onSelectFile: (String) -> Unit,
    onEditorChange: (String) -> Unit,
    onSave: () -> Unit,
    onPreview: () -> Unit,
    onExport: () -> Unit,
    onErrorLogChange: (String) -> Unit,
    onFix: () -> Unit,
    onConfirm: (Boolean) -> Unit,
    onClosePreview: () -> Unit,
    onPreviewError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = JarvisColors.TextPrimary)
    val project = ui.openProject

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
            Text("APP BUILDER", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace, fontSize = 16.sp)
            TextButton(onClick = onBack) {
                Text("← BACK", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace)
            }
        }

        val action = ui.pendingAction
        if (action != null && (action is PendingAction.Preview || action is PendingAction.Export)) {
            ConfirmBar(
                question = action.question,
                onYes = { onConfirm(true) },
                onNo = { onConfirm(false) }
            )
        }

        if (ui.previewOpen && ui.previewPath != null && project != null) {
            GlassPanel(title = "PREVIEW: ${project.name}", modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PreviewWebView(
                        path = ui.previewPath,
                        onError = onPreviewError,
                        modifier = Modifier.fillMaxWidth().height(420.dp)
                    )
                    OutlinedButton(onClick = onClosePreview) {
                        Text("CLOSE PREVIEW", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                }
            }
            return@Column
        }

        GlassPanel(title = "NEW APP", modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ui.builderRequest,
                    onValueChange = onRequestChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Describe the app, e.g. a calculator app") },
                    minLines = 2
                )
                OutlinedButton(
                    onClick = onBuild,
                    enabled = !ui.builderBusy && ui.builderRequest.isNotBlank()
                ) {
                    Text("BUILD", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
                if (ui.builderBusy) {
                    Text("JARVIS is working...", color = JarvisColors.Warning, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        }

        GlassPanel(title = "PROJECTS", modifier = Modifier.fillMaxWidth()) {
            if (ui.builderProjects.isEmpty()) {
                Text(
                    "No projects yet. Describe an app above, or say \"create a calculator app\".",
                    color = JarvisColors.TextDim,
                    fontSize = 12.sp
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ui.builderProjects.forEach { p ->
                        val selected = project?.id == p.id
                        Text(
                            text = (if (selected) "● " else "○ ") + p.name + "  ·  " + p.kind.label,
                            color = if (selected) JarvisColors.ElectricBlue else JarvisColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().clickable { onSelectProject(p) }.padding(vertical = 6.dp)
                        )
                    }
                }
            }
        }

        if (project != null) {
            GlassPanel(title = "PROJECT: ${project.name}", modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(project.description, color = JarvisColors.TextPrimary, fontSize = 12.sp)
                    Text("Type: ${project.kind.label}", color = JarvisColors.TextDim, fontSize = 11.sp)
                    Text(
                        "Status: ${ui.builderStatus.ifBlank { "Generated, not compiled or run yet." }}",
                        color = JarvisColors.Warning,
                        fontSize = 11.sp
                    )
                    if (project.buildInstructions.isNotBlank()) {
                        Text("Build instructions:", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        Text(project.buildInstructions, color = JarvisColors.TextDim, fontSize = 11.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onPreview,
                            enabled = project.kind == ProjectKind.WEB && !ui.builderBusy
                        ) {
                            Text("RUN PREVIEW", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = onExport) {
                            Text("EXPORT ZIP", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                    }
                }
            }

            GlassPanel(title = "FILES", modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    project.files.forEach { path ->
                        val selected = path == ui.openFile
                        Text(
                            text = (if (selected) "● " else "○ ") + path,
                            color = if (selected) JarvisColors.ElectricBlue else JarvisColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().clickable { onSelectFile(path) }.padding(vertical = 4.dp)
                        )
                    }
                }
            }

            GlassPanel(title = "EDITOR: ${ui.openFile ?: ""}", modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ui.editorText,
                        onValueChange = onEditorChange,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
                        textStyle = mono,
                        minLines = 8
                    )
                    OutlinedButton(onClick = onSave, enabled = ui.openFile != null) {
                        Text("SAVE FILE", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                }
            }

            GlassPanel(title = "ERROR LOG", modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste a build error or a preview error here. JARVIS will find the cause and fix the files.",
                        color = JarvisColors.TextDim,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = ui.errorLog,
                        onValueChange = onErrorLogChange,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = mono,
                        minLines = 4,
                        placeholder = { Text("e: MainActivity.kt:12 Unresolved reference ...") }
                    )
                    OutlinedButton(
                        onClick = onFix,
                        enabled = !ui.builderBusy && ui.errorLog.isNotBlank()
                    ) {
                        Text("FIX WITH JARVIS", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

/** Shows a generated web app inside JARVIS. Only opened after the user confirms. */
@Composable
private fun PreviewWebView(
    path: String,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.allowFileAccess = true
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        if (request?.isForMainFrame == true) {
                            onError(error?.description?.toString() ?: "The preview failed to load.")
                        }
                    }
                }
                loadUrl("file://$path")
            }
        }
    )
}
