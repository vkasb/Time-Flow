package com.example.ui.components

import android.content.Intent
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CuratedEmojis
import com.example.data.RepeatType
import com.example.data.TagEntity
import com.example.data.TimeBlockEntity
import com.example.ui.theme.CuratedColorHexes
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.AlertEngine
import com.example.util.DateTimeUtils
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BlockEditorSheet(
    initialBlock: TimeBlockEntity?,
    defaultDateKey: String,
    defaultStartMinutes: Int,
    defaultEndMinutes: Int,
    defaultPreAlarmMinutes: Int = 5,
    initialTag: TagEntity? = null,
    tags: List<TagEntity>,
    use24HourFormat: Boolean,
    onDismiss: () -> Unit,
    onSave: (TimeBlockEntity) -> Unit,
    onDelete: ((TimeBlockEntity) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultTag = initialTag ?: tags.firstOrNull()

    var title by remember { mutableStateOf(initialBlock?.title ?: initialTag?.name ?: "") }
    var notes by remember { mutableStateOf(initialBlock?.notes ?: "") }
    var startMinutes by remember {
        mutableIntStateOf(initialBlock?.startMinutes ?: defaultStartMinutes.coerceIn(0, 1439))
    }
    var endMinutes by remember {
        mutableIntStateOf(
            initialBlock?.endMinutes ?: defaultEndMinutes.coerceIn(startMinutes + 1, 1440)
        )
    }
    var selectedTagId by remember {
        mutableStateOf(initialBlock?.tagId ?: defaultTag?.id ?: "tag_study")
    }
    var selectedEmoji by remember {
        mutableStateOf(initialBlock?.emoji ?: defaultTag?.emoji ?: "📚")
    }
    var selectedColorHex by remember {
        mutableStateOf(initialBlock?.colorHex ?: defaultTag?.colorHex ?: CuratedColorHexes.first())
    }
    var repeatType by remember {
        mutableStateOf(initialBlock?.parsedRepeatType() ?: RepeatType.ONE_TIME)
    }
    var anchorDateKey by remember {
        mutableStateOf(initialBlock?.dateKey ?: defaultDateKey)
    }
    var weeklyDays by remember {
        mutableStateOf(initialBlock?.parsedWeeklyDays()?.ifEmpty { setOf(1, 2, 3, 4, 5) } ?: setOf(1, 2, 3, 4, 5))
    }
    var intervalDays by remember {
        mutableIntStateOf((initialBlock?.intervalDays ?: 2).coerceAtLeast(1))
    }

    var reminderEnabled by remember { mutableStateOf(initialBlock?.reminderEnabled ?: true) }
    var preAlarmMinutes by remember { mutableIntStateOf(initialBlock?.preAlarmMinutes ?: defaultPreAlarmMinutes) }
    var alertSound by remember { mutableStateOf(initialBlock?.alertSound ?: true) }
    var alertVibrate by remember { mutableStateOf(initialBlock?.alertVibrate ?: true) }
    var alertNotification by remember { mutableStateOf(initialBlock?.alertNotification ?: true) }
    var alertVoice by remember { mutableStateOf(initialBlock?.alertVoice ?: true) }
    var customToneUri by remember { mutableStateOf(initialBlock?.customToneUri ?: "") }
    var customToneTitle by remember { mutableStateOf(initialBlock?.customToneTitle ?: "") }
    var customVoiceMessage by remember { mutableStateOf(initialBlock?.customVoiceMessage ?: "") }

    val context = LocalContext.current
    val tonePickerLauncher = rememberLauncherForActivityResult(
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

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var titleError by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val durationMinutes = (endMinutes - startMinutes).coerceAtLeast(1)
    var customDurationInput by remember {
        val initDur = ((initialBlock?.endMinutes ?: defaultEndMinutes) - (initialBlock?.startMinutes ?: defaultStartMinutes)).coerceAtLeast(1)
        mutableStateOf(if (initDur !in listOf(10, 20, 30, 40, 60)) initDur.toString() else "")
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        if (initialBlock == null) R.string.new_block_title else R.string.edit_block_title
                    ),
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_editor_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close editor")
                }
            }

            // Title input
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleError = false
                },
                label = { Text(stringResource(R.string.field_title)) },
                placeholder = { Text(stringResource(R.string.field_title_placeholder)) },
                singleLine = true,
                isError = titleError,
                supportingText = if (titleError) {
                    { Text("Please enter an activity title") }
                } else null,
                leadingIcon = {
                    Text(text = selectedEmoji, fontSize = 20.sp)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("block_title_input")
            )

            // Start & End Time Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TimeSelectorCard(
                    label = stringResource(R.string.field_start_time),
                    timeText = DateTimeUtils.formatMinutesOfDay(startMinutes, use24HourFormat),
                    onClick = { showStartPicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("start_time_button")
                )
                TimeSelectorCard(
                    label = stringResource(R.string.field_end_time),
                    timeText = DateTimeUtils.formatMinutesOfDay(endMinutes, use24HourFormat),
                    onClick = { showEndPicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("end_time_button")
                )
            }

            // Quick Duration Chips, ±5m Stepper Arrows & Custom Minutes Input
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(R.string.field_duration)}: ${DateTimeUtils.formatDuration(durationMinutes)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val canDecrease = durationMinutes > 5
                        val canIncrease = startMinutes + durationMinutes < 1440
                        Surface(
                            onClick = {
                                val nextDuration = (durationMinutes - 5).coerceAtLeast(5)
                                endMinutes = (startMinutes + nextDuration).coerceAtMost(1440)
                                customDurationInput = if (nextDuration !in listOf(10, 20, 30, 40, 60)) nextDuration.toString() else ""
                            },
                            enabled = canDecrease,
                            shape = RoundedCornerShape(10.dp),
                            color = if (canDecrease) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("duration_minus_5_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Decrease duration by 5 minutes",
                                    tint = if (canDecrease) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                        Surface(
                            onClick = {
                                val nextDuration = (durationMinutes + 5).coerceAtMost(1440 - startMinutes).coerceAtLeast(5)
                                endMinutes = (startMinutes + nextDuration).coerceAtMost(1440)
                                customDurationInput = if (nextDuration !in listOf(10, 20, 30, 40, 60)) nextDuration.toString() else ""
                            },
                            enabled = canIncrease,
                            shape = RoundedCornerShape(10.dp),
                            color = if (canIncrease) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("duration_plus_5_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = "Increase duration by 5 minutes",
                                    tint = if (canIncrease) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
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
                    val quickDurations = listOf(10, 20, 30, 40, 60)
                    quickDurations.forEach { mins ->
                        FilterChip(
                            selected = durationMinutes == mins,
                            onClick = {
                                endMinutes = (startMinutes + mins).coerceAtMost(1440)
                                customDurationInput = ""
                            },
                            label = { Text(DateTimeUtils.formatDuration(mins)) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customDurationInput,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(4)
                            customDurationInput = digits
                            val parsed = digits.toIntOrNull()
                            if (parsed != null && parsed >= 1) {
                                val maxAllowed = (1440 - startMinutes).coerceAtLeast(1)
                                endMinutes = (startMinutes + parsed.coerceIn(1, maxAllowed)).coerceAtMost(1440)
                            }
                        },
                        label = { Text("Custom minutes") },
                        placeholder = { Text("e.g., 45") },
                        suffix = { Text("min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("block_custom_duration_input")
                    )
                    FilledTonalButton(
                        onClick = {
                            val parsed = customDurationInput.toIntOrNull()
                            if (parsed != null && parsed >= 1) {
                                val maxAllowed = (1440 - startMinutes).coerceAtLeast(1)
                                val clamped = parsed.coerceIn(1, maxAllowed)
                                endMinutes = (startMinutes + clamped).coerceAtMost(1440)
                                customDurationInput = clamped.toString()
                            }
                            focusManager.clearFocus()
                        },
                        enabled = (customDurationInput.toIntOrNull() ?: 0) >= 1,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("block_custom_duration_apply_button")
                    ) {
                        Text("Set")
                    }
                }
            }

            // Tag / Category Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.field_tag),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tags.forEach { tag ->
                        val tagColor = parseHexColor(tag.colorHex)
                        val selected = selectedTagId == tag.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedTagId = tag.id
                                if (initialBlock == null) {
                                    selectedColorHex = tag.colorHex
                                    selectedEmoji = tag.emoji
                                }
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(tagColor)
                                )
                            },
                            label = { Text("${tag.emoji} ${tag.name}") }
                        )
                    }
                }
            }

            // Emoji & Color Pickers
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.field_icon),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CuratedEmojis.forEach { emoji ->
                        val isSelected = selectedEmoji == emoji
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedEmoji = emoji }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.field_color),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CuratedColorHexes.forEach { hex ->
                        val swatchColor = parseHexColor(hex)
                        val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (isSelected) 3.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { selectedColorHex = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected color",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Repeat Rule Section
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.field_repeat),
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RepeatType.entries.forEach { rule ->
                        FilterChip(
                            selected = repeatType == rule,
                            onClick = { repeatType = rule },
                            label = { Text(rule.label) }
                        )
                    }
                }

                // Anchor / Event date stepper
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (repeatType == RepeatType.ONE_TIME) "Event Date" else "Starts From Date",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = DateTimeUtils.formatFullDate(anchorDateKey),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row {
                            IconButton(onClick = {
                                anchorDateKey = DateTimeUtils.addDays(anchorDateKey, -1)
                            }) {
                                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous day")
                            }
                            IconButton(onClick = {
                                anchorDateKey = DateTimeUtils.addDays(anchorDateKey, 1)
                            }) {
                                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next day")
                            }
                        }
                    }
                }

                if (repeatType == RepeatType.WEEKLY) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        (1..7).forEach { isoDay ->
                            val isSelected = weeklyDays.contains(isoDay)
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable {
                                        weeklyDays = if (isSelected && weeklyDays.size > 1) {
                                            weeklyDays - isoDay
                                        } else {
                                            weeklyDays + isoDay
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = DateTimeUtils.weekdayInitial(isoDay),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (repeatType == RepeatType.CUSTOM_INTERVAL) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Repeat every $intervalDays day${if (intervalDays == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { if (intervalDays > 1) intervalDays-- }) {
                                    Icon(Icons.Default.Remove, contentDescription = "Decrease interval")
                                }
                                Text(
                                    text = "$intervalDays",
                                    style = MonoTimeStyle,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(onClick = { if (intervalDays < 60) intervalDays++ }) {
                                    Icon(Icons.Default.Add, contentDescription = "Increase interval")
                                }
                            }
                        }
                    }
                }
            }

            // Notifications, Pre-Alarms & Voice Alerts Section
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.field_alerts),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { reminderEnabled = it },
                        modifier = Modifier.testTag("reminder_switch")
                    )
                }

                if (reminderEnabled) {
                    Text(
                        text = stringResource(R.string.pre_alarm_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0, 5, 10, 15, 30).forEach { mins ->
                            FilterChip(
                                selected = preAlarmMinutes == mins,
                                onClick = { preAlarmMinutes = mins },
                                label = {
                                    Text(if (mins == 0) "At start only" else "${mins}m before")
                                }
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = alertSound,
                            onClick = { alertSound = !alertSound },
                            leadingIcon = {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(stringResource(R.string.alert_sound)) }
                        )
                        FilterChip(
                            selected = alertVoice,
                            onClick = { alertVoice = !alertVoice },
                            leadingIcon = {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(stringResource(R.string.alert_voice)) }
                        )
                        FilterChip(
                            selected = alertVibrate,
                            onClick = { alertVibrate = !alertVibrate },
                            leadingIcon = {
                                Icon(Icons.Default.Vibration, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(stringResource(R.string.alert_vibrate)) }
                        )
                        FilterChip(
                            selected = alertNotification,
                            onClick = { alertNotification = !alertNotification },
                            leadingIcon = {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(stringResource(R.string.alert_notification)) }
                        )
                    }

                    // Per-block Custom Tone Picker
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Custom Block Tone (Optional)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = customToneTitle.ifBlank { "Use global alarm tone" },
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
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear custom tone", modifier = Modifier.size(18.dp))
                                }
                            }
                            TextButton(
                                onClick = { tonePickerLauncher.launch(arrayOf("audio/*")) },
                                modifier = Modifier.testTag("block_pick_custom_tone_button")
                            ) {
                                Text(if (customToneUri.isBlank()) "Pick File" else "Change")
                            }
                        }
                    }

                    if (alertVoice) {
                        OutlinedTextField(
                            value = customVoiceMessage,
                            onValueChange = { customVoiceMessage = it },
                            label = { Text("Custom Voice Message (Optional)") },
                            placeholder = { Text("Custom announcement") },
                            trailingIcon = if (customVoiceMessage.isNotBlank()) {
                                {
                                    IconButton(onClick = { customVoiceMessage = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear custom voice message")
                                    }
                                }
                            } else null,
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("block_custom_voice_message_input")
                        )
                    }
                }
            }

            // Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.field_notes)) },
                placeholder = { Text(stringResource(R.string.field_notes_placeholder)) },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("block_notes_input")
            )

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (initialBlock != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(initialBlock) },
                        modifier = Modifier.testTag("delete_block_button")
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete block",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = {
                        if (title.isBlank()) {
                            titleError = true
                            return@Button
                        }
                        val validEnd = if (endMinutes <= startMinutes) {
                            (startMinutes + 30).coerceAtMost(1440)
                        } else {
                            endMinutes.coerceAtMost(1440)
                        }
                        val block = TimeBlockEntity(
                            id = initialBlock?.id ?: UUID.randomUUID().toString(),
                            title = title.trim(),
                            startMinutes = startMinutes,
                            endMinutes = validEnd,
                            tagId = selectedTagId,
                            emoji = selectedEmoji,
                            colorHex = selectedColorHex,
                            notes = notes.trim(),
                            repeatType = repeatType.name,
                            dateKey = anchorDateKey,
                            weeklyDaysCsv = weeklyDays.sorted().joinToString(","),
                            intervalDays = intervalDays,
                            reminderEnabled = reminderEnabled,
                            preAlarmMinutes = preAlarmMinutes,
                            alertSound = alertSound,
                            alertVibrate = alertVibrate,
                            alertNotification = alertNotification,
                            alertVoice = alertVoice,
                            customToneUri = customToneUri,
                            customToneTitle = customToneTitle,
                            customVoiceMessage = customVoiceMessage.trim(),
                            sourceTemplateId = initialBlock?.sourceTemplateId,
                            createdAt = initialBlock?.createdAt ?: System.currentTimeMillis()
                        )
                        onSave(block)
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("save_block_button")
                ) {
                    Text(stringResource(R.string.save_block))
                }
            }
        }
    }

    if (showStartPicker) {
        CadenceTimePickerDialog(
            initialMinutes = startMinutes,
            is24Hour = use24HourFormat,
            title = "Select Start Time",
            onDismiss = { showStartPicker = false },
            onConfirm = { newStart ->
                val oldDuration = (endMinutes - startMinutes).coerceAtLeast(1)
                startMinutes = newStart.coerceIn(0, 1439)
                endMinutes = (startMinutes + oldDuration).coerceAtMost(1440)
                showStartPicker = false
            }
        )
    }

    if (showEndPicker) {
        CadenceTimePickerDialog(
            initialMinutes = endMinutes.coerceAtMost(1439),
            is24Hour = use24HourFormat,
            title = "Select End Time",
            onDismiss = { showEndPicker = false },
            onConfirm = { newEnd ->
                endMinutes = newEnd.coerceIn(startMinutes + 1, 1440)
                val updatedDur = (endMinutes - startMinutes).coerceAtLeast(1)
                customDurationInput = if (updatedDur !in listOf(10, 20, 30, 40, 60)) updatedDur.toString() else ""
                showEndPicker = false
            }
        )
    }
}

@Composable
private fun TimeSelectorCard(
    label: String,
    timeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Default.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = timeText,
                    style = MonoTimeStyle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
