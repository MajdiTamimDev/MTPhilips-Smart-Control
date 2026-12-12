package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.model.ThemePreset
import com.example.model.UserPreferences

data class GlossyPalette(
  val isDark: Boolean,
  val accentPrimary: Color,
  val accentSecondary: Color,
  val bgTop: Color,
  val bgBottom: Color,
  val cardTop: Color,
  val cardBottom: Color,
  val rimLight: Color,
  val topSpecular: Color,
  val shadowColor: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val gaugeTrack: Color,
  val danger: Color,
  val success: Color,
  val warning: Color,
)

fun buildGlossyPalette(prefs: UserPreferences, isDark: Boolean): GlossyPalette {
  val (primary, secondary) =
    if (prefs.themePreset == ThemePreset.CUSTOM) {
      val base = Color(prefs.customRed, prefs.customGreen, prefs.customBlue)
      val lighter = lerp(base, Color.White, 0.35f)
      base to lighter
    } else {
      Color(prefs.themePreset.primaryHex) to Color(prefs.themePreset.secondaryHex)
    }

  return if (isDark) {
    val bgTop = lerp(Color(0xFF070B14), primary, 0.16f)
    val bgBottom = lerp(Color(0xFF04060B), primary, 0.06f)
    val cardTop = lerp(Color(0xFF161E2E), primary, 0.14f)
    val cardBottom = lerp(Color(0xFF0B101B), primary, 0.06f)
    GlossyPalette(
      isDark = true,
      accentPrimary = primary,
      accentSecondary = secondary,
      bgTop = bgTop,
      bgBottom = bgBottom,
      cardTop = cardTop,
      cardBottom = cardBottom,
      rimLight = Color.White.copy(alpha = 0.16f),
      topSpecular = Color.White.copy(alpha = 0.22f),
      shadowColor = primary.copy(alpha = 0.45f),
      textPrimary = Color(0xFFF8FAFC),
      textSecondary = Color(0xFF94A3B8),
      gaugeTrack = Color.White.copy(alpha = 0.10f),
      danger = Color(0xFFF43F5E),
      success = Color(0xFF10B981),
      warning = Color(0xFFF59E0B),
    )
  } else {
    val bgTop = lerp(Color(0xFFEEF4FF), primary, 0.09f)
    val bgBottom = lerp(Color(0xFFE2E8F0), primary, 0.04f)
    val cardTop = Color(0xFFFFFFFF)
    val cardBottom = lerp(Color(0xFFF1F5F9), primary, 0.06f)
    GlossyPalette(
      isDark = false,
      accentPrimary = primary,
      accentSecondary = secondary,
      bgTop = bgTop,
      bgBottom = bgBottom,
      cardTop = cardTop,
      cardBottom = cardBottom,
      rimLight = Color.White.copy(alpha = 0.90f),
      topSpecular = Color.White.copy(alpha = 0.75f),
      shadowColor = primary.copy(alpha = 0.28f),
      textPrimary = Color(0xFF0F172A),
      textSecondary = Color(0xFF475569),
      gaugeTrack = Color(0xFF0F172A).copy(alpha = 0.10f),
      danger = Color(0xFFE11D48),
      success = Color(0xFF059669),
      warning = Color(0xFFD97706),
    )
  }
}
