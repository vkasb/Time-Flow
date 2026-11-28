package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CuratedEmojis
import com.example.data.DayTemplateUiModel
import com.example.data.TemplateBlockDto
import com.example.ui.components.CustomTemplateEditorDialog
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.DateTimeUtils
import com.example.viewmodel.CadenceUiState

@Composable
fun TemplatesScreen(
    uiState: CadenceUiState,
    onSaveCurrentDay: (name: String, desc: String, emoji: String) -> Unit,
    onSaveCustomTemplate: (existingId: String?, name: String, desc: String, emoji: String, blocks: List<TemplateBlockDto>) -> Unit,
    onApplyToDate: (DayTemplateUiModel, String, Boolean) -> Unit,
    onApplyToWeekdays: (DayTemplateUiModel, Set<Int>, String) -> Unit,
    onDeleteTemplate: (DayTemplateUiModel) -> Unit,
    onSwitchToTimeline: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var showCreateCustomDialog by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<DayTemplateUiModel?>(null) }
    var templateToApply by remember { mutableStateOf<DayTemplateUiModel?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "templates_header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "BLUEPRINTS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.templates_title),
                    style = MaterialTheme.typography.displayMedium
                )
                Text(
                    text = stringResource(R.string.templates_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Hero Card with Save Current Day CTA
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Image(
                            painter = painterResource(id = R.drawable.img_routine_hero),
                            contentDescription = "Routine blueprints banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(118.dp)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column {
                                Text(
                                    text = DateTimeUtils.formatDateHeader(uiState.selectedDateKey),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${uiState.selectedDayBlocks.size} blocks · ${DateTimeUtils.formatDuration(uiState.selectedDayScheduledMinutes)}",
                                    style = MonoTimeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        editingTemplate = null
                                        showCreateCustomDialog = true
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("templates_create_custom_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Create Template", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = { showSaveDialog = true },
                                    enabled = uiState.selectedDayBlocks.isNotEmpty(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("templates_save_current_day_button")
                                ) {
                                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.save_current_day), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        items(
            items = uiState.templates,
            key = { it.entity.id }
        ) { template ->
            DayTemplateCard(
                template = template,
                use24h = uiState.preferences.use24HourFormat,
                onApply = { templateToApply = template },
                onEdit = {
                    editingTemplate = template
                    showCreateCustomDialog = true
                },
                onDelete = { onDeleteTemplate(template) }
            )
        }
    }

    if (showSaveDialog) {
        SaveTemplateDialog(
            blockCount = uiState.selectedDayBlocks.size,
            onDismiss = { showSaveDialog = false },
            onSave = { name, desc, emoji ->
                onSaveCurrentDay(name, desc, emoji)
                showSaveDialog = false
            }
        )
    }

    if (showCreateCustomDialog) {
        CustomTemplateEditorDialog(
            initialTemplate = editingTemplate,
            tags = uiState.tags,
            defaultPreAlarmMinutes = uiState.preferences.globalPreAlarmMinutes,
            use24HourFormat = uiState.preferences.use24HourFormat,
            onDismiss = {
                showCreateCustomDialog = false
                editingTemplate = null
            },
            onSave = { existingId, name, desc, emoji, blocks ->
                onSaveCustomTemplate(existingId, name, desc, emoji, blocks)
            }
        )
    }

    templateToApply?.let { tpl ->
        ApplyTemplateDialog(
            template = tpl,
            defaultDateKey = uiState.selectedDateKey,
            onDismiss = { templateToApply = null },
            onApplyDate = { dateKey, replaceExisting ->
                onApplyToDate(tpl, dateKey, replaceExisting)
                templateToApply = null
                onSwitchToTimeline()
            },
            onApplyWeekdays = { weekdays, startDate ->
                onApplyToWeekdays(tpl, weekdays, startDate)
                templateToApply = null
                onSwitchToTimeline()
            }
        )
    }
}

@Composable
private fun DayTemplateCard(
    template: DayTemplateUiModel,
    use24h: Boolean,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("template_card_${template.entity.id}")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = template.entity.emoji, fontSize = 24.sp)
                        }
                    }
                    Column {
                        Text(
                            text = template.entity.name,
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${template.blocks.size} blocks · ${DateTimeUtils.formatDuration(template.totalMinutes)}",
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit template",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete template",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (template.entity.description.isNotBlank()) {
                Text(
                    text = template.entity.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 24h mini visual timeline ribbon
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
            ) {
                drawRoundRect(
                    color = trackColor,
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
                template.blocks.forEach { b ->
                    val leftX = (b.startMinutes / 1440f) * size.width
                    val widthPx = ((b.endMinutes - b.startMinutes) / 1440f * size.width).coerceAtLeast(4f)
                    drawRoundRect(
                        color = parseHexColor(b.colorHex),
                        topLeft = Offset(leftX, 0f),
                        size = Size(widthPx, size.height),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }
            }

            // Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Hide Blocks" else "Preview Blocks")
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Button(
                    onClick = onApply,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("apply_template_button_${template.entity.id}")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.apply_template))
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    template.blocks.forEach { b ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(b.colorHex))
                                )
                                Text(text = "${b.emoji} ${b.title}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            }
                            Text(
                                text = "${DateTimeUtils.formatMinutesOfDay(b.startMinutes, use24h)}–${DateTimeUtils.formatMinutesOfDay(b.endMinutes, use24h)}",
                                style = MonoTimeStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SaveTemplateDialog(
    blockCount: Int,
    onDismiss: () -> Unit,
    onSave: (name: String, desc: String, emoji: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("📋") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Day as Template") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Saves all $blockCount blocks on the selected date as a reusable blueprint.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template Name") },
                    placeholder = { Text("e.g., Weekday Study, Exam Prep") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_name_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Short Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CuratedEmojis.take(12).forEach { e ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (emoji == e) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { emoji = e }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = e, fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name, desc, emoji) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_save_template_button")
            ) {
                Text("Save Template")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun ApplyTemplateDialog(
    template: DayTemplateUiModel,
    defaultDateKey: String,
    onDismiss: () -> Unit,
    onApplyDate: (dateKey: String, replaceExisting: Boolean) -> Unit,
    onApplyWeekdays: (weekdays: Set<Int>, startDateKey: String) -> Unit
) {
    var applyToWeekdaysMode by remember { mutableStateOf(false) }
    var targetDateKey by remember { mutableStateOf(defaultDateKey) }
    var replaceExisting by remember { mutableStateOf(false) }
    var selectedWeekdays by remember { mutableStateOf(setOf(1, 2, 3, 4, 5)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
        title = { Text("Apply \"${template.entity.name}\"") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !applyToWeekdaysMode,
                        onClick = { applyToWeekdaysMode = false },
                        label = { Text(stringResource(R.string.apply_mode_single)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = applyToWeekdaysMode,
                        onClick = { applyToWeekdaysMode = true },
                        label = { Text(stringResource(R.string.apply_mode_weekdays)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Target / Start Date Stepper
                Surface(
                    shape = RoundedCornerShape(12.dp),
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
                                text = if (applyToWeekdaysMode) "Effective Starting" else "Target Date",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = DateTimeUtils.formatDateHeader(targetDateKey),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row {
                            IconButton(onClick = { targetDateKey = DateTimeUtils.addDays(targetDateKey, -1) }) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous day")
                            }
                            IconButton(onClick = { targetDateKey = DateTimeUtils.addDays(targetDateKey, 1) }) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "Next day")
                            }
                        }
                    }
                }

                if (!applyToWeekdaysMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { replaceExisting = !replaceExisting },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = replaceExisting, onCheckedChange = { replaceExisting = it })
                        Text(
                            text = "Replace existing one-time blocks on this date",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    Text(
                        text = "Select weekdays (adds Weekly recurring blocks):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        (1..7).forEach { iso ->
                            val selected = selectedWeekdays.contains(iso)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable {
                                        selectedWeekdays = if (selected && selectedWeekdays.size > 1) {
                                            selectedWeekdays - iso
                                        } else {
                                            selectedWeekdays + iso
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = DateTimeUtils.weekdayInitial(iso),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (applyToWeekdaysMode) {
                        onApplyWeekdays(selectedWeekdays, targetDateKey)
                    } else {
                        onApplyDate(targetDateKey, replaceExisting)
                    }
                },
                modifier = Modifier.testTag("confirm_apply_template_button")
            ) {
                Text("Apply (${template.blocks.size} blocks)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
