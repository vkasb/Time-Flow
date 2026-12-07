package com.example.ui.ledger

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.LedgerPartyEntity
import com.example.data.LedgerReminderEntity
import com.example.data.LedgerTransactionUiModel
import com.example.data.LedgerTxType
import com.example.util.ReceiptDocument
import com.example.util.ReceiptGenerator
import com.example.viewmodel.ActiveAlertBanner
import com.example.viewmodel.LedgerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LedgerDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    LEDGERS("ledgers", "Ledgers", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    ANALYTICS("ledger_analytics", "Analysis", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    REMINDERS("ledger_reminders", "Reminders", Icons.Filled.NotificationsActive, Icons.Outlined.NotificationsActive),
    TOOLS("ledger_tools", "Tools", Icons.Filled.Calculate, Icons.Outlined.Calculate)
}

private data class TxModalRequest(
    val editingTx: LedgerTransactionUiModel? = null,
    val preselectedPartyId: String? = null,
    val initialType: LedgerTxType = LedgerTxType.GAVE,
    val initialAmount: Double? = null,
    val initialTitle: String = ""
)

private data class ReminderModalRequest(
    val editingReminder: LedgerReminderEntity? = null,
    val preselectedParty: LedgerPartyEntity? = null
)

@Composable
fun LedgerSuiteShell(
    ledgerViewModel: LedgerViewModel,
    selectedTab: LedgerDestination,
    onSelectTab: (LedgerDestination) -> Unit,
    onSwitchToRoutine: () -> Unit
) {
    val uiState by ledgerViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showPartyEditor by remember { mutableStateOf(false) }
    var editingParty by remember { mutableStateOf<LedgerPartyEntity?>(null) }
    var txModal by remember { mutableStateOf<TxModalRequest?>(null) }
    var reminderModal by remember { mutableStateOf<ReminderModalRequest?>(null) }
    var pendingSaveDoc by remember { mutableStateOf<ReceiptDocument?>(null) }
    var pendingAmountAfterFirstParty by remember { mutableStateOf<Pair<Double, String>?>(null) }
    var isSessionUnlocked by remember { mutableStateOf(false) }
    var showPinConfigDialog by remember { mutableStateOf(false) }

    val lockActive = uiState.preferences.ledgerLockEnabled && uiState.preferences.ledgerPinHash.isNotBlank()
    if (lockActive && !isSessionUnlocked) {
        LedgerLockGate(
            expectedPinHash = uiState.preferences.ledgerPinHash,
            onUnlocked = { isSessionUnlocked = true },
            onBackToRoutine = onSwitchToRoutine
        )
        return
    }

    // If user created their first party after requesting "Save to Ledger" from Tools
    LaunchedEffect(uiState.parties.size, pendingAmountAfterFirstParty) {
        val pending = pendingAmountAfterFirstParty
        if (pending != null && uiState.parties.isNotEmpty()) {
            val targetPartyId = uiState.selectedPartyId ?: uiState.parties.first().party.id
            txModal = TxModalRequest(
                preselectedPartyId = targetPartyId,
                initialAmount = pending.first,
                initialTitle = pending.second
            )
            pendingAmountAfterFirstParty = null
        }
    }

    BackHandler(enabled = selectedTab != LedgerDestination.LEDGERS) {
        onSelectTab(LedgerDestination.LEDGERS)
    }

    val saveReceiptPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val doc = pendingSaveDoc
        pendingSaveDoc = null
        if (uri != null && doc != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val bmp = ReceiptGenerator.renderReceiptBitmap(doc)
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, stream)
                        }
                    }
                    ledgerViewModel.showMessage("Saved receipt PNG successfully!")
                } catch (e: Exception) {
                    ledgerViewModel.showMessage("Failed to save PNG: ${e.localizedMessage ?: "I/O error"}")
                }
            }
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            ledgerViewModel.clearMessage()
        }
    }

    // Do not auto-dismiss active payment reminder banner until user clicks Read & Stop Alarm

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 680.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    tonalElevation = 1.dp,
                    shadowElevation = 2.dp
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text(
                                        text = "HISAB BOOK",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Khata · Analytics · Reminders",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = { showPinConfigDialog = true },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .testTag("ledger_pin_lock_button")
                                ) {
                                    Icon(
                                        imageVector = if (lockActive) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = if (lockActive) "Manage Hisab Book PIN lock" else "Set Hisab Book PIN lock",
                                        tint = if (lockActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AssistChip(
                                    onClick = onSwitchToRoutine,
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Schedule,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = { Text("Routine", fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.testTag("switch_to_routine_chip")
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    }
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        tonalElevation = 3.dp
                    ) {
                        LedgerDestination.entries.forEach { dest ->
                            val selected = selectedTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectTab(dest) },
                                icon = {
                                    val iconVector = if (selected) dest.selectedIcon else dest.unselectedIcon
                                    if (dest == LedgerDestination.REMINDERS && uiState.pendingRemindersCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge { Text("${uiState.pendingRemindersCount}") }
                                            }
                                        ) {
                                            Icon(iconVector, contentDescription = dest.label)
                                        }
                                    } else {
                                        Icon(iconVector, contentDescription = dest.label)
                                    }
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("ledger_nav_${dest.route}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                when (selectedTab) {
                    LedgerDestination.LEDGERS -> {
                        val activePartyId = uiState.selectedPartyId
                        ExtendedFloatingActionButton(
                            onClick = {
                                if (activePartyId != null) {
                                    txModal = TxModalRequest(preselectedPartyId = activePartyId)
                                } else {
                                    editingParty = null
                                    showPartyEditor = true
                                }
                            },
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text(if (activePartyId != null) "Add Entry" else "Add Party") },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("ledger_fab")
                        )
                    }
                    LedgerDestination.REMINDERS -> {
                        ExtendedFloatingActionButton(
                            onClick = { reminderModal = ReminderModalRequest() },
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text("Add Reminder") },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("ledger_reminder_fab")
                        )
                    }
                    else -> {}
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(14.dp))
                        LedgerDestination.entries.forEach { dest ->
                            val selected = selectedTab == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onSelectTab(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("ledger_rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                    ) {
                        when (selectedTab) {
                            LedgerDestination.LEDGERS -> {
                                LedgerHomeScreen(
                                    uiState = uiState,
                                    onSearchQueryChange = ledgerViewModel::setSearchQuery,
                                    onFilterChange = ledgerViewModel::setPartyFilter,
                                    onSelectParty = ledgerViewModel::selectParty,
                                    onOpenNewPartyDialog = {
                                        editingParty = null
                                        showPartyEditor = true
                                    },
                                    onEditPartyDialog = { party ->
                                        editingParty = party
                                        showPartyEditor = true
                                    },
                                    onDeleteParty = ledgerViewModel::deleteParty,
                                    onOpenNewTransaction = { partyId, type ->
                                        txModal = TxModalRequest(
                                            preselectedPartyId = partyId,
                                            initialType = type
                                        )
                                    },
                                    onEditTransaction = { txModel ->
                                        txModal = TxModalRequest(
                                            editingTx = txModel,
                                            preselectedPartyId = txModel.entity.partyId
                                        )
                                    },
                                    onDeleteTransaction = ledgerViewModel::deleteTransaction,
                                    onOpenTransactionReceipt = ledgerViewModel::openTransactionReceipt,
                                    onOpenStatementReceipt = ledgerViewModel::openPartyStatementReceipt,
                                    onOpenAddReminderForParty = { party ->
                                        reminderModal = ReminderModalRequest(preselectedParty = party)
                                    },
                                    onFeedback = ledgerViewModel::showMessage
                                )
                            }

                            LedgerDestination.ANALYTICS -> {
                                LedgerAnalyticsScreen(
                                    uiState = uiState,
                                    onSelectRange = ledgerViewModel::setAnalyticsRange
                                )
                            }

                            LedgerDestination.REMINDERS -> {
                                LedgerRemindersScreen(
                                    uiState = uiState,
                                    onOpenNewReminder = { reminderModal = ReminderModalRequest() },
                                    onEditReminder = { rem ->
                                        reminderModal = ReminderModalRequest(editingReminder = rem)
                                    },
                                    onToggleCompleted = ledgerViewModel::toggleReminderCompleted,
                                    onSnoozeOneDay = ledgerViewModel::snoozeReminderOneDay,
                                    onDeleteReminder = ledgerViewModel::deleteReminder,
                                    onFeedback = ledgerViewModel::showMessage
                                )
                            }

                            LedgerDestination.TOOLS -> {
                                FinancialToolsScreen(
                                    onUseAmountInLedger = { amount, title ->
                                        if (uiState.parties.isEmpty()) {
                                            pendingAmountAfterFirstParty = amount to title
                                            editingParty = null
                                            showPartyEditor = true
                                            ledgerViewModel.showMessage("Add a party first to save this entry")
                                        } else {
                                            txModal = TxModalRequest(
                                                preselectedPartyId = uiState.selectedPartyId ?: uiState.parties.first().party.id,
                                                initialAmount = amount,
                                                initialTitle = title
                                            )
                                        }
                                    },
                                    onOpenReceipt = ledgerViewModel::openCustomReceipt,
                                    onFeedback = ledgerViewModel::showMessage
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Reminder Alert Banner Overlay
        AnimatedVisibility(
            visible = uiState.activeReminderBanner != null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            uiState.activeReminderBanner?.let { banner ->
                LedgerAlertBannerCard(
                    banner = banner,
                    onReadAndStop = ledgerViewModel::readAndStopReminderAlarm
                )
            }
        }
    }

    if (showPartyEditor) {
        PartyEditorDialog(
            initialParty = editingParty,
            onDismiss = {
                showPartyEditor = false
                editingParty = null
            },
            onSave = ledgerViewModel::saveParty
        )
    }

    txModal?.let { req ->
        LedgerTransactionSheet(
            initialTx = req.editingTx,
            parties = uiState.parties,
            preselectedPartyId = req.preselectedPartyId,
            initialAmount = req.initialAmount,
            initialType = req.initialType,
            initialTitle = req.initialTitle,
            use24HourFormat = uiState.preferences.use24HourFormat,
            onDismiss = { txModal = null },
            onSave = { existingId, partyId, type, amount, title, notes, dateKey, timeMinutes, items, createdAt ->
                ledgerViewModel.saveTransaction(
                    existingId = existingId,
                    partyId = partyId,
                    type = type,
                    amount = amount,
                    title = title,
                    notes = notes,
                    dateKey = dateKey,
                    timeMinutes = timeMinutes,
                    items = items,
                    createdAt = createdAt
                )
                txModal = null
            },
            onDelete = { tx ->
                ledgerViewModel.deleteTransaction(tx)
                txModal = null
            }
        )
    }

    reminderModal?.let { req ->
        ReminderEditorDialog(
            initialReminder = req.editingReminder,
            preselectedParty = req.preselectedParty,
            parties = uiState.parties,
            use24HourFormat = uiState.preferences.use24HourFormat,
            onDismiss = { reminderModal = null },
            onSave = ledgerViewModel::saveReminder
        )
    }

    uiState.activeReceipt?.let { doc ->
        ReceiptPreviewDialog(
            doc = doc,
            onDismiss = ledgerViewModel::closeReceipt,
            onSavePng = { receipt ->
                pendingSaveDoc = receipt
                saveReceiptPngLauncher.launch("${receipt.receiptNumber}.png")
            },
            onFeedback = ledgerViewModel::showMessage
        )
    }

    if (showPinConfigDialog) {
        LedgerPinConfigDialog(
            isLockEnabled = lockActive,
            onDismiss = { showPinConfigDialog = false },
            onSavePin = { pin ->
                ledgerViewModel.setLedgerPin(pin)
                isSessionUnlocked = true
                showPinConfigDialog = false
            },
            onRemovePin = {
                ledgerViewModel.clearLedgerPin()
                isSessionUnlocked = false
                showPinConfigDialog = false
            },
            onLockNow = {
                isSessionUnlocked = false
                showPinConfigDialog = false
            }
        )
    }
}

@Composable
private fun LedgerAlertBannerCard(
    banner: ActiveAlertBanner,
    onReadAndStop: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 6.dp,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = banner.emoji, fontSize = 24.sp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = banner.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = banner.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
            androidx.compose.material3.Button(
                onClick = onReadAndStop,
                shape = RoundedCornerShape(12.dp),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .testTag("ledger_banner_read_stop_button")
            ) {
                Text("Read & Stop Alarm", fontWeight = FontWeight.Bold)
            }
        }
    }
}
