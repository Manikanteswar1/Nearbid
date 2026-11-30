package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class NearBidStatusColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val successButton: Color,
    val onSuccessButton: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val dangerButton: Color,
    val onDangerButton: Color
)

private val LightStatusColors = NearBidStatusColors(
    success = TrustHighGreen,
    successContainer = TrustHighBg,
    onSuccessContainer = TrustHighOnBg,
    successButton = ActionSuccessButtonBg,
    onSuccessButton = Color.White,
    warning = TrustMidAmber,
    warningContainer = TrustMidBg,
    onWarningContainer = TrustMidOnBg,
    danger = DangerRed,
    dangerContainer = DangerRedBg,
    onDangerContainer = DangerRedOnBg,
    dangerButton = ActionDangerButtonBg,
    onDangerButton = Color.White
)

private val DarkStatusColors = NearBidStatusColors(
    success = DarkTrustHighGreen,
    successContainer = DarkTrustHighBg,
    onSuccessContainer = DarkTrustHighOnBg,
    successButton = ActionSuccessButtonBg,
    onSuccessButton = Color.White,
    warning = DarkTrustMidAmber,
    warningContainer = DarkTrustMidBg,
    onWarningContainer = DarkTrustMidOnBg,
    danger = DarkDangerRed,
    dangerContainer = DarkDangerRedBg,
    onDangerContainer = DarkDangerRedOnBg,
    dangerButton = ActionDangerButtonBg,
    onDangerButton = Color.White
)

val LocalNearBidStatusColors = staticCompositionLocalOf { LightStatusColors }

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
    onErrorContainer = DangerRedOnBg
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
    error = DarkDangerRed,
    onError = Color(0xFF4C0519),
    errorContainer = DarkDangerRedBg,
    onErrorContainer = DarkDangerRedOnBg
)

val NearBidShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

object NearBidThemeTokens {
    val statusColors: NearBidStatusColors
        @Composable get() = LocalNearBidStatusColors.current
}

@Composable
fun NearBidTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NearBidDarkColorScheme else NearBidLightColorScheme
    val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors
    CompositionLocalProvider(LocalNearBidStatusColors provides statusColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NearBidTypography,
            shapes = NearBidShapes,
            content = content
        )
    }
}
