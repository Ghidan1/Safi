package com.ahmed.safi.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ahmed.safi.AppPrefs
import com.ahmed.safi.AppUpdater
import com.ahmed.safi.R
import com.ahmed.safi.ReleaseInfo
import com.ahmed.safi.data.Account
import com.ahmed.safi.data.Budget
import com.ahmed.safi.data.EXPENSE_CATEGORIES
import com.ahmed.safi.data.Expense
import com.ahmed.safi.data.INCOME_CATEGORIES
import com.ahmed.safi.data.Installment
import com.ahmed.safi.data.PendingTransaction
import com.ahmed.safi.data.SmsPreviewRow
import com.ahmed.safi.data.SmsSaveResult
import com.ahmed.safi.data.Subscription
import com.ahmed.safi.data.defaultShortName
import com.ahmed.safi.data.parseMoneyToPiasters
import com.ahmed.safi.data.piastersToInput
import com.ahmed.safi.displayCategory
import com.ahmed.safi.formatEgp
import com.ahmed.safi.work.BankNotifHelper
import kotlinx.coroutines.launch
import java.time.LocalDate

// ─── 1. Account Picker & Manager Sheet ───────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountPickerSheet(
    accounts: List<AccountWithBalance>,
    selectedAccountId: Long,
    isArabic: Boolean,
    onSelect: (Long) -> Unit,
    onSaveAccount: (Account) -> Unit,
    onDeleteAccount: (Account) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val hideAmounts = LocalHideAmounts.current
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var addingNew by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.accounts_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                TextButton(onClick = { addingNew = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_account))
                }
            }

            Spacer(Modifier.height(8.dp))

            // All Accounts option
            val totalCash = accounts.filter { it.account.kind != "credit" }.sumOf { it.balance }
            AccountPickerRow(
                title = stringResource(R.string.all_accounts),
                subtitle = "",
                amount = formatEgp(totalCash, isArabic, hideAmounts = hideAmounts),
                selected = selectedAccountId == -1L,
                onClick = { onSelect(-1L); onDismiss() },
                onEdit = null
            )

            HorizontalDivider(color = cs.outline.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))

            accounts.forEach { item ->
                val kindLabel = when (item.account.kind) {
                    "credit" -> stringResource(R.string.kind_credit)
                    "wallet" -> stringResource(R.string.kind_wallet)
                    else -> stringResource(R.string.kind_debit)
                }
                AccountPickerRow(
                    title = item.account.displayLabel(),
                    subtitle = kindLabel,
                    amount = formatEgp(item.balance, isArabic, hideAmounts = hideAmounts),
                    selected = selectedAccountId == item.account.id,
                    onClick = { onSelect(item.account.id); onDismiss() },
                    onEdit = { editingAccount = item.account }
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (addingNew || editingAccount != null) {
        AccountEditorDialog(
            initial = editingAccount,
            canDelete = editingAccount != null && accounts.size > 1,
            onSave = {
                onSaveAccount(it)
                addingNew = false
                editingAccount = null
            },
            onDelete = {
                editingAccount?.let(onDeleteAccount)
                editingAccount = null
            },
            onDismiss = {
                addingNew = false
                editingAccount = null
            }
        )
    }
}

@Composable
private fun AccountPickerRow(
    title: String,
    subtitle: String,
    amount: String,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: (() -> Unit)?
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) cs.surfaceVariant else cs.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        Text(amount, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
        if (onEdit != null) {
            IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit), tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        } else if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Default.Check, contentDescription = null, tint = SafiMint, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun AccountEditorDialog(
    initial: Account?,
    canDelete: Boolean,
    onSave: (Account) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var bank by remember { mutableStateOf(initial?.bank.orEmpty()) }
    var kind by remember { mutableStateOf(initial?.kind ?: "debit") }
    var last4 by remember { mutableStateOf(initial?.last4.orEmpty()) }
    var linked4 by remember { mutableStateOf(initial?.linkedCardLast4.orEmpty()) }
    var opening by remember { mutableStateOf(initial?.let { piastersToInput(it.openingBalance) } ?: "0") }
    var stmtDay by remember { mutableStateOf((initial?.statementDay ?: 20).toString()) }
    var dueDay by remember { mutableStateOf((initial?.statementDueDay ?: 15).toString()) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (initial == null) R.string.add_account else R.string.edit_account))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.account_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bank,
                    onValueChange = { bank = it },
                    label = { Text(stringResource(R.string.account_bank)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "debit" to R.string.kind_debit,
                        "credit" to R.string.kind_credit,
                        "wallet" to R.string.kind_wallet
                    ).forEach { (k, res) ->
                        FilterChip(
                            selected = kind == k,
                            onClick = { kind = k },
                            label = { Text(stringResource(res), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = last4,
                    onValueChange = { last4 = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.account_last4)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = linked4,
                    onValueChange = { linked4 = it.filter(Char::isDigit).take(4) },
                    label = { Text(stringResource(R.string.account_linked_last4)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (kind != "credit") {
                    OutlinedTextField(
                        value = opening,
                        onValueChange = { opening = it },
                        label = { Text(stringResource(R.string.opening_balance)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = stmtDay,
                            onValueChange = { stmtDay = it.filter(Char::isDigit).take(2) },
                            label = { Text(stringResource(R.string.statement_day)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dueDay,
                            onValueChange = { dueDay = it.filter(Char::isDigit).take(2) },
                            label = { Text(stringResource(R.string.statement_due_day)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (canDelete) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = SafiCoral)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.delete))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val trimmedName = name.trim()
                    val trimmedBank = bank.trim()
                    val acc = Account(
                        id = initial?.id ?: 0L,
                        name = trimmedName,
                        bank = trimmedBank,
                        kind = kind,
                        last4 = last4.trim(),
                        linkedCardLast4 = linked4.trim().takeIf { it.isNotBlank() },
                        openingBalance = if (kind == "credit") 0L else (parseMoneyToPiasters(opening) ?: 0L),
                        shortName = defaultShortName(trimmedName, trimmedBank, kind, last4.trim()),
                        statementDay = (stmtDay.toIntOrNull() ?: 20).coerceIn(1, 31),
                        statementDueDay = (dueDay.toIntOrNull() ?: 15).coerceIn(1, 31),
                        statementConfirmDay = initial?.statementConfirmDay ?: 28
                    )
                    onSave(acc)
                }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            text = { Text(stringResource(R.string.delete_account_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = { confirmDelete = false; onDelete() },
                    colors = ButtonDefaults.textButtonColors(contentColor = SafiCoral)
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

// ─── 2. Add / Edit Expense Sheet ─────────────────────────────
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditExpenseSheet(
    initial: Expense?,
    accounts: List<Account>,
    defaultAccountId: Long,
    isArabic: Boolean,
    onSave: (Expense) -> Unit,
    onDelete: ((Expense) -> Unit)?,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var direction by remember { mutableStateOf(initial?.direction ?: "out") }
    var amountStr by remember { mutableStateOf(initial?.let { piastersToInput(it.amount) } ?: "") }
    var accountId by remember {
        mutableStateOf(
            initial?.accountId
                ?: accounts.firstOrNull { it.id == defaultAccountId }?.id
                ?: accounts.firstOrNull()?.id
                ?: 1L
        )
    }
    var category by remember {
        mutableStateOf(initial?.category ?: if (direction == "in") "مرتب" else "أكل وشرب")
    }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var date by remember { mutableStateOf(initial?.date ?: LocalDate.now().toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val invalidAmtText = stringResource(R.string.invalid_amount)

    val categories = if (direction == "in") INCOME_CATEGORIES else EXPENSE_CATEGORIES

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(if (initial == null) R.string.add_transaction else R.string.edit_transaction),
                    style = MaterialTheme.typography.titleLarge
                )
                if (initial != null && onDelete != null) {
                    IconButton(onClick = { onDelete(initial); onDismiss() }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = SafiCoral)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = direction == "out",
                    onClick = {
                        direction = "out"
                        if (category !in EXPENSE_CATEGORIES) category = EXPENSE_CATEGORIES.first()
                    },
                    label = { Text(stringResource(R.string.type_expense)) }
                )
                FilterChip(
                    selected = direction == "in",
                    onClick = {
                        direction = "in"
                        if (category !in INCOME_CATEGORIES) category = INCOME_CATEGORIES.first()
                    },
                    label = { Text(stringResource(R.string.type_income)) }
                )
            }

            OutlinedTextField(
                value = amountStr,
                onValueChange = { amountStr = it; errorMsg = null },
                label = { Text(stringResource(R.string.amount_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = errorMsg != null,
                supportingText = errorMsg?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.note_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = date,
                onValueChange = { date = it },
                label = { Text(stringResource(R.string.date_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(stringResource(R.string.account_label), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                accounts.forEach { acc ->
                    FilterChip(
                        selected = accountId == acc.id,
                        onClick = { accountId = acc.id },
                        label = { Text(acc.displayLabel()) }
                    )
                }
            }

            Text(stringResource(R.string.category_label), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(displayCategory(cat, isArabic)) }
                    )
                }
            }

            Button(
                onClick = {
                    val piasters = parseMoneyToPiasters(amountStr)
                    if (piasters == null || piasters <= 0L) {
                        errorMsg = invalidAmtText
                        return@Button
                    }
                    val safeDate = runCatching { LocalDate.parse(date.trim()).toString() }
                        .getOrElse { LocalDate.now().toString() }
                    onSave(
                        Expense(
                            id = initial?.id ?: 0L,
                            accountId = accountId,
                            amount = piasters,
                            direction = direction,
                            category = category,
                            note = note.trim(),
                            date = safeDate,
                            time = initial?.time.orEmpty(),
                            reference = initial?.reference.orEmpty(),
                            rawSms = initial?.rawSms.orEmpty()
                        )
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(stringResource(R.string.save))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

// ─── 3. Internal Transfer Sheet ──────────────────────────────
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransferSheet(
    accounts: List<Account>,
    defaultFromId: Long,
    onTransfer: (from: Account, to: Account, amount: Long, date: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.transfer_title), style = MaterialTheme.typography.titleLarge)

            if (accounts.size < 2) {
                Text(
                    text = stringResource(R.string.transfer_need_two_accounts),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
            } else {
                var fromId by remember {
                    mutableStateOf(accounts.firstOrNull { it.id == defaultFromId }?.id ?: accounts.first().id)
                }
                var toId by remember {
                    mutableStateOf(accounts.firstOrNull { it.id != fromId }?.id ?: accounts.last().id)
                }
                var amountStr by remember { mutableStateOf("") }
                var note by remember { mutableStateOf("") }
                var error by remember { mutableStateOf<String?>(null) }
                val sameErr = stringResource(R.string.transfer_same_account)
                val amtErr = stringResource(R.string.invalid_amount)

                Text(stringResource(R.string.from_account), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = fromId == acc.id,
                            onClick = { fromId = acc.id; error = null },
                            label = { Text(acc.displayLabel()) }
                        )
                    }
                }

                Text(stringResource(R.string.to_account), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = toId == acc.id,
                            onClick = { toId = acc.id; error = null },
                            label = { Text(acc.displayLabel()) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it; error = null },
                    label = { Text(stringResource(R.string.amount_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.transfer_note_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (error != null) {
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = SafiCoral)
                }

                Button(
                    onClick = {
                        if (fromId == toId) {
                            error = sameErr; return@Button
                        }
                        val amt = parseMoneyToPiasters(amountStr)
                        if (amt == null || amt <= 0L) {
                            error = amtErr; return@Button
                        }
                        val from = accounts.first { it.id == fromId }
                        val to = accounts.first { it.id == toId }
                        onTransfer(from, to, amt, LocalDate.now().toString(), note)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(stringResource(R.string.confirm))
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

// ─── 4. SMS Import Sheet (Scan Inbox + Paste SMS) ─────────────
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmsImportSheet(
    initialText: String,
    accounts: List<Account>,
    isArabic: Boolean,
    onPreview: suspend (String) -> List<SmsPreviewRow>,
    onScanInbox: suspend (Int) -> List<SmsPreviewRow>,
    onSaveRows: suspend (List<SmsPreviewRow>, Map<String, Long>) -> SmsSaveResult,
    onResult: (SmsSaveResult) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var scanMode by remember { mutableStateOf(initialText.isBlank()) }
    var rawText by remember { mutableStateOf(initialText) }
    var selectedDays by remember { mutableStateOf(30) }
    var scanning by remember { mutableStateOf(false) }
    var hasScanned by remember { mutableStateOf(false) }
    var permDenied by remember { mutableStateOf(false) }
    var selectedSender by remember { mutableStateOf<String?>(null) }

    var rows by remember { mutableStateOf<List<SmsPreviewRow>>(emptyList()) }
    val rowSelected = remember { mutableStateMapOf<Int, Boolean>() }
    val linkDigitsChecked = remember { mutableStateMapOf<String, Boolean>() }

    fun triggerScan(days: Int) {
        scope.launch {
            scanning = true
            permDenied = false
            selectedSender = null
            val scanned = onScanInbox(days)
            rows = scanned
            rowSelected.clear()
            scanned.forEachIndexed { idx, r ->
                rowSelected[idx] = r.parsed != null && !r.duplicate
            }
            hasScanned = true
            scanning = false
        }
    }

    val smsPermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            triggerScan(selectedDays)
        } else {
            permDenied = true
        }
    }

    LaunchedEffect(rawText, scanMode) {
        if (!scanMode) {
            val preview = if (rawText.isBlank()) emptyList() else onPreview(rawText)
            rows = preview
            rowSelected.clear()
            preview.forEachIndexed { idx, r ->
                rowSelected[idx] = r.parsed != null && !r.duplicate
            }
        }
    }

    val senders = remember(rows) {
        rows.map { it.sender }.filter { it.isNotBlank() }.distinct()
    }
    val visibleIndexed = remember(rows, selectedSender) {
        rows.mapIndexedNotNull { idx, r ->
            if (selectedSender == null || r.sender == selectedSender) idx to r else null
        }
    }

    val readyRows = visibleIndexed.filter { (idx, r) ->
        (rowSelected[idx] != false) && r.parsed != null && r.accountId != null && !r.duplicate
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.sms_title), style = MaterialTheme.typography.titleLarge)

            // 2-mode toggle: Scan Inbox vs Paste SMS
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = scanMode,
                    onClick = {
                        scanMode = true
                        if (!hasScanned) rows = emptyList()
                    },
                    label = { Text(stringResource(R.string.sms_tab_scan)) }
                )
                FilterChip(
                    selected = !scanMode,
                    onClick = { scanMode = false },
                    label = { Text(stringResource(R.string.sms_tab_paste)) }
                )
            }

            if (scanMode) {
                // Duration selector chips
                val ranges = listOf(
                    7 to R.string.sms_range_7d,
                    30 to R.string.sms_range_1m,
                    90 to R.string.sms_range_3m,
                    180 to R.string.sms_range_6m,
                    365 to R.string.sms_range_1y
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ranges.forEach { (days, labelRes) ->
                        FilterChip(
                            selected = selectedDays == days,
                            onClick = { selectedDays = days },
                            label = { Text(stringResource(labelRes), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedButton(
                    enabled = !scanning,
                    onClick = {
                        val hasPerm = androidx.core.content.ContextCompat.checkSelfPermission(
                            ctx,
                            android.Manifest.permission.READ_SMS
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            triggerScan(selectedDays)
                        } else {
                            smsPermLauncher.launch(android.Manifest.permission.READ_SMS)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(if (scanning) R.string.sms_scanning else R.string.sms_scan_btn))
                }

                if (permDenied) {
                    Text(
                        text = stringResource(R.string.sms_perm_needed),
                        style = MaterialTheme.typography.bodySmall,
                        color = SafiAmber
                    )
                }

                if (senders.size > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedSender == null,
                            onClick = { selectedSender = null },
                            label = { Text(stringResource(R.string.all_short), style = MaterialTheme.typography.labelSmall) }
                        )
                        senders.forEach { s ->
                            FilterChip(
                                selected = selectedSender == s,
                                onClick = { selectedSender = s },
                                label = { Text(s, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    placeholder = { Text(stringResource(R.string.sms_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (visibleIndexed.isEmpty()) {
                val emptyText = if (scanMode) {
                    if (hasScanned && !scanning) stringResource(R.string.sms_scan_empty) else ""
                } else {
                    stringResource(R.string.sms_preview_empty)
                }
                if (emptyText.isNotBlank()) {
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            } else {
                val selectableVisible = visibleIndexed.filter { (_, r) -> r.parsed != null && !r.duplicate }
                if (selectableVisible.isNotEmpty()) {
                    val selectedInVisible = selectableVisible.count { (idx, _) -> rowSelected[idx] != false }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$selectedInVisible / ${selectableVisible.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                val target = selectedInVisible == 0
                                selectableVisible.forEach { (idx, _) -> rowSelected[idx] = target }
                            }
                        ) {
                            Text(
                                text = stringResource(
                                    if (selectedInVisible > 0) R.string.sms_deselect_all else R.string.sms_select_all
                                )
                            )
                        }
                    }
                }
                visibleIndexed.forEach { (idx, row) ->
                    val checked = rowSelected[idx] != false && !row.duplicate
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val p = row.parsed
                            if (p == null) {
                                Text(stringResource(R.string.sms_unparsed), style = MaterialTheme.typography.bodySmall, color = SafiCoral)
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!row.duplicate) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { rowSelected[idx] = it },
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = p.merchant.ifBlank { row.sender.ifBlank { displayCategory(row.category, isArabic) } },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = (if (p.direction == "in") "+" else "−") + formatEgp(p.amount, isArabic),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (p.direction == "in") SafiMint else cs.onSurface
                                    )
                                }
                                Text(
                                    text = listOf(row.sender.takeIf { it.isNotBlank() }, p.date, p.time, p.last4.takeIf { it.isNotBlank() }?.let { "••••$it" })
                                        .filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                                if (row.duplicate) {
                                    Text(stringResource(R.string.sms_duplicate), style = MaterialTheme.typography.labelSmall, color = SafiAmber)
                                } else if (checked) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        accounts.forEach { acc ->
                                            FilterChip(
                                                selected = row.accountId == acc.id,
                                                onClick = {
                                                    rows = rows.toMutableList().also {
                                                        it[idx] = row.copy(accountId = acc.id)
                                                    }
                                                },
                                                label = { Text(acc.displayLabel(), style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    if (row.unknownLast4 != null && row.accountId != null) {
                                        val digits = row.unknownLast4
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(
                                                checked = linkDigitsChecked[digits] ?: true,
                                                onCheckedChange = { linkDigitsChecked[digits] = it }
                                            )
                                            Text(
                                                text = stringResource(R.string.sms_link_digits, digits),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                enabled = readyRows.isNotEmpty(),
                onClick = {
                    scope.launch {
                        val toSave = readyRows.map { it.second }
                        val links = buildMap {
                            toSave.forEach { r ->
                                val d = r.unknownLast4
                                val a = r.accountId
                                if (d != null && a != null && (linkDigitsChecked[d] != false)) {
                                    put(d, a)
                                }
                            }
                        }
                        val res = onSaveRows(toSave, links)
                        onResult(res)
                        onDismiss()
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(stringResource(R.string.sms_save_count, readyRows.size))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

// ─── 5. Pending Bank Notifications Inbox Sheet ───────────────
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PendingInboxSheet(
    items: List<PendingTransaction>,
    accounts: List<Account>,
    isArabic: Boolean,
    onApprove: (PendingTransaction, Long, String) -> Unit,
    onDismissItem: (PendingTransaction) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.pending_title), style = MaterialTheme.typography.titleLarge)
                if (items.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text(stringResource(R.string.pending_clear_all), color = SafiCoral)
                    }
                }
            }

            if (items.isEmpty()) {
                Text(stringResource(R.string.pending_empty), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            } else {
                items.forEach { item ->
                    val defaultAcc = remember(item.id, accounts) {
                        accounts.firstOrNull {
                            item.last4.isNotBlank() && (it.last4 == item.last4 || it.linkedCardLast4 == item.last4)
                        }?.id ?: accounts.firstOrNull()?.id ?: 1L
                    }
                    var selectedAccId by remember(item.id) { mutableStateOf(defaultAcc) }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = item.note.ifBlank { displayCategory(item.category, isArabic) },
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = (if (item.direction == "in") "+" else "−") + formatEgp(item.amount, isArabic),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (item.direction == "in") SafiMint else cs.onSurface
                                )
                            }
                            Text(
                                text = listOf(item.date, item.time, item.last4.takeIf { it.isNotBlank() }?.let { "••••$it" })
                                    .filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                accounts.forEach { acc ->
                                    FilterChip(
                                        selected = selectedAccId == acc.id,
                                        onClick = { selectedAccId = acc.id },
                                        label = { Text(acc.displayLabel(), style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onApprove(item, selectedAccId, item.category) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(stringResource(R.string.pending_approve))
                                }
                                OutlinedButton(
                                    onClick = { onDismissItem(item) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(stringResource(R.string.pending_dismiss))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ─── 6. Installments Sheet ───────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstallmentsSheet(
    account: Account,
    installments: List<Installment>,
    isArabic: Boolean,
    onSave: (Installment) -> Unit,
    onDelete: (Installment) -> Unit,
    onPayOneMonth: (Installment) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Installment?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(stringResource(R.string.active_installments), style = MaterialTheme.typography.titleLarge)
                    Text(account.displayLabel(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                TextButton(onClick = { adding = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add))
                }
            }

            if (installments.isEmpty()) {
                Text(stringResource(R.string.no_installments), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            } else {
                installments.forEach { inst ->
                    Surface(
                        onClick = { editing = inst },
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inst.itemName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${formatEgp(inst.monthlyAmount, isArabic)} · ${stringResource(R.string.installment_progress_fmt, inst.monthsPaid, inst.totalMonths)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            if (inst.isActive) {
                                TextButton(onClick = { onPayOneMonth(inst) }) {
                                    Text(stringResource(R.string.record_installment_payment), color = SafiMint)
                                }
                            }
                            IconButton(onClick = { editing = inst }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit), tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onDelete(inst) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), tint = SafiCoral, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (adding || editing != null) {
        val current = editing
        var item by remember(current?.id) { mutableStateOf(current?.itemName.orEmpty()) }
        var monthly by remember(current?.id) { mutableStateOf(current?.let { piastersToInput(it.monthlyAmount) } ?: "") }
        var total by remember(current?.id) { mutableStateOf((current?.totalMonths ?: 12).toString()) }
        var paid by remember(current?.id) { mutableStateOf((current?.monthsPaid ?: 0).toString()) }
        AlertDialog(
            onDismissRequest = { adding = false; editing = null },
            title = {
                Text(stringResource(if (current == null) R.string.add_installment else R.string.edit_installment))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = item,
                        onValueChange = { item = it },
                        label = { Text(stringResource(R.string.installment_item)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = monthly,
                        onValueChange = { monthly = it },
                        label = { Text(stringResource(R.string.installment_monthly)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = total,
                            onValueChange = { total = it.filter(Char::isDigit).take(3) },
                            label = { Text(stringResource(R.string.installment_months)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = paid,
                            onValueChange = { paid = it.filter(Char::isDigit).take(3) },
                            label = { Text(stringResource(R.string.installment_paid_months)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = parseMoneyToPiasters(monthly) ?: return@Button
                        val t = total.toIntOrNull()?.coerceAtLeast(1) ?: return@Button
                        val p = (paid.toIntOrNull() ?: 0).coerceIn(0, t)
                        if (item.isBlank() || amt <= 0L) return@Button
                        onSave(
                            Installment(
                                id = current?.id ?: 0L,
                                accountId = current?.accountId ?: account.id,
                                itemName = item.trim(),
                                monthlyAmount = amt,
                                totalMonths = t,
                                monthsPaid = p,
                                firstInstallmentDate = current?.firstInstallmentDate ?: LocalDate.now().toString(),
                                note = current?.note.orEmpty()
                            )
                        )
                        adding = false
                        editing = null
                    }
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { adding = false; editing = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

// ─── 6b. Debt Edit Dialog (ليك وعليك) ────────────────────────
@Composable
fun DebtEditDialog(
    initial: com.ahmed.safi.data.DebtItem?,
    onSave: (com.ahmed.safi.data.DebtItem) -> Unit,
    onDelete: ((com.ahmed.safi.data.DebtItem) -> Unit)?,
    onDismiss: () -> Unit
) {
    var person by remember { mutableStateOf(initial?.personName.orEmpty()) }
    var amountStr by remember { mutableStateOf(initial?.let { piastersToInput(it.amount) } ?: "") }
    var kind by remember { mutableStateOf(initial?.kind ?: "lent") }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var dueDate by remember { mutableStateOf(initial?.dueDate.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.add_debt else R.string.edit_debt)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = kind == "lent",
                        onClick = { kind = "lent" },
                        label = { Text(stringResource(R.string.debt_lent)) }
                    )
                    FilterChip(
                        selected = kind == "borrowed",
                        onClick = { kind = "borrowed" },
                        label = { Text(stringResource(R.string.debt_borrowed)) }
                    )
                }
                OutlinedTextField(
                    value = person,
                    onValueChange = { person = it },
                    label = { Text(stringResource(R.string.debt_person)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text(stringResource(R.string.amount_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.debt_note)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dueDate,
                    onValueChange = { dueDate = it },
                    label = { Text(stringResource(R.string.debt_due_date)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (initial != null && onDelete != null) {
                    TextButton(
                        onClick = { onDelete(initial); onDismiss() },
                        colors = ButtonDefaults.textButtonColors(contentColor = SafiCoral)
                    ) { Text(stringResource(R.string.delete)) }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = parseMoneyToPiasters(amountStr) ?: return@Button
                if (person.isBlank() || amt <= 0L) return@Button
                val safeDue = dueDate.trim().takeIf { it.isNotBlank() }?.let {
                    runCatching { LocalDate.parse(it).toString() }.getOrDefault(it)
                } ?: ""
                onSave(
                    com.ahmed.safi.data.DebtItem(
                        id = initial?.id ?: 0L,
                        personName = person.trim(),
                        amount = amt,
                        kind = kind,
                        note = note.trim(),
                        dueDate = safeDue,
                        settled = initial?.settled ?: false,
                        createdAt = initial?.createdAt ?: System.currentTimeMillis()
                    )
                )
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

// ─── 7. Budget Edit Dialog ───────────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetEditDialog(
    initial: Budget?,
    accounts: List<Account>,
    isArabic: Boolean,
    onSave: (Budget) -> Unit,
    onDelete: ((Budget) -> Unit)?,
    onDismiss: () -> Unit
) {
    var accountId by remember { mutableStateOf(initial?.accountId ?: accounts.firstOrNull()?.id ?: 1L) }
    var category by remember { mutableStateOf(initial?.category ?: EXPENSE_CATEGORIES.first()) }
    var limitStr by remember { mutableStateOf(initial?.let { piastersToInput(it.monthlyLimit) } ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.add_budget else R.string.edit_budget)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = limitStr,
                    onValueChange = { limitStr = it },
                    label = { Text(stringResource(R.string.monthly_limit)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(stringResource(R.string.account_label), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = accountId == acc.id,
                            onClick = { accountId = acc.id },
                            label = { Text(acc.displayLabel(), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text(stringResource(R.string.category_label), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EXPENSE_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(displayCategory(cat, isArabic), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (initial != null && onDelete != null) {
                    TextButton(
                        onClick = { onDelete(initial); onDismiss() },
                        colors = ButtonDefaults.textButtonColors(contentColor = SafiCoral)
                    ) { Text(stringResource(R.string.delete)) }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val limit = parseMoneyToPiasters(limitStr) ?: return@Button
                if (limit <= 0L) return@Button
                onSave(Budget(id = initial?.id ?: 0L, accountId = accountId, category = category, monthlyLimit = limit))
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

// ─── 8. Subscription Edit Dialog ─────────────────────────────
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubscriptionEditDialog(
    initial: Subscription?,
    accounts: List<Account>,
    onSave: (Subscription) -> Unit,
    onDelete: ((Subscription) -> Unit)?,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var amountStr by remember { mutableStateOf(initial?.let { piastersToInput(it.amount) } ?: "") }
    var cycle by remember { mutableStateOf(initial?.cycle ?: "monthly") }
    var nextDate by remember { mutableStateOf(initial?.nextRenewalDate ?: LocalDate.now().plusMonths(1).toString()) }
    var accountId by remember { mutableStateOf(initial?.accountId ?: accounts.firstOrNull()?.id ?: 1L) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.add_subscription else R.string.edit_subscription)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.sub_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text(stringResource(R.string.amount_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = cycle == "monthly",
                        onClick = { cycle = "monthly" },
                        label = { Text(stringResource(R.string.sub_cycle_monthly)) }
                    )
                    FilterChip(
                        selected = cycle == "yearly",
                        onClick = { cycle = "yearly" },
                        label = { Text(stringResource(R.string.sub_cycle_yearly)) }
                    )
                }
                OutlinedTextField(
                    value = nextDate,
                    onValueChange = { nextDate = it },
                    label = { Text(stringResource(R.string.sub_next_date)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = accountId == acc.id,
                            onClick = { accountId = acc.id },
                            label = { Text(acc.displayLabel(), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (initial != null && onDelete != null) {
                    TextButton(
                        onClick = { onDelete(initial); onDismiss() },
                        colors = ButtonDefaults.textButtonColors(contentColor = SafiCoral)
                    ) { Text(stringResource(R.string.delete)) }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = parseMoneyToPiasters(amountStr) ?: return@Button
                if (name.isBlank() || amt <= 0L) return@Button
                val safeDate = runCatching { LocalDate.parse(nextDate.trim()).toString() }
                    .getOrElse { LocalDate.now().toString() }
                onSave(
                    Subscription(
                        id = initial?.id ?: 0L,
                        accountId = accountId,
                        name = name.trim(),
                        amount = amt,
                        cycle = cycle,
                        nextRenewalDate = safeDate
                    )
                )
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

// ─── 9. Minimal Settings Sheet ───────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    isArabic: Boolean,
    darkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onChangeLanguage: (String) -> Unit,
    onOpenSmsFilter: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    val notifAccessOn = remember { BankNotifHelper.isEnabled(ctx) }
    var biometricOn by remember { mutableStateOf(AppPrefs.isBiometricEnabled(ctx)) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadPct by remember { mutableStateOf(0) }
    val versionName = remember { AppUpdater.installedVersion(ctx) }

    val checkingText = stringResource(R.string.update_checking)
    val upToDateText = stringResource(R.string.update_up_to_date)
    val errorText = stringResource(R.string.update_error)
    val downloadingText = stringResource(R.string.update_downloading)
    val allowInstallText = stringResource(R.string.update_allow_install)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge)

            // Auto Bank Notification Access
            Surface(
                onClick = {
                    runCatching {
                        ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                },
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.settings_auto_capture), style = MaterialTheme.typography.titleSmall)
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (notifAccessOn) SafiMint else SafiAmber)
                        )
                    }
                    Text(
                        text = stringResource(
                            if (notifAccessOn) R.string.settings_auto_capture_on else R.string.settings_auto_capture_off
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (notifAccessOn) SafiMint else cs.onSurfaceVariant
                    )
                    if (!notifAccessOn) {
                        Text(
                            text = stringResource(R.string.settings_restricted_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            // Bank SMS Filter (strict account digits / allowed senders / ignored keywords)
            Surface(
                onClick = { onDismiss(); onOpenSmsFilter() },
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.sms_filter_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(R.string.sms_filter_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            // Safi Assistant — Optional Gemini API Key
            var showGeminiKeyDialog by remember { mutableStateOf(false) }
            var hasGeminiKey by remember { mutableStateOf(AppPrefs.getGeminiApiKey(ctx).isNotBlank()) }
            Surface(
                onClick = { showGeminiKeyDialog = true },
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.ai_key_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(if (hasGeminiKey) R.string.ai_key_subtitle_set else R.string.ai_key_subtitle_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasGeminiKey) SafiMint else cs.onSurfaceVariant
                    )
                }
            }
            if (showGeminiKeyDialog) {
                GeminiKeyDialog(
                    initialKey = AppPrefs.getGeminiApiKey(ctx),
                    onSave = { k ->
                        AppPrefs.setGeminiApiKey(ctx, k)
                        hasGeminiKey = k.trim().isNotBlank()
                        showGeminiKeyDialog = false
                    },
                    onDismiss = { showGeminiKeyDialog = false }
                )
            }

            // Biometric Lock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.settings_biometric), style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = biometricOn,
                    onCheckedChange = {
                        biometricOn = it
                        AppPrefs.setBiometricEnabled(ctx, it)
                    }
                )
            }

            // Dark Mode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.settings_dark_mode), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = darkMode, onCheckedChange = onToggleDarkMode)
            }

            // Language
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isArabic,
                        onClick = { onChangeLanguage("ar") },
                        label = { Text(stringResource(R.string.lang_arabic)) }
                    )
                    FilterChip(
                        selected = !isArabic,
                        onClick = { onChangeLanguage("en") },
                        label = { Text(stringResource(R.string.lang_english)) }
                    )
                }
            }

            HorizontalDivider(color = cs.outline.copy(alpha = 0.6f))

            Text(stringResource(R.string.settings_backup_section), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)

            OutlinedButton(
                onClick = { onDismiss(); onImportJson() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.settings_import_json))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onDismiss(); onExportJson() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.settings_export_json), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { onDismiss(); onExportCsv() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.settings_export_csv), style = MaterialTheme.typography.labelMedium)
                }
            }

            HorizontalDivider(color = cs.outline.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_version_fmt, versionName),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
                TextButton(
                    onClick = {
                        updateStatus = checkingText
                        scope.launch {
                            AppUpdater.checkLatest(ctx).onSuccess { rel ->
                                if (rel == null) {
                                    updateStatus = upToDateText
                                } else {
                                    availableRelease = rel
                                    updateStatus = null
                                }
                            }.onFailure {
                                updateStatus = errorText
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.settings_check_update))
                }
            }

            if (updateStatus != null) {
                Text(updateStatus!!, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }

            availableRelease?.let { rel ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SafiMint.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.update_available_title, rel.version),
                                style = MaterialTheme.typography.labelLarge,
                                color = SafiMint
                            )
                            TextButton(
                                enabled = !isDownloading,
                                onClick = {
                                    isDownloading = true
                                    downloadPct = 0
                                    updateStatus = downloadingText
                                    scope.launch {
                                        AppUpdater.downloadAndInstall(ctx, rel.apkUrl) { pct ->
                                            downloadPct = pct
                                            updateStatus = "$downloadingText $pct%"
                                        }.onSuccess { started ->
                                            isDownloading = false
                                            updateStatus = if (!started) allowInstallText else null
                                        }.onFailure { err ->
                                            isDownloading = false
                                            updateStatus = "$errorText (${err.localizedMessage ?: ""})"
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    text = if (isDownloading) "$downloadPct%" else stringResource(R.string.update_download),
                                    color = SafiMint,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (isDownloading) {
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { downloadPct / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = SafiMint,
                                trackColor = cs.surfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

// ─── 10. Bank SMS Filter Settings Sheet ──────────────────────
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmsFilterSheet(
    accounts: List<Account>,
    onSaved: () -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val initial = remember { AppPrefs.getSmsFilterConfig(ctx) }

    var requireDigits by remember { mutableStateOf(initial.requireAccountDigits) }
    var extraDigits by remember { mutableStateOf(initial.extraDigits) }
    var allowedSenders by remember { mutableStateOf(initial.allowedSenders) }
    var ignoredKeywords by remember { mutableStateOf(initial.ignoredKeywords) }

    var newDigit by remember { mutableStateOf("") }
    var newSender by remember { mutableStateOf("") }
    var newKeyword by remember { mutableStateOf("") }

    val accountDigits = remember(accounts) {
        accounts.flatMap { listOfNotNull(it.last4.takeIf { d -> d.isNotBlank() }, it.linkedCardLast4?.takeIf { d -> d.isNotBlank() }) }
            .distinct()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(stringResource(R.string.sms_filter_title), style = MaterialTheme.typography.titleLarge)

            // 1. Toggle: Match account digits only
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.sms_filter_require_digits), style = MaterialTheme.typography.titleSmall)
                        val sub = if (accountDigits.isNotEmpty()) {
                            stringResource(R.string.sms_filter_require_digits_sub, accountDigits.joinToString(" · "))
                        } else {
                            stringResource(R.string.sms_filter_require_digits_empty)
                        }
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(checked = requireDigits, onCheckedChange = { requireDigits = it })
                }
            }

            // 2. Extra card/account digits (add / remove)
            Text(stringResource(R.string.sms_filter_extra_digits), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            if (extraDigits.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    extraDigits.forEach { d ->
                        FilterChip(
                            selected = true,
                            onClick = { extraDigits = extraDigits - d },
                            label = { Text("$d  ×", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newDigit,
                    onValueChange = { newDigit = it.filter(Char::isDigit).take(4) },
                    placeholder = { Text(stringResource(R.string.sms_filter_extra_digits_hint), style = MaterialTheme.typography.bodySmall) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    enabled = newDigit.length == 4,
                    onClick = {
                        if (newDigit !in extraDigits) extraDigits = extraDigits + newDigit
                        newDigit = ""
                    }
                ) { Text(stringResource(R.string.add)) }
            }

            // 3. Allowed senders (optional whitelist)
            Text(stringResource(R.string.sms_filter_senders), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            if (allowedSenders.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    allowedSenders.forEach { s ->
                        FilterChip(
                            selected = true,
                            onClick = { allowedSenders = allowedSenders - s },
                            label = { Text("$s  ×", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newSender,
                    onValueChange = { newSender = it },
                    placeholder = { Text(stringResource(R.string.sms_filter_senders_hint), style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    enabled = newSender.trim().isNotBlank(),
                    onClick = {
                        val s = newSender.trim()
                        if (s.isNotBlank() && s !in allowedSenders) allowedSenders = allowedSenders + s
                        newSender = ""
                    }
                ) { Text(stringResource(R.string.add)) }
            }

            // 4. Ignored keywords
            Text(stringResource(R.string.sms_filter_ignored), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            if (ignoredKeywords.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ignoredKeywords.forEach { kw ->
                        FilterChip(
                            selected = false,
                            onClick = { ignoredKeywords = ignoredKeywords - kw },
                            label = { Text("$kw  ×", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newKeyword,
                    onValueChange = { newKeyword = it },
                    placeholder = { Text(stringResource(R.string.sms_filter_ignored_hint), style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    enabled = newKeyword.trim().isNotBlank(),
                    onClick = {
                        val kw = newKeyword.trim()
                        if (kw.isNotBlank() && kw !in ignoredKeywords) ignoredKeywords = ignoredKeywords + kw
                        newKeyword = ""
                    }
                ) { Text(stringResource(R.string.add)) }
            }

            Button(
                onClick = {
                    AppPrefs.setSmsFilterConfig(
                        ctx,
                        com.ahmed.safi.data.SmsFilterConfig(
                            requireAccountDigits = requireDigits,
                            extraDigits = extraDigits,
                            allowedSenders = allowedSenders,
                            ignoredKeywords = ignoredKeywords
                        )
                    )
                    onSaved()
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(stringResource(R.string.save))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
