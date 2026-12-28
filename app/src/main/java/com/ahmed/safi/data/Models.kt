package com.ahmed.safi.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToLong

const val INTERNAL_TRANSFER_CATEGORY = "تحويل داخلي"

val EXPENSE_CATEGORIES = listOf(
    "أكل وشرب", "مواصلات", "فواتير", "تسوق", "ترفيه",
    "صحة", "تعليم", "شغل", "اشتراكات", "سداد كارت", "أخرى"
)

val INCOME_CATEGORIES = listOf(
    "مرتب", "تحويل وارد", "استرداد", "أخرى"
)

fun normalizeDigits(input: String): String {
    if (input.isEmpty()) return input
    val sb = StringBuilder(input.length)
    for (ch in input) {
        when (ch) {
            in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
            in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
            '\u066B' -> sb.append('.')
            '\u066C' -> sb.append(',')
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

fun parseMoneyToPiasters(input: String): Long? {
    val clean = normalizeDigits(input).trim().replace(",", "").replace(" ", "")
    if (clean.isEmpty()) return null
    val bd = clean.toBigDecimalOrNull() ?: return null
    return try {
        bd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).longValueExact()
    } catch (_: ArithmeticException) {
        null
    }
}

fun piastersToInput(piasters: Long): String {
    if (piasters == 0L) return "0"
    val neg = piasters < 0
    val abs = kotlin.math.abs(piasters)
    val whole = abs / 100
    val frac = abs % 100
    val sign = if (neg) "-" else ""
    return if (frac == 0L) "$sign$whole" else "$sign$whole.${frac.toString().padStart(2, '0')}"
}

fun egpToPiasters(egp: Double): Long = (egp * 100.0).roundToLong()

fun defaultShortName(name: String, bank: String, kind: String, last4: String): String {
    val b = bank.trim()
    if (b.isNotBlank()) return if (last4.isNotBlank()) "$b $last4" else b
    val n = name.trim()
    if (n.isNotBlank()) return if (last4.isNotBlank() && !n.contains(last4)) "$n $last4" else n
    return if (last4.isNotBlank()) last4 else if (kind == "credit") "Credit" else "Account"
}

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bank: String = "",
    val kind: String = "debit", // "debit" | "credit" | "wallet"
    val last4: String = "",
    val linkedCardLast4: String? = null,
    val openingBalance: Long = 0L, // piasters
    val shortName: String = "",
    val statementDay: Int = 20,
    val statementDueDay: Int = 15,
    val statementConfirmDay: Int = 28
) {
    fun displayLabel(): String {
        val base = shortName.ifBlank { name }.trim()
        return if (last4.isNotBlank() && !base.contains(last4)) "$base $last4" else base
    }
}

@Entity(
    tableName = "expenses",
    foreignKeys = [ForeignKey(
        entity = Account::class,
        parentColumns = ["id"],
        childColumns = ["accountId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [
        Index("accountId"),
        Index("date"),
        Index(value = ["accountId", "date"])
    ]
)
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val amount: Long, // piasters, always > 0
    val direction: String = "out", // "out" | "in"
    val category: String = "أخرى",
    val note: String = "",
    val date: String, // yyyy-MM-dd
    val time: String = "",
    val reference: String = "",
    val rawSms: String = ""
)

@Entity(
    tableName = "budgets",
    foreignKeys = [ForeignKey(
        entity = Account::class,
        parentColumns = ["id"],
        childColumns = ["accountId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["accountId", "category"], unique = true)]
)
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val category: String,
    val monthlyLimit: Long // piasters
)

@Entity(
    tableName = "subscriptions",
    foreignKeys = [ForeignKey(
        entity = Account::class,
        parentColumns = ["id"],
        childColumns = ["accountId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("accountId")]
)
data class Subscription(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val name: String,
    val amount: Long, // piasters
    val cycle: String = "monthly", // "monthly" | "yearly"
    val nextRenewalDate: String // yyyy-MM-dd
)

@Entity(
    tableName = "installments",
    foreignKeys = [ForeignKey(
        entity = Account::class,
        parentColumns = ["id"],
        childColumns = ["accountId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("accountId")]
)
data class Installment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val itemName: String,
    val monthlyAmount: Long, // piasters
    val totalMonths: Int,
    val monthsPaid: Int = 0,
    val firstInstallmentDate: String, // yyyy-MM-dd
    val note: String = ""
) {
    val remainingMonths: Int get() = (totalMonths - monthsPaid).coerceAtLeast(0)
    val isActive: Boolean get() = remainingMonths > 0
}

@Entity(tableName = "merchant_rules")
data class MerchantRule(
    @PrimaryKey val merchantKey: String,
    val category: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "linked_digits",
    foreignKeys = [ForeignKey(
        entity = Account::class,
        parentColumns = ["id"],
        childColumns = ["accountId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("accountId")]
)
data class LinkedDigit(
    @PrimaryKey val last4: String,
    val accountId: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_transactions")
data class PendingTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val last4: String = "",
    val amount: Long,
    val direction: String = "out",
    val category: String = "أخرى",
    val note: String = "",
    val date: String,
    val time: String = "",
    val reference: String = "",
    val rawSms: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "statement_payments",
    primaryKeys = ["accountId", "statementMonth"],
    foreignKeys = [ForeignKey(
        entity = Account::class,
        parentColumns = ["id"],
        childColumns = ["accountId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("accountId")]
)
data class StatementPayment(
    val accountId: Long,
    val statementMonth: String, // yyyy-MM
    val amount: Long,
    val paidDate: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "debts")
data class DebtItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personName: String,
    val amount: Long, // piasters
    val kind: String = "lent", // "lent" (ليك) | "borrowed" (عليك)
    val note: String = "",
    val dueDate: String = "", // optional yyyy-MM-dd
    val settled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class AccountTotals(
    val accountId: Long,
    val totalIn: Long,
    val totalOut: Long
)

data class CategoryTotal(
    val category: String,
    val total: Long
)

data class ImportData(
    val accounts: List<Account>,
    val expenses: List<Expense>,
    val budgets: List<Budget>,
    val subscriptions: List<Subscription>,
    val installments: List<Installment>,
    val merchantRules: List<MerchantRule>,
    val linkedDigits: List<LinkedDigit>,
    val pending: List<PendingTransaction>,
    val statementPayments: List<StatementPayment>,
    val debts: List<DebtItem> = emptyList()
)
