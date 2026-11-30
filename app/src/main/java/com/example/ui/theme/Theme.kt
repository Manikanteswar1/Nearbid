package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NearBidLightColorScheme = lightColorScheme(
    primary = ElectricIndigo,
    onPrimary = Color.White,
    primaryContainer = SoftIndigoContainer,
    onPrimaryContainer = OnSoftIndigo,
    secondary = VibrantCoral,
    onSecondary = Color.White,
    secondaryContainer = SoftCoralContainer,
    onSecondaryContainer = OnSoftCoralContainer,
    tertiary = VividViolet,
    onTertiary = Color.White,
    tertiaryContainer = SoftVioletContainer,
    onTertiaryContainer = OnSoftVioletContainer,
    background = CrispSlateBackground,
    onBackground = DeepSlateInk,
    surface = PureWhiteSurface,
    onSurface = DeepSlateInk,
    surfaceVariant = SoftSlateSurfaceVariant,
    onSurfaceVariant = MutedSlateText,
    outline = CrispOutline,
    outlineVariant = CrispOutlineVariant,
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerRedBg,
    onErrorContainer = DangerRed
)

private val NearBidDarkColorScheme = darkColorScheme(
    primary = DarkPrimaryIndigo,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = SoftIndigoContainer,
    secondary = DarkSecondaryCoral,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = SoftCoralContainer,
    tertiary = DarkTertiaryViolet,
    onTertiary = Color(0xFF2E1065),
    tertiaryContainer = Color(0xFF4C1D95),
    onTertiaryContainer = SoftVioletContainer,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Color(0xFFFB7185),
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF881337),
    onErrorContainer = DangerRedBg
)

val NearBidShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun NearBidTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NearBidDarkColorScheme else NearBidLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = NearBidTypography,
        shapes = NearBidShapes,
        content = content
    )
}
