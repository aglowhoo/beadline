package com.aglowhoo.beadline.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 色は習慣を見分ける糸だけに使い、ほかは無彩色にする。 */
private val Light = lightColorScheme(
    primary = Color(0xFF161D2A), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF161D2A), onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF161D2A), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDBE1EE), onSecondaryContainer = Color(0xFF161D2A),
    background = Color(0xFFFAFBFD), onBackground = Color(0xFF161D2A),
    surface = Color(0xFFFAFBFD), onSurface = Color(0xFF161D2A),
    surfaceVariant = Color(0xFFE8ECF3), onSurfaceVariant = Color(0xFF5C6576),
    surfaceContainerLowest = Color(0xFFFAFBFD), surfaceContainerLow = Color(0xFFEEF1F7),
    surfaceContainer = Color(0xFFEEF1F7), surfaceContainerHigh = Color(0xFFEEF1F7),
    surfaceContainerHighest = Color(0xFFE8ECF3),
    outline = Color(0xFF5C6576), outlineVariant = Color(0xFFDDE2EC),
    inverseSurface = Color(0xFF161D2A), inverseOnSurface = Color(0xFFFAFBFD),
    inversePrimary = Color(0xFFFFFFFF), error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFE8EBF3), onPrimary = Color(0xFF06080C),
    primaryContainer = Color(0xFFE8EBF3), onPrimaryContainer = Color(0xFF06080C),
    secondary = Color(0xFFE8EBF3), onSecondary = Color(0xFF06080C),
    secondaryContainer = Color(0xFF252D3F), onSecondaryContainer = Color(0xFFE8EBF3),
    background = Color(0xFF06080C), onBackground = Color(0xFFE8EBF3),
    surface = Color(0xFF06080C), onSurface = Color(0xFFE8EBF3),
    surfaceVariant = Color(0xFF171C27), onSurfaceVariant = Color(0xFF98A1B4),
    surfaceContainerLowest = Color(0xFF06080C), surfaceContainerLow = Color(0xFF0F131B),
    surfaceContainer = Color(0xFF0F131B), surfaceContainerHigh = Color(0xFF0F131B),
    surfaceContainerHighest = Color(0xFF171C27),
    outline = Color(0xFF98A1B4), outlineVariant = Color(0xFF202634),
    inverseSurface = Color(0xFFE8EBF3), inverseOnSurface = Color(0xFF06080C),
    inversePrimary = Color(0xFF161D2A), error = Color(0xFFFFB4AB),
)

/** 習慣の色（6色）。保存するのは番号だけ。 */
private val LightThreads = listOf(0xFF2563C9, 0xFF7C4AC6, 0xFF127A57, 0xFFBD2F68, 0xFF8F6400, 0xFF0E7490).map { Color(it) }
private val DarkThreads = listOf(0xFF8AB4FF, 0xFFC2A4FF, 0xFF62D5A5, 0xFFFF8FB6, 0xFFE6BD5A, 0xFF67D3EA).map { Color(it) }

val LocalThreadColors = staticCompositionLocalOf { LightThreads }

@Composable
fun BeadlineTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalThreadColors provides if (dark) DarkThreads else LightThreads) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
