package com.hamzahxvi.musicplayer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AppColors {
    val Slate950 = Color(0xFF020617)
    val Slate900 = Color(0xFF0F172A)
    val Slate800 = Color(0xFF1E293B)
    val Slate700 = Color(0xFF334155)
    val Slate500 = Color(0xFF64748B)
    val Slate400 = Color(0xFF94A3B8)
    val Slate300 = Color(0xFFCBD5E1)
    val Slate200 = Color(0xFFE2E8F0)
    val Slate100 = Color(0xFFF1F5F9)
    val Teal500 = Color(0xFF14B8A6)
    val Teal400 = Color(0xFF2DD4BF)
    val Teal300 = Color(0xFF5EEAD4)
    val Rose400 = Color(0xFFFB7185)
}

private val DarkPalette = darkColorScheme(
    primary = AppColors.Teal500,
    onPrimary = AppColors.Slate950,
    secondary = AppColors.Teal400,
    background = AppColors.Slate950,
    onBackground = AppColors.Slate100,
    surface = AppColors.Slate900,
    onSurface = AppColors.Slate100,
    surfaceVariant = AppColors.Slate800,
    onSurfaceVariant = AppColors.Slate400,
    outline = AppColors.Slate700,
)

@Composable
fun HamzahxviTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content,
    )
}
