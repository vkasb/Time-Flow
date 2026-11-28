package com.example.ui

import android.Manifest
import android.os.Build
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.TimeBlockEntity
import com.example.ui.components.BlockEditorSheet
import com.example.ui.components.FocusTimerSheet
import com.example.ui.components.MonthlyAlertCalendarDialog
import com.example.ui.components.QuickShiftSheet
import com.example.ui.ledger.LedgerDestination
import com.example.ui.ledger.LedgerSuiteShell
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.SaveTemplateDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.screens.TimelineScreen
import com.example.ui.theme.CadenceTheme
import com.example.util.DateTimeUtils
import com.example.viewmodel.ActiveAlertBanner
import com.example.viewmodel.CadenceViewModel
import com.example.viewmodel.LedgerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppWorkspace {
    ROUTINE,
    LEDGER
}

enum class CadenceDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TIMELINE("timeline", R.string.nav_timeline, Icons.Filled.ViewAgenda, Icons.Outlined.ViewAgenda),
    TEMPLATES("templates", R.string.nav_templates, Icons.Filled.Layers, Icons.Outlined.Layers),
    ANALYTICS("analytics", R.string.nav_analytics, Icons.Filled.PieChart, Icons.Outlined.PieChart),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

private data class EditorModalState(
    val editingBlock: TimeBlockEntity? = null,
    val defaultStartMinutes: Int = 9 * 60,
    val defaultEndMinutes: Int = 10 * 60
)

@Composable
fun CadenceApp(
    viewModel: CadenceViewModel,
    ledgerViewModel: LedgerViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ledgerState by ledgerViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var workspace by remember { mutableStateOf(AppWorkspace.ROUTINE) }
    var currentTab by remember { mutableStateOf(CadenceDestination.TIMELINE) }
    var ledgerTab by remember { mutableStateOf(LedgerDestination.LEDGERS) }

    var editorModal by remember { mutableStateOf<EditorModalState?>(null) }
    var showQuickShift by remember { mutableStateOf(false) }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var showAlertCalendar by remember { mutableStateOf(false) }
    var hasNotifPermission by remember { mutableStateOf(viewModel.alertEngine.hasNotificationPermission()) }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    BackHandler(enabled = workspace == AppWorkspace.ROUTINE && currentTab != CadenceDestination.TIMELINE) {
        currentTab = CadenceDestination.TIMELINE
    }

    BackHandler(enabled = workspace == AppWorkspace.LEDGER && ledgerTab == LedgerDestination.LEDGERS && ledgerState.selectedPartyId == null) {
        workspace = AppWorkspace.ROUTINE
    }

    // Runtime notification permission launcher (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || viewModel.alertEngine.hasNotificationPermission()
        viewModel.showMessage(
            if (granted) "System notifications enabled!" else "Notification permission denied."
        )
    }

    // Zero-permission SAF JSON Export launcher
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = viewModel.generateBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                        }
                    }
                    viewModel.showMessage("Exported JSON backup successfully!")
                } catch (e: Exception) {
                    viewModel.showMessage("Export failed: ${e.localizedMessage ?: "I/O error"}")
                }
            }
        }
    }

    // Zero-permission SAF JSON Import launcher
    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }
                    if (!text.isNullOrBlank()) {
                        viewModel.importBackupJson(text)
                    } else {
                        viewModel.showMessage("Selected file was empty.")
                    }
                } catch (e: Exception) {
                    viewModel.showMessage("Import failed: ${e.localizedMessage ?: "Read error"}")
                }
            }
        }
    }

    // Status Snackbar observer
    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessage()
        }
    }

    // Auto-dismiss floating alert banner after 8s
    LaunchedEffect(uiState.activeAlertBanner?.id) {
        if (uiState.activeAlertBanner != null) {
            delay(8000L)
            viewModel.dismissAlertBanner()
        }
    }

    CadenceTheme(themeMode = uiState.preferences.themeMode) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    modifier = Modifier.widthIn(max = 310.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 18.dp, horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = "Cadence Suite",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Daily Routine & Hisab Ledger Book",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                        Text(
                            text = "DAILY ROUTINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        CadenceDestination.entries.forEach { dest ->
                            val selected = workspace == AppWorkspace.ROUTINE && currentTab == dest
                            NavigationDrawerItem(
                                selected = selected,
                                onClick = {
                                    workspace = AppWorkspace.ROUTINE
                                    currentTab = dest
                                    scope.launch { drawerState.close() }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes), fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                                    .testTag("drawer_routine_${dest.route}")
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        Text(
                            text = "HISAB LEDGER BOOK",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        LedgerDestination.entries.forEach { dest ->
                            val selected = workspace == AppWorkspace.LEDGER && ledgerTab == dest
                            NavigationDrawerItem(
                                selected = selected,
                                onClick = {
                                    workspace = AppWorkspace.LEDGER
                                    ledgerTab = dest
                                    scope.launch { drawerState.close() }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = null
                                    )
                                },
                                label = { Text(dest.label, fontWeight = FontWeight.Bold) },
                                badge = if (dest == LedgerDestination.REMINDERS && ledgerState.pendingRemindersCount > 0) {
                                    { Badge { Text("${ledgerState.pendingRemindersCount}") } }
                                } else null,
                                modifier = Modifier
                                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                                    .testTag("drawer_ledger_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) {
            if (workspace == AppWorkspace.LEDGER) {
                LedgerSuiteShell(
                    ledgerViewModel = ledgerViewModel,
                    selectedTab = ledgerTab,
                    onSelectTab = { ledgerTab = it },
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onSwitchToRoutine = { workspace = AppWorkspace.ROUTINE }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavigationRail = maxWidth >= 680.dp

                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        topBar = {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp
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
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            IconButton(
                                                onClick = { scope.launch { drawerState.open() } },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("routine_drawer_button")
                                            ) {
                                                Icon(Icons.Default.Menu, contentDescription = "Open side menu")
                                            }
                                            Column {
                                                Text(
                                                    text = "CADENCE",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(
                                                    text = "Daily Rhythm & Focus",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        AssistChip(
                                            onClick = { workspace = AppWorkspace.LEDGER },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Default.AccountBalanceWallet,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            },
                                            label = { Text("Hisab Book", fontWeight = FontWeight.Bold) },
                                            modifier = Modifier.testTag("switch_to_ledger_chip")
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        },
                        bottomBar = {
                            if (!useNavigationRail) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 3.dp
                                ) {
                                    CadenceDestination.entries.forEach { dest ->
                                        val selected = currentTab == dest
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { currentTab = dest },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = stringResource(dest.labelRes)
                                                )
                                            },
                                            label = { Text(stringResource(dest.labelRes)) },
                                            modifier = Modifier.testTag("nav_${dest.route}")
                                        )
                                    }
                                }
                            }
                        },
                        floatingActionButton = {
                            if (currentTab == CadenceDestination.TIMELINE) {
                                ExtendedFloatingActionButton(
                                    onClick = {
                                        val nextStart = computeSuggestedStartMinutes(uiState.selectedDayBlocks, uiState.currentMinutesOfDay)
                                        editorModal = EditorModalState(
                                            editingBlock = null,
                                            defaultStartMinutes = nextStart,
                                            defaultEndMinutes = (nextStart + 60).coerceAtMost(1440)
                                        )
                                    },
                                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                                    text = { Text(stringResource(R.string.add_block)) },
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("fab_add_block")
                                )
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
                                    Spacer(modifier = Modifier.size(16.dp))
                                    CadenceDestination.entries.forEach { dest ->
                                        val selected = currentTab == dest
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { currentTab = dest },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = stringResource(dest.labelRes)
                                                )
                                            },
                                            label = { Text(stringResource(dest.labelRes)) },
                                            modifier = Modifier.testTag("rail_${dest.route}")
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
                                    when (currentTab) {
                                        CadenceDestination.TIMELINE -> {
                                            TimelineScreen(
                                                uiState = uiState,
                                                onSelectDate = viewModel::selectDate,
                                                onShiftDate = viewModel::shiftSelectedDate,
                                                onJumpToToday = viewModel::jumpToToday,
                                                onOpenNewBlock = { start, end ->
                                                    val resolvedStart = start ?: computeSuggestedStartMinutes(
                                                        uiState.selectedDayBlocks,
                                                        uiState.currentMinutesOfDay
                                                    )
                                                    val resolvedEnd = end ?: (resolvedStart + 60).coerceAtMost(1440)
                                                    editorModal = EditorModalState(
                                                        editingBlock = null,
                                                        defaultStartMinutes = resolvedStart,
                                                        defaultEndMinutes = resolvedEnd
                                                    )
                                                },
                                                onEditBlock = { block ->
                                                    editorModal = EditorModalState(
                                                        editingBlock = block,
                                                        defaultStartMinutes = block.startMinutes,
                                                        defaultEndMinutes = block.endMinutes
                                                    )
                                                },
                                                onDuplicateBlock = viewModel::duplicateBlock,
                                                onDeleteBlock = viewModel::deleteBlock,
                                                onToggleComplete = viewModel::toggleBlockCompletion,
                                                onOpenFocusTimer = viewModel::openFocusTimer,
                                                onOpenQuickShift = { showQuickShift = true },
                                                onOpenSaveTemplate = { showSaveTemplateDialog = true },
                                                onNavigateToTemplates = { currentTab = CadenceDestination.TEMPLATES },
                                                onOpenAlertCalendar = { showAlertCalendar = true }
                                            )
                                        }

                                        CadenceDestination.TEMPLATES -> {
                                            TemplatesScreen(
                                                uiState = uiState,
                                                onSaveCurrentDay = viewModel::saveCurrentDayAsTemplate,
                                                onSaveCustomTemplate = viewModel::saveCustomTemplate,
                                                onApplyToDate = viewModel::applyTemplateToDate,
                                                onApplyToWeekdays = viewModel::applyTemplateToWeekdays,
                                                onDeleteTemplate = viewModel::deleteTemplate,
                                                onSwitchToTimeline = { currentTab = CadenceDestination.TIMELINE }
                                            )
                                        }

                                        CadenceDestination.ANALYTICS -> {
                                            AnalyticsScreen(uiState = uiState)
                                        }

                                        CadenceDestination.SETTINGS -> {
                                            val availableVoices = remember(uiState.preferences.voiceLanguage, uiState.preferences.preferredVoiceName) {
                                                viewModel.getAvailableVoices(uiState.preferences.voiceLanguage)
                                            }
                                            SettingsScreen(
                                                uiState = uiState,
                                                hasNotificationPermission = hasNotifPermission,
                                                availableVoices = availableVoices,
                                                onRequestNotificationPermission = {
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    }
                                                },
                                                onSetThemeMode = viewModel::setThemeMode,
                                                onSetUse24HourFormat = viewModel::setUse24HourFormat,
                                                onSetVoiceLanguage = viewModel::setVoiceLanguage,
                                                onSetAlertTone = viewModel::setAlertTone,
                                                onSetGlobalPreAlarmMinutes = viewModel::setGlobalPreAlarmMinutes,
                                                onSetEnforceGlobalPreAlarm = viewModel::setEnforceGlobalPreAlarm,
                                                onSetPreAlarmEnabled = viewModel::setPreAlarmEnabled,
                                                onSetChimeEnabled = viewModel::setChimeEnabled,
                                                onSetVoiceAlertEnabled = viewModel::setVoiceAlertEnabled,
                                                onSetSystemRingtoneEnabled = viewModel::setSystemRingtoneEnabled,
                                                onSetSystemRingtoneUri = viewModel::setSystemRingtone,
                                                onSetFlashAlertEnabled = viewModel::setFlashAlertEnabled,
                                                onSetPreferredVoiceName = viewModel::setPreferredVoiceName,
                                                onTestVoiceAndSound = {
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                    }
                                                    viewModel.testVoiceAndSound()
                                                },
                                                onSaveTag = viewModel::saveTag,
                                                onDeleteTag = viewModel::deleteTag,
                                                onExportJsonFile = {
                                                    val fileName = "cadence_backup_${DateTimeUtils.todayDateKey()}.json"
                                                    exportJsonLauncher.launch(fileName)
                                                },
                                                onImportJsonFile = {
                                                    importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                                },
                                                onGenerateJsonPreview = { viewModel.generateBackupJson() },
                                                onImportRawJson = viewModel::importBackupJson
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Floating Live Alert Banner Overlay
                    AnimatedVisibility(
                        visible = uiState.activeAlertBanner != null,
                        enter = slideInVertically { -it } + fadeIn(),
                        exit = slideOutVertically { -it } + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        uiState.activeAlertBanner?.let { banner ->
                            FloatingAlertBanner(
                                banner = banner,
                                onDismiss = viewModel::dismissAlertBanner
                            )
                        }
                    }

                    // Modal Sheets & Dialogs
                    editorModal?.let { modal ->
                        BlockEditorSheet(
                            initialBlock = modal.editingBlock,
                            defaultDateKey = uiState.selectedDateKey,
                            defaultStartMinutes = modal.defaultStartMinutes,
                            defaultEndMinutes = modal.defaultEndMinutes,
                            defaultPreAlarmMinutes = uiState.preferences.globalPreAlarmMinutes,
                            tags = uiState.tags,
                            use24HourFormat = uiState.preferences.use24HourFormat,
                            onDismiss = { editorModal = null },
                            onSave = { block ->
                                viewModel.saveBlock(block)
                                editorModal = null
                            },
                            onDelete = { block ->
                                viewModel.deleteBlock(block)
                                editorModal = null
                            }
                        )
                    }

                    if (showQuickShift) {
                        QuickShiftSheet(
                            blocksOnDate = uiState.selectedDayBlocks,
                            use24HourFormat = uiState.preferences.use24HourFormat,
                            onDismiss = { showQuickShift = false },
                            onApplyShift = viewModel::applyQuickShift
                        )
                    }

                    if (showSaveTemplateDialog) {
                        SaveTemplateDialog(
                            blockCount = uiState.selectedDayBlocks.size,
                            onDismiss = { showSaveTemplateDialog = false },
                            onSave = { name, desc, emoji ->
                                viewModel.saveCurrentDayAsTemplate(name, desc, emoji)
                                showSaveTemplateDialog = false
                            }
                        )
                    }

                    if (uiState.focusTimer.isOpen) {
                        FocusTimerSheet(
                            timerState = uiState.focusTimer,
                            use24HourFormat = uiState.preferences.use24HourFormat,
                            onDismiss = viewModel::closeFocusTimer,
                            onToggleRunning = viewModel::toggleFocusTimerRunning,
                            onReset = viewModel::resetFocusTimer,
                            onAddFiveMinutes = { viewModel.extendFocusTimer(5) },
                            onMarkComplete = viewModel::markFocusBlockComplete
                        )
                    }

                    if (showAlertCalendar) {
                        MonthlyAlertCalendarDialog(
                            initialDateKey = uiState.selectedDateKey,
                            todayDateKey = uiState.todayDateKey,
                            use24HourFormat = uiState.preferences.use24HourFormat,
                            blocksForDateProvider = viewModel::blocksForDate,
                            ledgerReminders = ledgerState.reminders,
                            onDismiss = { showAlertCalendar = false },
                            onJumpToDate = { dateKey ->
                                viewModel.selectDate(dateKey)
                            },
                            onOpenBlockOnDate = { dateKey, block ->
                                viewModel.selectDate(dateKey)
                                editorModal = EditorModalState(
                                    editingBlock = block,
                                    defaultStartMinutes = block.startMinutes,
                                    defaultEndMinutes = block.endMinutes
                                )
                            },
                            onOpenLedgerReminders = {
                                workspace = AppWorkspace.LEDGER
                                ledgerTab = LedgerDestination.REMINDERS
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingAlertBanner(
    banner: ActiveAlertBanner,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 6.dp,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("active_alert_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = banner.emoji, fontSize = 24.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = banner.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = banner.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Medium
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Dismiss alert banner",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

private fun computeSuggestedStartMinutes(
    existingBlocks: List<TimeBlockEntity>,
    currentMinutes: Int
): Int {
    val lastEnd = existingBlocks.maxOfOrNull { it.endMinutes }
    return if (lastEnd != null && lastEnd < 23 * 60) {
        lastEnd
    } else {
        // Round current time up to nearest 15 minutes
        (((currentMinutes + 14) / 15) * 15).coerceIn(6 * 60, 22 * 60)
    }
}
