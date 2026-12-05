package com.finvault.app.sms

import android.content.Context
import android.provider.Telephony
import com.finvault.app.data.FinanceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One-off scan of the SMS inbox to backfill past transactions. */
object SmsImporter {

    data class Result(val scanned: Int, val imported: Int, val billsFound: Int = 0)

    /**
     * Reads inbox messages received at or after [sinceMillis], parses the ones
     * that look like transactions, and stores any that are new. Requires the
     * READ_SMS permission to have been granted by the caller. Hardened so that a
     * single malformed message can never crash the import.
     */
    suspend fun importInbox(
        context: Context,
        repo: FinanceRepository,
        sinceMillis: Long
    ): Result = withContext(Dispatchers.IO) {
        var scanned = 0
        var imported = 0
        var billsFound = 0
        // Inbox is read newest-first, so the first statement we see per issuer
        // is the most recent one — ignore older duplicates for that issuer.
        val billIssuersSeen = HashSet<String>()

        val uri = Telephony.Sms.Inbox.CONTENT_URI
        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val selection = "${Telephony.Sms.DATE} >= ?"
        val args = arrayOf(sinceMillis.toString())
        val sort = "${Telephony.Sms.DATE} DESC"

        val cursor = context.contentResolver.query(uri, projection, selection, args, sort)
            ?: return@withContext Result(0, 0)

        cursor.use { c ->
            val addrIdx = c.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyIdx = c.getColumnIndex(Telephony.Sms.BODY)
            val dateIdx = c.getColumnIndex(Telephony.Sms.DATE)
            if (bodyIdx < 0 || dateIdx < 0) return@withContext Result(0, 0)

            while (c.moveToNext()) {
                scanned++
                try {
                    val sender = if (addrIdx >= 0) c.getString(addrIdx) else null
                    val body = c.getString(bodyIdx) ?: continue
                    val date = c.getLong(dateIdx)

                    val parsed = SmsParser.parse(sender, body, date)
                    if (parsed != null && repo.insertSmsTransaction(parsed)) imported++

                    val bill = BillParser.parse(sender, body, date)
                    if (bill != null && billIssuersSeen.add(bill.issuer.lowercase())) {
                        repo.upsertBillFromSms(bill)
                        billsFound++
                    }
                } catch (e: Exception) {
                    // Skip any single problematic message; never abort the whole import.
                }
            }
        }
        Result(scanned = scanned, imported = imported, billsFound = billsFound)
    }
}
