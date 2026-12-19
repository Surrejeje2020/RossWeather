package com.rossweather.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rossweather.R

/** Colori di un tema Yaru (stile Ubuntu 26.04). */
@Immutable
data class YaruPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val border: Color,
    val text: Color,
    val textSecondary: Color,
    val accent: Color,
    /** Accento leggibile come testo sullo sfondo del tema. */
    val accentText: Color,
    /** Pulsanti pieni: con [onAccent] il contrasto è sufficiente in entrambi i temi. */
    val accentButton: Color,
    val onAccent: Color,
)

/** Scuro: valori del mockup. */
val YaruDark = YaruPalette(
    isDark = true,
    background = Color(0xFF1F1F1F),
    surface = Color(0xFF2B2B2B),
    border = Color(0xFF3A3A3A),
    text = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB8B8B8),
    accent = Color(0xFFE95420),
    accentText = Color(0xFFFF7A4D),
    accentButton = Color(0xFFC7400F),
    onAccent = Color(0xFFFFFFFF),
)

/** Chiaro: grigi di Yaru light; testo secondario e accento scuriti per il contrasto (≥ 4,5:1 sul bianco). */
val YaruLight = YaruPalette(
    isDark = false,
    background = Color(0xFFF6F6F6),
    surface = Color(0xFFFFFFFF),
    border = Color(0xFFDEDEDE),
    text = Color(0xFF262626),
    textSecondary = Color(0xFF666666),
    accent = Color(0xFFE95420),
    accentText = Color(0xFFB83D10),
    accentButton = Color(0xFFC7400F),
    onAccent = Color(0xFFFFFFFF),
)

val LocalYaru = staticCompositionLocalOf { YaruDark }

/** Token del tema corrente: i nomi restano quelli usati in tutta l'interfaccia. */
object Yaru {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalYaru.current.background
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalYaru.current.surface
    val Border: Color @Composable @ReadOnlyComposable get() = LocalYaru.current.border
    val Text: Color @Composable @ReadOnlyComposable get() = LocalYaru.current.text
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalYaru.current.textSecondary
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalYaru.current.accent
    val AccentText: Color @Composable @ReadOnlyComposable get() = LocalYaru.current.accentText
    val AccentButton: Color @Composable @ReadOnlyComposable get() = LocalYaru.current.accentButton
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalYaru.current.onAccent
    val isDark: Boolean @Composable @ReadOnlyComposable get() = LocalYaru.current.isDark
}

val UbuntuSans = FontFamily(
    Font(R.font.ubuntu_sans_regular, FontWeight.Normal),
    Font(R.font.ubuntu_sans_medium, FontWeight.Medium),
    Font(R.font.ubuntu_sans_bold, FontWeight.Bold),
)

private fun typography(p: YaruPalette): Typography {
    val base = TextStyle(fontFamily = UbuntuSans, color = p.text)
    return Typography(
        displayLarge = base.copy(fontSize = 68.sp, lineHeight = 72.sp, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp),
        titleLarge = base.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium),
        titleMedium = base.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
        bodyLarge = base.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
        bodyMedium = base.copy(fontSize = 14.sp),
        bodySmall = base.copy(fontSize = 13.sp, color = p.textSecondary),
        labelMedium = base.copy(fontSize = 12.sp, color = p.textSecondary),
        labelSmall = base.copy(fontSize = 12.sp),
    )
}

private val darkTypography = typography(YaruDark)
private val lightTypography = typography(YaruLight)

private val darkScheme = darkColorScheme(
    primary = YaruDark.accent, onPrimary = YaruDark.onAccent, secondary = YaruDark.accentText,
    background = YaruDark.background, onBackground = YaruDark.text,
    surface = YaruDark.surface, onSurface = YaruDark.text,
    surfaceVariant = YaruDark.surface, onSurfaceVariant = YaruDark.textSecondary, surfaceContainer = YaruDark.surface,
    outline = YaruDark.border, outlineVariant = YaruDark.border,
)

private val lightScheme = lightColorScheme(
    primary = YaruLight.accent, onPrimary = YaruLight.onAccent, secondary = YaruLight.accentText,
    background = YaruLight.background, onBackground = YaruLight.text,
    surface = YaruLight.surface, onSurface = YaruLight.text,
    surfaceVariant = YaruLight.surface, onSurfaceVariant = YaruLight.textSecondary, surfaceContainer = YaruLight.surface,
    outline = YaruLight.border, outlineVariant = YaruLight.border,
)

/** Tema chiaro o scuro secondo l'impostazione del telefono. */
@Composable
fun RossWeatherTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val palette = if (dark) YaruDark else YaruLight
    CompositionLocalProvider(LocalYaru provides palette) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme else lightScheme,
            typography = if (dark) darkTypography else lightTypography,
            content = content,
        )
    }
}
