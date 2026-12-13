package com.example

import com.example.audio.AudioEqFormula
import com.example.audio.EqPresetsCatalog
import com.example.model.AudioProfileMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEqFormulaTest {

  @Test
  fun `media mode preserves Dance preset and BassBoost and restores after call ends`() {
    val danceBands = EqPresetsCatalog.philipsPresets[EqPresetsCatalog.DANCE_PRESET_INDEX].bandsMb

    val inMedia =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = danceBands,
        selectedPresetIndex = EqPresetsCatalog.DANCE_PRESET_INDEX,
        isCallActive = false,
        requestedBassBoost = 650,
        hearingBoostEnabled = false,
        deEssEnabled = false,
        spatialAudioEnabled = true,
      )
    assertEquals(AudioProfileMode.MEDIA, inMedia.profileMode)
    assertEquals(danceBands, inMedia.effectiveBandsMb)
    assertEquals(650, inMedia.effectiveBassBoost)
    assertTrue(inMedia.effectiveSpatialEnabled)
    assertFalse(inMedia.blockedDanceDuringCall)

    val duringCall =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = danceBands,
        selectedPresetIndex = EqPresetsCatalog.DANCE_PRESET_INDEX,
        isCallActive = true,
        requestedBassBoost = 650,
        hearingBoostEnabled = false,
        deEssEnabled = false,
        spatialAudioEnabled = true,
      )
    assertEquals(AudioProfileMode.CALLS, duringCall.profileMode)
    assertEquals(AudioEqFormula.CALLS_VOICE_CURVE_MB, duringCall.effectiveBandsMb)
    assertEquals(0, duringCall.effectiveBassBoost)
    assertFalse(duringCall.effectiveSpatialEnabled)
    assertTrue(duringCall.blockedDanceDuringCall)

    val afterCall =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = danceBands,
        selectedPresetIndex = EqPresetsCatalog.DANCE_PRESET_INDEX,
        isCallActive = false,
        requestedBassBoost = 650,
        hearingBoostEnabled = false,
        deEssEnabled = false,
        spatialAudioEnabled = true,
      )
    assertEquals(AudioProfileMode.MEDIA, afterCall.profileMode)
    assertEquals(danceBands, afterCall.effectiveBandsMb)
    assertEquals(650, afterCall.effectiveBassBoost)
    assertTrue(afterCall.effectiveSpatialEnabled)
  }

  @Test
  fun `hearing boost and de-ess clamp safely within 12dB bounds`() {
    val maxBands = listOf(1100, 1100, 1100, 1100, 1100)
    val boosted =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = maxBands,
        selectedPresetIndex = 0,
        isCallActive = false,
        requestedBassBoost = 0,
        hearingBoostEnabled = true,
        deEssEnabled = false,
        spatialAudioEnabled = false,
      )
    assertTrue(boosted.effectiveBandsMb.all { it <= 1200 })

    val deEssed =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = listOf(0, 0, 0, 0, 0),
        selectedPresetIndex = 0,
        isCallActive = false,
        requestedBassBoost = 0,
        hearingBoostEnabled = false,
        deEssEnabled = true,
        spatialAudioEnabled = false,
      )
    assertTrue(deEssed.effectiveBandsMb[3] < 0)
    assertTrue(deEssed.effectiveBandsMb[4] < 0)
  }
}
