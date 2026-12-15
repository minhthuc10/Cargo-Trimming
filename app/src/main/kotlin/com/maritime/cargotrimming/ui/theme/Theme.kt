package com.maritime.cargotrimming.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NavyDark = Color(0xFF102033)
val SteelBlue = Color(0xFF285882)
val OceanAccent = Color(0xFF1B6CA8)
val SkyTint = Color(0xFFD9E8F6)
val DayBg = Color(0xFFEEF3F8)
val DaySurface = Color(0xFFFFFFFF)
val DaySurfaceAlt = Color(0xFFF5F8FB)
val NightBg = Color(0xFF0B121B)
val NightSurface = Color(0xFF13202F)
val NightSurfaceAlt = Color(0xFF1A2A3D)
val MaritimeGreen = Color(0xFF16A34A)
val MaritimeAmber = Color(0xFFD97706)
val MaritimeRed = Color(0xFFDC2626)

private val DayMaritimeColors = lightColorScheme(
    primary = SteelBlue,
    onPrimary = Color.White,
    primaryContainer = SkyTint,
    onPrimaryContainer = NavyDark,
    secondary = OceanAccent,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EEF8),
    onSecondaryContainer = NavyDark,
    background = DayBg,
    onBackground = Color(0xFF132030),
    surface = DaySurface,
    onSurface = Color(0xFF132030),
    surfaceVariant = DaySurfaceAlt,
    onSurfaceVariant = Color(0xFF52657A),
    outline = Color(0xFFCFD8E1),
    error = MaritimeRed
)

private val NightBridgeColors = darkColorScheme(
    primary = Color(0xFF6BB3F0),
    onPrimary = Color(0xFF071A2B),
    primaryContainer = Color(0xFF1B3A57),
    onPrimaryContainer = Color(0xFFD9ECFF),
    secondary = Color(0xFF56B9A6),
    onSecondary = Color(0xFF05201A),
    secondaryContainer = Color(0xFF183633),
    onSecondaryContainer = Color(0xFFC5F4EB),
    background = NightBg,
    onBackground = Color(0xFFE6EEF6),
    surface = NightSurface,
    onSurface = Color(0xFFE6EEF6),
    surfaceVariant = NightSurfaceAlt,
    onSurfaceVariant = Color(0xFF9AB0C7),
    outline = Color(0xFF2A3E54),
    error = Color(0xFFF87171)
)

@Composable
fun MaritimeTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) NightBridgeColors else DayMaritimeColors,
        content = content
    )
}
