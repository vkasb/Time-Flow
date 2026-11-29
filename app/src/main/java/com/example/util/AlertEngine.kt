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
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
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
 * Offline Audio Chime Synthesizer, Android System Ringtone Player, Torch Flash Blinker,
 * Haptic Vibrator, System Notification poster, and Human-Like Text-to-Speech alert engine.
 */
class AlertEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tts: TextToSpeech? = null
    private val alertPrefs by lazy {
        context.getSharedPreferences("cadence_fired_alerts", Context.MODE_PRIVATE)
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

    /**
     * Thread-safe deduplication shared between foreground ViewModels and background AlarmReceiver
     * so the same block/reminder minute never fires twice.
     */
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
            val ringtone = RingtoneManager.getRingtone(context, uri)
            ringtone?.getTitle(context)?.takeIf { it.isNotBlank() } ?: "Selected System Ringtone"
        } catch (_: Exception) {
            "Selected System Ringtone"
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
     * Fires vibration & optional camera flash blink, plays either the chosen System Ringtone
     * or built-in Chime BEFORE posting notification & speaking human-like voice alert.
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
        flashEnabled: Boolean = false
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
                flashEnabled = flashEnabled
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
        notificationId: Int = title.hashCode()
    ) {
        val message = customSpoken ?: buildAnnouncementText(title, isPreAlarm, preAlarmMinutes, voiceLanguage)
        val notifTitle = customNotifTitle ?: if (isPreAlarm) "Upcoming in ${preAlarmMinutes}m" else "Time to Start"
        val notifBody = customBody ?: "$title — $message"

        if (notification) {
            postNotification(notifTitle, notifBody, notificationId, isAlarm = true)
        }
        if (vibrate) {
            triggerVibration(isPreAlarm = isPreAlarm)
        }
        if (flashEnabled) {
            scope.launch { triggerFlashBlink(blinks = if (isPreAlarm) 2 else 3) }
        }
        if (sound) {
            if (systemRingtoneEnabled) {
                playSystemRingtoneSync(systemRingtoneUri)
            } else {
                playToneSync(tone = alertTone, isPreAlarm = isPreAlarm)
            }
            delay(180L)
        }
        if (voice) {
            speak(message, voiceLanguage, preferredVoiceName)
            // Give cold-started TTS engine a brief window to speak before WakeLock releases
            var waited = 0L
            while (!isTtsReady && waited < 1500L) {
                delay(150L)
                waited += 150L
            }
            delay(2200L)
        }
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
        flashEnabled: Boolean = false
    ) {
        scope.launch {
            triggerVibration(isPreAlarm = false)
            if (flashEnabled) {
                launch { triggerFlashBlink(blinks = 2) }
            }
            if (systemRingtoneEnabled) {
                playSystemRingtoneSync(systemRingtoneUri)
                delay(180L)
            } else if (chimeEnabled) {
                playToneSync(tone = alertTone, isPreAlarm = false)
                delay(180L)
            }
            if (voiceEnabled) {
                val spoken = if (voiceLanguage == VoiceLanguage.HI_IN) {
                    "शाबाश! आपका सत्र पूरा हो गया है: $title।"
                } else {
                    "Nice work! You completed your focus session for $title."
                }
                speak(spoken, voiceLanguage, preferredVoiceName)
            }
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
        flashEnabled: Boolean = false
    ) {
        scope.launch {
            triggerVibration(isPreAlarm = false)
            if (flashEnabled) {
                launch { triggerFlashBlink(blinks = 3) }
            }
            if (systemRingtoneEnabled) {
                playSystemRingtoneSync(systemRingtoneUri)
                delay(180L)
            } else if (chimeEnabled) {
                playToneSync(tone = alertTone, isPreAlarm = false)
                delay(180L)
            }
            val sampleText = if (voiceLanguage == VoiceLanguage.HI_IN) {
                "नमस्ते! 5 मिनट में आपका अगला काम शुरू होगा: गहरा अध्ययन। अलर्ट और आवाज़ बिल्कुल तैयार हैं।"
            } else {
                "Hey there, just a quick heads up. In 5 minutes, you have Deep Study. Your alerts are ready."
            }
            postNotification("Cadence Alert Ready", sampleText, 99101)
            if (voiceEnabled) {
                speak(sampleText, voiceLanguage, preferredVoiceName)
            }
        }
    }

    fun previewTone(tone: AlertTone) {
        scope.launch {
            playToneSync(tone = tone, isPreAlarm = false)
        }
    }

    private suspend fun playSystemRingtoneSync(uriString: String) {
        try {
            val uri = if (uriString.isNotBlank()) {
                Uri.parse(uriString)
            } else {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
            val ringtone = RingtoneManager.getRingtone(context, uri) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            }
            ringtone.play()
            delay(2400L)
            if (ringtone.isPlaying) {
                ringtone.stop()
            }
        } catch (_: Exception) {
            // Fallback silently if device has no ringtone audio output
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

    private suspend fun playToneSync(tone: AlertTone, isPreAlarm: Boolean) {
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

            track.write(buffer, 0, buffer.size)
            track.play()
            val chimeWaitMs = ((notesHz.size * noteSpacingSec + 0.22) * 1000).toLong()
            delay(chimeWaitMs)
            scope.launch {
                delay(350L)
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
            // Audio output unavailable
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

    fun postNotification(title: String, body: String, notificationId: Int, isAlarm: Boolean = true) {
        if (!hasNotificationPermission()) return
        try {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
                .setContentIntent(openPendingIntent)
                .setAutoCancel(true)

            if (isAlarm) {
                builder.setFullScreenIntent(openPendingIntent, true)
            }

            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission denied
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
            // ignore
        }
    }
}
