package com.ahmed.safi.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.ahmed.safi.LocaleHelper
import com.ahmed.safi.MainActivity
import com.ahmed.safi.R
import com.ahmed.safi.data.AppDatabase
import com.ahmed.safi.data.Expense
import com.ahmed.safi.data.PendingTransaction
import com.ahmed.safi.data.SmsParser
import com.ahmed.safi.data.canonicalMerchantKey
import com.ahmed.safi.data.guessCategory
import com.ahmed.safi.formatEgp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object BankNotifHelper {
    const val CHANNEL_ID = "safi_bank_alerts"
    const val ACTION_SAVE = "com.ahmed.safi.ACTION_SAVE_BANK_TX"
    const val ACTION_DISMISS = "com.ahmed.safi.ACTION_DISMISS_BANK_TX"
    const val EXTRA_NOTIF_ID = "notif_id"
    const val EXTRA_ACCOUNT_ID = "account_id"
    const val EXTRA_AMOUNT = "amount"
    const val EXTRA_DIRECTION = "direction"
    const val EXTRA_CATEGORY = "category"
    const val EXTRA_NOTE = "note"
    const val EXTRA_DATE = "date"
    const val EXTRA_TIME = "time"
    const val EXTRA_REF = "reference"
    const val EXTRA_RAW = "raw_sms"

    private val SYSTEM_SMS_PACKAGES = setOf(
        "com.google.android.apps.messaging",
        "com.android.mms",
        "com.samsung.android.messaging",
        "com.oneplus.mms",
        "com.oplus.mms",
        "com.coloros.mms",
        "com.xiaomi.mms",
        "com.miui.mms",
        "com.huawei.message",
        "com.sonyericsson.conversations",
        "com.motorola.messaging"
    )

    /**
     * Strictly allows ONLY the device's default SMS messaging app (never Gmail,
     * Truecaller, WhatsApp, or any other app).
     */
    fun isAllowedSmsPackage(pkg: String?, defaultSmsPkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        if (pkg.contains("truecaller", ignoreCase = true)) return false
        if (!defaultSmsPkg.isNullOrBlank()) {
            return pkg == defaultSmsPkg
        }
        return pkg in SYSTEM_SMS_PACKAGES
    }

    fun isEnabled(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(ctx, BankNotificationListener::class.java).flattenToString()
        return flat.split(':').any { it.equals(me, ignoreCase = true) || it.contains(ctx.packageName) }
    }

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                ctx.getString(R.string.notif_channel_bank),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = ctx.getString(R.string.notif_channel_bank_desc)
            }
            nm.createNotificationChannel(ch)
        }
    }
}

class BankNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        val defaultSmsPkg = runCatching { Telephony.Sms.getDefaultSmsPackage(applicationContext) }.getOrNull()
        if (!BankNotifHelper.isAllowedSmsPackage(sbn.packageName, defaultSmsPkg)) return
        val extras = sbn.notification?.extras ?: return

        // Extract sender + body across standard AND Google Messages MessagingStyle notifications
        var msgSender = ""
        var msgBody = ""
        @Suppress("DEPRECATION")
        val messagesArr = extras.getParcelableArray("android.messages")
        if (messagesArr != null && messagesArr.isNotEmpty()) {
            val lastBundle = messagesArr.lastOrNull() as? android.os.Bundle
            if (lastBundle != null) {
                msgBody = lastBundle.getCharSequence("text")?.toString().orEmpty()
                msgSender = lastBundle.getCharSequence("sender")?.toString().orEmpty()
                if (msgSender.isBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    @Suppress("DEPRECATION")
                    val person = lastBundle.getParcelable<android.app.Person>("sender_person")
                    msgSender = person?.name?.toString().orEmpty()
                }
            }
        }

        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val convTitle = extras.getCharSequence("android.conversationTitle")?.toString().orEmpty()
        val subText = extras.getCharSequence("android.subText")?.toString().orEmpty()
        val senderCombined = listOf(msgSender, title, convTitle, subText)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")

        val bigText = extras.getCharSequence("android.bigText")?.toString().orEmpty()
        val textLines = extras.getCharSequenceArray("android.textLines")
            ?.lastOrNull()?.toString().orEmpty()
        val plainText = extras.getCharSequence("android.text")?.toString().orEmpty()
        val bestBody = listOf(msgBody, bigText, textLines, plainText).firstOrNull { it.isNotBlank() }.orEmpty()

        val combined = listOf(senderCombined, bestBody).filter { it.isNotBlank() }.joinToString("\n").trim()
        if (combined.length < 12) return

        val filterCfg = com.ahmed.safi.AppPrefs.getSmsFilterConfig(applicationContext)

        scope.launch {
            val dao = AppDatabase.get(applicationContext).dao()
            val accounts = dao.getAllAccounts()
            val linked = dao.getAllLinkedDigits()
            val knownDigits = buildSet {
                accounts.forEach { a ->
                    if (a.last4.isNotBlank()) add(a.last4)
                    if (!a.linkedCardLast4.isNullOrBlank()) add(a.linkedCardLast4)
                }
                linked.forEach { if (it.last4.isNotBlank()) add(it.last4) }
            }

            if (!SmsParser.passesFilter(senderCombined, combined, filterCfg, knownDigits)) return@launch
            val parsed = SmsParser.parseAny(combined) ?: return@launch
            val matchedAccountId = SmsParser.resolveAccountId(parsed, accounts, combined, linked)

            if (matchedAccountId != null) {
                val alreadySaved = dao.countDuplicateExpense(
                    accountId = matchedAccountId,
                    amount = parsed.amount,
                    direction = parsed.direction,
                    date = parsed.date,
                    time = parsed.time,
                    note = parsed.merchant,
                    reference = parsed.reference,
                    rawSms = combined
                ) > 0
                if (alreadySaved) return@launch
            }

            // Always persist to pending_transactions so opening the app never loses it
            val alreadyPending = dao.countPendingByRawSms(combined) > 0
            val key = canonicalMerchantKey(parsed.merchant)
            val learned = if (key.isNotBlank()) dao.getMerchantCategory(key) else null
            val category = learned ?: guessCategory(parsed.merchant, parsed.direction)

            if (!alreadyPending) {
                dao.insertPending(
                    PendingTransaction(
                        last4 = parsed.last4,
                        amount = parsed.amount,
                        direction = parsed.direction,
                        category = category,
                        note = parsed.merchant,
                        date = parsed.date,
                        time = parsed.time,
                        reference = parsed.reference,
                        rawSms = combined
                    )
                )
            }

            postNotification(
                accountId = matchedAccountId ?: -1L,
                accountLabel = accounts.firstOrNull { it.id == matchedAccountId }?.displayLabel().orEmpty(),
                amount = parsed.amount,
                direction = parsed.direction,
                category = category,
                note = parsed.merchant,
                date = parsed.date,
                time = parsed.time,
                reference = parsed.reference,
                last4 = parsed.last4,
                rawSms = combined
            )
        }
    }

    private fun postNotification(
        accountId: Long,
        accountLabel: String,
        amount: Long,
        direction: String,
        category: String,
        note: String,
        date: String,
        time: String,
        reference: String,
        last4: String,
        rawSms: String
    ) {
        val ctx = LocaleHelper.wrap(applicationContext)
        BankNotifHelper.ensureChannel(ctx)

        // Mix last4, direction, amount, note, reference so paired inward/outward transfers never collide
        val notifId = (
            "$last4|$direction|$amount|$note|$reference|$date|$time".hashCode() and 0x7FFFFFFF
            ).coerceAtLeast(100)

        val amountStr = formatEgp(amount, LocaleHelper.isArabic(ctx), showDecimals = false)
        val title = if (direction == "in") {
            ctx.getString(R.string.notif_title_in, amountStr)
        } else {
            ctx.getString(R.string.notif_title_out, amountStr)
        }
        val bodyParts = listOf(accountLabel, note.ifBlank { category }).filter { it.isNotBlank() }
        val body = bodyParts.joinToString(" · ").ifBlank { rawSms.take(80) }

        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(BankNotifHelper.EXTRA_RAW, rawSms)
        }
        val openPi = PendingIntent.getActivity(
            ctx,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(ctx, BankNotifHelper.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)

        if (accountId > 0) {
            val saveIntent = Intent(ctx, BankNotifActionReceiver::class.java).apply {
                action = BankNotifHelper.ACTION_SAVE
                putExtra(BankNotifHelper.EXTRA_NOTIF_ID, notifId)
                putExtra(BankNotifHelper.EXTRA_ACCOUNT_ID, accountId)
                putExtra(BankNotifHelper.EXTRA_AMOUNT, amount)
                putExtra(BankNotifHelper.EXTRA_DIRECTION, direction)
                putExtra(BankNotifHelper.EXTRA_CATEGORY, category)
                putExtra(BankNotifHelper.EXTRA_NOTE, note)
                putExtra(BankNotifHelper.EXTRA_DATE, date)
                putExtra(BankNotifHelper.EXTRA_TIME, time)
                putExtra(BankNotifHelper.EXTRA_REF, reference)
                putExtra(BankNotifHelper.EXTRA_RAW, rawSms)
            }
            val savePi = PendingIntent.getBroadcast(
                ctx,
                notifId + 1,
                saveIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, ctx.getString(R.string.notif_action_save), savePi)
        }

        val dismissIntent = Intent(ctx, BankNotifActionReceiver::class.java).apply {
            action = BankNotifHelper.ACTION_DISMISS
            putExtra(BankNotifHelper.EXTRA_NOTIF_ID, notifId)
            putExtra(BankNotifHelper.EXTRA_RAW, rawSms)
        }
        val dismissPi = PendingIntent.getBroadcast(
            ctx,
            notifId + 2,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(0, ctx.getString(R.string.notif_action_dismiss), dismissPi)

        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notifId, builder.build())
    }
}

class BankNotifActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val notifId = intent.getIntExtra(BankNotifHelper.EXTRA_NOTIF_ID, -1)
        val rawSms = intent.getStringExtra(BankNotifHelper.EXTRA_RAW).orEmpty()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(context.applicationContext).dao()
                when (intent.action) {
                    BankNotifHelper.ACTION_SAVE -> {
                        val accountId = intent.getLongExtra(BankNotifHelper.EXTRA_ACCOUNT_ID, -1L)
                        val amount = intent.getLongExtra(BankNotifHelper.EXTRA_AMOUNT, 0L)
                        val direction = intent.getStringExtra(BankNotifHelper.EXTRA_DIRECTION) ?: "out"
                        val category = intent.getStringExtra(BankNotifHelper.EXTRA_CATEGORY) ?: "أخرى"
                        val note = intent.getStringExtra(BankNotifHelper.EXTRA_NOTE).orEmpty()
                        val date = intent.getStringExtra(BankNotifHelper.EXTRA_DATE).orEmpty()
                        val time = intent.getStringExtra(BankNotifHelper.EXTRA_TIME).orEmpty()
                        val ref = intent.getStringExtra(BankNotifHelper.EXTRA_REF).orEmpty()

                        if (accountId > 0 && amount > 0 && date.isNotBlank()) {
                            val isDup = dao.countDuplicateExpense(
                                accountId, amount, direction, date, time, note, ref, rawSms
                            ) > 0
                            if (!isDup) {
                                dao.insertExpense(
                                    Expense(
                                        accountId = accountId,
                                        amount = amount,
                                        direction = direction,
                                        category = category,
                                        note = note,
                                        date = date,
                                        time = time,
                                        reference = ref,
                                        rawSms = rawSms
                                    )
                                )
                            }
                        }
                        if (rawSms.isNotBlank()) dao.deletePendingByRawSms(rawSms)
                        com.ahmed.safi.widget.SafiWidgetUpdater.updateAll(context)
                    }
                    BankNotifHelper.ACTION_DISMISS -> {
                        if (rawSms.isNotBlank()) dao.deletePendingByRawSms(rawSms)
                    }
                }
                if (notifId > 0) {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.cancel(notifId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
