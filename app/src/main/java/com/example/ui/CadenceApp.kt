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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.alarm.RoutineAlarmScheduler
import com.example.data.TagEntity
import com.example.data.TimeBlockEntity
import com.example.ui.components.BlockEditorSheet
import com.example.ui.components.FocusTimerSheet
import com.example.ui.components.MonthlyAlertCalendarDialog
import com.example.ui.components.QuickShiftSheet
import com.example.ui.ledger.LedgerDestination
import com.example.ui.ledger.LedgerSuiteShell
import com.example.ui.screens.ActivitiesScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.BlocksScreen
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
    TEMPLATES("templates", R.string.nav_templates, Icons.Filled.Description, Icons.Outlined.Description),
    BLOCKS("blocks", R.string.nav_blocks, Icons.Filled.GridView, Icons.Outlined.GridView),
    ACTIVITIES("activities", R.string.nav_activities, Icons.Filled.LocalOffer, Icons.Outlined.LocalOffer),
    ANALYTICS("analytics", R.string.nav_analytics, Icons.Filled.PieChart, Icons.Outlined.PieChart)
}

private data class EditorModalState(
    val editingBlock: TimeBlockEntity? = null,
    val initialTag: TagEntity? = null,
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

    var workspace by remember { mutableStateOf(AppWorkspace.ROUTINE) }
    var currentTab by remember { mutableStateOf(CadenceDestination.TIMELINE) }
    var showSettings by remember { mutableStateOf(false) }
    var ledgerTab by remember { mutableStateOf(LedgerDestination.LEDGERS) }

    var editorModal by remember { mutableStateOf<EditorModalState?>(null) }
    var showQuickShift by remember { mutableStateOf(false) }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var showCreateTemplateDialog by remember { mutableStateOf(false) }
    var activeTemplateId by remember { mutableStateOf<String?>(null) }
    var editingTemplateBlockIndex by remember { mutableStateOf<Int?>(null) }
    var showNewActivityDialog by remember { mutableStateOf(false) }
    var showAlertCalendar by remember { mutableStateOf(false) }
    var hasNotifPermission by remember { mutableStateOf(viewModel.alertEngine.hasNotificationPermission()) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasNotifPermission = viewModel.alertEngine.hasNotificationPermission()
        RoutineAlarmScheduler.rescheduleAllAsync(context)
    }

    BackHandler(enabled = workspace == AppWorkspace.ROUTINE && showSettings) {
        showSettings = false
    }

    BackHandler(
        enabled = workspace == AppWorkspace.ROUTINE &&
            !showSettings &&
            currentTab != CadenceDestination.TIMELINE &&
            !(currentTab == CadenceDestination.TEMPLATES && activeTemplateId != null)
    ) {
        currentTab = CadenceDestination.TIMELINE
    }

    BackHandler(enabled = workspace == AppWorkspace.LEDGER && ledgerTab == LedgerDestination.LEDGERS && ledgerState.selectedPartyId == null) {
        workspace = AppWorkspace.ROUTINE
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || viewModel.alertEngine.hasNotificationPermission()
        viewModel.showMessage(
            if (granted) "System notifications enabled!" else "Notification permission denied."
        )
    }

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

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(uiState.activeAlertBanner?.id) {
        if (uiState.activeAlertBanner != null) {
            delay(8000L)
            viewModel.dismissAlertBanner()
        }
    }

    CadenceTheme(themeMode = uiState.preferences.themeMode) {
        if (workspace == AppWorkspace.LEDGER) {
            LedgerSuiteShell(
                ledgerViewModel = ledgerViewModel,
                selectedTab = ledgerTab,
                onSelectTab = { ledgerTab = it },
                onSwitchToRoutine = { workspace = AppWorkspace.ROUTINE }
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 680.dp

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!useNavigationRail && !showSettings) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp
                            ) {
                                CadenceDestination.entries.forEach { dest ->
                                    val selected = currentTab == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            currentTab = dest
                                            if (dest != CadenceDestination.TEMPLATES) {
                                                editingTemplateBlockIndex = null
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(dest.labelRes),
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    },
                    floatingActionButton = {
                        if (!showSettings) {
                            when (currentTab) {
                                CadenceDestination.TIMELINE -> {
                                    // Dual rounded-square Red/Blue FAB matching Reference Screenshot 4
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FloatingActionButton(
                                            onClick = { currentTab = CadenceDestination.TEMPLATES },
                                            shape = RoundedCornerShape(16.dp),
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                                            modifier = Modifier
                                                .size(52.dp)
                                                .testTag("fab_quick_templates")
                                        ) {
                                            Icon(Icons.Default.Description, contentDescription = "Apply a template")
                                        }
                                        FloatingActionButton(
                                            onClick = {
                                                val nextStart = computeSuggestedStartMinutes(uiState.selectedDayBlocks, uiState.currentMinutesOfDay)
                                                editorModal = EditorModalState(
                                                    editingBlock = null,
                                                    defaultStartMinutes = nextStart,
                                                    defaultEndMinutes = (nextStart + 60).coerceAtMost(1440)
                                                )
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary,
                                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                                            modifier = Modifier
                                                .size(56.dp)
                                                .testTag("fab_add_block")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_block))
                                        }
                                    }
                                }

                                CadenceDestination.TEMPLATES -> {
                                    if (editingTemplateBlockIndex == null) {
                                        FloatingActionButton(
                                            onClick = {
                                                if (activeTemplateId != null) {
                                                    editingTemplateBlockIndex = -1
                                                } else {
                                                    showCreateTemplateDialog = true
                                                }
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                            contentColor = MaterialTheme.colorScheme.onSecondary,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .testTag("fab_create_template")
                                        ) {
                                            Icon(
                                                Icons.Default.Add,
                                                contentDescription = if (activeTemplateId != null) "Add block to template" else "Create template"
                                            )
                                        }
                                    }
                                }

                                CadenceDestination.BLOCKS -> {
                                    FloatingActionButton(
                                        onClick = {
                                            val nextStart = computeSuggestedStartMinutes(uiState.selectedDayBlocks, uiState.currentMinutesOfDay)
                                            editorModal = EditorModalState(
                                                editingBlock = null,
                                                defaultStartMinutes = nextStart,
                                                defaultEndMinutes = (nextStart + 60).coerceAtMost(1440)
                                            )
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .testTag("fab_add_standalone_block")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add standalone block")
                                    }
                                }

                                CadenceDestination.ACTIVITIES -> {
                                    FloatingActionButton(
                                        onClick = { showNewActivityDialog = true },
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .testTag("fab_add_activity")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add new activity")
                                    }
                                }

                                CadenceDestination.ANALYTICS -> Unit
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavigationRail && !showSettings) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                Spacer(modifier = Modifier.size(16.dp))
                                CadenceDestination.entries.forEach { dest ->
                                    val selected = currentTab == dest
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            currentTab = dest
                                            if (dest != CadenceDestination.TEMPLATES) {
                                                editingTemplateBlockIndex = null
                                            }
                                        },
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
                                if (showSettings) {
                                    val availableVoices = remember(uiState.preferences.voiceLanguage, uiState.preferences.preferredVoiceName) {
                                        viewModel.getAvailableVoices(uiState.preferences.voiceLanguage)
                                    }
                                    SettingsScreen(
                                        uiState = uiState,
                                        hasNotificationPermission = hasNotifPermission,
                                        availableVoices = availableVoices,
                                        onBack = { showSettings = false },
                                        onOpenAlertCalendar = { showAlertCalendar = true },
                                        onOpenLedger = {
                                            showSettings = false
                                            workspace = AppWorkspace.LEDGER
                                        },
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
                                } else {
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
                                                onOpenAlertCalendar = { showAlertCalendar = true },
                                                onOpenLedger = { workspace = AppWorkspace.LEDGER },
                                                onOpenSettings = { showSettings = true }
                                            )
                                        }

                                        CadenceDestination.TEMPLATES -> {
                                            TemplatesScreen(
                                                uiState = uiState,
                                                activeTemplateId = activeTemplateId,
                                                editingBlockIndex = editingTemplateBlockIndex,
                                                onSelectTemplate = { activeTemplateId = it },
                                                onChangeEditingBlockIndex = { editingTemplateBlockIndex = it },
                                                showCreateCustomDialog = showCreateTemplateDialog,
                                                onOpenCreateCustomDialog = { showCreateTemplateDialog = true },
                                                onDismissCreateCustomDialog = { showCreateTemplateDialog = false },
                                                onSaveCurrentDay = viewModel::saveCurrentDayAsTemplate,
                                                onCreateTemplate = viewModel::createEmptyTemplate,
                                                onSaveCustomTemplate = viewModel::saveCustomTemplate,
                                                onApplyToDate = viewModel::applyTemplateToDate,
                                                onApplyToWeekdays = viewModel::applyTemplateToWeekdays,
                                                onDeleteTemplate = viewModel::deleteTemplate,
                                                onSwitchToTimeline = { currentTab = CadenceDestination.TIMELINE },
                                                onOpenLedger = { workspace = AppWorkspace.LEDGER },
                                                onOpenSettings = { showSettings = true }
                                            )
                                        }

                                        CadenceDestination.BLOCKS -> {
                                            BlocksScreen(
                                                uiState = uiState,
                                                onEditBlock = { block ->
                                                    editorModal = EditorModalState(
                                                        editingBlock = block,
                                                        defaultStartMinutes = block.startMinutes,
                                                        defaultEndMinutes = block.endMinutes
                                                    )
                                                },
                                                onDuplicateBlock = viewModel::duplicateBlock,
                                                onDeleteBlock = viewModel::deleteBlock,
                                                onOpenFocusTimer = viewModel::openFocusTimer,
                                                onOpenNewBlock = {
                                                    val nextStart = computeSuggestedStartMinutes(uiState.selectedDayBlocks, uiState.currentMinutesOfDay)
                                                    editorModal = EditorModalState(
                                                        editingBlock = null,
                                                        defaultStartMinutes = nextStart,
                                                        defaultEndMinutes = (nextStart + 60).coerceAtMost(1440)
                                                    )
                                                },
                                                onOpenLedger = { workspace = AppWorkspace.LEDGER },
                                                onOpenSettings = { showSettings = true }
                                            )
                                        }

                                        CadenceDestination.ACTIVITIES -> {
                                            ActivitiesScreen(
                                                uiState = uiState,
                                                showNewTagDialog = showNewActivityDialog,
                                                onDismissNewTagDialog = { showNewActivityDialog = false },
                                                onStartBlockForTag = { tag ->
                                                    val nextStart = computeSuggestedStartMinutes(uiState.selectedDayBlocks, uiState.currentMinutesOfDay)
                                                    editorModal = EditorModalState(
                                                        editingBlock = null,
                                                        initialTag = tag,
                                                        defaultStartMinutes = nextStart,
                                                        defaultEndMinutes = (nextStart + 60).coerceAtMost(1440)
                                                    )
                                                },
                                                onSaveTag = viewModel::saveTag,
                                                onDeleteTag = viewModel::deleteTag,
                                                onOpenLedger = { workspace = AppWorkspace.LEDGER },
                                                onOpenSettings = { showSettings = true }
                                            )
                                        }

                                        CadenceDestination.ANALYTICS -> {
                                            AnalyticsScreen(
                                                uiState = uiState,
                                                onShiftDate = viewModel::shiftSelectedDate,
                                                onOpenAlertCalendar = { showAlertCalendar = true },
                                                onOpenLedger = { workspace = AppWorkspace.LEDGER },
                                                onOpenSettings = { showSettings = true }
                                            )
                                        }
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
                        initialTag = modal.initialTag,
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
        (((currentMinutes + 14) / 15) * 15).coerceIn(6 * 60, 22 * 60)
    }
}
