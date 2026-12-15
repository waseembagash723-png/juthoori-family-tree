package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val JuthooriLightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = PureWhite,
    primaryContainer = ForestGreenContainer,
    onPrimaryContainer = OnForestGreenContainer,
    secondary = EmeraldGreen,
    onSecondary = PureWhite,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = OnEmeraldContainer,
    tertiary = SoftGold,
    onTertiary = OnSoftGold,
    tertiaryContainer = SoftGoldLight,
    onTertiaryContainer = OnSoftGold,
    background = WarmWhite,
    onBackground = DarkCharcoal,
    surface = PureWhite,
    onSurface = DarkCharcoal,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = SoftGray,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = Color(0xFFFDFDFB),
    surfaceContainer = WarmWhite,
    surfaceContainerHigh = Color(0xFFF2F4F0),
    outline = LightBorder,
    outlineVariant = Color(0xFFD5DDD6),
    error = StatusError,
    onError = PureWhite,
    errorContainer = StatusErrorContainer
)

private val JuthooriDarkColorScheme = darkColorScheme(
    primary = EmeraldGreen,
    onPrimary = PureWhite,
    primaryContainer = ForestGreen,
    onPrimaryContainer = ForestGreenContainer,
    secondary = SoftGold,
    onSecondary = OnSoftGold,
    secondaryContainer = Color(0xFF3E3114),
    onSecondaryContainer = SoftGoldLight,
    tertiary = SoftGold,
    onTertiary = OnSoftGold,
    tertiaryContainer = Color(0xFF3B2F14),
    onTertiaryContainer = SoftGoldLight,
    background = DeepNavy,
    onBackground = DarkTextPrimary,
    surface = DeepForestSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DeepForestVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DeepNavy,
    surfaceContainerLow = DeepForestSurface,
    surfaceContainer = DeepForestCard,
    surfaceContainerHigh = DeepForestVariant,
    outline = DarkBorder,
    outlineVariant = Color(0xFF1F382E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A)
)

val JuthooriShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JuthooriTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isArabic: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) JuthooriDarkColorScheme else JuthooriLightColorScheme
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = juthooriTypography(isArabic = isArabic),
            shapes = JuthooriShapes,
            content = content
        )
    }
}
