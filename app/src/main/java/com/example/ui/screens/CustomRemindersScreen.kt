package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CuratedEmojis
import com.example.data.CustomReminderEntity
import com.example.data.RepeatType
import com.example.ui.components.CadenceScreenTopBar
import com.example.ui.components.CadenceTimePickerDialog
import com.example.ui.components.CadenceTopActionButton
import com.example.ui.components.EmptyStateShowcaseCard
import com.example.ui.theme.CuratedColorHexes
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.AlertEngine
import com.example.util.AlertTone
import com.example.util.DateTimeUtils
import com.example.viewmodel.CadenceUiState
import java.util.UUID

private enum class ReminderFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    REPEATING("Repeating"),
    DONE("Done")
}

@Composable
fun CustomRemindersScreen(
    uiState: CadenceUiState,
    onBack: () -> Unit,
    onSaveReminder: (CustomReminderEntity) -> Unit,
    onDuplicateReminder: (CustomReminderEntity) -> Unit,
    onDeleteReminder: (CustomReminderEntity) -> Unit,
    onToggleReminderEnabled: (CustomReminderEntity) -> Unit,
    onToggleReminderCompleted: (CustomReminderEntity) -> Unit,
    onTestReminder: (CustomReminderEntity) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var selectedFilter by remember { mutableStateOf(ReminderFilter.ALL) }
    var editingReminder by remember { mutableStateOf<CustomReminderEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val filteredReminders = remember(uiState.customReminders, selectedFilter) {
        val base = when (selectedFilter) {
            ReminderFilter.ALL -> uiState.customReminders
            ReminderFilter.ACTIVE -> uiState.customReminders.filter { it.reminderEnabled && !it.isCompleted }
            ReminderFilter.REPEATING -> uiState.customReminders.filter { it.parsedRepeatType() != RepeatType.ONE_TIME }
            ReminderFilter.DONE -> uiState.customReminders.filter { it.isCompleted }
        }
        base.sortedWith(
            compareBy<CustomReminderEntity> { it.isCompleted }
                .thenBy { !it.reminderEnabled }
                .thenBy { it.dateKey }
                .thenBy { it.timeMinutes }
        )
    }

    val activeCount = remember(uiState.customReminders) {
        uiState.customReminders.count { it.reminderEnabled && !it.isCompleted }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingReminder = null
                    showEditor = true
                },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier
                    .size(56.dp)
                    .testTag("fab_add_custom_reminder")
            ) {
                Icon(Icons.Default.Add, contentDescription = "New custom reminder")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            CadenceScreenTopBar(
                title = "Custom Reminders",
                subtitle = "$activeCount active · Voice, Tones & Vibrate",
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("custom_reminders_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    CadenceTopActionButton(
                        icon = Icons.Default.Add,
                        contentDescription = "Create custom reminder",
                        onClick = {
                            editingReminder = null
                            showEditor = true
                        },
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("custom_reminders_add_top_button")
                    )
                    CadenceTopActionButton(
                        icon = Icons.Default.Settings,
                        contentDescription = "Audio & alert settings",
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("custom_reminders_settings_button")
                    )
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Illustrated Hero Banner
                item(key = "custom_reminders_hero") {
                    ElevatedCard(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_custom_reminders_1796865121738),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 92.dp, height = 72.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Smart Voice & Tone Alerts",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Set standalone reminders with custom chimes, audio files, vibration & spoken messages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    editingReminder = null
                                    showEditor = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag("create_custom_reminder_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("New", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                // Filter Strip
                item(key = "custom_reminders_filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReminderFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                ReminderFilter.ALL -> uiState.customReminders.size
                                ReminderFilter.ACTIVE -> activeCount
                                ReminderFilter.REPEATING -> uiState.customReminders.count { it.parsedRepeatType() != RepeatType.ONE_TIME }
                                ReminderFilter.DONE -> uiState.customReminders.count { it.isCompleted }
                            }
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text("${filter.label} ($count)") },
                                modifier = Modifier.testTag("reminder_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredReminders.isEmpty()) {
                    item(key = "custom_reminders_empty") {
                        EmptyStateShowcaseCard(
                            icon = Icons.Default.AlarmOn,
                            illustrationResId = R.drawable.img_empty_schedule_1796865121985,
                            title = if (uiState.customReminders.isEmpty()) "No Custom Reminders Yet" else "No Matching Reminders",
                            description = "Create a reminder with exact time, repeat rules, built-in chimes, custom ringtone, vibrate, and voice announcement."
                        ) {
                            Button(
                                onClick = {
                                    editingReminder = null
                                    showEditor = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("empty_create_reminder_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Custom Reminder")
                            }
                        }
                    }
                } else {
                    items(
                        items = filteredReminders,
                        key = { it.id }
                    ) { reminder ->
                        CustomReminderCard(
                            reminder = reminder,
                            use24h = uiState.preferences.use24HourFormat,
                            onEdit = {
                                editingReminder = reminder
                                showEditor = true
                            },
                            onToggleEnabled = { onToggleReminderEnabled(reminder) },
                            onToggleCompleted = { onToggleReminderCompleted(reminder) },
                            onTest = { onTestReminder(reminder) },
                            onDuplicate = { onDuplicateReminder(reminder) },
                            onDelete = { onDeleteReminder(reminder) }
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        CustomReminderEditorSheet(
            initialReminder = editingReminder,
            defaultDateKey = uiState.selectedDateKey,
            defaultMinutes = ((uiState.currentMinutesOfDay + 30) / 15 * 15).coerceIn(0, 1439),
            use24HourFormat = uiState.preferences.use24HourFormat,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                onSaveReminder(saved)
                showEditor = false
            },
            onDelete = if (editingReminder != null) {
                { rem ->
                    onDeleteReminder(rem)
                    showEditor = false
                }
            } else null
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomReminderCard(
    reminder: CustomReminderEntity,
    use24h: Boolean,
    onEdit: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleCompleted: () -> Unit,
    onTest: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = parseHexColor(reminder.colorHex, MaterialTheme.colorScheme.primary)
    var menuExpanded by remember { mutableStateOf(false) }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (reminder.isCompleted) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            }
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (reminder.isCompleted) 0.5.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onEdit)
            .testTag("custom_reminder_card_${reminder.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = reminder.isCompleted,
                    onCheckedChange = { onToggleCompleted() },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("reminder_complete_${reminder.id}")
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = reminder.emoji, fontSize = 19.sp)
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = reminder.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else null,
                        color = if (reminder.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = DateTimeUtils.formatMinutesOfDay(reminder.timeMinutes, use24h),
                            style = MonoTimeStyle,
                            color = accent
                        )
                        Text(
                            text = "· ${DateTimeUtils.formatShortDateWithYear(reminder.dateKey)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Switch(
                    checked = reminder.reminderEnabled,
                    onCheckedChange = { onToggleEnabled() },
                    modifier = Modifier.testTag("reminder_switch_${reminder.id}")
                )

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("reminder_menu_${reminder.id}")
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Reminder options")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Test Alert Now") },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = {
                                menuExpanded = false
                                onTest()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit Reminder") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            if (reminder.notes.isNotBlank()) {
                Text(
                    text = reminder.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Compact Feature & Tone Badges + Test button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val repeat = reminder.parsedRepeatType()
                    if (repeat != RepeatType.ONE_TIME) {
                        MiniReminderChip(
                            icon = Icons.Default.Repeat,
                            label = if (repeat == RepeatType.WEEKLY) {
                                reminder.parsedWeeklyDays().sorted().joinToString("") { DateTimeUtils.weekdayInitial(it) }
                            } else if (repeat == RepeatType.CUSTOM_INTERVAL) {
                                "Every ${reminder.intervalDays}d"
                            } else "Daily",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (reminder.preAlarmMinutes > 0) {
                        MiniReminderChip(
                            icon = Icons.Default.Alarm,
                            label = "-${reminder.preAlarmMinutes}m",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (reminder.alertSound) {
                        val toneLabel = when {
                            reminder.customToneTitle.isNotBlank() -> reminder.customToneTitle
                            reminder.builtInToneId.isNotBlank() -> AlertTone.fromId(reminder.builtInToneId).displayName
                            else -> "Global Tone"
                        }
                        MiniReminderChip(
                            icon = Icons.Default.MusicNote,
                            label = toneLabel,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (reminder.alertVoice) {
                        MiniReminderChip(
                            icon = Icons.Default.RecordVoiceOver,
                            label = if (reminder.customVoiceMessage.isNotBlank()) "Custom Voice" else "Voice",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    if (reminder.alertVibrate) {
                        MiniReminderChip(
                            icon = Icons.Default.Vibration,
                            label = "Vibrate",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                TextButton(
                    onClick = onTest,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("test_reminder_button_${reminder.id}")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Test", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun MiniReminderChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = tint.copy(alpha = 0.11f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomReminderEditorSheet(
    initialReminder: CustomReminderEntity?,
    defaultDateKey: String,
    defaultMinutes: Int,
    use24HourFormat: Boolean,
    onDismiss: () -> Unit,
    onSave: (CustomReminderEntity) -> Unit,
    onDelete: ((CustomReminderEntity) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

    var title by remember { mutableStateOf(initialReminder?.title ?: "") }
    var notes by remember { mutableStateOf(initialReminder?.notes ?: "") }
    var selectedEmoji by remember { mutableStateOf(initialReminder?.emoji ?: "🔔") }
    var selectedColorHex by remember { mutableStateOf(initialReminder?.colorHex ?: CuratedColorHexes.first()) }
    var dateKey by remember { mutableStateOf(initialReminder?.dateKey ?: defaultDateKey) }
    var timeMinutes by remember { mutableIntStateOf(initialReminder?.timeMinutes ?: defaultMinutes.coerceIn(0, 1439)) }
    var repeatType by remember { mutableStateOf(initialReminder?.parsedRepeatType() ?: RepeatType.ONE_TIME) }
    var weeklyDays by remember {
        mutableStateOf(initialReminder?.parsedWeeklyDays()?.ifEmpty { setOf(1, 2, 3, 4, 5) } ?: setOf(1, 2, 3, 4, 5))
    }
    var intervalDays by remember { mutableIntStateOf((initialReminder?.intervalDays ?: 2).coerceAtLeast(1)) }
    var reminderEnabled by remember { mutableStateOf(initialReminder?.reminderEnabled ?: true) }
    var preAlarmMinutes by remember { mutableIntStateOf(initialReminder?.preAlarmMinutes ?: 0) }
    var alertSound by remember { mutableStateOf(initialReminder?.alertSound ?: true) }
    var alertVibrate by remember { mutableStateOf(initialReminder?.alertVibrate ?: true) }
    var alertNotification by remember { mutableStateOf(initialReminder?.alertNotification ?: true) }
    var alertVoice by remember { mutableStateOf(initialReminder?.alertVoice ?: true) }
    var builtInToneId by remember { mutableStateOf(initialReminder?.builtInToneId ?: "") }
    var customToneUri by remember { mutableStateOf(initialReminder?.customToneUri ?: "") }
    var customToneTitle by remember { mutableStateOf(initialReminder?.customToneTitle ?: "") }
    var customVoiceMessage by remember { mutableStateOf(initialReminder?.customVoiceMessage ?: "") }

    var showTimePicker by remember { mutableStateOf(false) }
    var titleError by remember { mutableStateOf(false) }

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
            val uriStr = uri.toString()
            customToneUri = uriStr
            customToneTitle = AlertEngine.getInstance(context).getRingtoneTitle(uriStr)
            alertSound = true
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (pickedUri != null) {
                val uriStr = pickedUri.toString()
                customToneUri = uriStr
                customToneTitle = AlertEngine.getInstance(context).getRingtoneTitle(uriStr)
                alertSound = true
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialReminder == null) "New Custom Reminder" else "Edit Custom Reminder",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close reminder editor")
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleError = false
                },
                label = { Text("Reminder Title") },
                placeholder = { Text("e.g., Drink Water, Take Medicine, Meeting") },
                singleLine = true,
                isError = titleError,
                supportingText = if (titleError) {
                    { Text("Please enter a reminder title") }
                } else null,
                leadingIcon = { Text(text = selectedEmoji, fontSize = 19.sp) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_reminder_title_input")
            )

            // Date & Time Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1.15f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { dateKey = DateTimeUtils.addDays(dateKey, -1) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous date")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "Date",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = DateTimeUtils.formatDateHeader(dateKey),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { dateKey = DateTimeUtils.addDays(dateKey, 1) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next date")
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .weight(0.85f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showTimePicker = true }
                        .testTag("custom_reminder_time_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Time",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = DateTimeUtils.formatMinutesOfDay(timeMinutes, use24HourFormat),
                                style = MonoTimeStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Emoji & Accent Color Picker
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("🔔", "💊", "💧", "📚", "📞", "💼", "🏃", "🥗", "🧾", "🙏", "🎂", "✈️").forEach { e ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedEmoji == e) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedEmoji = e }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = e, fontSize = 18.sp)
                        }
                    }
                }
                CuratedEmojis.take(6).filterNot { it in listOf("🔔", "💊", "💧", "📚", "📞", "💼", "🏃", "🥗", "🧾", "🙏", "🎂", "✈️") }.forEach { e ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedEmoji == e) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedEmoji = e }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = e, fontSize = 18.sp)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CuratedColorHexes.forEach { hex ->
                    val c = parseHexColor(hex)
                    val selected = selectedColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(
                                width = if (selected) 2.5.dp else 0.dp,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { selectedColorHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // Repeat Rule
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Repeat",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RepeatType.entries.forEach { type ->
                        FilterChip(
                            selected = repeatType == type,
                            onClick = { repeatType = type },
                            label = { Text(type.label) }
                        )
                    }
                }
                if (repeatType == RepeatType.WEEKLY) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        (1..7).forEach { iso ->
                            val selected = weeklyDays.contains(iso)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable {
                                        weeklyDays = if (selected && weeklyDays.size > 1) weeklyDays - iso else weeklyDays + iso
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = DateTimeUtils.weekdayInitial(iso),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else if (repeatType == RepeatType.CUSTOM_INTERVAL) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Every", style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = { if (intervalDays > 1) intervalDays-- }) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease interval")
                        }
                        Text("$intervalDays days", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { if (intervalDays < 30) intervalDays++ }) {
                            Icon(Icons.Default.Add, contentDescription = "Increase interval")
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Alert Channels, Tones & Voice Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Alarm, Sound & Voice", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Configure tone, voice message & pre-alarm", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = reminderEnabled,
                    onCheckedChange = { reminderEnabled = it },
                    modifier = Modifier.testTag("custom_reminder_enabled_switch")
                )
            }

            AnimatedVisibility(visible = reminderEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = alertSound,
                            onClick = { alertSound = !alertSound },
                            leadingIcon = { Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Sound") }
                        )
                        FilterChip(
                            selected = alertVoice,
                            onClick = { alertVoice = !alertVoice },
                            leadingIcon = { Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Voice TTS") }
                        )
                        FilterChip(
                            selected = alertVibrate,
                            onClick = { alertVibrate = !alertVibrate },
                            leadingIcon = { Icon(Icons.Default.Vibration, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Vibrate") }
                        )
                        FilterChip(
                            selected = alertNotification,
                            onClick = { alertNotification = !alertNotification },
                            leadingIcon = { Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Alert") }
                        )
                    }

                    // Pre-alarm lead minutes
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Pre-Alarm Lead Time", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0, 5, 10, 15, 30).forEach { mins ->
                                FilterChip(
                                    selected = preAlarmMinutes == mins,
                                    onClick = { preAlarmMinutes = mins },
                                    label = { Text(if (mins == 0) "Exact time" else "${mins}m before") }
                                )
                            }
                        }
                    }

                    // Built-in Chime Override
                    if (alertSound) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Built-In Chime (Step 1)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = builtInToneId.isBlank(),
                                    onClick = { builtInToneId = "" },
                                    label = { Text("Global Default") }
                                )
                                AlertTone.entries.forEach { tone ->
                                    FilterChip(
                                        selected = builtInToneId == tone.id,
                                        onClick = {
                                            builtInToneId = tone.id
                                            AlertEngine.getInstance(context).previewTone(tone)
                                        },
                                        label = { Text("${tone.emoji} ${tone.displayName}") }
                                    )
                                }
                            }
                        }

                        // Custom Audio / System Ringtone Picker (Step 2)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Custom Ringtone / Audio File (Step 2)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = customToneTitle.ifBlank { "Use Settings selected tone" },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (customToneUri.isNotBlank()) {
                                        IconButton(
                                            onClick = {
                                                customToneUri = ""
                                                customToneTitle = ""
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear custom tone", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Reminder Ringtone")
                                                if (customToneUri.isNotBlank()) {
                                                    putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(customToneUri))
                                                }
                                            }
                                            ringtonePickerLauncher.launch(pickerIntent)
                                        },
                                        modifier = Modifier.weight(1f).height(40.dp)
                                    ) {
                                        Text("Ringtone", style = MaterialTheme.typography.labelMedium)
                                    }
                                    FilledTonalButton(
                                        onClick = { audioFileLauncher.launch(arrayOf("audio/*")) },
                                        modifier = Modifier.weight(1f).height(40.dp)
                                    ) {
                                        Text("Audio File", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }

                    // Custom Voice Message (Step 3)
                    if (alertVoice) {
                        OutlinedTextField(
                            value = customVoiceMessage,
                            onValueChange = { customVoiceMessage = it },
                            label = { Text("Voice Message (Optional)") },
                            placeholder = { Text("Leave empty to use Settings default") },
                            supportingText = { Text("Use {title} to speak reminder title automatically.") },
                            trailingIcon = if (customVoiceMessage.isNotBlank()) {
                                {
                                    IconButton(onClick = { customVoiceMessage = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear voice message")
                                    }
                                }
                            } else null,
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_reminder_voice_message_input")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (Optional)") },
                placeholder = { Text("Extra details or instructions...") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_reminder_notes_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (initialReminder != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialReminder) },
                        modifier = Modifier.testTag("delete_custom_reminder_button")
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete reminder",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (title.isBlank()) {
                            titleError = true
                            return@Button
                        }
                        val entity = CustomReminderEntity(
                            id = initialReminder?.id ?: UUID.randomUUID().toString(),
                            title = title.trim(),
                            notes = notes.trim(),
                            emoji = selectedEmoji,
                            colorHex = selectedColorHex,
                            dateKey = dateKey,
                            timeMinutes = timeMinutes,
                            repeatType = repeatType.name,
                            weeklyDaysCsv = weeklyDays.sorted().joinToString(","),
                            intervalDays = intervalDays,
                            reminderEnabled = reminderEnabled,
                            preAlarmMinutes = preAlarmMinutes,
                            alertSound = alertSound,
                            alertVibrate = alertVibrate,
                            alertNotification = alertNotification,
                            alertVoice = alertVoice,
                            builtInToneId = builtInToneId,
                            customToneUri = customToneUri,
                            customToneTitle = customToneTitle,
                            customVoiceMessage = customVoiceMessage.trim(),
                            isCompleted = initialReminder?.isCompleted ?: false,
                            createdAt = initialReminder?.createdAt ?: System.currentTimeMillis()
                        )
                        onSave(entity)
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("save_custom_reminder_button")
                ) {
                    Text("Save Reminder")
                }
            }
        }
    }

    if (showTimePicker) {
        CadenceTimePickerDialog(
            initialMinutes = timeMinutes,
            is24Hour = use24HourFormat,
            title = "Select Reminder Time",
            onDismiss = { showTimePicker = false },
            onConfirm = { picked ->
                timeMinutes = picked.coerceIn(0, 1439)
                showTimePicker = false
            }
        )
    }
}
