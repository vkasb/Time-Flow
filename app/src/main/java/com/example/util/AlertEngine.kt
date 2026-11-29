package com.example.util

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.alarm.AlarmAudioService
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class VoiceLanguage(val code: String, val displayName: String, val locale: Locale) {
    EN_US("en_US", "English (US)", Locale.US),
    EN_IN("en_IN", "English (India)", Locale("en", "IN")),
    HI_IN("hi_IN", "Hindi (हिन्दी)", Locale("hi", "IN"));

    companion object {
        fun fromCode(code: String?): VoiceLanguage {
            return entries.firstOrNull { it.code == code } ?: EN_US
        }
    }
}

enum class AlertTone(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val emoji: String
) {
    MARIMBA_CHIME("MARIMBA_CHIME", "Warm Marimba", "Soft wooden harmonic chime", "🎵"),
    TEMPLE_BELL("TEMPLE_BELL", "Temple Bell", "Deep resonant singing bell", "🔔"),
    CRYSTAL_DROP("CRYSTAL_DROP", "Crystal Spark", "Bright gentle triple chime", "✨"),
    GENTLE_RISE("GENTLE_RISE", "Soft Dawn", "Warm rising calm chord", "🌅"),
    FOCUS_PULSE("FOCUS_PULSE", "Clear Pulse", "Crisp double attention tone", "⚡");

    companion object {
        fun fromId(id: String?): AlertTone {
            return entries.firstOrNull { it.id == id } ?: MARIMBA_CHIME
        }
    }
}

data class VoiceProfileOption(
    val name: String,
    val label: String,
    val qualityScore: Int
)

/**
 * Offline Audio Chime Synthesizer, Full-Length Audio File / Ringtone Player,
 * Torch Flash Blinker, Haptic Vibrator, System Notification poster,
 * and Human-Like Text-to-Speech engine.
 *
 * Enforces mutual exclusivity: either Tone (file/ringtone/chime) OR TTS Voice plays, never both.
 */
class AlertEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tts: TextToSpeech? = null
    private val alertPrefs by lazy {
        context.getSharedPreferences("cadence_fired_alerts", Context.MODE_PRIVATE)
    }

    private val playbackLock = Any()
    private var activeMediaPlayer: MediaPlayer? = null
    private var activeRingtone: Ringtone? = null
    private var activeTrack: AudioTrack? = null
    private var playbackContinuation: CancellableContinuation<Unit>? = null

    private val _isPlayingAudio = MutableStateFlow(false)
    val isPlayingAudio: StateFlow<Boolean> = _isPlayingAudio.asStateFlow()

    private val _alarmDismissSignal = MutableStateFlow(0L)
    val alarmDismissSignal: StateFlow<Long> = _alarmDismissSignal.asStateFlow()

    fun notifyAlarmDismissed() {
        _alarmDismissSignal.value = System.currentTimeMillis()
    }

    @Volatile
    private var pendingSpeech: Triple<String, VoiceLanguage, String?>? = null

    @Volatile
    var isTtsReady: Boolean = false
        private set

    @Volatile
    var availableLanguages: Set<VoiceLanguage> = setOf(VoiceLanguage.EN_US)
        private set

    companion object {
        const val CHANNEL_ID = "cadence_routine_alerts_v2"
        private const val SAMPLE_RATE = 44100

        @Volatile
        private var INSTANCE: AlertEngine? = null

        fun getInstance(context: Context): AlertEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AlertEngine(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    init {
        ensureNotificationChannel()
        initTts()
    }

    fun markAlertFiredIfNew(key: String): Boolean {
        synchronized(this) {
            val now = System.currentTimeMillis()
            val lastFired = alertPrefs.getLong(key, 0L)
            if (lastFired > 0L && now - lastFired < 3 * 60 * 60 * 1000L) {
                return false
            }
            val editor = alertPrefs.edit()
            val cutoff = now - 3 * 60 * 60 * 1000L
            alertPrefs.all.forEach { (k, v) ->
                if (v is Long && v < cutoff) {
                    editor.remove(k)
                }
            }
            editor.putLong(key, now)
            editor.apply()
            return true
        }
    }

    fun stopActivePlayback() {
        synchronized(playbackLock) {
            try {
                activeMediaPlayer?.let { mp ->
                    if (mp.isPlaying) mp.stop()
                    mp.release()
                }
            } catch (_: Exception) {
            }
            activeMediaPlayer = null

            try {
                activeRingtone?.stop()
            } catch (_: Exception) {
            }
            activeRingtone = null

            try {
                activeTrack?.let { tr ->
                    tr.stop()
                    tr.release()
                }
            } catch (_: Exception) {
            }
            activeTrack = null

            try {
                tts?.stop()
            } catch (_: Exception) {
            }

            _isPlayingAudio.value = false
            val cont = playbackContinuation
            playbackContinuation = null
            if (cont != null && cont.isActive) {
                cont.resume(Unit)
            }
        }
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isTtsReady = true
                    val supported = mutableSetOf<VoiceLanguage>()
                    VoiceLanguage.entries.forEach { lang ->
                        val res = tts?.isLanguageAvailable(lang.locale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                        if (res >= TextToSpeech.LANG_AVAILABLE) {
                            supported.add(lang)
                        }
                    }
                    if (supported.isEmpty()) supported.add(VoiceLanguage.EN_US)
                    availableLanguages = supported

                    pendingSpeech?.let { (txt, lang, voiceName) ->
                        pendingSpeech = null
                        speak(txt, lang, voiceName)
                    }
                }
            }
        } catch (_: Exception) {
            isTtsReady = false
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Routine & Schedule Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Lock-screen and background alarms for scheduled blocks and payment reminders"
                enableVibration(true)
                enableLights(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                setSound(null, null)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun getRingtoneTitle(uriString: String): String {
        if (uriString.isBlank()) return "Default System Ringtone"
        return try {
            val uri = Uri.parse(uriString)
            // First check SAF / OpenDocument display name (for audio files picked from storage)
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
            val ringtone = RingtoneManager.getRingtone(context, uri)
            ringtone?.getTitle(context)?.takeIf { it.isNotBlank() } ?: "Selected Audio Tone"
        } catch (_: Exception) {
            "Selected Audio Tone"
        }
    }

    fun previewSystemRingtone(uriString: String) {
        scope.launch {
            playSystemRingtoneSync(uriString)
        }
    }

    fun getRealisticVoicesForLanguage(language: VoiceLanguage): List<VoiceProfileOption> {
        val engine = tts ?: return emptyList()
        if (!isTtsReady) return emptyList()
        return try {
            val allVoices = engine.voices ?: return emptyList()
            val targetLang = language.locale.language
            val targetCountry = language.locale.country

            allVoices
                .filter { v ->
                    v.locale.language.equals(targetLang, ignoreCase = true) &&
                        !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                }
                .map { v ->
                    val score = scoreVoiceHumanLikeness(v, targetCountry)
                    val tag = when {
                        v.quality >= Voice.QUALITY_VERY_HIGH -> "Natural HD"
                        v.quality >= Voice.QUALITY_HIGH -> "Enhanced"
                        else -> "Standard"
                    }
                    val region = v.locale.country.ifBlank { targetLang.uppercase() }
                    val indexHint = v.name.substringAfterLast("-").take(6)
                    VoiceProfileOption(
                        name = v.name,
                        label = "$tag ($region · $indexHint)",
                        qualityScore = score
                    )
                }
                .sortedByDescending { it.qualityScore }
                .take(4)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun scoreVoiceHumanLikeness(voice: Voice, preferredCountry: String): Int {
        var score = voice.quality
        if (voice.locale.country.equals(preferredCountry, ignoreCase = true)) score += 300
        if (!voice.isNetworkConnectionRequired) score += 200
        val lower = voice.name.lowercase(Locale.US)
        if (lower.contains("neural") || lower.contains("wavenet") || lower.contains("natural") || lower.contains("studio")) {
            score += 500
        }
        if (lower.contains("-x-") && lower.contains("local")) score += 250
        if (lower.contains("network")) score -= 50
        if (voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) score -= 2000
        return score
    }

    private fun selectBestHumanVoice(engine: TextToSpeech, language: VoiceLanguage, preferredVoiceName: String?) {
        try {
            val voices = engine.voices
            if (!voices.isNullOrEmpty()) {
                val explicit = if (!preferredVoiceName.isNullOrBlank()) {
                    voices.firstOrNull {
                        it.name == preferredVoiceName &&
                            !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                    }
                } else null

                val chosen = explicit ?: voices
                    .filter {
                        it.locale.language.equals(language.locale.language, ignoreCase = true) &&
                            !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                    }
                    .maxByOrNull { scoreVoiceHumanLikeness(it, language.locale.country) }

                if (chosen != null) {
                    engine.voice = chosen
                    return
                }
            }
            val langRes = engine.setLanguage(language.locale)
            if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
        } catch (_: Exception) {
            engine.setLanguage(language.locale)
        }
    }

    /**
     * Fires vibration & optional camera flash blink, posts high-priority lock-screen notification,
     * and plays EITHER Tone (full custom audio file / ringtone / chime) OR TTS Voice — NEVER BOTH.
     */
    fun triggerBlockAlert(
        title: String,
        isPreAlarm: Boolean,
        preAlarmMinutes: Int,
        sound: Boolean,
        vibrate: Boolean,
        notification: Boolean,
        voice: Boolean,
        voiceLanguage: VoiceLanguage,
        alertTone: AlertTone,
        preferredVoiceName: String? = null,
        systemRingtoneEnabled: Boolean = false,
        systemRingtoneUri: String = "",
        flashEnabled: Boolean = false,
        customToneUriOverride: String = ""
    ) {
        scope.launch {
            triggerBlockAlertBlocking(
                title = title,
                isPreAlarm = isPreAlarm,
                preAlarmMinutes = preAlarmMinutes,
                sound = sound,
                vibrate = vibrate,
                notification = notification,
                voice = voice,
                voiceLanguage = voiceLanguage,
                alertTone = alertTone,
                preferredVoiceName = preferredVoiceName,
                systemRingtoneEnabled = systemRingtoneEnabled,
                systemRingtoneUri = systemRingtoneUri,
                flashEnabled = flashEnabled,
                customToneUriOverride = customToneUriOverride
            )
        }
    }

    suspend fun triggerBlockAlertBlocking(
        title: String,
        isPreAlarm: Boolean,
        preAlarmMinutes: Int,
        sound: Boolean,
        vibrate: Boolean,
        notification: Boolean,
        voice: Boolean,
        voiceLanguage: VoiceLanguage,
        alertTone: AlertTone,
        preferredVoiceName: String? = null,
        systemRingtoneEnabled: Boolean = false,
        systemRingtoneUri: String = "",
        flashEnabled: Boolean = false,
        customBody: String? = null,
        customSpoken: String? = null,
        customNotifTitle: String? = null,
        notificationId: Int = title.hashCode(),
        postNotif: Boolean = true,
        customToneUriOverride: String = ""
    ) {
        val message = customSpoken ?: buildAnnouncementText(title, isPreAlarm, preAlarmMinutes, voiceLanguage)
        val notifTitle = customNotifTitle ?: if (isPreAlarm) "Upcoming in ${preAlarmMinutes}m" else "Time to Start"
        val notifBody = customBody ?: "$title — $message"

        if (notification && postNotif) {
            postNotification(notifTitle, notifBody, notificationId, isAlarm = true)
        }
        if (vibrate) {
            triggerVibration(isPreAlarm = isPreAlarm)
        }
        if (flashEnabled) {
            scope.launch { triggerFlashBlink(blinks = if (isPreAlarm) 2 else 3) }
        }

        // STRICT MUTUAL EXCLUSIVITY:
        // If voice mode is selected -> ONLY speak TTS (never tone/ringtone).
        // Else if sound mode is enabled -> ONLY play per-block custom tone OR global tone/file/chime (never TTS).
        if (voice) {
            speakAndAwait(message, voiceLanguage, preferredVoiceName)
        } else if (sound) {
            when {
                customToneUriOverride.isNotBlank() -> playSystemRingtoneSync(customToneUriOverride)
                systemRingtoneEnabled -> playSystemRingtoneSync(systemRingtoneUri)
                else -> playToneSync(tone = alertTone, isPreAlarm = isPreAlarm)
            }
        }
    }

    fun triggerCompletionAlert(
        title: String,
        voiceLanguage: VoiceLanguage,
        alertTone: AlertTone,
        preferredVoiceName: String? = null,
        chimeEnabled: Boolean = true,
        voiceEnabled: Boolean = false,
        systemRingtoneEnabled: Boolean = false,
        systemRingtoneUri: String = "",
        flashEnabled: Boolean = false
    ) {
        scope.launch {
            triggerVibration(isPreAlarm = false)
            if (flashEnabled) {
                launch { triggerFlashBlink(blinks = 2) }
            }
            if (voiceEnabled) {
                val spoken = if (voiceLanguage == VoiceLanguage.HI_IN) {
                    "शाबाश! आपका सत्र पूरा हो गया है: $title।"
                } else {
                    "Nice work! You completed your focus session for $title."
                }
                speak(spoken, voiceLanguage, preferredVoiceName)
            } else if (systemRingtoneEnabled) {
                playSystemRingtoneSync(systemRingtoneUri)
            } else if (chimeEnabled) {
                playToneSync(tone = alertTone, isPreAlarm = false)
            }
        }
    }

    fun testVoiceAndSound(
        voiceLanguage: VoiceLanguage,
        alertTone: AlertTone,
        preferredVoiceName: String? = null,
        chimeEnabled: Boolean = true,
        voiceEnabled: Boolean = false,
        systemRingtoneEnabled: Boolean = false,
        systemRingtoneUri: String = "",
        flashEnabled: Boolean = false
    ) {
        scope.launch {
            triggerVibration(isPreAlarm = false)
            if (flashEnabled) {
                launch { triggerFlashBlink(blinks = 3) }
            }
            val sampleText = if (voiceLanguage == VoiceLanguage.HI_IN) {
                "नमस्ते! 5 मिनट में आपका अगला काम शुरू होगा: गहरा अध्ययन। अलर्ट और आवाज़ बिल्कुल तैयार हैं।"
            } else {
                "Hey there, just a quick heads up. In 5 minutes, you have Deep Study. Your alerts are ready."
            }
            postNotification("Cadence Alert Ready", sampleText, 99101)
            // Enforce mutual exclusivity during test as well: EITHER Tone/File OR Voice TTS
            if (voiceEnabled) {
                speak(sampleText, voiceLanguage, preferredVoiceName)
            } else if (systemRingtoneEnabled) {
                playSystemRingtoneSync(systemRingtoneUri)
            } else if (chimeEnabled) {
                playToneSync(tone = alertTone, isPreAlarm = false)
            }
        }
    }

    fun previewTone(tone: AlertTone) {
        scope.launch {
            playToneSync(tone = tone, isPreAlarm = false)
        }
    }

    /**
     * Plays the FULL selected audio file or system ringtone completely from start to finish
     * without truncating after a few seconds. Supports user stop via stopActivePlayback().
     */
    suspend fun playSystemRingtoneSync(uriString: String) {
        stopActivePlayback()
        val uri = try {
            if (uriString.isNotBlank()) {
                Uri.parse(uriString)
            } else {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
        } catch (_: Exception) {
            null
        } ?: return

        val playedViaMediaPlayer = tryPlayFullAudioWithMediaPlayer(uri)
        if (!playedViaMediaPlayer) {
            playFallbackRingtoneUntilFinished(uri)
        }
    }

    private suspend fun tryPlayFullAudioWithMediaPlayer(uri: Uri): Boolean {
        return try {
            suspendCancellableCoroutine { continuation ->
                val player = MediaPlayer()
                var settled = false
                fun finishOnce() {
                    if (settled) return
                    settled = true
                    synchronized(playbackLock) {
                        if (activeMediaPlayer === player) {
                            activeMediaPlayer = null
                        }
                        if (playbackContinuation === continuation) {
                            playbackContinuation = null
                        }
                        _isPlayingAudio.value = false
                    }
                    try {
                        player.release()
                    } catch (_: Exception) {
                    }
                    if (continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }

                synchronized(playbackLock) {
                    activeMediaPlayer = player
                    playbackContinuation = continuation
                    _isPlayingAudio.value = true
                }

                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                player.setDataSource(context, uri)
                player.isLooping = false
                player.setOnCompletionListener { finishOnce() }
                player.setOnErrorListener { _, _, _ ->
                    finishOnce()
                    true
                }
                player.prepare()
                player.start()

                continuation.invokeOnCancellation {
                    try {
                        if (player.isPlaying) player.stop()
                    } catch (_: Exception) {
                    }
                    finishOnce()
                }
            }
            true
        } catch (_: Exception) {
            synchronized(playbackLock) {
                activeMediaPlayer = null
                playbackContinuation = null
                _isPlayingAudio.value = false
            }
            false
        }
    }

    private suspend fun playFallbackRingtoneUntilFinished(uri: Uri) {
        try {
            val ringtone = RingtoneManager.getRingtone(context, uri) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                ringtone.isLooping = false
            }
            synchronized(playbackLock) {
                activeRingtone = ringtone
                _isPlayingAudio.value = true
            }
            ringtone.play()
            // Wait for the entire ringtone file to finish playing naturally (max 5 min safeguard)
            val maxWaitMs = 300_000L
            var elapsed = 0L
            while (elapsed < maxWaitMs) {
                delay(250L)
                elapsed += 250L
                val stillPlaying = synchronized(playbackLock) {
                    activeRingtone === ringtone && ringtone.isPlaying
                }
                if (!stillPlaying) break
            }
        } catch (_: Exception) {
            // Audio output unavailable
        } finally {
            synchronized(playbackLock) {
                try {
                    activeRingtone?.stop()
                } catch (_: Exception) {
                }
                activeRingtone = null
                _isPlayingAudio.value = false
            }
        }
    }

    suspend fun triggerFlashBlink(blinks: Int = 3) {
        try {
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val cameraId = camManager.cameraIdList.firstOrNull { id ->
                val chars = camManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return

            repeat(blinks) {
                camManager.setTorchMode(cameraId, true)
                delay(160L)
                camManager.setTorchMode(cameraId, false)
                delay(140L)
            }
        } catch (_: Exception) {
            // Device/emulator does not support torch or flash is busy
        }
    }

    fun buildAnnouncementText(
        title: String,
        isPreAlarm: Boolean,
        preAlarmMinutes: Int,
        language: VoiceLanguage
    ): String {
        return if (language == VoiceLanguage.HI_IN) {
            if (isPreAlarm) {
                "ध्यान दें, $preAlarmMinutes मिनट में शुरू होने वाला है: $title।"
            } else {
                "अब शुरू करने का समय हो गया है: $title।"
            }
        } else {
            if (isPreAlarm) {
                "Heads up! In $preAlarmMinutes minutes, it's time for $title."
            } else {
                "It's time to start $title. Let's get started!"
            }
        }
    }

    fun speak(text: String, language: VoiceLanguage, preferredVoiceName: String? = null) {
        stopActivePlayback()
        val engine = tts ?: return
        if (!isTtsReady) {
            pendingSpeech = Triple(text, language, preferredVoiceName)
            return
        }
        try {
            selectBestHumanVoice(engine, language, preferredVoiceName)
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            engine.setPitch(1.02f)
            engine.setSpeechRate(0.92f)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cadence_${System.currentTimeMillis()}")
        } catch (_: Exception) {
            // Gracefully ignore TTS errors on devices without speech engine
        }
    }

    private suspend fun speakAndAwait(text: String, language: VoiceLanguage, preferredVoiceName: String? = null) {
        var waited = 0L
        while (!isTtsReady && waited < 2000L) {
            delay(120L)
            waited += 120L
        }
        val engine = tts ?: return
        if (!isTtsReady) {
            pendingSpeech = Triple(text, language, preferredVoiceName)
            delay(1500L)
            return
        }
        try {
            suspendCancellableCoroutine { continuation ->
                val utteranceId = "cadence_utter_${System.currentTimeMillis()}"
                var settled = false
                fun done() {
                    if (settled) return
                    settled = true
                    if (continuation.isActive) continuation.resume(Unit)
                }
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        if (id == utteranceId) done()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) done()
                    }
                })
                selectBestHumanVoice(engine, language, preferredVoiceName)
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                engine.setPitch(1.02f)
                engine.setSpeechRate(0.92f)
                val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                if (res != TextToSpeech.SUCCESS) {
                    done()
                }
                scope.launch {
                    delay(8000L)
                    done()
                }
            }
        } catch (_: Exception) {
            // ignore TTS failure
        }
    }

    private suspend fun playToneSync(tone: AlertTone, isPreAlarm: Boolean) {
        stopActivePlayback()
        try {
            val (notesHz, noteSpacingSec, decayRate) = when (tone) {
                AlertTone.MARIMBA_CHIME -> Triple(
                    if (isPreAlarm) listOf(392.0, 523.25) else listOf(523.25, 659.25, 783.99, 1046.5),
                    0.17,
                    6.5
                )
                AlertTone.TEMPLE_BELL -> Triple(
                    if (isPreAlarm) listOf(432.0) else listOf(432.0, 648.0),
                    0.28,
                    3.2
                )
                AlertTone.CRYSTAL_DROP -> Triple(
                    if (isPreAlarm) listOf(783.99, 1046.5) else listOf(880.0, 1174.66, 1318.51),
                    0.14,
                    7.5
                )
                AlertTone.GENTLE_RISE -> Triple(
                    if (isPreAlarm) listOf(349.23, 440.0) else listOf(349.23, 440.0, 523.25, 698.46),
                    0.18,
                    5.2
                )
                AlertTone.FOCUS_PULSE -> Triple(
                    if (isPreAlarm) listOf(587.33, 587.33) else listOf(587.33, 880.0, 587.33),
                    0.15,
                    9.0
                )
            }

            val tailSec = 0.42
            val totalDurationSec = notesHz.size * noteSpacingSec + tailSec
            val totalSamples = (SAMPLE_RATE * totalDurationSec).toInt()
            val buffer = ShortArray(totalSamples)

            notesHz.forEachIndexed { idx, freq ->
                val startSample = (idx * noteSpacingSec * SAMPLE_RATE).toInt()
                val decaySamples = (0.7 * SAMPLE_RATE).toInt()
                for (i in 0 until decaySamples) {
                    val pos = startSample + i
                    if (pos >= totalSamples) break
                    val t = i.toDouble() / SAMPLE_RATE
                    val attack = (t / 0.015).coerceAtMost(1.0)
                    val envelope = attack * exp(-decayRate * t)
                    val wave = when (tone) {
                        AlertTone.TEMPLE_BELL ->
                            sin(2.0 * PI * freq * t) * 0.65 +
                                sin(2.0 * PI * (freq * 2.01) * t) * 0.25 +
                                sin(2.0 * PI * (freq * 3.0) * t) * 0.10
                        else ->
                            sin(2.0 * PI * freq * t) * 0.72 +
                                sin(2.0 * PI * (freq * 2.0) * t) * 0.22 +
                                sin(2.0 * PI * (freq * 3.0) * t) * 0.06
                    }
                    val sampleVal = (buffer[pos] + (wave * envelope * 14500.0).toInt())
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    buffer[pos] = sampleVal.toShort()
                }
            }

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            synchronized(playbackLock) {
                activeTrack = track
                _isPlayingAudio.value = true
            }
            track.write(buffer, 0, buffer.size)
            track.play()
            val chimeWaitMs = ((notesHz.size * noteSpacingSec + 0.55) * 1000).toLong()
            delay(chimeWaitMs)
            synchronized(playbackLock) {
                try {
                    if (activeTrack === track) {
                        track.stop()
                        track.release()
                        activeTrack = null
                    }
                } catch (_: Exception) {
                }
                _isPlayingAudio.value = false
            }
        } catch (_: Exception) {
            synchronized(playbackLock) {
                activeTrack = null
                _isPlayingAudio.value = false
            }
        }
    }

    @Suppress("DEPRECATION")
    fun triggerVibration(isPreAlarm: Boolean = false) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return
            val pattern = if (isPreAlarm) {
                longArrayOf(0, 120, 90, 120)
            } else {
                longArrayOf(0, 180, 100, 220, 100, 180)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                vibrator.vibrate(pattern, -1)
            }
        } catch (_: Exception) {
            // Vibrator unavailable
        }
    }

    fun buildAlarmNotification(
        title: String,
        body: String,
        notificationId: Int,
        isAlarm: Boolean = true,
        includeStopAction: Boolean = false,
        fullScreenTargetIntent: PendingIntent? = null
    ): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val resolvedFullScreen = fullScreenTargetIntent ?: openPendingIntent

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setContentIntent(resolvedFullScreen)
            .setAutoCancel(true)

        if (isAlarm) {
            builder.setFullScreenIntent(resolvedFullScreen, true)
        }

        if (includeStopAction) {
            val stopIntent = AlarmAudioService.createStopIntent(context)
            val stopPendingIntent = PendingIntent.getService(
                context,
                notificationId + 777,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Stop Alarm", stopPendingIntent)
        }

        return builder.build()
    }

    fun postNotification(title: String, body: String, notificationId: Int, isAlarm: Boolean = true) {
        if (!hasNotificationPermission()) return
        try {
            val notif = buildAlarmNotification(title, body, notificationId, isAlarm = isAlarm, includeStopAction = false)
            NotificationManagerCompat.from(context).notify(notificationId, notif)
        } catch (_: SecurityException) {
            // Permission denied
        }
    }

    fun shutdown() {
        stopActivePlayback()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
            // ignore
        }
    }
}
