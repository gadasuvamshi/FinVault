package com.finvault.app.sms

import android.content.Context
import android.provider.Telephony
import com.finvault.app.data.FinanceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One-off scan of the SMS inbox to backfill past transactions. */
object SmsImporter {

    data class Result(val scanned: Int, val imported: Int)

    /**
     * Reads inbox messages received at or after [sinceMillis], parses the ones
     * that look like transactions, and stores any that are new. Requires the
     * READ_SMS permission to have been granted by the caller.
     */
    suspend fun importInbox(
        context: Context,
        repo: FinanceRepository,
        sinceMillis: Long
    ): Result = withContext(Dispatchers.IO) {
        var scanned = 0
        var imported = 0

        val uri = Telephony.Sms.Inbox.CONTENT_URI
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val selection = "${Telephony.Sms.DATE} >= ?"
        val args = arrayOf(sinceMillis.toString())
        val sort = "${Telephony.Sms.DATE} DESC"

        context.contentResolver.query(uri, projection, selection, args, sort)?.use { c ->
            val addrIdx = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIdx = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIdx = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (c.moveToNext()) {
                scanned++
                val sender = c.getString(addrIdx)
                val body = c.getString(bodyIdx)
                val date = c.getLong(dateIdx)
                val parsed = SmsParser.parse(sender, body, date) ?: continue
                if (repo.insertSmsTransaction(parsed)) imported++
            }
        }
        Result(scanned = scanned, imported = imported)
    }
}
