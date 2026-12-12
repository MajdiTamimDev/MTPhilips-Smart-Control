package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.DisplayMode
import com.example.model.UserPreferences

val LocalGlossyPalette =
  staticCompositionLocalOf { buildGlossyPalette(UserPreferences(), isDark = true) }

@Composable
fun Tat3020Theme(
  prefs: UserPreferences,
  content: @Composable () -> Unit,
) {
  val darkTheme =
    when (prefs.displayMode) {
      DisplayMode.DARK -> true
      DisplayMode.LIGHT -> false
      DisplayMode.SYSTEM -> isSystemInDarkTheme()
    }

  val glossy = buildGlossyPalette(prefs, darkTheme)

  val colorScheme =
    if (darkTheme) {
      darkColorScheme(
        primary = glossy.accentPrimary,
        secondary = glossy.accentSecondary,
        background = glossy.bgBottom,
        surface = glossy.cardTop,
        onPrimary = Color.White,
        onSecondary = Color.Black,
        onBackground = glossy.textPrimary,
        onSurface = glossy.textPrimary,
        error = glossy.danger,
      )
    } else {
      lightColorScheme(
        primary = glossy.accentPrimary,
        secondary = glossy.accentSecondary,
        background = glossy.bgBottom,
        surface = glossy.cardTop,
        onPrimary = Color.White,
        onSecondary = Color.White,
        onBackground = glossy.textPrimary,
        onSurface = glossy.textPrimary,
        error = glossy.danger,
      )
    }

  CompositionLocalProvider(LocalGlossyPalette provides glossy) {
    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
  }
}
