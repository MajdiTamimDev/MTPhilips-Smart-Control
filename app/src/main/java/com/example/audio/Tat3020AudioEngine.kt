package com.example.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.model.AudioDiagnostics
import com.example.model.AudioProfileMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.roundToInt

data class PhilipsEqPreset(
  val id: String,
  val nameEn: String,
  val nameAr: String,
  // 5-band gains in millibels (-1200 .. +1200 mB = -12 dB .. +12 dB)
  val bandsMb: List<Int>,
)

object EqPresetsCatalog {
  const val DANCE_PRESET_INDEX = 5

  // 6 Standard Philips Audio Presets
  val philipsPresets: List<PhilipsEqPreset> =
    listOf(
      PhilipsEqPreset("normal", "Normal", "عادي", listOf(0, 0, 0, 0, 0)),
      PhilipsEqPreset("rock", "Rock", "روك", listOf(500, 300, -100, 350, 550)),
      PhilipsEqPreset("pop", "Pop", "بوب", listOf(-150, 250, 450, 200, -100)),
      PhilipsEqPreset("jazz", "Jazz", "جاز", listOf(350, 200, -150, 250, 400)),
      PhilipsEqPreset("classic", "Classic", "كلاسيك", listOf(400, 250, -100, 200, 350)),
      PhilipsEqPreset("dance", "Dance", "دانس", listOf(750, 500, 100, 250, 500)),
    )
}

/**
 * Pure JVM equalizer and call/media profile calculator so unit tests can verify behavior directly.
 */
object AudioEqFormula {
  val CALLS_VOICE_CURVE_MB: List<Int> = listOf(-500, -100, 650, 600, 150)
  private val HEARING_BOOST_DELTA_MB: List<Int> = listOf(150, 350, 550, 450, 250)
  private val DE_ESS_DELTA_MB: List<Int> = listOf(0, 0, -50, -350, -450)

  data class ComputedAudioProfile(
    val effectiveBandsMb: List<Int>,
    val effectiveBassBoost: Int,
    val effectiveSpatialEnabled: Boolean,
    val profileMode: AudioProfileMode,
    val blockedDanceDuringCall: Boolean,
  )

  fun computeEffectiveProfile(
    mediaBandsMb: List<Int>,
    selectedPresetIndex: Int,
    isCallActive: Boolean,
    requestedBassBoost: Int,
    hearingBoostEnabled: Boolean,
    deEssEnabled: Boolean,
    spatialAudioEnabled: Boolean,
  ): ComputedAudioProfile {
    val safeMedia =
      if (mediaBandsMb.size == 5) mediaBandsMb.map { it.coerceIn(-1200, 1200) }
      else listOf(0, 0, 0, 0, 0)

    if (isCallActive) {
      // Strictly block Dance and heavy bass during active calls; switch the same EQ engine to voice clarity
      val voiceBands = CALLS_VOICE_CURVE_MB.toMutableList()
      if (hearingBoostEnabled) {
        // Focus speech clarity boost on voice frequencies (230Hz - 3.6kHz) without adding sub-bass boom
        voiceBands[1] += 150
        voiceBands[2] += 300
        voiceBands[3] += 250
      }
      if (deEssEnabled) {
        for (i in 0 until 5) voiceBands[i] += DE_ESS_DELTA_MB[i]
      }
      val danceOrBassRequested =
        selectedPresetIndex == EqPresetsCatalog.DANCE_PRESET_INDEX || requestedBassBoost > 0
      return ComputedAudioProfile(
        effectiveBandsMb = voiceBands.map { it.coerceIn(-1200, 1200) },
        effectiveBassBoost = 0,
        effectiveSpatialEnabled = false,
        profileMode = AudioProfileMode.CALLS,
        blockedDanceDuringCall = danceOrBassRequested,
      )
    }

    val mediaAdjusted = safeMedia.toMutableList()
    if (hearingBoostEnabled) {
      for (i in 0 until 5) mediaAdjusted[i] += HEARING_BOOST_DELTA_MB[i]
    }
    if (deEssEnabled) {
      for (i in 0 until 5) mediaAdjusted[i] += DE_ESS_DELTA_MB[i]
    }
    return ComputedAudioProfile(
      effectiveBandsMb = mediaAdjusted.map { it.coerceIn(-1200, 1200) },
      effectiveBassBoost = requestedBassBoost.coerceIn(0, 1000),
      effectiveSpatialEnabled = spatialAudioEnabled,
      profileMode = AudioProfileMode.MEDIA,
      blockedDanceDuringCall = false,
    )
  }
}

class Tat3020AudioEngine(private val context: Context) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

  private var equalizer: Equalizer? = null
  private var bassBoost: BassBoost? = null
  private var loudnessEnhancer: LoudnessEnhancer? = null
  private var virtualizer: Virtualizer? = null
  private var mediaPlayer: MediaPlayer? = null
  private var activeEffectSessionId: Int = 0

  private val _diagnostics = MutableStateFlow(AudioDiagnostics())
  val diagnostics: StateFlow<AudioDiagnostics> = _diagnostics.asStateFlow()

  private val _isMicMuted = MutableStateFlow(readSystemMicMute())
  val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

  private val _isCallAudioActive = MutableStateFlow(detectSystemCallActive())
  val isCallAudioActive: StateFlow<Boolean> = _isCallAudioActive.asStateFlow()

  private val _localTrackTitle = MutableStateFlow<String?>(null)
  val localTrackTitle: StateFlow<String?> = _localTrackTitle.asStateFlow()

  private val _isLocalPlaying = MutableStateFlow(false)
  val isLocalPlaying: StateFlow<Boolean> = _isLocalPlaying.asStateFlow()

  private var lastMediaBandsMb: List<Int> = listOf(0, 0, 0, 0, 0)
  private var lastPresetIndex: Int = 0
  private var lastRequestedBassBoost: Int = 0
  private var lastHearingBoost: Boolean = false
  private var lastDeEss: Boolean = false
  private var lastSpatialAudio: Boolean = false

  private val modeChangedListener: Any? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      AudioManager.OnModeChangedListener { mode ->
        val active =
          mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE ||
            isTelephonyCallActive()
        if (_isCallAudioActive.value != active) {
          _isCallAudioActive.value = active
          reapplyLastProfile()
        }
      }
    } else {
      null
    }

  init {
    reinitializeEffects(sessionId = 0)
    val listener = modeChangedListener
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && listener is AudioManager.OnModeChangedListener) {
      runCatching {
        audioManager.addOnModeChangedListener(ContextCompat.getMainExecutor(context), listener)
      }
    }
  }

  fun reinitializeEffects(sessionId: Int = activeEffectSessionId) {
    releaseEffects()
    activeEffectSessionId = sessionId
    val errors = mutableListOf<String>()

    var eqAvailable = false
    var bandCount = 5
    var centerFreqs = listOf(60, 230, 910, 3600, 14000)
    val devicePresets = mutableListOf<String>()

    runCatching {
        val eq = Equalizer(0, sessionId)
        eq.enabled = true
        equalizer = eq
        eqAvailable = true
        val numBands = eq.numberOfBands.toInt().coerceAtLeast(1)
        bandCount = numBands
        centerFreqs = (0 until numBands).map { b -> (eq.getCenterFreq(b.toShort()) / 1000) }
        val presetCount = eq.numberOfPresets.toInt().coerceAtLeast(0)
        for (i in 0 until presetCount) {
          devicePresets.add(eq.getPresetName(i.toShort()))
        }
      }
      .onFailure { e -> errors.add("EQ: ${e.javaClass.simpleName}: ${e.message ?: "blocked"}") }

    var bassAvailable = false
    runCatching {
        val bb = BassBoost(0, sessionId)
        bb.enabled = false
        bassBoost = bb
        bassAvailable = bb.strengthSupported
      }
      .onFailure { e -> errors.add("Bass: ${e.javaClass.simpleName}: ${e.message ?: "blocked"}") }

    var loudAvailable = false
    runCatching {
        val le = LoudnessEnhancer(sessionId)
        le.enabled = false
        loudnessEnhancer = le
        loudAvailable = true
      }
      .onFailure { e ->
        errors.add("Loudness: ${e.javaClass.simpleName}: ${e.message ?: "blocked"}")
      }

    var virtAvailable = false
    runCatching {
        val v = Virtualizer(0, sessionId)
        v.enabled = false
        virtualizer = v
        virtAvailable = v.strengthSupported
      }
      .onFailure { e ->
        errors.add("Spatial: ${e.javaClass.simpleName}: ${e.message ?: "blocked"}")
      }

    _diagnostics.update { current ->
      current.copy(
        equalizerAvailable = eqAvailable,
        bassBoostAvailable = bassAvailable,
        loudnessEnhancerAvailable = loudAvailable,
        virtualizerAvailable = virtAvailable,
        globalSessionError = errors.takeIf { it.isNotEmpty() }?.joinToString(" | "),
        equalizerBandCount = bandCount,
        equalizerBandFreqHz = centerFreqs,
        devicePresets = devicePresets,
      )
    }
    reapplyLastProfile()
  }

  fun playLocalAudioUri(uri: Uri, displayName: String? = null): Boolean {
    val resolvedName = displayName ?: queryDisplayName(uri) ?: uri.lastPathSegment ?: "Audio Track"
    stopLocalAudio()
    return runCatching {
        val mp =
          MediaPlayer().apply {
            setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
            )
            setDataSource(context, uri)
            prepare()
            setOnCompletionListener { _isLocalPlaying.value = false }
            start()
          }
        mediaPlayer = mp
        _localTrackTitle.value = resolvedName
        _isLocalPlaying.value = true
        // If Session 0 was restricted by OEM firmware, attach effects to local player's session
        if (!_diagnostics.value.equalizerAvailable) {
          reinitializeEffects(mp.audioSessionId)
        } else {
          reapplyLastProfile()
        }
        true
      }
      .getOrElse {
        _localTrackTitle.value = null
        _isLocalPlaying.value = false
        false
      }
  }

  fun toggleLocalPlayPause(): Boolean {
    val mp = mediaPlayer ?: return false
    return runCatching {
        if (mp.isPlaying) {
          mp.pause()
          _isLocalPlaying.value = false
        } else {
          mp.start()
          _isLocalPlaying.value = true
        }
        true
      }
      .getOrDefault(false)
  }

  fun stopLocalAudio() {
    runCatching { mediaPlayer?.stop() }
    runCatching { mediaPlayer?.release() }
    mediaPlayer = null
    _isLocalPlaying.value = false
  }

  private fun queryDisplayName(uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
          val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }
      }
      .getOrNull()
  }

  fun releaseEffects() {
    runCatching { equalizer?.release() }
    runCatching { bassBoost?.release() }
    runCatching { loudnessEnhancer?.release() }
    runCatching { virtualizer?.release() }
    equalizer = null
    bassBoost = null
    loudnessEnhancer = null
    virtualizer = null
  }

  fun refreshCallState(): Boolean {
    val active = detectSystemCallActive()
    if (_isCallAudioActive.value != active) {
      _isCallAudioActive.value = active
      reapplyLastProfile()
    }
    return active
  }

  fun setVolumePercent(percent: Int) {
    val clamped = percent.coerceIn(0, 150)
    val streamPercent = clamped.coerceAtMost(100)

    applyStreamVolume(AudioManager.STREAM_MUSIC, streamPercent)
    applyStreamVolume(AudioManager.STREAM_VOICE_CALL, streamPercent)

    val le = loudnessEnhancer
    if (le != null) {
      runCatching {
        if (clamped > 100) {
          // Strict hearing-safety cap: +6 dB = 600 mB max
          val gainMb = (((clamped - 100) / 50f) * 600f).roundToInt().coerceIn(0, 600)
          le.setTargetGain(gainMb)
          le.enabled = gainMb > 0
        } else {
          le.setTargetGain(0)
          le.enabled = false
        }
      }
    }
  }

  private fun applyStreamVolume(streamType: Int, percent: Int) {
    runCatching {
      val min =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          audioManager.getStreamMinVolume(streamType)
        } else {
          0
        }
      val max = audioManager.getStreamMaxVolume(streamType)
      val target = (min + ((max - min) * (percent / 100f))).roundToInt().coerceIn(min, max)
      audioManager.setStreamVolume(streamType, target, 0)
    }
  }

  fun applyAudioProfile(
    mediaBandsMb: List<Int>,
    selectedPresetIndex: Int,
    bassBoostStrength: Int,
    hearingBoostEnabled: Boolean,
    deEssEnabled: Boolean,
    spatialAudioEnabled: Boolean,
  ) {
    lastMediaBandsMb = if (mediaBandsMb.size == 5) mediaBandsMb else listOf(0, 0, 0, 0, 0)
    lastPresetIndex = selectedPresetIndex
    lastRequestedBassBoost = bassBoostStrength.coerceIn(0, 1000)
    lastHearingBoost = hearingBoostEnabled
    lastDeEss = deEssEnabled
    lastSpatialAudio = spatialAudioEnabled

    val callActive = detectSystemCallActive()
    _isCallAudioActive.value = callActive

    val computed =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = lastMediaBandsMb,
        selectedPresetIndex = lastPresetIndex,
        isCallActive = callActive,
        requestedBassBoost = lastRequestedBassBoost,
        hearingBoostEnabled = lastHearingBoost,
        deEssEnabled = lastDeEss,
        spatialAudioEnabled = lastSpatialAudio,
      )

    applyFiveBandLevelsInternal(computed.effectiveBandsMb)
    setBassBoostStrengthInternal(computed.effectiveBassBoost)
    setSpatialStrengthInternal(computed.effectiveSpatialEnabled)

    _diagnostics.update {
      it.copy(
        activeAudioProfile = computed.profileMode,
        blockedDanceDuringCall = computed.blockedDanceDuringCall,
      )
    }
  }

  private fun reapplyLastProfile() {
    val computed =
      AudioEqFormula.computeEffectiveProfile(
        mediaBandsMb = lastMediaBandsMb,
        selectedPresetIndex = lastPresetIndex,
        isCallActive = _isCallAudioActive.value,
        requestedBassBoost = lastRequestedBassBoost,
        hearingBoostEnabled = lastHearingBoost,
        deEssEnabled = lastDeEss,
        spatialAudioEnabled = lastSpatialAudio,
      )
    applyFiveBandLevelsInternal(computed.effectiveBandsMb)
    setBassBoostStrengthInternal(computed.effectiveBassBoost)
    setSpatialStrengthInternal(computed.effectiveSpatialEnabled)
    _diagnostics.update {
      it.copy(
        activeAudioProfile = computed.profileMode,
        blockedDanceDuringCall = computed.blockedDanceDuringCall,
      )
    }
  }

  private fun applyFiveBandLevelsInternal(fiveBandsMb: List<Int>) {
    if (fiveBandsMb.size != 5) return
    val eq = equalizer ?: return
    runCatching {
      val range = eq.bandLevelRange
      val minMb = range[0].toInt()
      val maxMb = range[1].toInt()
      val deviceBands = eq.numberOfBands.toInt()
      val refFreqs = intArrayOf(60, 230, 910, 3600, 14000)

      for (b in 0 until deviceBands) {
        val bandShort = b.toShort()
        val centerHz = (eq.getCenterFreq(bandShort) / 1000).coerceAtLeast(20)
        val interpolated = interpolateGain(centerHz, refFreqs, fiveBandsMb)
        val clamped = interpolated.coerceIn(minMb, maxMb).toShort()
        eq.setBandLevel(bandShort, clamped)
      }
      eq.enabled = true
    }
  }

  fun applyDevicePreset(devicePresetIndex: Int): List<Int>? {
    val eq = equalizer ?: return null
    return runCatching {
        eq.usePreset(devicePresetIndex.toShort())
        eq.enabled = true
        val numBands = eq.numberOfBands.toInt()
        val refFreqs = intArrayOf(60, 230, 910, 3600, 14000)
        val bandFreqs = (0 until numBands).map { eq.getCenterFreq(it.toShort()) / 1000 }
        val bandLevels = (0 until numBands).map { eq.getBandLevel(it.toShort()).toInt() }
        refFreqs.map { targetHz ->
          var bestIdx = 0
          var bestDiff = Int.MAX_VALUE
          for (i in bandFreqs.indices) {
            val diff = abs(bandFreqs[i] - targetHz)
            if (diff < bestDiff) {
              bestDiff = diff
              bestIdx = i
            }
          }
          bandLevels.getOrElse(bestIdx) { 0 }.coerceIn(-1200, 1200)
        }
      }
      .getOrNull()
  }

  private fun setBassBoostStrengthInternal(strength: Int) {
    val bb = bassBoost ?: return
    val clamped = strength.coerceIn(0, 1000)
    runCatching {
      bb.setStrength(clamped.toShort())
      bb.enabled = clamped > 0
    }
  }

  private fun setSpatialStrengthInternal(enabled: Boolean) {
    val v = virtualizer ?: return
    runCatching {
      v.setStrength(if (enabled) 700.toShort() else 0.toShort())
      v.enabled = enabled
    }
  }

  fun refreshMicMuteState(): Boolean {
    val muted = readSystemMicMute()
    _isMicMuted.value = muted
    return muted
  }

  fun toggleMicMute(): Boolean {
    val target = !readSystemMicMute()
    runCatching { audioManager.isMicrophoneMute = target }
    val actual = readSystemMicMute()
    _isMicMuted.value = actual
    return actual
  }

  private fun readSystemMicMute(): Boolean {
    return runCatching { audioManager.isMicrophoneMute }.getOrDefault(false)
  }

  private fun detectSystemCallActive(): Boolean {
    val mode = runCatching { audioManager.mode }.getOrDefault(AudioManager.MODE_NORMAL)
    val audioInCall =
      mode == AudioManager.MODE_IN_CALL ||
        mode == AudioManager.MODE_IN_COMMUNICATION ||
        mode == AudioManager.MODE_RINGTONE
    return audioInCall || isTelephonyCallActive()
  }

  @SuppressLint("MissingPermission")
  private fun isTelephonyCallActive(): Boolean {
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED
    if (!granted) return false
    @Suppress("DEPRECATION")
    val state = runCatching { telephonyManager?.callState }.getOrNull() ?: TelephonyManager.CALL_STATE_IDLE
    return state != TelephonyManager.CALL_STATE_IDLE
  }

  private fun interpolateGain(centerHz: Int, refFreqs: IntArray, gains: List<Int>): Int {
    if (centerHz <= refFreqs.first()) return gains.first()
    if (centerHz >= refFreqs.last()) return gains.last()
    for (i in 0 until refFreqs.size - 1) {
      val f0 = refFreqs[i]
      val f1 = refFreqs[i + 1]
      if (centerHz in f0..f1) {
        val t = (centerHz - f0).toFloat() / (f1 - f0).toFloat()
        return (gains[i] + t * (gains[i + 1] - gains[i])).roundToInt()
      }
    }
    return 0
  }
}
