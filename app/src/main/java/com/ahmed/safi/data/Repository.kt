package com.ahmed.safi.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class SmsSaveResult(val saved: Int, val skippedDuplicates: Int)

class SafiRepository(private val dao: SafiDao) {

    fun accountsFlow(): Flow<List<Account>> = dao.accountsFlow()
    fun allExpensesFlow(): Flow<List<Expense>> = dao.allExpensesFlow()
    fun accountTotalsFlow(): Flow<List<AccountTotals>> = dao.accountTotalsFlow()
    fun budgetsFlow(): Flow<List<Budget>> = dao.budgetsFlow()
    fun subscriptionsFlow(): Flow<List<Subscription>> = dao.subscriptionsFlow()
    fun installmentsFlow(): Flow<List<Installment>> = dao.installmentsFlow()
    fun statementPaymentsFlow(): Flow<List<StatementPayment>> = dao.statementPaymentsFlow()
    fun pendingFlow(): Flow<List<PendingTransaction>> = dao.pendingFlow()
    fun linkedDigitsFlow(): Flow<List<LinkedDigit>> = dao.linkedDigitsFlow()
    fun debtsFlow(): Flow<List<DebtItem>> = dao.debtsFlow()

    // ─── Accounts ────────────────────────────────────────────
    suspend fun addAccount(account: Account): Long = dao.insertAccount(account)
    suspend fun updateAccount(account: Account) = dao.updateAccount(account)
    suspend fun deleteAccount(account: Account) = dao.deleteAccount(account)

    // ─── Expenses & Transfers ────────────────────────────────
    suspend fun saveExpense(expense: Expense): Long {
        val id = if (expense.id == 0L) dao.insertExpense(expense) else {
            dao.updateExpense(expense)
            expense.id
        }
        learnMerchant(expense.note, expense.category)
        if (expense.rawSms.isNotBlank()) {
            dao.deletePendingByRawSms(expense.rawSms)
        }
        return id
    }

    suspend fun deleteExpense(expense: Expense) = dao.deleteExpense(expense)

    suspend fun transferBetweenAccounts(
        fromAccount: Account,
        toAccount: Account,
        amountPiasters: Long,
        date: String,
        note: String
    ) {
        val trimmedNote = note.trim()
        val outNote = if (trimmedNote.isNotBlank()) "→ ${toAccount.displayLabel()} · $trimmedNote"
        else "→ ${toAccount.displayLabel()}"
        val inNote = if (trimmedNote.isNotBlank()) "← ${fromAccount.displayLabel()} · $trimmedNote"
        else "← ${fromAccount.displayLabel()}"
        dao.insertTransfer(
            outExpense = Expense(
                accountId = fromAccount.id,
                amount = amountPiasters,
                direction = "out",
                category = INTERNAL_TRANSFER_CATEGORY,
                note = outNote,
                date = date
            ),
            inExpense = Expense(
                accountId = toAccount.id,
                amount = amountPiasters,
                direction = "in",
                category = INTERNAL_TRANSFER_CATEGORY,
                note = inNote,
                date = date
            )
        )
    }

    // ─── SMS Preview & Save ──────────────────────────────────
    suspend fun previewSms(text: String): List<SmsPreviewRow> = withContext(Dispatchers.Default) {
        val accounts = dao.getAllAccounts()
        val linked = dao.getAllLinkedDigits()
        val messages = SmsParser.splitMessages(text)
        messages.map { raw ->
            val parsed = SmsParser.parseAny(raw)
            if (parsed == null) {
                SmsPreviewRow(raw = raw, parsed = null, category = "أخرى", accountId = null, duplicate = false)
            } else {
                val accId = SmsParser.resolveAccountId(parsed, accounts, raw, linked)
                val key = canonicalMerchantKey(parsed.merchant)
                val learned = if (key.isNotBlank()) dao.getMerchantCategory(key) else null
                val category = learned ?: guessCategory(parsed.merchant, parsed.direction)
                val dup = if (accId != null) {
                    dao.countDuplicateExpense(
                        accountId = accId,
                        amount = parsed.amount,
                        direction = parsed.direction,
                        date = parsed.date,
                        time = parsed.time,
                        note = parsed.merchant,
                        reference = parsed.reference,
                        rawSms = raw
                    ) > 0
                } else false
                val unknown = parsed.last4.takeIf { it.isNotBlank() && accId == null }
                SmsPreviewRow(
                    raw = raw,
                    parsed = parsed,
                    category = category,
                    accountId = accId,
                    duplicate = dup,
                    unknownLast4 = unknown
                )
            }
        }
    }

    suspend fun previewScannedSms(items: List<ScannedSms>): List<SmsPreviewRow> = withContext(Dispatchers.Default) {
        val accounts = dao.getAllAccounts()
        val linked = dao.getAllLinkedDigits()
        items.mapNotNull { sms ->
            val rawParsed = SmsParser.parseAny(sms.body) ?: return@mapNotNull null
            val parsed = rawParsed.copy(
                date = rawParsed.date.ifBlank { SmsInboxScanner.formatDate(sms.timestampMs) },
                time = rawParsed.time.ifBlank { SmsInboxScanner.formatTime(sms.timestampMs) }
            )
            val accId = SmsParser.resolveAccountId(parsed, accounts, sms.body, linked)
            val key = canonicalMerchantKey(parsed.merchant)
            val learned = if (key.isNotBlank()) dao.getMerchantCategory(key) else null
            val category = learned ?: guessCategory(parsed.merchant, parsed.direction)
            val dup = if (accId != null) {
                dao.countDuplicateExpense(
                    accountId = accId,
                    amount = parsed.amount,
                    direction = parsed.direction,
                    date = parsed.date,
                    time = parsed.time,
                    note = parsed.merchant,
                    reference = parsed.reference,
                    rawSms = sms.body
                ) > 0
            } else false
            val unknown = parsed.last4.takeIf { it.isNotBlank() && accId == null }
            SmsPreviewRow(
                raw = sms.body,
                parsed = parsed,
                category = category,
                accountId = accId,
                duplicate = dup,
                unknownLast4 = unknown,
                sender = sms.sender
            )
        }
    }

    suspend fun saveSmsRows(
        rows: List<SmsPreviewRow>,
        linkDigitsToAccount: Map<String, Long> = emptyMap()
    ): SmsSaveResult {
        for ((digits, accId) in linkDigitsToAccount) {
            if (digits.isNotBlank() && accId > 0) {
                dao.upsertLinkedDigit(LinkedDigit(digits, accId))
            }
        }
        var saved = 0
        var skipped = 0
        for (row in rows) {
            val p = row.parsed ?: continue
            val accId = row.accountId ?: continue
            val isDup = dao.countDuplicateExpense(
                accountId = accId,
                amount = p.amount,
                direction = p.direction,
                date = p.date,
                time = p.time,
                note = p.merchant,
                reference = p.reference,
                rawSms = row.raw
            ) > 0
            if (isDup) {
                skipped++
                if (row.raw.isNotBlank()) dao.deletePendingByRawSms(row.raw)
                continue
            }
            dao.insertExpense(
                Expense(
                    accountId = accId,
                    amount = p.amount,
                    direction = p.direction,
                    category = row.category,
                    note = p.merchant,
                    date = p.date,
                    time = p.time,
                    reference = p.reference,
                    rawSms = row.raw
                )
            )
            learnMerchant(p.merchant, row.category)
            if (row.raw.isNotBlank()) dao.deletePendingByRawSms(row.raw)
            saved++
        }
        return SmsSaveResult(saved, skipped)
    }

    // ─── Pending Bank Inbox ──────────────────────────────────
    suspend fun approvePending(item: PendingTransaction, accountId: Long, category: String) {
        val isDup = dao.countDuplicateExpense(
            accountId = accountId,
            amount = item.amount,
            direction = item.direction,
            date = item.date,
            time = item.time,
            note = item.note,
            reference = item.reference,
            rawSms = item.rawSms
        ) > 0
        if (!isDup) {
            dao.insertExpense(
                Expense(
                    accountId = accountId,
                    amount = item.amount,
                    direction = item.direction,
                    category = category,
                    note = item.note,
                    date = item.date,
                    time = item.time,
                    reference = item.reference,
                    rawSms = item.rawSms
                )
            )
            learnMerchant(item.note, category)
        }
        dao.deletePending(item)
    }

    suspend fun dismissPending(item: PendingTransaction) = dao.deletePending(item)
    suspend fun clearAllPending() = dao.clearAllPending()

    // ─── Budgets, Subscriptions, Installments, Statement ─────
    suspend fun saveBudget(budget: Budget) = dao.upsertBudget(budget)
    suspend fun deleteBudget(budget: Budget) = dao.deleteBudget(budget)

    suspend fun saveSubscription(sub: Subscription) {
        if (sub.id == 0L) dao.insertSubscription(sub) else dao.updateSubscription(sub)
    }

    suspend fun deleteSubscription(sub: Subscription) = dao.deleteSubscription(sub)

    suspend fun markSubscriptionRenewed(sub: Subscription) {
        val current = runCatching { LocalDate.parse(sub.nextRenewalDate) }.getOrElse { LocalDate.now() }
        val next = if (sub.cycle == "yearly") current.plusYears(1) else current.plusMonths(1)
        dao.updateSubscription(sub.copy(nextRenewalDate = next.toString()))
        dao.insertExpense(
            Expense(
                accountId = sub.accountId,
                amount = sub.amount,
                direction = "out",
                category = "اشتراكات",
                note = sub.name,
                date = LocalDate.now().toString()
            )
        )
    }

    suspend fun saveInstallment(inst: Installment) {
        if (inst.id == 0L) dao.insertInstallment(inst) else dao.updateInstallment(inst)
    }

    suspend fun deleteInstallment(inst: Installment) = dao.deleteInstallment(inst)

    suspend fun payOneInstallmentMonth(inst: Installment) {
        if (inst.monthsPaid >= inst.totalMonths) return
        dao.updateInstallment(inst.copy(monthsPaid = inst.monthsPaid + 1))
    }

    suspend fun toggleStatementPaid(accountId: Long, statementMonth: String, amount: Long, currentlyPaid: Boolean) {
        if (currentlyPaid) {
            dao.deleteStatementPayment(accountId, statementMonth)
        } else {
            dao.upsertStatementPayment(
                StatementPayment(
                    accountId = accountId,
                    statementMonth = statementMonth,
                    amount = amount,
                    paidDate = LocalDate.now().toString()
                )
            )
        }
    }

    suspend fun saveDebt(debt: DebtItem) {
        if (debt.id == 0L) dao.insertDebt(debt) else dao.updateDebt(debt)
    }

    suspend fun deleteDebt(debt: DebtItem) = dao.deleteDebt(debt)

    suspend fun toggleDebtSettled(debt: DebtItem) = dao.updateDebt(debt.copy(settled = !debt.settled))

    // ─── Backup Export & Import (Safi + WalletWise) ──────────
    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val root = JSONObject().apply {
            put("app", "safi")
            put("version", 2)
            put("exportedAt", LocalDate.now().toString())
            put("accounts", JSONArray().apply {
                dao.getAllAccounts().forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id)
                        put("name", a.name)
                        put("bank", a.bank)
                        put("kind", a.kind)
                        put("last4", a.last4)
                        put("linkedCardLast4", a.linkedCardLast4 ?: JSONObject.NULL)
                        put("openingBalance", a.openingBalance)
                        put("shortName", a.shortName)
                        put("statementDay", a.statementDay)
                        put("statementDueDay", a.statementDueDay)
                        put("statementConfirmDay", a.statementConfirmDay)
                    })
                }
            })
            put("expenses", JSONArray().apply {
                dao.getAllExpenses().forEach { e ->
                    put(JSONObject().apply {
                        put("accountId", e.accountId)
                        put("amount", e.amount)
                        put("direction", e.direction)
                        put("category", e.category)
                        put("note", e.note)
                        put("date", e.date)
                        put("time", e.time)
                        put("reference", e.reference)
                        put("rawSms", e.rawSms)
                    })
                }
            })
            put("budgets", JSONArray().apply {
                dao.getAllBudgets().forEach { b ->
                    put(JSONObject().apply {
                        put("accountId", b.accountId)
                        put("category", b.category)
                        put("monthlyLimit", b.monthlyLimit)
                    })
                }
            })
            put("subscriptions", JSONArray().apply {
                dao.getAllSubscriptions().forEach { s ->
                    put(JSONObject().apply {
                        put("accountId", s.accountId)
                        put("name", s.name)
                        put("amount", s.amount)
                        put("cycle", s.cycle)
                        put("nextRenewalDate", s.nextRenewalDate)
                    })
                }
            })
            put("installments", JSONArray().apply {
                dao.getAllInstallments().forEach { i ->
                    put(JSONObject().apply {
                        put("accountId", i.accountId)
                        put("itemName", i.itemName)
                        put("monthlyAmount", i.monthlyAmount)
                        put("totalMonths", i.totalMonths)
                        put("monthsPaid", i.monthsPaid)
                        put("firstInstallmentDate", i.firstInstallmentDate)
                        put("note", i.note)
                    })
                }
            })
            put("merchantRules", JSONArray().apply {
                dao.getAllMerchantRules().forEach { r ->
                    put(JSONObject().apply {
                        put("merchantKey", r.merchantKey)
                        put("category", r.category)
                    })
                }
            })
            put("linkedDigits", JSONArray().apply {
                dao.getAllLinkedDigits().forEach { l ->
                    put(JSONObject().apply {
                        put("last4", l.last4)
                        put("accountId", l.accountId)
                    })
                }
            })
            put("pendingTransactions", JSONArray().apply {
                dao.getAllPending().forEach { p ->
                    put(JSONObject().apply {
                        put("last4", p.last4)
                        put("amount", p.amount)
                        put("direction", p.direction)
                        put("category", p.category)
                        put("note", p.note)
                        put("date", p.date)
                        put("time", p.time)
                        put("reference", p.reference)
                        put("rawSms", p.rawSms)
                        put("createdAt", p.createdAt)
                    })
                }
            })
            put("statementPayments", JSONArray().apply {
                dao.getAllStatementPayments().forEach { sp ->
                    put(JSONObject().apply {
                        put("accountId", sp.accountId)
                        put("statementMonth", sp.statementMonth)
                        put("amount", sp.amount)
                        put("paidDate", sp.paidDate)
                        put("createdAt", sp.createdAt)
                    })
                }
            })
            put("debts", JSONArray().apply {
                dao.getAllDebts().forEach { d ->
                    put(JSONObject().apply {
                        put("personName", d.personName)
                        put("amount", d.amount)
                        put("kind", d.kind)
                        put("note", d.note)
                        put("dueDate", d.dueDate)
                        put("settled", d.settled)
                        put("createdAt", d.createdAt)
                    })
                }
            })
        }
        root.toString(2)
    }

    suspend fun importJson(json: String): ImportData? = withContext(Dispatchers.IO) {
        val parsed = parseImportJson(json) ?: return@withContext null
        dao.replaceAllData(parsed)
        parsed
    }

    suspend fun exportCsv(): String = withContext(Dispatchers.IO) {
        val accounts = dao.getAllAccounts().associateBy { it.id }
        val expenses = dao.getAllExpenses()
        buildCsvString(accounts, expenses)
    }

    private suspend fun learnMerchant(note: String, category: String) {
        if (category == INTERNAL_TRANSFER_CATEGORY || category == "أخرى") return
        val key = canonicalMerchantKey(note)
        if (key.length >= 2) {
            dao.upsertMerchantRule(MerchantRule(key, category))
        }
    }
}

fun buildCsvString(accounts: Map<Long, Account>, expenses: List<Expense>): String {
    val sb = StringBuilder("\uFEFF")
    sb.append("Date,Time,Account,Direction,Category,Amount (EGP),Note,Reference\n")
    for (e in expenses) {
        val accName = accounts[e.accountId]?.displayLabel() ?: "Account ${e.accountId}"
        val row = listOf(
            e.date,
            e.time,
            accName,
            e.direction,
            e.category,
            piastersToInput(e.amount),
            e.note,
            e.reference
        ).joinToString(",") { escapeCsvCell(it) }
        sb.append(row).append('\n')
    }
    return sb.toString()
}

fun escapeCsvCell(raw: String): String {
    val safe = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
        "'$raw"
    } else raw
    return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
        "\"${safe.replace("\"", "\"\"")}\""
    } else safe
}

/**
 * Parses both Safi ("app": "safi") and legacy WalletWise ("app": "expense-tracker")
 * JSON backups (v1 decimal EGP and v2 integer piasters).
 */
fun parseImportJson(json: String): ImportData? {
    return try {
        val root = JSONObject(json)
        val app = root.optString("app")
        if (app != "safi" && app != "expense-tracker") return null
        val version = root.optInt("version", 1)
        fun money(o: JSONObject, field: String): Long =
            if (version >= 2) o.optLong(field, 0L) else egpToPiasters(o.optDouble(field, 0.0))

        val accountsById = linkedMapOf<Long, Account>()
        root.optJSONArray("accounts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.optLong("id", -1)
                if (id <= 0) continue
                val kind = o.optString("kind", "debit").let {
                    if (it == "credit" || it == "wallet") it else "debit"
                }
                val last4 = o.optString("last4", "").trim()
                val linked = o.optString("linkedCardLast4", "").trim()
                    .takeIf { it.isNotBlank() && it != "null" }
                val name = o.optString("name", "").trim()
                    .ifBlank { if (last4.isNotBlank()) "حساب $last4" else "حساب $id" }
                val bank = o.optString("bank", "").trim()
                accountsById[id] = Account(
                    id = id,
                    name = name,
                    bank = bank,
                    kind = kind,
                    last4 = last4,
                    linkedCardLast4 = linked,
                    openingBalance = if (kind == "credit") 0L else money(o, "openingBalance"),
                    shortName = o.optString("shortName", "").trim()
                        .ifBlank { defaultShortName(name, bank, kind, last4) },
                    statementDay = o.optInt("statementDay", 20).coerceIn(1, 31),
                    statementDueDay = o.optInt("statementDueDay", 15).coerceIn(1, 31),
                    statementConfirmDay = o.optInt("statementConfirmDay", 28).coerceIn(1, 31)
                )
            }
        }

        val expenses = mutableListOf<Expense>()
        root.optJSONArray("expenses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val accountId = o.optLong("accountId", -1)
                if (accountId <= 0) continue
                expenses += Expense(
                    accountId = accountId,
                    amount = money(o, "amount").coerceAtLeast(0L),
                    direction = if (o.optString("direction", "out") == "in") "in" else "out",
                    category = o.optString("category", "أخرى").ifBlank { "أخرى" },
                    note = o.optString("note", ""),
                    date = o.optString("date", LocalDate.now().toString()),
                    time = o.optString("time", ""),
                    reference = o.optString("reference", ""),
                    rawSms = o.optString("rawSms", "")
                )
            }
        }

        val budgets = mutableListOf<Budget>()
        root.optJSONArray("budgets")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val accId = o.optLong("accountId", -1)
                val cat = o.optString("category", "").trim()
                if (accId <= 0 || cat.isBlank()) continue
                budgets += Budget(
                    accountId = accId,
                    category = cat,
                    monthlyLimit = money(o, "monthlyLimit").coerceAtLeast(0L)
                )
            }
        }

        val subscriptions = mutableListOf<Subscription>()
        root.optJSONArray("subscriptions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val accId = o.optLong("accountId", -1)
                val name = o.optString("name", "").trim()
                if (accId <= 0 || name.isBlank()) continue
                subscriptions += Subscription(
                    accountId = accId,
                    name = name,
                    amount = money(o, "amount").coerceAtLeast(0L),
                    cycle = if (o.optString("cycle") == "yearly") "yearly" else "monthly",
                    nextRenewalDate = o.optString("nextRenewalDate", LocalDate.now().toString())
                )
            }
        }

        val installments = mutableListOf<Installment>()
        root.optJSONArray("installments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val accId = o.optLong("accountId", -1)
                val totalMonths = o.optInt("totalMonths", 0)
                if (accId <= 0 || totalMonths <= 0) continue
                installments += Installment(
                    accountId = accId,
                    itemName = o.optString("itemName", "").ifBlank { "قسط" },
                    monthlyAmount = money(o, "monthlyAmount").coerceAtLeast(0L),
                    totalMonths = totalMonths,
                    monthsPaid = o.optInt("monthsPaid", 0).coerceIn(0, totalMonths),
                    firstInstallmentDate = o.optString("firstInstallmentDate", LocalDate.now().toString()),
                    note = o.optString("note", "")
                )
            }
        }

        val rules = mutableListOf<MerchantRule>()
        root.optJSONArray("merchantRules")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val key = o.optString("merchantKey", "").trim()
                val cat = o.optString("category", "").trim()
                if (key.isNotBlank() && cat.isNotBlank()) {
                    rules += MerchantRule(key, cat)
                }
            }
        }

        val linkedDigits = mutableListOf<LinkedDigit>()
        root.optJSONArray("linkedDigits")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val digits = o.optString("last4", "").trim()
                val accId = o.optLong("accountId", -1)
                if (digits.isNotBlank() && accId > 0) {
                    linkedDigits += LinkedDigit(digits, accId)
                }
            }
        }

        val pending = mutableListOf<PendingTransaction>()
        root.optJSONArray("pendingTransactions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                pending += PendingTransaction(
                    last4 = o.optString("last4", "").trim(),
                    amount = money(o, "amount").coerceAtLeast(0L),
                    direction = if (o.optString("direction", "out") == "in") "in" else "out",
                    category = o.optString("category", "أخرى"),
                    note = o.optString("note", ""),
                    date = o.optString("date", LocalDate.now().toString()),
                    time = o.optString("time", ""),
                    reference = o.optString("reference", ""),
                    rawSms = o.optString("rawSms", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
        }

        val statementPayments = mutableListOf<StatementPayment>()
        root.optJSONArray("statementPayments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val accId = o.optLong("accountId", -1)
                val month = o.optString("statementMonth", "").trim()
                if (accId > 0 && month.matches(Regex("\\d{4}-\\d{2}"))) {
                    statementPayments += StatementPayment(
                        accountId = accId,
                        statementMonth = month,
                        amount = money(o, "amount").coerceAtLeast(0L),
                        paidDate = o.optString("paidDate", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
            }
        }

        val installmentAccountIds = installments.map { it.accountId }.toSet()
        val referencedIds = (
            expenses.map { it.accountId } +
                budgets.map { it.accountId } +
                subscriptions.map { it.accountId } +
                installmentAccountIds
            ).toSet()
        for (id in referencedIds) {
            if (id > 0 && id !in accountsById) {
                accountsById[id] = Account(
                    id = id,
                    name = "حساب $id",
                    kind = if (id in installmentAccountIds) "credit" else "debit"
                )
            }
        }

        val debts = mutableListOf<DebtItem>()
        root.optJSONArray("debts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val person = o.optString("personName", "").trim()
                val amount = money(o, "amount")
                if (person.isNotBlank() && amount > 0L) {
                    debts += DebtItem(
                        personName = person,
                        amount = amount,
                        kind = if (o.optString("kind") == "borrowed") "borrowed" else "lent",
                        note = o.optString("note", ""),
                        dueDate = o.optString("dueDate", ""),
                        settled = o.optBoolean("settled", false),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
            }
        }

        if (accountsById.isEmpty()) return null
        ImportData(
            accounts = accountsById.values.toList(),
            expenses = expenses,
            budgets = budgets,
            subscriptions = subscriptions,
            installments = installments,
            merchantRules = rules,
            linkedDigits = linkedDigits.filter { it.accountId in accountsById },
            pending = pending,
            statementPayments = statementPayments.filter { it.accountId in accountsById },
            debts = debts
        )
    } catch (_: Exception) {
        null
    }
}
