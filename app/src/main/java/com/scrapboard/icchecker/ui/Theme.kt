package com.scrapboard.icchecker.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Badge colours: amber for CODED, blue for NC, grey when there is no grade. */
object BadgeColors {
    val CodedBg = Color(0xFFFFF4E0)
    val CodedFg = Color(0xFFB45309)
    val NcBg = Color(0xFFE6F0FF)
    val NcFg = Color(0xFF1D4ED8)
    val NoneBg = Color(0xFFEDEFF2)
    val NoneFg = Color(0xFF4B5563)
}

private val Light = lightColorScheme(
    primary = Color(0xFF047857),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    surface = Color(0xFFFFFFFF),
    background = Color(0xFFF4F6F8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF003828),
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondaryContainer = Color(0xFF065F46),
    onSecondaryContainer = Color(0xFFD1FAE5),
)

@Composable
fun ICCheckerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
