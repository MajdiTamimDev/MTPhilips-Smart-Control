package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.example.model.ThemePreset
import com.example.model.UiSkin
import com.example.model.UserPreferences

data class GlossyPalette(
  val isDark: Boolean,
  val uiSkin: UiSkin,
  val accentPrimary: Color,
  val accentSecondary: Color,
  val themeStep1: Color,
  val themeStep2: Color,
  val themeStep3: Color,
  val themeStep4: Color,
  val spectralBrush: Brush,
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

private fun shiftHue(base: Color, deltaDegrees: Float, saturationScale: Float = 0.95f): Color {
  val hsv = FloatArray(3)
  android.graphics.Color.colorToHSV(base.toArgb(), hsv)
  hsv[0] = ((hsv[0] + deltaDegrees) % 360f + 360f) % 360f
  hsv[1] = (hsv[1] * saturationScale).coerceIn(0.45f, 1f)
  hsv[2] = hsv[2].coerceIn(0.65f, 0.96f)
  return Color(android.graphics.Color.HSVToColor(hsv))
}

fun buildGlossyPalette(prefs: UserPreferences, isDark: Boolean): GlossyPalette {
  val (primary, secondary) =
    if (prefs.themePreset == ThemePreset.CUSTOM) {
      val base = Color(prefs.customRed, prefs.customGreen, prefs.customBlue)
      val complementary =
        Color(
          red = ((255 - prefs.customRed) * 0.45f + prefs.customGreen * 0.55f).toInt().coerceIn(0, 255),
          green = ((255 - prefs.customGreen) * 0.35f + prefs.customBlue * 0.65f).toInt().coerceIn(0, 255),
          blue = ((255 - prefs.customBlue) * 0.45f + prefs.customRed * 0.55f).toInt().coerceIn(0, 255),
        )
      base to lerp(base, complementary, 0.55f)
    } else {
      Color(prefs.themePreset.primaryHex) to Color(prefs.themePreset.secondaryHex)
    }

  val step1 = primary
  val step2 = lerp(primary, secondary, 0.48f)
  val step3 = secondary
  val step4 = lerp(shiftHue(secondary, 44f), primary, 0.18f)

  val isClassic = prefs.uiSkin == UiSkin.CURRENT_APP
  val spectral =
    if (isClassic) {
      Brush.linearGradient(listOf(primary, lerp(primary, secondary, 0.35f)))
    } else {
      Brush.linearGradient(listOf(primary, secondary))
    }

  return if (isDark) {
    if (isClassic) {
      GlossyPalette(
        isDark = true,
        uiSkin = prefs.uiSkin,
        accentPrimary = primary,
        accentSecondary = secondary,
        themeStep1 = step1,
        themeStep2 = step2,
        themeStep3 = step3,
        themeStep4 = step4,
        spectralBrush = spectral,
        bgTop = Color(0xFF0A0F1A),
        bgBottom = Color(0xFF070B12),
        cardTop = Color(0xFF141C2B),
        cardBottom = Color(0xFF0E1522),
        rimLight = Color.White.copy(alpha = 0.14f),
        topSpecular = Color.White.copy(alpha = 0.05f),
        shadowColor = Color.Black.copy(alpha = 0.35f),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF94A3B8),
        gaugeTrack = Color.White.copy(alpha = 0.08f),
        danger = Color(0xFFF43F5E),
        success = Color(0xFF10B981),
        warning = Color(0xFFF59E0B),
      )
    } else {
      val bgTop = lerp(Color(0xFF070B14), primary, 0.22f)
      val bgBottom = lerp(Color(0xFF05070E), secondary, 0.16f)
      val cardTop = lerp(Color(0xFF172033), primary, 0.18f)
      val cardBottom = lerp(Color(0xFF0B101B), secondary, 0.09f)
      GlossyPalette(
        isDark = true,
        uiSkin = prefs.uiSkin,
        accentPrimary = primary,
        accentSecondary = secondary,
        themeStep1 = step1,
        themeStep2 = step2,
        themeStep3 = step3,
        themeStep4 = step4,
        spectralBrush = spectral,
        bgTop = bgTop,
        bgBottom = bgBottom,
        cardTop = cardTop,
        cardBottom = cardBottom,
        rimLight = Color.White.copy(alpha = 0.22f),
        topSpecular = Color.White.copy(alpha = 0.26f),
        shadowColor = primary.copy(alpha = 0.48f),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF94A3B8),
        gaugeTrack = Color.White.copy(alpha = 0.11f),
        danger = Color(0xFFF43F5E),
        success = Color(0xFF10B981),
        warning = Color(0xFFF59E0B),
      )
    }
  } else {
    if (isClassic) {
      GlossyPalette(
        isDark = false,
        uiSkin = prefs.uiSkin,
        accentPrimary = primary,
        accentSecondary = secondary,
        themeStep1 = step1,
        themeStep2 = step2,
        themeStep3 = step3,
        themeStep4 = step4,
        spectralBrush = spectral,
        bgTop = Color(0xFFF4F6FA),
        bgBottom = Color(0xFFE9EEF5),
        cardTop = Color(0xFFFFFFFF),
        cardBottom = Color(0xFFF8FAFC),
        rimLight = Color(0xFFCBD5E1),
        topSpecular = Color.White.copy(alpha = 0.30f),
        shadowColor = Color.Black.copy(alpha = 0.10f),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        gaugeTrack = Color(0xFF0F172A).copy(alpha = 0.08f),
        danger = Color(0xFFE11D48),
        success = Color(0xFF059669),
        warning = Color(0xFFD97706),
      )
    } else {
      val bgTop = lerp(Color(0xFFEEF4FF), primary, 0.12f)
      val bgBottom = lerp(Color(0xFFE2E8F0), secondary, 0.09f)
      val cardTop = Color(0xFFFFFFFF)
      val cardBottom = lerp(Color(0xFFF1F5F9), primary, 0.08f)
      GlossyPalette(
        isDark = false,
        uiSkin = prefs.uiSkin,
        accentPrimary = primary,
        accentSecondary = secondary,
        themeStep1 = step1,
        themeStep2 = step2,
        themeStep3 = step3,
        themeStep4 = step4,
        spectralBrush = spectral,
        bgTop = bgTop,
        bgBottom = bgBottom,
        cardTop = cardTop,
        cardBottom = cardBottom,
        rimLight = Color.White.copy(alpha = 0.94f),
        topSpecular = Color.White.copy(alpha = 0.80f),
        shadowColor = primary.copy(alpha = 0.30f),
        textPrimary = Color(0xFF0F172A),
        textSecondary = Color(0xFF475569),
        gaugeTrack = Color(0xFF0F172A).copy(alpha = 0.10f),
        danger = Color(0xFFE11D48),
        success = Color(0xFF059669),
        warning = Color(0xFFD97706),
      )
    }
  }
}
