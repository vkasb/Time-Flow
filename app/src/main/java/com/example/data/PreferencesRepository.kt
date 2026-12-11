package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import com.example.util.AlertTone
import com.example.util.VoiceLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.cadenceDataStore: DataStore<Preferences> by preferencesDataStore(name = "cadence_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.EN_US,
    val selectedTone: AlertTone = AlertTone.MARIMBA_CHIME,
    val globalPreAlarmMinutes: Int = 5,
    val enforceGlobalPreAlarm: Boolean = true,
    val preAlarmEnabled: Boolean = true,
    val chimeEnabled: Boolean = true,
    val voiceAlertEnabled: Boolean = true,
    val systemRingtoneEnabled: Boolean = false,
    val systemRingtoneUri: String = "",
    val systemRingtoneTitle: String = "Default System Ringtone",
    val flashAlertEnabled: Boolean = false,
    val preferredVoiceName: String = "",
    val use24HourFormat: Boolean = false,
    val hasSeededDefaults: Boolean = false,
    val mutedDateKey: String = "",
    val ledgerLockEnabled: Boolean = false,
    val ledgerPinHash: String = "",
    val speakTimeAfterAlert: Boolean = false,
    val defaultVoiceMessage: String = "",
    val defaultBlockDurationMinutes: Int = 60
) {
    fun isDateMuted(dateKey: String): Boolean = mutedDateKey.isNotBlank() && mutedDateKey == dateKey
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val ALERT_TONE = stringPreferencesKey("alert_tone")
        val GLOBAL_PRE_ALARM_MINUTES = intPreferencesKey("global_pre_alarm_minutes")
        val ENFORCE_GLOBAL_PRE_ALARM = booleanPreferencesKey("enforce_global_pre_alarm")
        val PRE_ALARM_ENABLED = booleanPreferencesKey("pre_alarm_enabled")
        val CHIME_ENABLED = booleanPreferencesKey("chime_enabled")
        val VOICE_ALERT_ENABLED = booleanPreferencesKey("voice_alert_enabled")
        val SYSTEM_RINGTONE_ENABLED = booleanPreferencesKey("system_ringtone_enabled")
        val SYSTEM_RINGTONE_URI = stringPreferencesKey("system_ringtone_uri")
        val SYSTEM_RINGTONE_TITLE = stringPreferencesKey("system_ringtone_title")
        val FLASH_ALERT_ENABLED = booleanPreferencesKey("flash_alert_enabled")
        val PREFERRED_VOICE_NAME = stringPreferencesKey("preferred_voice_name")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val HAS_SEEDED_DEFAULTS = booleanPreferencesKey("has_seeded_defaults")
        val MUTED_DATE_KEY = stringPreferencesKey("muted_date_key")
        val LEDGER_LOCK_ENABLED = booleanPreferencesKey("ledger_lock_enabled")
        val LEDGER_PIN_HASH = stringPreferencesKey("ledger_pin_hash")
        val SPEAK_TIME_AFTER_ALERT = booleanPreferencesKey("speak_time_after_alert")
        val DEFAULT_VOICE_MESSAGE = stringPreferencesKey("default_voice_message")
        val DEFAULT_BLOCK_DURATION_MINUTES = intPreferencesKey("default_block_duration_minutes")
    }

    val preferencesFlow: Flow<UserPreferences> = context.cadenceDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = ThemeMode.entries.firstOrNull { it.name == themeStr } ?: ThemeMode.SYSTEM
        val voiceLang = VoiceLanguage.fromCode(prefs[Keys.VOICE_LANGUAGE])
        val tone = AlertTone.fromId(prefs[Keys.ALERT_TONE])
        val globalPreAlarm = prefs[Keys.GLOBAL_PRE_ALARM_MINUTES] ?: 5
        val enforceGlobal = prefs[Keys.ENFORCE_GLOBAL_PRE_ALARM] ?: true
        val preAlarmEnabled = prefs[Keys.PRE_ALARM_ENABLED] ?: true
        val systemRingtoneEnabled = prefs[Keys.SYSTEM_RINGTONE_ENABLED] ?: false
        val systemRingtoneUri = prefs[Keys.SYSTEM_RINGTONE_URI] ?: ""
        val systemRingtoneTitle = prefs[Keys.SYSTEM_RINGTONE_TITLE] ?: "Default System Ringtone"
        val voiceAlertEnabled = prefs[Keys.VOICE_ALERT_ENABLED] ?: true
        val chimeEnabled = prefs[Keys.CHIME_ENABLED] ?: true

        val flashAlertEnabled = prefs[Keys.FLASH_ALERT_ENABLED] ?: false
        val voiceName = prefs[Keys.PREFERRED_VOICE_NAME] ?: ""
        val use24h = prefs[Keys.USE_24_HOUR] ?: false
        val seeded = prefs[Keys.HAS_SEEDED_DEFAULTS] ?: false
        val mutedDateKey = prefs[Keys.MUTED_DATE_KEY] ?: ""
        val ledgerLockEnabled = prefs[Keys.LEDGER_LOCK_ENABLED] ?: false
        val ledgerPinHash = prefs[Keys.LEDGER_PIN_HASH] ?: ""
        val speakTimeAfterAlert = prefs[Keys.SPEAK_TIME_AFTER_ALERT] ?: false
        val defaultVoiceMessage = prefs[Keys.DEFAULT_VOICE_MESSAGE] ?: ""
        val defaultBlockDuration = (prefs[Keys.DEFAULT_BLOCK_DURATION_MINUTES] ?: 60).coerceIn(1, 720)
        UserPreferences(
            themeMode = themeMode,
            voiceLanguage = voiceLang,
            selectedTone = tone,
            globalPreAlarmMinutes = globalPreAlarm,
            enforceGlobalPreAlarm = enforceGlobal,
            preAlarmEnabled = preAlarmEnabled,
            chimeEnabled = chimeEnabled,
            voiceAlertEnabled = voiceAlertEnabled,
            systemRingtoneEnabled = systemRingtoneEnabled,
            systemRingtoneUri = systemRingtoneUri,
            systemRingtoneTitle = systemRingtoneTitle,
            flashAlertEnabled = flashAlertEnabled,
            preferredVoiceName = voiceName,
            use24HourFormat = use24h,
            hasSeededDefaults = seeded,
            mutedDateKey = mutedDateKey,
            ledgerLockEnabled = ledgerLockEnabled && ledgerPinHash.isNotBlank(),
            ledgerPinHash = ledgerPinHash,
            speakTimeAfterAlert = speakTimeAfterAlert,
            defaultVoiceMessage = defaultVoiceMessage,
            defaultBlockDurationMinutes = defaultBlockDuration
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.cadenceDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setVoiceLanguage(language: VoiceLanguage) {
        context.cadenceDataStore.edit {
            it[Keys.VOICE_LANGUAGE] = language.code
            it[Keys.PREFERRED_VOICE_NAME] = ""
        }
    }

    suspend fun setAlertTone(tone: AlertTone) {
        context.cadenceDataStore.edit {
            it[Keys.ALERT_TONE] = tone.id
            it[Keys.CHIME_ENABLED] = true
        }
    }

    suspend fun setGlobalPreAlarmMinutes(minutes: Int) {
        context.cadenceDataStore.edit { it[Keys.GLOBAL_PRE_ALARM_MINUTES] = minutes.coerceIn(0, 60) }
    }

    suspend fun setEnforceGlobalPreAlarm(enforce: Boolean) {
        context.cadenceDataStore.edit { it[Keys.ENFORCE_GLOBAL_PRE_ALARM] = enforce }
    }

    suspend fun setPreAlarmEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit { it[Keys.PRE_ALARM_ENABLED] = enabled }
    }

    suspend fun setChimeEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit {
            it[Keys.CHIME_ENABLED] = enabled
        }
    }

    suspend fun setVoiceAlertEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit {
            it[Keys.VOICE_ALERT_ENABLED] = enabled
        }
    }

    suspend fun setSystemRingtoneEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit {
            it[Keys.SYSTEM_RINGTONE_ENABLED] = enabled
        }
    }

    suspend fun setSystemRingtone(uriString: String, title: String) {
        context.cadenceDataStore.edit {
            it[Keys.SYSTEM_RINGTONE_URI] = uriString
            it[Keys.SYSTEM_RINGTONE_TITLE] = title.ifBlank { "Selected Audio Tone" }
            it[Keys.SYSTEM_RINGTONE_ENABLED] = true
        }
    }

    suspend fun setFlashAlertEnabled(enabled: Boolean) {
        context.cadenceDataStore.edit { it[Keys.FLASH_ALERT_ENABLED] = enabled }
    }

    suspend fun setPreferredVoiceName(voiceName: String) {
        context.cadenceDataStore.edit { it[Keys.PREFERRED_VOICE_NAME] = voiceName }
    }

    suspend fun setSpeakTimeAfterAlert(enabled: Boolean) {
        context.cadenceDataStore.edit { it[Keys.SPEAK_TIME_AFTER_ALERT] = enabled }
    }

    suspend fun setDefaultVoiceMessage(message: String) {
        context.cadenceDataStore.edit { it[Keys.DEFAULT_VOICE_MESSAGE] = message }
    }

    suspend fun setDefaultBlockDurationMinutes(minutes: Int) {
        context.cadenceDataStore.edit { it[Keys.DEFAULT_BLOCK_DURATION_MINUTES] = minutes.coerceIn(1, 720) }
    }

    suspend fun setUse24HourFormat(use24h: Boolean) {
        context.cadenceDataStore.edit { it[Keys.USE_24_HOUR] = use24h }
    }

    suspend fun markDefaultsSeeded() {
        context.cadenceDataStore.edit { it[Keys.HAS_SEEDED_DEFAULTS] = true }
    }

    suspend fun setMutedDateKey(dateKey: String) {
        context.cadenceDataStore.edit { it[Keys.MUTED_DATE_KEY] = dateKey }
    }

    suspend fun setLedgerPin(pin: String) {
        val hashed = hashPin(pin)
        context.cadenceDataStore.edit {
            it[Keys.LEDGER_PIN_HASH] = hashed
            it[Keys.LEDGER_LOCK_ENABLED] = true
        }
    }

    suspend fun clearLedgerPin() {
        context.cadenceDataStore.edit {
            it[Keys.LEDGER_PIN_HASH] = ""
            it[Keys.LEDGER_LOCK_ENABLED] = false
        }
    }

    companion object {
        fun hashPin(pin: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest("cadence_hisab_pin_$pin".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
