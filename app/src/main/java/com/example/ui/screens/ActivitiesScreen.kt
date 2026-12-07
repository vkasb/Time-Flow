package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CuratedEmojis
import com.example.data.TagEntity
import com.example.ui.components.CadenceScreenTopBar
import com.example.ui.components.CadenceTopActionButton
import com.example.ui.components.EmptyStateShowcaseCard
import com.example.ui.theme.CuratedColorHexes
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.CadenceUiState

@Composable
fun ActivitiesScreen(
    uiState: CadenceUiState,
    showNewTagDialog: Boolean,
    onDismissNewTagDialog: () -> Unit,
    onStartBlockForTag: (TagEntity) -> Unit,
    onSaveTag: (id: String?, name: String, emoji: String, colorHex: String) -> Unit,
    onDeleteTag: (TagEntity) -> Unit,
    onOpenLedger: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var overflowExpanded by remember { mutableStateOf(false) }
    var editingTag by remember { mutableStateOf<TagEntity?>(null) }

    val filteredTags = remember(uiState.tags, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) uiState.tags
        else uiState.tags.filter { it.name.lowercase().contains(q) }
    }

    val blockCountByTag = remember(uiState.allBlocks) {
        uiState.allBlocks.groupingBy { it.tagId }.eachCount()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CadenceScreenTopBar(
            title = "Activities",
            subtitle = "${uiState.tags.size} categories · Tap to edit, ▶ to schedule",
            actions = {
                CadenceTopActionButton(
                    icon = if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = "Search activities",
                    onClick = {
                        searchOpen = !searchOpen
                        if (!searchOpen) searchQuery = ""
                    },
                    tint = if (searchOpen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    containerColor = if (searchOpen) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier.testTag("activities_search_button")
                )

                CadenceTopActionButton(
                    icon = Icons.Default.AccountBalanceWallet,
                    contentDescription = "Open Hisab Book",
                    onClick = onOpenLedger,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("activities_open_ledger_button")
                )

                Box {
                    CadenceTopActionButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        onClick = { overflowExpanded = true },
                        modifier = Modifier.testTag("activities_overflow_button")
                    )
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { overflowExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Hisab Ledger Book") },
                            leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null) },
                            onClick = {
                                overflowExpanded = false
                                onOpenLedger()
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

        AnimatedVisibility(visible = searchOpen) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search activities...") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("activities_search_input")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            if (filteredTags.isEmpty()) {
                item(key = "activities_empty") {
                    EmptyStateShowcaseCard(
                        icon = Icons.Default.LocalOffer,
                        title = "No Matching Activities",
                        description = "Try clearing your search or tap + to add a new activity category."
                    )
                }
            } else {
                items(filteredTags, key = { it.id }) { tag ->
                    val pillColor = parseHexColor(tag.colorHex, MaterialTheme.colorScheme.primary)
                    val usageCount = blockCountByTag[tag.id] ?: 0
                    ElevatedCard(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("activity_row_${tag.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = pillColor,
                                    shadowElevation = 1.dp,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clip(RoundedCornerShape(50))
                                        .clickable { editingTag = tag }
                                        .testTag("activity_pill_${tag.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.22f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(text = tag.emoji, fontSize = 15.sp)
                                        }
                                        Text(
                                            text = tag.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Text(
                                    text = if (usageCount > 0) "$usageCount blocks" else "Edit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }

                            Spacer(Modifier.width(10.dp))

                            FilledTonalIconButton(
                                onClick = { onStartBlockForTag(tag) },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = pillColor.copy(alpha = 0.14f),
                                    contentColor = pillColor
                                ),
                                modifier = Modifier
                                    .size(46.dp)
                                    .testTag("activity_play_${tag.id}")
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "Schedule or start ${tag.name}",
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewTagDialog || editingTag != null) {
        ActivityTagEditorDialog(
            initialTag = editingTag,
            canDelete = editingTag != null && uiState.tags.size > 1,
            onDismiss = {
                onDismissNewTagDialog()
                editingTag = null
            },
            onSave = { name, emoji, colorHex ->
                onSaveTag(editingTag?.id, name, emoji, colorHex)
                onDismissNewTagDialog()
                editingTag = null
            },
            onDelete = editingTag?.let { tagToDelete ->
                {
                    onDeleteTag(tagToDelete)
                    editingTag = null
                }
            }
        )
    }
}

@Composable
fun ActivityTagEditorDialog(
    initialTag: TagEntity?,
    canDelete: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (name: String, emoji: String, colorHex: String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember { mutableStateOf(initialTag?.name ?: "") }
    var emoji by remember { mutableStateOf(initialTag?.emoji ?: "🎯") }
    var colorHex by remember { mutableStateOf(initialTag?.colorHex ?: CuratedColorHexes.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialTag == null) "New Activity" else "Edit Activity") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Activity Name") },
                    placeholder = { Text("e.g., Study, Exercise, Reading") },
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
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { emoji = e }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = e, fontSize = 19.sp)
                            }
                        }
                    }
                }
                Text("Pill Color", style = MaterialTheme.typography.labelLarge)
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
                                .size(36.dp)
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
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
                if (canDelete && onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete Activity", color = MaterialTheme.colorScheme.error)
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
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}
