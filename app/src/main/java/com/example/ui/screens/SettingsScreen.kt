package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CuratedEmojis
import com.example.data.TagEntity
import com.example.ui.theme.CuratedColorHexes
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.parseHexColor
import com.example.util.AlertTone
import com.example.util.VoiceLanguage
import com.example.util.VoiceProfileOption
import com.example.viewmodel.CadenceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: CadenceUiState,
    hasNotificationPermission: Boolean,
    availableVoices: List<VoiceProfileOption>,
    onRequestNotificationPermission: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetUse24HourFormat: (Boolean) -> Unit,
    onSetVoiceLanguage: (VoiceLanguage) -> Unit,
    onSetAlertTone: (AlertTone) -> Unit,
    onSetGlobalPreAlarmMinutes: (Int) -> Unit,
    onSetEnforceGlobalPreAlarm: (Boolean) -> Unit,
    onSetPreAlarmEnabled: (Boolean) -> Unit,
    onSetChimeEnabled: (Boolean) -> Unit,
    onSetVoiceAlertEnabled: (Boolean) -> Unit,
    onSetSystemRingtoneEnabled: (Boolean) -> Unit,
    onSetSystemRingtoneUri: (String) -> Unit,
    onSetFlashAlertEnabled: (Boolean) -> Unit,
    onSetPreferredVoiceName: (String) -> Unit,
    onTestVoiceAndSound: () -> Unit,
    onSaveTag: (id: String?, name: String, emoji: String, colorHex: String) -> Unit,
    onDeleteTag: (TagEntity) -> Unit,
    onExportJsonFile: () -> Unit,
    onImportJsonFile: () -> Unit,
    onGenerateJsonPreview: suspend () -> String,
    onImportRawJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingTag by remember { mutableStateOf<TagEntity?>(null) }
    var showNewTagDialog by remember { mutableStateOf(false) }
    var showJsonModal by remember { mutableStateOf(false) }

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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "settings_header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "PREFERENCES & DATA",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.displayMedium
                )
            }
        }

        // 1. Alert Controls, Chime, System Ringtone & Flash Card
        item(key = "pre_alert_tone_card") {
            SettingsCard(title = "Alert, Ringtone & Flash Controls") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Chime / Alert Sound", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Turn built-in alert chimes ON or OFF",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.preferences.chimeEnabled,
                        onCheckedChange = onSetChimeEnabled,
                        modifier = Modifier.testTag("chime_enabled_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Pre-Alarm Lead Time", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Ring before each block starts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.preferences.preAlarmEnabled,
                        onCheckedChange = onSetPreAlarmEnabled,
                        modifier = Modifier.testTag("pre_alarm_enabled_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Voice Alert (TTS)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Speak reminders aloud in Hindi or English",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.preferences.voiceAlertEnabled,
                        onCheckedChange = onSetVoiceAlertEnabled,
                        modifier = Modifier.testTag("voice_alert_enabled_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.FlashlightOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(text = "System Flash Alert", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Blink phone camera flash when alert rings",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = uiState.preferences.flashAlertEnabled,
                        onCheckedChange = onSetFlashAlertEnabled,
                        modifier = Modifier.testTag("flash_alert_enabled_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // System Ringtone Toggle & Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Use System Ringtone", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = uiState.preferences.systemRingtoneTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Switch(
                        checked = uiState.preferences.systemRingtoneEnabled,
                        onCheckedChange = onSetSystemRingtoneEnabled,
                        modifier = Modifier.testTag("system_ringtone_enabled_switch")
                    )
                }

                OutlinedButton(
                    onClick = {
                        val existingUri = uiState.preferences.systemRingtoneUri.takeIf { it.isNotBlank() }?.let {
                            Uri.parse(it)
                        } ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Alert Ringtone")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                        }
                        ringtonePickerLauncher.launch(intent)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pick_system_ringtone_button")
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choose System Ringtone")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Built-in Chime Tone (when System Ringtone is off)",
                    style = MaterialTheme.typography.labelLarge
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AlertTone.entries.forEach { tone ->
                        val isSelected = uiState.preferences.selectedTone == tone
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable { onSetAlertTone(tone) }
                                .testTag("alert_tone_${tone.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = tone.emoji, fontSize = 22.sp)
                                    Column {
                                        Text(
                                            text = tone.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = tone.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onSetAlertTone(tone) }) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.MusicNote else Icons.Default.PlayArrow,
                                        contentDescription = "Preview ${tone.displayName}",
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Always Ring Before Every Block",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Use one consistent pre-alert lead time across all blocks",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.preferences.enforceGlobalPreAlarm,
                        onCheckedChange = onSetEnforceGlobalPreAlarm,
                        modifier = Modifier.testTag("enforce_global_pre_alarm_switch")
                    )
                }

                Text(
                    text = "Global Pre-Alarm Lead Time",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0, 5, 10, 15, 30).forEach { mins ->
                        FilterChip(
                            selected = uiState.preferences.globalPreAlarmMinutes == mins,
                            onClick = { onSetGlobalPreAlarmMinutes(mins) },
                            label = {
                                Text(
                                    text = if (mins == 0) "At start" else "${mins}m before",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            modifier = Modifier.testTag("global_pre_alarm_$mins")
                        )
                    }
                }
            }
        }

        // 2. Realistic Human Voice & Alert Engine Card
        item(key = "voice_alert_card") {
            SettingsCard(title = stringResource(R.string.voice_audio_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.RecordVoiceOver,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Human-Like Voice Language (TTS)",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = uiState.preferences.voiceLanguage == lang,
                                onClick = { onSetVoiceLanguage(lang) },
                                label = { Text(lang.displayName, style = MaterialTheme.typography.labelLarge) },
                                modifier = Modifier.testTag("voice_lang_${lang.code}")
                            )
                        }
                    }

                    if (availableVoices.isNotEmpty()) {
                        Text(
                            text = "Natural Voice Profile",
                            style = MaterialTheme.typography.labelLarge
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = uiState.preferences.preferredVoiceName.isBlank(),
                                onClick = { onSetPreferredVoiceName("") },
                                label = { Text("Auto Best Natural", style = MaterialTheme.typography.labelMedium) }
                            )
                            availableVoices.forEachIndexed { idx, profile ->
                                FilterChip(
                                    selected = uiState.preferences.preferredVoiceName == profile.name,
                                    onClick = { onSetPreferredVoiceName(profile.name) },
                                    label = {
                                        Text(
                                            text = "Voice ${idx + 1} · ${profile.label}",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (!hasNotificationPermission) {
                        OutlinedButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("grant_notification_permission_button")
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Enable System Notification Alerts", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Button(
                        onClick = onTestVoiceAndSound,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("test_voice_sound_button")
                    ) {
                        Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.test_voice_sound), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 3. Appearance Card
        item(key = "appearance_card") {
            SettingsCard(title = stringResource(R.string.appearance_section)) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("theme_mode_selector")
                ) {
                    val modes = listOf(
                        ThemeMode.SYSTEM to "System",
                        ThemeMode.LIGHT to "Light",
                        ThemeMode.DARK to "Dark"
                    )
                    modes.forEachIndexed { idx, (mode, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size),
                            onClick = { onSetThemeMode(mode) },
                            selected = uiState.preferences.themeMode == mode
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "24-Hour Clock Format", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Display times as 14:30 instead of 2:30 PM",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.preferences.use24HourFormat,
                        onCheckedChange = onSetUse24HourFormat,
                        modifier = Modifier.testTag("clock_format_switch")
                    )
                }
            }
        }

        // 4. Tags & Categories Manager Card
        item(key = "tags_card") {
            SettingsCard(
                title = stringResource(R.string.tags_section),
                action = {
                    FilledTonalButton(
                        onClick = { showNewTagDialog = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_custom_tag_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Tag", style = MaterialTheme.typography.labelLarge)
                    }
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    uiState.tags.forEach { tag ->
                        val color = parseHexColor(tag.colorHex)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                    Text(text = tag.emoji, fontSize = 22.sp)
                                    Text(
                                        text = tag.name,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Row {
                                    IconButton(onClick = { editingTag = tag }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit tag", modifier = Modifier.size(20.dp))
                                    }
                                    if (uiState.tags.size > 1) {
                                        IconButton(onClick = { onDeleteTag(tag) }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete tag",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Offline JSON Backup & Restore Card
        item(key = "backup_card") {
            SettingsCard(title = stringResource(R.string.backup_section)) {
                Text(
                    text = "All schedules, day templates, tags, completions, and settings are stored locally offline. Back up or restore anytime using JSON.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExportJsonFile,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("export_json_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onImportJsonFile,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("import_json_button")
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }

                FilledTonalButton(
                    onClick = { showJsonModal = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("copy_paste_json_button")
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.paste_copy_json), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (showNewTagDialog || editingTag != null) {
        TagEditorDialog(
            initialTag = editingTag,
            onDismiss = {
                showNewTagDialog = false
                editingTag = null
            },
            onSave = { name, emoji, colorHex ->
                onSaveTag(editingTag?.id, name, emoji, colorHex)
                showNewTagDialog = false
                editingTag = null
            }
        )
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
}

@Composable
private fun SettingsCard(
    title: String,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, style = MaterialTheme.typography.headlineSmall)
                action?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun TagEditorDialog(
    initialTag: TagEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, emoji: String, colorHex: String) -> Unit
) {
    var name by remember { mutableStateOf(initialTag?.name ?: "") }
    var emoji by remember { mutableStateOf(initialTag?.emoji ?: "🎯") }
    var colorHex by remember { mutableStateOf(initialTag?.colorHex ?: CuratedColorHexes.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialTag == null) "Add Custom Tag" else "Edit Tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tag Name") },
                    placeholder = { Text("e.g., Coding, Meditation") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_tag_name_input")
                )
                Text("Emoji", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CuratedEmojis.forEach { e ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (emoji == e) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { emoji = e }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = e, fontSize = 20.sp)
                            }
                        }
                    }
                }
                Text("Color", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CuratedColorHexes.forEach { hex ->
                        val isSel = colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .border(
                                    width = if (isSel) 2.5.dp else 0.dp,
                                    color = if (isSel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { colorHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSel) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name, emoji, colorHex) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_custom_tag_button")
            ) {
                Text("Save Tag")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun JsonBackupTextDialog(
    onGenerateJson: suspend () -> String,
    onDismiss: () -> Unit,
    onImportJson: (String) -> Unit
) {
    var jsonText by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(Unit) {
        jsonText = onGenerateJson()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("JSON Backup & Restore") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Copy your backup JSON below, or paste a saved backup JSON and tap Restore.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = { jsonText = it },
                    minLines = 6,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("json_backup_textarea")
                )
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(jsonText))
                        copiedNotice = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (copiedNotice) "Copied to Clipboard!" else "Copy Backup JSON")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onImportJson(jsonText) },
                enabled = jsonText.isNotBlank(),
                modifier = Modifier.testTag("restore_raw_json_button")
            ) {
                Text("Restore JSON")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
