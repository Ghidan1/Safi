package com.ahmed.safi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmed.safi.R
import com.ahmed.safi.data.Account
import com.ahmed.safi.data.Budget
import com.ahmed.safi.data.DebtItem
import com.ahmed.safi.data.Subscription
import com.ahmed.safi.displayCategory
import com.ahmed.safi.formatEgp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun PlanScreen(
    state: PlanUiState,
    isArabic: Boolean,
    onToggleStatementPaid: (CreditStatementItem) -> Unit,
    onOpenInstallments: (Account) -> Unit,
    onAddBudget: () -> Unit,
    onEditBudget: (Budget) -> Unit,
    onAddSubscription: () -> Unit,
    onEditSubscription: (Subscription) -> Unit,
    onRenewSubscription: (Subscription) -> Unit,
    onAddDebt: () -> Unit,
    onEditDebt: (DebtItem) -> Unit,
    onToggleDebtSettled: (DebtItem) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val hideAmounts = LocalHideAmounts.current
    val locale = if (isArabic) Locale("ar") else Locale.ENGLISH

    // Collapsible accordion states (collapsed by default to keep Plan ultra-clean)
    var budgetsExpanded by rememberSaveable { mutableStateOf(false) }
    var subsExpanded by rememberSaveable { mutableStateOf(false) }
    var debtsExpanded by rememberSaveable { mutableStateOf(false) }

    val subsTotal = state.subscriptions.sumOf { it.amount }
    val activeDebts = state.debts.filter { !it.settled }
    val lentTotal = activeDebts.filter { it.kind == "lent" }.sumOf { it.amount }
    val borrowedTotal = activeDebts.filter { it.kind == "borrowed" }.sumOf { it.amount }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ─── Bold Title ──────────────────────────────────────
        item(key = "plan_title") {
            Text(
                text = stringResource(R.string.plan_title),
                style = MaterialTheme.typography.headlineSmall,
                color = cs.onBackground,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )
        }

        // ─── Credit Card Statement Cards ─────────────────────
        if (state.creditStatements.isNotEmpty()) {
            itemsIndexed(
                items = state.creditStatements,
                key = { _, item -> "cc_${item.account.id}" }
            ) { _, item ->
                CreditStatementCard(
                    item = item,
                    isArabic = isArabic,
                    hideAmounts = hideAmounts,
                    locale = locale,
                    onTogglePaid = { onToggleStatementPaid(item) },
                    onOpenInstallments = { onOpenInstallments(item.account) }
                )
            }
        }

        // ─── Accordion 1: Budgets ────────────────────────────
        item(key = "accordion_budgets") {
            val subtitle = if (state.budgets.isEmpty()) {
                stringResource(R.string.no_budgets)
            } else {
                stringResource(R.string.budgets_count_fmt, state.budgets.size)
            }
            AccordionCard(
                title = stringResource(R.string.budgets_title),
                subtitle = subtitle,
                expanded = budgetsExpanded,
                onToggle = { budgetsExpanded = !budgetsExpanded },
                onAdd = onAddBudget
            ) {
                if (state.budgets.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_budgets),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        state.budgets.forEach { item ->
                            BudgetProgressRow(
                                item = item,
                                isArabic = isArabic,
                                hideAmounts = hideAmounts,
                                onClick = { onEditBudget(item.budget) }
                            )
                        }
                    }
                }
            }
        }

        // ─── Accordion 2: Subscriptions ──────────────────────
        item(key = "accordion_subs") {
            val subtitle = if (state.subscriptions.isEmpty()) {
                stringResource(R.string.no_subscriptions)
            } else {
                stringResource(
                    R.string.subs_count_fmt,
                    state.subscriptions.size,
                    formatEgp(subsTotal, isArabic, hideAmounts = hideAmounts)
                )
            }
            AccordionCard(
                title = stringResource(R.string.subscriptions_title),
                subtitle = subtitle,
                expanded = subsExpanded,
                onToggle = { subsExpanded = !subsExpanded },
                onAdd = onAddSubscription
            ) {
                if (state.subscriptions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_subscriptions),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    Column {
                        state.subscriptions.forEachIndexed { idx, sub ->
                            SubscriptionRow(
                                sub = sub,
                                today = state.today,
                                isArabic = isArabic,
                                hideAmounts = hideAmounts,
                                onClick = { onEditSubscription(sub) },
                                onRenew = { onRenewSubscription(sub) }
                            )
                            if (idx < state.subscriptions.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = cs.outline.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // ─── Accordion 3: Debts (ليك وعليك) ──────────────────
        item(key = "accordion_debts") {
            val subtitle = if (activeDebts.isEmpty()) {
                stringResource(R.string.no_debts)
            } else {
                stringResource(
                    R.string.debts_summary_fmt,
                    formatEgp(lentTotal, isArabic, withCurrency = false, hideAmounts = hideAmounts),
                    formatEgp(borrowedTotal, isArabic, withCurrency = true, hideAmounts = hideAmounts)
                )
            }
            AccordionCard(
                title = stringResource(R.string.debts_title),
                subtitle = subtitle,
                expanded = debtsExpanded,
                onToggle = { debtsExpanded = !debtsExpanded },
                onAdd = onAddDebt
            ) {
                if (state.debts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_debts),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    Column {
                        state.debts.forEachIndexed { idx, debt ->
                            DebtRow(
                                debt = debt,
                                isArabic = isArabic,
                                hideAmounts = hideAmounts,
                                onClick = { onEditDebt(debt) },
                                onToggleSettled = { onToggleDebtSettled(debt) }
                            )
                            if (idx < state.debts.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = cs.outline.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccordionCard(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAdd: () -> Unit,
    content: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onAdd, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.add),
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = cs.outline.copy(alpha = 0.6f))
                    Spacer(Modifier.height(10.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun DebtRow(
    debt: DebtItem,
    isArabic: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    onToggleSettled: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isLent = debt.kind == "lent"
    val accent = if (isLent) SafiMint else SafiCoral
    val rowAlpha = if (debt.settled) 0.5f else 1f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(rowAlpha)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isLent) Icons.Default.SouthWest else Icons.Default.NorthEast,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = debt.personName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                textDecoration = if (debt.settled) TextDecoration.LineThrough else TextDecoration.None,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val kindLabel = stringResource(if (isLent) R.string.debt_lent else R.string.debt_borrowed)
            val subParts = listOf(kindLabel, debt.note, debt.dueDate).filter { it.isNotBlank() }
            Text(
                text = subParts.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatEgp(debt.amount, isArabic, hideAmounts = hideAmounts),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
            Text(
                text = stringResource(if (debt.settled) R.string.debt_settled else R.string.debt_mark_settled),
                style = MaterialTheme.typography.labelSmall,
                color = if (debt.settled) SafiMint else cs.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleSettled)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun CreditStatementCard(
    item: CreditStatementItem,
    isArabic: Boolean,
    hideAmounts: Boolean,
    locale: Locale,
    onTogglePaid: () -> Unit,
    onOpenInstallments: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val dueFormatted = item.period.dueDate.format(DateTimeFormatter.ofPattern("d MMM", locale))

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cs.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CreditCard,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = item.account.displayLabel(),
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurfaceVariant
                    )
                }

                Surface(
                    onClick = onTogglePaid,
                    shape = RoundedCornerShape(20.dp),
                    color = if (item.isPaid) SafiMint.copy(alpha = 0.16f) else cs.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.isPaid) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = SafiMint,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = if (item.isPaid) stringResource(R.string.paid_badge)
                            else stringResource(R.string.mark_paid),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (item.isPaid) SafiMint else cs.onBackground
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = formatEgp(item.statementAmount, isArabic, hideAmounts = hideAmounts),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = cs.onBackground
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = stringResource(R.string.due_on_date, dueFormatted),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = 0.5.dp, color = cs.outline.copy(alpha = 0.7f))
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenInstallments)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.active_installments),
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onBackground
                    )
                    val sub = if (item.activeInstallmentsCount == 0) {
                        stringResource(R.string.no_installments)
                    } else {
                        stringResource(
                            R.string.installments_count_fmt,
                            item.activeInstallmentsCount,
                            formatEgp(item.activeInstallmentsMonthly, isArabic, hideAmounts = hideAmounts)
                        )
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun BudgetProgressRow(
    item: BudgetItem,
    isArabic: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val limit = item.budget.monthlyLimit.coerceAtLeast(1L)
    val ratio = (item.spent.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
    val barColor = when {
        item.spent > item.budget.monthlyLimit -> SafiCoral
        ratio >= 0.8f -> SafiAmber
        else -> SafiMint
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = displayCategory(item.budget.category, isArabic),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface
            )
            Text(
                text = stringResource(
                    R.string.budget_progress_fmt,
                    formatEgp(item.spent, isArabic, withCurrency = false, hideAmounts = hideAmounts),
                    formatEgp(item.budget.monthlyLimit, isArabic, withCurrency = true, hideAmounts = hideAmounts)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (item.spent > item.budget.monthlyLimit) SafiCoral else cs.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = cs.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
private fun SubscriptionRow(
    sub: Subscription,
    today: LocalDate,
    isArabic: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    onRenew: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val nextDate = runCatching { LocalDate.parse(sub.nextRenewalDate) }.getOrNull()
    val daysDiff = nextDate?.let { ChronoUnit.DAYS.between(today, it).toInt() }
    val statusText = when {
        daysDiff == null -> sub.nextRenewalDate
        daysDiff == 0 -> stringResource(R.string.renews_today)
        daysDiff > 0 -> stringResource(R.string.renews_in_days, daysDiff)
        else -> stringResource(R.string.renews_overdue, -daysDiff)
    }
    val statusColor = when {
        daysDiff != null && daysDiff <= 0 -> SafiCoral
        daysDiff != null && daysDiff <= 5 -> SafiAmber
        else -> cs.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(SafiPurple.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Autorenew,
                contentDescription = null,
                tint = SafiPurple,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sub.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = statusColor
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatEgp(sub.amount, isArabic, hideAmounts = hideAmounts),
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface
            )
            if (daysDiff != null && daysDiff <= 3) {
                Text(
                    text = stringResource(R.string.mark_renewed),
                    style = MaterialTheme.typography.labelSmall,
                    color = SafiMint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onRenew)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}
