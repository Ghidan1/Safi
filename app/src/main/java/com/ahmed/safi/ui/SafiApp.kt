package com.ahmed.safi.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmed.safi.AppPrefs
import com.ahmed.safi.AppUpdater
import com.ahmed.safi.R
import com.ahmed.safi.ReleaseInfo
import com.ahmed.safi.data.Account
import com.ahmed.safi.data.Budget
import com.ahmed.safi.data.DebtItem
import com.ahmed.safi.data.Expense
import com.ahmed.safi.data.Subscription
import com.ahmed.safi.widget.SafiWidgetIntents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SafiApp(
    vm: SafiViewModel,
    isArabic: Boolean,
    darkMode: Boolean,
    incomingSmsText: String?,
    onConsumeIncomingSms: () -> Unit,
    widgetAction: String?,
    onConsumeWidgetAction: () -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onChangeLanguage: (String) -> Unit
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val homeState by vm.homeState.collectAsStateWithLifecycle()
    val planState by vm.planState.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val hideAmounts by vm.hideAmounts.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Home, 1 = Plan

    // Sheets & dialogs
    var showAccountPicker by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showSmsFilter by remember { mutableStateOf(false) }
    var showAssistant by remember { mutableStateOf(false) }
    var showAddExpense by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<Expense?>(null) }
    var showTransfer by remember { mutableStateOf(false) }
    var smsInitialText by remember { mutableStateOf<String?>(null) }
    var showPendingInbox by remember { mutableStateOf(false) }
    var installmentsAccount by remember { mutableStateOf<Account?>(null) }
    var showAddBudget by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<Budget?>(null) }
    var showAddSub by remember { mutableStateOf(false) }
    var editingSub by remember { mutableStateOf<Subscription?>(null) }
    var showAddDebt by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<DebtItem?>(null) }
    var autoUpdateRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var updatingInProgress by remember { mutableStateOf(false) }

    // Silent background update check on launch (throttled to once every 6 hours)
    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        val sixHoursMs = 6L * 60L * 60L * 1000L
        if (now - AppPrefs.getLastUpdateCheckMs(ctx) >= sixHoursMs) {
            AppPrefs.setLastUpdateCheckMs(ctx, now)
            AppUpdater.checkLatest(ctx).onSuccess { rel ->
                if (rel != null) autoUpdateRelease = rel
            }
        }
    }

    // Open SMS sheet automatically if launched via Share or tapped Bank Notification
    LaunchedEffect(incomingSmsText) {
        if (!incomingSmsText.isNullOrBlank()) {
            smsInitialText = incomingSmsText
            onConsumeIncomingSms()
        }
    }

    // Handle 1-tap Home Screen Widget actions
    LaunchedEffect(widgetAction) {
        when (widgetAction) {
            SafiWidgetIntents.ACTION_ADD -> { currentTab = 0; showAddExpense = true }
            SafiWidgetIntents.ACTION_TRANSFER -> { currentTab = 0; showTransfer = true }
            SafiWidgetIntents.ACTION_SMS -> { currentTab = 0; smsInitialText = "" }
            SafiWidgetIntents.ACTION_PLAN -> { currentTab = 1 }
        }
        if (widgetAction != null) onConsumeWidgetAction()
    }

    BackHandler(enabled = currentTab != 0 || homeState.selectedAccountId != -1L) {
        if (currentTab != 0) {
            currentTab = 0
        } else {
            vm.selectAccount(-1L)
        }
    }

    // Localized snackbar messages
    val deletedMsg = stringResource(R.string.deleted_expense_msg)
    val undoLabel = stringResource(R.string.undo)
    val transferDoneMsg = stringResource(R.string.transfer_done)
    val importFailedMsg = stringResource(R.string.import_failed)
    val exportSuccessMsg = stringResource(R.string.export_success)
    val exportFailedMsg = stringResource(R.string.export_failed)

    // SAF Launchers for Import JSON, Export JSON, Export CSV
    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            }
            val imported = if (content != null) vm.importJson(content) else null
            if (imported != null) {
                snackbarHostState.showSnackbar(
                    ctx.getString(R.string.import_success, imported.accounts.size, imported.expenses.size)
                )
            } else {
                snackbarHostState.showSnackbar(importFailedMsg)
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = runCatching {
                val json = vm.exportJson()
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                }
            }.isSuccess
            snackbarHostState.showSnackbar(if (ok) exportSuccessMsg else exportFailedMsg)
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = runCatching {
                val csv = vm.exportCsv()
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                }
            }.isSuccess
            snackbarHostState.showSnackbar(if (ok) exportSuccessMsg else exportFailedMsg)
        }
    }

    val accounts = remember(homeState.accounts) { homeState.accounts.map { it.account } }

    CompositionLocalProvider(LocalHideAmounts provides hideAmounts) {
        Scaffold(
            containerColor = cs.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar(
                    containerColor = cs.surface,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = currentTab == 0,
                        onClick = { currentTab = 0 },
                        icon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_home), style = MaterialTheme.typography.labelMedium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = cs.onBackground,
                            selectedTextColor = cs.onBackground,
                            unselectedIconColor = cs.onSurfaceVariant,
                            unselectedTextColor = cs.onSurfaceVariant,
                            indicatorColor = Color.Transparent
                        )
                    )
                    NavigationBarItem(
                        selected = currentTab == 1,
                        onClick = { currentTab = 1 },
                        icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                        label = { Text(stringResource(R.string.nav_plan), style = MaterialTheme.typography.labelMedium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = cs.onBackground,
                            selectedTextColor = cs.onBackground,
                            unselectedIconColor = cs.onSurfaceVariant,
                            unselectedTextColor = cs.onSurfaceVariant,
                            indicatorColor = Color.Transparent
                        )
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (currentTab == 0) {
                    HomeScreen(
                        state = homeState,
                        searchQuery = searchQuery,
                        isArabic = isArabic,
                        onSearchChange = vm::setSearchQuery,
                        onSelectAccount = vm::selectAccount,
                        onTogglePrivacy = vm::togglePrivacy,
                        onOpenAccountPicker = { showAccountPicker = true },
                        onOpenAssistant = { showAssistant = true },
                        onOpenSettings = { showSettings = true },
                        onOpenAddExpense = { showAddExpense = true },
                        onOpenTransfer = { showTransfer = true },
                        onOpenSmsImport = { smsInitialText = "" },
                        onOpenPendingInbox = { showPendingInbox = true },
                        onEditExpense = { editingExpense = it },
                        onDeleteExpense = { expense ->
                            vm.deleteExpense(expense)
                            scope.launch {
                                val res = snackbarHostState.showSnackbar(
                                    message = deletedMsg,
                                    actionLabel = undoLabel,
                                    duration = SnackbarDuration.Short
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    vm.saveExpense(expense.copy(id = 0L))
                                }
                            }
                        }
                    )
                } else {
                    PlanScreen(
                        state = planState,
                        isArabic = isArabic,
                        onToggleStatementPaid = vm::toggleStatementPaid,
                        onOpenInstallments = { installmentsAccount = it },
                        onAddBudget = { showAddBudget = true },
                        onEditBudget = { editingBudget = it },
                        onAddSubscription = { showAddSub = true },
                        onEditSubscription = { editingSub = it },
                        onRenewSubscription = vm::markSubscriptionRenewed,
                        onAddDebt = { showAddDebt = true },
                        onEditDebt = { editingDebt = it },
                        onToggleDebtSettled = vm::toggleDebtSettled
                    )
                }
            }
        }
    }

    // ─── Sheets & Dialogs ────────────────────────────────────
    if (showAccountPicker) {
        AccountPickerSheet(
            accounts = homeState.accounts,
            selectedAccountId = homeState.selectedAccountId,
            isArabic = isArabic,
            onSelect = vm::selectAccount,
            onSaveAccount = vm::saveAccount,
            onDeleteAccount = vm::deleteAccount,
            onDismiss = { showAccountPicker = false }
        )
    }

    if (showAddExpense || editingExpense != null) {
        AddEditExpenseSheet(
            initial = editingExpense,
            accounts = accounts,
            defaultAccountId = homeState.selectedAccountId,
            isArabic = isArabic,
            onSave = vm::saveExpense,
            onDelete = { e -> vm.deleteExpense(e) },
            onDismiss = {
                showAddExpense = false
                editingExpense = null
            }
        )
    }

    if (showTransfer) {
        TransferSheet(
            accounts = accounts,
            defaultFromId = homeState.selectedAccountId,
            onTransfer = { from, to, amt, date, note ->
                vm.transfer(from, to, amt, date, note)
                scope.launch { snackbarHostState.showSnackbar(transferDoneMsg) }
            },
            onDismiss = { showTransfer = false }
        )
    }

    if (smsInitialText != null) {
        SmsImportSheet(
            initialText = smsInitialText.orEmpty(),
            accounts = accounts,
            isArabic = isArabic,
            onPreview = vm::previewSms,
            onScanInbox = vm::scanBankSmsInbox,
            onSaveRows = vm::saveSmsRows,
            onResult = { res ->
                scope.launch {
                    val msg = if (res.skippedDuplicates > 0) {
                        ctx.getString(R.string.sms_saved_with_dups, res.saved, res.skippedDuplicates)
                    } else {
                        ctx.getString(R.string.sms_saved_msg, res.saved)
                    }
                    snackbarHostState.showSnackbar(msg)
                }
            },
            onDismiss = { smsInitialText = null }
        )
    }

    if (showPendingInbox) {
        PendingInboxSheet(
            items = homeState.pending,
            accounts = accounts,
            isArabic = isArabic,
            onApprove = vm::approvePending,
            onDismissItem = vm::dismissPending,
            onClearAll = vm::clearAllPending,
            onDismiss = { showPendingInbox = false }
        )
    }

    installmentsAccount?.let { acc ->
        InstallmentsSheet(
            account = acc,
            installments = planState.installments.filter { it.accountId == acc.id },
            isArabic = isArabic,
            onSave = vm::saveInstallment,
            onDelete = vm::deleteInstallment,
            onPayOneMonth = vm::payOneInstallmentMonth,
            onDismiss = { installmentsAccount = null }
        )
    }

    if (showAddBudget || editingBudget != null) {
        BudgetEditDialog(
            initial = editingBudget,
            accounts = accounts,
            isArabic = isArabic,
            onSave = vm::saveBudget,
            onDelete = vm::deleteBudget,
            onDismiss = {
                showAddBudget = false
                editingBudget = null
            }
        )
    }

    if (showAddSub || editingSub != null) {
        SubscriptionEditDialog(
            initial = editingSub,
            accounts = accounts,
            onSave = vm::saveSubscription,
            onDelete = vm::deleteSubscription,
            onDismiss = {
                showAddSub = false
                editingSub = null
            }
        )
    }

    if (showAddDebt || editingDebt != null) {
        DebtEditDialog(
            initial = editingDebt,
            onSave = vm::saveDebt,
            onDelete = vm::deleteDebt,
            onDismiss = {
                showAddDebt = false
                editingDebt = null
            }
        )
    }

    autoUpdateRelease?.let { rel ->
        var downloadPct by remember(rel.version) { mutableIntStateOf(0) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!updatingInProgress) autoUpdateRelease = null },
            title = { Text(stringResource(R.string.update_available_title, rel.version)) },
            text = {
                androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (updatingInProgress) "${stringResource(R.string.update_downloading)} $downloadPct%"
                        else rel.notes.ifBlank { stringResource(R.string.update_download) },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (updatingInProgress) {
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { downloadPct / 100f },
                            color = SafiMint,
                            trackColor = cs.surfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    enabled = !updatingInProgress,
                    onClick = {
                        updatingInProgress = true
                        downloadPct = 0
                        scope.launch {
                            AppUpdater.downloadAndInstall(ctx, rel.apkUrl) { pct ->
                                downloadPct = pct
                            }.onSuccess { started ->
                                updatingInProgress = false
                                autoUpdateRelease = null
                                if (!started) {
                                    snackbarHostState.showSnackbar(ctx.getString(R.string.update_allow_install))
                                }
                            }.onFailure {
                                updatingInProgress = false
                                autoUpdateRelease = null
                                snackbarHostState.showSnackbar(ctx.getString(R.string.update_error))
                            }
                        }
                    }
                ) {
                    Text(stringResource(if (updatingInProgress) R.string.update_downloading else R.string.update_now))
                }
            },
            dismissButton = {
                if (!updatingInProgress) {
                    androidx.compose.material3.TextButton(onClick = { autoUpdateRelease = null }) {
                        Text(stringResource(R.string.later))
                    }
                }
            }
        )
    }

    if (showSettings) {
        SettingsSheet(
            isArabic = isArabic,
            darkMode = darkMode,
            onToggleDarkMode = onToggleDarkMode,
            onChangeLanguage = onChangeLanguage,
            onOpenSmsFilter = { showSmsFilter = true },
            onImportJson = { importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            onExportJson = { exportJsonLauncher.launch("safi-backup-${LocalDate.now()}.json") },
            onExportCsv = { exportCsvLauncher.launch("safi-expenses-${LocalDate.now()}.csv") },
            onDismiss = { showSettings = false }
        )
    }

    if (showSmsFilter) {
        val savedMsg = stringResource(R.string.sms_filter_saved)
        SmsFilterSheet(
            accounts = accounts,
            onSaved = { scope.launch { snackbarHostState.showSnackbar(savedMsg) } },
            onDismiss = { showSmsFilter = false }
        )
    }

    if (showAssistant) {
        AssistantSheet(
            homeState = homeState,
            planState = planState,
            isArabic = isArabic,
            onConfirmExpense = vm::saveExpense,
            onConfirmTransfer = { tr ->
                vm.transfer(tr.fromAccount, tr.toAccount, tr.amountPiasters, tr.date, tr.note)
            },
            onConfirmDebt = vm::saveDebt,
            onDismiss = { showAssistant = false }
        )
    }
}
