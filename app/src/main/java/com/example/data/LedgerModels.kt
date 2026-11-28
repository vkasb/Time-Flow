package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass
import java.util.UUID

enum class LedgerTxType(val label: String, val shortLabel: String) {
    GAVE("You Gave (Udhar Diya)", "Gave / Diya"),
    GOT("You Got (Jama / Liya)", "Got / Liya");

    companion object {
        fun fromString(value: String?): LedgerTxType {
            return entries.firstOrNull { it.name == value } ?: GAVE
        }
    }
}

enum class LedgerAnalyticsRange(val label: String) {
    TODAY("Today"),
    SEVEN_DAYS("7 Days"),
    MONTH("This Month"),
    ALL_TIME("All Time")
}

enum class PartyFilter(val label: String) {
    ALL("All"),
    TO_RECEIVE("Lena Hai"),
    TO_PAY("Dena Hai"),
    SETTLED("Settled")
}

@Entity(tableName = "ledger_parties")
data class LedgerPartyEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String = "",
    val category: String = "Customer",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ledger_transactions")
data class LedgerTransactionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val partyId: String,
    val type: String = LedgerTxType.GAVE.name,
    val amount: Double,
    val title: String = "",
    val notes: String = "",
    val dateKey: String,
    val timeMinutes: Int,
    val itemsJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun parsedType(): LedgerTxType = LedgerTxType.fromString(type)
}

@Entity(tableName = "ledger_reminders")
data class LedgerReminderEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val partyId: String = "",
    val partyName: String = "",
    val partyPhone: String = "",
    val title: String,
    val description: String = "",
    val amount: Double = 0.0,
    val dateKey: String,
    val timeMinutes: Int,
    val isCompleted: Boolean = false,
    val alertEnabled: Boolean = true,
    val alertVoice: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class LedgerLineItemDto(
    val name: String,
    val quantity: Double = 1.0,
    val rate: Double = 0.0
) {
    val lineTotal: Double get() = (quantity * rate).coerceAtLeast(0.0)
}

@JsonClass(generateAdapter = true)
data class LedgerLineItemWrapper(
    val items: List<LedgerLineItemDto> = emptyList()
)

data class LedgerTransactionUiModel(
    val entity: LedgerTransactionEntity,
    val items: List<LedgerLineItemDto>,
    val runningBalanceAfter: Double
)

data class PartyLedgerSummary(
    val party: LedgerPartyEntity,
    val totalGave: Double,
    val totalGot: Double,
    val transactionCount: Int,
    val lastActivityTimestamp: Long
) {
    /** Positive = Party owes you (Lena Hai), Negative = You owe party (Dena Hai) */
    val netBalance: Double get() = totalGave - totalGot
}

data class LedgerPeriodBar(
    val label: String,
    val gaveAmount: Double,
    val gotAmount: Double
)

data class PartyBreakdownStat(
    val partyName: String,
    val netBalance: Double,
    val totalVolume: Double
)

data class LedgerAnalyticsSnapshot(
    val totalGave: Double = 0.0,
    val totalGot: Double = 0.0,
    val transactionCount: Int = 0,
    val periodBars: List<LedgerPeriodBar> = emptyList(),
    val topParties: List<PartyBreakdownStat> = emptyList()
) {
    val netFlow: Double get() = totalGave - totalGot
}

// JSON Backup DTOs for Ledger Book
@JsonClass(generateAdapter = true)
data class BackupLedgerPartyDto(
    val id: String,
    val name: String,
    val phone: String = "",
    val category: String = "Customer",
    val notes: String = "",
    val createdAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupLedgerTransactionDto(
    val id: String,
    val partyId: String,
    val type: String = "GAVE",
    val amount: Double,
    val title: String = "",
    val notes: String = "",
    val dateKey: String,
    val timeMinutes: Int,
    val items: List<LedgerLineItemDto> = emptyList(),
    val createdAt: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupLedgerReminderDto(
    val id: String,
    val partyId: String = "",
    val partyName: String = "",
    val partyPhone: String = "",
    val title: String,
    val description: String = "",
    val amount: Double = 0.0,
    val dateKey: String,
    val timeMinutes: Int,
    val isCompleted: Boolean = false,
    val alertEnabled: Boolean = true,
    val alertVoice: Boolean = true,
    val createdAt: Long = 0L
)
