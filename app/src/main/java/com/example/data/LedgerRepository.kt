package com.example.data

import com.example.util.DateTimeUtils
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar
import java.util.UUID

class LedgerRepository(
    private val ledgerDao: LedgerDao
) {
    private val moshi: Moshi = Moshi.Builder().build()
    private val lineItemAdapter = moshi.adapter(LedgerLineItemWrapper::class.java)

    val partiesFlow: Flow<List<LedgerPartyEntity>> = ledgerDao.observeParties()
    val transactionsFlow: Flow<List<LedgerTransactionEntity>> = ledgerDao.observeAllTransactions()
    val remindersFlow: Flow<List<LedgerReminderEntity>> = ledgerDao.observeReminders()

    fun observeTransactionUiModels(): Flow<Map<String, List<LedgerTransactionUiModel>>> {
        return transactionsFlow.map { allTxs ->
            buildPartyTransactionModels(allTxs)
        }
    }

    suspend fun saveParty(party: LedgerPartyEntity) = ledgerDao.upsertParty(party)

    suspend fun deleteParty(partyId: String) {
        ledgerDao.deleteTransactionsForParty(partyId)
        ledgerDao.deletePartyById(partyId)
    }

    suspend fun saveTransaction(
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
        val cleanItems = items.filter { it.name.isNotBlank() && it.rate >= 0.0 && it.quantity > 0.0 }
        val tx = LedgerTransactionEntity(
            id = existingId ?: UUID.randomUUID().toString(),
            partyId = partyId,
            type = type.name,
            amount = amount.coerceAtLeast(0.0),
            title = title.trim(),
            notes = notes.trim(),
            dateKey = dateKey,
            timeMinutes = timeMinutes.coerceIn(0, 1439),
            itemsJson = encodeItems(cleanItems),
            createdAt = createdAt ?: System.currentTimeMillis()
        )
        ledgerDao.upsertTransaction(tx)
    }

    suspend fun deleteTransaction(txId: String) = ledgerDao.deleteTransactionById(txId)

    suspend fun saveReminder(reminder: LedgerReminderEntity) = ledgerDao.upsertReminder(reminder)

    suspend fun toggleReminderCompleted(reminder: LedgerReminderEntity) {
        ledgerDao.upsertReminder(reminder.copy(isCompleted = !reminder.isCompleted))
    }

    suspend fun deleteReminder(id: String) = ledgerDao.deleteReminderById(id)

    fun encodeItems(items: List<LedgerLineItemDto>): String {
        return lineItemAdapter.toJson(LedgerLineItemWrapper(items))
    }

    fun decodeItems(json: String): List<LedgerLineItemDto> {
        return try {
            lineItemAdapter.fromJson(json)?.items ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun buildPartySummaries(
        parties: List<LedgerPartyEntity>,
        transactions: List<LedgerTransactionEntity>
    ): List<PartyLedgerSummary> {
        val grouped = transactions.groupBy { it.partyId }
        return parties.map { party ->
            val txs = grouped[party.id].orEmpty()
            var gave = 0.0
            var got = 0.0
            var lastTs = party.createdAt
            txs.forEach { tx ->
                if (tx.parsedType() == LedgerTxType.GAVE) gave += tx.amount else got += tx.amount
                if (tx.createdAt > lastTs) lastTs = tx.createdAt
            }
            PartyLedgerSummary(
                party = party,
                totalGave = gave,
                totalGot = got,
                transactionCount = txs.size,
                lastActivityTimestamp = lastTs
            )
        }.sortedByDescending { it.lastActivityTimestamp }
    }

    fun buildPartyTransactionModels(
        allTxs: List<LedgerTransactionEntity>
    ): Map<String, List<LedgerTransactionUiModel>> {
        val byParty = allTxs.groupBy { it.partyId }
        val result = mutableMapOf<String, List<LedgerTransactionUiModel>>()

        byParty.forEach { (partyId, txs) ->
            // Sort oldest -> newest to compute running balance, then return newest -> oldest for display
            val chronological = txs.sortedWith(
                compareBy<LedgerTransactionEntity> { it.dateKey }
                    .thenBy { it.timeMinutes }
                    .thenBy { it.createdAt }
            )
            var running = 0.0
            val models = chronological.map { tx ->
                running = if (tx.parsedType() == LedgerTxType.GAVE) {
                    running + tx.amount
                } else {
                    running - tx.amount
                }
                LedgerTransactionUiModel(
                    entity = tx,
                    items = decodeItems(tx.itemsJson),
                    runningBalanceAfter = running
                )
            }
            result[partyId] = models.reversed()
        }
        return result
    }

    fun computeAnalytics(
        range: LedgerAnalyticsRange,
        parties: List<LedgerPartyEntity>,
        transactions: List<LedgerTransactionEntity>,
        todayKey: String = DateTimeUtils.todayDateKey()
    ): LedgerAnalyticsSnapshot {
        val partiesById = parties.associateBy { it.id }

        val filteredTxs = when (range) {
            LedgerAnalyticsRange.TODAY -> transactions.filter { it.dateKey == todayKey }
            LedgerAnalyticsRange.SEVEN_DAYS -> {
                val keys = DateTimeUtils.last7DateKeys(todayKey).toSet()
                transactions.filter { keys.contains(it.dateKey) }
            }
            LedgerAnalyticsRange.MONTH -> {
                val monthPrefix = todayKey.take(7) // "YYYY-MM"
                transactions.filter { it.dateKey.startsWith(monthPrefix) }
            }
            LedgerAnalyticsRange.ALL_TIME -> transactions
        }

        var totalGave = 0.0
        var totalGot = 0.0
        filteredTxs.forEach { tx ->
            if (tx.parsedType() == LedgerTxType.GAVE) totalGave += tx.amount else totalGot += tx.amount
        }

        val bars: List<LedgerPeriodBar> = when (range) {
            LedgerAnalyticsRange.TODAY -> {
                // Morning, Afternoon, Evening, Night buckets
                val buckets = listOf(
                    "Morning" to (0 until 12 * 60),
                    "Afternoon" to (12 * 60 until 17 * 60),
                    "Evening" to (17 * 60 until 21 * 60),
                    "Night" to (21 * 60..1440)
                )
                buckets.map { (label, minRange) ->
                    val bucketTxs = filteredTxs.filter { it.timeMinutes in minRange }
                    LedgerPeriodBar(
                        label = label,
                        gaveAmount = bucketTxs.filter { it.parsedType() == LedgerTxType.GAVE }.sumOf { it.amount },
                        gotAmount = bucketTxs.filter { it.parsedType() == LedgerTxType.GOT }.sumOf { it.amount }
                    )
                }
            }

            LedgerAnalyticsRange.SEVEN_DAYS -> {
                DateTimeUtils.last7DateKeys(todayKey).map { dk ->
                    val dayTxs = filteredTxs.filter { it.dateKey == dk }
                    LedgerPeriodBar(
                        label = DateTimeUtils.formatShortWeekday(dk).take(3),
                        gaveAmount = dayTxs.filter { it.parsedType() == LedgerTxType.GAVE }.sumOf { it.amount },
                        gotAmount = dayTxs.filter { it.parsedType() == LedgerTxType.GOT }.sumOf { it.amount }
                    )
                }
            }

            LedgerAnalyticsRange.MONTH -> {
                // Split current month into 4 weeks: W1 (1-7), W2 (8-14), W3 (15-21), W4 (22-31)
                val weekRanges = listOf("W1" to (1..7), "W2" to (8..14), "W3" to (15..21), "W4" to (22..31))
                weekRanges.map { (label, dayRange) ->
                    val weekTxs = filteredTxs.filter { tx ->
                        val dayNum = tx.dateKey.takeLast(2).toIntOrNull() ?: 1
                        dayNum in dayRange
                    }
                    LedgerPeriodBar(
                        label = label,
                        gaveAmount = weekTxs.filter { it.parsedType() == LedgerTxType.GAVE }.sumOf { it.amount },
                        gotAmount = weekTxs.filter { it.parsedType() == LedgerTxType.GOT }.sumOf { it.amount }
                    )
                }
            }

            LedgerAnalyticsRange.ALL_TIME -> {
                // Last 6 months
                val cal = Calendar.getInstance()
                val monthKeys = (-5..0).map { offset ->
                    val c = (cal.clone() as Calendar).apply { add(Calendar.MONTH, offset) }
                    val ym = String.format(
                        java.util.Locale.US,
                        "%04d-%02d",
                        c.get(Calendar.YEAR),
                        c.get(Calendar.MONTH) + 1
                    )
                    val label = java.text.SimpleDateFormat("MMM", java.util.Locale.getDefault()).format(c.time)
                    ym to label
                }
                monthKeys.map { (ym, label) ->
                    val mTxs = filteredTxs.filter { it.dateKey.startsWith(ym) }
                    LedgerPeriodBar(
                        label = label,
                        gaveAmount = mTxs.filter { it.parsedType() == LedgerTxType.GAVE }.sumOf { it.amount },
                        gotAmount = mTxs.filter { it.parsedType() == LedgerTxType.GOT }.sumOf { it.amount }
                    )
                }
            }
        }

        val topParties = filteredTxs
            .groupBy { it.partyId }
            .mapNotNull { (pid, pTxs) ->
                val party = partiesById[pid] ?: return@mapNotNull null
                val pGave = pTxs.filter { it.parsedType() == LedgerTxType.GAVE }.sumOf { it.amount }
                val pGot = pTxs.filter { it.parsedType() == LedgerTxType.GOT }.sumOf { it.amount }
                PartyBreakdownStat(
                    partyName = party.name,
                    netBalance = pGave - pGot,
                    totalVolume = pGave + pGot
                )
            }
            .sortedByDescending { it.totalVolume }
            .take(6)

        return LedgerAnalyticsSnapshot(
            totalGave = totalGave,
            totalGot = totalGot,
            transactionCount = filteredTxs.size,
            periodBars = bars,
            topParties = topParties
        )
    }
}
