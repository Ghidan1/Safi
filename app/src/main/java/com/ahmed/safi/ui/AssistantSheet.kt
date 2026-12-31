package com.ahmed.safi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.SwapHoriz
import java.time.LocalDate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ahmed.safi.AppPrefs
import com.ahmed.safi.R
import com.ahmed.safi.ai.AssistantAction
import com.ahmed.safi.ai.SafiAssistant
import com.ahmed.safi.data.DebtItem
import com.ahmed.safi.data.Expense
import com.ahmed.safi.displayCategory
import com.ahmed.safi.formatEgp
import kotlinx.coroutines.launch

private data class UiChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val action: AssistantAction? = null,
    val applied: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantSheet(
    homeState: HomeUiState,
    planState: PlanUiState,
    isArabic: Boolean,
    onConfirmExpense: (Expense) -> Unit,
    onConfirmTransfer: (AssistantAction.AddTransfer) -> Unit,
    onConfirmDebt: (DebtItem) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var apiKey by remember { mutableStateOf(AppPrefs.getGeminiApiKey(ctx)) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var thinking by remember { mutableStateOf(false) }

    val welcomeText = stringResource(R.string.ai_welcome)
    var chatDate by remember { mutableStateOf(LocalDate.now().toString()) }
    val messages = remember {
        mutableStateListOf<UiChatMessage>().apply {
            add(UiChatMessage(id = 1L, isUser = false, text = welcomeText))
            val saved = AppPrefs.getAiChatHistory(ctx, chatDate)
            saved.forEachIndexed { idx, (isUser, text) ->
                add(UiChatMessage(id = 100L + idx, isUser = isUser, text = text))
            }
        }
    }

    fun resetChat(newDate: String = LocalDate.now().toString()) {
        AppPrefs.clearAiChatHistory(ctx)
        chatDate = newDate
        messages.clear()
        messages += UiChatMessage(id = 1L, isUser = false, text = welcomeText)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun sendQuery(text: String) {
        val q = text.trim()
        if (q.isBlank() || thinking) return
        val todayNow = LocalDate.now().toString()
        if (todayNow != chatDate) {
            resetChat(todayNow)
        }
        val history = messages.drop(1).map { it.isUser to it.text }
        input = ""
        messages += UiChatMessage(id = System.nanoTime(), isUser = true, text = q)
        AppPrefs.saveAiChatHistory(ctx, todayNow, messages.drop(1).map { it.isUser to it.text })
        thinking = true
        scope.launch {
            val reply = SafiAssistant.ask(q, homeState, planState, isArabic, apiKey, history)
            messages += UiChatMessage(
                id = System.nanoTime(),
                isUser = false,
                text = reply.text,
                action = reply.action
            )
            AppPrefs.saveAiChatHistory(ctx, LocalDate.now().toString(), messages.drop(1).map { it.isUser to it.text })
            thinking = false
        }
    }

    val chipSummary = stringResource(R.string.ai_chip_summary)
    val chipTop = stringResource(R.string.ai_chip_top)
    val chipCredit = stringResource(R.string.ai_chip_credit)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
        ) {
            // ─── Header ──────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SafiMint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.ai_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = { showKeyDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        color = if (apiKey.isNotBlank()) SafiMint.copy(alpha = 0.14f) else cs.surfaceVariant
                    ) {
                        Text(
                            text = stringResource(if (apiKey.isNotBlank()) R.string.ai_mode_gemini else R.string.ai_mode_offline),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (apiKey.isNotBlank()) SafiMint else cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    if (messages.size > 1 && !thinking) {
                        IconButton(onClick = { resetChat() }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = if (isArabic) "مسح المحادثة" else "Clear chat",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.close), tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // ─── Quick Suggestion Chips ──────────────────────
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(listOf(chipSummary, chipTop, chipCredit)) { chip ->
                    Surface(
                        onClick = { sendQuery(chip) },
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surfaceVariant
                    ) {
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // ─── Chat Messages ───────────────────────────────
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    if (msg.isUser) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cs.surfaceVariant
                            ) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface.copy(alpha = 0.92f)
                            )
                            msg.action?.let { act ->
                                ActionConfirmCard(
                                    action = act,
                                    applied = msg.applied,
                                    isArabic = isArabic,
                                    onConfirm = {
                                        when (act) {
                                            is AssistantAction.AddExpense -> onConfirmExpense(
                                                Expense(
                                                    accountId = act.accountId,
                                                    amount = act.amountPiasters,
                                                    direction = act.direction,
                                                    category = act.category,
                                                    note = act.note,
                                                    date = act.date
                                                )
                                            )
                                            is AssistantAction.AddTransfer -> onConfirmTransfer(act)
                                            is AssistantAction.AddDebt -> onConfirmDebt(
                                                DebtItem(
                                                    personName = act.personName,
                                                    amount = act.amountPiasters,
                                                    kind = act.kind,
                                                    note = act.note
                                                )
                                            )
                                        }
                                        val idx = messages.indexOfFirst { it.id == msg.id }
                                        if (idx >= 0) messages[idx] = msg.copy(applied = true)
                                    }
                                )
                            }
                        }
                    }
                }
                if (thinking) {
                    item(key = "thinking") {
                        Text(
                            text = stringResource(R.string.ai_thinking),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }

            // ─── Input Bar ───────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(stringResource(R.string.ai_placeholder), style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = cs.outline,
                        unfocusedBorderColor = cs.outline,
                        focusedContainerColor = cs.background,
                        unfocusedContainerColor = cs.background
                    ),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (input.isNotBlank() && !thinking) cs.primary else cs.surfaceVariant)
                        .clickable(enabled = input.isNotBlank() && !thinking) { sendQuery(input) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        tint = if (input.isNotBlank() && !thinking) cs.onPrimary else cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showKeyDialog) {
        GeminiKeyDialog(
            initialKey = apiKey,
            onSave = { newKey ->
                AppPrefs.setGeminiApiKey(ctx, newKey)
                apiKey = newKey.trim()
                showKeyDialog = false
            },
            onDismiss = { showKeyDialog = false }
        )
    }
}

@Composable
private fun ActionConfirmCard(
    action: AssistantAction,
    applied: Boolean,
    isArabic: Boolean,
    onConfirm: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (action) {
                    is AssistantAction.AddExpense -> {
                        val visual = categoryVisual(action.category)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(visual.tint.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(visual.icon, contentDescription = null, tint = visual.tint, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = action.note.ifBlank { displayCategory(action.category, isArabic) },
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.onSurface
                            )
                            Text(
                                text = "${displayCategory(action.category, isArabic)} · ${action.accountLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        val sign = if (action.direction == "in") "+" else "−"
                        Text(
                            text = "$sign${formatEgp(action.amountPiasters, isArabic)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (action.direction == "in") SafiMint else cs.onSurface
                        )
                    }
                    is AssistantAction.AddTransfer -> {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(SafiBlue.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = SafiBlue, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${action.fromAccount.displayLabel()} → ${action.toAccount.displayLabel()}", style = MaterialTheme.typography.titleSmall)
                            if (action.note.isNotBlank()) {
                                Text(action.note, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                        }
                        Text(
                            text = formatEgp(action.amountPiasters, isArabic),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    is AssistantAction.AddDebt -> {
                        val isLent = action.kind == "lent"
                        val accent = if (isLent) SafiMint else SafiCoral
                        Column(modifier = Modifier.weight(1f)) {
                            Text(action.personName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = stringResource(if (isLent) R.string.debt_lent else R.string.debt_borrowed),
                                style = MaterialTheme.typography.bodySmall,
                                color = accent
                            )
                        }
                        Text(
                            text = formatEgp(action.amountPiasters, isArabic),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                    }
                }
            }

            if (applied) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = SafiMint, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.ai_saved_badge), style = MaterialTheme.typography.labelLarge, color = SafiMint)
                }
            } else {
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SafiMint, contentColor = ObsidianBg),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text(stringResource(R.string.ai_confirm_save), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun GeminiKeyDialog(
    initialKey: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var key by remember { mutableStateOf(initialKey) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ai_key_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    placeholder = { Text(stringResource(R.string.ai_key_hint), style = MaterialTheme.typography.bodySmall) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.ai_key_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(key) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
