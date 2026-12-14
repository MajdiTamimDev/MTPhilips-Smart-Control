package com.example.audio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.example.model.AudioDiagnostics
import com.example.model.AudioProfileMode
import com.example.model.PlaybackVisualState
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.roundToInt

data class LocalAudioTrack(
  val uri: Uri,
  val title: String,
)

data class PhilipsEqPreset(
  val id: String,
  val nameEn: String,
  val nameAr: String,
  // 10-band gains in millibels (-1200 .. +1200 mB = -12 dB .. +12 dB)
  val bandsMb: List<Int>,
)

object EqPresetsCatalog {
  const val BAND_COUNT = 10
  const val DANCE_PRESET_INDEX = 5
  const val PRO_DSP_OFFSET = 12
  const val PRO_BASS_PUNCH_INDEX = 13

  val BAND_FREQS_HZ: IntArray = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
  val BAND_SHORT_LABELS: List<String> =
    listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

  private val LEGACY_FIVE_BAND_HZ = intArrayOf(60, 230, 910, 3600, 14000)

  // 6 Standard Philips Audio Presets (10-band curves)
  val philipsPresets: List<PhilipsEqPreset> =
    listOf(
      PhilipsEqPreset("normal", "Normal", "عادي", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
      PhilipsEqPreset("rock", "Rock", "روك", listOf(500, 450, 300, 100, -100, 0, 200, 350, 500, 550)),
      PhilipsEqPreset("pop", "Pop", "بوب", listOf(-150, -50, 150, 250, 400, 450, 300, 150, -50, -100)),
      PhilipsEqPreset("jazz", "Jazz", "جاز", listOf(350, 300, 200, 50, -150, -50, 150, 250, 350, 400)),
      PhilipsEqPreset("classic", "Classic", "كلاسيك", listOf(400, 350, 250, 100, -100, -50, 100, 200, 300, 350)),
      PhilipsEqPreset("dance", "Dance", "دانس", listOf(750, 650, 500, 300, 100, 100, 200, 300, 450, 500)),
    )

  // 6 Professional Studio DSP Presets (Android Multi-Band DSP curves — no external licensed binaries)
  val proDspPresets: List<PhilipsEqPreset> =
    listOf(
      PhilipsEqPreset("vocal_clarity", "Vocal Clarity", "وضوح الصوت", listOf(-250, -150, -50, 150, 350, 500, 550, 450, 200, 50)),
      PhilipsEqPreset("bass_punch", "Bass Punch", "قوة البيس", listOf(700, 600, 450, 250, 50, 0, 50, 150, 200, 150)),
      PhilipsEqPreset("live_stage", "Live Stage", "مسرح حي", listOf(300, 250, 150, 50, 150, 250, 400, 450, 500, 450)),
      PhilipsEqPreset("cinema_wide", "Cinema Wide", "سينما عريض", listOf(550, 450, 300, 150, 200, 300, 400, 350, 450, 500)),
      PhilipsEqPreset("acoustic", "Acoustic", "أكوستيك", listOf(200, 150, 100, 150, 250, 200, 300, 350, 300, 200)),
      PhilipsEqPreset("podcast", "Podcast", "بودكاست", listOf(-400, -250, -100, 150, 400, 550, 500, 300, 0, -150)),
    )

  fun isHeavyBassPreset(presetIndex: Int): Boolean =
    presetIndex == DANCE_PRESET_INDEX || presetIndex == PRO_BASS_PUNCH_INDEX

  /**
   * Migrates saved 5-band preferences seamlessly to 10-band curves, or validates 10-band curves.
   */
  fun normalizeTenBands(raw: List<Int>): List<Int> {
    if (raw.size == BAND_COUNT) {
      return raw.map { it.coerceIn(-1200, 1200) }
    }
    if (raw.size == 5) {
      val clamped = raw.map { it.coerceIn(-1200, 1200) }
      return BAND_FREQS_HZ.map { targetHz ->
        interpolateBandGain(targetHz, LEGACY_FIVE_BAND_HZ, clamped).coerceIn(-1200, 1200)
      }
    }
    return List(BAND_COUNT) { 0 }
  }

  internal fun interpolateBandGain(centerHz: Int, refFreqs: IntArray, gains: List<Int>): Int {
    if (gains.isEmpty() || refFreqs.isEmpty()) return 0
    if (centerHz <= refFreqs.first()) return gains.first()
    if (centerHz >= refFreqs.last()) return gains.last()
    for (i in 0 until refFreqs.size - 1) {
      val f0 = refFreqs[i]
      val f1 = refFreqs[i + 1]
      if (centerHz in f0..f1) {
        val t = (centerHz - f0).toFloat() / (f1 - f0).toFloat().coerceAtLeast(1f)
        return (gains[i] + t * (gains[i + 1] - gains[i])).roundToInt()
      }
    }
    return 0
  }
}

/**
 * Pure JVM 10-band equalizer, dynamics headroom, and call/media profile calculator so unit tests
 * can verify frequency shaping, clipping protection, and call/media restoration directly.
 */
object AudioEqFormula {
  // 10-band call clarity curve: attenuates 31-250Hz rumble, boosts speech intelligibility 500Hz-4kHz
  val CALLS_VOICE_CURVE_MB: List<Int> =
    listOf(-600, -500, -300, -100, 250, 600, 700, 550, 150, -100)

  // Focused speech/hearing clarity curve (trims sub-bass rumble, lifts 1kHz-4kHz articulation)
  private val HEARING_BOOST_DELTA_MB: List<Int> =
    listOf(-100, -50, 0, 150, 300, 450, 550, 500, 250, 100)

  // Realistic sibilance taming targeting 4kHz-16kHz without dulling mid vocals
  private val DE_ESS_DELTA_MB: List<Int> =
    listOf(0, 0, 0, 0, 0, -50, -100, -350, -500, -400)

  data class ComputedAudioProfile(
    val effectiveBandsMb: List<Int>,
    val effectiveBassBoost: Int,
    val effectiveSpatialEnabled: Boolean,
    val profileMode: AudioProfileMode,
    val blockedDanceDuringCall: Boolean,
    val preEqBandsDb: List<Float> = effectiveBandsMb.map { it / 100f },
    val postEqBandsDb: List<Float> = List(EqPresetsCatalog.BAND_COUNT) { 0f },
    val recommendedInputGainDb: Float = 0f,
    val limiterThresholdDb: Float = -1.0f,
    val deEssRatio: Float = 1.5f,
    val voiceLevelingRatio: Float = 1.4f,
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
    val safeMedia = EqPresetsCatalog.normalizeTenBands(mediaBandsMb)
    val bandCount = EqPresetsCatalog.BAND_COUNT

    if (isCallActive) {
      val voiceEffective = CALLS_VOICE_CURVE_MB.toMutableList()
      val postDeltasMb = MutableList(bandCount) { 0 }

      if (hearingBoostEnabled) {
        // Focus speech clarity boost on 500Hz - 4kHz without adding low-end boom
        postDeltasMb[4] += 150
        postDeltasMb[5] += 250
        postDeltasMb[6] += 300
        postDeltasMb[7] += 250
      }
      if (deEssEnabled) {
        for (i in 0 until bandCount) postDeltasMb[i] += DE_ESS_DELTA_MB[i]
      }
      for (i in 0 until bandCount) {
        voiceEffective[i] = (voiceEffective[i] + postDeltasMb[i]).coerceIn(-1200, 1200)
      }

      val preDb = CALLS_VOICE_CURVE_MB.map { it / 100f }
      val postDb =
        (0 until bandCount).map { i ->
          val totalClamped = (preDb[i] + postDeltasMb[i] / 100f).coerceIn(-12f, 12f)
          totalClamped - preDb[i]
        }

      val heavyRequested =
        EqPresetsCatalog.isHeavyBassPreset(selectedPresetIndex) || requestedBassBoost > 0
      return ComputedAudioProfile(
        effectiveBandsMb = voiceEffective,
        effectiveBassBoost = 0,
        effectiveSpatialEnabled = false,
        profileMode = AudioProfileMode.CALLS,
        blockedDanceDuringCall = heavyRequested,
        preEqBandsDb = preDb,
        postEqBandsDb = postDb,
        recommendedInputGainDb = 0.6f,
        limiterThresholdDb = -1.5f,
        deEssRatio = if (deEssEnabled) 3.0f else 1.8f,
        voiceLevelingRatio = if (hearingBoostEnabled) 2.8f else 2.5f,
      )
    }

    val safeBass = requestedBassBoost.coerceIn(0, 1000)
    val mediaAdjusted = safeMedia.toMutableList()
    val postDeltasMb = MutableList(bandCount) { 0 }

    if (hearingBoostEnabled) {
      for (i in 0 until bandCount) {
        mediaAdjusted[i] += HEARING_BOOST_DELTA_MB[i]
        postDeltasMb[i] += HEARING_BOOST_DELTA_MB[i]
      }
    }
    if (deEssEnabled) {
      for (i in 0 until bandCount) {
        mediaAdjusted[i] += DE_ESS_DELTA_MB[i]
        postDeltasMb[i] += DE_ESS_DELTA_MB[i]
      }
    }

    // Smooth sub-bass & mid-bass shelf for DynamicsProcessing stage (31Hz, 62Hz, 125Hz)
    val bassFactor = safeBass / 1000f
    val postBassShelvesDb =
      floatArrayOf(
        4.2f * bassFactor, // 31Hz
        3.2f * bassFactor, // 62Hz
        1.6f * bassFactor, // 125Hz
        0f,
        0f,
        0f,
        0f,
        0f,
        if (spatialAudioEnabled && !deEssEnabled) 0.5f else 0f, // 8kHz airy presence
        if (spatialAudioEnabled && !deEssEnabled) 0.8f else 0f, // 16kHz soundstage sparkle
      )

    val preDb = safeMedia.map { it / 100f }
    val boundedPostDb =
      (0 until bandCount).map { i ->
        val rawPost = (postDeltasMb[i] / 100f) + postBassShelvesDb[i]
        val total = (preDb[i] + rawPost).coerceIn(-12f, 12f)
        total - preDb[i]
      }

    // Smooth Equal-Loudness + Headroom Compensation:
    // Prevents sudden loudness drops on negative curves while softly trimming extreme positive peaks.
    val combinedDb = (0 until bandCount).map { i -> preDb[i] + boundedPostDb[i] }
    val peakDb = combinedDb.maxOrNull() ?: 0f
    val avgDb = combinedDb.average().toFloat()
    val softHeadroomDb = if (peakDb > 5.0f) -((peakDb - 5.0f) * 0.36f).coerceIn(0f, 3.0f) else 0f
    val negativeMakeupDb = if (avgDb < -0.5f) ((-avgDb - 0.5f) * 0.55f).coerceIn(0f, 2.2f) else 0f
    val recommendedInputGainDb = (softHeadroomDb + negativeMakeupDb).coerceIn(-3.0f, 2.2f)

    return ComputedAudioProfile(
      effectiveBandsMb = mediaAdjusted.map { it.coerceIn(-1200, 1200) },
      effectiveBassBoost = safeBass,
      effectiveSpatialEnabled = spatialAudioEnabled,
      profileMode = AudioProfileMode.MEDIA,
      blockedDanceDuringCall = false,
      preEqBandsDb = preDb,
      postEqBandsDb = boundedPostDb,
      recommendedInputGainDb = recommendedInputGainDb,
      limiterThresholdDb = -1.0f,
      deEssRatio = if (deEssEnabled) 2.8f else 1.5f,
      voiceLevelingRatio = if (hearingBoostEnabled) 1.7f else 1.4f,
    )
  }
}

/**
 * Deterministic single-source-of-truth state tracker for the Play/Stop/Pause control.
 * - IDLE: light-blue Play icon (no active/paused session or after queue completion / stop)
 * - PLAYING: green Play icon (active local MediaPlayer or confirmed external audio playback)
 * - PAUSED: red Stop square icon (user explicitly pressed pause/stop; protected from OS audio tail bounce)
 */
class PlaybackStateTracker {
  private val lock = Any()

  @Volatile
  var state: PlaybackVisualState = PlaybackVisualState.IDLE
    private set

  private var pauseLockUntilMs: Long = 0L
  private var resumeGraceUntilMs: Long = 0L
  private var playConfirmUntilMs: Long = 0L
  private var lastButtonPressMs: Long = Long.MIN_VALUE / 2
  private var consecutiveActivePolls: Int = 0
  private var consecutiveInactivePolls: Int = 0
  private var sawInactiveWhilePaused: Boolean = false

  fun onLocalStarted(): PlaybackVisualState =
    synchronized(lock) {
      clearExternalTimersLocked()
      state = PlaybackVisualState.PLAYING
      state
    }

  fun onLocalPaused(nowMs: Long = System.currentTimeMillis()): PlaybackVisualState =
    synchronized(lock) {
      clearExternalTimersLocked()
      lastButtonPressMs = nowMs
      state = PlaybackVisualState.PAUSED
      state
    }

  fun onLocalResumed(nowMs: Long = System.currentTimeMillis()): PlaybackVisualState =
    synchronized(lock) {
      clearExternalTimersLocked()
      lastButtonPressMs = nowMs
      state = PlaybackVisualState.PLAYING
      state
    }

  fun onLocalCompleted(): PlaybackVisualState =
    synchronized(lock) {
      clearExternalTimersLocked()
      lastButtonPressMs = Long.MIN_VALUE / 4
      state = PlaybackVisualState.IDLE
      state
    }

  fun onLocalStopped(): PlaybackVisualState =
    synchronized(lock) {
      clearExternalTimersLocked()
      lastButtonPressMs = Long.MIN_VALUE / 4
      state = PlaybackVisualState.IDLE
      state
    }

  fun onExternalPlayerLaunched(nowMs: Long = System.currentTimeMillis()): PlaybackVisualState =
    synchronized(lock) {
      clearExternalTimersLocked()
      lastButtonPressMs = Long.MIN_VALUE / 4
      state = PlaybackVisualState.IDLE
      // Ignore stale isMusicActive right after switching players; wait for confirmed active playback
      pauseLockUntilMs = nowMs + 800L
      state
    }

  fun canAcceptButtonPress(nowMs: Long = System.currentTimeMillis()): Boolean =
    synchronized(lock) {
      val elapsed = nowMs - lastButtonPressMs
      elapsed !in 0L until BUTTON_DEBOUNCE_MS
    }

  fun onExternalButtonPressed(nowMs: Long = System.currentTimeMillis()): PlaybackVisualState =
    synchronized(lock) {
      val elapsed = nowMs - lastButtonPressMs
      if (elapsed in 0L until BUTTON_DEBOUNCE_MS) {
        return state
      }
      lastButtonPressMs = nowMs
      when (state) {
        PlaybackVisualState.PLAYING -> {
          state = PlaybackVisualState.PAUSED
          pauseLockUntilMs = nowMs + PAUSE_LOCK_MS
          resumeGraceUntilMs = 0L
          playConfirmUntilMs = 0L
          consecutiveActivePolls = 0
          consecutiveInactivePolls = 0
          sawInactiveWhilePaused = false
        }
        PlaybackVisualState.PAUSED -> {
          state = PlaybackVisualState.PLAYING
          resumeGraceUntilMs = nowMs + RESUME_GRACE_MS
          pauseLockUntilMs = 0L
          playConfirmUntilMs = 0L
          consecutiveActivePolls = 0
          consecutiveInactivePolls = 0
          sawInactiveWhilePaused = false
        }
        PlaybackVisualState.IDLE -> {
          // Stay IDLE (light blue) until external session confirms playback so dead taps never flicker
          playConfirmUntilMs = nowMs + PLAY_CONFIRM_WINDOW_MS
          pauseLockUntilMs = 0L
          resumeGraceUntilMs = 0L
          consecutiveActivePolls = 0
          consecutiveInactivePolls = 0
          sawInactiveWhilePaused = false
        }
      }
      state
    }

  fun poll(
    hasLocalPlayer: Boolean,
    localIsPlaying: Boolean,
    externalMusicActive: Boolean,
    isCallActive: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ): PlaybackVisualState =
    synchronized(lock) {
      if (hasLocalPlayer) {
        clearExternalTimersLocked()
        state =
          when {
            localIsPlaying -> PlaybackVisualState.PLAYING
            state == PlaybackVisualState.IDLE -> PlaybackVisualState.IDLE
            else -> PlaybackVisualState.PAUSED
          }
        return state
      }

      if (isCallActive) {
        clearExternalTimersLocked()
        state = PlaybackVisualState.IDLE
        return state
      }

      if (externalMusicActive) {
        consecutiveActivePolls++
        consecutiveInactivePolls = 0
      } else {
        consecutiveInactivePolls++
        consecutiveActivePolls = 0
        if (state == PlaybackVisualState.PAUSED) {
          sawInactiveWhilePaused = true
        }
      }

      when (state) {
        PlaybackVisualState.IDLE -> {
          val confirmActive = nowMs <= playConfirmUntilMs && externalMusicActive
          val passiveActive = nowMs > pauseLockUntilMs && consecutiveActivePolls >= 2
          if (confirmActive || passiveActive) {
            state = PlaybackVisualState.PLAYING
            playConfirmUntilMs = 0L
            consecutiveActivePolls = 0
          }
        }
        PlaybackVisualState.PLAYING -> {
          val inResumeGrace = nowMs <= resumeGraceUntilMs
          if (!inResumeGrace && consecutiveInactivePolls >= 2) {
            state = PlaybackVisualState.IDLE
            consecutiveInactivePolls = 0
          }
        }
        PlaybackVisualState.PAUSED -> {
          // Lock out Android audio tail decay after Pause/Stop: stay PAUSED unless OS genuinely
          // went inactive and then restarted continuously for 3 polls AFTER the lock window.
          if (sawInactiveWhilePaused && nowMs > pauseLockUntilMs && consecutiveActivePolls >= 3) {
            state = PlaybackVisualState.PLAYING
            consecutiveActivePolls = 0
            sawInactiveWhilePaused = false
          }
        }
      }
      state
    }

  private fun clearExternalTimersLocked() {
    pauseLockUntilMs = 0L
    resumeGraceUntilMs = 0L
    playConfirmUntilMs = 0L
    consecutiveActivePolls = 0
    consecutiveInactivePolls = 0
    sawInactiveWhilePaused = false
  }

  companion object {
    const val PAUSE_LOCK_MS = 5_000L
    const val RESUME_GRACE_MS = 3_500L
    const val PLAY_CONFIRM_WINDOW_MS = 2_500L
    const val BUTTON_DEBOUNCE_MS = 280L
  }
}

/**
 * Pure-JVM local playback queue state ensuring continuous auto-next (0 -> 1 -> ...)
 * across imported tracks/folders unless explicitly paused or stopped by the user.
 */
class LocalQueueController<T>(private val maxQueueSize: Int = 400) {
  private val lock = Any()
  private var items: List<T> = emptyList()
  private var currentIndex: Int = -1
  private var generation: Long = 0L
  private var manuallyPaused: Boolean = false

  fun load(newItems: List<T>): Long =
    synchronized(lock) {
      items = newItems.take(maxQueueSize)
      currentIndex = if (items.isEmpty()) -1 else 0
      manuallyPaused = false
      generation++
      generation
    }

  fun hasItems(): Boolean = synchronized(lock) { items.isNotEmpty() }

  fun size(): Int = synchronized(lock) { items.size }

  fun index(): Int = synchronized(lock) { currentIndex }

  fun currentGeneration(): Long = synchronized(lock) { generation }

  fun isManuallyPaused(): Boolean = synchronized(lock) { manuallyPaused }

  fun trackAt(idx: Int): T? = synchronized(lock) { items.getOrNull(idx) }

  fun setActiveIndex(idx: Int): Long =
    synchronized(lock) {
      currentIndex = if (idx in items.indices) idx else -1
      manuallyPaused = false
      generation++
      generation
    }

  fun nextWrapIndex(): Int? =
    synchronized(lock) {
      if (items.isEmpty()) return null
      if (currentIndex + 1 < items.size) currentIndex + 1 else 0
    }

  fun prevWrapIndex(): Int? =
    synchronized(lock) {
      if (items.isEmpty()) return null
      if (currentIndex - 1 >= 0) currentIndex - 1 else items.lastIndex
    }

  fun resumeIndex(): Int? =
    synchronized(lock) {
      if (items.isEmpty()) return null
      currentIndex.coerceIn(0, items.lastIndex)
    }

  fun markManuallyPaused() {
    synchronized(lock) {
      manuallyPaused = true
      generation++
    }
  }

  fun markManuallyResumed() {
    synchronized(lock) {
      manuallyPaused = false
    }
  }

  fun nextIndexAfterCompletion(expectedGeneration: Long): Int? =
    synchronized(lock) {
      if (manuallyPaused || expectedGeneration != generation) return null
      val nextIdx = currentIndex + 1
      if (nextIdx in items.indices) nextIdx else null
    }

  fun resetToStartAfterCompletion() {
    synchronized(lock) {
      currentIndex = if (items.isEmpty()) -1 else 0
      manuallyPaused = false
      generation++
    }
  }

  fun clear() {
    synchronized(lock) {
      items = emptyList()
      currentIndex = -1
      manuallyPaused = false
      generation++
    }
  }
}

class Tat3020AudioEngine(private val context: Context) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val telephonyManager = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
  private val mainHandler = Handler(Looper.getMainLooper())
  private val playerLock = Any()

  // API 28+ multi-stage DSP (10-band PreEQ + 3-band MBC + 10-band PostEQ + Soft Limiter)
  private var dynamicsProcessing: DynamicsProcessing? = null

  // Legacy fallback effects (API < 28 or OEMs restricting DynamicsProcessing)
  private var equalizer: Equalizer? = null
  private var bassBoost: BassBoost? = null
  private var loudnessEnhancer: LoudnessEnhancer? = null

  // Stereo spatial widening stage (used cautiously at musical strength in Media mode only)
  private var virtualizer: Virtualizer? = null

  private var mediaPlayer: MediaPlayer? = null
  private var cachedFocusRequest: Any? = null
  private var hasAudioFocus: Boolean = false
  private var activeEffectSessionId: Int = 0
  private var sessionZeroSupported: Boolean = false
  private val queueController = LocalQueueController<LocalAudioTrack>(MAX_QUEUE_TRACKS)
  private val playbackTracker = PlaybackStateTracker()

  private val _diagnostics = MutableStateFlow(AudioDiagnostics())
  val diagnostics: StateFlow<AudioDiagnostics> = _diagnostics.asStateFlow()

  private val _isMicMuted = MutableStateFlow(readSystemMicMute())
  val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

  private val _isCallAudioActive = MutableStateFlow(detectSystemCallActive())
  val isCallAudioActive: StateFlow<Boolean> = _isCallAudioActive.asStateFlow()

  private val _localTrackTitle = MutableStateFlow<String?>(null)
  val localTrackTitle: StateFlow<String?> = _localTrackTitle.asStateFlow()

  private val _playbackState = MutableStateFlow(PlaybackVisualState.IDLE)
  val playbackState: StateFlow<PlaybackVisualState> = _playbackState.asStateFlow()

  // Saved Media state so active calls never corrupt user preferences
  private var lastMediaBandsMb: List<Int> = List(EqPresetsCatalog.BAND_COUNT) { 0 }
  private var lastPresetIndex: Int = 0
  private var lastRequestedBassBoost: Int = 0
  private var lastHearingBoost: Boolean = false
  private var lastDeEss: Boolean = false
  private var lastSpatialAudio: Boolean = false
  private var savedVolumePercent: Int = 70
  private var pendingMediaStreamRestore: Boolean = false

  private val modeChangedListener: Any? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      AudioManager.OnModeChangedListener { mode ->
        val active = isCallAudioMode(mode) || isTelephonyCallActive()
        handleCallStateTransition(active)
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

  fun ensureEffectsInitialized() {
    val diag = _diagnostics.value
    if (!diag.equalizerAvailable && (dynamicsProcessing == null && equalizer == null)) {
      reinitializeEffects(activeEffectSessionId)
    }
  }

  fun reinitializeEffects(sessionId: Int = activeEffectSessionId) {
    releaseEffects()
    activeEffectSessionId = sessionId
    val errors = mutableListOf<String>()

    var eqAvailable = false
    var bassAvailable = false
    var loudAvailable = false
    var bandCount = EqPresetsCatalog.BAND_COUNT
    var centerFreqs = EqPresetsCatalog.BAND_FREQS_HZ.toList()
    val devicePresets = mutableListOf<String>()

    // 1. Prefer DynamicsProcessing on Android 9+ (API 28+) for 10-band distortion-free DSP
    var dpAttached = false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      runCatching {
          val dp = createDynamicsProcessing(sessionId)
          dp.enabled = true
          dynamicsProcessing = dp
          dpAttached = true
          eqAvailable = true
          bassAvailable = true
          loudAvailable = true
        }
        .onFailure { e ->
          errors.add("DP: ${e.javaClass.simpleName}: ${e.message ?: "unavailable"}")
        }
    }

    // 2. Fallback to legacy Equalizer / BassBoost / LoudnessEnhancer when DP is unavailable or API < 28
    if (!dpAttached) {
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

      runCatching {
          val bb = BassBoost(0, sessionId)
          bb.enabled = false
          bassBoost = bb
          bassAvailable = bb.strengthSupported
        }
        .onFailure { e -> errors.add("Bass: ${e.javaClass.simpleName}: ${e.message ?: "blocked"}") }

      runCatching {
          val le = LoudnessEnhancer(sessionId)
          le.enabled = false
          loudnessEnhancer = le
          loudAvailable = true
        }
        .onFailure { e ->
          errors.add("Loudness: ${e.javaClass.simpleName}: ${e.message ?: "blocked"}")
        }
    }

    // 3. Stereo spatial widening stage (virtualizer)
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

    if (sessionId == 0 && eqAvailable) {
      sessionZeroSupported = true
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

  @RequiresApi(Build.VERSION_CODES.P)
  private fun createDynamicsProcessing(sessionId: Int): DynamicsProcessing {
    return try {
      DynamicsProcessing(0, sessionId, buildDynamicsConfig(channelCount = 2))
    } catch (_: Throwable) {
      val probe = DynamicsProcessing(sessionId)
      val nativeChannels = runCatching { probe.channelCount }.getOrDefault(2).coerceIn(1, 8)
      runCatching { probe.release() }
      DynamicsProcessing(0, sessionId, buildDynamicsConfig(channelCount = nativeChannels))
    }
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun buildDynamicsConfig(channelCount: Int): DynamicsProcessing.Config {
    val bandCount = EqPresetsCatalog.BAND_COUNT
    val preEq =
      DynamicsProcessing.Eq(true, true, bandCount).apply {
        for (i in EQ_CUTOFFS_HZ.indices) {
          setBand(i, DynamicsProcessing.EqBand(true, EQ_CUTOFFS_HZ[i], 0f))
        }
      }
    val mbc =
      DynamicsProcessing.Mbc(true, true, 3).apply {
        for (i in MBC_CUTOFFS_HZ.indices) {
          setBand(
            i,
            DynamicsProcessing.MbcBand(
              true,
              MBC_CUTOFFS_HZ[i],
              8f,
              80f,
              1.5f,
              -16f,
              6f,
              -90f,
              1.0f,
              0f,
              0f,
            ),
          )
        }
      }
    val postEq =
      DynamicsProcessing.Eq(true, true, bandCount).apply {
        for (i in EQ_CUTOFFS_HZ.indices) {
          setBand(i, DynamicsProcessing.EqBand(true, EQ_CUTOFFS_HZ[i], 0f))
        }
      }
    val limiter =
      DynamicsProcessing.Limiter(
        true,
        true,
        0,
        1.5f,
        65f,
        8.0f,
        -1.0f,
        0.0f,
      )

    return DynamicsProcessing.Config.Builder(
        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
        channelCount,
        true,
        bandCount,
        true,
        3,
        true,
        bandCount,
        true,
      )
      .setPreferredFrameDuration(10.0f)
      .setInputGainAllChannelsTo(0f)
      .setPreEqAllChannelsTo(preEq)
      .setMbcAllChannelsTo(mbc)
      .setPostEqAllChannelsTo(postEq)
      .setLimiterAllChannelsTo(limiter)
      .build()
  }

  fun scanAudioFolderTree(treeUri: Uri): List<LocalAudioTrack> {
    val resolver = context.contentResolver
    runCatching {
      resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val rootDocId =
      runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return emptyList()
    val collected = mutableListOf<LocalAudioTrack>()
    collectAudioDocsRecursive(
      treeUri = treeUri,
      parentDocId = rootDocId,
      depth = 0,
      out = collected,
    )
    return collected
  }

  private fun collectAudioDocsRecursive(
    treeUri: Uri,
    parentDocId: String,
    depth: Int,
    out: MutableList<LocalAudioTrack>,
  ) {
    if (depth > MAX_FOLDER_DEPTH || out.size >= MAX_QUEUE_TRACKS) return
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
      )
    val dirs = mutableListOf<Pair<String, String>>()
    val files = mutableListOf<LocalAudioTrack>()

    runCatching {
      context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        while (cursor.moveToNext()) {
          val docId = if (idCol >= 0) cursor.getString(idCol) else continue
          val name = if (nameCol >= 0) cursor.getString(nameCol) else null
          val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
          if (docId.isNullOrBlank()) continue
          if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
            dirs.add(docId to (name ?: docId))
          } else if (isAudioDocument(mime, name)) {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val title = name?.takeIf { it.isNotBlank() } ?: docUri.lastPathSegment ?: "Audio Track"
            files.add(LocalAudioTrack(uri = docUri, title = title))
          }
        }
      }
    }

    files.sortBy { it.title.lowercase(Locale.US) }
    for (track in files) {
      if (out.size >= MAX_QUEUE_TRACKS) return
      out.add(track)
    }
    dirs.sortBy { it.second.lowercase(Locale.US) }
    for ((subDirId, _) in dirs) {
      if (out.size >= MAX_QUEUE_TRACKS) return
      collectAudioDocsRecursive(treeUri, subDirId, depth + 1, out)
    }
  }

  fun playLocalAudioUri(uri: Uri, displayName: String? = null): Boolean {
    runCatching {
      context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val resolvedName = displayName ?: queryDisplayName(uri) ?: uri.lastPathSegment ?: "Audio Track"
    queueController.load(listOf(LocalAudioTrack(uri = uri, title = resolvedName)))
    return playFromIndexUntilPlayable(startIndex = 0)
  }

  fun playLocalAudioUris(uris: List<Uri>): Boolean {
    val tracks =
      uris.take(MAX_QUEUE_TRACKS).map { uri ->
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
        val title = queryDisplayName(uri) ?: uri.lastPathSegment ?: "Audio Track"
        LocalAudioTrack(uri = uri, title = title)
      }
    return playLocalQueue(tracks)
  }

  fun playLocalQueue(tracks: List<LocalAudioTrack>): Boolean {
    if (tracks.isEmpty()) return false
    queueController.load(tracks)
    return playFromIndexUntilPlayable(startIndex = 0)
  }

  fun hasLocalQueue(): Boolean = queueController.hasItems()

  fun nextLocalTrack(): Boolean {
    val nextIdx = queueController.nextWrapIndex() ?: return false
    return playFromIndexUntilPlayable(startIndex = nextIdx)
  }

  fun prevLocalTrack(): Boolean {
    val prevIdx = queueController.prevWrapIndex() ?: return false
    if (playTrackAtIndex(prevIdx)) return true
    return playFromIndexUntilPlayable(startIndex = prevIdx)
  }

  private fun playFromIndexUntilPlayable(startIndex: Int): Boolean {
    val total = queueController.size()
    if (total <= 0 || startIndex !in 0 until total) return false
    for (idx in startIndex until total) {
      if (playTrackAtIndex(idx)) {
        return true
      }
    }
    releaseMediaPlayerOnly(alreadyStopped = true)
    abandonPlaybackFocus()
    queueController.resetToStartAfterCompletion()
    _playbackState.value = playbackTracker.onLocalCompleted()
    return false
  }

  private fun playTrackAtIndex(index: Int): Boolean {
    synchronized(playerLock) {
      val track = queueController.trackAt(index) ?: return false
      val queueSize = queueController.size()
      releaseMediaPlayerOnly(alreadyStopped = false)
      val activeGeneration = queueController.setActiveIndex(index)
      requestPlaybackFocus()

      return runCatching {
          val mp = MediaPlayer()
          mp.setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build(),
          )
          mp.setDataSource(context, track.uri)
          mp.prepare()
          mp.setOnCompletionListener { finishedPlayer ->
            mainHandler.post {
              handleTrackCompletionOnMain(finishedPlayer, activeGeneration)
            }
          }
          mp.setOnErrorListener { failedPlayer, _, _ ->
            mainHandler.post {
              handleTrackCompletionOnMain(failedPlayer, activeGeneration)
            }
            true
          }
          mp.start()

          mediaPlayer = mp
          _localTrackTitle.value =
            if (queueSize > 1) "${index + 1}/$queueSize · ${track.title}" else track.title
          _playbackState.value = playbackTracker.onLocalStarted()

          // When OEM firmware blocks Session 0, attach DSP effects directly to each MediaPlayer session
          if (!sessionZeroSupported || (!_diagnostics.value.equalizerAvailable && activeEffectSessionId != mp.audioSessionId)) {
            reinitializeEffects(mp.audioSessionId)
          } else {
            reapplyLastProfile()
          }
          true
        }
        .getOrElse {
          releaseMediaPlayerOnly(alreadyStopped = true)
          _playbackState.value = playbackTracker.onLocalStopped()
          false
        }
    }
  }

  private fun handleTrackCompletionOnMain(finishedPlayer: MediaPlayer, completedGeneration: Long) {
    synchronized(playerLock) {
      if (mediaPlayer !== finishedPlayer) return
      val nextIdx = queueController.nextIndexAfterCompletion(completedGeneration)
      if (nextIdx != null) {
        if (playFromIndexUntilPlayable(startIndex = nextIdx)) {
          return
        }
      }
      releaseMediaPlayerOnly(alreadyStopped = true)
      abandonPlaybackFocus()
      queueController.resetToStartAfterCompletion()
      _playbackState.value = playbackTracker.onLocalCompleted()
    }
  }

  fun toggleLocalPlayPause(): Boolean {
    synchronized(playerLock) {
      val nowMs = System.currentTimeMillis()
      val mp = mediaPlayer
      if (mp == null) {
        val resumeIdx = queueController.resumeIndex() ?: return false
        if (!playbackTracker.canAcceptButtonPress(nowMs)) return true
        return playFromIndexUntilPlayable(startIndex = resumeIdx)
      }
      if (!playbackTracker.canAcceptButtonPress(nowMs)) return true
      return runCatching {
          if (mp.isPlaying) {
            mp.pause()
            queueController.markManuallyPaused()
            _playbackState.value = playbackTracker.onLocalPaused(nowMs)
          } else {
            requestPlaybackFocus()
            mp.start()
            queueController.markManuallyResumed()
            _playbackState.value = playbackTracker.onLocalResumed(nowMs)
          }
          true
        }
        .getOrDefault(false)
    }
  }

  fun togglePlayPauseOrExternal(dispatchExternalKey: () -> Unit): PlaybackVisualState {
    if (toggleLocalPlayPause()) {
      return _playbackState.value
    }
    val nowMs = System.currentTimeMillis()
    if (!playbackTracker.canAcceptButtonPress(nowMs)) {
      return _playbackState.value
    }
    dispatchExternalKey()
    val next = playbackTracker.onExternalButtonPressed(nowMs)
    _playbackState.value = next
    return next
  }

  private fun releaseMediaPlayerOnly(alreadyStopped: Boolean) {
    val mp = mediaPlayer ?: return
    mediaPlayer = null
    runCatching { mp.setOnCompletionListener(null) }
    runCatching { mp.setOnErrorListener(null) }
    if (!alreadyStopped) {
      runCatching { if (mp.isPlaying) mp.stop() }
    }
    runCatching { mp.release() }
  }

  fun stopLocalAudio() {
    synchronized(playerLock) {
      releaseMediaPlayerOnly(alreadyStopped = false)
      queueController.clear()
      abandonPlaybackFocus()
      _localTrackTitle.value = null
      _playbackState.value = playbackTracker.onLocalStopped()
    }
  }

  fun onExternalPlayerLaunched() {
    synchronized(playerLock) {
      releaseMediaPlayerOnly(alreadyStopped = false)
      queueController.clear()
      abandonPlaybackFocus()
      _localTrackTitle.value = null
      _playbackState.value = playbackTracker.onExternalPlayerLaunched(System.currentTimeMillis())
    }
  }

  fun refreshPlaybackState(): PlaybackVisualState {
    synchronized(playerLock) {
      val mp = mediaPlayer
      val localPlaying = mp != null && runCatching { mp.isPlaying }.getOrDefault(false)
      val next =
        playbackTracker.poll(
          hasLocalPlayer = mp != null,
          localIsPlaying = localPlaying,
          externalMusicActive = detectExternalPlaybackActive(),
          isCallActive = _isCallAudioActive.value,
          nowMs = System.currentTimeMillis(),
        )
      _playbackState.value = next
      return next
    }
  }

  private val audioFocusListener =
    AudioManager.OnAudioFocusChangeListener { focusChange ->
      if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
        synchronized(playerLock) {
          hasAudioFocus = false
          val mp = mediaPlayer ?: return@synchronized
          if (runCatching { mp.isPlaying }.getOrDefault(false)) {
            runCatching { mp.pause() }
            queueController.markManuallyPaused()
            _playbackState.value = playbackTracker.onLocalPaused()
          }
        }
      }
    }

  private fun requestPlaybackFocus() {
    if (hasAudioFocus) return
    val granted =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val req =
          (cachedFocusRequest as? AudioFocusRequest)
            ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
              .setAudioAttributes(
                AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_MEDIA)
                  .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                  .build(),
              )
              .setOnAudioFocusChangeListener(audioFocusListener, mainHandler)
              .build()
              .also { cachedFocusRequest = it }
        runCatching { audioManager.requestAudioFocus(req) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
      } else {
        @Suppress("DEPRECATION")
        runCatching {
            audioManager.requestAudioFocus(
              audioFocusListener,
              AudioManager.STREAM_MUSIC,
              AudioManager.AUDIOFOCUS_GAIN,
            )
          }
          .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
      }
    hasAudioFocus = granted == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
  }

  private fun abandonPlaybackFocus() {
    if (!hasAudioFocus && cachedFocusRequest == null) return
    hasAudioFocus = false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val req = cachedFocusRequest as? AudioFocusRequest
      if (req != null) {
        runCatching { audioManager.abandonAudioFocusRequest(req) }
      }
    } else {
      @Suppress("DEPRECATION")
      runCatching { audioManager.abandonAudioFocus(audioFocusListener) }
    }
  }

  private fun detectExternalPlaybackActive(): Boolean {
    if (_isCallAudioActive.value) return false
    val musicActive = runCatching { audioManager.isMusicActive }.getOrDefault(false)
    if (!musicActive) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val configs = runCatching { audioManager.activePlaybackConfigurations }.getOrNull()
      if (!configs.isNullOrEmpty()) {
        val hasMediaOrGame =
          configs.any { cfg ->
            val usage = cfg.audioAttributes.usage
            usage == AudioAttributes.USAGE_MEDIA ||
              usage == AudioAttributes.USAGE_GAME ||
              usage == AudioAttributes.USAGE_UNKNOWN
          }
        if (!hasMediaOrGame) return false
      }
    }
    return true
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
    runCatching { dynamicsProcessing?.release() }
    runCatching { equalizer?.release() }
    runCatching { bassBoost?.release() }
    runCatching { loudnessEnhancer?.release() }
    runCatching { virtualizer?.release() }
    dynamicsProcessing = null
    equalizer = null
    bassBoost = null
    loudnessEnhancer = null
    virtualizer = null
  }

  fun refreshCallState(): Boolean {
    val active = detectSystemCallActive()
    handleCallStateTransition(active)
    return active
  }

  private fun handleCallStateTransition(active: Boolean) {
    val wasActive = _isCallAudioActive.value
    if (wasActive == active) return

    _isCallAudioActive.value = active
    if (!active && pendingMediaStreamRestore) {
      applyStreamVolume(AudioManager.STREAM_MUSIC, savedVolumePercent.coerceAtMost(100))
      pendingMediaStreamRestore = false
    }
    reapplyLastProfile()
    refreshPlaybackState()
  }

  /**
   * Updates user target volume (0..150%).
   * Only modifies Android stream volumes when [updateSystemStreams] is true, and never resets
   * STREAM_MUSIC during an active call or when switching EQ presets/bands/enhancements.
   */
  fun setVolumePercent(percent: Int, updateSystemStreams: Boolean = true) {
    val clamped = percent.coerceIn(0, 150)
    savedVolumePercent = clamped
    val streamPercent = clamped.coerceAtMost(100)

    if (updateSystemStreams) {
      if (_isCallAudioActive.value) {
        applyStreamVolume(AudioManager.STREAM_VOICE_CALL, streamPercent)
        pendingMediaStreamRestore = true
      } else {
        applyStreamVolume(AudioManager.STREAM_MUSIC, streamPercent)
        pendingMediaStreamRestore = false
      }
    }

    applyActiveBoostAndProfile()
  }

  private fun currentUserBoostDb(isCallActive: Boolean): Float {
    val boostRatio = ((savedVolumePercent - 100).coerceAtLeast(0)) / 50f
    val rawDb = boostRatio * 6.0f // Strict hearing-safety cap: +6 dB max
    return if (isCallActive) rawDb.coerceAtMost(2.5f) else rawDb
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
    lastMediaBandsMb = EqPresetsCatalog.normalizeTenBands(mediaBandsMb)
    lastPresetIndex = selectedPresetIndex
    lastRequestedBassBoost = bassBoostStrength.coerceIn(0, 1000)
    lastHearingBoost = hearingBoostEnabled
    lastDeEss = deEssEnabled
    lastSpatialAudio = spatialAudioEnabled

    val callActive = detectSystemCallActive()
    val stateChanged = _isCallAudioActive.value != callActive
    _isCallAudioActive.value = callActive
    if (stateChanged && !callActive && pendingMediaStreamRestore) {
      applyStreamVolume(AudioManager.STREAM_MUSIC, savedVolumePercent.coerceAtMost(100))
      pendingMediaStreamRestore = false
    }

    applyActiveBoostAndProfile()
  }

  private fun reapplyLastProfile() {
    applyActiveBoostAndProfile()
  }

  private fun applyActiveBoostAndProfile() {
    val callActive = _isCallAudioActive.value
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

    val userBoostDb = currentUserBoostDb(callActive)
    val dp = dynamicsProcessing
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && dp != null) {
      val appliedDp = applyDynamicsProcessingProfile(dp, computed, userBoostDb, callActive)
      if (!appliedDp) {
        reinitializeEffects(activeEffectSessionId)
        return
      }
      setBassBoostStrengthInternal(0)
      setLoudnessEnhancerGainInternal(0)
    } else {
      applyTenBandLevelsInternal(computed.effectiveBandsMb)
      setBassBoostStrengthInternal(computed.effectiveBassBoost)
      val fallbackGainMb = (userBoostDb * 100f).roundToInt().coerceIn(0, 600)
      setLoudnessEnhancerGainInternal(fallbackGainMb)
    }

    setSpatialStrengthInternal(computed.effectiveSpatialEnabled)

    _diagnostics.update {
      it.copy(
        activeAudioProfile = computed.profileMode,
        blockedDanceDuringCall = computed.blockedDanceDuringCall,
      )
    }
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun applyDynamicsProcessingProfile(
    dp: DynamicsProcessing,
    computed: AudioEqFormula.ComputedAudioProfile,
    userBoostDb: Float,
    callActive: Boolean,
  ): Boolean {
    return runCatching {
        val totalInputGainDb =
          (computed.recommendedInputGainDb + userBoostDb).coerceIn(-3.5f, 7.5f)
        dp.setInputGainAllChannelsTo(totalInputGainDb)

        for (i in 0 until EqPresetsCatalog.BAND_COUNT) {
          dp.setPreEqBandAllChannelsTo(
            i,
            DynamicsProcessing.EqBand(true, EQ_CUTOFFS_HZ[i], computed.preEqBandsDb[i]),
          )
          dp.setPostEqBandAllChannelsTo(
            i,
            DynamicsProcessing.EqBand(true, EQ_CUTOFFS_HZ[i], computed.postEqBandsDb[i]),
          )
        }

        val lowBand =
          if (callActive) {
            DynamicsProcessing.MbcBand(
              true,
              MBC_CUTOFFS_HZ[0],
              5f,
              60f,
              3.0f,
              -24f,
              6f,
              -90f,
              1.0f,
              0f,
              -2.0f,
            )
          } else {
            val bassPunch = (computed.effectiveBassBoost / 1000f) * 1.2f
            DynamicsProcessing.MbcBand(
              true,
              MBC_CUTOFFS_HZ[0],
              8f,
              90f,
              1.6f,
              -14f,
              6f,
              -90f,
              1.0f,
              0f,
              bassPunch,
            )
          }

        val midBand =
          if (callActive) {
            DynamicsProcessing.MbcBand(
              true,
              MBC_CUTOFFS_HZ[1],
              4f,
              75f,
              computed.voiceLevelingRatio,
              -20f,
              8f,
              -90f,
              1.0f,
              0f,
              if (lastHearingBoost) 2.0f else 1.2f,
            )
          } else {
            DynamicsProcessing.MbcBand(
              true,
              MBC_CUTOFFS_HZ[1],
              10f,
              100f,
              computed.voiceLevelingRatio,
              -16f,
              8f,
              -90f,
              1.0f,
              0f,
              if (lastHearingBoost) 1.2f else 0f,
            )
          }

        val highAttack = if (lastDeEss) 2.0f else 8f
        val highRelease = if (lastDeEss) 45f else 80f
        val highThreshold = if (lastDeEss) -19f else -15f
        val highKnee = if (lastDeEss) 4f else 6f
        val highPost =
          when {
            lastDeEss -> -0.5f
            !callActive && computed.effectiveSpatialEnabled -> 0.8f
            else -> 0f
          }
        val highBand =
          DynamicsProcessing.MbcBand(
            true,
            MBC_CUTOFFS_HZ[2],
            highAttack,
            highRelease,
            computed.deEssRatio,
            highThreshold,
            highKnee,
            -90f,
            1.0f,
            0f,
            highPost,
          )

        dp.setMbcBandAllChannelsTo(0, lowBand)
        dp.setMbcBandAllChannelsTo(1, midBand)
        dp.setMbcBandAllChannelsTo(2, highBand)

        dp.setLimiterAllChannelsTo(
          DynamicsProcessing.Limiter(
            true,
            true,
            0,
            1.5f,
            65f,
            8.0f,
            computed.limiterThresholdDb,
            0.0f,
          ),
        )
        dp.enabled = true
        true
      }
      .getOrDefault(false)
  }

  private fun applyTenBandLevelsInternal(tenBandsMb: List<Int>) {
    if (tenBandsMb.size != EqPresetsCatalog.BAND_COUNT) return
    val eq = equalizer ?: return
    runCatching {
      val range = eq.bandLevelRange
      val minMb = range[0].toInt()
      val maxMb = range[1].toInt()
      val deviceBands = eq.numberOfBands.toInt()
      val refFreqs = EqPresetsCatalog.BAND_FREQS_HZ

      for (b in 0 until deviceBands) {
        val bandShort = b.toShort()
        val centerHz = (eq.getCenterFreq(bandShort) / 1000).coerceAtLeast(20)
        val interpolated = EqPresetsCatalog.interpolateBandGain(centerHz, refFreqs, tenBandsMb)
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
        val refFreqs = EqPresetsCatalog.BAND_FREQS_HZ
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

  private fun setLoudnessEnhancerGainInternal(gainMb: Int) {
    val le = loudnessEnhancer ?: return
    val clamped = gainMb.coerceIn(0, 600)
    runCatching {
      le.setTargetGain(clamped)
      le.enabled = clamped > 0
    }
  }

  private fun setSpatialStrengthInternal(enabled: Boolean) {
    val v = virtualizer ?: return
    runCatching {
      v.setStrength(if (enabled) 520.toShort() else 0.toShort())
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
    return isCallAudioMode(mode) || isTelephonyCallActive()
  }

  private fun isCallAudioMode(mode: Int): Boolean {
    val callScreening =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        mode == AudioManager.MODE_CALL_SCREENING
      } else {
        false
      }
    return mode == AudioManager.MODE_IN_CALL ||
      mode == AudioManager.MODE_IN_COMMUNICATION ||
      mode == AudioManager.MODE_RINGTONE ||
      callScreening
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

  companion object {
    private const val MAX_FOLDER_DEPTH = 4
    private const val MAX_QUEUE_TRACKS = 400

    private val AUDIO_EXTENSIONS =
      setOf(
        "mp3",
        "m4a",
        "aac",
        "flac",
        "wav",
        "ogg",
        "opus",
        "wma",
        "amr",
        "3gp",
        "mid",
        "midi",
        "aiff",
      )

    fun isAudioDocument(mimeType: String?, displayName: String?): Boolean {
      val mime = mimeType?.lowercase(Locale.US).orEmpty()
      if (mime.startsWith("audio/") || mime == "application/ogg") return true
      val ext = displayName?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
      return ext in AUDIO_EXTENSIONS
    }

    private val EQ_CUTOFFS_HZ =
      floatArrayOf(45f, 90f, 180f, 355f, 710f, 1400f, 2800f, 5600f, 11200f, 20000f)
    private val MBC_CUTOFFS_HZ = floatArrayOf(250f, 3800f, 20000f)
  }
}
