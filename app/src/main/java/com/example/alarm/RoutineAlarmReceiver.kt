package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.example.data.PreferencesRepository
import com.example.util.AlertEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RoutineAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cadence:alarm_wake")?.apply {
                acquire(15_000L)
            }
        } catch (_: Exception) {
            null
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    RoutineAlarmScheduler.ACTION_DAILY_ROLLOVER -> {
                        RoutineAlarmScheduler.rescheduleAll(appContext)
                    }

                    RoutineAlarmScheduler.ACTION_BLOCK_ALARM -> {
                        val dedupKey = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_DEDUP_KEY)
                            ?: "blk_${System.currentTimeMillis()}"
                        val alertEngine = AlertEngine.getInstance(appContext)
                        if (alertEngine.markAlertFiredIfNew(dedupKey)) {
                            val prefs = PreferencesRepository(appContext).getSnapshot()
                            val title = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_TITLE) ?: "Scheduled Block"
                            val isPreAlarm = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_IS_PRE_ALARM, false)
                            val preMins = intent.getIntExtra(RoutineAlarmScheduler.EXTRA_PRE_ALARM_MINUTES, 0)
                            val blockSound = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_SOUND, true)
                            val blockVibrate = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_VIBRATE, true)
                            val blockNotif = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_NOTIFICATION, true)
                            val blockVoice = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_VOICE, true)
                            val notifId = intent.getIntExtra(RoutineAlarmScheduler.EXTRA_NOTIF_ID, title.hashCode())

                            alertEngine.triggerBlockAlertBlocking(
                                title = title,
                                isPreAlarm = isPreAlarm,
                                preAlarmMinutes = preMins,
                                sound = blockSound && (prefs.chimeEnabled || prefs.systemRingtoneEnabled),
                                vibrate = blockVibrate,
                                notification = blockNotif,
                                voice = blockVoice && prefs.voiceAlertEnabled,
                                voiceLanguage = prefs.voiceLanguage,
                                alertTone = prefs.selectedTone,
                                preferredVoiceName = prefs.preferredVoiceName,
                                systemRingtoneEnabled = prefs.systemRingtoneEnabled,
                                systemRingtoneUri = prefs.systemRingtoneUri,
                                flashEnabled = prefs.flashAlertEnabled,
                                notificationId = notifId
                            )
                        }
                        RoutineAlarmScheduler.rescheduleAll(appContext)
                    }

                    RoutineAlarmScheduler.ACTION_LEDGER_REMINDER_ALARM -> {
                        val dedupKey = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_DEDUP_KEY)
                            ?: "lrem_${System.currentTimeMillis()}"
                        val alertEngine = AlertEngine.getInstance(appContext)
                        if (alertEngine.markAlertFiredIfNew(dedupKey)) {
                            val prefs = PreferencesRepository(appContext).getSnapshot()
                            val title = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_TITLE) ?: "Payment Reminder"
                            val remVoice = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_VOICE, true)
                            val body = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_BODY) ?: title
                            val spoken = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_SPOKEN) ?: body
                            val notifId = intent.getIntExtra(RoutineAlarmScheduler.EXTRA_NOTIF_ID, title.hashCode())

                            alertEngine.triggerBlockAlertBlocking(
                                title = title,
                                isPreAlarm = false,
                                preAlarmMinutes = 0,
                                sound = prefs.chimeEnabled || prefs.systemRingtoneEnabled,
                                vibrate = true,
                                notification = true,
                                voice = remVoice && prefs.voiceAlertEnabled,
                                voiceLanguage = prefs.voiceLanguage,
                                alertTone = prefs.selectedTone,
                                preferredVoiceName = prefs.preferredVoiceName,
                                systemRingtoneEnabled = prefs.systemRingtoneEnabled,
                                systemRingtoneUri = prefs.systemRingtoneUri,
                                flashEnabled = prefs.flashAlertEnabled,
                                customNotifTitle = "Payment Reminder",
                                customBody = body,
                                customSpoken = spoken,
                                notificationId = notifId
                            )
                        }
                        RoutineAlarmScheduler.rescheduleAll(appContext)
                    }
                }
            } finally {
                try {
                    if (wakeLock?.isHeld == true) {
                        wakeLock.release()
                    }
                } catch (_: Exception) {
                }
                pendingResult.finish()
            }
        }
    }
}
