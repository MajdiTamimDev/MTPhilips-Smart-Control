package com.example.audio

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import com.example.model.AudioDiagnostics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.roundToInt

data class CustomEqPreset(
  val id: String,
  val nameEn: String,
  val nameAr: String,
  // 5-band gains in millibels (-1200 .. +1200 mB = -12 dB .. +12 dB)
  val bandsMb: List<Int>,
)

object EqPresetsCatalog {
  val customPresets: List<CustomEqPreset> =
    listOf(
      CustomEqPreset("flat", "Flat", "متوازن", listOf(0, 0, 0, 0, 0)),
      CustomEqPreset("deep_bass", "Deep Bass", "جهير عميق", listOf(900, 500, 0, -100, 100)),
      CustomEqPreset("bass_plus", "Bass+", "جهير+", listOf(700, 400, 100, 0, 200)),
      CustomEqPreset("vocal", "Vocal", "صوت بشري", listOf(-200, 100, 600, 500, 100)),
      CustomEqPreset("treble", "Treble", "تريبل", listOf(-100, 0, 200, 600, 900)),
      CustomEqPreset("calls_hd", "Calls HD", "مكالمات HD", listOf(-400, 100, 700, 600, 200)),
      CustomEqPreset("hearing_plus", "Hearing+", "تعزيز السمع", listOf(100, 300, 600, 800, 700)),
      CustomEqPreset("studio", "Studio", "استوديو", listOf(300, 100, 0, 200, 400)),
      CustomEqPreset("night", "Night", "ليلي", listOf(300, 200, 100, -200, -400)),
    )
}

class Tat3020AudioEngine(context: Context) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

  private var equalizer: Equalizer? = null
  private var bassBoost: BassBoost? = null
  private var loudnessEnhancer: LoudnessEnhancer? = null

  private val _diagnostics = MutableStateFlow(AudioDiagnostics())
  val diagnostics: StateFlow<AudioDiagnostics> = _diagnostics.asStateFlow()

  private val _isMicMuted = MutableStateFlow(readSystemMicMute())
  val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

  init {
    reinitializeEffects()
  }

  fun reinitializeEffects() {
    releaseEffects()
    val errors = mutableListOf<String>()

    var eqAvailable = false
    var bandCount = 5
    var centerFreqs = listOf(60, 230, 910, 3600, 14000)
    val devicePresets = mutableListOf<String>()

    runCatching {
        val eq = Equalizer(0, 0)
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
        val bb = BassBoost(0, 0)
        bb.enabled = true
        bassBoost = bb
        bassAvailable = bb.strengthSupported
      }
      .onFailure { e -> errors.add("Bass: ${e.javaClass.simpleName}: ${e.message ?: "blocked"}") }

    var loudAvailable = false
    runCatching {
        val le = LoudnessEnhancer(0)
        le.enabled = false
        loudnessEnhancer = le
        loudAvailable = true
      }
      .onFailure { e ->
        errors.add("Loudness: ${e.javaClass.simpleName}: ${e.message ?: "blocked"}")
      }

    _diagnostics.value =
      AudioDiagnostics(
        equalizerAvailable = eqAvailable,
        bassBoostAvailable = bassAvailable,
        loudnessEnhancerAvailable = loudAvailable,
        globalSessionError = errors.takeIf { it.isNotEmpty() }?.joinToString(" | "),
        equalizerBandCount = bandCount,
        equalizerBandFreqHz = centerFreqs,
        devicePresets = devicePresets,
      )
  }

  fun releaseEffects() {
    runCatching { equalizer?.release() }
    runCatching { bassBoost?.release() }
    runCatching { loudnessEnhancer?.release() }
    equalizer = null
    bassBoost = null
    loudnessEnhancer = null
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

  fun applyFiveBandLevels(fiveBandsMb: List<Int>) {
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

  fun setBassBoostStrength(strength: Int) {
    val bb = bassBoost ?: return
    val clamped = strength.coerceIn(0, 1000)
    runCatching {
      bb.setStrength(clamped.toShort())
      bb.enabled = clamped > 0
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
