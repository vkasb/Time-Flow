package com.example.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CuratedEmojis
import com.example.data.DayTemplateUiModel
import com.example.data.TagEntity
import com.example.data.TemplateBlockDto
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.DateTimeUtils

private data class DraftTemplateBlock(
    val key: Int,
    val title: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val tagId: String,
    val emoji: String,
    val colorHex: String,
    val reminderEnabled: Boolean = true,
    val alertVoice: Boolean = true
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CustomTemplateEditorDialog(
    initialTemplate: DayTemplateUiModel?,
    tags: List<TagEntity>,
    defaultPreAlarmMinutes: Int,
    use24HourFormat: Boolean,
    onDismiss: () -> Unit,
    onSave: (existingId: String?, name: String, description: String, emoji: String, blocks: List<TemplateBlockDto>) -> Unit
) {
    val fallbackTag = tags.firstOrNull()
    var name by remember { mutableStateOf(initialTemplate?.entity?.name ?: "") }
    var description by remember { mutableStateOf(initialTemplate?.entity?.description ?: "") }
    var emoji by remember { mutableStateOf(initialTemplate?.entity?.emoji ?: "📋") }
    var nextKey by remember { mutableIntStateOf(100) }

    val draftBlocks = remember {
        mutableStateListOf<DraftTemplateBlock>().apply {
            val existing = initialTemplate?.blocks.orEmpty()
            if (existing.isNotEmpty()) {
                existing.forEachIndexed { idx, dto ->
                    add(
                        DraftTemplateBlock(
                            key = idx + 1,
                            title = dto.title,
                            startMinutes = dto.startMinutes,
                            endMinutes = dto.endMinutes,
                            tagId = dto.tagId,
                            emoji = dto.emoji,
                            colorHex = dto.colorHex,
                            reminderEnabled = dto.reminderEnabled,
                            alertVoice = dto.alertVoice
                        )
                    )
                }
            } else {
                add(
                    DraftTemplateBlock(
                        key = 1,
                        title = "Morning Focus",
                        startMinutes = 8 * 60,
                        endMinutes = 9 * 60,
                        tagId = fallbackTag?.id ?: "tag_study",
                        emoji = fallbackTag?.emoji ?: "🎯",
                        colorHex = fallbackTag?.colorHex ?: "#D94E28"
                    )
                )
            }
        }
    }

    // Time picker request: Pair(blockIndex, isStart)
    var timePickerTarget by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }

    val validBlocks = draftBlocks.filter { it.title.isNotBlank() && it.endMinutes > it.startMinutes }
    val canSave = name.isNotBlank() && validBlocks.isNotEmpty()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .testTag("custom_template_editor_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 720.dp)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialTemplate == null) "Create Day Template" else "Edit Day Template",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Template Name") },
                        placeholder = { Text("e.g., College Routine, Exam Day") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_template_name_input")
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CuratedEmojis.take(14).forEach { e ->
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

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Template Blocks (${draftBlocks.size})",
                            style = MaterialTheme.typography.titleSmall
                        )
                        OutlinedButton(
                            onClick = {
                                val lastEnd = draftBlocks.maxOfOrNull { it.endMinutes } ?: (8 * 60)
                                val start = lastEnd.coerceAtMost(23 * 60)
                                val end = (start + 60).coerceAtMost(1440)
                                nextKey += 1
                                draftBlocks.add(
                                    DraftTemplateBlock(
                                        key = nextKey,
                                        title = "",
                                        startMinutes = start,
                                        endMinutes = end,
                                        tagId = fallbackTag?.id ?: "tag_study",
                                        emoji = fallbackTag?.emoji ?: "⏰",
                                        colorHex = fallbackTag?.colorHex ?: "#0F766E"
                                    )
                                )
                            },
                            modifier = Modifier.testTag("add_template_block_row")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Block")
                        }
                    }

                    draftBlocks.forEachIndexed { idx, item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = item.title,
                                        onValueChange = { t ->
                                            draftBlocks[idx] = item.copy(title = t)
                                        },
                                        label = { Text("Block ${idx + 1} Title") },
                                        placeholder = { Text("e.g., Deep Work, Workout") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (draftBlocks.size > 1) {
                                        IconButton(onClick = { draftBlocks.removeAt(idx) }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Remove block",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { timePickerTarget = idx to true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            DateTimeUtils.formatMinutesOfDay(item.startMinutes, use24HourFormat),
                                            style = MonoTimeStyle
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { timePickerTarget = idx to false },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            DateTimeUtils.formatMinutesOfDay(item.endMinutes, use24HourFormat),
                                            style = MonoTimeStyle
                                        )
                                    }
                                }

                                if (tags.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        tags.forEach { tag ->
                                            FilterChip(
                                                selected = item.tagId == tag.id,
                                                onClick = {
                                                    draftBlocks[idx] = item.copy(
                                                        tagId = tag.id,
                                                        emoji = tag.emoji,
                                                        colorHex = tag.colorHex
                                                    )
                                                },
                                                leadingIcon = {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(parseHexColor(tag.colorHex))
                                                    )
                                                },
                                                label = { Text("${tag.emoji} ${tag.name}", style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Alert", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        Switch(
                                            checked = item.reminderEnabled,
                                            onCheckedChange = { draftBlocks[idx] = item.copy(reminderEnabled = it) }
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Voice", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        Switch(
                                            checked = item.alertVoice,
                                            onCheckedChange = { draftBlocks[idx] = item.copy(alertVoice = it) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val dtos = validBlocks.map { b ->
                                TemplateBlockDto(
                                    title = b.title.trim(),
                                    startMinutes = b.startMinutes,
                                    endMinutes = b.endMinutes,
                                    tagId = b.tagId,
                                    emoji = b.emoji,
                                    colorHex = b.colorHex,
                                    reminderEnabled = b.reminderEnabled,
                                    preAlarmMinutes = defaultPreAlarmMinutes,
                                    alertSound = b.reminderEnabled,
                                    alertVibrate = b.reminderEnabled,
                                    alertNotification = b.reminderEnabled,
                                    alertVoice = b.alertVoice && b.reminderEnabled
                                )
                            }
                            onSave(initialTemplate?.entity?.id, name, description, emoji, dtos)
                            onDismiss()
                        },
                        enabled = canSave,
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("save_custom_template_button")
                    ) {
                        Text("Save Template")
                    }
                }
            }
        }
    }

    timePickerTarget?.let { (idx, isStart) ->
        val current = draftBlocks.getOrNull(idx) ?: return@let
        val initialMins = if (isStart) current.startMinutes else current.endMinutes
        val state = rememberTimePickerState(
            initialHour = (initialMins / 60).coerceIn(0, 23),
            initialMinute = (initialMins % 60).coerceIn(0, 59),
            is24Hour = use24HourFormat
        )
        AlertDialog(
            onDismissRequest = { timePickerTarget = null },
            title = { Text(if (isStart) "Block Start Time" else "Block End Time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = state.hour * 60 + state.minute
                        if (isStart) {
                            val dur = (current.endMinutes - current.startMinutes).coerceAtLeast(30)
                            val newEnd = (picked + dur).coerceAtMost(1440)
                            draftBlocks[idx] = current.copy(startMinutes = picked, endMinutes = newEnd)
                        } else {
                            val clampedEnd = picked.coerceAtLeast((current.startMinutes + 15).coerceAtMost(1440))
                            draftBlocks[idx] = current.copy(endMinutes = clampedEnd)
                        }
                        timePickerTarget = null
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { timePickerTarget = null }) { Text("Cancel") }
            }
        )
    }
}
