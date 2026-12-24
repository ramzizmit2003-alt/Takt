package com.nexohub.takt.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.nexohub.takt.data.ThemeMode

val ElectricViolet = Color(0xFF7C3AED)
val DeepRoyalPurple = Color(0xFF4C1D95)
val ObsidianPlum = Color(0xFF110D1D)
val DarkCard = Color(0xFF1B152C)
val SoftLavenderWhite = Color(0xFFFAF8FF)
val LavenderAccent = Color(0xFFA78BFA)
val EmeraldOk = Color(0xFF10B981)
val AmberWarn = Color(0xFFF59E0B)
val SkyInfo = Color(0xFF38BDF8)

private val TaktDarkColors = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    secondary = LavenderAccent,
    background = ObsidianPlum,
    onBackground = SoftLavenderWhite,
    surface = DarkCard,
    onSurface = SoftLavenderWhite
)

private val TaktLightColors = lightColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    secondary = DeepRoyalPurple,
    background = SoftLavenderWhite,
    onBackground = ObsidianPlum,
    surface = Color.White,
    onSurface = ObsidianPlum
)

@Composable
fun TaktTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (useDark) TaktDarkColors else TaktLightColors,
        content = content
    )
}
