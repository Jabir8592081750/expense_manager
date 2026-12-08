package com.moneytrack.app.util

import android.content.Context
import android.net.Uri
import com.moneytrack.app.data.Category
import com.moneytrack.app.data.SavingsDeposit
import com.moneytrack.app.data.SavingsGoal
import com.moneytrack.app.data.Transaction
import java.time.format.DateTimeFormatter

object CsvExporter {
    private val iso = DateTimeFormatter.ISO_LOCAL_DATE

    private fun esc(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun write(
        context: Context,
        uri: Uri,
        currency: String,
        transactions: List<Transaction>,
        categories: Map<Long, Category>,
        goals: List<SavingsGoal>,
        deposits: List<SavingsDeposit>,
    ) {
        val sb = StringBuilder()
        sb.append("Date,Type,Category,Amount ($currency),Payment Method,Note\n")
        transactions.sortedBy { it.date }.forEach { t ->
            sb.append(t.date.toLocalDate().format(iso)).append(',')
                .append(t.type.name.lowercase().replaceFirstChar { it.uppercase() }).append(',')
                .append(esc(categories[t.categoryId]?.name ?: "Unknown")).append(',')
                .append(String.format(java.util.Locale.US, "%.2f", t.amount)).append(',')
                .append(esc(t.paymentMethod)).append(',')
                .append(esc(t.note)).append('\n')
        }
        if (deposits.isNotEmpty()) {
            val goalNames = goals.associate { it.id to it.name }
            sb.append("\nSavings\nDate,Goal,Amount ($currency),Note\n")
            deposits.sortedBy { it.date }.forEach { d ->
                sb.append(d.date.toLocalDate().format(iso)).append(',')
                    .append(esc(goalNames[d.goalId] ?: "Unknown")).append(',')
                    .append(String.format(java.util.Locale.US, "%.2f", d.amount)).append(',')
                    .append(esc(d.note)).append('\n')
            }
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())) // BOM so Excel reads UTF-8
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
        } ?: error("Could not open file")
    }
}
