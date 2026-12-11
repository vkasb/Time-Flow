package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.alarm.RoutineAlarmScheduler
import com.example.ui.components.CadenceScreenTopBar
import com.example.ui.theme.ThemeMode
import com.example.util.AlertTone
import com.example.util.DateTimeUtils
import com.example.util.VoiceLanguage
import com.example.util.VoiceProfileOption
import com.example.viewmodel.CadenceUiState

private enum class SettingsSection(
    val title: String
) {
    HUB("Settings"),
    TIME("Time & Schedule"),
    DURATION("Block Duration"),
    ALERTS("Alerts, Voice & Tone"),
    PRE_ALARM("Pre-Alarm"),
    BATTERY_PERMISSIONS("Battery & Permissions"),
    BACKUP("Backup & Restore"),
    APPEARANCE("Appearance"),
    ABOUT("About & Privacy")
}

@Composable
fun SettingsScreen(
    uiState: CadenceUiState,
    hasNotificationPermission: Boolean,
    isPlayingAudio: Boolean,
    availableVoices: List<VoiceProfileOption>,
    onBack: () -> Unit,
    onOpenAlertCalendar: () -> Unit,
    onOpenQuickShift: () -> Unit,
    onOpenSaveTemplate: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetUse24HourFormat: (Boolean) -> Unit,
    onSetDefaultBlockDurationMinutes: (Int) -> Unit,
    onApplyDurationToSelectedDay: (Int) -> Unit,
    onSetVoiceLanguage: (VoiceLanguage) -> Unit,
    onSetAlertTone: (AlertTone) -> Unit,
    onSetGlobalPreAlarmMinutes: (Int) -> Unit,
    onSetEnforceGlobalPreAlarm: (Boolean) -> Unit,
    onSetPreAlarmEnabled: (Boolean) -> Unit,
    onSetChimeEnabled: (Boolean) -> Unit,
    onSetVoiceAlertEnabled: (Boolean) -> Unit,
    onSetSpeakTimeAfterAlert: (Boolean) -> Unit,
    onSetDefaultVoiceMessage: (String) -> Unit,
    onSetSystemRingtoneEnabled: (Boolean) -> Unit,
    onSetSystemRingtoneUri: (String) -> Unit,
    onStopAudioPlayback: () -> Unit,
    onSetFlashAlertEnabled: (Boolean) -> Unit,
    onSetPreferredVoiceName: (String) -> Unit,
    onTestVoiceAndSound: () -> Unit,
    onExportJsonFile: () -> Unit,
    onImportJsonFile: () -> Unit,
    onGenerateJsonPreview: suspend () -> String,
    onImportRawJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSection by rememberSaveable { mutableStateOf(SettingsSection.HUB) }

    val handleNavigateUp = {
        if (activeSection != SettingsSection.HUB) {
            activeSection = SettingsSection.HUB
        } else {
            onBack()
        }
    }

    BackHandler(onBack = handleNavigateUp)

    val context = LocalContext.current
    val prefs = uiState.preferences
    var showJsonModal by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var exactAlarmAllowed by remember { mutableStateOf(RoutineAlarmScheduler.canScheduleExactAlarms(context)) }
    var isBatteryUnrestricted by remember {
        mutableStateOf(
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
                ?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        exactAlarmAllowed = RoutineAlarmScheduler.canScheduleExactAlarms(context)
        isBatteryUnrestricted = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }

    val exactAlarmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        exactAlarmAllowed = RoutineAlarmScheduler.canScheduleExactAlarms(context)
        isBatteryUnrestricted = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        RoutineAlarmScheduler.rescheduleAllAsync(context)
    }

    val audioFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            onSetSystemRingtoneUri(uri.toString())
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (uri != null) {
                onSetSystemRingtoneUri(uri.toString())
            } else {
                onSetSystemRingtoneEnabled(false)
            }
        }
    }

    val timeSummary = if (prefs.use24HourFormat) "24-hour clock" else "12-hour clock"
    val alertsSummary = prefs.voiceLanguage.displayName
    val preAlarmSummary = if (prefs.preAlarmEnabled) {
        if (prefs.globalPreAlarmMinutes == 0) "At start" else "${prefs.globalPreAlarmMinutes}m before"
    } else {
        "Off"
    }
    val batterySummary = if (hasNotificationPermission && exactAlarmAllowed && isBatteryUnrestricted) {
        "Active"
    } else {
        "Needs setup"
    }
    val appearanceSummary = when (prefs.themeMode) {
        ThemeMode.SYSTEM -> "System"
        ThemeMode.LIGHT -> "Light"
        ThemeMode.DARK -> "Dark"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CadenceScreenTopBar(
            title = activeSection.title,
            navigationIcon = {
                IconButton(
                    onClick = handleNavigateUp,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("settings_back_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = if (activeSection == SettingsSection.HUB) "Back" else "Back to Settings",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeSection) {
                SettingsSection.HUB -> {
                    item(key = "cat_time") {
                        SettingsCategoryRow(
                            icon = Icons.Default.Schedule,
                            tint = MaterialTheme.colorScheme.primary,
                            title = "Time & Schedule",
                            summary = timeSummary,
                            onClick = { activeSection = SettingsSection.TIME },
                            testTag = "settings_cat_time"
                        )
                    }
                    item(key = "cat_duration") {
                        SettingsCategoryRow(
                            icon = Icons.Default.HourglassBottom,
                            tint = MaterialTheme.colorScheme.secondary,
                            title = "Block Duration",
                            summary = DateTimeUtils.formatDuration(prefs.defaultBlockDurationMinutes),
                            onClick = { activeSection = SettingsSection.DURATION },
                            testTag = "settings_cat_duration"
                        )
                    }
                    item(key = "cat_alerts") {
                        SettingsCategoryRow(
                            icon = Icons.Default.NotificationsActive,
                            tint = MaterialTheme.colorScheme.secondary,
                            title = "Alerts, Voice & Tone",
                            summary = alertsSummary,
                            onClick = { activeSection = SettingsSection.ALERTS },
                            testTag = "settings_cat_alerts"
                        )
                    }
                    item(key = "cat_pre_alarm") {
                        SettingsCategoryRow(
                            icon = Icons.Default.Timer,
                            tint = MaterialTheme.colorScheme.primary,
                            title = "Pre-Alarm",
                            summary = preAlarmSummary,
                            onClick = { activeSection = SettingsSection.PRE_ALARM },
                            testTag = "settings_cat_pre_alarm"
                        )
                    }
                    item(key = "cat_battery") {
                        SettingsCategoryRow(
                            icon = Icons.Default.BatteryChargingFull,
                            tint = if (isBatteryUnrestricted && exactAlarmAllowed && hasNotificationPermission) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            title = "Battery & Permissions",
                            summary = batterySummary,
                            onClick = { activeSection = SettingsSection.BATTERY_PERMISSIONS },
                            testTag = "settings_cat_battery"
                        )
                    }
                    item(key = "cat_backup") {
                        SettingsCategoryRow(
                            icon = Icons.Default.CloudUpload,
                            tint = MaterialTheme.colorScheme.primary,
                            title = "Backup & Restore",
                            summary = null,
                            onClick = { activeSection = SettingsSection.BACKUP },
                            testTag = "settings_cat_backup"
                        )
                    }
                    item(key = "cat_appearance") {
                        SettingsCategoryRow(
                            icon = Icons.Default.Smartphone,
                            tint = MaterialTheme.colorScheme.secondary,
                            title = "Appearance",
                            summary = appearanceSummary,
                            onClick = { activeSection = SettingsSection.APPEARANCE },
                            testTag = "settings_cat_appearance"
                        )
                    }
                    item(key = "cat_about") {
                        SettingsCategoryRow(
                            icon = Icons.Default.Info,
                            tint = MaterialTheme.colorScheme.primary,
                            title = "About & Privacy",
                            summary = "Time Flow",
                            onClick = { activeSection = SettingsSection.ABOUT },
                            testTag = "settings_cat_about"
                        )
                    }
                }

                SettingsSection.TIME -> {
                    item(key = "section_time") {
                        SettingsTimeSection(
                            uiState = uiState,
                            onSetUse24HourFormat = onSetUse24HourFormat,
                            onOpenAlertCalendar = onOpenAlertCalendar,
                            onOpenQuickShift = onOpenQuickShift,
                            onOpenSaveTemplate = onOpenSaveTemplate
                        )
                    }
                }

                SettingsSection.DURATION -> {
                    item(key = "section_duration") {
                        SettingsDurationSection(
                            uiState = uiState,
                            onSetDefaultBlockDurationMinutes = onSetDefaultBlockDurationMinutes,
                            onApplyDurationToSelectedDay = onApplyDurationToSelectedDay
                        )
                    }
                }

                SettingsSection.ALERTS -> {
                    item(key = "section_alerts") {
                        SettingsAlertsSection(
                            uiState = uiState,
                            isPlayingAudio = isPlayingAudio,
                            availableVoices = availableVoices,
                            onSetVoiceLanguage = onSetVoiceLanguage,
                            onSetAlertTone = onSetAlertTone,
                            onSetChimeEnabled = onSetChimeEnabled,
                            onSetVoiceAlertEnabled = onSetVoiceAlertEnabled,
                            onSetSpeakTimeAfterAlert = onSetSpeakTimeAfterAlert,
                            onSetDefaultVoiceMessage = onSetDefaultVoiceMessage,
                            onSetSystemRingtoneEnabled = onSetSystemRingtoneEnabled,
                            onLaunchAudioFilePicker = { audioFileLauncher.launch(arrayOf("audio/*")) },
                            onLaunchRingtonePicker = { intent -> ringtonePickerLauncher.launch(intent) },
                            onStopAudioPlayback = onStopAudioPlayback,
                            onSetFlashAlertEnabled = onSetFlashAlertEnabled,
                            onSetPreferredVoiceName = onSetPreferredVoiceName,
                            onTestVoiceAndSound = onTestVoiceAndSound
                        )
                    }
                }

                SettingsSection.PRE_ALARM -> {
                    item(key = "section_pre_alarm") {
                        SettingsPreAlarmSection(
                            uiState = uiState,
                            onSetPreAlarmEnabled = onSetPreAlarmEnabled,
                            onSetGlobalPreAlarmMinutes = onSetGlobalPreAlarmMinutes,
                            onSetEnforceGlobalPreAlarm = onSetEnforceGlobalPreAlarm
                        )
                    }
                }

                SettingsSection.BATTERY_PERMISSIONS -> {
                    item(key = "section_battery") {
                        SettingsBatteryPermissionsSection(
                            hasNotificationPermission = hasNotificationPermission,
                            exactAlarmAllowed = exactAlarmAllowed,
                            isBatteryUnrestricted = isBatteryUnrestricted,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                            onLaunchSettingsIntent = { intent -> exactAlarmLauncher.launch(intent) }
                        )
                    }
                }

                SettingsSection.BACKUP -> {
                    item(key = "section_backup") {
                        SettingsBackupSection(
                            onExportJsonFile = onExportJsonFile,
                            onImportJsonFile = onImportJsonFile,
                            onOpenJsonModal = { showJsonModal = true }
                        )
                    }
                }

                SettingsSection.APPEARANCE -> {
                    item(key = "section_appearance") {
                        SettingsAppearanceSection(
                            themeMode = prefs.themeMode,
                            onSetThemeMode = onSetThemeMode
                        )
                    }
                }

                SettingsSection.ABOUT -> {
                    item(key = "section_about") {
                        SettingsAboutSection(
                            onShowPrivacyDialog = { showPrivacyDialog = true }
                        )
                    }
                }
            }
        }
    }

    if (showJsonModal) {
        JsonBackupTextDialog(
            onGenerateJson = onGenerateJsonPreview,
            onDismiss = { showJsonModal = false },
            onImportJson = { raw ->
                onImportRawJson(raw)
                showJsonModal = false
            }
        )
    }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }
}
