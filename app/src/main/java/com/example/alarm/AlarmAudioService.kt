package com.example.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import com.example.data.PreferencesRepository
import com.example.util.AlertEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground Service (mediaPlayback) launched by RoutineAlarmReceiver so full-length
 * user-selected audio files / ringtones or voice alerts finish playing completely even when
 * the app is closed from Recents or the screen is locked.
 */
class AlarmAudioService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var currentPlaybackJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_PLAY_BLOCK
        val appContext = applicationContext
        val alertEngine = AlertEngine.getInstance(appContext)

        if (action == ACTION_STOP_ALARM) {
            currentPlaybackJob?.cancel()
            alertEngine.stopActivePlayback()
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notifId = intent?.getIntExtra(RoutineAlarmScheduler.EXTRA_NOTIF_ID, 4401) ?: 4401
        val title = intent?.getStringExtra(RoutineAlarmScheduler.EXTRA_TITLE) ?: "Scheduled Block"
        val isPreAlarm = intent?.getBooleanExtra(RoutineAlarmScheduler.EXTRA_IS_PRE_ALARM, false) ?: false
        val preMins = intent?.getIntExtra(RoutineAlarmScheduler.EXTRA_PRE_ALARM_MINUTES, 0) ?: 0
        val customBody = intent?.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_BODY)
        val customSpoken = intent?.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_SPOKEN)
        val isLedgerReminder = action == ACTION_PLAY_LEDGER_REMINDER

        val fgNotifTitle = when {
            isLedgerReminder -> "Payment Reminder"
            isPreAlarm -> "Upcoming in ${preMins}m"
            else -> "Time to Start"
        }
        val fgNotifBody = customBody ?: title

        val fgNotification = alertEngine.buildAlarmNotification(
            title = fgNotifTitle,
            body = fgNotifBody,
            notificationId = notifId,
            isAlarm = true,
            includeStopAction = true
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                notifId,
                fgNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(notifId, fgNotification)
        }

        acquireWakeLock()
        currentPlaybackJob?.cancel()
        currentPlaybackJob = serviceScope.launch {
            try {
                val prefs = PreferencesRepository(appContext).getSnapshot()
                // Strict mutual exclusivity: EITHER TTS Voice OR Tone/Custom File
                val useVoiceOnly = prefs.voiceAlertEnabled

                if (isLedgerReminder) {
                    val remVoice = intent?.getBooleanExtra(RoutineAlarmScheduler.EXTRA_VOICE, true) ?: true
                    val effectiveVoice = useVoiceOnly && remVoice
                    val effectiveSound = !useVoiceOnly && (prefs.chimeEnabled || prefs.systemRingtoneEnabled)
                    alertEngine.triggerBlockAlertBlocking(
                        title = title,
                        isPreAlarm = false,
                        preAlarmMinutes = 0,
                        sound = effectiveSound,
                        vibrate = true,
                        notification = true,
                        voice = effectiveVoice,
                        voiceLanguage = prefs.voiceLanguage,
                        alertTone = prefs.selectedTone,
                        preferredVoiceName = prefs.preferredVoiceName,
                        systemRingtoneEnabled = prefs.systemRingtoneEnabled,
                        systemRingtoneUri = prefs.systemRingtoneUri,
                        flashEnabled = prefs.flashAlertEnabled,
                        customNotifTitle = "Payment Reminder",
                        customBody = fgNotifBody,
                        customSpoken = customSpoken ?: fgNotifBody,
                        notificationId = notifId,
                        postNotif = false
                    )
                } else {
                    val blockSound = intent?.getBooleanExtra(RoutineAlarmScheduler.EXTRA_SOUND, true) ?: true
                    val blockVibrate = intent?.getBooleanExtra(RoutineAlarmScheduler.EXTRA_VIBRATE, true) ?: true
                    val blockNotif = intent?.getBooleanExtra(RoutineAlarmScheduler.EXTRA_NOTIFICATION, true) ?: true
                    val blockVoice = intent?.getBooleanExtra(RoutineAlarmScheduler.EXTRA_VOICE, true) ?: true
                    val blockAudioAllowed = blockSound || blockVoice
                    val effectiveVoice = useVoiceOnly && blockAudioAllowed
                    val effectiveSound = !useVoiceOnly && blockAudioAllowed && (prefs.chimeEnabled || prefs.systemRingtoneEnabled)

                    alertEngine.triggerBlockAlertBlocking(
                        title = title,
                        isPreAlarm = isPreAlarm,
                        preAlarmMinutes = preMins,
                        sound = effectiveSound,
                        vibrate = blockVibrate,
                        notification = blockNotif,
                        voice = effectiveVoice,
                        voiceLanguage = prefs.voiceLanguage,
                        alertTone = prefs.selectedTone,
                        preferredVoiceName = prefs.preferredVoiceName,
                        systemRingtoneEnabled = prefs.systemRingtoneEnabled,
                        systemRingtoneUri = prefs.systemRingtoneUri,
                        flashEnabled = prefs.flashAlertEnabled,
                        notificationId = notifId,
                        postNotif = false
                    )
                }

                RoutineAlarmScheduler.rescheduleAll(appContext)
            } finally {
                // Detach foreground so the lock-screen notification stays visible after full tone finishes
                alertEngine.postNotification(fgNotifTitle, fgNotifBody, notifId, isAlarm = true)
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cadence:alarm_audio_service")
            }
            if (wakeLock?.isHeld != true) {
                wakeLock?.acquire(5 * 60 * 1000L)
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
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY_BLOCK = "com.example.alarm.SERVICE_PLAY_BLOCK"
        const val ACTION_PLAY_LEDGER_REMINDER = "com.example.alarm.SERVICE_PLAY_LEDGER_REMINDER"
        const val ACTION_STOP_ALARM = "com.example.alarm.SERVICE_STOP_ALARM"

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

        fun createStopIntent(context: Context): Intent {
            return Intent(context, AlarmAudioService::class.java).apply {
                action = ACTION_STOP_ALARM
            }
        }
    }
}
