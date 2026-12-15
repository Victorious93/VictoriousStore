package com.victorious.store.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Victorious Framework fleet dark neon palette. Dark only: there is no light theme. */
object FleetColors {
    val Background = Color(0xFF0B0F1A)
    val Surface = Color(0xFF141A2B)
    val SurfaceHigh = Color(0xFF1B2338)
    val Cyan = Color(0xFF00E5FF)
    val Magenta = Color(0xFFFF2BD6)
    val OnBackground = Color(0xFFF5F7FF)
    val Muted = Color(0xFF9AA3B5)
    val Danger = Color(0xFFFF6B8A)
    val Stale = Color(0xFFFFC14D)
}

private val StoreColorScheme =
    darkColorScheme(
        primary = FleetColors.Cyan,
        onPrimary = FleetColors.Background,
        secondary = FleetColors.Magenta,
        onSecondary = FleetColors.Background,
        tertiary = FleetColors.Magenta,
        background = FleetColors.Background,
        onBackground = FleetColors.OnBackground,
        surface = FleetColors.Surface,
        onSurface = FleetColors.OnBackground,
        surfaceVariant = FleetColors.SurfaceHigh,
        onSurfaceVariant = FleetColors.Muted,
        surfaceContainer = FleetColors.Surface,
        surfaceContainerHigh = FleetColors.SurfaceHigh,
        outline = FleetColors.Muted,
        error = FleetColors.Danger,
        onError = FleetColors.Background,
    )

@Composable
fun VictoriousStoreTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = StoreColorScheme, content = content)
}
