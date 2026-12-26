package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val BegawiDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = ElectricContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = ElectricCyan,
    onSecondary = NavyAbyss,
    secondaryContainer = NavySurfaceHigh,
    onSecondaryContainer = TextPrimary,
    tertiary = PurpleAccent,
    onTertiary = Color.White,
    background = NavyAbyss,
    onBackground = TextPrimary,
    surface = NavyPrimary,
    onSurface = TextPrimary,
    surfaceVariant = NavyElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = NavyAbyss,
    surfaceContainerLow = NavyPrimary,
    surfaceContainer = NavyElevated,
    surfaceContainerHigh = NavySurfaceHigh,
    surfaceContainerHighest = NavySurfaceHighest,
    outline = BorderSubtle,
    outlineVariant = Color(0xFF16223B),
    error = CoralDanger,
    onError = Color.White
)

val BegawiShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun BegawiStudioTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = BegawiDarkColorScheme,
        typography = BegawiTypography,
        shapes = BegawiShapes,
        content = content
    )
}
