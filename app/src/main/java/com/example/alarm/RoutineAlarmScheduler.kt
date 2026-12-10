package com.example.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.CadenceDatabase
import com.example.data.CustomReminderEntity
import com.example.data.PreferencesRepository
import com.example.data.RepeatType
import com.example.data.TimeBlockEntity
import com.example.util.DateTimeUtils
import com.example.widget.CadenceWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import kotlin.math.abs

object RoutineAlarmScheduler {

    const val ACTION_BLOCK_ALARM = "com.example.alarm.ACTION_BLOCK_ALARM"
    const val ACTION_LEDGER_REMINDER_ALARM = "com.example.alarm.ACTION_LEDGER_REMINDER_ALARM"
    const val ACTION_DAILY_ROLLOVER = "com.example.alarm.ACTION_DAILY_ROLLOVER"

    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_IS_PRE_ALARM = "extra_is_pre_alarm"
    const val EXTRA_PRE_ALARM_MINUTES = "extra_pre_alarm_minutes"
    const val EXTRA_SOUND = "extra_sound"
    const val EXTRA_VIBRATE = "extra_vibrate"
    const val EXTRA_NOTIFICATION = "extra_notification"
    const val EXTRA_VOICE = "extra_voice"
    const val EXTRA_DEDUP_KEY = "extra_dedup_key"
    const val EXTRA_CUSTOM_BODY = "extra_custom_body"
    const val EXTRA_CUSTOM_SPOKEN = "extra_custom_spoken"
    const val EXTRA_NOTIF_ID = "extra_notif_id"
    const val EXTRA_CUSTOM_TONE_URI = "extra_custom_tone_uri"
    const val EXTRA_EMOJI = "extra_emoji"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_CUSTOM_VOICE_MESSAGE = "extra_custom_voice_message"
    const val EXTRA_BUILT_IN_TONE_ID = "extra_built_in_tone_id"

    private const val PREFS_NAME = "cadence_scheduled_alarms"
    private const val KEY_REQUEST_CODES = "request_codes"
    private const val DAILY_ROLLOVER_REQUEST_CODE = 900_000_001
    private const val MAX_SCHEDULED_ALARMS = 120
    private const val LOOKAHEAD_DAYS = 7

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private data class PendingAlarmEntry(
        val triggerAtMillis: Long,
        val requestCode: Int,
        val intent: Intent
    )

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return try {
            am.canScheduleExactAlarms()
        } catch (_: Exception) {
            false
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return true
        return try {
            nm.canUseFullScreenIntent()
        } catch (_: Exception) {
            true
        }
    }

    fun rescheduleAllAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            rescheduleAll(appContext)
        }
    }

    suspend fun rescheduleAll(context: Context) {
        val appContext = context.applicationContext
        mutex.withLock {
            try {
                val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val prefsStore = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

                // Cancel all previously scheduled alarms first
                val oldCodes = prefsStore.getStringSet(KEY_REQUEST_CODES, emptySet()).orEmpty()
                oldCodes.forEach { codeStr ->
                    val code = codeStr.toIntOrNull() ?: return@forEach
                    cancelPendingIntent(appContext, alarmManager, code, ACTION_BLOCK_ALARM)
                    cancelPendingIntent(appContext, alarmManager, code, ACTION_LEDGER_REMINDER_ALARM)
                }
                cancelPendingIntent(appContext, alarmManager, DAILY_ROLLOVER_REQUEST_CODE, ACTION_DAILY_ROLLOVER)

                val db = CadenceDatabase.getInstance(appContext)
                val blocks = db.cadenceDao().getAllBlocksSnapshot()
                val customReminders = db.cadenceDao().getCustomRemindersSnapshot()
                val userPrefs = PreferencesRepository(appContext).getSnapshot()

                val nowMillis = System.currentTimeMillis()
                val todayKey = DateTimeUtils.todayDateKey()
                val candidates = mutableListOf<PendingAlarmEntry>()

                // 1. Schedule TimeBlock alarms across the next 7 days (skipping any Holiday/muted date)
                for (dayOffset in 0 until LOOKAHEAD_DAYS) {
                    val dateKey = DateTimeUtils.addDays(todayKey, dayOffset)
                    if (userPrefs.isDateMuted(dateKey)) continue
                    blocks.forEach { block ->
                        if (!block.reminderEnabled) return@forEach
                        if (!occursOnDate(block, dateKey)) return@forEach

                        val effectivePreAlarm = if (!userPrefs.preAlarmEnabled) {
                            0
                        } else if (userPrefs.enforceGlobalPreAlarm && userPrefs.globalPreAlarmMinutes > 0) {
                            userPrefs.globalPreAlarmMinutes
                        } else {
                            block.preAlarmMinutes
                        }

                        // Pre-alarm
                        if (effectivePreAlarm > 0) {
                            val preCal = DateTimeUtils.dateKeyToCalendar(dateKey).apply {
                                set(Calendar.HOUR_OF_DAY, (block.startMinutes / 60).coerceIn(0, 23))
                                set(Calendar.MINUTE, (block.startMinutes % 60).coerceIn(0, 59))
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                                add(Calendar.MINUTE, -effectivePreAlarm)
                            }
                            val preTrigger = preCal.timeInMillis
                            if (preTrigger > nowMillis + 2_000L) {
                                val preDateKey = DateTimeUtils.calendarToDateKey(preCal)
                                val preMinOfDay = preCal.get(Calendar.HOUR_OF_DAY) * 60 + preCal.get(Calendar.MINUTE)
                                val dedupKey = "pre_${block.id}_${preDateKey}_$preMinOfDay"
                                val reqCode = stableRequestCode("pre_${block.id}_$dateKey")
                                val intent = Intent(appContext, RoutineAlarmReceiver::class.java).apply {
                                    action = ACTION_BLOCK_ALARM
                                    putExtra(EXTRA_TITLE, block.title)
                                    putExtra(EXTRA_IS_PRE_ALARM, true)
                                    putExtra(EXTRA_PRE_ALARM_MINUTES, effectivePreAlarm)
                                    putExtra(EXTRA_SOUND, block.alertSound)
                                    putExtra(EXTRA_VIBRATE, block.alertVibrate)
                                    putExtra(EXTRA_NOTIFICATION, block.alertNotification)
                                    putExtra(EXTRA_VOICE, block.alertVoice)
                                    putExtra(EXTRA_DEDUP_KEY, dedupKey)
                                    putExtra(EXTRA_NOTIF_ID, reqCode)
                                    putExtra(EXTRA_CUSTOM_TONE_URI, block.customToneUri)
                                    putExtra(EXTRA_EMOJI, block.emoji)
                                    putExtra(EXTRA_CUSTOM_VOICE_MESSAGE, block.customVoiceMessage)
                                }
                                candidates.add(PendingAlarmEntry(preTrigger, reqCode, intent))
                            }
                        }

                        // Start alarm
                        val startCal = DateTimeUtils.dateKeyToCalendar(dateKey).apply {
                            set(Calendar.HOUR_OF_DAY, (block.startMinutes / 60).coerceIn(0, 23))
                            set(Calendar.MINUTE, (block.startMinutes % 60).coerceIn(0, 59))
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        val startTrigger = startCal.timeInMillis
                        if (startTrigger > nowMillis + 2_000L) {
                            val dedupKey = "start_${block.id}_${dateKey}_${block.startMinutes}"
                            val reqCode = stableRequestCode("start_${block.id}_$dateKey")
                            val intent = Intent(appContext, RoutineAlarmReceiver::class.java).apply {
                                action = ACTION_BLOCK_ALARM
                                putExtra(EXTRA_TITLE, block.title)
                                putExtra(EXTRA_IS_PRE_ALARM, false)
                                putExtra(EXTRA_PRE_ALARM_MINUTES, 0)
                                putExtra(EXTRA_SOUND, block.alertSound)
                                putExtra(EXTRA_VIBRATE, block.alertVibrate)
                                putExtra(EXTRA_NOTIFICATION, block.alertNotification)
                                putExtra(EXTRA_VOICE, block.alertVoice)
                                putExtra(EXTRA_DEDUP_KEY, dedupKey)
                                putExtra(EXTRA_NOTIF_ID, reqCode)
                                putExtra(EXTRA_CUSTOM_TONE_URI, block.customToneUri)
                                putExtra(EXTRA_EMOJI, block.emoji)
                                putExtra(EXTRA_CUSTOM_VOICE_MESSAGE, block.customVoiceMessage)
                            }
                            candidates.add(PendingAlarmEntry(startTrigger, reqCode, intent))
                        }
                    }
                }

                // 2. Schedule Custom Reminders across the next 7 days
                for (dayOffset in 0 until LOOKAHEAD_DAYS) {
                    val dateKey = DateTimeUtils.addDays(todayKey, dayOffset)
                    if (userPrefs.isDateMuted(dateKey)) continue
                    customReminders.forEach { reminder ->
                        if (reminder.isCompleted || !reminder.reminderEnabled) return@forEach
                        if (!occursOnReminderDate(reminder, dateKey)) return@forEach

                        val effectivePreAlarm = reminder.preAlarmMinutes.coerceAtLeast(0)
                        if (effectivePreAlarm > 0) {
                            val preCal = DateTimeUtils.dateKeyToCalendar(dateKey).apply {
                                set(Calendar.HOUR_OF_DAY, (reminder.timeMinutes / 60).coerceIn(0, 23))
                                set(Calendar.MINUTE, (reminder.timeMinutes % 60).coerceIn(0, 59))
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                                add(Calendar.MINUTE, -effectivePreAlarm)
                            }
                            val preTrigger = preCal.timeInMillis
                            if (preTrigger > nowMillis + 2_000L) {
                                val preDateKey = DateTimeUtils.calendarToDateKey(preCal)
                                val preMinOfDay = preCal.get(Calendar.HOUR_OF_DAY) * 60 + preCal.get(Calendar.MINUTE)
                                val dedupKey = "crem_pre_${reminder.id}_${preDateKey}_$preMinOfDay"
                                val reqCode = stableRequestCode("crem_pre_${reminder.id}_$dateKey")
                                val intent = Intent(appContext, RoutineAlarmReceiver::class.java).apply {
                                    action = ACTION_BLOCK_ALARM
                                    putExtra(EXTRA_TITLE, reminder.title)
                                    putExtra(EXTRA_IS_PRE_ALARM, true)
                                    putExtra(EXTRA_PRE_ALARM_MINUTES, effectivePreAlarm)
                                    putExtra(EXTRA_SOUND, reminder.alertSound)
                                    putExtra(EXTRA_VIBRATE, reminder.alertVibrate)
                                    putExtra(EXTRA_NOTIFICATION, reminder.alertNotification)
                                    putExtra(EXTRA_VOICE, reminder.alertVoice)
                                    putExtra(EXTRA_DEDUP_KEY, dedupKey)
                                    putExtra(EXTRA_NOTIF_ID, reqCode)
                                    putExtra(EXTRA_CUSTOM_BODY, reminder.notes.ifBlank { reminder.title })
                                    putExtra(EXTRA_CUSTOM_TONE_URI, reminder.customToneUri)
                                    putExtra(EXTRA_BUILT_IN_TONE_ID, reminder.builtInToneId)
                                    putExtra(EXTRA_EMOJI, reminder.emoji)
                                    putExtra(EXTRA_CUSTOM_VOICE_MESSAGE, reminder.customVoiceMessage)
                                }
                                candidates.add(PendingAlarmEntry(preTrigger, reqCode, intent))
                            }
                        }

                        val startCal = DateTimeUtils.dateKeyToCalendar(dateKey).apply {
                            set(Calendar.HOUR_OF_DAY, (reminder.timeMinutes / 60).coerceIn(0, 23))
                            set(Calendar.MINUTE, (reminder.timeMinutes % 60).coerceIn(0, 59))
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        val trigger = startCal.timeInMillis
                        if (trigger > nowMillis + 2_000L) {
                            val dedupKey = "crem_${reminder.id}_${dateKey}_${reminder.timeMinutes}"
                            val reqCode = stableRequestCode("crem_${reminder.id}_$dateKey")
                            val intent = Intent(appContext, RoutineAlarmReceiver::class.java).apply {
                                action = ACTION_BLOCK_ALARM
                                putExtra(EXTRA_TITLE, reminder.title)
                                putExtra(EXTRA_IS_PRE_ALARM, false)
                                putExtra(EXTRA_PRE_ALARM_MINUTES, 0)
                                putExtra(EXTRA_SOUND, reminder.alertSound)
                                putExtra(EXTRA_VIBRATE, reminder.alertVibrate)
                                putExtra(EXTRA_NOTIFICATION, reminder.alertNotification)
                                putExtra(EXTRA_VOICE, reminder.alertVoice)
                                putExtra(EXTRA_DEDUP_KEY, dedupKey)
                                putExtra(EXTRA_NOTIF_ID, reqCode)
                                putExtra(EXTRA_CUSTOM_BODY, reminder.notes.ifBlank { reminder.title })
                                putExtra(EXTRA_CUSTOM_TONE_URI, reminder.customToneUri)
                                putExtra(EXTRA_BUILT_IN_TONE_ID, reminder.builtInToneId)
                                putExtra(EXTRA_EMOJI, reminder.emoji)
                                putExtra(EXTRA_CUSTOM_VOICE_MESSAGE, reminder.customVoiceMessage)
                            }
                            candidates.add(PendingAlarmEntry(trigger, reqCode, intent))
                        }
                    }
                }

                // Schedule top upcoming alarms within Android's safe limit
                val scheduledCodes = mutableSetOf<String>()
                candidates
                    .sortedBy { it.triggerAtMillis }
                    .take(MAX_SCHEDULED_ALARMS)
                    .forEach { entry ->
                        val pending = PendingIntent.getBroadcast(
                            appContext,
                            entry.requestCode,
                            entry.intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        scheduleSingle(appContext, alarmManager, entry.triggerAtMillis, pending)
                        scheduledCodes.add(entry.requestCode.toString())
                    }

                // 3. Schedule daily midnight rollover alarm at 00:05 AM tomorrow so recurring blocks never stop
                val tomorrowRollover = DateTimeUtils.dateKeyToCalendar(DateTimeUtils.addDays(todayKey, 1)).apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 5)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val rolloverIntent = Intent(appContext, RoutineAlarmReceiver::class.java).apply {
                    action = ACTION_DAILY_ROLLOVER
                }
                val rolloverPending = PendingIntent.getBroadcast(
                    appContext,
                    DAILY_ROLLOVER_REQUEST_CODE,
                    rolloverIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                scheduleSingle(appContext, alarmManager, tomorrowRollover.timeInMillis, rolloverPending)

                prefsStore.edit().putStringSet(KEY_REQUEST_CODES, scheduledCodes).apply()
                CadenceWidgetProvider.requestUpdate(appContext)
            } catch (_: Exception) {
                // Safe guard for unit test environments or restricted OEM policies
            }
        }
    }

    fun scheduleSnooze(
        context: Context,
        title: String,
        emoji: String,
        customToneUri: String,
        isLedgerReminder: Boolean,
        customBody: String? = null,
        minutes: Int = 5
    ) {
        try {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val triggerAt = System.currentTimeMillis() + (minutes.coerceAtLeast(1) * 60_000L)
            val reqCode = stableRequestCode("snooze_${title}_$triggerAt")
            val intent = Intent(appContext, RoutineAlarmReceiver::class.java).apply {
                action = if (isLedgerReminder) ACTION_LEDGER_REMINDER_ALARM else ACTION_BLOCK_ALARM
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_IS_PRE_ALARM, false)
                putExtra(EXTRA_PRE_ALARM_MINUTES, 0)
                putExtra(EXTRA_SOUND, true)
                putExtra(EXTRA_VIBRATE, true)
                putExtra(EXTRA_NOTIFICATION, true)
                putExtra(EXTRA_VOICE, true)
                putExtra(EXTRA_DEDUP_KEY, "snooze_${reqCode}_$triggerAt")
                putExtra(EXTRA_NOTIF_ID, reqCode)
                putExtra(EXTRA_CUSTOM_TONE_URI, customToneUri)
                putExtra(EXTRA_EMOJI, emoji)
                putExtra(EXTRA_IS_SNOOZE, true)
                if (!customBody.isNullOrBlank()) {
                    putExtra(EXTRA_CUSTOM_BODY, customBody)
                    putExtra(EXTRA_CUSTOM_SPOKEN, customBody)
                }
            }
            val pending = PendingIntent.getBroadcast(
                appContext,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            scheduleSingle(appContext, alarmManager, triggerAt, pending)
        } catch (_: Exception) {
            // Safe guard
        }
    }

    private fun scheduleSingle(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        if (canScheduleExactAlarms(context)) {
            val showIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun cancelPendingIntent(
        context: Context,
        alarmManager: AlarmManager,
        requestCode: Int,
        action: String
    ) {
        val intent = Intent(context, RoutineAlarmReceiver::class.java).apply {
            this.action = action
        }
        val existing = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun stableRequestCode(key: String): Int {
        val h = abs(key.hashCode())
        return (h % 800_000_000) + 10_000
    }

    private fun occursOnDate(block: TimeBlockEntity, targetDateKey: String): Boolean {
        return when (block.parsedRepeatType()) {
            RepeatType.ONE_TIME -> block.dateKey == targetDateKey
            RepeatType.DAILY -> DateTimeUtils.daysBetween(block.dateKey, targetDateKey) >= 0
            RepeatType.WEEKLY -> {
                val daysDiff = DateTimeUtils.daysBetween(block.dateKey, targetDateKey)
                val dow = DateTimeUtils.dayOfWeekIso(targetDateKey)
                daysDiff >= 0 && block.parsedWeeklyDays().contains(dow)
            }
            RepeatType.CUSTOM_INTERVAL -> {
                val daysDiff = DateTimeUtils.daysBetween(block.dateKey, targetDateKey)
                val interval = block.intervalDays.coerceAtLeast(1)
                daysDiff >= 0 && (daysDiff % interval == 0)
            }
        }
    }

    private fun occursOnReminderDate(reminder: CustomReminderEntity, targetDateKey: String): Boolean {
        return when (reminder.parsedRepeatType()) {
            RepeatType.ONE_TIME -> reminder.dateKey == targetDateKey
            RepeatType.DAILY -> DateTimeUtils.daysBetween(reminder.dateKey, targetDateKey) >= 0
            RepeatType.WEEKLY -> {
                val daysDiff = DateTimeUtils.daysBetween(reminder.dateKey, targetDateKey)
                val dow = DateTimeUtils.dayOfWeekIso(targetDateKey)
                daysDiff >= 0 && reminder.parsedWeeklyDays().contains(dow)
            }
            RepeatType.CUSTOM_INTERVAL -> {
                val daysDiff = DateTimeUtils.daysBetween(reminder.dateKey, targetDateKey)
                val interval = reminder.intervalDays.coerceAtLeast(1)
                daysDiff >= 0 && (daysDiff % interval == 0)
            }
        }
    }
}
