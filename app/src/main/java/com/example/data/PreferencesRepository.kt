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

private val Context.cadenceDataStore: DataStore<Preferences> by preferencesDataStore(name = "cadence_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.EN_US,
    val selectedTone: AlertTone = AlertTone.MARIMBA_CHIME,
    val globalPreAlarmMinutes: Int = 5,
    val enforceGlobalPreAlarm: Boolean = true,
    val preferredVoiceName: String = "",
    val use24HourFormat: Boolean = false,
    val hasSeededDefaults: Boolean = false
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
        val ALERT_TONE = stringPreferencesKey("alert_tone")
        val GLOBAL_PRE_ALARM_MINUTES = intPreferencesKey("global_pre_alarm_minutes")
        val ENFORCE_GLOBAL_PRE_ALARM = booleanPreferencesKey("enforce_global_pre_alarm")
        val PREFERRED_VOICE_NAME = stringPreferencesKey("preferred_voice_name")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val HAS_SEEDED_DEFAULTS = booleanPreferencesKey("has_seeded_defaults")
    }

    val preferencesFlow: Flow<UserPreferences> = context.cadenceDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = ThemeMode.entries.firstOrNull { it.name == themeStr } ?: ThemeMode.SYSTEM
        val voiceLang = VoiceLanguage.fromCode(prefs[Keys.VOICE_LANGUAGE])
        val tone = AlertTone.fromId(prefs[Keys.ALERT_TONE])
        val globalPreAlarm = prefs[Keys.GLOBAL_PRE_ALARM_MINUTES] ?: 5
        val enforceGlobal = prefs[Keys.ENFORCE_GLOBAL_PRE_ALARM] ?: true
        val voiceName = prefs[Keys.PREFERRED_VOICE_NAME] ?: ""
        val use24h = prefs[Keys.USE_24_HOUR] ?: false
        val seeded = prefs[Keys.HAS_SEEDED_DEFAULTS] ?: false
        UserPreferences(
            themeMode = themeMode,
            voiceLanguage = voiceLang,
            selectedTone = tone,
            globalPreAlarmMinutes = globalPreAlarm,
            enforceGlobalPreAlarm = enforceGlobal,
            preferredVoiceName = voiceName,
            use24HourFormat = use24h,
            hasSeededDefaults = seeded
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
        context.cadenceDataStore.edit { it[Keys.ALERT_TONE] = tone.id }
    }

    suspend fun setGlobalPreAlarmMinutes(minutes: Int) {
        context.cadenceDataStore.edit { it[Keys.GLOBAL_PRE_ALARM_MINUTES] = minutes.coerceIn(0, 60) }
    }

    suspend fun setEnforceGlobalPreAlarm(enforce: Boolean) {
        context.cadenceDataStore.edit { it[Keys.ENFORCE_GLOBAL_PRE_ALARM] = enforce }
    }

    suspend fun setPreferredVoiceName(voiceName: String) {
        context.cadenceDataStore.edit { it[Keys.PREFERRED_VOICE_NAME] = voiceName }
    }

    suspend fun setUse24HourFormat(use24h: Boolean) {
        context.cadenceDataStore.edit { it[Keys.USE_24_HOUR] = use24h }
    }

    suspend fun markDefaultsSeeded() {
        context.cadenceDataStore.edit { it[Keys.HAS_SEEDED_DEFAULTS] = true }
    }
}
