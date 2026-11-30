package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val JarvisDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = TextPrimary,
    primaryContainer = DeepRoyalPurple,
    onPrimaryContainer = TextPrimary,
    secondary = HolographicCyan,
    onSecondary = ObsidianBlack,
    secondaryContainer = ElevatedPurple,
    onSecondaryContainer = HolographicCyan,
    tertiary = CyberGold,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = DeepPurpleSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedPurple,
    onSurfaceVariant = TextSecondary,
    outline = NeonBorder,
    error = CrimsonAlert,
    onError = TextPrimary
)

val JarvisShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun JarvisTheme(
    isRtl: Boolean = true,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = JarvisDarkColorScheme,
            typography = buildJarvisTypography(fontScale),
            shapes = JarvisShapes,
            content = content
        )
    }
}
