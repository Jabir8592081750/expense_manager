package com.moneytrack.app.recurring

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.moneytrack.app.MainActivity
import com.moneytrack.app.R
import com.moneytrack.app.data.AppDatabase
import com.moneytrack.app.data.Cycle
import com.moneytrack.app.data.Prefs
import com.moneytrack.app.data.RecurringKind
import com.moneytrack.app.data.RecurringPayment
import com.moneytrack.app.data.RecurringRun
import com.moneytrack.app.data.Transaction
import com.moneytrack.app.data.TxType
import com.moneytrack.app.util.formatMoney
import com.moneytrack.app.util.toEpochMillisNoon
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Records due subscriptions / scheduled payments as expenses and sends the
 * "due tomorrow" reminder. Safe to call often (app start, worker, after edits).
 */
object RecurringEngine {
    const val EXTRA_RECURRING_ID = "recurring_id"
    private const val CHANNEL = "payments_due"
    private val lock = Mutex()

    fun advance(day: LocalDate, cycle: Cycle): LocalDate = when (cycle) {
        Cycle.WEEKLY -> day.plusWeeks(1)
        Cycle.MONTHLY -> day.plusMonths(1)
        Cycle.YEARLY -> day.plusYears(1)
    }

    /** Moves an inactive item's past due date forward to today or later, without charging. */
    fun rollForward(r: RecurringPayment, today: LocalDate = LocalDate.now()): RecurringPayment {
        var d = LocalDate.ofEpochDay(r.nextDate)
        var guard = 0
        while (d.isBefore(today) && guard++ < 520) d = advance(d, r.cycle)
        return r.copy(nextDate = d.toEpochDay())
    }

    /** Returns how many payments were recorded. */
    suspend fun run(ctx: Context): Int = lock.withLock {
        val db = AppDatabase.get(ctx)
        val dao = db.recurring()
        val today = LocalDate.now()
        var paid = 0
        dao.all().forEach { item ->
            var r = item
            if (!r.active) return@forEach
            var due = LocalDate.ofEpochDay(r.nextDate)
            var guard = 0
            while (!due.isAfter(today) && guard++ < 60) {
                val txId = db.ledger().putTransaction(
                    Transaction(
                        amount = r.amount,
                        type = TxType.EXPENSE,
                        categoryId = r.categoryId,
                        note = r.name + if (r.note.isNotBlank()) " · ${r.note}" else "",
                        date = due.toEpochMillisNoon(),
                        paymentMethod = r.paymentMethod,
                        recurringId = r.id,
                    ),
                )
                dao.insertRun(RecurringRun(recurringId = r.id, transactionId = txId, dueDay = due.toEpochDay(), amount = r.amount, paidAt = System.currentTimeMillis()))
                paid++
                due = advance(due, r.cycle)
            }
            if (due.toEpochDay() != r.nextDate) {
                r = r.copy(nextDate = due.toEpochDay())
                dao.upsert(r)
            }
            // Reminder one day before the due date.
            if (r.nextDate == today.plusDays(1).toEpochDay() && r.remindedFor != r.nextDate) {
                notifyDue(ctx, r, Prefs(ctx).currency.value)
                dao.upsert(r.copy(remindedFor = r.nextDate))
            }
        }
        paid
    }

    @SuppressLint("MissingPermission")
    private fun notifyDue(ctx: Context, r: RecurringPayment, currency: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Payments due", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Reminder the day before a subscription or scheduled payment"
                    },
                )
            }
        }
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_RECURRING_ID, r.id)
        }
        val pi = PendingIntent.getActivity(ctx, 50_000 + r.id.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val what = if (r.kind == RecurringKind.SUBSCRIPTION) "subscription" else "payment"
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_money)
            .setContentTitle("${r.name} is due tomorrow · ${formatMoney(r.amount, currency)}")
            .setContentText("Tap to keep this $what active or deactivate it, and check the amount")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        NotificationManagerCompat.from(ctx).notify(50_000 + r.id.toInt(), n)
    }

    fun cancelReminder(ctx: Context, id: Long) = NotificationManagerCompat.from(ctx).cancel(50_000 + id.toInt())
}
