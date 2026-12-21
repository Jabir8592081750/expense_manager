package com.moneytrack.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.moneytrack.app.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val prefs = Prefs(context)
        if (!prefs.smsEnabled.value) return
        // Multi-SIM: only process messages from SIMs the user opted to monitor.
        // monitoredSims == null means "not configured" → monitor all (keeps single-SIM users working).
        val monitored = prefs.monitoredSims.value
        if (monitored != null) {
            val subId = intent.getIntExtra("subscription", -1)
            if (subId >= 0 && subId.toString() !in monitored) return
        }
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val bySender = messages.groupBy { it.displayOriginatingAddress ?: it.originatingAddress ?: "" }
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                bySender.forEach { (sender, parts) ->
                    val body = parts.joinToString("") { it.displayMessageBody ?: it.messageBody ?: "" }
                    val date = parts.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()
                    SmsTracker.ingest(app, sender, body, date)?.let { SmsTracker.notify(app, it, prefs.currency.value) }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
