package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val YukTubeLightColors = lightColorScheme(
    primary = YukCrimson,
    onPrimary = Color.White,
    primaryContainer = YukCrimsonSoft,
    onPrimaryContainer = YukCrimsonOnSoft,
    secondary = YukSlate,
    onSecondary = Color.White,
    secondaryContainer = YukSlateSoft,
    onSecondaryContainer = YukSlate,
    tertiary = YukDoneGreen,
    onTertiary = Color.White,
    tertiaryContainer = YukDoneGreenSoft,
    onTertiaryContainer = YukDoneGreen,
    background = YukCanvas,
    onBackground = YukTextPrimary,
    surface = YukSurface,
    onSurface = YukTextPrimary,
    surfaceVariant = YukSurfaceSubtle,
    onSurfaceVariant = YukTextSecondary,
    surfaceContainerLowest = YukSurface,
    surfaceContainerLow = YukCanvas,
    surfaceContainer = YukSurfaceSubtle,
    surfaceContainerHigh = Color(0xFFE6E8E1),
    surfaceContainerHighest = Color(0xFFDDDFD7),
    outline = YukBorderStrong,
    outlineVariant = YukBorder,
    error = YukDanger,
    onError = Color.White,
    errorContainer = YukDangerSoft,
    onErrorContainer = YukDanger,
)

private val YukTubeVaultDarkColors = darkColorScheme(
    primary = VaultCrimson,
    onPrimary = Color.White,
    primaryContainer = VaultCrimsonMuted,
    onPrimaryContainer = Color(0xFFFDA4AF),
    secondary = VaultEmerald,
    onSecondary = VaultBg,
    secondaryContainer = Color(0xFF064E3B),
    onSecondaryContainer = Color(0xFFA7F3D0),
    background = VaultBg,
    onBackground = VaultTextPrimary,
    surface = VaultSurface,
    onSurface = VaultTextPrimary,
    surfaceVariant = VaultSurfaceElevated,
    onSurfaceVariant = VaultTextSecondary,
    surfaceContainerLowest = VaultBg,
    surfaceContainerLow = VaultSurface,
    surfaceContainer = VaultSurfaceElevated,
    surfaceContainerHigh = VaultSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2D3342),
    outline = VaultBorderStrong,
    outlineVariant = VaultBorder,
    error = VaultErrorRose,
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF4C0519),
    onErrorContainer = Color(0xFFFECDD3),
)

val YukTubeShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun YukTubeTheme(
    darkVaultMode: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkVaultMode) YukTubeVaultDarkColors else YukTubeLightColors,
        typography = YukTubeTypography,
        shapes = YukTubeShapes,
        content = content,
    )
}
