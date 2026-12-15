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

/** Colours from the original JARVIS web design. */
object JarvisColors {
    /** Main accent. Changed by the colour setting; applied at app start. */
    var ElectricBlue = Color(0xFF27D9F3)
    val DeepBlue = Color(0xFF0B2034)
    val IceBlue = Color(0xFF70E7FF)
    val Background = Color(0xFF06111F)
    val Panel = Color(0x99091A2C)
    val TextPrimary = Color(0xFFE4F5FF)
    val TextDim = Color(0xFF7998AD)
    val Success = Color(0xFF46E0B0)
    val Warning = Color(0xFFF0BE69)
    val Error = Color(0xFFFF7588)

    val ACCENTS: List<Pair<String, Color>> = listOf(
        "Cyan" to Color(0xFF27D9F3),
        "Blue" to Color(0xFF69A9FF),
        "Violet" to Color(0xFFA68CFF),
        "Green" to Color(0xFF46E0B0),
        "Amber" to Color(0xFFF0BE69)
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
