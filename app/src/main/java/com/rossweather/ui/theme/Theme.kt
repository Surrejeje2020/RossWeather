package com.rossweather.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rossweather.R

/** Token del tema Yaru scuro (stile Ubuntu 26.04), dai valori del mockup. */
object Yaru {
    val Background = Color(0xFF1F1F1F)
    val Surface = Color(0xFF2B2B2B)
    val Border = Color(0xFF3A3A3A)
    val Text = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB8B8B8)
    val Accent = Color(0xFFE95420)
    /** Accento leggibile come testo su sfondo scuro. */
    val AccentText = Color(0xFFFF7A4D)
    /** Pulsanti pieni con testo bianco (contrasto sufficiente). */
    val AccentButton = Color(0xFFC7400F)
}

val UbuntuSans = FontFamily(
    Font(R.font.ubuntu_sans_regular, FontWeight.Normal),
    Font(R.font.ubuntu_sans_medium, FontWeight.Medium),
    Font(R.font.ubuntu_sans_bold, FontWeight.Bold),
)

private val base = TextStyle(fontFamily = UbuntuSans, color = Yaru.Text)

private val typography = Typography(
    displayLarge = base.copy(fontSize = 68.sp, lineHeight = 72.sp, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp),
    titleLarge = base.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium),
    titleMedium = base.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
    bodyLarge = base.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    bodyMedium = base.copy(fontSize = 14.sp),
    bodySmall = base.copy(fontSize = 13.sp, color = Yaru.TextSecondary),
    labelMedium = base.copy(fontSize = 12.sp, color = Yaru.TextSecondary),
    labelSmall = base.copy(fontSize = 12.sp),
)

private val colors = darkColorScheme(
    primary = Yaru.Accent,
    onPrimary = Color.White,
    secondary = Yaru.AccentText,
    background = Yaru.Background,
    onBackground = Yaru.Text,
    surface = Yaru.Surface,
    onSurface = Yaru.Text,
    surfaceVariant = Yaru.Surface,
    onSurfaceVariant = Yaru.TextSecondary,
    surfaceContainer = Yaru.Surface,
    outline = Yaru.Border,
    outlineVariant = Yaru.Border,
)

/** Per ora solo tema scuro, come nel mockup; il tema chiaro è tra gli extra. */
@Composable
fun RossWeatherTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
