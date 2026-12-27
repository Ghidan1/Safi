package com.ahmed.safi.ui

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmed.safi.R
import com.ahmed.safi.data.Account
import com.ahmed.safi.data.Budget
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
    onRenewSubscription: (Subscription) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val hideAmounts = LocalHideAmounts.current
    val locale = if (isArabic) Locale("ar") else Locale.ENGLISH

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // ─── Bold Title ──────────────────────────────────────
        item(key = "plan_title") {
            Text(
                text = stringResource(R.string.plan_title),
                style = MaterialTheme.typography.headlineSmall,
                color = cs.onBackground,
                modifier = Modifier.padding(top = 4.dp)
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

        // ─── Budgets (Thin 4dp bars, no heavy boxes) ─────────
        item(key = "budgets_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.budgets_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onBackground
                )
                IconButton(onClick = onAddBudget, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_budget),
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (state.budgets.isEmpty()) {
            item(key = "budgets_empty") {
                Text(
                    text = stringResource(R.string.no_budgets),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        } else {
            itemsIndexed(
                items = state.budgets,
                key = { _, b -> "budget_${b.budget.id}" }
            ) { _, item ->
                BudgetProgressRow(
                    item = item,
                    isArabic = isArabic,
                    hideAmounts = hideAmounts,
                    onClick = { onEditBudget(item.budget) }
                )
            }
        }

        // ─── Subscriptions (Quiet minimal rows) ──────────────
        item(key = "subs_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.subscriptions_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onBackground
                )
                IconButton(onClick = onAddSubscription, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_subscription),
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (state.subscriptions.isEmpty()) {
            item(key = "subs_empty") {
                Text(
                    text = stringResource(R.string.no_subscriptions),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        } else {
            itemsIndexed(
                items = state.subscriptions,
                key = { _, s -> "sub_${s.id}" }
            ) { idx, sub ->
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
                color = cs.onBackground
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
                color = cs.onBackground,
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
                color = cs.onBackground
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
