package com.jarvis.ai.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jarvis.ai.ui.panels.GlassPanel
import com.jarvis.ai.ui.theme.JarvisColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Live clock, full date and a greeting. Updates every second using the phone's clock and time zone. */
@Composable
fun HomePanel(ownerName: String, modifier: Modifier = Modifier) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000L)
        }
    }

    val locale = Locale.getDefault()
    val time = SimpleDateFormat("hh:mm:ss a", locale).format(now)
    val date = SimpleDateFormat("EEEE, d MMMM yyyy", locale).format(now)
    val hour = Calendar.getInstance().apply { setTime(now) }.get(Calendar.HOUR_OF_DAY)

    GlassPanel(title = "HOME", modifier = modifier) {
        Column {
            Text(
                text = HomeGreeting.forHour(hour, ownerName),
                color = JarvisColors.TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp
            )
            Text(
                text = time,
                color = JarvisColors.ElectricBlue,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp
            )
            Text(
                text = date,
                color = JarvisColors.TextDim,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }
    }
}
