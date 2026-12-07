package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CuratedEmojis
import com.example.data.DayTemplateUiModel
import com.example.data.TemplateBlockDto
import com.example.ui.components.CadenceScreenTopBar
import com.example.ui.components.CadenceTopActionButton
import com.example.ui.components.EmptyStateShowcaseCard
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.DateTimeUtils
import com.example.viewmodel.CadenceUiState

@Composable
fun TemplatesScreen(
    uiState: CadenceUiState,
    activeTemplateId: String?,
    editingBlockIndex: Int?,
    onSelectTemplate: (String?) -> Unit,
    onChangeEditingBlockIndex: (Int?) -> Unit,
    showCreateCustomDialog: Boolean,
    onOpenCreateCustomDialog: () -> Unit,
    onDismissCreateCustomDialog: () -> Unit,
    onSaveCurrentDay: (name: String, desc: String, emoji: String) -> Unit,
    onCreateTemplate: (name: String, desc: String, emoji: String) -> String,
    onSaveCustomTemplate: (existingId: String?, name: String, desc: String, emoji: String, blocks: List<TemplateBlockDto>) -> Unit,
    onApplyToDate: (DayTemplateUiModel, String, Boolean) -> Unit,
    onApplyToWeekdays: (DayTemplateUiModel, Set<Int>, String) -> Unit,
    onSyncToSchedule: (DayTemplateUiModel) -> Unit,
    onDeleteTemplate: (DayTemplateUiModel) -> Unit,
    onSwitchToTimeline: () -> Unit,
    onOpenLedger: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var templateToApply by remember { mutableStateOf<DayTemplateUiModel?>(null) }
    var templateToDelete by remember { mutableStateOf<DayTemplateUiModel?>(null) }
    var overflowExpanded by remember { mutableStateOf(false) }

    val activeTemplate = remember(uiState.templates, activeTemplateId) {
        activeTemplateId?.let { id -> uiState.templates.firstOrNull { it.entity.id == id } }
    }

    if (activeTemplate != null && editingBlockIndex != null) {
        val editingIndex = editingBlockIndex
        val rawBlock = activeTemplate.blocks.getOrNull(editingIndex)
        val isFillingEmptySlot = rawBlock?.isEmptyTime() == true
        val existingBlock = if (isFillingEmptySlot) null else rawBlock
        val suggestedStart = if (isFillingEmptySlot && rawBlock != null) {
            rawBlock.startMinutes
        } else {
            val lastEnd = activeTemplate.blocks.filter { !it.isEmptyTime() }.maxOfOrNull { it.endMinutes }
            if (lastEnd != null && lastEnd < 23 * 60) lastEnd else 9 * 60
        }
        val suggestedEnd = if (isFillingEmptySlot && rawBlock != null) {
            rawBlock.endMinutes.coerceAtLeast(suggestedStart + 5)
        } else {
            (suggestedStart + 40).coerceAtMost(1440)
        }

        TemplateBlockEditorScreen(
            templateName = activeTemplate.entity.name,
            initialBlock = existingBlock,
            defaultStartMinutes = suggestedStart,
            defaultEndMinutes = suggestedEnd,
            defaultPreAlarmMinutes = uiState.preferences.globalPreAlarmMinutes,
            tags = uiState.tags,
            use24h = uiState.preferences.use24HourFormat,
            onClose = { onChangeEditingBlockIndex(null) },
            onSave = { updatedDto ->
                val mutable = activeTemplate.blocks.filter { !it.isEmptyTime() }.toMutableList()
                if (existingBlock != null && editingIndex in activeTemplate.blocks.indices) {
                    val nonEmptyIndex = activeTemplate.blocks.take(editingIndex).count { !it.isEmptyTime() }
                    if (nonEmptyIndex in mutable.indices) {
                        mutable[nonEmptyIndex] = updatedDto
                    } else {
                        mutable.add(updatedDto)
                    }
                } else {
                    mutable.add(updatedDto)
                }
                val sorted = mutable.sortedWith(compareBy<TemplateBlockDto> { it.startMinutes }.thenBy { it.endMinutes })
                onSaveCustomTemplate(
                    activeTemplate.entity.id,
                    activeTemplate.entity.name,
                    activeTemplate.entity.description,
                    activeTemplate.entity.emoji,
                    sorted
                )
                onChangeEditingBlockIndex(null)
            },
            onDelete = if (existingBlock != null) {
                {
                    val mutable = activeTemplate.blocks.filter { !it.isEmptyTime() }.toMutableList()
                    val nonEmptyIndex = activeTemplate.blocks.take(editingIndex).count { !it.isEmptyTime() }
                    if (nonEmptyIndex in mutable.indices) {
                        mutable.removeAt(nonEmptyIndex)
                        onSaveCustomTemplate(
                            activeTemplate.entity.id,
                            activeTemplate.entity.name,
                            activeTemplate.entity.description,
                            activeTemplate.entity.emoji,
                            mutable
                        )
                    }
                    onChangeEditingBlockIndex(null)
                }
            } else null,
            modifier = modifier
        )
    } else if (activeTemplate != null) {
        val activeAppliedCount = remember(uiState.allBlocks, activeTemplate.entity.id) {
            uiState.allBlocks.count { it.sourceTemplateId == activeTemplate.entity.id }
        }
        TemplateDetailScreen(
            template = activeTemplate,
            tags = uiState.tags,
            use24h = uiState.preferences.use24HourFormat,
            onBack = {
                onChangeEditingBlockIndex(null)
                onSelectTemplate(null)
            },
            onOpenBlockAt = { idx -> onChangeEditingBlockIndex(idx) },
            onAddBlock = { onChangeEditingBlockIndex(-1) },
            onToggleBlockAlert = { idx ->
                val mutable = activeTemplate.blocks.toMutableList()
                val current = mutable.getOrNull(idx)
                if (current != null) {
                    val nextEnabled = !current.reminderEnabled
                    mutable[idx] = current.copy(
                        reminderEnabled = nextEnabled,
                        alertNotification = nextEnabled
                    )
                    onSaveCustomTemplate(
                        activeTemplate.entity.id,
                        activeTemplate.entity.name,
                        activeTemplate.entity.description,
                        activeTemplate.entity.emoji,
                        mutable
                    )
                }
            },
            onRenameTemplate = { newName, newDesc, newEmoji ->
                onSaveCustomTemplate(
                    activeTemplate.entity.id,
                    newName,
                    newDesc,
                    newEmoji,
                    activeTemplate.blocks
                )
            },
            onApplyTemplate = { templateToApply = activeTemplate },
            onSyncToSchedule = { onSyncToSchedule(activeTemplate) },
            appliedCount = activeAppliedCount,
            onDeleteTemplate = { templateToDelete = activeTemplate },
            modifier = modifier
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            CadenceScreenTopBar(
                title = "Templates",
                subtitle = if (uiState.templates.isEmpty()) {
                    "Reusable routine blueprints"
                } else {
                    "${uiState.templates.size} saved blueprints"
                },
                actions = {
                    CadenceTopActionButton(
                        icon = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Open Hisab Book",
                        onClick = onOpenLedger,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("templates_open_ledger_button")
                    )

                    Box {
                        CadenceTopActionButton(
                            icon = Icons.Default.MoreVert,
                            contentDescription = "Templates menu",
                            onClick = { overflowExpanded = true },
                            modifier = Modifier.testTag("templates_overflow_button")
                        )
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { overflowExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Create New Template") },
                                leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    onOpenCreateCustomDialog()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save Current Day as Template") },
                                enabled = uiState.selectedDayBlocks.isNotEmpty(),
                                leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    showSaveDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    overflowExpanded = false
                                    onOpenSettings()
                                }
                            )
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.templates.isEmpty()) {
                    item(key = "templates_empty") {
                        EmptyStateShowcaseCard(
                            icon = Icons.Default.Description,
                            title = "No Templates Created Yet",
                            description = "Tap + to create reusable routine templates. Deleting a template cleanly removes all schedule blocks applied from it."
                        ) {
                            Button(
                                onClick = onOpenCreateCustomDialog,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Create Template")
                            }
                        }
                    }
                } else {
                    items(
                        items = uiState.templates,
                        key = { it.entity.id }
                    ) { template ->
                        val appliedCount = remember(uiState.allBlocks, template.entity.id) {
                            uiState.allBlocks.count { it.sourceTemplateId == template.entity.id }
                        }
                        DayTemplateCard(
                            template = template,
                            appliedCount = appliedCount,
                            use24h = uiState.preferences.use24HourFormat,
                            onOpenDetail = {
                                onChangeEditingBlockIndex(null)
                                onSelectTemplate(template.entity.id)
                            },
                            onApply = { templateToApply = template },
                            onSync = { onSyncToSchedule(template) },
                            onDeleteRequest = { templateToDelete = template }
                        )
                    }
                }
            }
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
        TemplateMetaDialog(
            isCreate = true,
            onDismiss = onDismissCreateCustomDialog,
            onConfirm = { name, desc, emoji ->
                val newId = onCreateTemplate(name, desc, emoji)
                onChangeEditingBlockIndex(null)
                onSelectTemplate(newId)
                onDismissCreateCustomDialog()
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
                onChangeEditingBlockIndex(null)
                onSelectTemplate(null)
                onSwitchToTimeline()
            },
            onApplyWeekdays = { weekdays, startDate ->
                onApplyToWeekdays(tpl, weekdays, startDate)
                templateToApply = null
                onChangeEditingBlockIndex(null)
                onSelectTemplate(null)
                onSwitchToTimeline()
            }
        )
    }

    templateToDelete?.let { tpl ->
        val linkedCount = uiState.allBlocks.count { it.sourceTemplateId == tpl.entity.id }
        AlertDialog(
            onDismissRequest = { templateToDelete = null },
            title = { Text("Delete \"${tpl.entity.name}\"?") },
            text = {
                Text(
                    if (linkedCount > 0) {
                        "Deleting this template will also permanently delete all $linkedCount block(s) and alerts applied from it across the Schedule and Statistics."
                    } else {
                        "This template will be permanently deleted."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTemplate(tpl)
                        if (activeTemplateId == tpl.entity.id) {
                            onChangeEditingBlockIndex(null)
                            onSelectTemplate(null)
                        }
                        templateToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("confirm_delete_template_button")
                ) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { templateToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun DayTemplateCard(
    template: DayTemplateUiModel,
    appliedCount: Int,
    use24h: Boolean,
    onOpenDetail: () -> Unit,
    onApply: () -> Unit,
    onSync: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val firstAccent = parseHexColor(
        template.blocks.firstOrNull { !it.isEmptyTime() }?.colorHex ?: "",
        MaterialTheme.colorScheme.primary
    )

    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("template_card_${template.entity.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = firstAccent.copy(alpha = 0.14f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = template.entity.emoji, fontSize = 22.sp)
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = template.entity.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${template.activeBlocksCount} blocks · ${DateTimeUtils.formatDuration(template.totalMinutes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (appliedCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "$appliedCount active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("template_menu_${template.entity.id}")
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Template options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Apply Template") },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = {
                                menuExpanded = false
                                onApply()
                            }
                        )
                        if (appliedCount > 0) {
                            DropdownMenuItem(
                                text = { Text("Sync Edits to Schedule ($appliedCount)") },
                                leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onSync()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Edit Blocks") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenDetail()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Template", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onDeleteRequest()
                            }
                        )
                    }
                }
            }

            // 24h mini visual timeline ribbon inside subtle pill container
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    drawRoundRect(
                        color = trackColor,
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    template.blocks.filter { !it.isEmptyTime() }.forEach { b ->
                        val leftX = (b.startMinutes / 1440f) * size.width
                        val widthPx = ((b.endMinutes - b.startMinutes) / 1440f * size.width).coerceAtLeast(4f)
                        drawRoundRect(
                            color = parseHexColor(b.colorHex),
                            topLeft = Offset(leftX, 0f),
                            size = Size(widthPx, size.height),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = { expanded = !expanded },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text(if (expanded) "Hide Blocks" else "Quick Preview", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Button(
                    onClick = onApply,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("apply_template_button_${template.entity.id}")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.apply_template), style = MaterialTheme.typography.labelLarge)
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    template.blocks.forEach { b ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 11.dp, vertical = 8.dp),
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
                                Text(
                                    text = "${b.emoji} ${b.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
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
                    placeholder = { Text("e.g., Weekday Study, School Routine") },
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

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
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
                                text = DateTimeUtils.formatShortDateWithYear(targetDateKey),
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
                            text = "Replace previous blocks from this template on this date",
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
                Text("Apply (${template.activeBlocksCount} blocks)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
