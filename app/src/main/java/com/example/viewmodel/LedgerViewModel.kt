package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CadenceDatabase
import com.example.data.LedgerAnalyticsRange
import com.example.data.LedgerAnalyticsSnapshot
import com.example.data.LedgerLineItemDto
import com.example.data.LedgerPartyEntity
import com.example.data.LedgerReminderEntity
import com.example.data.LedgerRepository
import com.example.data.LedgerTransactionEntity
import com.example.data.LedgerTransactionUiModel
import com.example.data.LedgerTxType
import com.example.data.PartyFilter
import com.example.data.PartyLedgerSummary
import com.example.data.PreferencesRepository
import com.example.data.UserPreferences
import com.example.alarm.ActiveAlertRecord
import com.example.alarm.ActiveAlertStore
import com.example.alarm.AlarmAudioService
import com.example.alarm.RoutineAlarmScheduler
import com.example.util.AlertEngine
import com.example.util.CurrencyUtils
import com.example.util.DateTimeUtils
import com.example.util.ReceiptDocument
import com.example.util.ReceiptGenerator
import com.example.util.VoiceLanguage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class LedgerUiState(
    val parties: List<PartyLedgerSummary> = emptyList(),
    val filteredParties: List<PartyLedgerSummary> = emptyList(),
    val searchQuery: String = "",
    val partyFilter: PartyFilter = PartyFilter.ALL,
    val selectedPartyId: String? = null,
    val selectedPartySummary: PartyLedgerSummary? = null,
    val selectedPartyTransactions: List<LedgerTransactionUiModel> = emptyList(),
    val totalToReceive: Double = 0.0,
    val totalToPay: Double = 0.0,
    val analyticsRange: LedgerAnalyticsRange = LedgerAnalyticsRange.SEVEN_DAYS,
    val analytics: LedgerAnalyticsSnapshot = LedgerAnalyticsSnapshot(),
    val reminders: List<LedgerReminderEntity> = emptyList(),
    val pendingRemindersCount: Int = 0,
    val preferences: UserPreferences = UserPreferences(),
    val activeReceipt: ReceiptDocument? = null,
    val activeReminderBanner: ActiveAlertBanner? = null,
    val statusMessage: String? = null
) {
    val netOverallBalance: Double get() = totalToReceive - totalToPay
}

class LedgerViewModel(application: Application) : AndroidViewModel(application) {

    private val database = CadenceDatabase.getInstance(application)
    private val preferencesRepository = PreferencesRepository(application)
    private val repository = LedgerRepository(database.ledgerDao())
    private val alertEngine = AlertEngine.getInstance(application)

    private val _searchQuery = MutableStateFlow("")
    private val _partyFilter = MutableStateFlow(PartyFilter.ALL)
    private val _selectedPartyId = MutableStateFlow<String?>(null)
    private val _analyticsRange = MutableStateFlow(LedgerAnalyticsRange.SEVEN_DAYS)
    private val _activeReceipt = MutableStateFlow<ReceiptDocument?>(null)
    private val _activeReminderBanner = MutableStateFlow<ActiveAlertBanner?>(null)
    private val _statusMessage = MutableStateFlow<String?>(null)

    private data class LedgerCoreData(
        val parties: List<LedgerPartyEntity>,
        val transactions: List<LedgerTransactionEntity>,
        val txModelsByParty: Map<String, List<LedgerTransactionUiModel>>,
        val reminders: List<LedgerReminderEntity>,
        val prefs: UserPreferences
    )

    private val coreFlow = combine(
        repository.partiesFlow,
        repository.transactionsFlow,
        repository.observeTransactionUiModels(),
        repository.remindersFlow,
        preferencesRepository.preferencesFlow
    ) { parties, txs, txModels, reminders, prefs ->
        LedgerCoreData(parties, txs, txModels, reminders, prefs)
    }

    private data class FilterState(
        val query: String,
        val filter: PartyFilter,
        val selectedPartyId: String?,
        val analyticsRange: LedgerAnalyticsRange
    )

    private val filterFlow = combine(
        _searchQuery,
        _partyFilter,
        _selectedPartyId,
        _analyticsRange
    ) { q, f, pid, range ->
        FilterState(q, f, pid, range)
    }

    val uiState: StateFlow<LedgerUiState> = combine(
        coreFlow,
        filterFlow,
        _activeReceipt,
        _activeReminderBanner,
        _statusMessage
    ) { core, filters, receipt, banner, msg ->
        val summaries = repository.buildPartySummaries(core.parties, core.transactions)
        val totalReceive = summaries.filter { it.netBalance > 0.005 }.sumOf { it.netBalance }
        val totalPay = summaries.filter { it.netBalance < -0.005 }.sumOf { -it.netBalance }

        val filtered = summaries.filter { summary ->
            val matchesQuery = filters.query.isBlank() ||
                summary.party.name.contains(filters.query, ignoreCase = true) ||
                summary.party.phone.contains(filters.query, ignoreCase = true) ||
                summary.party.category.contains(filters.query, ignoreCase = true)
            val matchesFilter = when (filters.filter) {
                PartyFilter.ALL -> true
                PartyFilter.TO_RECEIVE -> summary.netBalance > 0.005
                PartyFilter.TO_PAY -> summary.netBalance < -0.005
                PartyFilter.SETTLED -> kotlin.math.abs(summary.netBalance) <= 0.005
            }
            matchesQuery && matchesFilter
        }

        val selectedSummary = filters.selectedPartyId?.let { pid ->
            summaries.firstOrNull { it.party.id == pid }
        }
        val selectedTxs = filters.selectedPartyId?.let { pid ->
            core.txModelsByParty[pid].orEmpty()
        } ?: emptyList()

        val analytics = repository.computeAnalytics(
            range = filters.analyticsRange,
            parties = core.parties,
            transactions = core.transactions
        )

        LedgerUiState(
            parties = summaries,
            filteredParties = filtered,
            searchQuery = filters.query,
            partyFilter = filters.filter,
            selectedPartyId = filters.selectedPartyId,
            selectedPartySummary = selectedSummary,
            selectedPartyTransactions = selectedTxs,
            totalToReceive = totalReceive,
            totalToPay = totalPay,
            analyticsRange = filters.analyticsRange,
            analytics = analytics,
            reminders = core.reminders,
            pendingRemindersCount = core.reminders.count { !it.isCompleted },
            preferences = core.prefs,
            activeReceipt = receipt,
            activeReminderBanner = banner,
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LedgerUiState()
    )

    init {
        startReminderLoop()
    }

    private fun startReminderLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                if (!alertEngine.isAppInForeground()) continue
                val appContext = getApplication<Application>()
                val today = DateTimeUtils.todayDateKey()
                val nowMins = DateTimeUtils.currentMinutesOfDay()
                val state = uiState.value
                val prefs = state.preferences

                state.reminders.forEach { reminder ->
                    if (reminder.isCompleted || !reminder.alertEnabled) return@forEach
                    if (reminder.dateKey == today && reminder.timeMinutes == nowMins) {
                        val fireKey = "lrem_${reminder.id}_${today}_$nowMins"
                        if (!ActiveAlertStore.isAlertAcknowledged(appContext, fireKey) &&
                            alertEngine.markAlertFiredIfNew(fireKey)
                        ) {
                            val amountText = if (reminder.amount > 0.01) {
                                " (${CurrencyUtils.formatRupees(reminder.amount)})"
                            } else ""
                            val body = buildString {
                                append(reminder.title)
                                append(amountText)
                                if (reminder.description.isNotBlank()) {
                                    append(" — ${reminder.description}")
                                }
                            }
                            val spoken = if (prefs.voiceLanguage == VoiceLanguage.HI_IN) {
                                "पैसे का रिमाइंडर: ${reminder.title}${if (reminder.amount > 0.01) ", राशि ${Math.round(reminder.amount)} रुपये" else ""}।"
                            } else {
                                "Payment reminder: ${reminder.title}${if (reminder.amount > 0.01) ", amount ${CurrencyUtils.formatRupees(reminder.amount)}" else ""}."
                            }
                            val record = ActiveAlertRecord(
                                alertId = fireKey,
                                notifId = kotlin.math.abs(fireKey.hashCode()) % 800_000 + 10_000,
                                title = reminder.title,
                                subtitle = "Payment Reminder",
                                body = body,
                                emoji = "💰",
                                customToneUri = "",
                                isLedgerReminder = true,
                                isPreAlarm = false,
                                preAlarmMinutes = 0,
                                soundEnabled = true,
                                vibrateEnabled = true,
                                notificationEnabled = true,
                                voiceEnabled = reminder.alertVoice,
                                customSpoken = spoken,
                                isSnooze = false,
                                triggeredAtMillis = System.currentTimeMillis(),
                                acknowledged = false
                            )
                            ActiveAlertStore.triggerAndPersistAlert(appContext, record)
                            _activeReminderBanner.value = ActiveAlertBanner(
                                id = fireKey,
                                title = "Payment Reminder",
                                message = body,
                                emoji = "💰",
                                isPreAlarm = false
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Filters & Selection ---
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setPartyFilter(filter: PartyFilter) {
        _partyFilter.value = filter
    }

    fun selectParty(partyId: String?) {
        _selectedPartyId.value = partyId
    }

    fun setAnalyticsRange(range: LedgerAnalyticsRange) {
        _analyticsRange.value = range
    }

    // --- Party CRUD ---
    fun saveParty(
        existingId: String?,
        name: String,
        phone: String,
        category: String,
        notes: String
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val party = LedgerPartyEntity(
                id = existingId ?: UUID.randomUUID().toString(),
                name = trimmed,
                phone = phone.trim(),
                category = category.ifBlank { "Customer" },
                notes = notes.trim()
            )
            repository.saveParty(party)
            if (existingId == null) {
                _selectedPartyId.value = party.id
            }
            showMessage("Saved ledger \"$trimmed\"")
        }
    }

    fun deleteParty(party: LedgerPartyEntity) {
        viewModelScope.launch {
            repository.deleteParty(party.id)
            if (_selectedPartyId.value == party.id) {
                _selectedPartyId.value = null
            }
            showMessage("Deleted ledger \"${party.name}\"")
        }
    }

    // --- Transaction CRUD ---
    fun saveTransaction(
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
    ) {
        if (amount <= 0.0) {
            showMessage("Please enter an amount greater than 0.")
            return
        }
        viewModelScope.launch {
            repository.saveTransaction(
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
            showMessage("Saved ${type.shortLabel} entry (${CurrencyUtils.formatRupees(amount)})")
        }
    }

    fun deleteTransaction(tx: LedgerTransactionEntity) {
        viewModelScope.launch {
            repository.deleteTransaction(tx.id)
            showMessage("Deleted entry")
        }
    }

    // --- Reminder CRUD ---
    fun saveReminder(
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
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val reminder = LedgerReminderEntity(
                id = existingId ?: UUID.randomUUID().toString(),
                partyId = partyId,
                partyName = partyName.trim(),
                partyPhone = partyPhone.trim(),
                title = title.trim(),
                description = description.trim(),
                amount = amount.coerceAtLeast(0.0),
                dateKey = dateKey,
                timeMinutes = timeMinutes.coerceIn(0, 1439),
                isCompleted = false,
                alertEnabled = alertEnabled,
                alertVoice = alertVoice
            )
            repository.saveReminder(reminder)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            showMessage("Saved reminder \"${reminder.title}\"")
        }
    }

    fun toggleReminderCompleted(reminder: LedgerReminderEntity) {
        viewModelScope.launch {
            repository.toggleReminderCompleted(reminder)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
        }
    }

    fun snoozeReminderOneDay(reminder: LedgerReminderEntity) {
        viewModelScope.launch {
            val nextDate = DateTimeUtils.addDays(reminder.dateKey, 1)
            repository.saveReminder(reminder.copy(dateKey = nextDate, isCompleted = false))
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            showMessage("Snoozed to ${DateTimeUtils.formatDateHeader(nextDate)}")
        }
    }

    fun deleteReminder(reminder: LedgerReminderEntity) {
        viewModelScope.launch {
            repository.deleteReminder(reminder.id)
            RoutineAlarmScheduler.rescheduleAll(getApplication())
            showMessage("Deleted reminder")
        }
    }

    // --- Receipts ---
    fun openTransactionReceipt(party: LedgerPartyEntity, txModel: LedgerTransactionUiModel) {
        _activeReceipt.value = ReceiptGenerator.buildTransactionReceipt(
            party = party,
            txModel = txModel,
            use24h = uiState.value.preferences.use24HourFormat
        )
    }

    fun openPartyStatementReceipt(summary: PartyLedgerSummary) {
        _activeReceipt.value = ReceiptGenerator.buildPartyStatementReceipt(
            party = summary.party,
            totalGave = summary.totalGave,
            totalGot = summary.totalGot,
            txCount = summary.transactionCount
        )
    }

    fun openCustomReceipt(doc: ReceiptDocument) {
        _activeReceipt.value = doc
    }

    fun closeReceipt() {
        _activeReceipt.value = null
    }

    fun setLedgerPin(pin: String) {
        viewModelScope.launch {
            preferencesRepository.setLedgerPin(pin)
            showMessage("Hisab Book PIN lock enabled")
        }
    }

    fun clearLedgerPin() {
        viewModelScope.launch {
            preferencesRepository.clearLedgerPin()
            showMessage("Hisab Book PIN lock removed")
        }
    }

    fun readAndStopReminderAlarm() {
        val appContext = getApplication<Application>()
        val targetId = _activeReminderBanner.value?.id.orEmpty()
        ActiveAlertStore.acknowledgeAlert(appContext, targetId)
        try {
            appContext.startService(AlarmAudioService.createReadAndStopIntent(appContext, targetId))
        } catch (_: Exception) {
        }
        alertEngine.stopActivePlayback()
        _activeReminderBanner.value = null
    }

    fun dismissReminderBanner() {
        _activeReminderBanner.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun clearMessage() {
        _statusMessage.value = null
    }
}
