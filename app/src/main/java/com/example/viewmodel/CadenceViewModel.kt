package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AnalyticsSnapshot
import com.example.data.BlockCompletionEntity
import com.example.data.BlockStatus
import com.example.data.CadenceDatabase
import com.example.data.CadenceRepository
import com.example.data.DayTemplateUiModel
import com.example.data.PreferencesRepository
import com.example.data.RepeatType
import com.example.data.ShiftScope
import com.example.data.TagEntity
import com.example.data.TemplateBlockDto
import com.example.data.TimeBlockEntity
import com.example.data.TimelineItem
import com.example.data.UserPreferences
import com.example.alarm.ActiveAlertRecord
import com.example.alarm.ActiveAlertStore
import com.example.alarm.AlarmAudioService
import com.example.alarm.RoutineAlarmScheduler
import com.example.ui.theme.ThemeMode
import com.example.util.AlertEngine
import com.example.util.AlertTone
import com.example.util.DateTimeUtils
import com.example.util.VoiceLanguage
import com.example.util.VoiceProfileOption
import com.example.widget.CadenceWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class FocusTimerState(
    val block: TimeBlockEntity? = null,
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val isRunning: Boolean = false
) {
    val isOpen: Boolean get() = block != null
    val progress: Float
        get() = if (totalSeconds > 0) {
            1f - (remainingSeconds.toFloat() / totalSeconds.toFloat())
        } else 0f
}

data class ActiveAlertBanner(
    val id: String,
    val title: String,
    val message: String,
    val emoji: String,
    val isPreAlarm: Boolean
)

data class CadenceUiState(
    val selectedDateKey: String = DateTimeUtils.todayDateKey(),
    val todayDateKey: String = DateTimeUtils.todayDateKey(),
    val currentMinutesOfDay: Int = DateTimeUtils.currentMinutesOfDay(),
    val tags: List<TagEntity> = emptyList(),
    val allBlocks: List<TimeBlockEntity> = emptyList(),
    val standaloneBlocks: List<TimeBlockEntity> = emptyList(),
    val todayBlocks: List<TimeBlockEntity> = emptyList(),
    val selectedDayBlocks: List<TimeBlockEntity> = emptyList(),
    val timelineItems: List<TimelineItem> = emptyList(),
    val activeBlock: TimelineItem.BlockItem? = null,
    val upcomingBlock: TimelineItem.BlockItem? = null,
    val selectedDayScheduledMinutes: Int = 0,
    val selectedDayFreeMinutes: Int = 1440,
    val selectedDayCompletedCount: Int = 0,
    val templates: List<DayTemplateUiModel> = emptyList(),
    val todayAnalytics: AnalyticsSnapshot = AnalyticsSnapshot(),
    val selectedDayAnalytics: AnalyticsSnapshot = AnalyticsSnapshot(),
    val sevenDayAnalytics: AnalyticsSnapshot = AnalyticsSnapshot(),
    val preferences: UserPreferences = UserPreferences(),
    val focusTimer: FocusTimerState = FocusTimerState(),
    val activeAlertBanner: ActiveAlertBanner? = null,
    val statusMessage: String? = null
)

class CadenceViewModel(application: Application) : AndroidViewModel(application) {

    private val database = CadenceDatabase.getInstance(application)
    private val preferencesRepository = PreferencesRepository(application)
    private val repository = CadenceRepository(database.cadenceDao(), database.ledgerDao(), preferencesRepository)
    val alertEngine = AlertEngine.getInstance(application)

    private val _selectedDateKey = MutableStateFlow(DateTimeUtils.todayDateKey())
    private val _clockTick = MutableStateFlow(
        Triple(
            DateTimeUtils.todayDateKey(),
            DateTimeUtils.currentMinutesOfDay(),
            DateTimeUtils.currentSecondsOfDay()
        )
    )
    private val _focusTimer = MutableStateFlow(FocusTimerState())
    private val _activeAlertBanner = MutableStateFlow<ActiveAlertBanner?>(null)
    private val _statusMessage = MutableStateFlow<String?>(null)

    private data class CoreDataBundle(
        val tags: List<TagEntity>,
        val blocks: List<TimeBlockEntity>,
        val completions: List<BlockCompletionEntity>,
        val templates: List<DayTemplateUiModel>,
        val prefs: UserPreferences
    )

    private val coreDataFlow = combine(
        repository.tagsFlow,
        repository.blocksFlow,
        repository.completionsFlow,
        repository.templatesFlow,
        preferencesRepository.preferencesFlow
    ) { tags, blocks, completions, templates, prefs ->
        CoreDataBundle(tags, blocks, completions, templates, prefs)
    }

    val uiState: StateFlow<CadenceUiState> = combine(
        coreDataFlow,
        _selectedDateKey,
        _clockTick,
        _focusTimer,
        combine(_activeAlertBanner, _statusMessage) { banner, msg -> banner to msg }
    ) { core, selectedDate, clock, focusTimer, transient ->
        val (todayKey, nowMins, nowSecs) = clock
        val tagsById = core.tags.associateBy { it.id }
        val completedIds = core.completions.map { it.id }.toSet()

        val selectedBlocks = repository.blocksForDate(core.blocks, selectedDate)
        val todayBlocks = if (selectedDate == todayKey) {
            selectedBlocks
        } else {
            repository.blocksForDate(core.blocks, todayKey)
        }
        val timelineItems = repository.buildTimelineItems(
            blocks = selectedBlocks,
            tagsById = tagsById,
            completedIds = completedIds,
            dateKey = selectedDate,
            todayKey = todayKey,
            nowMinutes = nowMins,
            nowSecondsOfDay = nowSecs
        )

        val blockItems = timelineItems.filterIsInstance<TimelineItem.BlockItem>()
        val activeBlock = blockItems.firstOrNull { it.status == BlockStatus.ACTIVE }
        val upcomingBlock = blockItems.firstOrNull { it.status == BlockStatus.UPCOMING }
        val dayScheduled = repository.computeMergedScheduledMinutes(selectedBlocks)
        val dayCompleted = blockItems.count { it.isCompleted }

        val todayAnalytics = repository.computeAnalytics(
            dateKeys = listOf(todayKey),
            allBlocks = core.blocks,
            tags = core.tags,
            completedIds = completedIds
        )
        val selectedDayAnalytics = if (selectedDate == todayKey) {
            todayAnalytics
        } else {
            repository.computeAnalytics(
                dateKeys = listOf(selectedDate),
                allBlocks = core.blocks,
                tags = core.tags,
                completedIds = completedIds
            )
        }
        val sevenDayAnalytics = repository.computeAnalytics(
            dateKeys = DateTimeUtils.last7DateKeys(selectedDate),
            allBlocks = core.blocks,
            tags = core.tags,
            completedIds = completedIds
        )
        val standaloneBlocks = core.blocks.filter { it.sourceTemplateId == null }

        CadenceUiState(
            selectedDateKey = selectedDate,
            todayDateKey = todayKey,
            currentMinutesOfDay = nowMins,
            tags = core.tags,
            allBlocks = core.blocks,
            standaloneBlocks = standaloneBlocks,
            todayBlocks = todayBlocks,
            selectedDayBlocks = selectedBlocks,
            timelineItems = timelineItems,
            activeBlock = activeBlock,
            upcomingBlock = upcomingBlock,
            selectedDayScheduledMinutes = dayScheduled,
            selectedDayFreeMinutes = (1440 - dayScheduled).coerceAtLeast(0),
            selectedDayCompletedCount = dayCompleted,
            templates = core.templates,
            todayAnalytics = todayAnalytics,
            selectedDayAnalytics = selectedDayAnalytics,
            sevenDayAnalytics = sevenDayAnalytics,
            preferences = core.prefs,
            focusTimer = focusTimer,
            activeAlertBanner = transient.first,
            statusMessage = transient.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CadenceUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultDataSeeded()
            RoutineAlarmScheduler.rescheduleAll(getApplication())
        }
        startLiveLoop()
    }

    /**
     * Built-in 1-second active ticker loop:
     * 1. Keeps live timeline progress & current minute updated.
     * 2. Drives the interactive Focus Timer countdown.
     * 3. Checks today's blocks for Pre-Alarm and Start alerts (Chime + Vibrate + Notification + TTS).
     */
    private fun startLiveLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val todayKey = DateTimeUtils.todayDateKey()
                val nowMins = DateTimeUtils.currentMinutesOfDay()
                val nowSecs = DateTimeUtils.currentSecondsOfDay()
                _clockTick.value = Triple(todayKey, nowMins, nowSecs)

                tickFocusTimer()
                checkScheduledAlerts(todayKey, nowMins)
            }
        }
    }

    private fun tickFocusTimer() {
        val current = _focusTimer.value
        if (!current.isRunning || current.block == null) return
        if (current.remainingSeconds > 1) {
            _focusTimer.update { it.copy(remainingSeconds = it.remainingSeconds - 1) }
        } else {
            val finishedBlock = current.block
            _focusTimer.update { it.copy(remainingSeconds = 0, isRunning = false) }
            val prefs = uiState.value.preferences
            alertEngine.triggerCompletionAlert(
                title = finishedBlock.title,
                voiceLanguage = prefs.voiceLanguage,
                alertTone = prefs.selectedTone,
                preferredVoiceName = prefs.preferredVoiceName,
                chimeEnabled = prefs.chimeEnabled,
                voiceEnabled = prefs.voiceAlertEnabled,
                systemRingtoneEnabled = prefs.systemRingtoneEnabled,
                systemRingtoneUri = prefs.systemRingtoneUri,
                flashEnabled = prefs.flashAlertEnabled,
                speakTimeAfterAlert = prefs.speakTimeAfterAlert,
                use24HourFormat = prefs.use24HourFormat
            )
            _activeAlertBanner.value = ActiveAlertBanner(
                id = "focus_done_${System.currentTimeMillis()}",
                title = "Focus Complete",
                message = "${finishedBlock.title} timer finished!",
                emoji = finishedBlock.emoji,
                isPreAlarm = false
            )
        }
    }

    private fun checkScheduledAlerts(todayKey: String, nowMins: Int) {
        // When backgrounded or locked, let RoutineAlarmReceiver -> AlarmAudioService
        // run inside a mediaPlayback ForegroundService with WakeLock so OEMs don't silence audio.
        if (!alertEngine.isAppInForeground()) return

        val appContext = getApplication<Application>()
        val state = uiState.value
        val todayBlocks = state.todayBlocks
        val prefs = state.preferences
        if (prefs.isDateMuted(todayKey)) return
        val voiceLang = prefs.voiceLanguage

        todayBlocks.forEach { block ->
            if (!block.reminderEnabled) return@forEach

            val effectivePreAlarm = if (!prefs.preAlarmEnabled) {
                0
            } else if (prefs.enforceGlobalPreAlarm && prefs.globalPreAlarmMinutes > 0) {
                prefs.globalPreAlarmMinutes
            } else {
                block.preAlarmMinutes
            }

            if (effectivePreAlarm > 0) {
                val preMinute = block.startMinutes - effectivePreAlarm
                if (preMinute >= 0 && nowMins == preMinute) {
                    val key = "pre_${block.id}_${todayKey}_$preMinute"
                    if (!ActiveAlertStore.isAlertAcknowledged(appContext, key) &&
                        alertEngine.markAlertFiredIfNew(key)
                    ) {
                        val msg = alertEngine.resolveBlockAnnouncementText(
                            title = block.title,
                            isPreAlarm = true,
                            preAlarmMinutes = effectivePreAlarm,
                            language = voiceLang,
                            blockCustomVoiceMessage = block.customVoiceMessage,
                            globalDefaultVoiceMessage = prefs.defaultVoiceMessage,
                            speakTimeAfterAlert = prefs.speakTimeAfterAlert,
                            use24HourFormat = prefs.use24HourFormat
                        )
                        val record = ActiveAlertRecord(
                            alertId = key,
                            notifId = kotlin.math.abs(key.hashCode()) % 800_000 + 10_000,
                            title = block.title,
                            subtitle = "Upcoming in ${effectivePreAlarm}m",
                            body = msg,
                            emoji = block.emoji,
                            customToneUri = block.customToneUri,
                            isLedgerReminder = false,
                            isPreAlarm = true,
                            preAlarmMinutes = effectivePreAlarm,
                            soundEnabled = block.alertSound,
                            vibrateEnabled = block.alertVibrate,
                            notificationEnabled = block.alertNotification,
                            voiceEnabled = block.alertVoice,
                            customSpoken = msg,
                            customVoiceMessage = block.customVoiceMessage,
                            isSnooze = false,
                            triggeredAtMillis = System.currentTimeMillis(),
                            acknowledged = false
                        )
                        ActiveAlertStore.triggerAndPersistAlert(appContext, record)
                        _activeAlertBanner.value = ActiveAlertBanner(
                            id = key,
                            title = "Upcoming in ${effectivePreAlarm}m",
                            message = msg,
                            emoji = block.emoji,
                            isPreAlarm = true
                        )
                    }
                }
            }

            // Start time alert check
            if (nowMins == block.startMinutes) {
                val key = "start_${block.id}_${todayKey}_${block.startMinutes}"
                if (!ActiveAlertStore.isAlertAcknowledged(appContext, key) &&
                    alertEngine.markAlertFiredIfNew(key)
                ) {
                    val msg = alertEngine.resolveBlockAnnouncementText(
                        title = block.title,
                        isPreAlarm = false,
                        preAlarmMinutes = 0,
                        language = voiceLang,
                        blockCustomVoiceMessage = block.customVoiceMessage,
                        globalDefaultVoiceMessage = prefs.defaultVoiceMessage,
                        speakTimeAfterAlert = prefs.speakTimeAfterAlert,
                        use24HourFormat = prefs.use24HourFormat
                    )
                    val record = ActiveAlertRecord(
                        alertId = key,
                        notifId = kotlin.math.abs(key.hashCode()) % 800_000 + 10_000,
                        title = block.title,
                        subtitle = "Time to Start",
                        body = msg,
                        emoji = block.emoji,
                        customToneUri = block.customToneUri,
                        isLedgerReminder = false,
                        isPreAlarm = false,
                        preAlarmMinutes = 0,
                        soundEnabled = block.alertSound,
                        vibrateEnabled = block.alertVibrate,
                        notificationEnabled = block.alertNotification,
                        voiceEnabled = block.alertVoice,
                        customSpoken = msg,
                        customVoiceMessage = block.customVoiceMessage,
                        isSnooze = false,
                        triggeredAtMillis = System.currentTimeMillis(),
                        acknowledged = false
                    )
                    ActiveAlertStore.triggerAndPersistAlert(appContext, record)
                    _activeAlertBanner.value = ActiveAlertBanner(
                        id = key,
                        title = "Time to Start",
                        message = msg,
                        emoji = block.emoji,
                        isPreAlarm = false
                    )
                }
            }
        }
    }

    fun blocksForDate(dateKey: String): List<TimeBlockEntity> {
        return repository.blocksForDate(uiState.value.allBlocks, dateKey)
    }

    // --- Date Navigation ---
    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun shiftSelectedDate(deltaDays: Int) {
        _selectedDateKey.value = DateTimeUtils.addDays(_selectedDateKey.value, deltaDays)
    }

    fun jumpToToday() {
        _selectedDateKey.value = DateTimeUtils.todayDateKey()
    }

    // --- Block Actions ---
    fun saveBlock(block: TimeBlockEntity) {
        viewModelScope.launch {
            repository.saveBlock(block)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            showMessage("Saved \"${block.title}\"")
        }
    }

    fun duplicateBlock(block: TimeBlockEntity) {
        viewModelScope.launch {
            repository.duplicateBlock(block)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            showMessage("Duplicated \"${block.title}\"")
        }
    }

    fun deleteBlock(block: TimeBlockEntity) {
        viewModelScope.launch {
            repository.deleteBlock(block.id)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            showMessage("Deleted \"${block.title}\"")
        }
    }

    fun toggleBlockCompletion(item: TimelineItem.BlockItem) {
        viewModelScope.launch {
            repository.toggleBlockCompletion(
                blockId = item.block.id,
                dateKey = uiState.value.selectedDateKey,
                currentlyCompleted = item.isCompleted
            )
            CadenceWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun toggleMuteDate(dateKey: String) {
        viewModelScope.launch {
            val currentlyMuted = uiState.value.preferences.isDateMuted(dateKey)
            val nextKey = if (currentlyMuted) "" else dateKey
            preferencesRepository.setMutedDateKey(nextKey)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            CadenceWidgetProvider.requestUpdate(getApplication())
            showMessage(
                if (currentlyMuted) {
                    "Alarms resumed for ${DateTimeUtils.formatDateHeader(dateKey)}"
                } else {
                    "Holiday mode ON — Alarms paused for ${DateTimeUtils.formatDateHeader(dateKey)}"
                }
            )
        }
    }

    // --- Quick Shift / Delay ---
    fun applyQuickShift(
        scope: ShiftScope,
        deltaMinutes: Int,
        selectedIds: Set<String>
    ) {
        if (deltaMinutes == 0) return
        viewModelScope.launch {
            val state = uiState.value
            val blocksOnDate = state.selectedDayBlocks
            val isToday = state.selectedDateKey == state.todayDateKey
            val targets = when (scope) {
                ShiftScope.ALL -> blocksOnDate
                ShiftScope.REMAINING -> {
                    if (isToday) {
                        blocksOnDate.filter { it.endMinutes > state.currentMinutesOfDay }
                    } else {
                        blocksOnDate
                    }
                }
                ShiftScope.SELECTED -> blocksOnDate.filter { selectedIds.contains(it.id) }
            }
            if (targets.isEmpty()) {
                showMessage("No matching blocks to shift.")
                return@launch
            }
            repository.shiftBlocks(targets, deltaMinutes)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            val sign = if (deltaMinutes > 0) "+" else ""
            showMessage("Shifted ${targets.size} block(s) by ${sign}${deltaMinutes}m")
        }
    }

    // --- Day Templates ---
    fun saveCurrentDayAsTemplate(name: String, description: String, emoji: String) {
        val blocks = uiState.value.selectedDayBlocks
        if (blocks.isEmpty()) {
            showMessage("Add at least one block before saving a Day Template.")
            return
        }
        viewModelScope.launch {
            repository.saveDayAsTemplate(name, description, emoji, blocks)
            showMessage("Saved template \"$name\" (${blocks.size} blocks)")
        }
    }

    fun saveCustomTemplate(
        existingId: String?,
        name: String,
        description: String,
        emoji: String,
        blocks: List<TemplateBlockDto>
    ) {
        if (name.isBlank()) {
            showMessage("Enter a template name.")
            return
        }
        viewModelScope.launch {
            repository.saveCustomTemplate(existingId, name, description, emoji, blocks)
            showMessage("Saved template \"$name\"")
        }
    }

    fun createEmptyTemplate(
        name: String,
        description: String,
        emoji: String
    ): String {
        val newId = UUID.randomUUID().toString()
        val trimmed = name.trim().ifBlank { "New Template" }
        viewModelScope.launch {
            repository.saveCustomTemplate(newId, trimmed, description, emoji, emptyList())
            showMessage("Created template \"$trimmed\"")
        }
        return newId
    }

    fun applyTemplateToDate(
        template: DayTemplateUiModel,
        targetDateKey: String,
        replaceExistingOneTime: Boolean
    ) {
        viewModelScope.launch {
            repository.applyTemplateToDate(template, targetDateKey, replaceExistingOneTime)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            _selectedDateKey.value = targetDateKey
            showMessage("Applied \"${template.entity.name}\" to ${DateTimeUtils.formatDateHeader(targetDateKey)}")
        }
    }

    fun applyTemplateToWeekdays(
        template: DayTemplateUiModel,
        weekdays: Set<Int>,
        startDateKey: String
    ) {
        viewModelScope.launch {
            repository.applyTemplateToWeekdays(template, weekdays, startDateKey)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            val labels = weekdays.sorted().joinToString(", ") { DateTimeUtils.weekdayLabelShort(it) }
            showMessage("Scheduled \"${template.entity.name}\" on $labels")
        }
    }

    fun syncTemplateToSchedule(template: DayTemplateUiModel) {
        viewModelScope.launch {
            val syncedCount = repository.syncTemplateToSchedule(template)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            CadenceWidgetProvider.requestUpdate(getApplication())
            showMessage(
                if (syncedCount > 0) {
                    "Synced \"${template.entity.name}\" ($syncedCount schedule blocks updated)"
                } else {
                    "Apply \"${template.entity.name}\" to Schedule first before syncing"
                }
            )
        }
    }

    fun deleteTemplate(template: DayTemplateUiModel) {
        viewModelScope.launch {
            repository.deleteTemplate(template.entity.id)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            showMessage("Deleted template \"${template.entity.name}\" & its applied blocks")
        }
    }

    // --- Tag Management ---
    fun saveTag(id: String?, name: String, emoji: String, colorHex: String) {
        viewModelScope.launch {
            val trimmed = name.trim()
            if (trimmed.isEmpty()) return@launch
            val existing = uiState.value.tags.firstOrNull { it.id == id }
            val tag = TagEntity(
                id = id ?: "tag_${UUID.randomUUID().toString().take(8)}",
                name = trimmed,
                emoji = emoji.ifBlank { "🏷️" },
                colorHex = colorHex,
                isDefault = existing?.isDefault ?: false,
                sortOrder = existing?.sortOrder ?: uiState.value.tags.size
            )
            repository.saveTag(tag)
            showMessage("Saved tag \"$trimmed\"")
        }
    }

    fun deleteTag(tag: TagEntity) {
        viewModelScope.launch {
            if (uiState.value.tags.size <= 1) {
                showMessage("Keep at least one tag.")
                return@launch
            }
            repository.deleteTag(tag.id)
            showMessage("Removed tag \"${tag.name}\"")
        }
    }

    // --- Focus Timer ---
    fun openFocusTimer(block: TimeBlockEntity) {
        val state = uiState.value
        val isToday = state.selectedDateKey == state.todayDateKey
        val seconds = if (isToday && state.currentMinutesOfDay in block.startMinutes until block.endMinutes) {
            ((block.endMinutes - state.currentMinutesOfDay) * 60).coerceAtLeast(60)
        } else {
            block.durationMinutes * 60
        }
        _focusTimer.value = FocusTimerState(
            block = block,
            totalSeconds = seconds,
            remainingSeconds = seconds,
            isRunning = true
        )
    }

    fun closeFocusTimer() {
        _focusTimer.value = FocusTimerState()
    }

    fun toggleFocusTimerRunning() {
        _focusTimer.update {
            if (it.remainingSeconds == 0) {
                it.copy(remainingSeconds = it.totalSeconds, isRunning = true)
            } else {
                it.copy(isRunning = !it.isRunning)
            }
        }
    }

    fun resetFocusTimer() {
        _focusTimer.update {
            it.copy(remainingSeconds = it.totalSeconds, isRunning = false)
        }
    }

    fun extendFocusTimer(extraMinutes: Int) {
        val addSec = extraMinutes * 60
        _focusTimer.update {
            it.copy(
                totalSeconds = it.totalSeconds + addSec,
                remainingSeconds = it.remainingSeconds + addSec
            )
        }
    }

    fun markFocusBlockComplete() {
        val block = _focusTimer.value.block ?: return
        viewModelScope.launch {
            repository.toggleBlockCompletion(
                blockId = block.id,
                dateKey = uiState.value.selectedDateKey,
                currentlyCompleted = false
            )
            val prefs = uiState.value.preferences
            alertEngine.triggerCompletionAlert(
                title = block.title,
                voiceLanguage = prefs.voiceLanguage,
                alertTone = prefs.selectedTone,
                preferredVoiceName = prefs.preferredVoiceName,
                chimeEnabled = prefs.chimeEnabled,
                voiceEnabled = prefs.voiceAlertEnabled,
                systemRingtoneEnabled = prefs.systemRingtoneEnabled,
                systemRingtoneUri = prefs.systemRingtoneUri,
                flashEnabled = prefs.flashAlertEnabled,
                speakTimeAfterAlert = prefs.speakTimeAfterAlert,
                use24HourFormat = prefs.use24HourFormat
            )
            _focusTimer.value = FocusTimerState()
            showMessage("Completed \"${block.title}\"!")
        }
    }

    // --- Preferences & Alert Testing ---
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setVoiceLanguage(language: VoiceLanguage) {
        viewModelScope.launch {
            preferencesRepository.setVoiceLanguage(language)
            showMessage("Voice set to ${language.displayName}")
        }
    }

    fun setAlertTone(tone: AlertTone) {
        viewModelScope.launch {
            preferencesRepository.setAlertTone(tone)
            alertEngine.previewTone(tone)
            showMessage("Built-in tone: ${tone.displayName}")
        }
    }

    fun setGlobalPreAlarmMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setGlobalPreAlarmMinutes(minutes)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            showMessage(
                if (minutes == 0) "Global pre-alarm set to exact start time"
                else "Pre-alarm set to ${minutes}m before every block"
            )
        }
    }

    fun setEnforceGlobalPreAlarm(enforce: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setEnforceGlobalPreAlarm(enforce)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
        }
    }

    fun setPreAlarmEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPreAlarmEnabled(enabled)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            showMessage(if (enabled) "Pre-alarm timing enabled" else "Pre-alarm timing turned off")
        }
    }

    fun setChimeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setChimeEnabled(enabled)
            if (!enabled) alertEngine.stopActivePlayback()
            showMessage(if (enabled) "Step 1: Built-in Chime enabled" else "Step 1: Built-in Chime turned off")
        }
    }

    fun setVoiceAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVoiceAlertEnabled(enabled)
            if (!enabled) alertEngine.stopActivePlayback()
            showMessage(if (enabled) "Step 3: Voice (TTS) enabled" else "Step 3: Voice (TTS) turned off")
        }
    }

    fun setSpeakTimeAfterAlert(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSpeakTimeAfterAlert(enabled)
            showMessage(
                if (enabled) "Speak current time after alert turned ON"
                else "Speak current time after alert turned OFF"
            )
        }
    }

    fun setDefaultVoiceMessage(message: String) {
        viewModelScope.launch {
            val cleaned = message.trim()
            preferencesRepository.setDefaultVoiceMessage(cleaned)
            showMessage(
                if (cleaned.isBlank()) "Default voice alert message reset to automatic"
                else "Saved default voice alert message for all blocks"
            )
        }
    }

    fun setSystemRingtoneEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSystemRingtoneEnabled(enabled)
            if (!enabled) alertEngine.stopActivePlayback()
            showMessage(if (enabled) "Step 2: Selected Tone enabled" else "Step 2: Selected Tone turned off")
        }
    }

    fun setSystemRingtone(uriString: String) {
        viewModelScope.launch {
            val title = alertEngine.getRingtoneTitle(uriString)
            preferencesRepository.setSystemRingtone(uriString, title)
            alertEngine.previewSystemRingtone(uriString)
            showMessage("Selected tone ready: $title")
        }
    }

    fun stopAudioPlayback() {
        alertEngine.stopActivePlayback()
    }

    fun setFlashAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setFlashAlertEnabled(enabled)
            showMessage(if (enabled) "Camera flash alert enabled" else "Camera flash alert turned off")
        }
    }

    fun setPreferredVoiceName(voiceName: String) {
        viewModelScope.launch {
            preferencesRepository.setPreferredVoiceName(voiceName)
            val lang = uiState.value.preferences.voiceLanguage
            val sample = if (lang == VoiceLanguage.HI_IN) "नमस्ते, यह आपकी नई आवाज़ है।" else "Hi there, this is your selected voice."
            alertEngine.speak(sample, lang, voiceName)
        }
    }

    fun getAvailableVoices(language: VoiceLanguage): List<VoiceProfileOption> {
        return alertEngine.getRealisticVoicesForLanguage(language)
    }

    fun setUse24HourFormat(use24h: Boolean) {
        viewModelScope.launch { preferencesRepository.setUse24HourFormat(use24h) }
    }

    fun testVoiceAndSound() {
        val prefs = uiState.value.preferences
        alertEngine.testVoiceAndSound(
            voiceLanguage = prefs.voiceLanguage,
            alertTone = prefs.selectedTone,
            preferredVoiceName = prefs.preferredVoiceName,
            chimeEnabled = prefs.chimeEnabled,
            voiceEnabled = prefs.voiceAlertEnabled,
            systemRingtoneEnabled = prefs.systemRingtoneEnabled,
            systemRingtoneUri = prefs.systemRingtoneUri,
            flashEnabled = prefs.flashAlertEnabled,
            defaultVoiceMessage = prefs.defaultVoiceMessage,
            speakTimeAfterAlert = prefs.speakTimeAfterAlert,
            use24HourFormat = prefs.use24HourFormat
        )
        val activeStages = buildList {
            if (prefs.chimeEnabled) add("1. ${prefs.selectedTone.displayName}")
            if (prefs.systemRingtoneEnabled) add("2. ${prefs.systemRingtoneTitle}")
            if (prefs.voiceAlertEnabled) add("3. Voice (${prefs.voiceLanguage.displayName})")
        }
        val flowText = if (activeStages.isEmpty()) {
            "All 3 audio stages are OFF — enable Chime, Tone, or Voice in Settings"
        } else {
            activeStages.joinToString(" → ")
        }
        _activeAlertBanner.value = ActiveAlertBanner(
            id = "test_${System.currentTimeMillis()}",
            title = if (activeStages.isEmpty()) "🔕 Silent Alert" else "🔔 Sequential Alert (${activeStages.size}/3)",
            message = flowText,
            emoji = "🔔",
            isPreAlarm = true
        )
    }

    fun readAndStopActiveAlarm() {
        val appContext = getApplication<Application>()
        val targetId = _activeAlertBanner.value?.id.orEmpty()
        ActiveAlertStore.acknowledgeAlert(appContext, targetId)
        try {
            appContext.startService(AlarmAudioService.createReadAndStopIntent(appContext, targetId))
        } catch (_: Exception) {
        }
        alertEngine.stopActivePlayback()
        _activeAlertBanner.value = null
    }

    fun dismissAlertBanner() {
        if (_activeAlertBanner.value?.id?.startsWith("test_") == true) {
            alertEngine.stopActivePlayback()
        }
        _activeAlertBanner.value = null
    }

    // --- JSON Export / Import ---
    suspend fun generateBackupJson(): String = repository.exportToJson()

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            val result = repository.importFromJson(json)
            result.fold(
                onSuccess = {
                    RoutineAlarmScheduler.rescheduleAll(getApplication())
                    showMessage(it)
                },
                onFailure = { showMessage(it.message ?: "Failed to import JSON") }
            )
        }
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun clearMessage() {
        _statusMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
    }
}
