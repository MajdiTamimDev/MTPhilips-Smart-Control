package com.example

import com.example.audio.Tat3020AudioEngine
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
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("com.google.android.apps.nbu.files", "Files by Google"))
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("com.android.browser", "Browser"))
    assertTrue(DeviceActionsHelper.isLikelyNonPlayerUtility("org.mozilla.firefox", "Firefox"))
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
    assertFalse(DeviceActionsHelper.isLikelyNonPlayerUtility("com.jetappfactory.jetaudioplus", "jetAudio+"))
    assertFalse(DeviceActionsHelper.isLikelyNonPlayerUtility("com.mxtech.videoplayer.ad", "MX Player"))
  }

  @Test
  fun folderImportIdentifiesPlayableAudioFilesOnly() {
    assertTrue(Tat3020AudioEngine.isAudioDocument("audio/mpeg", "track01.mp3"))
    assertTrue(Tat3020AudioEngine.isAudioDocument("application/ogg", "voice.ogg"))
    assertTrue(Tat3020AudioEngine.isAudioDocument("application/octet-stream", "lossless.flac"))
    assertTrue(Tat3020AudioEngine.isAudioDocument(null, "podcast.m4a"))
    assertFalse(Tat3020AudioEngine.isAudioDocument("text/plain", "notes.txt"))
    assertFalse(Tat3020AudioEngine.isAudioDocument("image/jpeg", "cover.jpg"))
    assertFalse(Tat3020AudioEngine.isAudioDocument("application/pdf", "manual.pdf"))
  }
}
