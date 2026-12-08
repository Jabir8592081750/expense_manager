package com.moneytrack.app.sms

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.moneytrack.app.MainActivity
import com.moneytrack.app.R
import com.moneytrack.app.data.AppDatabase
import com.moneytrack.app.data.PendingSms
import com.moneytrack.app.util.formatMoney
import java.security.MessageDigest

object SmsTracker {
    const val EXTRA_PENDING_ID = "pending_sms_id"
    private const val CHANNEL = "bank_sms"

    fun hasSmsPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED

    fun hasReadPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    private fun hash(sender: String, body: String): String =
        MessageDigest.getInstance("SHA-1").digest("$sender|$body".toByteArray())
            .joinToString("") { "%02x".format(it) }

    /** Parses and stores an SMS. Returns the stored row id, or null if not a bank transaction or already seen. */
    suspend fun ingest(ctx: Context, sender: String, body: String, date: Long): PendingSms? {
        val p = SmsParser.parse(body) ?: return null
        val row = PendingSms(
            smsHash = hash(sender, body),
            sender = sender,
            body = body,
            amount = p.amount,
            currency = p.currency,
            isCredit = p.isCredit,
            merchant = p.merchant,
            method = p.method,
            account = p.account,
            date = date,
        )
        val id = AppDatabase.get(ctx).pendingSms().insert(row)
        return if (id > 0) row.copy(id = id) else null
    }

    /** Imports bank SMS from the inbox received in the last [days] days. Returns how many were added. */
    suspend fun scanInbox(ctx: Context, days: Int = 30): Int {
        if (!hasReadPermission(ctx)) return 0
        val since = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        var added = 0
        ctx.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.DATE} > ?",
            arrayOf(since.toString()),
            "${Telephony.Sms.DATE} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                val sender = c.getString(0) ?: continue
                val body = c.getString(1) ?: continue
                if (ingest(ctx, sender, body, c.getLong(2)) != null) added++
            }
        }
        return added
    }

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Bank SMS", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Pop-up when a bank debit or credit SMS arrives"
                    },
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun notify(ctx: Context, p: PendingSms, currency: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(ctx)
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_PENDING_ID, p.id)
        }
        val pi = PendingIntent.getActivity(
            ctx, p.id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cur = if (p.currency.isNotBlank()) p.currency else currency
        val title = (if (p.isCredit) "Received " else "Spent ") + formatMoney(p.amount, cur) +
            (if (p.merchant.isNotBlank()) (if (p.isCredit) " from " else " at ") + p.merchant else "")
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_money)
            .setContentTitle(title)
            .setContentText("Tap to choose the category and payment type")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Tap to choose the category and payment type.\n\n${p.body}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        NotificationManagerCompat.from(ctx).notify(p.id.toInt(), n)
    }

    fun cancel(ctx: Context, id: Long) = NotificationManagerCompat.from(ctx).cancel(id.toInt())
}
