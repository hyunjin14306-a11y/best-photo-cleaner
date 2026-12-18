package com.bestphoto.cleaner.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// v1.3.0 — 깊은 슬레이트 다크 + 선명한 코랄/골드 액센트 / 깨끗한 화이트·웜그레이 라이트
val GoodGreen = Color(0xFF12805C)
val GoodGreenBg = Color(0xFFE3F3EC)
val BadRed = Color(0xFFB83A2E)
val BadRedBg = Color(0xFFFBE9E6)
val SoftYellow = Color(0xFFFFEDB8)
val GoldAccent = Color(0xFFFFC857)
val CoralAccent = Color(0xFFFF8A65)
val SlateSurface = Color(0xFF1E222B)
val SlateSurfaceHigh = Color(0xFF262B36)

private val LightColors = lightColorScheme(
    primary = Color(0xFFE4572E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE8DE),
    onPrimaryContainer = Color(0xFF5B2313),
    secondary = Color(0xFFA66A00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFF0D2),
    onSecondaryContainer = Color(0xFF4F3700),
    tertiary = GoodGreen,
    onTertiary = Color.White,
    tertiaryContainer = GoodGreenBg,
    onTertiaryContainer = Color(0xFF0B5A40),
    background = Color(0xFFF5F6F8),
    onBackground = Color(0xFF1B1E25),
    surface = Color.White,
    onSurface = Color(0xFF1B1E25),
    surfaceVariant = Color(0xFFF0F2F6),
    onSurfaceVariant = Color(0xFF5C6470),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF7F8FA),
    surfaceContainerLow = Color(0xFFFAFBFC),
    error = BadRed,
    onError = Color.White,
    errorContainer = BadRedBg,
    onErrorContainer = BadRed,
    outline = Color(0xFFDDE2EA),
    outlineVariant = Color(0xFFE9EDF2)
)

private val DarkColors = darkColorScheme(
    primary = CoralAccent,
    onPrimary = Color(0xFF3D1205),
    primaryContainer = Color(0xFF3A2620),
    onPrimaryContainer = Color(0xFFFFD9CD),
    secondary = GoldAccent,
    onSecondary = Color(0xFF3A2A00),
    secondaryContainer = Color(0xFF332B1A),
    onSecondaryContainer = Color(0xFFFFE3A6),
    tertiary = Color(0xFF5FD3A6),
    onTertiary = Color(0xFF06251B),
    tertiaryContainer = Color(0xFF173B2E),
    onTertiaryContainer = Color(0xFFB7EFD8),
    background = Color(0xFF101319),
    onBackground = Color(0xFFEDEFF4),
    surface = SlateSurface,
    onSurface = Color(0xFFEDEFF4),
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = Color(0xFFAAB3C2),
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = SlateSurfaceHigh,
    surfaceContainerLow = Color(0xFF181C24),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF3A120D),
    errorContainer = Color(0xFF3A1B17),
    onErrorContainer = Color(0xFFFFB4AC),
    outline = Color(0xFF3A4150),
    outlineVariant = Color(0xFF2C323E)
)

@Composable
fun BestPhotoCleanerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}
