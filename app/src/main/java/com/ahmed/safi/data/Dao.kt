package com.ahmed.safi.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SafiDao {
    // ─── Accounts ────────────────────────────────────────────
    @Query("SELECT * FROM accounts ORDER BY id ASC")
    fun accountsFlow(): Flow<List<Account>>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAllAccounts(): List<Account>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(account: Account): Long

    @Update
    suspend fun updateAccount(account: Account)

    @Delete
    suspend fun deleteAccount(account: Account)

    // ─── Expenses ────────────────────────────────────────────
    @Query("SELECT * FROM expenses ORDER BY date DESC, time DESC, id DESC")
    fun allExpensesFlow(): Flow<List<Expense>>

    @Query("SELECT * FROM expenses ORDER BY date DESC, time DESC, id DESC")
    suspend fun getAllExpenses(): List<Expense>

    @Query("""
        SELECT accountId,
               COALESCE(SUM(CASE WHEN direction = 'in' THEN amount ELSE 0 END), 0) AS totalIn,
               COALESCE(SUM(CASE WHEN direction = 'out' THEN amount ELSE 0 END), 0) AS totalOut
        FROM expenses
        GROUP BY accountId
    """)
    fun accountTotalsFlow(): Flow<List<AccountTotals>>

    @Query("""
        SELECT COUNT(*) FROM expenses
        WHERE accountId = :accountId
          AND amount = :amount
          AND direction = :direction
          AND date = :date
          AND (
              (:reference != '' AND reference = :reference)
              OR (:rawSms != '' AND rawSms = :rawSms)
              OR (note = :note AND time = :time)
          )
    """)
    suspend fun countDuplicateExpense(
        accountId: Long,
        amount: Long,
        direction: String,
        date: String,
        time: String,
        note: String,
        reference: String,
        rawSms: String
    ): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: Expense): Long

    @Update
    suspend fun updateExpense(expense: Expense)

    @Delete
    suspend fun deleteExpense(expense: Expense)

    @Transaction
    suspend fun insertTransfer(outExpense: Expense, inExpense: Expense) {
        insertExpense(outExpense)
        insertExpense(inExpense)
    }

    // ─── Budgets ─────────────────────────────────────────────
    @Query("SELECT * FROM budgets ORDER BY id ASC")
    fun budgetsFlow(): Flow<List<Budget>>

    @Query("SELECT * FROM budgets ORDER BY id ASC")
    suspend fun getAllBudgets(): List<Budget>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: Budget): Long

    @Delete
    suspend fun deleteBudget(budget: Budget)

    // ─── Subscriptions ───────────────────────────────────────
    @Query("SELECT * FROM subscriptions ORDER BY nextRenewalDate ASC, id ASC")
    fun subscriptionsFlow(): Flow<List<Subscription>>

    @Query("SELECT * FROM subscriptions ORDER BY nextRenewalDate ASC, id ASC")
    suspend fun getAllSubscriptions(): List<Subscription>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscription(sub: Subscription): Long

    @Update
    suspend fun updateSubscription(sub: Subscription)

    @Delete
    suspend fun deleteSubscription(sub: Subscription)

    // ─── Installments ────────────────────────────────────────
    @Query("SELECT * FROM installments ORDER BY id ASC")
    fun installmentsFlow(): Flow<List<Installment>>

    @Query("SELECT * FROM installments ORDER BY id ASC")
    suspend fun getAllInstallments(): List<Installment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInstallment(inst: Installment): Long

    @Update
    suspend fun updateInstallment(inst: Installment)

    @Delete
    suspend fun deleteInstallment(inst: Installment)

    // ─── Statement Payments ──────────────────────────────────
    @Query("SELECT * FROM statement_payments")
    fun statementPaymentsFlow(): Flow<List<StatementPayment>>

    @Query("SELECT * FROM statement_payments")
    suspend fun getAllStatementPayments(): List<StatementPayment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStatementPayment(payment: StatementPayment)

    @Query("DELETE FROM statement_payments WHERE accountId = :accountId AND statementMonth = :statementMonth")
    suspend fun deleteStatementPayment(accountId: Long, statementMonth: String)

    // ─── Merchant Rules & Linked Digits ──────────────────────
    @Query("SELECT * FROM merchant_rules")
    suspend fun getAllMerchantRules(): List<MerchantRule>

    @Query("SELECT category FROM merchant_rules WHERE merchantKey = :key LIMIT 1")
    suspend fun getMerchantCategory(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantRule(rule: MerchantRule)

    @Query("SELECT * FROM linked_digits")
    fun linkedDigitsFlow(): Flow<List<LinkedDigit>>

    @Query("SELECT * FROM linked_digits")
    suspend fun getAllLinkedDigits(): List<LinkedDigit>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLinkedDigit(link: LinkedDigit)

    // ─── Pending Bank Notifications ──────────────────────────
    @Query("SELECT * FROM pending_transactions ORDER BY createdAt DESC, id DESC")
    fun pendingFlow(): Flow<List<PendingTransaction>>

    @Query("SELECT * FROM pending_transactions ORDER BY createdAt DESC, id DESC")
    suspend fun getAllPending(): List<PendingTransaction>

    @Query("SELECT COUNT(*) FROM pending_transactions WHERE rawSms = :rawSms AND rawSms != ''")
    suspend fun countPendingByRawSms(rawSms: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPending(pending: PendingTransaction): Long

    @Delete
    suspend fun deletePending(pending: PendingTransaction)

    @Query("DELETE FROM pending_transactions WHERE rawSms = :rawSms AND rawSms != ''")
    suspend fun deletePendingByRawSms(rawSms: String)

    @Query("DELETE FROM pending_transactions")
    suspend fun clearAllPending()

    // ─── Debts (ليك وعليك) ──────────────────────────────────
    @Query("SELECT * FROM debts ORDER BY settled ASC, createdAt DESC, id DESC")
    fun debtsFlow(): Flow<List<DebtItem>>

    @Query("SELECT * FROM debts ORDER BY settled ASC, createdAt DESC, id DESC")
    suspend fun getAllDebts(): List<DebtItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: DebtItem): Long

    @Update
    suspend fun updateDebt(debt: DebtItem)

    @Delete
    suspend fun deleteDebt(debt: DebtItem)

    @Query("DELETE FROM debts") suspend fun clearDebts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebts(items: List<DebtItem>)

    // ─── Atomic Backup Restore ───────────────────────────────
    @Query("DELETE FROM expenses") suspend fun clearExpenses()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM subscriptions") suspend fun clearSubscriptions()
    @Query("DELETE FROM installments") suspend fun clearInstallments()
    @Query("DELETE FROM statement_payments") suspend fun clearStatementPayments()
    @Query("DELETE FROM linked_digits") suspend fun clearLinkedDigits()
    @Query("DELETE FROM merchant_rules") suspend fun clearMerchantRules()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccounts(items: List<Account>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(items: List<Expense>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBudgets(items: List<Budget>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscriptions(items: List<Subscription>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInstallments(items: List<Installment>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMerchantRules(items: List<MerchantRule>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLinkedDigits(items: List<LinkedDigit>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingList(items: List<PendingTransaction>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStatementPayments(items: List<StatementPayment>)

    @Transaction
    suspend fun replaceAllData(data: ImportData) {
        clearExpenses()
        clearBudgets()
        clearSubscriptions()
        clearInstallments()
        clearStatementPayments()
        clearLinkedDigits()
        clearMerchantRules()
        clearAllPending()
        clearDebts()
        clearAccounts()

        insertAccounts(data.accounts)
        insertExpenses(data.expenses)
        insertBudgets(data.budgets)
        insertSubscriptions(data.subscriptions)
        insertInstallments(data.installments)
        insertMerchantRules(data.merchantRules)
        insertLinkedDigits(data.linkedDigits)
        insertPendingList(data.pending)
        insertStatementPayments(data.statementPayments)
        insertDebts(data.debts)
    }
}
