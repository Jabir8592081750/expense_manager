package com.moneytrack.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY type, name")
    fun observeAll(): Flow<List<Category>>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(items: List<Category>)

    @Upsert
    suspend fun upsert(item: Category): Long

    @Delete
    suspend fun delete(item: Category)
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<Transaction>>

    @Upsert
    suspend fun upsert(item: Transaction): Long

    @Delete
    suspend fun delete(item: Transaction)

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId")
    suspend fun countForCategory(categoryId: Long): Int
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets")
    fun observeAll(): Flow<List<Budget>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(item: Budget)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun deleteForCategory(categoryId: Long)
}

@Dao
interface PaymentMethodDao {
    @Query("SELECT * FROM payment_methods ORDER BY isCredit DESC, label")
    fun observeAll(): Flow<List<PaymentMethod>>

    @Query("SELECT COUNT(*) FROM payment_methods")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(items: List<PaymentMethod>)

    @Upsert
    suspend fun upsert(item: PaymentMethod): Long

    @Delete
    suspend fun delete(item: PaymentMethod)
}

@Dao
interface CardBudgetDao {
    @Query("SELECT * FROM card_budgets")
    fun observeAll(): Flow<List<CardBudget>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(item: CardBudget)

    @Query("DELETE FROM card_budgets WHERE methodId = :methodId")
    suspend fun deleteForMethod(methodId: Long)
}

@Dao
interface SavingsDao {
    @Query("SELECT * FROM goals ORDER BY createdAt")
    fun observeGoals(): Flow<List<SavingsGoal>>

    @Query("SELECT * FROM deposits ORDER BY date DESC, id DESC")
    fun observeDeposits(): Flow<List<SavingsDeposit>>

    @Upsert
    suspend fun upsertGoal(item: SavingsGoal): Long

    @Delete
    suspend fun deleteGoal(item: SavingsGoal)

    @Query("DELETE FROM deposits WHERE goalId = :goalId")
    suspend fun deleteDepositsForGoal(goalId: Long)

    @Insert
    suspend fun insertDeposit(item: SavingsDeposit)

    @Delete
    suspend fun deleteDeposit(item: SavingsDeposit)
}

@Dao
interface PendingSmsDao {
    @Query("SELECT * FROM pending_sms WHERE status = 'PENDING' ORDER BY date DESC")
    fun observePending(): Flow<List<PendingSms>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: PendingSms): Long

    @Query("UPDATE pending_sms SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)

    @Query("UPDATE pending_sms SET status = 'IGNORED' WHERE status = 'PENDING'")
    suspend fun ignoreAll()
}

@Dao
interface FamilyDao {
    @Query("SELECT * FROM shared_deposits ORDER BY date DESC, id DESC")
    fun observeSharedDeposits(): Flow<List<SharedDeposit>>

    @Insert
    suspend fun insertSharedDeposit(d: SharedDeposit)

    @Delete
    suspend fun deleteSharedDeposit(d: SharedDeposit)

    @Query("SELECT * FROM shared_deposits")
    suspend fun allSharedDeposits(): List<SharedDeposit>

    @Query("SELECT * FROM remote_snapshots ORDER BY name")
    fun observeSnapshots(): Flow<List<RemoteSnapshot>>

    @Query("SELECT * FROM remote_snapshots")
    suspend fun allSnapshots(): List<RemoteSnapshot>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSnapshot(s: RemoteSnapshot)

    @Query("DELETE FROM remote_snapshots WHERE memberId NOT IN (:keep)")
    suspend fun deleteSnapshotsExcept(keep: List<Int>)

    @Query("DELETE FROM remote_snapshots")
    suspend fun clearSnapshots()

    @Query("DELETE FROM shared_deposits")
    suspend fun clearSharedDeposits()
}

@Dao
interface SnapshotSourceDao {
    @Query("SELECT * FROM transactions")
    suspend fun transactions(): List<Transaction>

    @Query("SELECT * FROM categories")
    suspend fun categories(): List<Category>

    @Query("SELECT * FROM goals")
    suspend fun goals(): List<SavingsGoal>

    @Query("SELECT * FROM deposits")
    suspend fun deposits(): List<SavingsDeposit>

    @Query("SELECT * FROM budgets")
    suspend fun budgets(): List<Budget>

    @Query("SELECT * FROM payment_methods")
    suspend fun paymentMethods(): List<PaymentMethod>

    @Query("SELECT * FROM card_budgets")
    suspend fun cardBudgets(): List<CardBudget>

    // ---- Restore: replace all local data with a pulled snapshot (run in a transaction) ----
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCategories(items: List<Category>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTransactions(items: List<Transaction>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putBudgets(items: List<Budget>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putPaymentMethods(items: List<PaymentMethod>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCardBudgets(items: List<CardBudget>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putGoals(items: List<SavingsGoal>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putDeposits(items: List<SavingsDeposit>)

    @Query("DELETE FROM transactions") suspend fun clearTransactions()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM payment_methods") suspend fun clearPaymentMethods()
    @Query("DELETE FROM card_budgets") suspend fun clearCardBudgets()
    @Query("DELETE FROM goals") suspend fun clearGoals()
    @Query("DELETE FROM deposits") suspend fun clearDeposits()
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring_payments ORDER BY nextDate, name")
    fun observeAll(): Flow<List<RecurringPayment>>

    @Query("SELECT * FROM recurring_payments")
    suspend fun all(): List<RecurringPayment>

    @Query("SELECT * FROM recurring_payments WHERE id = :id")
    suspend fun get(id: Long): RecurringPayment?

    @Upsert
    suspend fun upsert(item: RecurringPayment): Long

    @Delete
    suspend fun delete(item: RecurringPayment)

    @Query("SELECT * FROM recurring_runs ORDER BY paidAt DESC, id DESC")
    fun observeRuns(): Flow<List<RecurringRun>>

    @Insert
    suspend fun insertRun(run: RecurringRun): Long

    @Query("UPDATE recurring_runs SET undone = :undone WHERE id = :id")
    suspend fun setRunUndone(id: Long, undone: Boolean)

    @Query("SELECT * FROM recurring_runs WHERE transactionId = :txId LIMIT 1")
    suspend fun runForTransaction(txId: Long): RecurringRun?
}

/** Low-level helpers used by undo and the Savings-category link. */
@Dao
interface LedgerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTransaction(t: Transaction): Long

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun transaction(id: Long): Transaction?

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransaction(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDeposit(d: SavingsDeposit): Long

    @Query("SELECT * FROM deposits WHERE id = :id")
    suspend fun deposit(id: Long): SavingsDeposit?

    @Query("DELETE FROM deposits WHERE id = :id")
    suspend fun deleteDeposit(id: Long)

    @Query("SELECT * FROM categories WHERE name = :name AND type = :type LIMIT 1")
    suspend fun categoryByName(name: String, type: String): Category?

    @Insert
    suspend fun insertCategory(c: Category): Long
}
