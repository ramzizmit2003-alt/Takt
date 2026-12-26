package com.nexohub.takt.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.nexohub.takt.data.ThemeMode

val TaktPurple = Color(0xFF7C3AED)
val TaktPurpleDeep = Color(0xFF4C1D95)
val TaktPurpleGlow = Color(0xFFA78BFA)
val TaktDarkBg = Color(0xFF110D1D)
val TaktDarkSurface = Color(0xFF1A142B)
val TaktAmoledBg = Color(0xFF000000)
val TaktAmoledSurface = Color(0xFF0E0B16)
val TaktLightBg = Color(0xFFFAF8FF)
val TaktLightSurface = Color(0xFFFFFFFF)

private val DarkScheme = darkColorScheme(
    primary = TaktPurple,
    onPrimary = Color.White,
    primaryContainer = TaktPurpleDeep,
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = TaktPurpleGlow,
    onSecondary = Color(0xFF1A1033),
    background = TaktDarkBg,
    onBackground = TaktLightBg,
    surface = TaktDarkSurface,
    onSurface = TaktLightBg,
    surfaceVariant = Color(0xFF241B3A),
    onSurfaceVariant = Color(0xFFC4B5FD),
    outline = Color(0xFF3E3160)
)

private val AmoledScheme = darkColorScheme(
    primary = TaktPurple,
    onPrimary = Color.White,
    primaryContainer = TaktPurpleDeep,
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = TaktPurpleGlow,
    onSecondary = Color(0xFF0E0B16),
    background = TaktAmoledBg,
    onBackground = TaktLightBg,
    surface = TaktAmoledSurface,
    onSurface = TaktLightBg,
    surfaceVariant = Color(0xFF161124),
    onSurfaceVariant = Color(0xFFC4B5FD),
    outline = Color(0xFF2D2347)
)

private val LightScheme = lightColorScheme(
    primary = TaktPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = TaktPurpleDeep,
    secondary = TaktPurpleDeep,
    onSecondary = Color.White,
    background = TaktLightBg,
    onBackground = TaktDarkBg,
    surface = TaktLightSurface,
    onSurface = TaktDarkBg,
    surfaceVariant = Color(0xFFF1ECFF),
    onSurfaceVariant = Color(0xFF5B4C86),
    outline = Color(0xFFD8CEFA)
)

@Composable
fun TaktTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val scheme = when (themeMode) {
        ThemeMode.LIGHT -> LightScheme
        ThemeMode.DARK -> DarkScheme
        ThemeMode.AMOLED -> AmoledScheme
        ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) DarkScheme else LightScheme
    }
    val taktTypography = Typography(
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
        bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal),
        labelSmall = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp)
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = taktTypography,
        content = content
    )
}
