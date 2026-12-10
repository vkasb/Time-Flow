package com.example.util

import android.Manifest
import android.app.ActivityManager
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
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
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
 * Supports independent toggles with strict sequential playback order:
 * 1. Built-in Chime Tone -> 2. Selected System/Audio File Tone -> 3. TTS Voice Announcement.
 */
class AlertEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tts: TextToSpeech? = null
    private val alertPrefs by lazy {
        context.getSharedPreferences("cadence_fired_alerts", Context.MODE_PRIVATE)
    }

    private val playbackLock = Any()
    private val playbackEpoch = AtomicLong(0L)
    @Volatile
    private var activeSequenceJob: Job? = null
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
        const val ALARM_FG_CHANNEL_ID = "cadence_alarm_foreground_v3"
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

    private fun resetPlaybackResourcesAndAdvanceEpoch(): Long {
        return synchronized(playbackLock) {
            val nextEpoch = playbackEpoch.incrementAndGet()
            stopResourcesLocked()
            _isPlayingAudio.value = false
            nextEpoch
        }
    }

    private fun stopResourcesLocked() {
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

        val cont = playbackContinuation
        playbackContinuation = null
        if (cont != null && cont.isActive) {
            cont.resume(Unit)
        }
    }

    fun stopActivePlayback() {
        resetPlaybackResourcesAndAdvanceEpoch()
        val jobToCancel = activeSequenceJob
        activeSequenceJob = null
        jobToCancel?.cancel()
    }

    private data class PlaybackStreamSpec(
        val usage: Int,
        val legacyStream: Int
    )

    private fun resolvePlaybackStreamSpec(): PlaybackStreamSpec {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return PlaybackStreamSpec(AudioAttributes.USAGE_ALARM, AudioManager.STREAM_ALARM)
        return try {
            val alarmVol = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val musicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val notifVol = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
            when {
                alarmVol > 0 -> PlaybackStreamSpec(AudioAttributes.USAGE_ALARM, AudioManager.STREAM_ALARM)
                musicVol > 0 -> PlaybackStreamSpec(AudioAttributes.USAGE_MEDIA, AudioManager.STREAM_MUSIC)
                notifVol > 0 -> PlaybackStreamSpec(AudioAttributes.USAGE_NOTIFICATION, AudioManager.STREAM_NOTIFICATION)
                else -> PlaybackStreamSpec(AudioAttributes.USAGE_ALARM, AudioManager.STREAM_ALARM)
            }
        } catch (_: Exception) {
            PlaybackStreamSpec(AudioAttributes.USAGE_ALARM, AudioManager.STREAM_ALARM)
        }
    }

    private fun requestTransientAudioFocus(spec: PlaybackStreamSpec): Any? {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(spec.usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .build()
                am.requestAudioFocus(req)
                req
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, spec.legacyStream, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                "legacy"
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun abandonTransientAudioFocus(token: Any?) {
        if (token == null) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && token is AudioFocusRequest) {
                am.abandonAudioFocusRequest(token)
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    fun isAppInForeground(): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
            val myPid = android.os.Process.myPid()
            val proc = am.runningAppProcesses?.firstOrNull { it.pid == myPid } ?: return false
            proc.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        } catch (_: Exception) {
            false
        }
    }

    private fun initTts() {
        val createTts = Runnable {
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
        if (Looper.myLooper() == Looper.getMainLooper()) {
            createTts.run()
        } else {
            Handler(Looper.getMainLooper()).post(createTts)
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

            val fgChannel = NotificationChannel(
                ALARM_FG_CHANNEL_ID,
                "Active Ringing Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Persistent high-importance alarm notification while alarm sound and vibration are active"
                enableVibration(false)
                enableLights(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                setSound(null, null)
            }
            manager?.createNotificationChannel(fgChannel)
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
        stopActivePlayback()
        activeSequenceJob = scope.launch {
            val myEpoch = resetPlaybackResourcesAndAdvanceEpoch()
            val spec = resolvePlaybackStreamSpec()
            val focusToken = requestTransientAudioFocus(spec)
            _isPlayingAudio.value = true
            try {
                playSystemRingtoneInternal(uriString, expectedEpoch = myEpoch, streamSpec = spec)
            } finally {
                abandonTransientAudioFocus(focusToken)
                synchronized(playbackLock) {
                    if (playbackEpoch.get() == myEpoch) {
                        _isPlayingAudio.value = false
                    }
                }
            }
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
        // Strongly prefer offline local voices so alerts never silently fail without network
        if (!voice.isNetworkConnectionRequired) score += 2000 else score -= 2000
        val lower = voice.name.lowercase(Locale.US)
        if (lower.contains("neural") || lower.contains("wavenet") || lower.contains("natural") || lower.contains("studio")) {
            score += 400
        }
        if (lower.contains("-x-") && lower.contains("local")) score += 250
        if (lower.contains("network")) score -= 1500
        if (voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) score -= 5000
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

                if (chosen != null && engine.setVoice(chosen) == TextToSpeech.SUCCESS) {
                    return
                }
            }
            val langRes = engine.setLanguage(language.locale)
            if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
        } catch (_: Exception) {
            try {
                engine.setLanguage(language.locale)
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Fires vibration & optional camera flash blink, posts high-priority lock-screen notification,
     * and plays enabled audio stages strictly in sequence:
     * 1. Built-in Chime Tone -> 2. Selected System/Audio File Tone -> 3. TTS Voice Announcement.
     */
    fun triggerBlockAlert(
        title: String,
        isPreAlarm: Boolean,
        preAlarmMinutes: Int,
        chimeEnabled: Boolean,
        vibrate: Boolean,
        notification: Boolean,
        voiceEnabled: Boolean,
        voiceLanguage: VoiceLanguage,
        alertTone: AlertTone,
        preferredVoiceName: String? = null,
        systemRingtoneEnabled: Boolean = false,
        systemRingtoneUri: String = "",
        flashEnabled: Boolean = false,
        customToneUriOverride: String = "",
        customSpoken: String? = null,
        customBody: String? = null,
        customNotifTitle: String? = null
    ) {
        activeSequenceJob?.cancel()
        activeSequenceJob = scope.launch {
            triggerBlockAlertBlocking(
                title = title,
                isPreAlarm = isPreAlarm,
                preAlarmMinutes = preAlarmMinutes,
                chimeEnabled = chimeEnabled,
                vibrate = vibrate,
                notification = notification,
                voiceEnabled = voiceEnabled,
                voiceLanguage = voiceLanguage,
                alertTone = alertTone,
                preferredVoiceName = preferredVoiceName,
                systemRingtoneEnabled = systemRingtoneEnabled,
                systemRingtoneUri = systemRingtoneUri,
                flashEnabled = flashEnabled,
                customBody = customBody,
                customSpoken = customSpoken,
                customNotifTitle = customNotifTitle,
                customToneUriOverride = customToneUriOverride
            )
        }
    }

    suspend fun triggerBlockAlertBlocking(
        title: String,
        isPreAlarm: Boolean,
        preAlarmMinutes: Int,
        chimeEnabled: Boolean,
        vibrate: Boolean,
        notification: Boolean,
        voiceEnabled: Boolean,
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

        val myEpoch = resetPlaybackResourcesAndAdvanceEpoch()
        val hasSelectedTone = customToneUriOverride.isNotBlank() || systemRingtoneEnabled
        val selectedUri = customToneUriOverride.ifBlank { systemRingtoneUri }

        playSequentialAudioPipeline(
            myEpoch = myEpoch,
            playChime = chimeEnabled,
            alertTone = alertTone,
            isPreAlarm = isPreAlarm,
            playSelectedTone = hasSelectedTone,
            selectedToneUri = selectedUri,
            playVoice = voiceEnabled,
            voiceMessage = message,
            voiceLanguage = voiceLanguage,
            preferredVoiceName = preferredVoiceName
        )
    }

    fun triggerCompletionAlert(
        title: String,
        voiceLanguage: VoiceLanguage,
        alertTone: AlertTone,
        preferredVoiceName: String? = null,
        chimeEnabled: Boolean = true,
        voiceEnabled: Boolean = true,
        systemRingtoneEnabled: Boolean = false,
        systemRingtoneUri: String = "",
        flashEnabled: Boolean = false,
        speakTimeAfterAlert: Boolean = false,
        use24HourFormat: Boolean = false
    ) {
        activeSequenceJob?.cancel()
        activeSequenceJob = scope.launch {
            triggerVibration(isPreAlarm = false)
            if (flashEnabled) {
                launch { triggerFlashBlink(blinks = 2) }
            }
            val baseSpoken = if (voiceLanguage == VoiceLanguage.HI_IN) {
                "शाबाश! आपका सत्र पूरा हो गया है: $title।"
            } else {
                "Nice work! You completed your focus session for $title."
            }
            val spoken = appendTimeIfEnabled(baseSpoken, voiceLanguage, speakTimeAfterAlert, use24HourFormat)
            val myEpoch = resetPlaybackResourcesAndAdvanceEpoch()
            playSequentialAudioPipeline(
                myEpoch = myEpoch,
                playChime = chimeEnabled,
                alertTone = alertTone,
                isPreAlarm = false,
                playSelectedTone = systemRingtoneEnabled,
                selectedToneUri = systemRingtoneUri,
                playVoice = voiceEnabled,
                voiceMessage = spoken,
                voiceLanguage = voiceLanguage,
                preferredVoiceName = preferredVoiceName
            )
        }
    }

    fun testVoiceAndSound(
        voiceLanguage: VoiceLanguage,
        alertTone: AlertTone,
        preferredVoiceName: String? = null,
        chimeEnabled: Boolean = true,
        voiceEnabled: Boolean = true,
        systemRingtoneEnabled: Boolean = false,
        systemRingtoneUri: String = "",
        flashEnabled: Boolean = false,
        defaultVoiceMessage: String = "",
        speakTimeAfterAlert: Boolean = false,
        use24HourFormat: Boolean = false
    ) {
        activeSequenceJob?.cancel()
        activeSequenceJob = scope.launch {
            triggerVibration(isPreAlarm = false)
            if (flashEnabled) {
                launch { triggerFlashBlink(blinks = 3) }
            }
            val sampleTitle = if (voiceLanguage == VoiceLanguage.HI_IN) "गहरा अध्ययन" else "Deep Study"
            val baseSample = if (defaultVoiceMessage.trim().isNotBlank()) {
                defaultVoiceMessage.trim().replace("{title}", sampleTitle, ignoreCase = true)
            } else if (voiceLanguage == VoiceLanguage.HI_IN) {
                "नमस्ते! 5 मिनट में आपका अगला काम शुरू होगा: गहरा अध्ययन। अलर्ट और आवाज़ बिल्कुल तैयार हैं।"
            } else {
                "Hey there, just a quick heads up. In 5 minutes, you have Deep Study. Your alerts are ready."
            }
            val sampleText = appendTimeIfEnabled(baseSample, voiceLanguage, speakTimeAfterAlert, use24HourFormat)
            postNotification("Time Flow Alert Ready", sampleText, 99101)
            val myEpoch = resetPlaybackResourcesAndAdvanceEpoch()
            playSequentialAudioPipeline(
                myEpoch = myEpoch,
                playChime = chimeEnabled,
                alertTone = alertTone,
                isPreAlarm = false,
                playSelectedTone = systemRingtoneEnabled,
                selectedToneUri = systemRingtoneUri,
                playVoice = voiceEnabled,
                voiceMessage = sampleText,
                voiceLanguage = voiceLanguage,
                preferredVoiceName = preferredVoiceName
            )
        }
    }

    fun previewTone(tone: AlertTone) {
        stopActivePlayback()
        activeSequenceJob = scope.launch {
            val myEpoch = resetPlaybackResourcesAndAdvanceEpoch()
            val spec = resolvePlaybackStreamSpec()
            val focusToken = requestTransientAudioFocus(spec)
            _isPlayingAudio.value = true
            try {
                playToneInternal(tone = tone, isPreAlarm = false, expectedEpoch = myEpoch, streamSpec = spec)
            } finally {
                abandonTransientAudioFocus(focusToken)
                synchronized(playbackLock) {
                    if (playbackEpoch.get() == myEpoch) {
                        _isPlayingAudio.value = false
                    }
                }
            }
        }
    }

    /**
     * Plays enabled audio stages strictly in sequence:
     * 1. Built-in Chime -> 2. Selected System/Audio File Tone -> 3. Voice (TTS).
     * Stopping playback invalidates [myEpoch] so subsequent stages will not begin.
     */
    private suspend fun playSequentialAudioPipeline(
        myEpoch: Long,
        playChime: Boolean,
        alertTone: AlertTone,
        isPreAlarm: Boolean,
        playSelectedTone: Boolean,
        selectedToneUri: String,
        playVoice: Boolean,
        voiceMessage: String,
        voiceLanguage: VoiceLanguage,
        preferredVoiceName: String?
    ) {
        if (!playChime && !playSelectedTone && !playVoice) return
        if (playbackEpoch.get() != myEpoch) return

        val streamSpec = resolvePlaybackStreamSpec()
        val focusToken = requestTransientAudioFocus(streamSpec)
        _isPlayingAudio.value = true
        try {
            // Step 1: Built-in Tone
            if (playChime && playbackEpoch.get() == myEpoch) {
                playToneInternal(
                    tone = alertTone,
                    isPreAlarm = isPreAlarm,
                    expectedEpoch = myEpoch,
                    streamSpec = streamSpec
                )
                if ((playSelectedTone || playVoice) && playbackEpoch.get() == myEpoch) {
                    delay(200L)
                }
            }

            // Step 2: Selected System Ringtone or Picked Audio File (Full Length)
            if (playSelectedTone && playbackEpoch.get() == myEpoch) {
                playSystemRingtoneInternal(
                    uriString = selectedToneUri,
                    expectedEpoch = myEpoch,
                    streamSpec = streamSpec
                )
                if (playVoice && playbackEpoch.get() == myEpoch) {
                    delay(200L)
                }
            }

            // Step 3: Voice Announcement (TTS)
            if (playVoice && playbackEpoch.get() == myEpoch) {
                speakAndAwaitInternal(
                    text = voiceMessage,
                    language = voiceLanguage,
                    preferredVoiceName = preferredVoiceName,
                    expectedEpoch = myEpoch,
                    streamSpec = streamSpec
                )
            }
        } finally {
            abandonTransientAudioFocus(focusToken)
            synchronized(playbackLock) {
                if (playbackEpoch.get() == myEpoch) {
                    _isPlayingAudio.value = false
                }
            }
        }
    }

    /**
     * Plays the FULL selected audio file or system ringtone completely from start to finish
     * without truncating after a few seconds. Supports user stop via stopActivePlayback().
     */
    private suspend fun playSystemRingtoneInternal(
        uriString: String,
        expectedEpoch: Long,
        streamSpec: PlaybackStreamSpec = resolvePlaybackStreamSpec()
    ) {
        if (playbackEpoch.get() != expectedEpoch) return
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val uri = try {
            if (uriString.isNotBlank()) Uri.parse(uriString) else defaultUri
        } catch (_: Exception) {
            defaultUri
        } ?: return

        val playedViaMediaPlayer = tryPlayFullAudioWithMediaPlayer(uri, expectedEpoch, streamSpec)
        if (!playedViaMediaPlayer && playbackEpoch.get() == expectedEpoch) {
            val fallbackPlayed = playFallbackRingtoneUntilFinished(uri, expectedEpoch, streamSpec)
            if (!fallbackPlayed && defaultUri != null && uri != defaultUri && playbackEpoch.get() == expectedEpoch) {
                playFallbackRingtoneUntilFinished(defaultUri, expectedEpoch, streamSpec)
            }
        }
    }

    private suspend fun tryPlayFullAudioWithMediaPlayer(
        uri: Uri,
        expectedEpoch: Long,
        streamSpec: PlaybackStreamSpec
    ): Boolean {
        if (playbackEpoch.get() != expectedEpoch) return true
        return try {
            var playbackSuccess = false
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    val player = MediaPlayer()
                    var settled = false
                    fun finishOnce(success: Boolean) {
                        if (settled) return
                        settled = true
                        playbackSuccess = success
                        synchronized(playbackLock) {
                            if (activeMediaPlayer === player) {
                                activeMediaPlayer = null
                            }
                            if (playbackContinuation === continuation) {
                                playbackContinuation = null
                            }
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
                        if (playbackEpoch.get() != expectedEpoch) {
                            playbackSuccess = true
                            try {
                                player.release()
                            } catch (_: Exception) {
                            }
                            if (continuation.isActive) continuation.resume(Unit)
                            return@suspendCancellableCoroutine
                        }
                        activeMediaPlayer = player
                        playbackContinuation = continuation
                    }

                    try {
                        player.setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(streamSpec.usage)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        player.setDataSource(context, uri)
                        player.isLooping = false
                        player.setOnCompletionListener { finishOnce(true) }
                        player.setOnErrorListener { _, _, _ ->
                            finishOnce(false)
                            true
                        }
                        player.prepare()
                        player.start()
                    } catch (_: Exception) {
                        finishOnce(false)
                        return@suspendCancellableCoroutine
                    }

                    continuation.invokeOnCancellation {
                        try {
                            if (player.isPlaying) player.stop()
                        } catch (_: Exception) {
                        }
                        finishOnce(true)
                    }
                }
            }
            playbackSuccess
        } catch (_: Exception) {
            synchronized(playbackLock) {
                activeMediaPlayer = null
                playbackContinuation = null
            }
            false
        }
    }

    private suspend fun playFallbackRingtoneUntilFinished(
        uri: Uri,
        expectedEpoch: Long,
        streamSpec: PlaybackStreamSpec
    ): Boolean {
        if (playbackEpoch.get() != expectedEpoch) return true
        return try {
            val ringtone = RingtoneManager.getRingtone(context, uri) ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(streamSpec.usage)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                ringtone.isLooping = false
            }
            synchronized(playbackLock) {
                if (playbackEpoch.get() != expectedEpoch) return true
                activeRingtone = ringtone
            }
            ringtone.play()
            // Wait for the entire ringtone file to finish playing naturally (max 5 min safeguard)
            val maxWaitMs = 300_000L
            var elapsed = 0L
            while (elapsed < maxWaitMs && playbackEpoch.get() == expectedEpoch) {
                delay(250L)
                elapsed += 250L
                val stillPlaying = synchronized(playbackLock) {
                    activeRingtone === ringtone && ringtone.isPlaying
                }
                if (!stillPlaying) break
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            synchronized(playbackLock) {
                try {
                    activeRingtone?.stop()
                } catch (_: Exception) {
                }
                activeRingtone = null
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

    fun buildCurrentTimeSpeech(
        language: VoiceLanguage,
        use24h: Boolean,
        minutesOfDay: Int = DateTimeUtils.currentMinutesOfDay()
    ): String {
        val clamped = minutesOfDay.coerceIn(0, 1439)
        val h24 = clamped / 60
        val m = clamped % 60
        return if (language == VoiceLanguage.HI_IN) {
            if (use24h) {
                if (m == 0) "अभी $h24 बजे हैं।" else "अभी समय $h24 बजकर $m मिनट है।"
            } else {
                val period = when {
                    h24 < 4 -> "रात"
                    h24 < 12 -> "सुबह"
                    h24 < 17 -> "दोपहर"
                    h24 < 20 -> "शाम"
                    else -> "रात"
                }
                val h12 = when {
                    h24 == 0 -> 12
                    h24 > 12 -> h24 - 12
                    else -> h24
                }
                if (m == 0) "अभी $period के $h12 बजे हैं।" else "अभी $period के $h12 बजकर $m मिनट हुए हैं।"
            }
        } else {
            val formatted = DateTimeUtils.formatMinutesOfDay(clamped, use24h)
            "Current time is $formatted."
        }
    }

    fun appendTimeIfEnabled(
        baseText: String,
        language: VoiceLanguage,
        speakTimeAfterAlert: Boolean,
        use24HourFormat: Boolean
    ): String {
        if (!speakTimeAfterAlert) return baseText
        val timeSpeech = buildCurrentTimeSpeech(language, use24HourFormat)
        return if (baseText.isBlank()) timeSpeech else "$baseText $timeSpeech"
    }

    fun resolveBlockAnnouncementText(
        title: String,
        isPreAlarm: Boolean,
        preAlarmMinutes: Int,
        language: VoiceLanguage,
        blockCustomVoiceMessage: String = "",
        globalDefaultVoiceMessage: String = "",
        speakTimeAfterAlert: Boolean = false,
        use24HourFormat: Boolean = false
    ): String {
        val customTemplate = blockCustomVoiceMessage.trim().ifBlank { globalDefaultVoiceMessage.trim() }
        val base = if (customTemplate.isNotBlank()) {
            customTemplate.replace("{title}", title, ignoreCase = true)
        } else {
            buildAnnouncementText(title, isPreAlarm, preAlarmMinutes, language)
        }
        return appendTimeIfEnabled(base, language, speakTimeAfterAlert, use24HourFormat)
    }

    fun speak(text: String, language: VoiceLanguage, preferredVoiceName: String? = null) {
        stopActivePlayback()
        activeSequenceJob = scope.launch {
            val myEpoch = resetPlaybackResourcesAndAdvanceEpoch()
            val spec = resolvePlaybackStreamSpec()
            val focusToken = requestTransientAudioFocus(spec)
            _isPlayingAudio.value = true
            try {
                speakAndAwaitInternal(
                    text = text,
                    language = language,
                    preferredVoiceName = preferredVoiceName,
                    expectedEpoch = myEpoch,
                    streamSpec = spec
                )
            } finally {
                abandonTransientAudioFocus(focusToken)
                synchronized(playbackLock) {
                    if (playbackEpoch.get() == myEpoch) {
                        _isPlayingAudio.value = false
                    }
                }
            }
        }
    }

    private suspend fun speakAndAwaitInternal(
        text: String,
        language: VoiceLanguage,
        preferredVoiceName: String? = null,
        expectedEpoch: Long,
        streamSpec: PlaybackStreamSpec = resolvePlaybackStreamSpec()
    ) {
        var waited = 0L
        while (!isTtsReady && waited < 4000L && playbackEpoch.get() == expectedEpoch) {
            delay(120L)
            waited += 120L
        }
        if (playbackEpoch.get() != expectedEpoch) return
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
                var timeoutJob: Job? = null
                fun done() {
                    if (settled) return
                    settled = true
                    timeoutJob?.cancel()
                    synchronized(playbackLock) {
                        if (playbackContinuation === continuation) {
                            playbackContinuation = null
                        }
                    }
                    if (continuation.isActive) continuation.resume(Unit)
                }

                synchronized(playbackLock) {
                    if (playbackEpoch.get() != expectedEpoch) {
                        if (continuation.isActive) continuation.resume(Unit)
                        return@suspendCancellableCoroutine
                    }
                    playbackContinuation = continuation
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
                        .setUsage(streamSpec.usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                engine.setPitch(1.02f)
                engine.setSpeechRate(0.92f)
                val ttsParams = Bundle().apply {
                    putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, streamSpec.legacyStream)
                }
                val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, ttsParams, utteranceId)
                if (res != TextToSpeech.SUCCESS) {
                    done()
                    return@suspendCancellableCoroutine
                }
                timeoutJob = scope.launch {
                    delay(15_000L)
                    done()
                }
                continuation.invokeOnCancellation {
                    try {
                        engine.stop()
                    } catch (_: Exception) {
                    }
                    done()
                }
            }
        } catch (_: Exception) {
            // ignore TTS failure
        }
    }

    private fun synthesizeTonePcm(
        tone: AlertTone,
        isPreAlarm: Boolean,
        tailSec: Double = 0.50
    ): ShortArray {
        val (notesHz, noteSpacingSec, decayRate) = when (tone) {
            AlertTone.MARIMBA_CHIME -> Triple(
                if (isPreAlarm) listOf(392.0, 523.25) else listOf(523.25, 659.25, 783.99, 1046.5),
                0.18,
                4.8
            )
            AlertTone.TEMPLE_BELL -> Triple(
                if (isPreAlarm) listOf(432.0) else listOf(432.0, 648.0),
                0.30,
                2.6
            )
            AlertTone.CRYSTAL_DROP -> Triple(
                if (isPreAlarm) listOf(783.99, 1046.5) else listOf(880.0, 1174.66, 1318.51),
                0.16,
                5.5
            )
            AlertTone.GENTLE_RISE -> Triple(
                if (isPreAlarm) listOf(349.23, 440.0) else listOf(349.23, 440.0, 523.25, 698.46),
                0.19,
                4.2
            )
            AlertTone.FOCUS_PULSE -> Triple(
                if (isPreAlarm) listOf(587.33, 587.33) else listOf(587.33, 880.0, 587.33),
                0.16,
                6.5
            )
        }

        val totalDurationSec = notesHz.size * noteSpacingSec + tailSec
        val totalSamples = (SAMPLE_RATE * totalDurationSec).toInt()
        val buffer = ShortArray(totalSamples)

        notesHz.forEachIndexed { idx, freq ->
            val startSample = (idx * noteSpacingSec * SAMPLE_RATE).toInt()
            val decaySamples = (0.85 * SAMPLE_RATE).toInt()
            for (i in 0 until decaySamples) {
                val pos = startSample + i
                if (pos >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE
                val attack = (t / 0.012).coerceAtMost(1.0)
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
                val sampleVal = (buffer[pos] + (wave * envelope * 24000.0).toInt())
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                buffer[pos] = sampleVal.toShort()
            }
        }
        return buffer
    }

    /**
     * Produces a cached PCM WAV file for a built-in chime so MediaPlayer can loop it reliably.
     */
    fun ensureBuiltInToneWavFile(tone: AlertTone, isPreAlarm: Boolean): java.io.File? {
        return try {
            val suffix = if (isPreAlarm) "pre" else "full"
            val outFile = java.io.File(context.cacheDir, "cadence_tone_${tone.id}_$suffix.wav")
            if (outFile.exists() && outFile.length() > 44L) {
                return outFile
            }
            val pcm = synthesizeTonePcm(tone, isPreAlarm, tailSec = 1.15)
            val byteDataLen = pcm.size * 2
            val totalDataLen = byteDataLen + 36
            java.io.FileOutputStream(outFile).use { fos ->
                val header = ByteArray(44)
                header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
                header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
                header[4] = (totalDataLen and 0xff).toByte()
                header[5] = ((totalDataLen shr 8) and 0xff).toByte()
                header[6] = ((totalDataLen shr 16) and 0xff).toByte()
                header[7] = ((totalDataLen shr 24) and 0xff).toByte()
                header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
                header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
                header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
                header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
                header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
                header[20] = 1; header[21] = 0 // PCM
                header[22] = 1; header[23] = 0 // Mono
                header[24] = (SAMPLE_RATE and 0xff).toByte()
                header[25] = ((SAMPLE_RATE shr 8) and 0xff).toByte()
                header[26] = ((SAMPLE_RATE shr 16) and 0xff).toByte()
                header[27] = ((SAMPLE_RATE shr 24) and 0xff).toByte()
                val byteRate = SAMPLE_RATE * 2
                header[28] = (byteRate and 0xff).toByte()
                header[29] = ((byteRate shr 8) and 0xff).toByte()
                header[30] = ((byteRate shr 16) and 0xff).toByte()
                header[31] = ((byteRate shr 24) and 0xff).toByte()
                header[32] = 2; header[33] = 0 // Block align
                header[34] = 16; header[35] = 0 // Bits per sample
                header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
                header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
                header[40] = (byteDataLen and 0xff).toByte()
                header[41] = ((byteDataLen shr 8) and 0xff).toByte()
                header[42] = ((byteDataLen shr 16) and 0xff).toByte()
                header[43] = ((byteDataLen shr 24) and 0xff).toByte()
                fos.write(header)

                val pcmBytes = ByteArray(byteDataLen)
                for (i in pcm.indices) {
                    val sample = pcm[i].toInt()
                    pcmBytes[i * 2] = (sample and 0xff).toByte()
                    pcmBytes[i * 2 + 1] = ((sample shr 8) and 0xff).toByte()
                }
                fos.write(pcmBytes)
            }
            outFile
        } catch (_: Exception) {
            null
        }
    }

    fun speakForAlarmService(
        text: String,
        language: VoiceLanguage,
        preferredVoiceName: String? = null,
        onComplete: () -> Unit
    ) {
        scope.launch {
            var called = false
            fun finishOnce() {
                if (!called) {
                    called = true
                    onComplete()
                }
            }
            try {
                var waited = 0L
                while (!isTtsReady && waited < 3500L) {
                    delay(120L)
                    waited += 120L
                }
                val engine = tts
                if (engine == null || !isTtsReady) {
                    finishOnce()
                    return@launch
                }
                val utteranceId = "cadence_svc_utter_${System.currentTimeMillis()}"
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = Unit
                    override fun onDone(id: String?) {
                        if (id == utteranceId) finishOnce()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        if (id == utteranceId) finishOnce()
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
                val ttsParams = Bundle().apply {
                    putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
                }
                val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, ttsParams, utteranceId)
                if (res != TextToSpeech.SUCCESS) {
                    finishOnce()
                    return@launch
                }
                delay(12_000L)
                finishOnce()
            } catch (_: Exception) {
                finishOnce()
            }
        }
    }

    fun stopTtsOnly() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    private suspend fun playToneInternal(
        tone: AlertTone,
        isPreAlarm: Boolean,
        expectedEpoch: Long,
        streamSpec: PlaybackStreamSpec = resolvePlaybackStreamSpec()
    ) {
        if (playbackEpoch.get() != expectedEpoch) return
        var track: AudioTrack? = null
        var playedAudioTrack = false
        try {
            val buffer = synthesizeTonePcm(tone, isPreAlarm, tailSec = 0.50)

            val attrs = AudioAttributes.Builder()
                .setUsage(streamSpec.usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            val minBufBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val streamBufBytes = maxOf(minBufBytes * 2, 8192)

            val created = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(streamBufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track = created

            if (created.state != AudioTrack.STATE_INITIALIZED) {
                return
            }

            synchronized(playbackLock) {
                if (playbackEpoch.get() != expectedEpoch) return
                activeTrack = created
            }

            created.play()
            var offset = 0
            val chunkSize = 2048
            while (offset < buffer.size && playbackEpoch.get() == expectedEpoch) {
                val count = minOf(chunkSize, buffer.size - offset)
                val written = created.write(buffer, offset, count)
                if (written < 0) break
                offset += count
            }
            if (offset > 0 && playbackEpoch.get() == expectedEpoch) {
                playedAudioTrack = true
                delay(300L)
            }
        } catch (_: Exception) {
            playedAudioTrack = false
        } finally {
            synchronized(playbackLock) {
                try {
                    if (track != null) {
                        if (activeTrack === track) activeTrack = null
                        track.stop()
                        track.release()
                    }
                } catch (_: Exception) {
                }
            }
        }

        // Guaranteed audible fallback if AudioTrack HAL failed
        if (!playedAudioTrack && playbackEpoch.get() == expectedEpoch) {
            val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            if (fallbackUri != null) {
                playFallbackRingtoneUntilFinished(fallbackUri, expectedEpoch, streamSpec)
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
        fullScreenTargetIntent: PendingIntent? = null,
        alertId: String = ""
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
        val targetChannel = if (isAlarm && includeStopAction) ALARM_FG_CHANNEL_ID else CHANNEL_ID

        val builder = NotificationCompat.Builder(context, targetChannel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setContentIntent(resolvedFullScreen)
            .setOngoing(includeStopAction)
            .setAutoCancel(!includeStopAction)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (isAlarm) {
            builder.setFullScreenIntent(resolvedFullScreen, true)
        }

        if (includeStopAction) {
            val stopIntent = AlarmAudioService.createReadAndStopIntent(context, alertId)
            val stopPendingIntent = PendingIntent.getService(
                context,
                notificationId + 777,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Read & Stop Alarm", stopPendingIntent)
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
