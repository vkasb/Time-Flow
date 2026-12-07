package com.example.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LedgerPartyEntity
import com.example.data.LedgerTransactionEntity
import com.example.data.LedgerTransactionUiModel
import com.example.data.LedgerTxType
import com.example.data.PartyFilter
import com.example.data.PartyLedgerSummary
import com.example.ui.theme.MonoTimeStyle
import com.example.util.CurrencyUtils
import com.example.util.DateTimeUtils
import com.example.util.LedgerPdfGenerator
import com.example.util.WhatsAppHelper
import com.example.viewmodel.LedgerUiState
import kotlin.math.abs

@Composable
fun LedgerHomeScreen(
    uiState: LedgerUiState,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (PartyFilter) -> Unit,
    onSelectParty: (String?) -> Unit,
    onOpenNewPartyDialog: () -> Unit,
    onEditPartyDialog: (LedgerPartyEntity) -> Unit,
    onDeleteParty: (LedgerPartyEntity) -> Unit,
    onOpenNewTransaction: (partyId: String, type: LedgerTxType) -> Unit,
    onEditTransaction: (LedgerTransactionUiModel) -> Unit,
    onDeleteTransaction: (LedgerTransactionEntity) -> Unit,
    onOpenTransactionReceipt: (LedgerPartyEntity, LedgerTransactionUiModel) -> Unit,
    onOpenStatementReceipt: (PartyLedgerSummary) -> Unit,
    onOpenAddReminderForParty: (LedgerPartyEntity) -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedSummary = uiState.selectedPartySummary

    if (selectedSummary != null) {
        BackHandler { onSelectParty(null) }
        PartyLedgerDetailView(
            summary = selectedSummary,
            transactions = uiState.selectedPartyTransactions,
            use24h = uiState.preferences.use24HourFormat,
            onBack = { onSelectParty(null) },
            onEditParty = { onEditPartyDialog(selectedSummary.party) },
            onDeleteParty = { onDeleteParty(selectedSummary.party) },
            onOpenNewTransaction = { type -> onOpenNewTransaction(selectedSummary.party.id, type) },
            onEditTransaction = onEditTransaction,
            onDeleteTransaction = onDeleteTransaction,
            onOpenTransactionReceipt = { tx -> onOpenTransactionReceipt(selectedSummary.party, tx) },
            onOpenStatementReceipt = { onOpenStatementReceipt(selectedSummary) },
            onOpenAddReminder = { onOpenAddReminderForParty(selectedSummary.party) },
            onFeedback = onFeedback,
            modifier = modifier
        )
    } else {
        PartyDirectoryView(
            uiState = uiState,
            onSearchQueryChange = onSearchQueryChange,
            onFilterChange = onFilterChange,
            onSelectParty = onSelectParty,
            onOpenNewPartyDialog = onOpenNewPartyDialog,
            onFeedback = onFeedback,
            modifier = modifier
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartyDirectoryView(
    uiState: LedgerUiState,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (PartyFilter) -> Unit,
    onSelectParty: (String?) -> Unit,
    onOpenNewPartyDialog: () -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Overall Balance Hero Card
        item(key = "hero_summary") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "HISAB KHATA SUMMARY",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val net = uiState.netOverallBalance
                            val netLabel = when {
                                net > 0.01 -> "Net Lena Hai ${CurrencyUtils.formatRupees(net)}"
                                net < -0.01 -> "Net Dena Hai ${CurrencyUtils.formatRupees(abs(net))}"
                                else -> "All Settled (₹0)"
                            }
                            Text(
                                text = netLabel,
                                style = MaterialTheme.typography.headlineMedium,
                                color = when {
                                    net > 0.01 -> MaterialTheme.colorScheme.secondary
                                    net < -0.01 -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        Button(
                            onClick = onOpenNewPartyDialog,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_party_header_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Party")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "LENA HAI (RECEIVE)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = CurrencyUtils.formatRupees(uiState.totalToReceive),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "DENA HAI (PAY)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = CurrencyUtils.formatRupees(uiState.totalToPay),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Search & Filter
        item(key = "search_filter") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    placeholder = { Text("Search party name, phone, category...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_search_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PartyFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = uiState.partyFilter == filter,
                            onClick = { onFilterChange(filter) },
                            label = { Text(filter.label, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }
        }

        if (uiState.filteredParties.isEmpty()) {
            item(key = "empty_parties") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (uiState.parties.isEmpty()) "No Ledgers Yet" else "No Matching Parties",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = if (uiState.parties.isEmpty()) {
                                "Add customers, suppliers, or friends to track Udhar (Gave) and Jama (Got) with instant receipts and WhatsApp reminders."
                            } else {
                                "Try clearing your search or switching the filter chip above."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.parties.isEmpty()) {
                            Button(
                                onClick = onOpenNewPartyDialog,
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("empty_add_party_button")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Add First Party")
                            }
                        }
                    }
                }
            }
        } else {
            items(uiState.filteredParties, key = { it.party.id }) { summary ->
                val party = summary.party
                val net = summary.netBalance
                Card(
                    onClick = { onSelectParty(party.id) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_card_${party.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        net > 0.01 -> MaterialTheme.colorScheme.secondaryContainer
                                        net < -0.01 -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = party.name.take(1).uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                color = when {
                                    net > 0.01 -> MaterialTheme.colorScheme.secondary
                                    net < -0.01 -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = party.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(party.category)
                                    if (party.phone.isNotBlank()) append(" · ${party.phone}")
                                    append(" · ${summary.transactionCount} entries")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = CurrencyUtils.formatRupees(abs(net)),
                                style = MaterialTheme.typography.titleMedium,
                                color = when {
                                    net > 0.01 -> MaterialTheme.colorScheme.secondary
                                    net < -0.01 -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = when {
                                    net > 0.01 -> "Lena Hai"
                                    net < -0.01 -> "Dena Hai"
                                    else -> "Settled"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = {
                                val msg = WhatsAppHelper.buildPartyBalanceMessage(party, net)
                                val ok = WhatsAppHelper.openWhatsAppOrShare(context, party.phone, msg)
                                if (!ok) onFeedback("Could not open WhatsApp or share")
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Chat,
                                contentDescription = "Send WhatsApp message",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartyLedgerDetailView(
    summary: PartyLedgerSummary,
    transactions: List<LedgerTransactionUiModel>,
    use24h: Boolean,
    onBack: () -> Unit,
    onEditParty: () -> Unit,
    onDeleteParty: () -> Unit,
    onOpenNewTransaction: (LedgerTxType) -> Unit,
    onEditTransaction: (LedgerTransactionUiModel) -> Unit,
    onDeleteTransaction: (LedgerTransactionEntity) -> Unit,
    onOpenTransactionReceipt: (LedgerTransactionUiModel) -> Unit,
    onOpenStatementReceipt: () -> Unit,
    onOpenAddReminder: () -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val party = summary.party
    val net = summary.netBalance
    var confirmDeleteParty by remember { mutableStateOf(false) }
    var pendingDeleteTx by remember { mutableStateOf<LedgerTransactionEntity?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "party_detail_header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("party_detail_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to parties")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = party.name,
                            style = MaterialTheme.typography.headlineMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOf(party.category, party.phone).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onEditParty, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit party")
                    }
                    IconButton(onClick = { confirmDeleteParty = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete party", tint = MaterialTheme.colorScheme.error)
                    }
                }

                // Balance Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = when {
                                        net > 0.01 -> "NET LENA HAI (TO RECEIVE)"
                                        net < -0.01 -> "NET DENA HAI (TO PAY)"
                                        else -> "SETTLED ACCOUNT"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = CurrencyUtils.formatRupees(abs(net)),
                                    style = MaterialTheme.typography.displayMedium,
                                    color = when {
                                        net > 0.01 -> MaterialTheme.colorScheme.secondary
                                        net < -0.01 -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Diya: ${CurrencyUtils.formatRupees(summary.totalGave)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Liya: ${CurrencyUtils.formatRupees(summary.totalGot)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Quick Actions: WhatsApp, PDF, Receipt, Reminder
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val msg = WhatsAppHelper.buildPartyBalanceMessage(party, net)
                                    val ok = WhatsAppHelper.openWhatsAppOrShare(context, party.phone, msg)
                                    if (!ok) onFeedback("Could not open WhatsApp")
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("party_whatsapp_button")
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WhatsApp", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    val ok = LedgerPdfGenerator.sharePartyStatementPdf(
                                        context = context,
                                        summary = summary,
                                        transactions = transactions,
                                        use24h = use24h
                                    )
                                    if (!ok) onFeedback("Could not generate PDF statement")
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("party_pdf_statement_button")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenStatementReceipt,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("party_statement_button")
                            ) {
                                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Receipt", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onOpenAddReminder,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("party_reminder_button")
                            ) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Remind", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Primary Gave / Got Entry Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onOpenNewTransaction(LedgerTxType.GAVE) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("detail_gave_button")
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("You Gave (Diya)")
                    }
                    Button(
                        onClick = { onOpenNewTransaction(LedgerTxType.GOT) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("detail_got_button")
                    ) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("You Got (Liya)")
                    }
                }
            }
        }

        if (transactions.isEmpty()) {
            item(key = "no_txs") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("No Entries Yet", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Tap 'You Gave (Diya)' or 'You Got (Liya)' above to record your first transaction with ${party.name}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(transactions, key = { it.entity.id }) { txModel ->
                val tx = txModel.entity
                val isGave = tx.parsedType() == LedgerTxType.GAVE
                Card(
                    onClick = { onEditTransaction(txModel) },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_card_${tx.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isGave) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = if (isGave) "YOU GAVE · DIYA" else "YOU GOT · LIYA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isGave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "${DateTimeUtils.formatDateHeader(tx.dateKey)} · ${DateTimeUtils.formatMinutesOfDay(tx.timeMinutes, use24h)}",
                                style = MonoTimeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.title.ifBlank { if (isGave) "Cash / Credit Given" else "Payment Received" },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (tx.notes.isNotBlank()) {
                                    Text(
                                        text = tx.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = CurrencyUtils.formatRupees(tx.amount),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = if (isGave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                )
                                val balText = when {
                                    txModel.runningBalanceAfter > 0.01 -> "Bal: ${CurrencyUtils.formatRupees(txModel.runningBalanceAfter)} Lena"
                                    txModel.runningBalanceAfter < -0.01 -> "Bal: ${CurrencyUtils.formatRupees(abs(txModel.runningBalanceAfter))} Dena"
                                    else -> "Bal: ₹0"
                                }
                                Text(
                                    text = balText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (txModel.items.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Items (${txModel.items.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    txModel.items.forEach { item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${item.name} (${CurrencyUtils.formatPlainNumber(item.quantity)} × ${CurrencyUtils.formatRupees(item.rate)})",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Text(
                                                text = CurrencyUtils.formatRupees(item.lineTotal),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { onOpenTransactionReceipt(txModel) }) {
                                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Receipt")
                            }
                            TextButton(onClick = { onEditTransaction(txModel) }) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                            TextButton(onClick = { pendingDeleteTx = tx }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDeleteParty) {
        AlertDialog(
            onDismissRequest = { confirmDeleteParty = false },
            title = { Text("Delete ${party.name}?") },
            text = { Text("This will permanently remove this party and all ${summary.transactionCount} ledger entries.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteParty = false
                        onDeleteParty()
                    }
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteParty = false }) { Text("Cancel") }
            }
        )
    }

    pendingDeleteTx?.let { tx ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTx = null },
            title = { Text("Delete Entry?") },
            text = { Text("Remove ${CurrencyUtils.formatRupees(tx.amount)} (${tx.parsedType().shortLabel})?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTransaction(tx)
                        pendingDeleteTx = null
                    }
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTx = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartyEditorDialog(
    initialParty: LedgerPartyEntity?,
    onDismiss: () -> Unit,
    onSave: (existingId: String?, name: String, phone: String, category: String, notes: String) -> Unit
) {
    var name by remember { mutableStateOf(initialParty?.name ?: "") }
    var phone by remember { mutableStateOf(initialParty?.phone ?: "") }
    var category by remember { mutableStateOf(initialParty?.category ?: "Customer") }
    var notes by remember { mutableStateOf(initialParty?.notes ?: "") }
    val categories = listOf("Customer", "Supplier", "Friend", "Family", "Staff")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialParty == null) "Add New Party" else "Edit Party") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Party / Person Name") },
                    placeholder = { Text("e.g., Ramesh Kirana, Amit") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { raw -> phone = raw.filter { it.isDigit() || it == '+' || it == ' ' } },
                    label = { Text("Phone / WhatsApp Number") },
                    placeholder = { Text("10-digit mobile") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_phone_input")
                )
                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(initialParty?.id, name, phone, category, notes)
                    onDismiss()
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_party_button")
            ) {
                Text("Save Party")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
