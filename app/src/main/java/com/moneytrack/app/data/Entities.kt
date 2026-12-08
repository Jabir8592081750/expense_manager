package com.moneytrack.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TxType { EXPENSE, INCOME }

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
    val color: Long,
    val type: TxType = TxType.EXPENSE,
)

@Entity(tableName = "transactions", indices = [Index("date"), Index("categoryId")])
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val type: TxType,
    val categoryId: Long,
    val note: String = "",
    val date: Long,
    val paymentMethod: String = "Card",
)

/** A monthly spending limit for one expense category. Applies to every month. */
@Entity(tableName = "budgets", indices = [Index(value = ["categoryId"], unique = true)])
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long,
    val monthlyLimit: Double,
)

@Entity(tableName = "goals")
data class SavingsGoal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
    val target: Double,
    val deadline: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** Shared pots accept deposits from other household members. */
    @androidx.room.ColumnInfo(defaultValue = "0") val shared: Boolean = false,
)

@Entity(tableName = "deposits", indices = [Index("goalId")])
data class SavingsDeposit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val amount: Double, // negative = withdrawal
    val date: Long,
    val note: String = "",
)

val DefaultCategories = listOf(
    Category(name = "Food & Dining", emoji = "🍽️", color = 0xFFEF6C00),
    Category(name = "Groceries", emoji = "🛒", color = 0xFF2E7D32),
    Category(name = "Transport", emoji = "🚗", color = 0xFF1565C0),
    Category(name = "Fuel", emoji = "⛽", color = 0xFF5D4037),
    Category(name = "Rent", emoji = "🏠", color = 0xFF6A1B9A),
    Category(name = "Utilities (DEWA)", emoji = "💡", color = 0xFFF9A825),
    Category(name = "Mobile & Internet", emoji = "📱", color = 0xFF00838F),
    Category(name = "Shopping", emoji = "🛍️", color = 0xFFC2185B),
    Category(name = "Health", emoji = "💊", color = 0xFFD32F2F),
    Category(name = "Entertainment", emoji = "🎬", color = 0xFF7B1FA2),
    Category(name = "Education", emoji = "📚", color = 0xFF283593),
    Category(name = "Family / Remittance", emoji = "👨‍👩‍👧", color = 0xFF00695C),
    Category(name = "Travel", emoji = "✈️", color = 0xFF0277BD),
    Category(name = "Other", emoji = "📦", color = 0xFF616161),
    Category(name = "Salary", emoji = "💼", color = 0xFF2E7D32, type = TxType.INCOME),
    Category(name = "Bonus", emoji = "🎁", color = 0xFF558B2F, type = TxType.INCOME),
    Category(name = "Side Income", emoji = "💸", color = 0xFF00897B, type = TxType.INCOME),
    Category(name = "Other Income", emoji = "💰", color = 0xFF689F38, type = TxType.INCOME),
)

/** A bank SMS detected by the app, waiting for the user to categorize it. */
@Entity(tableName = "pending_sms", indices = [Index(value = ["smsHash"], unique = true)])
data class PendingSms(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val smsHash: String,
    val sender: String,
    val body: String,
    val amount: Double,
    val currency: String,
    val isCredit: Boolean,
    val merchant: String,
    val method: String,
    val account: String,
    val date: Long,
    val status: String = STATUS_PENDING,
) {
    companion object {
        const val STATUS_PENDING = "PENDING"
        const val STATUS_DONE = "DONE"
        const val STATUS_IGNORED = "IGNORED"
    }
}

/** Money I put into a pot owned by another household member. */
@Entity(tableName = "shared_deposits")
data class SharedDeposit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerMemberId: Int,
    val potUid: String,
    val amount: Double,
    val date: Long,
    val note: String = "",
)

/** Latest snapshot received from another household member (raw JSON). */
@Entity(tableName = "remote_snapshots")
data class RemoteSnapshot(
    @PrimaryKey val memberId: Int,
    val name: String,
    val version: Int,
    val json: String,
)
