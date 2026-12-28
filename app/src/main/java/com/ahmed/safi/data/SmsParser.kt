package com.ahmed.safi.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class ParsedSms(
    val last4: String,
    val amount: Long, // piasters
    val merchant: String,
    val date: String, // yyyy-MM-dd
    val time: String,
    val direction: String, // "out" | "in"
    val reference: String
)

data class SmsPreviewRow(
    val raw: String,
    val parsed: ParsedSms?,
    val category: String,
    val accountId: Long?,
    val duplicate: Boolean,
    val unknownLast4: String? = null,
    val sender: String = ""
)

fun canonicalMerchantKey(raw: String): String {
    var m = raw.trim().lowercase()
    val prefixes = listOf(
        "paymob-", "paymob ", "fawry-", "pos ", "purchase at ", "payment to ",
        "شراء من ", "خصم عند ", "عند التاجر ", "التاجر "
    )
    for (p in prefixes) if (m.startsWith(p)) m = m.removePrefix(p).trim()
    m = m.replace(Regex("[^\\p{L}\\p{N} ]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    val aliases = mapOf(
        "amazon eg" to "amazon", "amazon com" to "amazon", "أمازون" to "amazon",
        "noon com" to "noon", "نون" to "noon",
        "uber eg" to "uber", "أوبر" to "uber",
        "netflix com" to "netflix", "نتفليكس" to "netflix",
        "google play" to "google", "جوجل" to "google",
        "vodafone eg" to "vodafone", "فودافون" to "vodafone",
        "orange eg" to "orange", "أورانج" to "orange",
        "etisalat eg" to "etisalat", "اتصالات" to "etisalat"
    )
    return aliases[m] ?: m
}

fun guessCategory(merchant: String, direction: String): String {
    if (direction == "in") return "تحويل وارد"
    val m = merchant.lowercase()
    return when {
        listOf("talabat", "elmenus", "mcdonald", "kfc", "starbucks", "costa", "carrefour", "spinneys", "seoudi", "kazyon", "bim", "metro", "مطعم", "كافيه", "سوبرماركت").any { it in m } -> "أكل وشرب"
        listOf("uber", "careem", "indrive", "did", "swvl", "chillout", "total", "mobil", "emarat", "بنزين", "مواصلات").any { it in m } -> "مواصلات"
        listOf("vodafone", "orange", "etisalat", "we ", "telecom", "fawry", "electricity", "gas", "كهرباء", "غاز", "مياه", "انترنت").any { it in m } -> "فواتير"
        listOf("amazon", "noon", "jumia", "ikea", "zara", "h&m", "lc waikiki", "btech", "أمازون", "نون").any { it in m } -> "تسوق"
        listOf("netflix", "spotify", "shahid", "youtube", "apple", "google", "icloud", "chatgpt", "openai", "adobe").any { it in m } -> "اشتراكات"
        listOf("pharmacy", "el ezaby", "seif", "hospital", "clinic", "صيدلية", "مستشفى", "عيادة").any { it in m } -> "صحة"
        listOf("cinema", "vox", "playstation", "steam", "سينما").any { it in m } -> "ترفيه"
        else -> "أخرى"
    }
}

data class SmsFilterConfig(
    val requireAccountDigits: Boolean = true,
    val extraDigits: List<String> = emptyList(),
    val allowedSenders: List<String> = emptyList(),
    val ignoredKeywords: List<String> = listOf(
        "OTP", "كود التحقق", "الرقم السري", "كلمة المرور", "باقة", "عرض", "كاش باك", "verification code"
    )
)

object SmsParser {
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    private val arabicMonths = mapOf(
        "يناير" to 1, "فبراير" to 2, "مارس" to 3, "أبريل" to 4, "ابريل" to 4,
        "مايو" to 5, "يونيو" to 6, "يوليو" to 7, "أغسطس" to 8, "اغسطس" to 8,
        "سبتمبر" to 9, "أكتوبر" to 10, "اكتوبر" to 10, "نوفمبر" to 11,
        "ديسمبر" to 12, "جانفي" to 1
    )

    // Requires a real financial transaction verb — never matches generic promos that just mention "جنيه"
    private val transactionVerbRegex = Regex(
        """IPN\s*(?:Inward|Outward)|InstaPay|credited|debited|charged|withdraw(?:al|n)?|purchase|payment|transfer|ending\s+with|تم\s+خصم|تم\s+سحب|تم\s+تنفيذ|تم\s+شراء|تم\s+استلام|تم\s+إضافة|تم\s+اضافة|تحويل\s+لحظي|تحويل\s+وارد|عملية\s+شراء|إيداع|ايداع|سداد""",
        RegexOption.IGNORE_CASE
    )
    private val inwardRegex = Regex(
        """IPN\s*Inward|Inward|تحويل وارد|تم استلام|تم إضافة|تم اضافة|إيداع|ايداع|وصل.*تحويل|credited|received|استلمت""",
        RegexOption.IGNORE_CASE
    )
    private val outwardRegex = Regex(
        """IPN\s*Outward|Outward|تحويل لحظي من|تم خصم|تم سحب|تم تنفيذ|charged|withdraw|debited|debit|purchase|خصم""",
        RegexOption.IGNORE_CASE
    )
    private val cardRegex = Regex(
        """(?:ending with#?|ending|رقم|المنتهي(?:ة)? بـ|حساب(?:كم|ك)?|بطاقة[^0-9]{0,20}?|(?:account|card)[^0-9]{0,10}?)\s*[*•xX#]*(\d{4})""",
        RegexOption.IGNORE_CASE
    )
    private val amountBeforeRegex = Regex("""(?:EGP|LE|ج\.?م\.?|جنيه|مبلغ)\s*([\d,]+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val amountAfterRegex = Regex("""([\d,]+(?:\.\d{1,2})?)\s*(?:EGP|LE|ج\.?م\.?|جنيه)""", RegexOption.IGNORE_CASE)
    private val timeRegex = Regex("""(?:at|الساعة|في)\s*(\d{1,2}:\d{2})""", RegexOption.IGNORE_CASE)
    private val refRegex = Regex("""(?:Ref(?:erence)?(?: No\.?|#|:)?|المرجع|رقم العملية|رقم المعاملة|Ref:)\s*([A-Za-z0-9\-]{4,})""", RegexOption.IGNORE_CASE)
    private val merchantAtRegex = Regex("""\bat\s+(.+?)\s+on\b""", RegexOption.IGNORE_CASE)
    private val merchantIndRegex = Regex("""عند\s+(.+?)\s+(?:يوم|بتاريخ|في)""")
    private val merchantLadaRegex = Regex("""لدى\s+(.+?)\s+(?:يوم|بتاريخ|في|$)""")
    private val merchantTransferRegex = Regex("""من\s+(?:حسابك\s+)?(?:إلى|الى)\s+(.+?)\s+(?:يوم|بتاريخ|$)""")
    private val merchantToFromRegex = Regex("""(?:to|from)\s+([A-Z][A-Za-z0-9 &\-\.]{2,40})""", RegexOption.IGNORE_CASE)
    private val merchantIpnRegex = Regex("""(?:IPN (?:Inward|Outward)[^\n]{0,80}?)([A-Z][A-Z0-9 \-]{3,30})""")
    private val merchantTailRegex = Regex("""\s+on\s+|\s+with\s+ref|\s+for\s+more|\s+يوم\s+|\s+بتاريخ\s+""", RegexOption.IGNORE_CASE)
    private val slashDateRegex = Regex("""(\d{1,2})/(\d{1,2})/(\d{2,4})""")
    private val dashDateRegex = Regex("""(\d{1,2})-(\d{1,2})-(\d{2,4})""")
    private val isoDateRegex = Regex("""(\d{4})-(\d{2})-(\d{2})""")
    private val arabicMonthRegexes: List<Pair<Int, Regex>> =
        arabicMonths.map { (name, mo) -> mo to Regex("""(\d{1,2})\s+$name\s+(\d{4})""") }
    private val blankLineRegex = Regex("""\n\s*\n""")

    fun looksLikeBankMessage(text: String): Boolean {
        val t = normalizeDigits(text)
        if (!transactionVerbRegex.containsMatchIn(t)) return false
        return amountBeforeRegex.containsMatchIn(t) || amountAfterRegex.containsMatchIn(t)
    }

    /**
     * Applies user-configurable SMS filtering:
     * 1. Rejects any message containing an ignored keyword (OTP, promos, bundles, etc.)
     * 2. If allowedSenders is non-empty, requires sender to match at least one allowed sender.
     * 3. Requires a real bank transaction verb + valid amount (looksLikeBankMessage).
     * 4. If requireAccountDigits is enabled and the user has any known/extra 4-digit numbers,
     *    requires at least one of those 4-digit numbers to appear in the message.
     */
    fun passesFilter(
        sender: String,
        body: String,
        config: SmsFilterConfig,
        knownAccountDigits: Set<String>
    ): Boolean {
        val normalizedBody = normalizeDigits(body)
        val lowerBody = normalizedBody.lowercase()

        if (config.ignoredKeywords.any { kw -> kw.isNotBlank() && lowerBody.contains(kw.trim().lowercase()) }) {
            return false
        }

        if (config.allowedSenders.isNotEmpty()) {
            val lowerSender = sender.trim().lowercase()
            val senderMatches = config.allowedSenders.any { allowed ->
                allowed.isNotBlank() && lowerSender.contains(allowed.trim().lowercase())
            }
            if (!senderMatches) return false
        }

        if (!looksLikeBankMessage(normalizedBody)) return false

        if (config.requireAccountDigits) {
            val allDigits = (knownAccountDigits + config.extraDigits)
                .map { normalizeDigits(it).trim() }
                .filter { it.length >= 4 }
                .toSet()
            if (allDigits.isNotEmpty()) {
                val hasDigit = allDigits.any { digits ->
                    Regex("""(?<!\d)${Regex.escape(digits)}(?!\d)""").containsMatchIn(normalizedBody)
                }
                if (!hasDigit) return false
            }
        }
        return true
    }

    fun directionOf(text: String): String = when {
        inwardRegex.containsMatchIn(text) -> "in"
        outwardRegex.containsMatchIn(text) -> "out"
        else -> "out"
    }

    fun parse(text: String): ParsedSms? = parseInternal(text, requireCard = true)

    fun parseAny(text: String): ParsedSms? = parseInternal(text, requireCard = false)

    private fun parseInternal(text: String, requireCard: Boolean): ParsedSms? {
        val t = normalizeDigits(text).trim()
        val cardMatch = cardRegex.find(t)
        if (cardMatch == null && requireCard) return null
        val last4 = cardMatch?.groupValues?.get(1) ?: ""

        val amountText = (amountBeforeRegex.find(t) ?: amountAfterRegex.find(t))
            ?.groupValues?.get(1) ?: return null
        val amount = parseMoneyToPiasters(amountText) ?: return null
        if (amount <= 0) return null

        val merchant = extractMerchant(t)
        val date = extractDate(t)
        val time = timeRegex.find(t)?.groupValues?.get(1) ?: ""
        val ref = refRegex.find(t)?.groupValues?.get(1)?.trim() ?: ""
        return ParsedSms(last4, amount, merchant, date, time, directionOf(t), ref)
    }

    private fun extractMerchant(t: String): String {
        merchantAtRegex.find(t)?.let { return cleanMerchant(it.groupValues[1]) }
        merchantIndRegex.find(t)?.let { return cleanMerchant(it.groupValues[1]) }
        merchantLadaRegex.find(t)?.let { return cleanMerchant(it.groupValues[1]) }
        merchantTransferRegex.find(t)?.let { return cleanMerchant(it.groupValues[1]) }
        merchantToFromRegex.find(t)?.let { return cleanMerchant(it.groupValues[1]) }
        merchantIpnRegex.find(t)?.let { return cleanMerchant(it.groupValues[1]) }
        return ""
    }

    private fun cleanMerchant(s: String): String {
        var m = s.trim().trimEnd('.', ',', ';').trim()
        m = m.split(merchantTailRegex).first().trim()
        return if (m.length > 40) m.substring(0, 40).trim() else m
    }

    private fun extractDate(t: String): String {
        slashDateRegex.find(t)?.let {
            val (a, b, yRaw) = it.destructured
            val y = if (yRaw.length == 2) "20$yRaw" else yRaw
            val (d, m) = if (b.toInt() > 12 && a.toInt() <= 12) b to a else a to b
            return runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()).format(dateFmt) }.getOrNull()
                ?: LocalDate.now().format(dateFmt)
        }
        dashDateRegex.find(t)?.let {
            val (d, m, yRaw) = it.destructured
            val y = if (yRaw.length == 2) "20$yRaw" else yRaw
            return runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()).format(dateFmt) }.getOrNull()
                ?: LocalDate.now().format(dateFmt)
        }
        for ((mo, regex) in arabicMonthRegexes) {
            regex.find(t)?.let {
                val (d, y) = it.destructured
                return runCatching { LocalDate.of(y.toInt(), mo, d.toInt()).format(dateFmt) }.getOrNull()
                    ?: LocalDate.now().format(dateFmt)
            }
        }
        isoDateRegex.find(t)?.let {
            return runCatching { LocalDate.parse(it.value).format(dateFmt) }.getOrNull()
                ?: LocalDate.now().format(dateFmt)
        }
        return LocalDate.now().format(dateFmt)
    }

    fun routeCandidates(
        parsed: ParsedSms,
        raw: String,
        accounts: List<Account>,
        linked: List<LinkedDigit> = emptyList()
    ): List<Account> {
        if (parsed.last4.isNotBlank()) {
            val exact = accounts.filter {
                it.last4 == parsed.last4 || it.linkedCardLast4 == parsed.last4
            }
            if (exact.isNotEmpty()) return exact
            linked.firstOrNull { it.last4 == parsed.last4 }?.let { link ->
                accounts.firstOrNull { it.id == link.accountId }?.let { return listOf(it) }
            }
        }
        return accounts.filter { acc ->
            val digitsList = listOf(acc.last4, acc.linkedCardLast4) +
                linked.filter { it.accountId == acc.id }.map { it.last4 }
            digitsList.any { digits ->
                !digits.isNullOrBlank() &&
                    Regex("""(?<!\d)${Regex.escape(digits)}(?!\d)""").containsMatchIn(raw)
            }
        }
    }

    fun resolveAccountId(
        parsed: ParsedSms,
        accounts: List<Account>,
        raw: String = "",
        linked: List<LinkedDigit> = emptyList()
    ): Long? = routeCandidates(parsed, raw, accounts, linked).singleOrNull()?.id

    fun splitMessages(text: String): List<String> {
        val blocks = text.split(blankLineRegex).map { it.trim() }.filter { it.isNotBlank() }
        if (blocks.size > 1) return blocks
        return text.lines().map { it.trim() }.filter { it.isNotBlank() }
    }
}
