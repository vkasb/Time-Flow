package com.example.ui.ledger

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.LedgerPartyEntity
import com.example.data.LedgerReminderEntity
import com.example.data.PartyLedgerSummary
import com.example.ui.theme.MonoTimeStyle
import com.example.util.CurrencyUtils
import com.example.util.DateTimeUtils
import com.example.util.WhatsAppHelper
import com.example.viewmodel.LedgerUiState

@Composable
fun LedgerRemindersScreen(
    uiState: LedgerUiState,
    onOpenNewReminder: () -> Unit,
    onEditReminder: (LedgerReminderEntity) -> Unit,
    onToggleCompleted: (LedgerReminderEntity) -> Unit,
    onSnoozeOneDay: (LedgerReminderEntity) -> Unit,
    onDeleteReminder: (LedgerReminderEntity) -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pending = remember(uiState.reminders) { uiState.reminders.filter { !it.isCompleted } }
    val completed = remember(uiState.reminders) { uiState.reminders.filter { it.isCompleted } }
    var pendingDelete by remember { mutableStateOf<LedgerReminderEntity?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "rem_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "UDHAR FOLLOW-UP",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Payment Reminders",
                        style = MaterialTheme.typography.displayMedium
                    )
                }
                Button(
                    onClick = onOpenNewReminder,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_reminder_button")
                ) {
                    Icon(Icons.Default.AddAlert, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add")
                }
            }
        }

        if (pending.isEmpty() && completed.isEmpty()) {
            item(key = "rem_empty") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("No Payment Reminders", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "Set custom reminders with title, description, amount, and voice alerts so you never forget to collect or pay back Udhar.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onOpenNewReminder,
                            modifier = Modifier.height(50.dp)
                        ) {
                            Icon(Icons.Default.AddAlert, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Create First Reminder")
                        }
                    }
                }
            }
        }

        if (pending.isNotEmpty()) {
            item(key = "pending_label") {
                Text(
                    text = "PENDING (${pending.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(pending, key = { it.id }) { rem ->
                ReminderCard(
                    reminder = rem,
                    use24h = uiState.preferences.use24HourFormat,
                    onToggleComplete = { onToggleCompleted(rem) },
                    onSnooze = { onSnoozeOneDay(rem) },
                    onWhatsApp = {
                        val msg = WhatsAppHelper.buildReminderMessage(
                            partyName = rem.partyName,
                            title = rem.title,
                            amount = rem.amount,
                            description = rem.description
                        )
                        val ok = WhatsAppHelper.openWhatsAppOrShare(context, rem.partyPhone, msg)
                        if (!ok) onFeedback("Could not open WhatsApp or share")
                    },
                    onEdit = { onEditReminder(rem) },
                    onDelete = { pendingDelete = rem }
                )
            }
        }

        if (completed.isNotEmpty()) {
            item(key = "completed_label") {
                Text(
                    text = "COMPLETED (${completed.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(completed, key = { it.id }) { rem ->
                ReminderCard(
                    reminder = rem,
                    use24h = uiState.preferences.use24HourFormat,
                    onToggleComplete = { onToggleCompleted(rem) },
                    onSnooze = { onSnoozeOneDay(rem) },
                    onWhatsApp = {
                        val msg = WhatsAppHelper.buildReminderMessage(
                            partyName = rem.partyName,
                            title = rem.title,
                            amount = rem.amount,
                            description = rem.description
                        )
                        WhatsAppHelper.openWhatsAppOrShare(context, rem.partyPhone, msg)
                    },
                    onEdit = { onEditReminder(rem) },
                    onDelete = { pendingDelete = rem }
                )
            }
        }
    }

    pendingDelete?.let { rem ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Reminder?") },
            text = { Text("Remove \"${rem.title}\"?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteReminder(rem)
                        pendingDelete = null
                    }
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ReminderCard(
    reminder: LedgerReminderEntity,
    use24h: Boolean,
    onToggleComplete: () -> Unit,
    onSnooze: () -> Unit,
    onWhatsApp: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (reminder.isCompleted) {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (reminder.isCompleted) 0.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reminder_card_${reminder.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onToggleComplete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (reminder.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        contentDescription = if (reminder.isCompleted) "Mark pending" else "Mark completed",
                        tint = if (reminder.isCompleted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reminder.title,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    )
                    if (reminder.partyName.isNotBlank()) {
                        Text(
                            text = listOf(reminder.partyName, reminder.partyPhone).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (reminder.amount > 0.01) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = CurrencyUtils.formatRupees(reminder.amount),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (reminder.description.isNotBlank()) {
                Text(
                    text = reminder.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${DateTimeUtils.formatDateHeader(reminder.dateKey)} · ${DateTimeUtils.formatMinutesOfDay(reminder.timeMinutes, use24h)}",
                    style = MonoTimeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (reminder.alertEnabled) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = "Alert enabled",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (reminder.alertVoice) {
                        Icon(
                            Icons.Default.RecordVoiceOver,
                            contentDescription = "Voice announcement enabled",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onWhatsApp) {
                    Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("WhatsApp")
                }
                if (!reminder.isCompleted) {
                    TextButton(onClick = onSnooze) {
                        Icon(Icons.Default.Snooze, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+1 Day")
                    }
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit reminder")
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete reminder", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReminderEditorDialog(
    initialReminder: LedgerReminderEntity?,
    preselectedParty: LedgerPartyEntity?,
    parties: List<PartyLedgerSummary>,
    use24HourFormat: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        partyId: String,
        partyName: String,
        partyPhone: String,
        title: String,
        description: String,
        amount: Double,
        dateKey: String,
        timeMinutes: Int,
        alertEnabled: Boolean,
        alertVoice: Boolean
    ) -> Unit
) {
    var selectedPartyId by remember {
        mutableStateOf(initialReminder?.partyId ?: preselectedParty?.id ?: "")
    }
    var partyName by remember {
        mutableStateOf(initialReminder?.partyName ?: preselectedParty?.name ?: "")
    }
    var partyPhone by remember {
        mutableStateOf(initialReminder?.partyPhone ?: preselectedParty?.phone ?: "")
    }
    var title by remember {
        mutableStateOf(
            initialReminder?.title ?: preselectedParty?.let { "Collect Udhar from ${it.name}" } ?: ""
        )
    }
    var description by remember { mutableStateOf(initialReminder?.description ?: "") }
    var amountText by remember {
        mutableStateOf(
            if (initialReminder != null && initialReminder.amount > 0.0) {
                CurrencyUtils.formatPlainNumber(initialReminder.amount)
            } else ""
        )
    }
    var dateKey by remember { mutableStateOf(initialReminder?.dateKey ?: DateTimeUtils.todayDateKey()) }
    var timeMinutes by remember {
        mutableIntStateOf(
            initialReminder?.timeMinutes ?: ((DateTimeUtils.currentMinutesOfDay() + 30).coerceAtMost(1435))
        )
    }
    var alertEnabled by remember { mutableStateOf(initialReminder?.alertEnabled ?: true) }
    var alertVoice by remember { mutableStateOf(initialReminder?.alertVoice ?: true) }
    var showTimePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialReminder == null) "New Payment Reminder" else "Edit Reminder") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (parties.isNotEmpty()) {
                    Text("Link Party (Optional)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedPartyId.isEmpty(),
                            onClick = {
                                selectedPartyId = ""
                                partyName = ""
                                partyPhone = ""
                            },
                            label = { Text("Custom") }
                        )
                        parties.forEach { summary ->
                            FilterChip(
                                selected = selectedPartyId == summary.party.id,
                                onClick = {
                                    selectedPartyId = summary.party.id
                                    partyName = summary.party.name
                                    partyPhone = summary.party.phone
                                    if (title.isBlank()) {
                                        title = "Payment follow-up: ${summary.party.name}"
                                    }
                                },
                                label = { Text(summary.party.name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Reminder Title") },
                    placeholder = { Text("e.g., Collect ₹2,000 from Ramesh") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reminder_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description / Note") },
                    placeholder = { Text("Reason, shop bill #, promise date...") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reminder_desc_input")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val f = raw.filter { it.isDigit() || it == '.' }
                        if (f.count { it == '.' } <= 1) amountText = f
                    },
                    label = { Text("Amount ₹ (Optional)") },
                    prefix = { Text("₹ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedPartyId.isEmpty()) {
                    OutlinedTextField(
                        value = partyPhone,
                        onValueChange = { raw -> partyPhone = raw.filter { it.isDigit() || it == '+' } },
                        label = { Text("WhatsApp Phone (Optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Date Stepper & Time Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = { dateKey = DateTimeUtils.addDays(dateKey, -1) }) {
                                Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous day")
                            }
                            Text(
                                text = DateTimeUtils.formatDateHeader(dateKey),
                                style = MaterialTheme.typography.labelMedium
                            )
                            IconButton(onClick = { dateKey = DateTimeUtils.addDays(dateKey, 1) }) {
                                Icon(Icons.Outlined.ChevronRight, contentDescription = "Next day")
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(DateTimeUtils.formatMinutesOfDay(timeMinutes, use24HourFormat))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Alarm & Notification", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = alertEnabled, onCheckedChange = { alertEnabled = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Voice Announcement (TTS)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = alertVoice, onCheckedChange = { alertVoice = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initialReminder?.id,
                        selectedPartyId,
                        partyName,
                        partyPhone,
                        title,
                        description,
                        amountText.toDoubleOrNull() ?: 0.0,
                        dateKey,
                        timeMinutes,
                        alertEnabled,
                        alertVoice
                    )
                    onDismiss()
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("save_reminder_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = (timeMinutes / 60).coerceIn(0, 23),
            initialMinute = (timeMinutes % 60).coerceIn(0, 59),
            is24Hour = use24HourFormat
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Reminder Time") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(
                    onClick = {
                        timeMinutes = state.hour * 60 + state.minute
                        showTimePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }
}
