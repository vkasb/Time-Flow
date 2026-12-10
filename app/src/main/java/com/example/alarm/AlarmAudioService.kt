package com.example.alarm

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.example.data.PreferencesRepository
import com.example.util.AlertEngine
import com.example.util.DateTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Sticky Foreground Service (mediaPlayback) that runs looping alarm sound (MediaPlayer)
 * and looping vibration on a high-importance notification channel.
 *
 * Properly releases MediaPlayer and stops foreground ONLY when the user explicitly triggers
 * "Read & Stop Alarm" (or Snooze), marking the alert acknowledged in ActiveAlertStore.
 * Survives backgrounding, screen lock, audio focus changes, and MediaPlayer errors.
 */
class AlarmAudioService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var pausedByAudioFocus: Boolean = false
    private var ttsSpeaking: Boolean = false

    private var currentRecord: ActiveAlertRecord? = null
    private var candidateUris: List<Uri> = emptyList()
    private var currentUriIndex: Int = 0
    private var soundEnabledForAlert: Boolean = true
    private var isExplicitlyStopped: Boolean = false
    private var currentAlarmSessionId: Long = 0L

    private val focusRecoveryRunnable = Runnable {
        if (!isExplicitlyStopped && currentRecord != null && pausedByAudioFocus) {
            if (requestAlarmAudioFocus()) {
                pausedByAudioFocus = false
                resumeOrRestartPlayer()
            } else {
                // Retry again shortly until user acknowledges alarm or focus returns
                scheduleFocusRecoveryRetry()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        mainHandler.post {
            if (isExplicitlyStopped || currentRecord == null) return@post
            when (focusChange) {
                AudioManager.AUDIOFOCUS_GAIN -> {
                    mainHandler.removeCallbacks(focusRecoveryRunnable)
                    hasAudioFocus = true
                    pausedByAudioFocus = false
                    updatePlayerVolume()
                    resumeOrRestartPlayer()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    try {
                        mediaPlayer?.setVolume(0.25f, 0.25f)
                    } catch (_: Exception) {
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    pausedByAudioFocus = true
                    try {
                        if (mediaPlayer?.isPlaying == true) {
                            mediaPlayer?.pause()
                        }
                    } catch (_: Exception) {
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS -> {
                    hasAudioFocus = false
                    pausedByAudioFocus = true
                    try {
                        if (mediaPlayer?.isPlaying == true) {
                            mediaPlayer?.pause()
                        }
                    } catch (_: Exception) {
                    }
                    // Do not silently die on external focus theft; attempt safe recovery
                    scheduleFocusRecoveryRetry()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val appContext = applicationContext
        val alertEngine = AlertEngine.getInstance(appContext)

        when (action) {
            ACTION_READ_AND_STOP_ALARM, ACTION_STOP_ALARM -> {
                val explicitId = intent.getStringExtra(EXTRA_ALERT_ID).orEmpty()
                handleReadAndStop(explicitId)
                return START_NOT_STICKY
            }
            ACTION_SNOOZE_ALARM -> {
                val explicitId = intent.getStringExtra(EXTRA_ALERT_ID).orEmpty()
                handleSnooze(explicitId)
                return START_NOT_STICKY
            }
        }

        val record = if (intent != null) {
            val isLedger = action == ACTION_PLAY_LEDGER_REMINDER
            ActiveAlertStore.fromIntent(
                intent = intent,
                fallbackId = "alert_${System.currentTimeMillis()}",
                isLedgerReminder = isLedger
            )
        } else {
            // START_STICKY restart after OS killed service process
            ActiveAlertStore.getActiveUnacknowledgedAlert(appContext)
        }

        if (record == null || ActiveAlertStore.isAlertAcknowledged(appContext, record.alertId)) {
            if (intent != null) {
                // Satisfy startForegroundService contract before stopping cleanly
                val placeholderNotif = alertEngine.buildAlarmNotification(
                    title = "Time Flow Alarm",
                    body = "Alarm completed",
                    notificationId = record?.notifId ?: 4401,
                    isAlarm = true,
                    includeStopAction = true,
                    alertId = record?.alertId.orEmpty()
                )
                startForegroundCompat(record?.notifId ?: 4401, placeholderNotif)
            }
            cleanupPlaybackResources(clearActiveFlag = true)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        // Persist immediately as active unacknowledged alert
        ActiveAlertStore.saveActiveAlert(appContext, record)
        isExplicitlyStopped = false
        pausedByAudioFocus = false
        currentRecord = record
        activeRingingAlertId = record.alertId
        val sessionId = ++currentAlarmSessionId

        val alarmScreenIntent = AlarmActivity.createIntent(
            context = appContext,
            alertId = record.alertId,
            title = record.title,
            subtitle = record.subtitle,
            body = record.body,
            emoji = record.emoji,
            customToneUri = record.customToneUri,
            isLedgerReminder = record.isLedgerReminder
        )
        val fullScreenPendingIntent = PendingIntent.getActivity(
            appContext,
            record.notifId + 333,
            alarmScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fgNotification = alertEngine.buildAlarmNotification(
            title = record.subtitle,
            body = record.body,
            notificationId = record.notifId,
            isAlarm = true,
            includeStopAction = true,
            fullScreenTargetIntent = fullScreenPendingIntent,
            alertId = record.alertId
        )
        startForegroundCompat(record.notifId, fgNotification)
        acquireWakeLock()

        serviceScope.launch {
            val prefs = PreferencesRepository(appContext).getSnapshot()
            val todayKey = DateTimeUtils.todayDateKey()

            // Respect Holiday Mute mode for fresh scheduled block alarms (not snooze or ledger)
            if (intent != null && !record.isLedgerReminder && !record.isSnooze && prefs.isDateMuted(todayKey)) {
                ActiveAlertStore.acknowledgeAlert(appContext, record.alertId)
                RoutineAlarmScheduler.rescheduleAll(appContext)
                mainHandler.post {
                    if (sessionId == currentAlarmSessionId) {
                        isExplicitlyStopped = true
                        cleanupPlaybackResources(clearActiveFlag = true)
                        ServiceCompat.stopForeground(this@AlarmAudioService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
                return@launch
            }

            // Re-check acknowledgment in case user tapped Read & Stop while preferences loaded
            if (ActiveAlertStore.isAlertAcknowledged(appContext, record.alertId)) {
                mainHandler.post {
                    if (sessionId == currentAlarmSessionId) {
                        isExplicitlyStopped = true
                        cleanupPlaybackResources(clearActiveFlag = true)
                        ServiceCompat.stopForeground(this@AlarmAudioService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
                return@launch
            }

            RoutineAlarmScheduler.rescheduleAllAsync(appContext)

            // Prepare candidate looping audio URIs (including cached WAV for built-in chimes)
            val resolvedUris = buildCandidateAudioUris(appContext, alertEngine, record, prefs)
            val shouldPlaySound = record.soundEnabled && resolvedUris.isNotEmpty()

            mainHandler.post {
                if (isExplicitlyStopped || sessionId != currentAlarmSessionId) return@post

                // Surface lock-screen / full-screen AlarmActivity
                try {
                    startActivity(alarmScreenIntent)
                } catch (_: Exception) {
                    // Notification fullScreenIntent acts as fallback
                }

                // Start looping vibration until explicit Read & Stop Alarm
                if (record.vibrateEnabled) {
                    startLoopingVibration()
                }

                // Optional camera flash blink
                if (prefs.flashAlertEnabled) {
                    serviceScope.launch { alertEngine.triggerFlashBlink(blinks = if (record.isPreAlarm) 2 else 3) }
                }

                // Start looping MediaPlayer alarm sound
                soundEnabledForAlert = shouldPlaySound
                candidateUris = resolvedUris
                currentUriIndex = 0

                if (shouldPlaySound && resolvedUris.isNotEmpty()) {
                    requestAlarmAudioFocus()
                    startLoopingMediaPlayer(sessionId)
                }

                // Optionally speak announcement via TTS while ducking looping MediaPlayer
                val voiceAllowed = if (record.isLedgerReminder) {
                    prefs.voiceAlertEnabled && record.voiceEnabled
                } else {
                    prefs.voiceAlertEnabled && record.voiceEnabled
                }
                if (voiceAllowed) {
                    val spokenText = if (record.isLedgerReminder) {
                        val baseSpoken = record.customSpoken.takeIf { it.isNotBlank() } ?: record.title
                        alertEngine.appendTimeIfEnabled(
                            baseText = baseSpoken,
                            language = prefs.voiceLanguage,
                            speakTimeAfterAlert = prefs.speakTimeAfterAlert,
                            use24HourFormat = prefs.use24HourFormat
                        )
                    } else {
                        alertEngine.resolveBlockAnnouncementText(
                            title = record.title,
                            isPreAlarm = record.isPreAlarm,
                            preAlarmMinutes = record.preAlarmMinutes,
                            language = prefs.voiceLanguage,
                            blockCustomVoiceMessage = record.customVoiceMessage,
                            globalDefaultVoiceMessage = prefs.defaultVoiceMessage,
                            speakTimeAfterAlert = prefs.speakTimeAfterAlert,
                            use24HourFormat = prefs.use24HourFormat
                        )
                    }
                    ttsSpeaking = true
                    updatePlayerVolume()
                    alertEngine.speakForAlarmService(
                        text = spokenText,
                        language = prefs.voiceLanguage,
                        preferredVoiceName = prefs.preferredVoiceName
                    ) {
                        mainHandler.post {
                            ttsSpeaking = false
                            updatePlayerVolume()
                        }
                    }
                }
            }
        }

        return START_STICKY
    }

    private fun handleReadAndStop(explicitAlertId: String) {
        isExplicitlyStopped = true
        val notifToCancel = currentRecord?.notifId
        val targetId = explicitAlertId.ifBlank { currentRecord?.alertId.orEmpty() }
        ActiveAlertStore.acknowledgeAlert(applicationContext, targetId)
        val alertEngine = AlertEngine.getInstance(applicationContext)
        alertEngine.stopActivePlayback()
        alertEngine.notifyAlarmDismissed()
        cleanupPlaybackResources(clearActiveFlag = true)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (notifToCancel != null) {
            try {
                NotificationManagerCompat.from(applicationContext).cancel(notifToCancel)
            } catch (_: Exception) {
            }
        }
        stopSelf()
    }

    private fun handleSnooze(explicitAlertId: String) {
        isExplicitlyStopped = true
        val record = currentRecord ?: ActiveAlertStore.getActiveUnacknowledgedAlert(applicationContext)
        val notifToCancel = record?.notifId
        val targetId = explicitAlertId.ifBlank { record?.alertId.orEmpty() }
        if (record != null) {
            RoutineAlarmScheduler.scheduleSnooze(
                context = applicationContext,
                title = record.title,
                emoji = record.emoji,
                customToneUri = record.customToneUri,
                isLedgerReminder = record.isLedgerReminder,
                customBody = record.body.ifBlank { null },
                minutes = 5
            )
        }
        ActiveAlertStore.acknowledgeAlert(applicationContext, targetId)
        val alertEngine = AlertEngine.getInstance(applicationContext)
        alertEngine.stopActivePlayback()
        alertEngine.notifyAlarmDismissed()
        cleanupPlaybackResources(clearActiveFlag = true)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (notifToCancel != null) {
            try {
                NotificationManagerCompat.from(applicationContext).cancel(notifToCancel)
            } catch (_: Exception) {
            }
        }
        stopSelf()
    }

    private fun buildCandidateAudioUris(
        context: Context,
        alertEngine: AlertEngine,
        record: ActiveAlertRecord,
        prefs: com.example.data.UserPreferences
    ): List<Uri> {
        val list = mutableListOf<Uri>()
        fun addUnique(uri: Uri?) {
            if (uri != null && !list.contains(uri)) {
                list.add(uri)
            }
        }

        val chosenBuiltInTone = record.builtInToneId
            .takeIf { it.isNotBlank() }
            ?.let { com.example.util.AlertTone.fromId(it) }
            ?: prefs.selectedTone

        if (!record.soundEnabled) {
            return emptyList()
        }

        if (record.customToneUri.isNotBlank()) {
            try {
                addUnique(Uri.parse(record.customToneUri))
            } catch (_: Exception) {
            }
        }
        if (prefs.systemRingtoneEnabled && prefs.systemRingtoneUri.isNotBlank()) {
            try {
                addUnique(Uri.parse(prefs.systemRingtoneUri))
            } catch (_: Exception) {
            }
        }
        if (prefs.chimeEnabled || record.builtInToneId.isNotBlank()) {
            alertEngine.ensureBuiltInToneWavFile(chosenBuiltInTone, record.isPreAlarm)?.let { wav ->
                addUnique(Uri.fromFile(wav))
            }
        }

        // Append safe built-in & default alarm fallbacks whenever sound stages are enabled
        if (prefs.chimeEnabled || prefs.systemRingtoneEnabled || record.customToneUri.isNotBlank() || record.builtInToneId.isNotBlank()) {
            addUnique(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            addUnique(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
            addUnique(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            alertEngine.ensureBuiltInToneWavFile(chosenBuiltInTone, false)?.let { wav ->
                addUnique(Uri.fromFile(wav))
            }
        }
        return list
    }

    private fun startLoopingMediaPlayer(sessionId: Long) {
        if (isExplicitlyStopped || sessionId != currentAlarmSessionId) return
        if (candidateUris.isEmpty()) return

        releaseMediaPlayerOnly()
        val uri = candidateUris.getOrElse(currentUriIndex) { candidateUris.first() }
        val player = MediaPlayer()
        mediaPlayer = player

        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            player.setDataSource(applicationContext, uri)
            player.isLooping = true

            player.setOnPreparedListener { mp ->
                if (isExplicitlyStopped || sessionId != currentAlarmSessionId || mediaPlayer !== mp) {
                    try {
                        mp.release()
                    } catch (_: Exception) {
                    }
                    return@setOnPreparedListener
                }
                updatePlayerVolume()
                if (!pausedByAudioFocus) {
                    try {
                        mp.start()
                    } catch (_: Exception) {
                        advanceFallbackOrRetry(sessionId)
                    }
                }
            }

            player.setOnErrorListener { mp, _, _ ->
                if (mediaPlayer === mp) {
                    advanceFallbackOrRetry(sessionId)
                }
                true
            }

            player.setOnCompletionListener { mp ->
                // Guard against OEM MediaPlayer implementations that fire onCompletion despite isLooping=true
                if (!isExplicitlyStopped && sessionId == currentAlarmSessionId && mediaPlayer === mp) {
                    try {
                        mp.seekTo(0)
                        mp.start()
                    } catch (_: Exception) {
                        advanceFallbackOrRetry(sessionId)
                    }
                }
            }

            player.prepareAsync()
        } catch (_: Exception) {
            advanceFallbackOrRetry(sessionId)
        }
    }

    private fun advanceFallbackOrRetry(sessionId: Long) {
        releaseMediaPlayerOnly()
        if (isExplicitlyStopped || sessionId != currentAlarmSessionId || candidateUris.isEmpty()) return
        if (currentUriIndex + 1 < candidateUris.size) {
            currentUriIndex++
            mainHandler.post { startLoopingMediaPlayer(sessionId) }
        } else {
            // Reset to last safe fallback URI after brief cooldown so alarm never dies silently
            currentUriIndex = (candidateUris.size - 1).coerceAtLeast(0)
            mainHandler.postDelayed({
                if (!isExplicitlyStopped && sessionId == currentAlarmSessionId) {
                    startLoopingMediaPlayer(sessionId)
                }
            }, 800L)
        }
    }

    private fun resumeOrRestartPlayer() {
        if (isExplicitlyStopped || currentRecord == null || !soundEnabledForAlert) return
        val mp = mediaPlayer
        if (mp != null) {
            try {
                updatePlayerVolume()
                if (!mp.isPlaying) {
                    mp.start()
                }
                return
            } catch (_: Exception) {
                // Fall through to full recreate
            }
        }
        startLoopingMediaPlayer(currentAlarmSessionId)
    }

    private fun updatePlayerVolume() {
        val vol = if (ttsSpeaking) 0.20f else 1.0f
        try {
            mediaPlayer?.setVolume(vol, vol)
        } catch (_: Exception) {
        }
    }

    private fun requestAlarmAudioFocus(): Boolean {
        val am = audioManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val existing = audioFocusRequest
                val req = existing ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(true)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener(audioFocusListener, mainHandler)
                    .build().also { audioFocusRequest = it }
                val res = am.requestAudioFocus(req)
                hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                hasAudioFocus
            } else {
                @Suppress("DEPRECATION")
                val res = am.requestAudioFocus(
                    audioFocusListener,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
                hasAudioFocus = (res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                hasAudioFocus
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun abandonAlarmAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusListener)
            }
        } catch (_: Exception) {
        }
        audioFocusRequest = null
        hasAudioFocus = false
    }

    private fun scheduleFocusRecoveryRetry() {
        mainHandler.removeCallbacks(focusRecoveryRunnable)
        mainHandler.postDelayed(focusRecoveryRunnable, 2500L)
    }

    @Suppress("DEPRECATION")
    private fun startLoopingVibration() {
        try {
            val vibrator = getVibrator() ?: return
            if (!vibrator.hasVibrator()) return
            val pattern = longArrayOf(0, 500, 350, 500, 350)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = android.os.VibrationAttributes.Builder()
                    .setUsage(android.os.VibrationAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
            } else {
                vibrator.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun stopVibration() {
        try {
            getVibrator()?.cancel()
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = applicationContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun releaseMediaPlayerOnly() {
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: Exception) {
            }
            try {
                mp.reset()
            } catch (_: Exception) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun cleanupPlaybackResources(clearActiveFlag: Boolean) {
        mainHandler.removeCallbacks(focusRecoveryRunnable)
        releaseMediaPlayerOnly()
        stopVibration()
        AlertEngine.getInstance(applicationContext).stopTtsOnly()
        abandonAlarmAudioFocus()
        releaseWakeLock()
        ttsSpeaking = false
        pausedByAudioFocus = false
        if (clearActiveFlag) {
            currentRecord = null
            activeRingingAlertId = null
        }
    }

    private fun startForegroundCompat(notifId: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                notifId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(notifId, notification)
        }
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cadence:alarm_audio_service")
            }
            if (wakeLock?.isHeld != true) {
                wakeLock?.acquire(30 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        // Release resources safely WITHOUT acknowledging ActiveAlertStore unless explicitly stopped,
        // so START_STICKY / app restart can resume unacknowledged alarms.
        cleanupPlaybackResources(clearActiveFlag = true)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY_BLOCK = "com.example.alarm.SERVICE_PLAY_BLOCK"
        const val ACTION_PLAY_LEDGER_REMINDER = "com.example.alarm.SERVICE_PLAY_LEDGER_REMINDER"
        const val ACTION_READ_AND_STOP_ALARM = "com.example.alarm.SERVICE_READ_AND_STOP_ALARM"
        const val ACTION_STOP_ALARM = "com.example.alarm.SERVICE_STOP_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.example.alarm.SERVICE_SNOOZE_ALARM"
        const val EXTRA_ALERT_ID = "extra_alarm_service_alert_id"

        @Volatile
        private var activeRingingAlertId: String? = null

        fun isActivelyRinging(alertId: String? = null): Boolean {
            val active = activeRingingAlertId ?: return false
            return alertId.isNullOrBlank() || active == alertId
        }

        fun createBlockAlarmIntent(context: Context, sourceIntent: Intent): Intent {
            return Intent(context, AlarmAudioService::class.java).apply {
                action = ACTION_PLAY_BLOCK
                putExtras(sourceIntent)
            }
        }

        fun createLedgerReminderIntent(context: Context, sourceIntent: Intent): Intent {
            return Intent(context, AlarmAudioService::class.java).apply {
                action = ACTION_PLAY_LEDGER_REMINDER
                putExtras(sourceIntent)
            }
        }

        fun createReadAndStopIntent(context: Context, alertId: String = ""): Intent {
            return Intent(context, AlarmAudioService::class.java).apply {
                action = ACTION_READ_AND_STOP_ALARM
                putExtra(EXTRA_ALERT_ID, alertId)
            }
        }

        fun createStopIntent(context: Context, alertId: String = ""): Intent {
            return createReadAndStopIntent(context, alertId)
        }

        fun createSnoozeIntent(context: Context, alertId: String = ""): Intent {
            return Intent(context, AlarmAudioService::class.java).apply {
                action = ACTION_SNOOZE_ALARM
                putExtra(EXTRA_ALERT_ID, alertId)
            }
        }
    }
}
