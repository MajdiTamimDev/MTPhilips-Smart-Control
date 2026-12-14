package com.example

import com.example.audio.AudioEqFormula
import com.example.audio.EqPresetsCatalog
import com.example.audio.LocalQueueController
import com.example.audio.PlaybackStateTracker
import com.example.model.AudioProfileMode
import com.example.model.PlaybackVisualState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

  @Test
  fun `playback state tracker enforces idle blue playing green paused red without bounce-back`() {
    val tracker = PlaybackStateTracker()
    assertEquals(PlaybackVisualState.IDLE, tracker.state)

    // Single transient external blip must NOT flicker IDLE -> PLAYING
    assertEquals(
      PlaybackVisualState.IDLE,
      tracker.poll(hasLocalPlayer = false, localIsPlaying = false, externalMusicActive = true, isCallActive = false, nowMs = 1_000L),
    )
    assertEquals(
      PlaybackVisualState.IDLE,
      tracker.poll(hasLocalPlayer = false, localIsPlaying = false, externalMusicActive = false, isCallActive = false, nowMs = 2_000L),
    )

    // Dead external Play tap when nothing responds stays IDLE (no flicker)
    assertEquals(PlaybackVisualState.IDLE, tracker.onExternalButtonPressed(nowMs = 3_000L))
    assertEquals(
      PlaybackVisualState.IDLE,
      tracker.poll(hasLocalPlayer = false, localIsPlaying = false, externalMusicActive = false, isCallActive = false, nowMs = 3_500L),
    )

    // Active local track transitions IDLE -> PLAYING -> PAUSED -> PLAYING -> IDLE
    assertEquals(PlaybackVisualState.PLAYING, tracker.onLocalStarted())
    assertEquals(PlaybackVisualState.PAUSED, tracker.onLocalPaused(nowMs = 3_800L))
    assertEquals(
      PlaybackVisualState.PAUSED,
      tracker.poll(hasLocalPlayer = true, localIsPlaying = false, externalMusicActive = true, isCallActive = false, nowMs = 4_000L),
    )
    assertEquals(PlaybackVisualState.PLAYING, tracker.onLocalResumed(nowMs = 4_500L))
    assertEquals(PlaybackVisualState.IDLE, tracker.onLocalCompleted())

    // External playback starts (2 active polls) -> PAUSED via user press ignores tail decay for 5s
    assertEquals(
      PlaybackVisualState.IDLE,
      tracker.poll(hasLocalPlayer = false, localIsPlaying = false, externalMusicActive = true, isCallActive = false, nowMs = 10_000L),
    )
    assertEquals(
      PlaybackVisualState.PLAYING,
      tracker.poll(hasLocalPlayer = false, localIsPlaying = false, externalMusicActive = true, isCallActive = false, nowMs = 11_000L),
    )
    assertEquals(PlaybackVisualState.PAUSED, tracker.onExternalButtonPressed(nowMs = 12_000L))
    // Stale OS isMusicActive == true during pause lock window does NOT bounce back to PLAYING
    assertEquals(
      PlaybackVisualState.PAUSED,
      tracker.poll(hasLocalPlayer = false, localIsPlaying = false, externalMusicActive = true, isCallActive = false, nowMs = 13_000L),
    )
    assertEquals(
      PlaybackVisualState.PAUSED,
      tracker.poll(hasLocalPlayer = false, localIsPlaying = false, externalMusicActive = true, isCallActive = false, nowMs = 15_000L),
    )
    // Resume from PAUSED moves cleanly to PLAYING with grace window
    assertEquals(PlaybackVisualState.PLAYING, tracker.onExternalButtonPressed(nowMs = 16_000L))

    // Rapid double-tap inside debounce window does NOT flicker PLAYING <-> PAUSED
    assertEquals(PlaybackVisualState.PLAYING, tracker.onExternalButtonPressed(nowMs = 16_120L))
    assertEquals(PlaybackVisualState.PAUSED, tracker.onExternalButtonPressed(nowMs = 16_350L))
    assertEquals(PlaybackVisualState.PAUSED, tracker.onExternalButtonPressed(nowMs = 16_450L))
  }

  @Test
  fun `local queue advances continuously across tracks unless manually paused or stale`() {
    val queue = LocalQueueController<String>()
    queue.load(listOf("track_0.mp3", "track_1.mp3", "track_2.mp3"))

    val gen0 = queue.setActiveIndex(0)
    assertEquals(0, queue.index())
    assertEquals(1, queue.nextIndexAfterCompletion(gen0))

    val gen1 = queue.setActiveIndex(1)
    assertEquals(1, queue.index())
    // Stale completion callback from track 0 cannot hijack track 1
    assertNull(queue.nextIndexAfterCompletion(gen0))
    assertEquals(2, queue.nextIndexAfterCompletion(gen1))

    // Manual pause prevents unexpected track advance
    queue.markManuallyPaused()
    assertNull(queue.nextIndexAfterCompletion(gen1))

    // Resuming and advancing to final track ends cleanly at queue end
    val gen2 = queue.setActiveIndex(2)
    assertNull(queue.nextIndexAfterCompletion(gen2))

    // Resetting after natural queue end returns resume index to 0 for full continuous replay
    queue.resetToStartAfterCompletion()
    assertEquals(0, queue.resumeIndex())
    assertFalse(queue.isManuallyPaused())
  }

  @Test
  fun `exact bass boost values clamp strictly within 0 to 1000 without step rounding in media mode`() {
    val exact =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = EqPresetsCatalog.philipsPresets[1].bandsMb,
        selectedPresetIndex = 1,
        isCallActive = false,
        requestedBassBoost = 635,
        hearingBoostEnabled = false,
        deEssEnabled = false,
        spatialAudioEnabled = false,
      )
    assertEquals(635, exact.effectiveBassBoost)

    val overMax =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = List(EqPresetsCatalog.BAND_COUNT) { 0 },
        selectedPresetIndex = -1,
        isCallActive = false,
        requestedBassBoost = 1500,
        hearingBoostEnabled = false,
        deEssEnabled = false,
        spatialAudioEnabled = false,
      )
    assertEquals(1000, overMax.effectiveBassBoost)

    val belowMin =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = List(EqPresetsCatalog.BAND_COUNT) { 0 },
        selectedPresetIndex = -1,
        isCallActive = false,
        requestedBassBoost = -25,
        hearingBoostEnabled = false,
        deEssEnabled = false,
        spatialAudioEnabled = false,
      )
    assertEquals(0, belowMin.effectiveBassBoost)
  }
}
