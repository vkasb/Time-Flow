package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {

    // Parties
    @Query("SELECT * FROM ledger_parties ORDER BY createdAt DESC")
    fun observeParties(): Flow<List<LedgerPartyEntity>>

    @Query("SELECT * FROM ledger_parties ORDER BY createdAt DESC")
    suspend fun getPartiesSnapshot(): List<LedgerPartyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParty(party: LedgerPartyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParties(parties: List<LedgerPartyEntity>)

    @Query("DELETE FROM ledger_parties WHERE id = :partyId")
    suspend fun deletePartyById(partyId: String)

    @Query("DELETE FROM ledger_parties")
    suspend fun clearParties()

    // Transactions
    @Query("SELECT * FROM ledger_transactions ORDER BY dateKey DESC, timeMinutes DESC, createdAt DESC")
    fun observeAllTransactions(): Flow<List<LedgerTransactionEntity>>

    @Query("SELECT * FROM ledger_transactions ORDER BY dateKey DESC, timeMinutes DESC, createdAt DESC")
    suspend fun getTransactionsSnapshot(): List<LedgerTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(tx: LedgerTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransactions(txs: List<LedgerTransactionEntity>)

    @Query("DELETE FROM ledger_transactions WHERE id = :txId")
    suspend fun deleteTransactionById(txId: String)

    @Query("DELETE FROM ledger_transactions WHERE partyId = :partyId")
    suspend fun deleteTransactionsForParty(partyId: String)

    @Query("DELETE FROM ledger_transactions")
    suspend fun clearTransactions()

    // Reminders
    @Query("SELECT * FROM ledger_reminders ORDER BY isCompleted ASC, dateKey ASC, timeMinutes ASC")
    fun observeReminders(): Flow<List<LedgerReminderEntity>>

    @Query("SELECT * FROM ledger_reminders ORDER BY isCompleted ASC, dateKey ASC, timeMinutes ASC")
    suspend fun getRemindersSnapshot(): List<LedgerReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminder(reminder: LedgerReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReminders(reminders: List<LedgerReminderEntity>)

    @Query("DELETE FROM ledger_reminders WHERE id = :id")
    suspend fun deleteReminderById(id: String)

    @Query("DELETE FROM ledger_reminders")
    suspend fun clearReminders()

    @Transaction
    suspend fun replaceAllLedgerData(
        parties: List<LedgerPartyEntity>,
        transactions: List<LedgerTransactionEntity>,
        reminders: List<LedgerReminderEntity>
    ) {
        clearTransactions()
        clearReminders()
        clearParties()
        if (parties.isNotEmpty()) upsertParties(parties)
        if (transactions.isNotEmpty()) upsertTransactions(transactions)
        if (reminders.isNotEmpty()) upsertReminders(reminders)
    }
}
