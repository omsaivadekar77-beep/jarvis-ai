package com.jarvis.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object JarvisColors {
    /** Main accent. Changed by the colour setting; applied at app start. */
    var ElectricBlue = Color(0xFF00BFFF)
    val DeepBlue = Color(0xFF0A3D62)
    val IceBlue = Color(0xFF7FDBFF)
    val Background = Color(0xFF050A14)
    val Panel = Color(0x660A1A2F)
    val TextPrimary = Color(0xFFD8F3FF)
    val TextDim = Color(0xFF6E8CA3)
    val Success = Color(0xFF3DFFB0)
    val Warning = Color(0xFFFFC857)
    val Error = Color(0xFFFF5A6E)

    val ACCENTS: List<Pair<String, Color>> = listOf(
        "Electric blue" to Color(0xFF00BFFF),
        "Emerald" to Color(0xFF3DFFB0),
        "Amber" to Color(0xFFFFC857),
        "Crimson" to Color(0xFFFF5A6E),
        "Violet" to Color(0xFFB388FF)
    )

    fun applyAccent(index: Int) {
        ElectricBlue = ACCENTS.getOrElse(index) { ACCENTS[0] }.second
    }
}

private val JarvisTypography = Typography(
    bodyMedium = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 20.sp, fontWeight = FontWeight.Bold)
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = JarvisColors.ElectricBlue,
            onPrimary = JarvisColors.Background,
            secondary = JarvisColors.IceBlue,
            background = JarvisColors.Background,
            onBackground = JarvisColors.TextPrimary,
            surface = JarvisColors.Panel,
            onSurface = JarvisColors.TextPrimary,
            error = JarvisColors.Error
        ),
        typography = JarvisTypography,
        content = content
    )
}
