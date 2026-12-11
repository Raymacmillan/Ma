package dev.ma.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import dev.ma.app.data.ThemeMode

private val Day = lightColorScheme(
    primary = Aitetsu, onPrimary = Washi,
    primaryContainer = Gofun, onPrimaryContainer = Aitetsu,
    secondary = Koke, onSecondary = Washi,
    tertiary = Shu, onTertiary = Washi,
    background = Washi, onBackground = Sumi,
    surface = Washi, onSurface = Sumi,
    surfaceVariant = Gofun, onSurfaceVariant = Nibi,
    surfaceContainer = Kinari, surfaceContainerHigh = Gofun, surfaceContainerLow = Kinari,
    surfaceContainerHighest = Gofun, surfaceContainerLowest = Kinari,
    outline = Hai, outlineVariant = HaiPale,
    error = Benigara, onError = Washi,
    inverseSurface = Sumi, inverseOnSurface = Washi, inversePrimary = Hanada,
    scrim = Sumi,
)

private val Night = darkColorScheme(
    primary = Hanada, onPrimary = Yoru,
    primaryContainer = Keshizumi, onPrimaryContainer = Hanada,
    secondary = Yanagi, onSecondary = Yoru,
    tertiary = ShuNight, onTertiary = Yoru,
    background = Yoru, onBackground = Shironeri,
    surface = Yoru, onSurface = Shironeri,
    surfaceVariant = Keshizumi, onSurfaceVariant = Ginnezu,
    surfaceContainer = Kuro, surfaceContainerHigh = Keshizumi, surfaceContainerLow = Kuro,
    surfaceContainerHighest = Keshizumi, surfaceContainerLowest = Yoru,
    outline = Rikyu, outlineVariant = RikyuDeep,
    error = Sango, onError = Yoru,
    inverseSurface = Shironeri, inverseOnSurface = Yoru, inversePrimary = Aitetsu,
    scrim = Yoru,
)

@Composable
fun MaTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = if (dark) Night else Day
    MaterialTheme(colorScheme = scheme, typography = MaTypography) {
        // Text with no colour of its own takes the ink of the page, in day and in night.
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
    }
}
