package com.example.alarm

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveAlertRecord(
    val alertId: String,
    val notifId: Int,
    val title: String,
    val subtitle: String,
    val body: String,
    val emoji: String,
    val customToneUri: String,
    val isLedgerReminder: Boolean,
    val isPreAlarm: Boolean,
    val preAlarmMinutes: Int,
    val soundEnabled: Boolean,
    val vibrateEnabled: Boolean,
    val notificationEnabled: Boolean,
    val voiceEnabled: Boolean,
    val customSpoken: String,
    val isSnooze: Boolean,
    val triggeredAtMillis: Long,
    val acknowledged: Boolean,
    val customVoiceMessage: String = "",
    val builtInToneId: String = ""
)

/**
 * Synchronous, crash-safe persistence store for active unacknowledged alerts.
 * Ensures that if the OS kills the app/service or restarts the phone before the user
 * clicks "Read & Stop Alarm", the app immediately detects the unacknowledged alert
 * on restart and resumes the Foreground Service + AlarmActivity.
 */
object ActiveAlertStore {

    private const val PREFS_NAME = "cadence_active_alert_store"
    private const val KEY_ALERT_ID = "active_alert_id"
    private const val KEY_NOTIF_ID = "active_notif_id"
    private const val KEY_TITLE = "active_title"
    private const val KEY_SUBTITLE = "active_subtitle"
    private const val KEY_BODY = "active_body"
    private const val KEY_EMOJI = "active_emoji"
    private const val KEY_CUSTOM_TONE_URI = "active_custom_tone_uri"
    private const val KEY_IS_LEDGER = "active_is_ledger"
    private const val KEY_IS_PRE_ALARM = "active_is_pre_alarm"
    private const val KEY_PRE_MINUTES = "active_pre_minutes"
    private const val KEY_SOUND = "active_sound"
    private const val KEY_VIBRATE = "active_vibrate"
    private const val KEY_NOTIFICATION = "active_notification"
    private const val KEY_VOICE = "active_voice"
    private const val KEY_CUSTOM_SPOKEN = "active_custom_spoken"
    private const val KEY_IS_SNOOZE = "active_is_snooze"
    private const val KEY_TRIGGERED_AT = "active_triggered_at"
    private const val KEY_ACKNOWLEDGED = "active_acknowledged"
    private const val KEY_CUSTOM_VOICE_MSG = "active_custom_voice_message"
    private const val KEY_BUILT_IN_TONE_ID = "active_built_in_tone_id"
    private const val KEY_ACK_IDS = "acknowledged_alert_ids"

    private const val MAX_ACK_HISTORY = 60

    private val lock = Any()
    private val _activeAlertFlow = MutableStateFlow<ActiveAlertRecord?>(null)
    val activeAlertFlow: StateFlow<ActiveAlertRecord?> = _activeAlertFlow.asStateFlow()

    fun saveActiveAlert(context: Context, record: ActiveAlertRecord) {
        val appContext = context.applicationContext
        val unackRecord = record.copy(acknowledged = false)
        synchronized(lock) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ALERT_ID, unackRecord.alertId)
                .putInt(KEY_NOTIF_ID, unackRecord.notifId)
                .putString(KEY_TITLE, unackRecord.title)
                .putString(KEY_SUBTITLE, unackRecord.subtitle)
                .putString(KEY_BODY, unackRecord.body)
                .putString(KEY_EMOJI, unackRecord.emoji)
                .putString(KEY_CUSTOM_TONE_URI, unackRecord.customToneUri)
                .putBoolean(KEY_IS_LEDGER, unackRecord.isLedgerReminder)
                .putBoolean(KEY_IS_PRE_ALARM, unackRecord.isPreAlarm)
                .putInt(KEY_PRE_MINUTES, unackRecord.preAlarmMinutes)
                .putBoolean(KEY_SOUND, unackRecord.soundEnabled)
                .putBoolean(KEY_VIBRATE, unackRecord.vibrateEnabled)
                .putBoolean(KEY_NOTIFICATION, unackRecord.notificationEnabled)
                .putBoolean(KEY_VOICE, unackRecord.voiceEnabled)
                .putString(KEY_CUSTOM_SPOKEN, unackRecord.customSpoken)
                .putBoolean(KEY_IS_SNOOZE, unackRecord.isSnooze)
                .putLong(KEY_TRIGGERED_AT, unackRecord.triggeredAtMillis)
                .putBoolean(KEY_ACKNOWLEDGED, false)
                .putString(KEY_CUSTOM_VOICE_MSG, unackRecord.customVoiceMessage)
                .putString(KEY_BUILT_IN_TONE_ID, unackRecord.builtInToneId)
                .commit()
            _activeAlertFlow.value = unackRecord
        }
    }

    fun getActiveUnacknowledgedAlert(context: Context): ActiveAlertRecord? {
        val appContext = context.applicationContext
        synchronized(lock) {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val alertId = prefs.getString(KEY_ALERT_ID, "").orEmpty()
            val acknowledged = prefs.getBoolean(KEY_ACKNOWLEDGED, true)
            if (alertId.isBlank() || acknowledged) {
                if (_activeAlertFlow.value != null) _activeAlertFlow.value = null
                return null
            }
            val ackSet = prefs.getStringSet(KEY_ACK_IDS, emptySet()).orEmpty()
            if (ackSet.contains(alertId)) {
                prefs.edit().putBoolean(KEY_ACKNOWLEDGED, true).commit()
                _activeAlertFlow.value = null
                return null
            }
            val record = ActiveAlertRecord(
                alertId = alertId,
                notifId = prefs.getInt(KEY_NOTIF_ID, 4401),
                title = prefs.getString(KEY_TITLE, "Scheduled Block").orEmpty().ifBlank { "Scheduled Block" },
                subtitle = prefs.getString(KEY_SUBTITLE, "Time to Start").orEmpty().ifBlank { "Time to Start" },
                body = prefs.getString(KEY_BODY, "").orEmpty(),
                emoji = prefs.getString(KEY_EMOJI, "⏰").orEmpty().ifBlank { "⏰" },
                customToneUri = prefs.getString(KEY_CUSTOM_TONE_URI, "").orEmpty(),
                isLedgerReminder = prefs.getBoolean(KEY_IS_LEDGER, false),
                isPreAlarm = prefs.getBoolean(KEY_IS_PRE_ALARM, false),
                preAlarmMinutes = prefs.getInt(KEY_PRE_MINUTES, 0),
                soundEnabled = prefs.getBoolean(KEY_SOUND, true),
                vibrateEnabled = prefs.getBoolean(KEY_VIBRATE, true),
                notificationEnabled = prefs.getBoolean(KEY_NOTIFICATION, true),
                voiceEnabled = prefs.getBoolean(KEY_VOICE, true),
                customSpoken = prefs.getString(KEY_CUSTOM_SPOKEN, "").orEmpty(),
                isSnooze = prefs.getBoolean(KEY_IS_SNOOZE, false),
                triggeredAtMillis = prefs.getLong(KEY_TRIGGERED_AT, System.currentTimeMillis()),
                acknowledged = false,
                customVoiceMessage = prefs.getString(KEY_CUSTOM_VOICE_MSG, "").orEmpty(),
                builtInToneId = prefs.getString(KEY_BUILT_IN_TONE_ID, "").orEmpty()
            )
            _activeAlertFlow.value = record
            return record
        }
    }

    fun isAlertAcknowledged(context: Context, alertId: String): Boolean {
        if (alertId.isBlank()) return false
        val appContext = context.applicationContext
        synchronized(lock) {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val currentId = prefs.getString(KEY_ALERT_ID, "").orEmpty()
            if (currentId == alertId && prefs.getBoolean(KEY_ACKNOWLEDGED, false)) {
                return true
            }
            val ackSet = prefs.getStringSet(KEY_ACK_IDS, emptySet()).orEmpty()
            return ackSet.contains(alertId)
        }
    }

    fun acknowledgeAlert(context: Context, alertId: String? = null) {
        val appContext = context.applicationContext
        synchronized(lock) {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val currentId = prefs.getString(KEY_ALERT_ID, "").orEmpty()
            val targetId = alertId?.takeIf { it.isNotBlank() } ?: currentId
            val existingAck = prefs.getStringSet(KEY_ACK_IDS, emptySet()).orEmpty().toMutableList()
            if (targetId.isNotBlank() && !existingAck.contains(targetId)) {
                existingAck.add(targetId)
            }
            while (existingAck.size > MAX_ACK_HISTORY) {
                existingAck.removeAt(0)
            }
            prefs.edit()
                .putBoolean(KEY_ACKNOWLEDGED, true)
                .putStringSet(KEY_ACK_IDS, existingAck.toSet())
                .commit()
            _activeAlertFlow.value = null
        }
    }

    fun fromIntent(intent: Intent, fallbackId: String, isLedgerReminder: Boolean): ActiveAlertRecord {
        val alertId = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_DEDUP_KEY)
            ?.takeIf { it.isNotBlank() }
            ?: fallbackId
        val notifId = intent.getIntExtra(RoutineAlarmScheduler.EXTRA_NOTIF_ID, 4401)
        val title = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Scheduled Block"
        val isSnooze = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_IS_SNOOZE, false)
        val isPreAlarm = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_IS_PRE_ALARM, false)
        val preMins = intent.getIntExtra(RoutineAlarmScheduler.EXTRA_PRE_ALARM_MINUTES, 0)
        val subtitle = when {
            isLedgerReminder -> "Payment Reminder"
            isSnooze -> "Snoozed Alarm"
            isPreAlarm -> "Upcoming in ${preMins}m"
            else -> "Time to Start"
        }
        val body = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_BODY)
            ?.takeIf { it.isNotBlank() }
            ?: title
        val emoji = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_EMOJI)
            ?.takeIf { it.isNotBlank() }
            ?: if (isLedgerReminder) "💰" else "⏰"
        val customToneUri = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_TONE_URI).orEmpty()
        val soundEnabled = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_SOUND, true)
        val vibrateEnabled = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_VIBRATE, true)
        val notificationEnabled = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_NOTIFICATION, true)
        val voiceEnabled = intent.getBooleanExtra(RoutineAlarmScheduler.EXTRA_VOICE, true)
        val customSpoken = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_SPOKEN).orEmpty()
        val customVoiceMessage = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_VOICE_MESSAGE).orEmpty()
        val builtInToneId = intent.getStringExtra(RoutineAlarmScheduler.EXTRA_BUILT_IN_TONE_ID).orEmpty()

        return ActiveAlertRecord(
            alertId = alertId,
            notifId = notifId,
            title = title,
            subtitle = subtitle,
            body = body,
            emoji = emoji,
            customToneUri = customToneUri,
            isLedgerReminder = isLedgerReminder,
            isPreAlarm = isPreAlarm,
            preAlarmMinutes = preMins,
            soundEnabled = soundEnabled,
            vibrateEnabled = vibrateEnabled,
            notificationEnabled = notificationEnabled,
            voiceEnabled = voiceEnabled,
            customSpoken = customSpoken,
            isSnooze = isSnooze,
            triggeredAtMillis = System.currentTimeMillis(),
            acknowledged = false,
            customVoiceMessage = customVoiceMessage,
            builtInToneId = builtInToneId
        )
    }

    fun toServiceIntent(context: Context, record: ActiveAlertRecord): Intent {
        return Intent(context.applicationContext, AlarmAudioService::class.java).apply {
            action = if (record.isLedgerReminder) {
                AlarmAudioService.ACTION_PLAY_LEDGER_REMINDER
            } else {
                AlarmAudioService.ACTION_PLAY_BLOCK
            }
            putExtra(RoutineAlarmScheduler.EXTRA_DEDUP_KEY, record.alertId)
            putExtra(RoutineAlarmScheduler.EXTRA_NOTIF_ID, record.notifId)
            putExtra(RoutineAlarmScheduler.EXTRA_TITLE, record.title)
            putExtra(RoutineAlarmScheduler.EXTRA_EMOJI, record.emoji)
            putExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_TONE_URI, record.customToneUri)
            putExtra(RoutineAlarmScheduler.EXTRA_IS_SNOOZE, record.isSnooze)
            putExtra(RoutineAlarmScheduler.EXTRA_IS_PRE_ALARM, record.isPreAlarm)
            putExtra(RoutineAlarmScheduler.EXTRA_PRE_ALARM_MINUTES, record.preAlarmMinutes)
            putExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_BODY, record.body)
            putExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_SPOKEN, record.customSpoken)
            putExtra(RoutineAlarmScheduler.EXTRA_CUSTOM_VOICE_MESSAGE, record.customVoiceMessage)
            putExtra(RoutineAlarmScheduler.EXTRA_BUILT_IN_TONE_ID, record.builtInToneId)
            putExtra(RoutineAlarmScheduler.EXTRA_SOUND, record.soundEnabled)
            putExtra(RoutineAlarmScheduler.EXTRA_VIBRATE, record.vibrateEnabled)
            putExtra(RoutineAlarmScheduler.EXTRA_NOTIFICATION, record.notificationEnabled)
            putExtra(RoutineAlarmScheduler.EXTRA_VOICE, record.voiceEnabled)
        }
    }

    fun triggerAndPersistAlert(context: Context, record: ActiveAlertRecord) {
        val appContext = context.applicationContext
        if (isAlertAcknowledged(appContext, record.alertId)) return
        saveActiveAlert(appContext, record)
        try {
            ContextCompat.startForegroundService(appContext, toServiceIntent(appContext, record))
        } catch (_: Exception) {
            // Fallback: still attempt to surface AlarmActivity if FGS start is restricted
            try {
                appContext.startActivity(
                    AlarmActivity.createIntent(
                        context = appContext,
                        alertId = record.alertId,
                        title = record.title,
                        subtitle = record.subtitle,
                        body = record.body,
                        emoji = record.emoji,
                        customToneUri = record.customToneUri,
                        isLedgerReminder = record.isLedgerReminder
                    )
                )
            } catch (_: Exception) {
            }
        }
    }

    fun restoreActiveAlertIfNeeded(context: Context, launchScreen: Boolean = true) {
        val appContext = context.applicationContext
        val record = getActiveUnacknowledgedAlert(appContext) ?: return
        if (!AlarmAudioService.isActivelyRinging(record.alertId)) {
            try {
                ContextCompat.startForegroundService(appContext, toServiceIntent(appContext, record))
            } catch (_: Exception) {
            }
        }
        if (launchScreen) {
            try {
                appContext.startActivity(
                    AlarmActivity.createIntent(
                        context = appContext,
                        alertId = record.alertId,
                        title = record.title,
                        subtitle = record.subtitle,
                        body = record.body,
                        emoji = record.emoji,
                        customToneUri = record.customToneUri,
                        isLedgerReminder = record.isLedgerReminder
                    )
                )
            } catch (_: Exception) {
            }
        }
    }
}
