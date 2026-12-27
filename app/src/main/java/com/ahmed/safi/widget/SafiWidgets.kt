package com.ahmed.safi.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.ahmed.safi.LocaleHelper
import com.ahmed.safi.MainActivity
import com.ahmed.safi.R
import com.ahmed.safi.data.Account
import com.ahmed.safi.data.AppDatabase
import com.ahmed.safi.data.INTERNAL_TRANSFER_CATEGORY
import com.ahmed.safi.data.StatementCycle
import com.ahmed.safi.formatEgp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object SafiWidgetIntents {
    const val EXTRA_ACTION = "safi_widget_action"
    const val ACTION_ADD = "add"
    const val ACTION_TRANSFER = "transfer"
    const val ACTION_SMS = "sms"
    const val ACTION_PLAN = "plan"

    fun launchPendingIntent(ctx: Context, action: String? = null, reqCode: Int = 0): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (action != null) putExtra(EXTRA_ACTION, action)
        }
        return PendingIntent.getActivity(
            ctx,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

private data class WidgetSnapshot(
    val totalCash: Long,
    val orderedAccounts: List<Pair<Account, Long>>,
    val primaryCreditLabel: String?,
    val primaryCreditAmount: Long,
    val primaryCreditDueText: String
)

object SafiWidgetUpdater {
    fun updateAll(context: Context) {
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { updateAllSuspend(appCtx) }
        }
    }

    internal suspend fun updateAllSuspend(context: Context) {
        val ctx = LocaleHelper.wrap(context)
        val isArabic = LocaleHelper.isArabic(ctx)
        val mgr = AppWidgetManager.getInstance(ctx)

        val quickIds = mgr.getAppWidgetIds(ComponentName(ctx, SafiQuickBarWidget::class.java))
        val accountsIds = mgr.getAppWidgetIds(ComponentName(ctx, SafiAccountsWidget::class.java))
        val balanceIds = mgr.getAppWidgetIds(ComponentName(ctx, SafiBalanceWidget::class.java))
        val creditIds = mgr.getAppWidgetIds(ComponentName(ctx, SafiCreditWidget::class.java))
        if (quickIds.isEmpty() && accountsIds.isEmpty() && balanceIds.isEmpty() && creditIds.isEmpty()) return

        val snap = loadSnapshot(ctx, isArabic)

        if (quickIds.isNotEmpty()) {
            val rv = buildQuickBarViews(ctx, snap, isArabic)
            quickIds.forEach { mgr.updateAppWidget(it, rv) }
        }
        if (accountsIds.isNotEmpty()) {
            val rv = buildAccountsViews(ctx, snap, isArabic)
            accountsIds.forEach { mgr.updateAppWidget(it, rv) }
        }
        if (balanceIds.isNotEmpty()) {
            val rv = buildBalanceViews(ctx, snap, isArabic)
            balanceIds.forEach { mgr.updateAppWidget(it, rv) }
        }
        if (creditIds.isNotEmpty()) {
            val rv = buildCreditViews(ctx, snap, isArabic)
            creditIds.forEach { mgr.updateAppWidget(it, rv) }
        }
    }

    private suspend fun loadSnapshot(ctx: Context, isArabic: Boolean): WidgetSnapshot {
        val dao = AppDatabase.get(ctx).dao()
        val accounts = dao.getAllAccounts()
        val expenses = dao.getAllExpenses()
        val installments = dao.getAllInstallments()

        val totalsIn = expenses.filter { it.direction == "in" }.groupBy { it.accountId }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
        val totalsOut = expenses.filter { it.direction == "out" }.groupBy { it.accountId }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val pairs = accounts.map { acc ->
            val tIn = totalsIn[acc.id] ?: 0L
            val tOut = totalsOut[acc.id] ?: 0L
            val bal = if (acc.kind == "credit") (tOut - tIn).coerceAtLeast(0L) else acc.openingBalance + tIn - tOut
            acc to bal
        }.sortedBy { if (it.first.kind == "credit") 1 else 0 }

        val totalCash = pairs.filter { it.first.kind != "credit" }.sumOf { it.second }

        val creditAcc = accounts.firstOrNull { it.kind == "credit" }
        var creditAmount = 0L
        var creditDueText = ""
        if (creditAcc != null) {
            val today = LocalDate.now()
            val period = StatementCycle.currentPeriod(today, creditAcc.statementDay, creditAcc.statementDueDay)
            val startStr = period.startDate.toString()
            val endStr = period.endDate.toString()
            val cycleExp = expenses.filter {
                it.accountId == creditAcc.id && it.date >= startStr && it.date <= endStr && it.category != INTERNAL_TRANSFER_CATEGORY
            }
            val spent = cycleExp.filter { it.direction == "out" }.sumOf { it.amount }
            val credits = cycleExp.filter { it.direction == "in" }.sumOf { it.amount }
            val instMonthly = installments.filter { it.accountId == creditAcc.id && it.isActive }.sumOf { it.monthlyAmount }
            creditAmount = (spent - credits + instMonthly).coerceAtLeast(0L)
            val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
            val dueFmt = period.dueDate.format(DateTimeFormatter.ofPattern("d MMM", locale))
            creditDueText = ctx.getString(R.string.due_on_date, dueFmt)
        }

        return WidgetSnapshot(
            totalCash = totalCash,
            orderedAccounts = pairs,
            primaryCreditLabel = creditAcc?.displayLabel(),
            primaryCreditAmount = creditAmount,
            primaryCreditDueText = creditDueText
        )
    }

    private fun buildQuickBarViews(ctx: Context, snap: WidgetSnapshot, isArabic: Boolean): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_quick_bar)
        rv.setTextViewText(R.id.widget_balance, formatEgp(snap.totalCash, isArabic))
        rv.setTextViewText(R.id.widget_subtitle, ctx.getString(R.string.app_name))
        rv.setOnClickPendingIntent(R.id.widget_root, SafiWidgetIntents.launchPendingIntent(ctx, null, 10))
        rv.setOnClickPendingIntent(R.id.btn_add, SafiWidgetIntents.launchPendingIntent(ctx, SafiWidgetIntents.ACTION_ADD, 11))
        rv.setOnClickPendingIntent(R.id.btn_transfer, SafiWidgetIntents.launchPendingIntent(ctx, SafiWidgetIntents.ACTION_TRANSFER, 12))
        rv.setOnClickPendingIntent(R.id.btn_sms, SafiWidgetIntents.launchPendingIntent(ctx, SafiWidgetIntents.ACTION_SMS, 13))
        return rv
    }

    private fun buildAccountsViews(ctx: Context, snap: WidgetSnapshot, isArabic: Boolean): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_accounts)
        rv.setTextViewText(R.id.widget_header, "${ctx.getString(R.string.app_name)} · ${ctx.getString(R.string.your_accounts)}")
        rv.setOnClickPendingIntent(R.id.widget_root, SafiWidgetIntents.launchPendingIntent(ctx, null, 20))
        rv.setOnClickPendingIntent(R.id.btn_add, SafiWidgetIntents.launchPendingIntent(ctx, SafiWidgetIntents.ACTION_ADD, 21))

        val rows = listOf(
            Triple(R.id.row_1, R.id.row_1_name, R.id.row_1_amount),
            Triple(R.id.row_2, R.id.row_2_name, R.id.row_2_amount),
            Triple(R.id.row_3, R.id.row_3_name, R.id.row_3_amount),
            Triple(R.id.row_4, R.id.row_4_name, R.id.row_4_amount)
        )
        val divs = listOf(R.id.div_1, R.id.div_2, R.id.div_3)
        val items = snap.orderedAccounts.take(4)

        rows.forEachIndexed { idx, (rowId, nameId, amtId) ->
            if (idx < items.size) {
                val (acc, bal) = items[idx]
                val isCredit = acc.kind == "credit"
                val label = if (isCredit) "${acc.displayLabel()} · ${ctx.getString(R.string.due_short)}" else acc.displayLabel()
                rv.setViewVisibility(rowId, View.VISIBLE)
                rv.setTextViewText(nameId, label)
                rv.setTextViewText(amtId, formatEgp(bal, isArabic))
                rv.setTextColor(amtId, if (isCredit && bal > 0L) Color.parseColor("#FBBF24") else Color.WHITE)
                if (idx > 0) rv.setViewVisibility(divs[idx - 1], View.VISIBLE)
            } else {
                rv.setViewVisibility(rowId, View.GONE)
                if (idx > 0) rv.setViewVisibility(divs[idx - 1], View.GONE)
            }
        }
        return rv
    }

    private fun buildBalanceViews(ctx: Context, snap: WidgetSnapshot, isArabic: Boolean): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_balance)
        rv.setTextViewText(R.id.widget_balance, formatEgp(snap.totalCash, isArabic))
        rv.setTextViewText(R.id.btn_quick_add, "+ ${ctx.getString(R.string.quick_add_short)}")
        rv.setOnClickPendingIntent(R.id.widget_root, SafiWidgetIntents.launchPendingIntent(ctx, null, 30))
        rv.setOnClickPendingIntent(R.id.btn_quick_add, SafiWidgetIntents.launchPendingIntent(ctx, SafiWidgetIntents.ACTION_ADD, 31))
        return rv
    }

    private fun buildCreditViews(ctx: Context, snap: WidgetSnapshot, isArabic: Boolean): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_credit)
        if (snap.primaryCreditLabel != null) {
            rv.setTextViewText(R.id.widget_credit_label, snap.primaryCreditLabel)
            rv.setTextViewText(R.id.widget_credit_amount, formatEgp(snap.primaryCreditAmount, isArabic))
            rv.setTextViewText(R.id.widget_credit_due, snap.primaryCreditDueText)
        } else {
            rv.setTextViewText(R.id.widget_credit_label, ctx.getString(R.string.kind_credit))
            rv.setTextViewText(R.id.widget_credit_amount, "—")
            rv.setTextViewText(R.id.widget_credit_due, ctx.getString(R.string.widget_no_credit))
        }
        rv.setOnClickPendingIntent(R.id.widget_root, SafiWidgetIntents.launchPendingIntent(ctx, SafiWidgetIntents.ACTION_PLAN, 40))
        return rv
    }
}

abstract class BaseSafiWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                SafiWidgetUpdater.updateAllSuspend(appCtx)
            } finally {
                pending.finish()
            }
        }
    }
}

class SafiQuickBarWidget : BaseSafiWidget()
class SafiAccountsWidget : BaseSafiWidget()
class SafiBalanceWidget : BaseSafiWidget()
class SafiCreditWidget : BaseSafiWidget()
