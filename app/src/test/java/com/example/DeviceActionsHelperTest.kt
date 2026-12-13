package com.example

import com.example.system.DeviceActionsHelper
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceActionsHelperTest {

  @Test
  fun filtersOutTermuxAudioLabAndFileUtilities() {
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("com.termux", "Termux"))
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("com.termux.api", "Termux:API"))
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("com.hitrolab.audioeditor", "AudioLab"))
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("com.example.someapp", "AudioLab Editor"))
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("com.sec.android.app.myfiles", "My Files"))
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("com.sec.android.app.voicenote", "Voice Recorder"))
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("com.whatsapp", "WhatsApp"))
  }

  @Test
  fun keepsGenuineMusicPlayers() {
    assertFalse(DeviceActionsHelper.isLikelyNonPlayerUtility("com.sec.android.app.music", "Samsung Music"))
    assertFalse(DeviceActionsHelper.isLikelyNonPlayerUtility("com.spotify.music", "Spotify"))
    assertFalse(DeviceActionsHelper.isLikelyNonPlayerUtility("com.google.android.apps.youtube.music", "YT Music"))
    assertFalse(DeviceActionsHelper.isLikelyNonPlayerUtility("org.videolan.vlc", "VLC"))
    assertFalse(DeviceActionsHelper.isLikelyNonPlayerUtility("com.maxmpz.audioplayer", "Poweramp"))
    assertFalse(DeviceActionsHelper.isLikelyNonPlayerUtility("in.krosbits.musicolet", "Musicolet"))
    assertFalse(DeviceActionsHelper.isLikelyNonPlayerUtility("com.aimp.player", "AIMP"))
  }
}
