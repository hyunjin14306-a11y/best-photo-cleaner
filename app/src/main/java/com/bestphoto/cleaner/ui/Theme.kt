package com.bestphoto.cleaner.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 베베메모 감성의 따뜻한 화이트 · 소프트 옐로우 · 코랄 포인트 팔레트
val GoodGreen = Color(0xFF12805C)
val GoodGreenBg = Color(0xFFE3F3EC)
val BadRed = Color(0xFFB83A2E)
val BadRedBg = Color(0xFFFBE9E6)
val GroundLight = Color(0xFFFFFBF3)
val GroundDark = Color(0xFF17120F)
val Coral = Color(0xFFD9532F)
val SoftYellow = Color(0xFFFFEDB8)

private val LightColors = lightColorScheme(
    primary = Coral,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4D8),
    onPrimaryContainer = Color(0xFF5B2313),
    secondary = Color(0xFF9A6A0A),
    onSecondary = Color.White,
    secondaryContainer = SoftYellow,
    onSecondaryContainer = Color(0xFF5C4300),
    tertiary = GoodGreen,
    onTertiary = Color.White,
    tertiaryContainer = GoodGreenBg,
    onTertiaryContainer = Color(0xFF0B5A40),
    background = GroundLight,
    onBackground = Color(0xFF2A1F1A),
    surface = Color(0xFFFFFEFB),
    onSurface = Color(0xFF2A1F1A),
    surfaceVariant = Color(0xFFFBEEDF),
    onSurfaceVariant = Color(0xFF8A7366),
    surfaceContainer = Color(0xFFFFFEFB),
    surfaceContainerHigh = Color(0xFFFFF8EE),
    surfaceContainerLow = Color(0xFFFFFCF7),
    error = BadRed,
    onError = Color.White,
    errorContainer = BadRedBg,
    onErrorContainer = BadRed,
    outline = Color(0xFFE9D8C8),
    outlineVariant = Color(0xFFF3E6D8)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF9A7D),
    onPrimary = Color(0xFF4A1405),
    primaryContainer = Color(0xFF4A2016),
    onPrimaryContainer = Color(0xFFFFD8CB),
    secondary = Color(0xFFF2C14E),
    onSecondary = Color(0xFF3F2E00),
    secondaryContainer = Color(0xFF4A3A10),
    onSecondaryContainer = Color(0xFFFFE7A3),
    tertiary = Color(0xFF6FD8AC),
    onTertiary = Color(0xFF08251B),
    tertiaryContainer = Color(0xFF173B2E),
    onTertiaryContainer = Color(0xFFB7EFD8),
    background = GroundDark,
    onBackground = Color(0xFFF7EDE5),
    surface = Color(0xFF1F1915),
    onSurface = Color(0xFFF7EDE5),
    surfaceVariant = Color(0xFF2A221C),
    onSurfaceVariant = Color(0xFFC9B8AB),
    surfaceContainer = Color(0xFF1F1915),
    surfaceContainerHigh = Color(0xFF27201B),
    surfaceContainerLow = Color(0xFF1A1512),
    error = Color(0xFFF08A7E),
    onError = Color(0xFF3A120D),
    errorContainer = Color(0xFF3A1B17),
    onErrorContainer = Color(0xFFF6B4AC),
    outline = Color(0xFF4A3C33),
    outlineVariant = Color(0xFF332922)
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
