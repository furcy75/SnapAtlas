package com.geophotolooker.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object StatusColors {
    val ProcessedBg = Color(0xFFDDF3E4)
    val ProcessedFg = Color(0xFF1B5E20)
    val InProgressBg = Color(0xFFFFECCE)
    val InProgressFg = Color(0xFFB24C00)
    val PhotoDot = Color(0xFF1565C0)
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B5E20),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF0A300D),
    secondary = Color(0xFF1565C0),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E6FF),
    onSecondaryContainer = Color(0xFF002452),
    tertiary = Color(0xFFEF6C00),
    background = Color(0xFFF7F9F7),
    surface = Color.White,
    surfaceVariant = Color(0xFFEDF2EE),
    onSurface = Color(0xFF1A1C1A),
    onSurfaceVariant = Color(0xFF434943)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF81C784),
    onPrimary = Color(0xFF00390A),
    primaryContainer = Color(0xFF1B5E20),
    onPrimaryContainer = Color(0xFFC8E6C9),
    secondary = Color(0xFF90CAF9),
    onSecondary = Color(0xFF003258),
    secondaryContainer = Color(0xFF0D47A1),
    onSecondaryContainer = Color(0xFFD6E6FF),
    tertiary = Color(0xFFFFB74D),
    background = Color(0xFF121412),
    surface = Color(0xFF1A1D1A),
    surfaceVariant = Color(0xFF252A25),
    onSurface = Color(0xFFE3E7E3),
    onSurfaceVariant = Color(0xFFBFC6BF)
)

@Composable
fun GeoPhotoLookerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
