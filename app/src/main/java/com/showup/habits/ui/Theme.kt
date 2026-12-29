package com.showup.habits.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Amber = Color(0xFFFFC857)
val RingBackgroundLoud = Color(0xFF6B1414)
val RingBackground = Color(0xFF0B3B30)

private val Light = lightColorScheme(
    primary = Color(0xFF0F5C4A), onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE8DE), onPrimaryContainer = Color(0xFF06382C),
    secondaryContainer = Color(0xFFDCEBE3), onSecondaryContainer = Color(0xFF123A2F),
    tertiaryContainer = Color(0xFFFFE9B8), onTertiaryContainer = Color(0xFF4A3300),
    background = Color(0xFFF6F7F4), onBackground = Color(0xFF17201C),
    surface = Color(0xFFF6F7F4), onSurface = Color(0xFF17201C), onSurfaceVariant = Color(0xFF55615B),
    surfaceContainer = Color(0xFFEBEFEA), surfaceContainerLow = Color.White, surfaceContainerHigh = Color(0xFFE6EBE6),
    surfaceVariant = Color(0xFFE1E7E2), outline = Color(0xFF7B8882), outlineVariant = Color(0xFFCBD4CE),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF7FD1B4), onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF14503F), onPrimaryContainer = Color(0xFFCFE8DE),
    secondaryContainer = Color(0xFF22372F), onSecondaryContainer = Color(0xFFD3E6DC),
    tertiaryContainer = Color(0xFF4D3A0B), onTertiaryContainer = Color(0xFFFFE3A3),
    background = Color(0xFF101512), onBackground = Color(0xFFE3E9E5),
    surface = Color(0xFF101512), onSurface = Color(0xFFE3E9E5), onSurfaceVariant = Color(0xFFA5B2AB),
    surfaceContainer = Color(0xFF181F1B), surfaceContainerLow = Color(0xFF1A221E), surfaceContainerHigh = Color(0xFF232C27),
    surfaceVariant = Color(0xFF2A342F), outline = Color(0xFF87948D), outlineVariant = Color(0xFF3A4640),
)
private val Type = Typography().let {
    it.copy(
        headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = it.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = it.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    )
}

@Composable
fun ShowUpTheme(content: @Composable () -> Unit) =
    MaterialTheme(if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
