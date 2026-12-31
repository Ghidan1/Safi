package com.ahmed.safi.ai

import com.ahmed.safi.data.Account
import com.ahmed.safi.data.EXPENSE_CATEGORIES
import com.ahmed.safi.data.INCOME_CATEGORIES
import com.ahmed.safi.data.INTERNAL_TRANSFER_CATEGORY
import com.ahmed.safi.data.egpToPiasters
import com.ahmed.safi.data.normalizeDigits
import com.ahmed.safi.data.parseMoneyToPiasters
import com.ahmed.safi.displayCategory
import com.ahmed.safi.formatEgp
import com.ahmed.safi.ui.HomeUiState
import com.ahmed.safi.ui.PlanUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.YearMonth

sealed interface AssistantAction {
    data class AddExpense(
        val accountId: Long,
        val accountLabel: String,
        val amountPiasters: Long,
        val direction: String, // "out" | "in"
        val category: String,
        val note: String,
        val date: String
    ) : AssistantAction

    data class AddTransfer(
        val fromAccount: Account,
        val toAccount: Account,
        val amountPiasters: Long,
        val date: String,
        val note: String
    ) : AssistantAction

    data class AddDebt(
        val personName: String,
        val amountPiasters: Long,
        val kind: String, // "lent" | "borrowed"
        val note: String
    ) : AssistantAction
}

data class AssistantReply(
    val text: String,
    val action: AssistantAction? = null,
    val usedGemini: Boolean = false
)

object SafiAssistant {
    private val GEMINI_MODELS = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.8-flash",
        "gemini-3.6-flash",
        "gemini-2.5-flash-lite",
        "gemini-2.5-flash"
    )

    /**
     * Answers the user using Gemini if an API key is provided (sending ONLY aggregated
     * privacy-safe summaries — NEVER raw SMS text). If Gemini fails while a key is set,
     * returns a clear error note so the user knows why instead of silently dumping offline text.
     */
    suspend fun ask(
        userMessage: String,
        homeState: HomeUiState,
        planState: PlanUiState,
        isArabic: Boolean,
        apiKey: String,
        history: List<Pair<Boolean, String>> = emptyList()
    ): AssistantReply {
        val trimmed = userMessage.trim()
        if (trimmed.isBlank()) {
            return AssistantReply(if (isArabic) "اكتب سؤالك أو العملية اللي عاوز تسجلها." else "Type a question or a transaction to log.")
        }

        if (apiKey.isNotBlank()) {
            val geminiRes = runCatching {
                askGemini(trimmed, homeState, planState, isArabic, apiKey, history)
            }
            geminiRes.onSuccess { return it }
            val errMsg = geminiRes.exceptionOrNull()?.message.orEmpty()
            val fallbackMsg = if (isArabic) {
                "تعذر الاتصال بـ Gemini ($errMsg)."
            } else {
                "Could not reach Gemini ($errMsg)."
            }
            return AssistantReply(text = fallbackMsg, usedGemini = false)
        }

        return askOffline(trimmed, homeState, planState, isArabic)
    }

    // ─── Privacy-Safe Financial Context (No raw SMS text) ────
    private fun buildAggregatedContext(home: HomeUiState, plan: PlanUiState): JSONObject {
        val today = home.today
        val todayStr = today.toString()
        val ym = YearMonth.from(today).toString()
        val allExp = home.allExpenses.ifEmpty { home.expenses }
        val accLabels = home.accounts.associate { it.account.id to it.account.displayLabel() }
        val monthExp = allExp.filter { it.date.startsWith(ym) && it.category != INTERNAL_TRANSFER_CATEGORY }
        val byCategory = monthExp
            .filter { it.direction == "out" }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } / 100.0 }

        val sortedRecent = allExp
            .sortedWith(compareByDescending<com.ahmed.safi.data.Expense> { it.date }.thenByDescending { it.id })
        val todayList = sortedRecent.filter { it.date == todayStr }
        val recent60 = sortedRecent.take(60)

        return JSONObject().apply {
            put("today", todayStr)
            put("currency", "EGP")
            put("monthIncomeEgp", monthExp.filter { it.direction == "in" }.sumOf { it.amount } / 100.0)
            put("monthExpenseEgp", monthExp.filter { it.direction == "out" }.sumOf { it.amount } / 100.0)
            put("todayExpenseEgp", todayList.filter { it.direction == "out" && it.category != INTERNAL_TRANSFER_CATEGORY }.sumOf { it.amount } / 100.0)
            put("accounts", JSONArray().apply {
                home.accounts.forEach { a ->
                    val accTodayOut = todayList
                        .filter { it.accountId == a.account.id && it.direction == "out" && it.category != INTERNAL_TRANSFER_CATEGORY }
                        .sumOf { it.amount } / 100.0
                    val accMonthOut = monthExp
                        .filter { it.accountId == a.account.id && it.direction == "out" }
                        .sumOf { it.amount } / 100.0
                    put(JSONObject().apply {
                        put("id", a.account.id)
                        put("label", a.account.displayLabel())
                        put("kind", a.account.kind)
                        put("balanceEgp", a.balance / 100.0)
                        put("todayOutEgp", accTodayOut)
                        put("monthOutEgp", accMonthOut)
                    })
                }
            })
            put("todayTransactions", JSONArray().apply {
                todayList.forEach { e ->
                    put(JSONObject().apply {
                        put("accountId", e.accountId)
                        put("account", accLabels[e.accountId] ?: "#${e.accountId}")
                        put("amountEgp", e.amount / 100.0)
                        put("direction", e.direction)
                        put("category", e.category)
                        if (e.note.isNotBlank()) put("note", e.note.take(80))
                    })
                }
            })
            put("recentTransactions", JSONArray().apply {
                recent60.forEach { e ->
                    put(JSONObject().apply {
                        put("date", e.date)
                        put("accountId", e.accountId)
                        put("account", accLabels[e.accountId] ?: "#${e.accountId}")
                        put("amountEgp", e.amount / 100.0)
                        put("direction", e.direction)
                        put("category", e.category)
                        if (e.note.isNotBlank()) put("note", e.note.take(60))
                    })
                }
            })
            if (home.pending.isNotEmpty()) {
                put("pendingUnconfirmedTransactions", JSONArray().apply {
                    home.pending.take(20).forEach { p ->
                        val matchedAcc = home.accounts.firstOrNull {
                            p.last4.isNotBlank() && it.account.last4.equals(p.last4, ignoreCase = true)
                        }?.account?.displayLabel() ?: p.last4.ifBlank { "غير محدد" }
                        put(JSONObject().apply {
                            put("date", p.date)
                            put("account", matchedAcc)
                            put("amountEgp", p.amount / 100.0)
                            put("direction", p.direction)
                            put("category", p.category)
                            if (p.note.isNotBlank()) put("note", p.note.take(60))
                        })
                    }
                })
            }
            put("monthSpendingByCategoryEgp", JSONObject().apply {
                byCategory.forEach { (k, v) -> put(k, v) }
            })
            put("creditStatements", JSONArray().apply {
                plan.creditStatements.forEach { c ->
                    put(JSONObject().apply {
                        put("account", c.account.displayLabel())
                        put("dueAmountEgp", c.statementAmount / 100.0)
                        put("dueDate", c.period.dueDate.toString())
                        put("isPaid", c.isPaid)
                        put("activeInstallmentsCount", c.activeInstallmentsCount)
                        put("activeInstallmentsMonthlyEgp", c.activeInstallmentsMonthly / 100.0)
                    })
                }
            })
            put("subscriptions", JSONArray().apply {
                plan.subscriptions.forEach { s ->
                    put(JSONObject().apply {
                        put("name", s.name)
                        put("amountEgp", s.amount / 100.0)
                        put("cycle", s.cycle)
                        put("nextRenewalDate", s.nextRenewalDate)
                    })
                }
            })
            put("activeDebts", JSONArray().apply {
                plan.debts.filter { !it.settled }.forEach { d ->
                    put(JSONObject().apply {
                        put("person", d.personName)
                        put("kind", d.kind)
                        put("amountEgp", d.amount / 100.0)
                    })
                }
            })
        }
    }

    // ─── Gemini Client (supports both AI Studio & Vertex Express AQ. keys) ───
    private suspend fun askGemini(
        message: String,
        home: HomeUiState,
        plan: PlanUiState,
        isArabic: Boolean,
        apiKey: String,
        history: List<Pair<Boolean, String>>
    ): AssistantReply = withContext(Dispatchers.IO) {
        val contextJson = buildAggregatedContext(home, plan).toString()
        val langInstruction = if (isArabic) {
            "Respond naturally, smartly, and concisely in friendly Egyptian Arabic (2-5 short lines max). NEVER repeat greetings like 'أهلاً بك' mid-conversation."
        } else {
            "Respond naturally, smartly, and concisely in clear English (2-5 short lines max). Never repeat greetings mid-conversation."
        }
        val systemPrompt = """
            You are Safi Assistant, a sharp, helpful personal finance assistant inside the Safi Android app (Egypt, EGP).
            $langInstruction
            User's live financial data (JSON):
            $contextJson

            Rules:
            - Always inspect todayTransactions, recentTransactions, pendingUnconfirmedTransactions, and accounts carefully before answering.
            - NEVER invent numbers. If a transaction is in pendingUnconfirmedTransactions (not yet confirmed), mention that clearly!
            - If the user asks about a specific account (e.g. NBE, CIB, Instapay) or date (today, yesterday, this week, this month), sum and list the exact matching items from the JSON.
            - Remember previous messages in the conversation and answer follow-up questions directly without re-introducing yourself.

            Valid Arabic expense categories: ${EXPENSE_CATEGORIES.joinToString(", ")}
            Valid Arabic income categories: ${INCOME_CATEGORIES.joinToString(", ")}

            Always return ONLY valid JSON with this exact schema:
            {
              "reply": "your concise helpful answer",
              "action": null OR one of:
                {"type":"expense","accountId":1,"amountEgp":180.0,"direction":"out","category":"أكل وشرب","note":"...","date":"YYYY-MM-DD"}
                {"type":"transfer","fromAccountId":1,"toAccountId":2,"amountEgp":1000.0,"note":"...","date":"YYYY-MM-DD"}
                {"type":"debt","personName":"...","amountEgp":500.0,"kind":"lent","note":"..."}
            }
            Only include "action" when the user is clearly asking to record/log a new expense, income, transfer, or debt.
            For "direction": "out" for spending, "in" for income.
            For "kind" in debt: "lent" means owed to the user (ليك), "borrowed" means user owes someone (عليك).
        """.trimIndent()

        val contentsArray = JSONArray().apply {
            history.takeLast(10).forEach { (isUser, text) ->
                if (text.isNotBlank()) {
                    put(JSONObject().apply {
                        put("role", if (isUser) "user" else "model")
                        put("parts", JSONArray().put(JSONObject().put("text", text)))
                    })
                }
            }
            put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", message)))
            })
        }

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", contentsArray)
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
            })
        }

        fun callEndpoint(endpointUrl: String): Pair<Int, String> {
            val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("x-goog-api-key", apiKey)
            }
            return try {
                conn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload.toString()) }
                val code = conn.responseCode
                val body = if (code in 200..299) {
                    conn.inputStream.bufferedReader().readText()
                } else {
                    runCatching { conn.errorStream?.bufferedReader()?.readText().orEmpty() }.getOrDefault("")
                }
                code to body
            } finally {
                conn.disconnect()
            }
        }

        fun extractReply(body: String): AssistantReply {
            val root = JSONObject(body)
            val text = root.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
            return parseStructuredReply(text, home, usedGemini = true)
        }

        fun formatHttpError(code: Int, errBody: String): String {
            val apiMsg = runCatching { JSONObject(errBody).getJSONObject("error").optString("message") }.getOrDefault("")
            return if (apiMsg.isNotBlank()) "HTTP $code: $apiMsg" else "HTTP $code"
        }

        // 1) Primary host: Google AI Studio / Gemini Developer API
        var studioError = "Unknown error"
        var studioHit403 = false
        var all404 = true
        for (model in GEMINI_MODELS) {
            val (code, body) = callEndpoint("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            if (code in 200..299) return@withContext extractReply(body)
            studioError = formatHttpError(code, body)
            if (code != 404) all404 = false
            if (code == 403) {
                studioHit403 = true
                break
            }
            if (code != 404 && code != 503 && code != 429) error(studioError)
        }

        // 2) Auto-discover an available Flash model if all hardcoded names returned 404
        if (all404) {
            val discovered = discoverAvailableFlashModel(apiKey)
            if (discovered != null && discovered !in GEMINI_MODELS) {
                val (code, body) = callEndpoint("https://generativelanguage.googleapis.com/v1beta/models/$discovered:generateContent")
                if (code in 200..299) return@withContext extractReply(body)
                studioError = formatHttpError(code, body)
            }
        }

        // 3) Only if AI Studio returned 403 (key bound to Vertex/Agent Platform Express), try aiplatform
        if (studioHit403) {
            for (model in GEMINI_MODELS) {
                val (code, body) = callEndpoint("https://aiplatform.googleapis.com/v1/publishers/google/models/$model:generateContent")
                if (code in 200..299) return@withContext extractReply(body)
                if (code != 404 && code != 503) break
            }
        }

        error(studioError)
    }

    private fun discoverAvailableFlashModel(apiKey: String): String? {
        val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=50").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("x-goog-api-key", apiKey)
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            val arr = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("models") ?: return null
            val candidates = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val name = m.optString("name").removePrefix("models/")
                val methods = m.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                if ("generateContent" in methods && "gemini" in name && "flash" in name && "tts" !in name && "image" !in name) {
                    candidates += name
                }
            }
            candidates.firstOrNull { "lite" in it } ?: candidates.firstOrNull()
        } catch (_: Throwable) {
            null
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseStructuredReply(jsonText: String, home: HomeUiState, usedGemini: Boolean): AssistantReply {
        val clean = jsonText.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val obj = JSONObject(clean)
        val reply = obj.optString("reply", "").trim()
        val accounts = home.accounts.map { it.account }
        val actObj = obj.optJSONObject("action")
        val action: AssistantAction? = when (actObj?.optString("type")) {
            "expense" -> {
                val amt = egpToPiasters(actObj.optDouble("amountEgp", 0.0))
                val accId = actObj.optLong("accountId", -1L)
                val acc = accounts.firstOrNull { it.id == accId } ?: accounts.firstOrNull()
                if (amt > 0L && acc != null) {
                    val dir = if (actObj.optString("direction") == "in") "in" else "out"
                    val cat = actObj.optString("category", "أخرى").ifBlank { "أخرى" }
                    val date = actObj.optString("date", home.today.toString()).ifBlank { home.today.toString() }
                    AssistantAction.AddExpense(
                        accountId = acc.id,
                        accountLabel = acc.displayLabel(),
                        amountPiasters = amt,
                        direction = dir,
                        category = cat,
                        note = actObj.optString("note", "").trim(),
                        date = date
                    )
                } else null
            }
            "transfer" -> {
                val amt = egpToPiasters(actObj.optDouble("amountEgp", 0.0))
                val from = accounts.firstOrNull { it.id == actObj.optLong("fromAccountId", -1L) }
                val to = accounts.firstOrNull { it.id == actObj.optLong("toAccountId", -1L) }
                if (amt > 0L && from != null && to != null && from.id != to.id) {
                    AssistantAction.AddTransfer(
                        fromAccount = from,
                        toAccount = to,
                        amountPiasters = amt,
                        date = actObj.optString("date", home.today.toString()).ifBlank { home.today.toString() },
                        note = actObj.optString("note", "").trim()
                    )
                } else null
            }
            "debt" -> {
                val amt = egpToPiasters(actObj.optDouble("amountEgp", 0.0))
                val person = actObj.optString("personName", "").trim()
                if (amt > 0L && person.isNotBlank()) {
                    AssistantAction.AddDebt(
                        personName = person,
                        amountPiasters = amt,
                        kind = if (actObj.optString("kind") == "borrowed") "borrowed" else "lent",
                        note = actObj.optString("note", "").trim()
                    )
                } else null
            }
            else -> null
        }
        return AssistantReply(
            text = reply.ifBlank { "تمام." },
            action = action,
            usedGemini = usedGemini
        )
    }

    // ─── 100% On-Device Offline Engine ───────────────────────
    fun askOffline(
        message: String,
        home: HomeUiState,
        plan: PlanUiState,
        isArabic: Boolean
    ): AssistantReply {
        val norm = normalizeDigits(message).trim()
        val lower = norm.lowercase()
        val accounts = home.accounts.map { it.account }

        // 0) Friendly greetings
        if (listOf("مساء الخير", "صباح الخير", "اهلا", "أهلا", "السلام عليكم", "ازيك", "إزيك", "هاي", "hello", "hi", "hey").any { lower == it || lower.startsWith("$it ") }) {
            return AssistantReply(
                if (isArabic) "أهلًا بيك! أقدر أساعدك إزاي النهارده؟ اسألني عن مصاريفك أو قولي عملية أسجّلها لك."
                else "Hey! How can I help today? Ask about your spending or tell me a transaction to log."
            )
        }

        // 1) Quick-add expense/income detection (e.g., "صرفت 180 أكل من CIB", "spent 200 uber")
        val amountMatch = Regex("""(\d+(?:[.,]\d{1,2})?)""").find(norm)
        val wantsAddExpense = listOf("صرفت", "دفعت", "اشتريت", "مصروف", "خصم", "spent", "paid", "bought").any { it in lower }
        val wantsAddIncome = listOf("دخل", "استلمت", "قبضت", "مرتب", "جالي", "received", "earned", "salary").any { it in lower }
        val wantsDebt = listOf("سلفني", "سلفت", "ليه عندي", "ليا عند", "عليا ل", "دين", "owed", "owe", "lent", "borrowed").any { it in lower }

        if (amountMatch != null && wantsDebt) {
            val piasters = parseMoneyToPiasters(amountMatch.groupValues[1]) ?: 0L
            if (piasters > 0L) {
                val borrowed = listOf("سلفني", "ليه عندي", "عليا", "owe", "borrowed").any { it in lower }
                val kind = if (borrowed) "borrowed" else "lent"
                val person = norm.replace(amountMatch.value, "")
                    .replace(Regex("سلفني|سلفت|ليه عندي|ليا عند|عليا ل|دين|جنيه|ج\\.م|egp|owed|owe|lent|borrowed", RegexOption.IGNORE_CASE), "")
                    .trim()
                    .ifBlank { if (isArabic) "شخص" else "Someone" }
                val reply = if (isArabic) {
                    "جاهز أسجّل الدين — راجع وأكد:"
                } else {
                    "Ready to log this debt — review and confirm:"
                }
                return AssistantReply(
                    text = reply,
                    action = AssistantAction.AddDebt(person, piasters, kind, "")
                )
            }
        }

        if (amountMatch != null && (wantsAddExpense || wantsAddIncome) && !lower.contains("كام") && !lower.contains("how much")) {
            val piasters = parseMoneyToPiasters(amountMatch.groupValues[1]) ?: 0L
            if (piasters > 0L && accounts.isNotEmpty()) {
                val direction = if (wantsAddIncome && !wantsAddExpense) "in" else "out"
                val matchedAcc = accounts.firstOrNull { acc ->
                    val label = acc.displayLabel().lowercase()
                    val bank = acc.bank.lowercase()
                    (acc.last4.isNotBlank() && acc.last4 in lower) ||
                        (bank.isNotBlank() && bank in lower) ||
                        label.split(' ').any { part -> part.length >= 3 && part in lower }
                } ?: accounts.first()
                val category = detectOfflineCategory(lower, direction)
                val note = norm.replace(amountMatch.value, "")
                    .replace(Regex("صرفت|دفعت|اشتريت|مصروف|دخل|استلمت|قبضت|جنيه|ج\\.م|egp|من|على|في|spent|paid|bought|from|on", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                val reply = if (isArabic) "جاهز أسجّلها — راجع وأكد:" else "Ready to log — review and confirm:"
                return AssistantReply(
                    text = reply,
                    action = AssistantAction.AddExpense(
                        accountId = matchedAcc.id,
                        accountLabel = matchedAcc.displayLabel(),
                        amountPiasters = piasters,
                        direction = direction,
                        category = category,
                        note = note.take(40),
                        date = LocalDate.now().toString()
                    )
                )
            }
        }

        // 2) Credit statement query
        if (listOf("كريديت", "الكريديت", "الكشف", "أقساط", "اقساط", "credit", "statement", "installment").any { it in lower }) {
            if (plan.creditStatements.isEmpty()) {
                return AssistantReply(if (isArabic) "معندكش كروت كريديت مسجّلة حاليًا." else "You have no credit cards added yet.")
            }
            val lines = plan.creditStatements.map { c ->
                val amt = formatEgp(c.statementAmount, isArabic)
                val inst = if (c.activeInstallmentsCount > 0) {
                    if (isArabic) " (شامل ${c.activeInstallmentsCount} أقساط: ${formatEgp(c.activeInstallmentsMonthly, true)}/شهر)"
                    else " (incl. ${c.activeInstallmentsCount} installments: ${formatEgp(c.activeInstallmentsMonthly, false)}/mo)"
                } else ""
                if (isArabic) "• ${c.account.displayLabel()}: مستحق $amt حتى ${c.period.dueDate}$inst"
                else "• ${c.account.displayLabel()}: $amt due ${c.period.dueDate}$inst"
            }
            return AssistantReply(lines.joinToString("\n"))
        }

        // 3) Top spending query
        val ym = YearMonth.from(home.today).toString()
        val monthOut = home.expenses.filter {
            it.direction == "out" && it.date.startsWith(ym) && it.category != INTERNAL_TRANSFER_CATEGORY
        }
        if (listOf("أكتر", "اكتر", "أعلى", "اعلى", "top", "most").any { it in lower }) {
            val grouped = monthOut.groupBy { it.category }
                .mapValues { (_, list) -> list.sumOf { it.amount } }
                .entries.sortedByDescending { it.value }
            if (grouped.isEmpty()) {
                return AssistantReply(if (isArabic) "مفيش مصاريف مسجّلة الشهر ده لسه." else "No expenses recorded this month yet.")
            }
            val top3 = grouped.take(3).mapIndexed { i, (cat, amt) ->
                "${i + 1}. ${displayCategory(cat, isArabic)}: ${formatEgp(amt, isArabic)}"
            }
            val header = if (isArabic) "أكتر تصنيفات صرفت عليها الشهر ده:" else "Top spending categories this month:"
            return AssistantReply("$header\n${top3.joinToString("\n")}")
        }

        // 4) Specific category spending query (e.g., "صرفت كام على الأكل؟")
        val askedCat = detectOfflineCategoryOrNull(lower)
        if (askedCat != null) {
            val catItems = monthOut.filter { it.category == askedCat }
            val sum = catItems.sumOf { it.amount }
            val total = home.monthOut.coerceAtLeast(1L)
            val pct = ((sum * 100L) / total).toInt()
            val label = displayCategory(askedCat, isArabic)
            val text = if (isArabic) {
                "صرفت ${formatEgp(sum, true)} على $label الشهر ده (${catItems.size} عمليات) — بنسبة $pct% من مصاريفك."
            } else {
                "You spent ${formatEgp(sum, false)} on $label this month (${catItems.size} transactions) — $pct% of your spending."
            }
            return AssistantReply(text)
        }

        // 5) Debts query
        if (listOf("ديون", "الديون", "ليك", "عليك", "debt", "debts").any { it in lower }) {
            val active = plan.debts.filter { !it.settled }
            if (active.isEmpty()) {
                return AssistantReply(if (isArabic) "معندكش ديون نشطة حاليًا — كله صافي!" else "No active debts right now — all clear!")
            }
            val lent = active.filter { it.kind == "lent" }.sumOf { it.amount }
            val borrowed = active.filter { it.kind == "borrowed" }.sumOf { it.amount }
            return AssistantReply(
                if (isArabic) "ديونك النشطة (${active.size}):\n• ليك عند الناس: ${formatEgp(lent, true)}\n• عليك: ${formatEgp(borrowed, true)}"
                else "Active debts (${active.size}):\n• Owed to you: ${formatEgp(lent, false)}\n• You owe: ${formatEgp(borrowed, false)}"
            )
        }

        // 6) Default: Monthly Summary
        val totalCash = home.accounts.filter { it.account.kind != "credit" }.sumOf { it.balance }
        val net = home.monthIn - home.monthOut
        val summary = if (isArabic) {
            "ملخص الشهر الحالي:\n• الرصيد المتاح: ${formatEgp(totalCash, true)}\n• الدخل: +${formatEgp(home.monthIn, true)}\n• الصرف: −${formatEgp(home.monthOut, true)}\n• الصافي: ${formatEgp(net, true)}"
        } else {
            "Current month summary:\n• Available cash: ${formatEgp(totalCash, false)}\n• Income: +${formatEgp(home.monthIn, false)}\n• Expenses: −${formatEgp(home.monthOut, false)}\n• Net: ${formatEgp(net, false)}"
        }
        return AssistantReply(summary)
    }

    private fun detectOfflineCategoryOrNull(lower: String): String? = when {
        listOf("أكل", "اكل", "مطعم", "كافيه", "قهوة", "فطار", "غدا", "عشا", "سوبرماركت", "food", "coffee", "restaurant").any { it in lower } -> "أكل وشرب"
        listOf("مواصلات", "أوبر", "اوبر", "بنزين", "تاكسي", "uber", "transport", "fuel", "gas").any { it in lower } -> "مواصلات"
        listOf("فواتير", "فاتورة", "كهرباء", "انترنت", "نت", "موبايل", "فودافون", "we", "bill", "bills").any { it in lower } -> "فواتير"
        listOf("تسوق", "شراء", "ملابس", "أمازون", "امازون", "نون", "shopping", "amazon", "noon").any { it in lower } -> "تسوق"
        listOf("ترفيه", "سينما", "خروج", "entertainment", "cinema").any { it in lower } -> "ترفيه"
        listOf("صحة", "صيدلية", "دكتور", "دواء", "health", "pharmacy", "doctor").any { it in lower } -> "صحة"
        listOf("تعليم", "كورس", "كتاب", "education", "course").any { it in lower } -> "تعليم"
        listOf("اشتراكات", "اشتراك", "نتفليكس", "سبوتيفاي", "subscription", "netflix").any { it in lower } -> "اشتراكات"
        listOf("مرتب", "راتب", "salary").any { it in lower } -> "مرتب"
        else -> null
    }

    private fun detectOfflineCategory(lower: String, direction: String): String =
        detectOfflineCategoryOrNull(lower) ?: if (direction == "in") "تحويل وارد" else "أخرى"
}
