package com.ahmed.safi.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ahmed.safi.AppPrefs
import com.ahmed.safi.data.Account
import com.ahmed.safi.data.AppDatabase
import com.ahmed.safi.data.Budget
import com.ahmed.safi.data.DebtItem
import com.ahmed.safi.data.Expense
import com.ahmed.safi.data.INTERNAL_TRANSFER_CATEGORY
import com.ahmed.safi.data.ImportData
import com.ahmed.safi.data.Installment
import com.ahmed.safi.data.PendingTransaction
import com.ahmed.safi.data.SafiRepository
import com.ahmed.safi.data.SmsPreviewRow
import com.ahmed.safi.data.SmsSaveResult
import com.ahmed.safi.data.StatementCycle
import com.ahmed.safi.data.StatementPeriod
import com.ahmed.safi.data.Subscription
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class AccountWithBalance(
    val account: Account,
    val balance: Long // For debit/wallet: remaining balance. For credit: current net spent (positive = owed).
)

data class HomeUiState(
    val accounts: List<AccountWithBalance> = emptyList(),
    val selectedAccountId: Long = -1L, // -1L means All Accounts
    val heroAmount: Long = 0L,
    val isCreditSelected: Boolean = false,
    val monthIn: Long = 0L,
    val monthOut: Long = 0L,
    val expenses: List<Expense> = emptyList(),
    val allExpenses: List<Expense> = emptyList(),
    val pending: List<PendingTransaction> = emptyList(),
    val today: LocalDate = LocalDate.now()
)

data class CreditStatementItem(
    val account: Account,
    val period: StatementPeriod,
    val statementAmount: Long,
    val isPaid: Boolean,
    val activeInstallmentsCount: Int,
    val activeInstallmentsMonthly: Long
)

data class BudgetItem(
    val budget: Budget,
    val spent: Long,
    val accountLabel: String
)

data class PlanUiState(
    val creditStatements: List<CreditStatementItem> = emptyList(),
    val budgets: List<BudgetItem> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val debts: List<DebtItem> = emptyList(),
    val installments: List<Installment> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val today: LocalDate = LocalDate.now()
)

class SafiViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SafiRepository(AppDatabase.get(app).dao())

    private val _today = MutableStateFlow(LocalDate.now())
    private val _selectedAccountId = MutableStateFlow(AppPrefs.getSelectedAccountId(app))
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _hideAmounts = MutableStateFlow(false)
    val hideAmounts: StateFlow<Boolean> = _hideAmounts.asStateFlow()

    fun refreshToday() {
        val now = LocalDate.now()
        if (_today.value != now) _today.value = now
    }

    fun selectAccount(id: Long) {
        _selectedAccountId.value = id
        AppPrefs.setSelectedAccountId(getApplication(), id)
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun togglePrivacy() {
        _hideAmounts.value = !_hideAmounts.value
    }

    private val accountsWithBalancesFlow = combine(
        repo.accountsFlow(),
        repo.accountTotalsFlow()
    ) { accounts, totals ->
        val map = totals.associateBy { it.accountId }
        accounts.map { acc ->
            val t = map[acc.id]
            val tIn = t?.totalIn ?: 0L
            val tOut = t?.totalOut ?: 0L
            val bal = if (acc.kind == "credit") {
                (tOut - tIn).coerceAtLeast(0L)
            } else {
                acc.openingBalance + tIn - tOut
            }
            AccountWithBalance(acc, bal)
        }
    }

    val homeState: StateFlow<HomeUiState> = combine(
        accountsWithBalancesFlow,
        _selectedAccountId,
        repo.allExpensesFlow(),
        repo.pendingFlow(),
        combine(_searchQuery, _today) { q, t -> q to t }
    ) { accounts, selectedId, allExpenses, pending, (query, today) ->
        val effectiveId = if (selectedId == -1L || accounts.any { it.account.id == selectedId }) {
            selectedId
        } else {
            -1L
        }
        val selectedAcc = accounts.firstOrNull { it.account.id == effectiveId }
        val isCredit = selectedAcc?.account?.kind == "credit"

        val heroAmount = if (selectedAcc != null) {
            selectedAcc.balance
        } else {
            // Total available cash across debit + wallet accounts
            accounts.filter { it.account.kind != "credit" }.sumOf { it.balance }
        }

        val scopedExpenses = if (effectiveId == -1L) {
            allExpenses
        } else {
            allExpenses.filter { it.accountId == effectiveId }
        }

        val currentYm = YearMonth.from(today).toString() // yyyy-MM
        val monthExpenses = scopedExpenses.filter {
            it.date.startsWith(currentYm) && it.category != INTERNAL_TRANSFER_CATEGORY
        }
        val monthIn = monthExpenses.filter { it.direction == "in" }.sumOf { it.amount }
        val monthOut = monthExpenses.filter { it.direction == "out" }.sumOf { it.amount }

        val q = query.trim().lowercase()
        val visibleExpenses = if (q.isEmpty()) {
            scopedExpenses
        } else {
            scopedExpenses.filter {
                it.note.lowercase().contains(q) ||
                    it.category.lowercase().contains(q) ||
                    it.date.contains(q)
            }
        }

        HomeUiState(
            accounts = accounts,
            selectedAccountId = effectiveId,
            heroAmount = heroAmount,
            isCreditSelected = isCredit,
            monthIn = monthIn,
            monthOut = monthOut,
            expenses = visibleExpenses,
            allExpenses = allExpenses,
            pending = pending,
            today = today
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    val planState: StateFlow<PlanUiState> = combine(
        repo.accountsFlow(),
        repo.allExpensesFlow(),
        repo.budgetsFlow(),
        combine(repo.subscriptionsFlow(), repo.debtsFlow()) { s, d -> s to d },
        combine(repo.installmentsFlow(), repo.statementPaymentsFlow(), _today) { i, sp, t -> Triple(i, sp, t) }
    ) { accounts, expenses, budgets, (subs, debts), (installments, payments, today) ->
        val accMap = accounts.associateBy { it.id }
        val currentYm = YearMonth.from(today).toString()

        val creditCards = accounts.filter { it.kind == "credit" }.map { acc ->
            val period = StatementCycle.currentPeriod(today, acc.statementDay, acc.statementDueDay)
            val startStr = period.startDate.toString()
            val endStr = period.endDate.toString()
            val cycleExpenses = expenses.filter {
                it.accountId == acc.id && it.date >= startStr && it.date <= endStr && it.category != INTERNAL_TRANSFER_CATEGORY
            }
            val spent = cycleExpenses.filter { it.direction == "out" }.sumOf { it.amount }
            val credits = cycleExpenses.filter { it.direction == "in" }.sumOf { it.amount }
            val activeInst = installments.filter { it.accountId == acc.id && it.isActive }
            val instMonthly = activeInst.sumOf { it.monthlyAmount }
            val totalDue = (spent - credits + instMonthly).coerceAtLeast(0L)
            val paid = payments.any { it.accountId == acc.id && it.statementMonth == period.statementMonth }
            CreditStatementItem(
                account = acc,
                period = period,
                statementAmount = totalDue,
                isPaid = paid,
                activeInstallmentsCount = activeInst.size,
                activeInstallmentsMonthly = instMonthly
            )
        }

        val monthOutByAccCat = expenses
            .filter { it.direction == "out" && it.date.startsWith(currentYm) && it.category != INTERNAL_TRANSFER_CATEGORY }
            .groupBy { it.accountId to it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val budgetItems = budgets.map { b ->
            BudgetItem(
                budget = b,
                spent = monthOutByAccCat[b.accountId to b.category] ?: 0L,
                accountLabel = accMap[b.accountId]?.displayLabel().orEmpty()
            )
        }

        PlanUiState(
            creditStatements = creditCards,
            budgets = budgetItems,
            subscriptions = subs,
            debts = debts,
            installments = installments,
            accounts = accounts,
            today = today
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlanUiState())

    private fun refreshWidgets() = com.ahmed.safi.widget.SafiWidgetUpdater.updateAll(getApplication())

    // ─── Actions ─────────────────────────────────────────────
    fun saveAccount(account: Account) = viewModelScope.launch {
        if (account.id == 0L) repo.addAccount(account) else repo.updateAccount(account)
        refreshWidgets()
    }

    fun deleteAccount(account: Account) = viewModelScope.launch {
        repo.deleteAccount(account)
        if (_selectedAccountId.value == account.id) selectAccount(-1L)
        refreshWidgets()
    }

    fun saveExpense(expense: Expense) = viewModelScope.launch {
        repo.saveExpense(expense)
        refreshWidgets()
    }

    fun deleteExpense(expense: Expense) = viewModelScope.launch {
        repo.deleteExpense(expense)
        refreshWidgets()
    }

    fun transfer(from: Account, to: Account, amount: Long, date: String, note: String) = viewModelScope.launch {
        repo.transferBetweenAccounts(from, to, amount, date, note)
        refreshWidgets()
    }

    suspend fun previewSms(text: String): List<SmsPreviewRow> = repo.previewSms(text)

    suspend fun scanBankSmsInbox(daysBack: Int): List<SmsPreviewRow> {
        val scanned = com.ahmed.safi.data.SmsInboxScanner.scanBankSms(getApplication(), daysBack)
        return repo.previewScannedSms(scanned)
    }

    suspend fun saveSmsRows(rows: List<SmsPreviewRow>, links: Map<String, Long>): SmsSaveResult =
        repo.saveSmsRows(rows, links).also { refreshWidgets() }

    fun approvePending(item: PendingTransaction, accountId: Long, category: String) = viewModelScope.launch {
        repo.approvePending(item, accountId, category)
        refreshWidgets()
    }

    fun dismissPending(item: PendingTransaction) = viewModelScope.launch { repo.dismissPending(item) }
    fun clearAllPending() = viewModelScope.launch { repo.clearAllPending() }

    fun saveBudget(budget: Budget) = viewModelScope.launch { repo.saveBudget(budget) }
    fun deleteBudget(budget: Budget) = viewModelScope.launch { repo.deleteBudget(budget) }

    fun saveSubscription(sub: Subscription) = viewModelScope.launch { repo.saveSubscription(sub) }
    fun deleteSubscription(sub: Subscription) = viewModelScope.launch { repo.deleteSubscription(sub) }
    fun markSubscriptionRenewed(sub: Subscription) = viewModelScope.launch {
        repo.markSubscriptionRenewed(sub)
        refreshWidgets()
    }

    fun saveDebt(debt: DebtItem) = viewModelScope.launch { repo.saveDebt(debt) }
    fun deleteDebt(debt: DebtItem) = viewModelScope.launch { repo.deleteDebt(debt) }
    fun toggleDebtSettled(debt: DebtItem) = viewModelScope.launch { repo.toggleDebtSettled(debt) }

    fun saveInstallment(inst: Installment) = viewModelScope.launch {
        repo.saveInstallment(inst)
        refreshWidgets()
    }
    fun deleteInstallment(inst: Installment) = viewModelScope.launch {
        repo.deleteInstallment(inst)
        refreshWidgets()
    }
    fun payOneInstallmentMonth(inst: Installment) = viewModelScope.launch {
        repo.payOneInstallmentMonth(inst)
        refreshWidgets()
    }

    fun toggleStatementPaid(item: CreditStatementItem) = viewModelScope.launch {
        repo.toggleStatementPaid(item.account.id, item.period.statementMonth, item.statementAmount, item.isPaid)
        refreshWidgets()
    }

    suspend fun exportJson(): String = repo.exportJson()
    suspend fun importJson(json: String): ImportData? = repo.importJson(json).also {
        if (it != null) refreshWidgets()
    }
    suspend fun exportCsv(): String = repo.exportCsv()
}
