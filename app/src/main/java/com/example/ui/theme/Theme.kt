package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PaperSnapColorScheme = darkColorScheme(
    primary = MachinedBrass,
    onPrimary = BrassInk,
    primaryContainer = BrassMuted,
    onPrimaryContainer = ThermalPaperWhite,
    secondary = TitaniumSilver,
    onSecondary = GraphiteChassis,
    secondaryContainer = GraphiteRecessed,
    onSecondaryContainer = TitaniumLight,
    tertiary = ShutterRed,
    onTertiary = ThermalPaperWhite,
    tertiaryContainer = ShutterRedDark,
    onTertiaryContainer = ThermalPaperWhite,
    background = GraphiteChassis,
    onBackground = ThermalPaperWhite,
    surface = GraphiteDeck,
    onSurface = ThermalPaperWhite,
    surfaceVariant = GraphiteRecessed,
    onSurfaceVariant = TitaniumSilver,
    surfaceContainerLowest = GraphiteChassis,
    surfaceContainerLow = GraphiteDeck,
    surfaceContainer = GraphiteRecessed,
    surfaceContainerHigh = GraphiteElevated,
    surfaceContainerHighest = ThermalPaperWhite,
    outline = HairlineSeam,
    outlineVariant = HairlineSubtle,
    error = ShutterRed,
    onError = ThermalPaperWhite,
)

private val PaperSnapShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun PaperSnapTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = PaperSnapColorScheme,
        typography = PaperSnapTypography,
        shapes = PaperSnapShapes,
        content = content,
    )
}
