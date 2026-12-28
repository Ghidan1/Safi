package com.ahmed.safi.data

import android.content.Context
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class ScannedSms(
    val sender: String,
    val body: String,
    val timestampMs: Long
)

object SmsInboxScanner {
    private val dateFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Scans the local device SMS inbox for bank transaction messages within the last [daysBack] days.
     * 100% local & offline; filters strictly to messages that look like bank transactions and have a valid amount.
     */
    suspend fun scanBankSms(ctx: Context, daysBack: Int): List<ScannedSms> = withContext(Dispatchers.IO) {
        val cutoffMs = System.currentTimeMillis() - daysBack.toLong() * 24L * 60L * 60L * 1000L
        val results = mutableListOf<ScannedSms>()
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val selection = "${Telephony.Sms.DATE} >= ?"
        val selectionArgs = arrayOf(cutoffMs.toString())
        val sortOrder = "${Telephony.Sms.DATE} DESC"

        runCatching {
            ctx.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                while (cursor.moveToNext()) {
                    val sender = cursor.getString(addrIdx).orEmpty().trim()
                    val body = cursor.getString(bodyIdx).orEmpty().trim()
                    val ts = cursor.getLong(dateIdx)
                    if (body.length < 12) continue
                    if (!SmsParser.looksLikeBankMessage(body)) continue
                    if (SmsParser.parseAny(body) == null) continue
                    results += ScannedSms(sender = sender, body = body, timestampMs = ts)
                }
            }
        }
        results
    }

    /**
     * Fallback date/time from SMS timestamp when the SMS body itself didn't contain an explicit date/time.
     */
    fun formatDate(timestampMs: Long): String =
        Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFmt)

    fun formatTime(timestampMs: Long): String =
        Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).toLocalTime().format(timeFmt)
}
