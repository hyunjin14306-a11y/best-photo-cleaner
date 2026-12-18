package com.bestphoto.cleaner.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GoodGreen = Color(0xFF12805C)
val GoodGreenBg = Color(0xFFE3F3EC)
val BadRed = Color(0xFFB83A2E)
val BadRedBg = Color(0xFFFBE9E6)
val GroundLight = Color(0xFFF6F7F9)
val GroundDark = Color(0xFF0E0F11)

private val LightColors = lightColorScheme(
    primary = Color(0xFF111214),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8EAEE),
    onPrimaryContainer = Color(0xFF111214),
    secondary = GoodGreen,
    onSecondary = Color.White,
    secondaryContainer = GoodGreenBg,
    onSecondaryContainer = Color(0xFF0B5A40),
    background = GroundLight,
    onBackground = Color(0xFF111214),
    surface = Color.White,
    onSurface = Color(0xFF111214),
    surfaceVariant = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF6B7078),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerLow = Color.White,
    error = BadRed,
    onError = Color.White,
    errorContainer = BadRedBg,
    onErrorContainer = BadRed,
    outline = Color(0xFFD5D8DE),
    outlineVariant = Color(0xFFE8EAEE)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF111214),
    primaryContainer = Color(0xFF2A2D33),
    onPrimaryContainer = Color(0xFFF2F3F5),
    secondary = Color(0xFF5FD3A6),
    onSecondary = Color(0xFF08251B),
    secondaryContainer = Color(0xFF173B2E),
    onSecondaryContainer = Color(0xFFB7EFD8),
    background = GroundDark,
    onBackground = Color(0xFFF2F3F5),
    surface = Color(0xFF17191C),
    onSurface = Color(0xFFF2F3F5),
    surfaceVariant = Color(0xFF1F2227),
    onSurfaceVariant = Color(0xFFA9AEB6),
    surfaceContainer = Color(0xFF17191C),
    surfaceContainerHigh = Color(0xFF1D2024),
    surfaceContainerLow = Color(0xFF141619),
    error = Color(0xFFF08A7E),
    onError = Color(0xFF3A120D),
    errorContainer = Color(0xFF3A1B17),
    onErrorContainer = Color(0xFFF6B4AC),
    outline = Color(0xFF34383F),
    outlineVariant = Color(0xFF2A2D33)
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
