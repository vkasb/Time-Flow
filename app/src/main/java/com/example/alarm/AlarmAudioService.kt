package com.example.alarm

import android.app.PendingIntent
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
import com.example.util.DateTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground Service (mediaPlayback) launched by RoutineAlarmReceiver so full-length
 * user-selected audio files / ringtones or voice alerts finish playing completely even when
 * the app is closed from Recents or the screen is locked, while presenting the full-screen
 * AlarmActivity with Stop & Snooze 5 min actions.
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
            alertEngine.notifyAlarmDismissed()
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notifId = intent?.getIntExtra(RoutineAlarmScheduler.EXTRA_NOTIF_ID, 4401) ?: 4401
        val title = intent?.getStringExtra(RoutineAlarmScheduler.EXTRA_TITLE) ?: "Scheduled Block"
        val emoji = intent?.getStringExtra(RoutineAlarmScheduler.EXTRA_EMOJI)?.takeIf { it.isNotBlank() }
            ?: if (action == ACTION_PLAY_LEDGER_REMINDER) "💰" else "⏰"
        val customToneUri = intent?.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_TONE_URI).orEmpty()
        val isSnooze = intent?.getBooleanExtra(RoutineAlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
        val isPreAlarm = intent?.getBooleanExtra(RoutineAlarmScheduler.EXTRA_IS_PRE_ALARM, false) ?: false
        val preMins = intent?.getIntExtra(RoutineAlarmScheduler.EXTRA_PRE_ALARM_MINUTES, 0) ?: 0
        val customBody = intent?.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_BODY)
        val customSpoken = intent?.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_SPOKEN)
        val isLedgerReminder = action == ACTION_PLAY_LEDGER_REMINDER

        val fgNotifTitle = when {
            isLedgerReminder -> "Payment Reminder"
            isSnooze -> "Snoozed Alarm"
            isPreAlarm -> "Upcoming in ${preMins}m"
            else -> "Time to Start"
        }
        val fgNotifBody = customBody ?: title

        val alarmScreenIntent = AlarmActivity.createIntent(
            context = appContext,
            title = title,
            subtitle = fgNotifTitle,
            body = fgNotifBody,
            emoji = emoji,
            customToneUri = customToneUri,
            isLedgerReminder = isLedgerReminder
        )
        val fullScreenPendingIntent = PendingIntent.getActivity(
            appContext,
            notifId + 333,
            alarmScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fgNotification = alertEngine.buildAlarmNotification(
            title = fgNotifTitle,
            body = fgNotifBody,
            notificationId = notifId,
            isAlarm = true,
            includeStopAction = true,
            fullScreenTargetIntent = fullScreenPendingIntent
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
            var skippedBecauseMuted = false
            try {
                val prefs = PreferencesRepository(appContext).getSnapshot()
                val todayKey = DateTimeUtils.todayDateKey()
                if (!isLedgerReminder && !isSnooze && prefs.isDateMuted(todayKey)) {
                    skippedBecauseMuted = true
                    RoutineAlarmScheduler.rescheduleAll(appContext)
                    return@launch
                }

                // Present full-screen AlarmActivity (for both unlocked & lock-screen states)
                try {
                    startActivity(alarmScreenIntent)
                } catch (_: Exception) {
                    // Fallback handled by notification's fullScreenIntent
                }

                if (isLedgerReminder) {
                    val remVoice = intent?.getBooleanExtra(RoutineAlarmScheduler.EXTRA_VOICE, true) ?: true
                    alertEngine.triggerBlockAlertBlocking(
                        title = title,
                        isPreAlarm = false,
                        preAlarmMinutes = 0,
                        chimeEnabled = prefs.chimeEnabled,
                        vibrate = true,
                        notification = true,
                        voiceEnabled = prefs.voiceAlertEnabled && remVoice,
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

                    val rawChime = blockSound && prefs.chimeEnabled
                    val rawSelectedTone = blockSound && prefs.systemRingtoneEnabled
                    val rawCustomTone = if (blockSound) customToneUri else ""
                    val rawVoice = blockVoice && prefs.voiceAlertEnabled
                    val anyRawAudio = rawChime || rawSelectedTone || rawCustomTone.isNotBlank() || rawVoice
                    val useLegacyFallback = !anyRawAudio && (blockSound || blockVoice)

                    alertEngine.triggerBlockAlertBlocking(
                        title = title,
                        isPreAlarm = isPreAlarm,
                        preAlarmMinutes = preMins,
                        chimeEnabled = if (useLegacyFallback) prefs.chimeEnabled else rawChime,
                        vibrate = blockVibrate,
                        notification = blockNotif,
                        voiceEnabled = if (useLegacyFallback) prefs.voiceAlertEnabled else rawVoice,
                        voiceLanguage = prefs.voiceLanguage,
                        alertTone = prefs.selectedTone,
                        preferredVoiceName = prefs.preferredVoiceName,
                        systemRingtoneEnabled = if (useLegacyFallback) prefs.systemRingtoneEnabled else rawSelectedTone,
                        systemRingtoneUri = prefs.systemRingtoneUri,
                        flashEnabled = prefs.flashAlertEnabled,
                        notificationId = notifId,
                        postNotif = false,
                        customToneUriOverride = if (useLegacyFallback) customToneUri else rawCustomTone
                    )
                }

                RoutineAlarmScheduler.rescheduleAll(appContext)
            } finally {
                if (!skippedBecauseMuted) {
                    alertEngine.postNotification(fgNotifTitle, fgNotifBody, notifId, isAlarm = true)
                    stopForeground(STOP_FOREGROUND_DETACH)
                } else {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                }
                releaseWakeLock()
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
