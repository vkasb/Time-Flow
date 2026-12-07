package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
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
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cadence:alarm_receiver")?.apply {
                acquire(10_000L)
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
                        val fallbackKey = "blk_${System.currentTimeMillis()}"
                        val record = ActiveAlertStore.fromIntent(
                            intent = intent,
                            fallbackId = fallbackKey,
                            isLedgerReminder = false
                        )
                        val alertEngine = AlertEngine.getInstance(appContext)
                        if (!ActiveAlertStore.isAlertAcknowledged(appContext, record.alertId) &&
                            alertEngine.markAlertFiredIfNew(record.alertId)
                        ) {
                            ActiveAlertStore.triggerAndPersistAlert(appContext, record)
                        } else {
                            RoutineAlarmScheduler.rescheduleAll(appContext)
                        }
                    }

                    RoutineAlarmScheduler.ACTION_LEDGER_REMINDER_ALARM -> {
                        val fallbackKey = "lrem_${System.currentTimeMillis()}"
                        val record = ActiveAlertStore.fromIntent(
                            intent = intent,
                            fallbackId = fallbackKey,
                            isLedgerReminder = true
                        )
                        val alertEngine = AlertEngine.getInstance(appContext)
                        if (!ActiveAlertStore.isAlertAcknowledged(appContext, record.alertId) &&
                            alertEngine.markAlertFiredIfNew(record.alertId)
                        ) {
                            ActiveAlertStore.triggerAndPersistAlert(appContext, record)
                        } else {
                            RoutineAlarmScheduler.rescheduleAll(appContext)
                        }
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
