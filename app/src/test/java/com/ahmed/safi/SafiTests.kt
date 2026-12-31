package com.ahmed.safi

import com.ahmed.safi.data.Account
import com.ahmed.safi.data.Expense
import com.ahmed.safi.data.SmsParser
import com.ahmed.safi.data.StatementCycle
import com.ahmed.safi.data.buildCsvString
import com.ahmed.safi.data.escapeCsvCell
import com.ahmed.safi.data.normalizeDigits
import com.ahmed.safi.data.parseImportJson
import com.ahmed.safi.data.parseMoneyToPiasters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import javax.xml.parsers.DocumentBuilderFactory

class SafiTests {

    @Test
    fun stringsXml_enAndArHaveExactKeyParity() {
        val enFile = File("src/main/res/values/strings.xml")
        val arFile = File("src/main/res/values-ar/strings.xml")
        assertTrue("EN strings.xml missing", enFile.exists())
        assertTrue("AR strings.xml missing", arFile.exists())

        fun keysOf(file: File): Set<String> {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            return (0 until nodes.length)
                .map { nodes.item(it).attributes.getNamedItem("name").nodeValue }
                .toSet()
        }

        val enKeys = keysOf(enFile)
        val arKeys = keysOf(arFile)
        assertEquals("Missing in AR: ${enKeys - arKeys}", enKeys, arKeys)
    }

    @Test
    fun smsParser_parsesRealCibIpnInward() {
        val sms = "Kindly note your account ********5037 was credited with IPN Inward with amount EGP 10.00 on 24-12-2026 at 18:18 from AHMED GHIDAN with reference ae069726 For more information, please contact 19666."
        assertTrue(SmsParser.looksLikeBankMessage(sms))
        val parsed = SmsParser.parse(sms)
        assertNotNull(parsed)
        assertEquals("5037", parsed!!.last4)
        assertEquals(1000L, parsed.amount)
        assertEquals("in", parsed.direction)
        assertEquals("2026-12-24", parsed.date)
        assertEquals("18:18", parsed.time)
        assertEquals("AHMED GHIDAN", parsed.merchant)
        assertEquals("ae069726", parsed.reference)
    }

    @Test
    fun smsParser_parsesRealArabicInstantTransferOutward() {
        val sms = "تم تنفيذ تحويل لحظي من حسابكم 5335 بمبلغ 10.00 جم في 18:18 يوم 12/24/26 رقم المعاملة ae069726 للمزيد أتصل ب 16990"
        assertTrue(SmsParser.looksLikeBankMessage(sms))
        val parsed = SmsParser.parse(sms)
        assertNotNull(parsed)
        assertEquals("5335", parsed!!.last4)
        assertEquals(1000L, parsed.amount)
        assertEquals("out", parsed.direction)
        assertEquals("2026-12-24", parsed.date)
        assertEquals("18:18", parsed.time)
        assertEquals("ae069726", parsed.reference)
    }

    @Test
    fun smsParser_normalizesEasternArabicDigitsAndRejectsChat() {
        assertEquals("1250.50", normalizeDigits("١٢٥٠٫٥٠"))
        assertEquals(125050L, parseMoneyToPiasters("١,٢٥٠٫٥٠"))
        assertFalse(SmsParser.looksLikeBankMessage("ازيك يا صاحبي هنتقابل الساعة 5؟"))
        assertNull(SmsParser.parse("ازيك يا صاحبي هنتقابل الساعة 5؟"))
    }

    @Test
    fun parseImportJson_acceptsWalletWiseV1AndV2AndSafiV2() {
        val walletWiseV1 = """
            {
              "app": "expense-tracker",
              "version": 1,
              "accounts": [
                {"id": 1, "name": "CIB 5037", "bank": "CIB", "kind": "debit", "last4": "5037", "openingBalance": 1500.5}
              ],
              "expenses": [
                {"accountId": 1, "amount": 250.25, "direction": "out", "category": "أكل وشرب", "note": "Talabat", "date": "2026-12-20"}
              ]
            }
        """.trimIndent()
        val data1 = parseImportJson(walletWiseV1)
        assertNotNull(data1)
        assertEquals(1, data1!!.accounts.size)
        assertEquals(150050L, data1.accounts[0].openingBalance)
        assertEquals(25025L, data1.expenses[0].amount)

        val walletWiseV2 = """
            {
              "app": "expense-tracker",
              "version": 2,
              "accounts": [
                {"id": 2, "name": "Credit 7900", "bank": "CIB", "kind": "credit", "last4": "7900", "openingBalance": 0}
              ],
              "expenses": [
                {"accountId": 2, "amount": 50000, "direction": "out", "category": "تسوق", "note": "Amazon", "date": "2026-12-21"}
              ]
            }
        """.trimIndent()
        val data2 = parseImportJson(walletWiseV2)
        assertNotNull(data2)
        assertEquals(50000L, data2!!.expenses[0].amount)

        val safiV2 = walletWiseV2.replace("\"expense-tracker\"", "\"safi\"")
        val data3 = parseImportJson(safiV2)
        assertNotNull(data3)
        assertEquals("Credit 7900", data3!!.accounts[0].name)

        assertNull(parseImportJson("""{"app": "other-app", "accounts": []}"""))
    }

    @Test
    fun csvExport_includesBomAndEscapesFormulas() {
        assertEquals("'=SUM(A1:A2)", escapeCsvCell("=SUM(A1:A2)"))
        val acc = Account(id = 1, name = "CIB", last4 = "5037")
        val exp = Expense(accountId = 1, amount = 12345L, direction = "out", category = "أكل وشرب", note = "=cmd,test", date = "2026-12-27")
        val csv = buildCsvString(mapOf(1L to acc), listOf(exp))
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"'=cmd,test\""))
        assertTrue(csv.contains("123.45"))
    }

    @Test
    fun statementCycle_computesPeriodBoundsCorrectly() {
        val p1 = StatementCycle.currentPeriod(LocalDate.of(2026, 12, 27), statementDay = 20, dueDay = 15)
        assertEquals(LocalDate.of(2026, 12, 21), p1.startDate)
        assertEquals(LocalDate.of(2027, 1, 20), p1.endDate)
        assertEquals(LocalDate.of(2027, 2, 15), p1.dueDate)
        assertEquals("2027-01", p1.statementMonth)

        val p2 = StatementCycle.currentPeriod(LocalDate.of(2026, 12, 10), statementDay = 20, dueDay = 15)
        assertEquals(LocalDate.of(2026, 11, 21), p2.startDate)
        assertEquals(LocalDate.of(2026, 12, 20), p2.endDate)
        assertEquals(LocalDate.of(2027, 1, 15), p2.dueDate)
        assertEquals("2026-12", p2.statementMonth)
    }

    @Test
    fun bankNotifFilter_allowsOnlyDefaultSmsApp() {
        val defaultSms = "com.google.android.apps.messaging"
        assertTrue(com.ahmed.safi.work.BankNotifHelper.isAllowedSmsPackage(defaultSms, defaultSms))
        assertFalse(com.ahmed.safi.work.BankNotifHelper.isAllowedSmsPackage("com.google.android.gm", defaultSms))
        assertFalse(com.ahmed.safi.work.BankNotifHelper.isAllowedSmsPackage("com.microsoft.office.outlook", defaultSms))
        assertFalse(com.ahmed.safi.work.BankNotifHelper.isAllowedSmsPackage("com.truecaller", defaultSms))
        assertFalse(com.ahmed.safi.work.BankNotifHelper.isAllowedSmsPackage("com.truecaller", "com.truecaller"))
        assertFalse(com.ahmed.safi.work.BankNotifHelper.isAllowedSmsPackage("com.whatsapp", defaultSms))
        assertTrue(com.ahmed.safi.work.BankNotifHelper.isAllowedSmsPackage("com.android.mms", null))
        assertFalse(com.ahmed.safi.work.BankNotifHelper.isAllowedSmsPackage("com.google.android.gm", null))
    }

    @Test
    fun parseImportJson_parsesDebtsArray() {
        val json = """
            {
              "app": "safi",
              "version": 2,
              "accounts": [{"id": 1, "name": "CIB", "kind": "debit", "last4": "5037"}],
              "debts": [
                {"personName": "محمد", "amount": 50000, "kind": "lent", "note": "سلفة", "settled": false},
                {"personName": "كريم", "amount": 20000, "kind": "borrowed", "settled": true}
              ]
            }
        """.trimIndent()
        val imported = parseImportJson(json)
        assertNotNull(imported)
        assertEquals(2, imported!!.debts.size)
        assertEquals("lent", imported.debts[0].kind)
        assertEquals(50000L, imported.debts[0].amount)
        assertEquals("borrowed", imported.debts[1].kind)
        assertTrue(imported.debts[1].settled)
    }

    @Test
    fun smsFilter_rejectsPromosAndEnforcesDigitsAndSenders() {
        val cfg = com.ahmed.safi.data.SmsFilterConfig(
            requireAccountDigits = true,
            extraDigits = listOf("9988"),
            allowedSenders = listOf("CIB", "NBE")
        )
        val known = setOf("5037", "7900")

        // Real CIB transaction matching known account digit & allowed sender -> PASS
        val cibSms = "Kindly note your account ********5037 was credited with IPN Inward with amount EGP 10.00 on 24-12-2026"
        assertTrue(SmsParser.passesFilter("CIB", cibSms, cfg, known))

        // Real transaction matching user-added extra digit -> PASS
        val extraSms = "تم خصم مبلغ 250 جنيه من بطاقة 9988 عند Carrefour يوم 28/12/2026"
        assertTrue(SmsParser.passesFilter("NBE", extraSms, cfg, known))

        // Telecom promo with "جنيه" -> REJECT
        val promoSms = "اشحن بـ 50 جنيه وخد ضعف الباقة عرض لفترة محدودة"
        assertFalse(SmsParser.passesFilter("Vodafone", promoSms, cfg, known))
        assertFalse(SmsParser.passesFilter("CIB", promoSms, cfg, known))

        // OTP message with amount & card digits -> REJECT
        val otpSms = "OTP 482910 to complete purchase of EGP 500.00 on card ending with#7900"
        assertFalse(SmsParser.passesFilter("CIB", otpSms, cfg, known))

        // Unknown card digits when requireAccountDigits = true -> REJECT
        val unknownCardSms = "Your card ending with#1111 was charged EGP 200.00 at Uber on 28-12-2026"
        assertFalse(SmsParser.passesFilter("CIB", unknownCardSms, cfg, known))

        // Wrong sender when allowedSenders is set -> REJECT
        assertFalse(SmsParser.passesFilter("RandomApp", cibSms, cfg, known))

        // Exact CIB Uber credit card SMS from real phone notification -> PASS & parse cleanly
        val cibUber = "Your credit card ending with#7900 was charged for EGP 259.95 at Uber on 31/12/26 at 09:04. Card available limit is EGP 77382.69. For more details, please visit https://cib.eg/mb"
        assertTrue(SmsParser.passesFilter("CIB", cibUber, cfg, known))
        val parsedUber = SmsParser.parse(cibUber)
        assertNotNull(parsedUber)
        assertEquals("7900", parsedUber!!.last4)
        assertEquals(25995L, parsedUber.amount)
        assertEquals("out", parsedUber.direction)
        assertEquals("Uber", parsedUber.merchant)
        assertEquals("2026-12-31", parsedUber.date)
        assertEquals("09:04", parsedUber.time)
    }

    @Test
    fun safiAssistant_offlineAndStructuredParsing() {
        val acc1 = Account(id = 1, name = "CIB 5037", bank = "CIB", kind = "debit", last4 = "5037", shortName = "CIB 5037")
        val acc2 = Account(id = 2, name = "NBE 0495", bank = "NBE", kind = "debit", last4 = "0495", shortName = "NBE 0495")
        val home = com.ahmed.safi.ui.HomeUiState(
            accounts = listOf(
                com.ahmed.safi.ui.AccountWithBalance(acc1, 1500000L),
                com.ahmed.safi.ui.AccountWithBalance(acc2, 500000L)
            ),
            monthIn = 2000000L,
            monthOut = 450000L,
            today = LocalDate.of(2026, 12, 31)
        )
        val plan = com.ahmed.safi.ui.PlanUiState()

        // Offline natural expense logging
        val expReply = com.ahmed.safi.ai.SafiAssistant.askOffline("صرفت 180 جنيه أكل من CIB", home, plan, isArabic = true)
        val expAct = expReply.action as? com.ahmed.safi.ai.AssistantAction.AddExpense
        assertNotNull(expAct)
        assertEquals(18000L, expAct!!.amountPiasters)
        assertEquals("أكل وشرب", expAct.category)
        assertEquals(1L, expAct.accountId)
        assertEquals("out", expAct.direction)

        // Gemini structured JSON reply parsing
        val geminiJson = """
            {"reply":"سجلتلك التحويل","action":{"type":"transfer","fromAccountId":2,"toAccountId":1,"amountEgp":1000,"note":"تحويل","date":"2026-12-31"}}
        """.trimIndent()
        val parsed = com.ahmed.safi.ai.SafiAssistant.parseStructuredReply(geminiJson, home, usedGemini = true)
        assertTrue(parsed.usedGemini)
        val trAct = parsed.action as? com.ahmed.safi.ai.AssistantAction.AddTransfer
        assertNotNull(trAct)
        assertEquals(100000L, trAct!!.amountPiasters)
        assertEquals(2L, trAct.fromAccount.id)
        assertEquals(1L, trAct.toAccount.id)
    }
}
