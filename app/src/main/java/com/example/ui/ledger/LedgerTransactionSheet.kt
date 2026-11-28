package com.example.ui.ledger

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.LedgerLineItemDto
import com.example.data.LedgerTransactionEntity
import com.example.data.LedgerTransactionUiModel
import com.example.data.LedgerTxType
import com.example.data.PartyLedgerSummary
import com.example.ui.theme.MonoTimeStyle
import com.example.util.CurrencyUtils
import com.example.util.DateTimeUtils

private data class EditableItemRow(
    val id: Int,
    val name: String = "",
    val qtyText: String = "1",
    val rateText: String = ""
) {
    fun toDtoOrNull(): LedgerLineItemDto? {
        val cleanName = name.trim()
        val q = qtyText.toDoubleOrNull() ?: 0.0
        val r = rateText.toDoubleOrNull() ?: 0.0
        if (cleanName.isEmpty() || q <= 0.0 || r < 0.0) return null
        return LedgerLineItemDto(name = cleanName, quantity = q, rate = r)
    }

    fun computedTotal(): Double {
        val q = qtyText.toDoubleOrNull() ?: 0.0
        val r = rateText.toDoubleOrNull() ?: 0.0
        return (q * r).coerceAtLeast(0.0)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LedgerTransactionSheet(
    initialTx: LedgerTransactionUiModel?,
    parties: List<PartyLedgerSummary>,
    preselectedPartyId: String?,
    initialAmount: Double? = null,
    initialType: LedgerTxType = LedgerTxType.GAVE,
    initialTitle: String = "",
    use24HourFormat: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        partyId: String,
        type: LedgerTxType,
        amount: Double,
        title: String,
        notes: String,
        dateKey: String,
        timeMinutes: Int,
        items: List<LedgerLineItemDto>,
        createdAt: Long?
    ) -> Unit,
    onDelete: ((LedgerTransactionEntity) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedPartyId by remember(preselectedPartyId, initialTx, parties) {
        mutableStateOf(
            initialTx?.entity?.partyId
                ?: preselectedPartyId
                ?: parties.firstOrNull()?.party?.id
                ?: ""
        )
    }
    var txType by remember {
        mutableStateOf(initialTx?.entity?.parsedType() ?: initialType)
    }
    var amountText by remember {
        mutableStateOf(
            when {
                initialTx != null -> CurrencyUtils.formatPlainNumber(initialTx.entity.amount)
                initialAmount != null && initialAmount > 0.0 -> CurrencyUtils.formatPlainNumber(initialAmount)
                else -> ""
            }
        )
    }
    var title by remember { mutableStateOf(initialTx?.entity?.title ?: initialTitle) }
    var notes by remember { mutableStateOf(initialTx?.entity?.notes ?: "") }
    var dateKey by remember { mutableStateOf(initialTx?.entity?.dateKey ?: DateTimeUtils.todayDateKey()) }
    var timeMinutes by remember {
        mutableIntStateOf(initialTx?.entity?.timeMinutes ?: DateTimeUtils.currentMinutesOfDay())
    }
    var showTimePicker by remember { mutableStateOf(false) }

    val initialItems = initialTx?.items.orEmpty()
    var showItemsSection by remember { mutableStateOf(initialItems.isNotEmpty()) }
    var nextRowId by remember { mutableIntStateOf(initialItems.size + 1) }
    val itemRows = remember {
        mutableStateListOf<EditableItemRow>().apply {
            if (initialItems.isNotEmpty()) {
                initialItems.forEachIndexed { idx, dto ->
                    add(
                        EditableItemRow(
                            id = idx + 1,
                            name = dto.name,
                            qtyText = CurrencyUtils.formatPlainNumber(dto.quantity),
                            rateText = CurrencyUtils.formatPlainNumber(dto.rate)
                        )
                    )
                }
            } else {
                add(EditableItemRow(id = 1))
            }
        }
    }

    val itemsTotal = itemRows.sumOf { it.computedTotal() }
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val canSave = selectedPartyId.isNotBlank() && parsedAmount > 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialTx == null) "New Hisab Entry" else "Edit Hisab Entry",
                    style = MaterialTheme.typography.headlineMedium
                )
                if (initialTx != null && onDelete != null) {
                    IconButton(
                        onClick = { onDelete(initialTx.entity) },
                        modifier = Modifier.testTag("tx_sheet_delete_button")
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete entry",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Party Picker (if opened from global action or multiple parties)
            if (parties.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Party / Person", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        parties.forEach { summary ->
                            val isSelected = summary.party.id == selectedPartyId
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedPartyId = summary.party.id },
                                label = { Text(summary.party.name, fontWeight = FontWeight.Bold) },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = "Please add a Party/Customer first before recording an entry.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            // Gave vs Got Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val isGave = txType == LedgerTxType.GAVE
                Surface(
                    onClick = { txType = LedgerTxType.GAVE },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isGave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("tx_type_gave")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.ArrowUpward,
                            contentDescription = null,
                            tint = if (isGave) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "You Gave (Diya)",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isGave) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val isGot = txType == LedgerTxType.GOT
                Surface(
                    onClick = { txType = LedgerTxType.GOT },
                    shape = RoundedCornerShape(16.dp),
                    color = if (isGot) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("tx_type_got")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.ArrowDownward,
                            contentDescription = null,
                            tint = if (isGot) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "You Got (Liya)",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isGot) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Amount Input
            OutlinedTextField(
                value = amountText,
                onValueChange = { raw ->
                    val filtered = raw.filter { it.isDigit() || it == '.' }
                    if (filtered.count { it == '.' } <= 1) amountText = filtered
                },
                label = { Text("Amount (₹)") },
                placeholder = { Text("0.00") },
                prefix = { Text("₹ ", fontWeight = FontWeight.Bold) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_amount_input")
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title / Purpose (Optional)") },
                placeholder = { Text("e.g., Ration Bill, Cash Udhar, Advance") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_title_input")
            )

            // Date & Time Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1.3f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { dateKey = DateTimeUtils.addDays(dateKey, -1) }) {
                            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous day")
                        }
                        Text(
                            text = DateTimeUtils.formatDateHeader(dateKey),
                            style = MaterialTheme.typography.labelLarge
                        )
                        IconButton(onClick = { dateKey = DateTimeUtils.addDays(dateKey, 1) }) {
                            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next day")
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showTimePicker = true },
                    modifier = Modifier
                        .weight(0.9f)
                        .height(52.dp)
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = DateTimeUtils.formatMinutesOfDay(timeMinutes, use24HourFormat),
                        style = MonoTimeStyle
                    )
                }
            }

            // Optional Itemized Breakdown Toggle
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "Itemized Bill (Optional)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Add or remove individual items if needed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = showItemsSection,
                            onCheckedChange = { showItemsSection = it },
                            modifier = Modifier.testTag("toggle_items_switch")
                        )
                    }

                    if (showItemsSection) {
                        HorizontalDivider()
                        itemRows.forEachIndexed { index, row ->
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = row.name,
                                        onValueChange = { newName ->
                                            itemRows[index] = row.copy(name = newName)
                                        },
                                        label = { Text("Item ${index + 1}") },
                                        placeholder = { Text("Item name") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (itemRows.size > 1) {
                                                itemRows.removeAt(index)
                                            } else {
                                                itemRows[0] = EditableItemRow(id = row.id)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Remove item",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = row.qtyText,
                                        onValueChange = { q ->
                                            val f = q.filter { it.isDigit() || it == '.' }
                                            if (f.count { it == '.' } <= 1) {
                                                itemRows[index] = row.copy(qtyText = f)
                                            }
                                        },
                                        label = { Text("Qty") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    OutlinedTextField(
                                        value = row.rateText,
                                        onValueChange = { r ->
                                            val f = r.filter { it.isDigit() || it == '.' }
                                            if (f.count { it == '.' } <= 1) {
                                                itemRows[index] = row.copy(rateText = f)
                                            }
                                        },
                                        label = { Text("Rate ₹") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1.1f)
                                    )
                                    Text(
                                        text = CurrencyUtils.formatRupees(row.computedTotal()),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    nextRowId += 1
                                    itemRows.add(EditableItemRow(id = nextRowId))
                                },
                                modifier = Modifier.testTag("add_item_row_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Item")
                            }

                            if (itemsTotal > 0.0) {
                                Button(
                                    onClick = {
                                        amountText = CurrencyUtils.formatPlainNumber(itemsTotal)
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors()
                                ) {
                                    Text("Use ${CurrencyUtils.formatRupees(itemsTotal)}")
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes / Details") },
                placeholder = { Text("Payment mode, reference, or remarks...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val finalItems = if (showItemsSection) {
                            itemRows.mapNotNull { it.toDtoOrNull() }
                        } else emptyList()
                        onSave(
                            initialTx?.entity?.id,
                            selectedPartyId,
                            txType,
                            parsedAmount,
                            title,
                            notes,
                            dateKey,
                            timeMinutes,
                            finalItems,
                            initialTx?.entity?.createdAt
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("save_tx_button")
                ) {
                    Text(if (initialTx == null) "Save Entry" else "Update Entry")
                }
            }
        }
    }

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = (timeMinutes / 60).coerceIn(0, 23),
            initialMinute = (timeMinutes % 60).coerceIn(0, 59),
            is24Hour = use24HourFormat
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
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
