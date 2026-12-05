package com.finvault.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.finvault.app.FinVaultApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Captures transaction SMS the moment they arrive and logs any that parse. */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        // Multipart SMS arrive as several parts — stitch them back together per sender.
        val sender = messages.first().displayOriginatingAddress
        val timestamp = messages.first().timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
        val body = buildString { messages.forEach { append(it.displayMessageBody ?: "") } }

        val parsed = SmsParser.parse(sender, body, timestamp)
        val bill = BillParser.parse(sender, body, timestamp)
        if (parsed == null && bill == null) return

        val repo = (context.applicationContext as FinVaultApp).repository
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (parsed != null) repo.insertSmsTransaction(parsed)
                if (bill != null) repo.upsertBillFromSms(bill)
            } catch (e: Exception) {
                // Never let a capture failure crash; the message can still be imported later.
            } finally {
                pending.finish()
            }
        }
    }
}
