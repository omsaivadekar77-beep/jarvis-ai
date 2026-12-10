package com.jarvis.ai.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.ai.apps.AppInfo
import com.jarvis.ai.ui.theme.JarvisColors

@Composable
fun AppsScreen(
    apps: List<AppInfo>,
    search: String,
    onSearch: (String) -> Unit,
    onLaunch: (AppInfo) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filtered = remember(apps, search) {
        apps.filter { it.label.contains(search.trim(), ignoreCase = true) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "APPS (${apps.size})",
                color = JarvisColors.ElectricBlue,
                fontFamily = FontFamily.Monospace,
                fontSize = 16.sp
            )
            TextButton(onClick = onBack) {
                Text("← BACK", color = JarvisColors.ElectricBlue, fontFamily = FontFamily.Monospace)
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = onSearch,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Search apps") },
            singleLine = true
        )

        if (apps.isEmpty()) {
            Text(
                "Loading apps...",
                color = JarvisColors.TextDim,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 12.dp)
            )
        }

        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            items(filtered, key = { it.packageName }) { app ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onLaunch(app) }
                        .padding(vertical = 10.dp)
                ) {
                    Text(
                        app.label,
                        color = JarvisColors.TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp
                    )
                    Text(
                        app.packageName,
                        color = JarvisColors.TextDim,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

/** Shown when JARVIS needs a yes/no before opening a sensitive app. */
@Composable
fun ConfirmBar(
    appLabel: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Open $appLabel?",
            color = JarvisColors.Warning,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onYes) {
                Text("CONFIRM", color = JarvisColors.Success, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
            OutlinedButton(onClick = onNo) {
                Text("CANCEL", color = JarvisColors.Error, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        }
    }
}
