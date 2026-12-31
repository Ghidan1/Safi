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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmed.safi.R
import com.ahmed.safi.data.Expense
import com.ahmed.safi.displayCategory
import com.ahmed.safi.formatEgp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    state: HomeUiState,
    searchQuery: String,
    isArabic: Boolean,
    onSearchChange: (String) -> Unit,
    onSelectAccount: (Long) -> Unit,
    onTogglePrivacy: () -> Unit,
    onOpenAccountPicker: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAddExpense: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenSmsImport: () -> Unit,
    onOpenPendingInbox: () -> Unit,
    onEditExpense: (Expense) -> Unit,
    onDeleteExpense: (Expense) -> Unit
) {
    val hideAmounts = LocalHideAmounts.current
    val cs = MaterialTheme.colorScheme
    var showSearch by remember { mutableStateOf(false) }

    val selectedAcc = state.accounts.firstOrNull { it.account.id == state.selectedAccountId }
    val orderedAccounts = remember(state.accounts) {
        state.accounts.sortedBy { if (it.account.kind == "credit") 1 else 0 }
    }
    val grouped = remember(state.expenses) {
        state.expenses.groupBy { it.date }.toList()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background),
        contentPadding = PaddingValues(bottom = 104.dp)
    ) {
        // ─── Top Bar ─────────────────────────────────────────
        item(key = "topbar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (selectedAcc == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = cs.onBackground
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(R.string.all_short),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            onClick = { onSelectAccount(-1L) },
                            shape = RoundedCornerShape(20.dp),
                            color = cs.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.all_short),
                                    tint = cs.onBackground,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    text = stringResource(R.string.all_short),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = cs.onBackground
                                )
                            }
                        }
                        Text(
                            text = selectedAcc.account.displayLabel(),
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenAssistant) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = stringResource(R.string.ai_title),
                            tint = SafiMint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(onClick = onOpenAccountPicker) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.accounts_title),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.settings_title),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // ─── Floating Hero Balance (NO box) ──────────────────
        item(key = "hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onTogglePrivacy)
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (state.isCreditSelected) {
                    Text(
                        text = stringResource(R.string.credit_used),
                        style = MaterialTheme.typography.labelMedium,
                        color = SafiAmber
                    )
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    text = formatEgp(
                        piasters = state.heroAmount,
                        isArabic = isArabic,
                        showDecimals = false,
                        withCurrency = true,
                        hideAmounts = hideAmounts
                    ),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 42.sp,
                        letterSpacing = (-0.5).sp
                    ),
                    color = cs.onBackground,
                    maxLines = 1
                )
                Spacer(Modifier.height(6.dp))
                val inStr = formatEgp(state.monthIn, isArabic, withCurrency = false, hideAmounts = hideAmounts)
                val outStr = formatEgp(state.monthOut, isArabic, withCurrency = false, hideAmounts = hideAmounts)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "+$inStr ${stringResource(R.string.income_label)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SafiMint
                    )
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = "−$outStr ${stringResource(R.string.expense_label)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        // ─── 3 Revolut-style Circular Action Buttons ─────────
        item(key = "actions") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                CircularAction(
                    icon = Icons.Default.Add,
                    label = stringResource(R.string.action_add),
                    onClick = onOpenAddExpense
                )
                CircularAction(
                    icon = Icons.Default.SwapHoriz,
                    label = stringResource(R.string.action_transfer),
                    onClick = onOpenTransfer
                )
                CircularAction(
                    icon = Icons.Default.Sms,
                    label = stringResource(R.string.action_sms),
                    onClick = onOpenSmsImport
                )
            }
        }

        // ─── Subtle Pending Bank Alert Pill ──────────────────
        if (state.pending.isNotEmpty()) {
            item(key = "pending_banner") {
                val msg = if (state.pending.size == 1) {
                    stringResource(R.string.pending_banner_one)
                } else {
                    stringResource(R.string.pending_banner_many, state.pending.size)
                }
                Surface(
                    onClick = onOpenPendingInbox,
                    shape = RoundedCornerShape(16.dp),
                    color = SafiAmber.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = SafiAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelLarge,
                            color = SafiAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // ─── "All" View: Clean Vertical Accounts List (tap any row to open it) ──
        if (state.selectedAccountId == -1L) {
            item(key = "your_accounts_card") {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Text(
                        text = stringResource(R.string.your_accounts),
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cs.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            orderedAccounts.forEachIndexed { idx, item ->
                                val isCredit = item.account.kind == "credit"
                                val kindText = when (item.account.kind) {
                                    "credit" -> stringResource(R.string.kind_credit)
                                    "wallet" -> stringResource(R.string.kind_wallet)
                                    else -> stringResource(R.string.kind_debit)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectAccount(item.account.id) }
                                        .padding(horizontal = 16.dp, vertical = 15.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isCredit) SafiAmber else SafiMint)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = item.account.displayLabel(),
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                                color = cs.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isCredit) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = SafiAmber.copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.due_short),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = SafiAmber,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (!isCredit) {
                                            Text(
                                                text = kindText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = formatEgp(item.balance, isArabic, hideAmounts = hideAmounts),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isCredit && item.balance > 0L) SafiAmber else cs.onSurface
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (idx < orderedAccounts.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        thickness = 0.5.dp,
                                        color = cs.outline.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // ─── Specific Account View: Activity Feed ────────
            item(key = "activity_header") {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.recent_activity),
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onBackground
                        )
                        IconButton(
                            onClick = {
                                showSearch = !showSearch
                                if (!showSearch) onSearchChange("")
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    AnimatedVisibility(visible = showSearch) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            placeholder = {
                                Text(
                                    stringResource(R.string.search_hint),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = cs.outline,
                                unfocusedBorderColor = cs.outline,
                                focusedContainerColor = cs.surface,
                                unfocusedContainerColor = cs.surface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 4.dp)
                        )
                    }
                }
            }

            if (grouped.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.empty_activity_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.empty_activity_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                }
            } else {
                grouped.forEach { (dateStr, dayExpenses) ->
                    item(key = "day_$dateStr") {
                        Text(
                            text = formatDayHeader(
                                dateStr = dateStr,
                                today = state.today,
                                todayLabel = stringResource(R.string.today),
                                yesterdayLabel = stringResource(R.string.yesterday),
                                isArabic = isArabic
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp)
                        )
                    }

                    itemsIndexed(
                        items = dayExpenses,
                        key = { _, e -> "exp_${e.id}" }
                    ) { idx, expense ->
                        ExpenseRow(
                            expense = expense,
                            isArabic = isArabic,
                            hideAmounts = hideAmounts,
                            onClick = { onEditExpense(expense) },
                            onDelete = { onDeleteExpense(expense) }
                        )
                        if (idx < dayExpenses.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 74.dp, end = 20.dp),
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

@Composable
private fun CircularAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(cs.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = cs.onBackground,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseRow(
    expense: Expense,
    isArabic: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val visual = categoryVisual(expense.category)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                true
            } else false
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SafiCoral.copy(alpha = 0.18f))
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.delete),
                    tint = SafiCoral
                )
            }
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(cs.background)
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(visual.tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = null,
                    tint = visual.tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val primaryText = expense.note.ifBlank { displayCategory(expense.category, isArabic) }
                Text(
                    text = primaryText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = cs.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subParts = buildList {
                    if (expense.note.isNotBlank()) add(displayCategory(expense.category, isArabic))
                    if (expense.time.isNotBlank()) add(expense.time)
                }
                if (subParts.isNotEmpty()) {
                    Text(
                        text = subParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            val sign = if (expense.direction == "in") "+" else "−"
            val amtColor = if (expense.direction == "in") SafiMint else cs.onBackground
            Text(
                text = if (hideAmounts) "••••" else "$sign${formatEgp(expense.amount, isArabic, withCurrency = false)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = amtColor,
                maxLines = 1
            )
        }
    }
}

private fun formatDayHeader(
    dateStr: String,
    today: LocalDate,
    todayLabel: String,
    yesterdayLabel: String,
    isArabic: Boolean
): String {
    val d = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: return dateStr
    return when (d) {
        today -> todayLabel
        today.minusDays(1) -> yesterdayLabel
        else -> {
            val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
            d.format(DateTimeFormatter.ofPattern("d MMM", locale))
        }
    }
}
