package com.vichi.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import android.app.Activity
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val VichiObsidian = Color(0xFF070B12)
val VichiSurface = Color(0xFF0E1522)
val VichiSurfaceVar = Color(0xFF141E30)
val VichiSurfaceHigh = Color(0xFF1A2740)
val VichiCyan = Color(0xFF00E5FF)
val VichiEmerald = Color(0xFF10E896)
val VichiAmber = Color(0xFFFFB020)
val VichiCrimson = Color(0xFFFF4D6D)
val VichiViolet = Color(0xFF8B9DFF)

private val VichiDarkScheme = darkColorScheme(
    primary = VichiCyan,
    onPrimary = Color(0xFF02161E),
    secondary = VichiEmerald,
    tertiary = VichiAmber,
    error = VichiCrimson,
    background = VichiObsidian,
    onBackground = Color(0xFFEAF1FA),
    surface = VichiSurface,
    onSurface = Color(0xFFEAF1FA),
    surfaceVariant = VichiSurfaceVar,
    onSurfaceVariant = Color(0xFF9FB2CC),
    outline = Color(0xFF233452)
)

@Composable
fun VichiTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window
            if (w != null) {
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }
    MaterialTheme(colorScheme = VichiDarkScheme, content = content)
}
