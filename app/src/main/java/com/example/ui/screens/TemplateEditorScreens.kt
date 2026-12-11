package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Subject
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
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
import com.example.data.DayTemplateUiModel
import com.example.data.TagEntity
import com.example.data.TemplateBlockDto
import com.example.ui.components.CadenceScreenTopBar
import com.example.ui.components.CadenceTimePickerDialog
import com.example.ui.components.CadenceTopActionButton
import com.example.ui.components.EmptyStateShowcaseCard
import com.example.ui.components.TimelineNodeColumn
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.theme.parseHexColor
import com.example.util.AlertEngine
import com.example.util.DateTimeUtils

/**
 * Full-screen Template Detail timeline view with native Material 3 rail and elevated cards.
 */
@Composable
fun TemplateDetailScreen(
    template: DayTemplateUiModel,
    tags: List<TagEntity>,
    use24h: Boolean,
    onBack: () -> Unit,
    onOpenBlockAt: (index: Int) -> Unit,
    onAddBlock: () -> Unit,
    onToggleBlockAlert: (index: Int) -> Unit,
    onRenameTemplate: (name: String, desc: String, emoji: String) -> Unit,
    onApplyTemplate: () -> Unit,
    onSyncToSchedule: () -> Unit,
    appliedCount: Int,
    onDeleteTemplate: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val tagsById = remember(tags) { tags.associateBy { it.id } }
    val sortedBlocksWithIndex = remember(template.blocks) {
        template.blocks.mapIndexed { idx, dto -> idx to dto }
            .sortedWith(compareBy<Pair<Int, TemplateBlockDto>> { it.second.startMinutes }.thenBy { it.second.endMinutes })
    }
    var menuExpanded by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CadenceScreenTopBar(
            title = "${template.entity.emoji} ${template.entity.name}",
            subtitle = "${template.activeBlocksCount} blocks · ${DateTimeUtils.formatDuration(template.totalMinutes)}",
            onTitleClick = { showRenameDialog = true },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("template_detail_back_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to templates",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            actions = {
                if (appliedCount > 0) {
                    FilledTonalButton(
                        onClick = onSyncToSchedule,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("template_detail_sync_button")
                    ) {
                        Icon(
                            Icons.Default.Sync,
                            contentDescription = "Sync changes to schedule",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Sync", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Box {
                    CadenceTopActionButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = "Template actions",
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("template_detail_menu_button")
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Apply Template") },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            onClick = {
                                menuExpanded = false
                                onApplyTemplate()
                            }
                        )
                        if (appliedCount > 0) {
                            DropdownMenuItem(
                                text = { Text("Sync Edits to Schedule ($appliedCount)") },
                                leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onSyncToSchedule()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Rename / Edit Info") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                showRenameDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Template", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onDeleteTemplate()
                            }
                        )
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 14.dp, top = 12.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (sortedBlocksWithIndex.isEmpty()) {
                item(key = "tpl_empty_blocks") {
                    EmptyStateShowcaseCard(
                        icon = Icons.Default.Description,
                        title = "No Blocks in \"${template.entity.name}\"",
                        description = null
                    ) {
                        Button(
                            onClick = onAddBlock,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add First Block")
                        }
                    }
                }
            } else {
                val lastIdx = sortedBlocksWithIndex.lastIndex
                itemsIndexed(
                    items = sortedBlocksWithIndex,
                    key = { pos, pair -> "${pair.first}_${pair.second.startMinutes}_${pair.second.title}_$pos" }
                ) { listIndex, (originalIndex, dto) ->
                    val isEmptySlot = dto.isEmptyTime()
                    val tag = tagsById[dto.tagId]
                    val pillColor = parseHexColor(tag?.colorHex ?: dto.colorHex, MaterialTheme.colorScheme.primary)
                    val pillEmoji = tag?.emoji ?: dto.emoji
                    val pillLabel = tag?.name ?: dto.title
                    val durationMins = (dto.endMinutes - dto.startMinutes).coerceAtLeast(1)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier
                                .width(58.dp)
                                .padding(top = 10.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = DateTimeUtils.formatMinutesOfDay(dto.startMinutes, use24h).lowercase(),
                                style = MonoTimeStyle.copy(fontSize = 11.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = DateTimeUtils.formatMinutesOfDay(dto.endMinutes, use24h).lowercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                maxLines = 1
                            )
                        }

                        TimelineNodeColumn(
                            nodeColor = pillColor,
                            isSoftGap = isEmptySlot,
                            isFirst = listIndex == 0,
                            isLast = listIndex == lastIdx
                        )

                        if (isEmptySlot) {
                            Surface(
                                onClick = { onOpenBlockAt(originalIndex) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("template_empty_block_card_$originalIndex")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(text = "⏳", fontSize = 15.sp)
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "Empty Time",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = DateTimeUtils.formatDuration(durationMins),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = "+ Fill",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            ElevatedCard(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.elevatedCardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                                ),
                                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onOpenBlockAt(originalIndex) }
                                    .testTag("template_block_card_$originalIndex")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.5.dp)
                                            .fillMaxHeight()
                                            .background(pillColor)
                                    )

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 13.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = pillColor
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(text = pillEmoji, fontSize = 13.sp)
                                                    Text(
                                                        text = pillLabel,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            IconButton(
                                                onClick = { onToggleBlockAlert(originalIndex) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (dto.reminderEnabled) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff,
                                                    contentDescription = if (dto.reminderEnabled) "Alert active" else "Alert muted",
                                                    tint = if (dto.reminderEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        if (dto.title.isNotBlank()) {
                                            Text(
                                                text = dto.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow
                                            ) {
                                                Text(
                                                    text = DateTimeUtils.formatDuration(durationMins),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (dto.customToneTitle.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                                ) {
                                                    Text(
                                                        text = "♪ ${dto.customToneTitle}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
            }
        }
    }

    if (showRenameDialog) {
        TemplateMetaDialog(
            initialName = template.entity.name,
            initialDescription = template.entity.description,
            initialEmoji = template.entity.emoji,
            isCreate = false,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName, newDesc, newEmoji ->
                onRenameTemplate(newName, newDesc, newEmoji)
                showRenameDialog = false
            }
        )
    }
}

/**
 * Full-screen Template Block Editor ("Edit block" / "New block") using cohesive M3 tonal surfaces.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TemplateBlockEditorScreen(
    templateName: String,
    initialBlock: TemplateBlockDto?,
    defaultStartMinutes: Int,
    defaultEndMinutes: Int,
    defaultPreAlarmMinutes: Int,
    tags: List<TagEntity>,
    use24h: Boolean,
    onClose: () -> Unit,
    onSave: (TemplateBlockDto) -> Unit,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    val fallbackTag = tags.firstOrNull()
    var selectedTagId by remember {
        mutableStateOf(initialBlock?.tagId ?: fallbackTag?.id ?: "tag_study")
    }
    var showActivityPicker by remember { mutableStateOf(initialBlock == null) }

    val activeTag = tags.firstOrNull { it.id == selectedTagId } ?: fallbackTag
    val pillColor = parseHexColor(
        activeTag?.colorHex ?: initialBlock?.colorHex ?: "#1D4ED8",
        MaterialTheme.colorScheme.primary
    )
    val pillEmoji = activeTag?.emoji ?: initialBlock?.emoji ?: "⏰"
    val pillLabel = activeTag?.name ?: "Select Activity"

    var startMinutes by remember {
        mutableIntStateOf((initialBlock?.startMinutes ?: defaultStartMinutes).coerceIn(0, 1439))
    }
    var endMinutes by remember {
        mutableIntStateOf(
            (initialBlock?.endMinutes ?: defaultEndMinutes).coerceIn(startMinutes + 1, 1440)
        )
    }
    var title by remember { mutableStateOf(initialBlock?.title ?: "") }
    var notes by remember { mutableStateOf(initialBlock?.notes ?: "") }
    var reminderEnabled by remember { mutableStateOf(initialBlock?.reminderEnabled ?: true) }
    var preAlarmMinutes by remember {
        mutableIntStateOf(initialBlock?.preAlarmMinutes ?: defaultPreAlarmMinutes)
    }
    var alertSound by remember { mutableStateOf(initialBlock?.alertSound ?: true) }
    var alertVibrate by remember { mutableStateOf(initialBlock?.alertVibrate ?: true) }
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
    var showDurationChips by remember { mutableStateOf(true) }
    var showNotificationOptions by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val durationMinutes = (endMinutes - startMinutes).coerceAtLeast(1)
    var customDurationInput by remember {
        val initDur = ((initialBlock?.endMinutes ?: defaultEndMinutes) - (initialBlock?.startMinutes ?: defaultStartMinutes)).coerceAtLeast(1)
        mutableStateOf(if (initDur !in listOf(10, 20, 30, 40, 60)) initDur.toString() else "")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CadenceScreenTopBar(
            title = if (initialBlock == null) "New block" else "Edit block",
            subtitle = templateName,
            navigationIcon = {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("tpl_block_close_button")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel", tint = MaterialTheme.colorScheme.onSurface)
                }
            },
            actions = {
                if (initialBlock != null && onDelete != null) {
                    CadenceTopActionButton(
                        icon = Icons.Default.Delete,
                        contentDescription = "Delete block",
                        onClick = onDelete,
                        tint = MaterialTheme.colorScheme.secondary,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.testTag("tpl_block_delete_button")
                    )
                }
                CadenceTopActionButton(
                    icon = Icons.Default.Check,
                    contentDescription = "Save block",
                    onClick = {
                        val resolvedTitle = title.trim().ifBlank { pillLabel }
                        val resolvedEnd = if (endMinutes <= startMinutes) {
                            (startMinutes + 30).coerceAtMost(1440)
                        } else {
                            endMinutes.coerceAtMost(1440)
                        }
                        onSave(
                            TemplateBlockDto(
                                title = resolvedTitle,
                                startMinutes = startMinutes,
                                endMinutes = resolvedEnd,
                                tagId = activeTag?.id ?: selectedTagId,
                                emoji = pillEmoji,
                                colorHex = activeTag?.colorHex ?: initialBlock?.colorHex ?: "#1D4ED8",
                                notes = notes.trim(),
                                reminderEnabled = reminderEnabled,
                                preAlarmMinutes = preAlarmMinutes,
                                alertSound = alertSound && reminderEnabled,
                                alertVibrate = alertVibrate && reminderEnabled,
                                alertNotification = reminderEnabled,
                                alertVoice = alertVoice && reminderEnabled,
                                customToneUri = customToneUri,
                                customToneTitle = customToneTitle,
                                customVoiceMessage = customVoiceMessage.trim()
                            )
                        )
                    },
                    tint = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("tpl_block_save_button")
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section 1: Template & Activity
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = templateName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Outlined.LocalOffer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .size(20.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = pillColor,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { showActivityPicker = !showActivityPicker }
                                    .testTag("tpl_block_selected_activity")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(text = pillEmoji, fontSize = 15.sp)
                                    Text(
                                        text = pillLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Change activity",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(visible = showActivityPicker) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    tags.forEach { tag ->
                                        val selected = tag.id == selectedTagId
                                        val tColor = parseHexColor(tag.colorHex)
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                selectedTagId = tag.id
                                                showActivityPicker = false
                                            },
                                            leadingIcon = {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(tColor)
                                                )
                                            },
                                            label = { Text("${tag.emoji} ${tag.name}") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Timing & Duration
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EditorValueCard(
                                label = "Start",
                                value = DateTimeUtils.formatMinutesOfDay(startMinutes, use24h).lowercase(),
                                onClick = { showStartPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tpl_block_start_card")
                            )
                            EditorValueCard(
                                label = "End",
                                value = DateTimeUtils.formatMinutesOfDay(endMinutes, use24h).lowercase(),
                                onClick = { showEndPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tpl_block_end_card")
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Outlined.HourglassEmpty,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(top = 14.dp)
                                .size(20.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                EditorValueCard(
                                    label = "Duration",
                                    value = if (durationMinutes >= 60) {
                                        DateTimeUtils.formatDuration(durationMinutes)
                                    } else {
                                        "$durationMinutes minutes"
                                    },
                                    onClick = { showDurationChips = !showDurationChips },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tpl_block_duration_card")
                                )

                                val canDec = durationMinutes > 5
                                val canInc = startMinutes + durationMinutes < 1440
                                Surface(
                                    onClick = {
                                        val nextDur = (durationMinutes - 5).coerceAtLeast(5)
                                        endMinutes = (startMinutes + nextDur).coerceAtMost(1440)
                                        customDurationInput = if (nextDur !in listOf(10, 20, 30, 40, 60)) nextDur.toString() else ""
                                    },
                                    enabled = canDec,
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (canDec) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("tpl_duration_minus_5_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Decrease duration by 5 minutes",
                                            tint = if (canDec) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        val nextDur = (durationMinutes + 5).coerceAtMost(1440 - startMinutes).coerceAtLeast(5)
                                        endMinutes = (startMinutes + nextDur).coerceAtMost(1440)
                                        customDurationInput = if (nextDur !in listOf(10, 20, 30, 40, 60)) nextDur.toString() else ""
                                    },
                                    enabled = canInc,
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (canInc) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("tpl_duration_plus_5_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowUp,
                                            contentDescription = "Increase duration by 5 minutes",
                                            tint = if (canInc) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = showDurationChips) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(10, 20, 30, 40, 60).forEach { mins ->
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
                                                .testTag("tpl_custom_duration_input")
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
                                                .testTag("tpl_custom_duration_apply_button")
                                        ) {
                                            Text("Set")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: Title & Notes
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Subject,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        EditorInputCard(
                            label = "Title (Optional)",
                            value = title,
                            onValueChange = { title = it },
                            placeholder = "e.g., Period 4, Lunch, Revision",
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tpl_block_title_input")
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Subject,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        EditorInputCard(
                            label = "Description (Optional)",
                            value = notes,
                            onValueChange = { notes = it },
                            placeholder = "Add notes or chapter details",
                            singleLine = false,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tpl_block_notes_input")
                        )
                    }
                }
            }

            // Section 4: Notifications
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Outlined.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "NOTIFICATIONS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )

                        if (reminderEnabled) {
                            Surface(
                                onClick = { reminderEnabled = false },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.testTag("tpl_block_active_notif_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = if (preAlarmMinutes <= 0) "At start" else "$preAlarmMinutes min before",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Disable notification",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = {
                                if (!reminderEnabled) {
                                    reminderEnabled = true
                                } else {
                                    showNotificationOptions = !showNotificationOptions
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.testTag("tpl_block_add_notif_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (!reminderEnabled) "Add notification" else "Customize alert",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        AnimatedVisibility(visible = reminderEnabled && showNotificationOptions) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Alert Lead Time",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(0, 5, 10, 15, 30).forEach { mins ->
                                            FilterChip(
                                                selected = preAlarmMinutes == mins,
                                                onClick = { preAlarmMinutes = mins },
                                                label = { Text(if (mins == 0) "At start" else "${mins}m before") }
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Sound / Tone File", style = MaterialTheme.typography.bodySmall)
                                        Switch(
                                            checked = alertSound,
                                            onCheckedChange = { alertSound = it }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Voice Announcement (TTS)", style = MaterialTheme.typography.bodySmall)
                                        Switch(
                                            checked = alertVoice,
                                            onCheckedChange = { alertVoice = it }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Vibrate", style = MaterialTheme.typography.bodySmall)
                                        Switch(checked = alertVibrate, onCheckedChange = { alertVibrate = it })
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                                                text = "Custom Tone File",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = customToneTitle.ifBlank { "Global alarm tone" },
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
                                                Icon(Icons.Default.Close, contentDescription = "Clear tone", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        TextButton(
                                            onClick = { tonePickerLauncher.launch(arrayOf("audio/*")) },
                                            modifier = Modifier.testTag("tpl_block_pick_tone_button")
                                        ) {
                                            Text(if (customToneUri.isBlank()) "Pick File" else "Change")
                                        }
                                    }
                                    if (alertVoice) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                                                .testTag("tpl_block_custom_voice_message_input")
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

    if (showStartPicker) {
        CadenceTimePickerDialog(
            initialMinutes = startMinutes,
            is24Hour = use24h,
            title = "Start Time",
            onDismiss = { showStartPicker = false },
            onConfirm = { pickedRaw ->
                val picked = pickedRaw.coerceIn(0, 1439)
                val oldDur = (endMinutes - startMinutes).coerceAtLeast(1)
                startMinutes = picked
                endMinutes = (picked + oldDur).coerceAtMost(1440)
                showStartPicker = false
            }
        )
    }

    if (showEndPicker) {
        CadenceTimePickerDialog(
            initialMinutes = endMinutes.coerceAtMost(1439),
            is24Hour = use24h,
            title = "End Time",
            onDismiss = { showEndPicker = false },
            onConfirm = { pickedRaw ->
                endMinutes = pickedRaw.coerceIn(startMinutes + 1, 1440)
                val updatedDur = (endMinutes - startMinutes).coerceAtLeast(1)
                customDurationInput = if (updatedDur !in listOf(10, 20, 30, 40, 60)) updatedDur.toString() else ""
                showEndPicker = false
            }
        )
    }
}

@Composable
private fun EditorValueCard(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun EditorInputCard(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box(modifier = Modifier.fillMaxWidth()) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    textStyle = MaterialTheme.typography.titleSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun TemplateMetaDialog(
    initialName: String = "",
    initialDescription: String = "",
    initialEmoji: String = "📋",
    isCreate: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, desc: String, emoji: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var desc by remember { mutableStateOf(initialDescription) }
    var emoji by remember { mutableStateOf(initialEmoji) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isCreate) "New Template" else "Edit Template Info") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template Name") },
                    placeholder = { Text("e.g., School Time Table Winter") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_meta_name_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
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
                onClick = { if (name.isNotBlank()) onConfirm(name.trim(), desc.trim(), emoji) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("template_meta_confirm_button")
            ) {
                Text(if (isCreate) "Create & Add Blocks" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
