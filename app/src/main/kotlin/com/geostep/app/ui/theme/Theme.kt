package com.geostep.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class TelemetryPalette(
    val activeGreen: Color,
    val activeGreenContainer: Color,
    val pausedAmber: Color,
    val pausedAmberContainer: Color,
    val stopRed: Color,
    val stopRedContainer: Color,
    val metricSurface: Color,
    val metricBorder: Color,
    val isDark: Boolean,
)

private val LightTelemetry = TelemetryPalette(
    activeGreen = Color(0xFF059669),
    activeGreenContainer = Color(0xFFD1FAE5),
    pausedAmber = Color(0xFFD97706),
    pausedAmberContainer = Color(0xFFFEF3C7),
    stopRed = Color(0xFFEF4444),
    stopRedContainer = Color(0xFFFEE2E2),
    metricSurface = Color(0xFFF1F5F9),
    metricBorder = Color(0xFFE2E8F0),
    isDark = false,
)

private val DarkTelemetry = TelemetryPalette(
    activeGreen = Color(0xFF34D399),
    activeGreenContainer = Color(0xFF064E3B),
    pausedAmber = Color(0xFFFBBF24),
    pausedAmberContainer = Color(0xFF451A03),
    stopRed = Color(0xFFF87171),
    stopRedContainer = Color(0xFF450A0A),
    metricSurface = Color(0xFF1A2334),
    metricBorder = Color(0xFF2B3850),
    isDark = true,
)

val LocalTelemetryPalette = staticCompositionLocalOf { LightTelemetry }

private val LightColors = lightColorScheme(
    primary = Color(0xFF007AFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6F1FF),
    onPrimaryContainer = Color(0xFF004999),
    secondary = Color(0xFF475569),
    secondaryContainer = Color(0xFFEFF4FA),
    onSecondaryContainer = Color(0xFF1E293B),
    tertiary = Color(0xFF10B981),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF065F46),
    surface = Color(0xFFFFFFFF),
    background = Color(0xFFF5F7FA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFCBD5E1),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFEF4444),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF002847),
    primaryContainer = Color(0xFF0F3554),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = Color(0xFF94A3B8),
    secondaryContainer = Color(0xFF1E293B),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF022C22),
    tertiaryContainer = Color(0xFF064E3B),
    onTertiaryContainer = Color(0xFFA7F3D0),
    surface = Color(0xFF111827),
    background = Color(0xFF090D16),
    surfaceContainerLowest = Color(0xFF090D16),
    surfaceContainerLow = Color(0xFF151E2E),
    surfaceContainer = Color(0xFF1B2538),
    surfaceContainerHigh = Color(0xFF24324A),
    surfaceContainerHighest = Color(0xFF334155),
    onSurface = Color(0xFFF8FAFC),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF293548),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF450A0A),
    onErrorContainer = Color(0xFFFECACA),
)

private val GeostepTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 36.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.1).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    ),
)

@Composable
fun GeostepTheme(theme: String = "system", content: @Composable () -> Unit) {
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val colors = if (dark) DarkColors else LightColors
    val telemetry = if (dark) DarkTelemetry else LightTelemetry
    MaterialTheme(colorScheme = colors, typography = GeostepTypography) {
        CompositionLocalProvider(
            LocalContentColor provides colors.onSurface,
            LocalTelemetryPalette provides telemetry,
        ) {
            content()
        }
    }
}
