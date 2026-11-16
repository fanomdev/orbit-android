package com.orbit.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Coal: near-black charcoal, one warm brass signal — the default Orbit look. */
private val CoalColors = darkColorScheme(
    background = Color(0xFF131315),
    surface = Color(0xFF1A1A1D),
    surfaceVariant = Color(0xFF201F24),
    onBackground = Color(0xFFECEAE3),
    onSurface = Color(0xFFECEAE3),
    onSurfaceVariant = Color(0xFFA5A29A),
    primary = Color(0xFFE2B15A),
    onPrimary = Color(0xFF161310),
    secondary = Color(0xFFB98A3E),
    onSecondary = Color(0xFF161310),
    outline = Color(0xFF26262C),
    outlineVariant = Color(0xFF1F1F25),
)

/** Evergreen: deep green charcoal, sage signal. */
private val EvergreenColors = darkColorScheme(
    background = Color(0xFF101915),
    surface = Color(0xFF17221C),
    surfaceVariant = Color(0xFF1E2A23),
    onBackground = Color(0xFFE7ECE3),
    onSurface = Color(0xFFE7ECE3),
    onSurfaceVariant = Color(0xFF9AA697),
    primary = Color(0xFFA8C686),
    onPrimary = Color(0xFF131A0F),
    secondary = Color(0xFF7A9A5F),
    onSecondary = Color(0xFF131A0F),
    outline = Color(0xFF243229),
    outlineVariant = Color(0xFF1B2620),
)

/** Porcelain: warm paper, deep brass signal. */
private val PorcelainColors = lightColorScheme(
    background = Color(0xFFF4F1EA),
    surface = Color(0xFFFAF8F2),
    surfaceVariant = Color(0xFFE9E6DD),
    onBackground = Color(0xFF211F1B),
    onSurface = Color(0xFF211F1B),
    onSurfaceVariant = Color(0xFF6E6B61),
    primary = Color(0xFFB98A3E),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF8F6A2B),
    onSecondary = Color(0xFFFFFFFF),
    outline = Color(0xFFD8D5CB),
    outlineVariant = Color(0xFFE5E2D9),
)

fun isDarkTheme(id: String): Boolean = id != "porcelain"

@Composable
fun OrbitTheme(themeId: String, content: @Composable () -> Unit) {
    val scheme = when (themeId) {
        "evergreen" -> EvergreenColors
        "porcelain" -> PorcelainColors
        else -> CoalColors
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
