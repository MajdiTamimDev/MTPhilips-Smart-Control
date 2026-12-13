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
    val maxBands = List(EqPresetsCatalog.BAND_COUNT) { 1100 }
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
    assertEquals(EqPresetsCatalog.BAND_COUNT, boosted.effectiveBandsMb.size)
    assertTrue(boosted.effectiveBandsMb.all { it <= 1200 })

    val deEssed =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = List(EqPresetsCatalog.BAND_COUNT) { 0 },
        selectedPresetIndex = 0,
        isCallActive = false,
        requestedBassBoost = 0,
        hearingBoostEnabled = false,
        deEssEnabled = true,
        spatialAudioEnabled = false,
      )
    assertEquals(0, deEssed.effectiveBandsMb[0])
    assertTrue(deEssed.effectiveBandsMb[7] < 0)
    assertTrue(deEssed.effectiveBandsMb[8] < 0)
    assertTrue(deEssed.effectiveBandsMb[9] < 0)
    assertTrue(deEssed.deEssRatio > 2.0f)
    assertTrue(deEssed.recommendedInputGainDb >= 0f)
  }

  @Test
  fun `dynamics pre and post bands stay within clipping bounds and avoid harsh volume drop`() {
    val danceBands = EqPresetsCatalog.philipsPresets[EqPresetsCatalog.DANCE_PRESET_INDEX].bandsMb
    val extremeMedia =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = danceBands,
        selectedPresetIndex = EqPresetsCatalog.DANCE_PRESET_INDEX,
        isCallActive = false,
        requestedBassBoost = 1000,
        hearingBoostEnabled = true,
        deEssEnabled = false,
        spatialAudioEnabled = true,
      )

    for (i in 0 until EqPresetsCatalog.BAND_COUNT) {
      val combined = extremeMedia.preEqBandsDb[i] + extremeMedia.postEqBandsDb[i]
      assertTrue("Band $i exceeded [-12, +12] dB: $combined", combined in -12.01f..12.01f)
    }
    assertTrue(extremeMedia.recommendedInputGainDb >= -3.0f)
    assertTrue(extremeMedia.limiterThresholdDb <= 0f)

    val callProfile =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = danceBands,
        selectedPresetIndex = EqPresetsCatalog.DANCE_PRESET_INDEX,
        isCallActive = true,
        requestedBassBoost = 1000,
        hearingBoostEnabled = true,
        deEssEnabled = true,
        spatialAudioEnabled = true,
      )
    assertEquals(0, callProfile.effectiveBassBoost)
    assertFalse(callProfile.effectiveSpatialEnabled)
    assertTrue(callProfile.voiceLevelingRatio >= 2.5f)
    assertTrue(callProfile.deEssRatio >= 2.8f)
    assertTrue(callProfile.preEqBandsDb[0] < 0f)
  }

  @Test
  fun `pro dsp bass punch is blocked during active call and 5-band prefs migrate cleanly to 10 bands`() {
    val punchOffset = EqPresetsCatalog.PRO_BASS_PUNCH_INDEX - EqPresetsCatalog.PRO_DSP_OFFSET
    val punchBands = EqPresetsCatalog.proDspPresets[punchOffset].bandsMb

    val duringCall =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = punchBands,
        selectedPresetIndex = EqPresetsCatalog.PRO_BASS_PUNCH_INDEX,
        isCallActive = true,
        requestedBassBoost = 0,
        hearingBoostEnabled = false,
        deEssEnabled = false,
        spatialAudioEnabled = false,
      )
    assertTrue(duringCall.blockedDanceDuringCall)
    assertEquals(AudioEqFormula.CALLS_VOICE_CURVE_MB, duringCall.effectiveBandsMb)

    val migrated = EqPresetsCatalog.normalizeTenBands(listOf(600, 300, 0, 200, 400))
    assertEquals(EqPresetsCatalog.BAND_COUNT, migrated.size)
    assertEquals(600, migrated[0])
    assertEquals(400, migrated[9])
    assertTrue(migrated.all { it in -1200..1200 })
  }
}
