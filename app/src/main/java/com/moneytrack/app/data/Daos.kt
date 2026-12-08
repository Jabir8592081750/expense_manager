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
