package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = OceanPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0EFFF),
    onPrimaryContainer = InkPrimary,
    secondary = TargetGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = TargetGreenDeep,
    tertiary = PerfectGold,
    onTertiary = InkPrimary,
    background = SkyTop,
    onBackground = InkPrimary,
    surface = SurfaceGlass,
    onSurface = InkPrimary,
    surfaceVariant = Color(0xFFE1F1F9),
    onSurfaceVariant = InkSecondary,
    error = ErrorCoral,
    onError = Color.White,
    errorContainer = ErrorBg,
    onErrorContainer = Color(0xFF991B1B),
    outline = CounterEdge,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun WaterFillMasterTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content,
    )
}
