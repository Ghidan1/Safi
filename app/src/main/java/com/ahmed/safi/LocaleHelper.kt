package com.ahmed.safi

import android.content.Context
import android.content.res.Configuration
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

object AppPrefs {
    private const val PREFS = "safi_prefs"
    private const val KEY_LANG = "lang"
    private const val KEY_DARK = "dark_mode"
    private const val KEY_BIOMETRIC = "biometric_lock"
    private const val KEY_SELECTED_ACCOUNT = "selected_account_id"
    private const val KEY_LAST_UPDATE_CHECK = "last_update_check_ms"
    private const val KEY_SMS_REQUIRE_DIGITS = "sms_require_digits"
    private const val KEY_SMS_EXTRA_DIGITS = "sms_extra_digits"
    private const val KEY_SMS_ALLOWED_SENDERS = "sms_allowed_senders"
    private const val KEY_SMS_IGNORED_KEYWORDS = "sms_ignored_keywords"
    private const val KEY_SMS_KEYWORDS_INIT = "sms_keywords_init"

    val DEFAULT_IGNORED_KEYWORDS = listOf(
        "OTP", "كود التحقق", "الرقم السري", "كلمة المرور", "باقة", "عرض", "كاش باك", "verification code"
    )

    fun getLanguage(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANG, "ar") ?: "ar"

    fun setLanguage(ctx: Context, lang: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LANG, lang).apply()
    }

    fun isDarkMode(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DARK, true)

    fun setDarkMode(ctx: Context, dark: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DARK, dark).apply()
    }

    fun isBiometricEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BIOMETRIC, false)

    fun setBiometricEnabled(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    fun getSelectedAccountId(ctx: Context): Long =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_SELECTED_ACCOUNT, -1L)

    fun setSelectedAccountId(ctx: Context, id: Long) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_SELECTED_ACCOUNT, id).apply()
    }

    fun getLastUpdateCheckMs(ctx: Context): Long =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST_UPDATE_CHECK, 0L)

    fun setLastUpdateCheckMs(ctx: Context, ms: Long) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_LAST_UPDATE_CHECK, ms).apply()
    }

    fun getSmsFilterConfig(ctx: Context): com.ahmed.safi.data.SmsFilterConfig {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val requireDigits = sp.getBoolean(KEY_SMS_REQUIRE_DIGITS, true)
        val extraDigits = sp.getString(KEY_SMS_EXTRA_DIGITS, "")
            .orEmpty().split('\n').map { it.trim() }.filter { it.isNotBlank() }
        val allowedSenders = sp.getString(KEY_SMS_ALLOWED_SENDERS, "")
            .orEmpty().split('\n').map { it.trim() }.filter { it.isNotBlank() }
        val ignoredKeywords = if (sp.getBoolean(KEY_SMS_KEYWORDS_INIT, false)) {
            sp.getString(KEY_SMS_IGNORED_KEYWORDS, "")
                .orEmpty().split('\n').map { it.trim() }.filter { it.isNotBlank() }
        } else {
            DEFAULT_IGNORED_KEYWORDS
        }
        return com.ahmed.safi.data.SmsFilterConfig(
            requireAccountDigits = requireDigits,
            extraDigits = extraDigits,
            allowedSenders = allowedSenders,
            ignoredKeywords = ignoredKeywords
        )
    }

    fun setSmsFilterConfig(ctx: Context, cfg: com.ahmed.safi.data.SmsFilterConfig) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_SMS_REQUIRE_DIGITS, cfg.requireAccountDigits)
            .putString(KEY_SMS_EXTRA_DIGITS, cfg.extraDigits.joinToString("\n"))
            .putString(KEY_SMS_ALLOWED_SENDERS, cfg.allowedSenders.joinToString("\n"))
            .putString(KEY_SMS_IGNORED_KEYWORDS, cfg.ignoredKeywords.joinToString("\n"))
            .putBoolean(KEY_SMS_KEYWORDS_INIT, true)
            .apply()
    }

    fun getGeminiApiKey(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("gemini_api_key", "")?.trim().orEmpty()

    fun setGeminiApiKey(ctx: Context, key: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("gemini_api_key", key.trim())
            .apply()
    }

    fun getAiChatHistory(ctx: Context, todayDate: String): List<Pair<Boolean, String>> {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedDate = sp.getString("ai_chat_date", "")
        if (savedDate != todayDate) {
            sp.edit().remove("ai_chat_json").putString("ai_chat_date", todayDate).apply()
            return emptyList()
        }
        val raw = sp.getString("ai_chat_json", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val text = obj.optString("t", "")
                    if (text.isNotBlank()) add(obj.optBoolean("u", false) to text)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAiChatHistory(ctx: Context, todayDate: String, messages: List<Pair<Boolean, String>>) {
        val arr = org.json.JSONArray().apply {
            messages.takeLast(40).forEach { (isUser, text) ->
                if (text.isNotBlank()) {
                    put(org.json.JSONObject().apply {
                        put("u", isUser)
                        put("t", text)
                    })
                }
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("ai_chat_date", todayDate)
            .putString("ai_chat_json", arr.toString())
            .apply()
    }

    fun clearAiChatHistory(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("ai_chat_json")
            .remove("ai_chat_date")
            .apply()
    }
}

object LocaleHelper {
    fun wrap(base: Context): Context {
        val lang = AppPrefs.getLanguage(base)
        val locale = Locale(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun isArabic(ctx: Context): Boolean = AppPrefs.getLanguage(ctx) == "ar"
}

private val egpEnCategories = mapOf(
    "أكل وشرب" to "Food & Drink",
    "مواصلات" to "Transport",
    "فواتير" to "Bills",
    "تسوق" to "Shopping",
    "ترفيه" to "Entertainment",
    "صحة" to "Health",
    "تعليم" to "Education",
    "شغل" to "Work",
    "اشتراكات" to "Subscriptions",
    "سداد كارت" to "Card Payment",
    "مرتب" to "Salary",
    "تحويل وارد" to "Incoming Transfer",
    "تحويل داخلي" to "Internal Transfer",
    "استرداد" to "Refund",
    "أخرى" to "Other"
)

fun displayCategory(canonical: String, isArabic: Boolean): String =
    if (isArabic) canonical else (egpEnCategories[canonical] ?: canonical)

fun formatEgp(
    piasters: Long,
    isArabic: Boolean,
    showDecimals: Boolean = false,
    withCurrency: Boolean = true,
    hideAmounts: Boolean = false
): String {
    if (hideAmounts) return if (withCurrency) (if (isArabic) "•••• ج.م" else "•••• EGP") else "••••"
    val neg = piasters < 0
    val absP = abs(piasters)
    val whole = absP / 100
    val frac = absP % 100
    val nf = NumberFormat.getIntegerInstance(Locale.US)
    val wholeStr = nf.format(whole)
    val num = if (showDecimals || frac != 0L) {
        "$wholeStr.${frac.toString().padStart(2, '0')}"
    } else {
        wholeStr
    }
    val signed = if (neg) "−$num" else num
    if (!withCurrency) return signed
    return if (isArabic) "$signed ج.م" else "$signed EGP"
}
