package com.rannati.ai

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val EmeraldPrimary = Color(0xFF10B981)
val EmeraldDark = Color(0xFF059669)
val AmberWhisper = Color(0xFFF59E0B)

private val DarkPalette = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color(0xFF052E16),
    secondary = Color(0xFF1E293B),
    onSecondary = Color(0xFFF1F5F9),
    tertiary = AmberWhisper,
    onTertiary = Color(0xFF451A03),
    background = Color(0xFF0B1120),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF131D33),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1A2742),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF2B3C5C),
    error = Color(0xFFEF4444)
)

private val LightPalette = lightColorScheme(
    primary = EmeraldDark,
    onPrimary = Color.White,
    secondary = Color(0xFFE6F7F1),
    onSecondary = Color(0xFF064E3B),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    background = Color(0xFFF4F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEDF2F7),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626)
)

@Composable
fun RannatiTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkPalette else LightPalette,
        content = content
    )
}
