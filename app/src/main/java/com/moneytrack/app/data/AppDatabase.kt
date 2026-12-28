package com.moneytrack.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Category::class, Transaction::class, Budget::class, SavingsGoal::class, SavingsDeposit::class,
        PendingSms::class, SharedDeposit::class, RemoteSnapshot::class, PaymentMethod::class, CardBudget::class,
        RecurringPayment::class, RecurringRun::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categories(): CategoryDao
    abstract fun transactions(): TransactionDao
    abstract fun budgets(): BudgetDao
    abstract fun paymentMethods(): PaymentMethodDao
    abstract fun cardBudgets(): CardBudgetDao
    abstract fun savings(): SavingsDao
    abstract fun pendingSms(): PendingSmsDao
    abstract fun family(): FamilyDao
    abstract fun snapshotSource(): SnapshotSourceDao
    abstract fun recurring(): RecurringDao
    abstract fun ledger(): LedgerDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE goals ADD COLUMN shared INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS shared_deposits (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, ownerMemberId INTEGER NOT NULL, potUid TEXT NOT NULL, " +
                        "amount REAL NOT NULL, date INTEGER NOT NULL, note TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS remote_snapshots (" +
                        "memberId INTEGER PRIMARY KEY NOT NULL, name TEXT NOT NULL, version INTEGER NOT NULL, json TEXT NOT NULL)",
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS payment_methods (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, label TEXT NOT NULL, type TEXT NOT NULL, " +
                        "last4 TEXT NOT NULL, color INTEGER NOT NULL, isCredit INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS card_budgets (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, methodId INTEGER NOT NULL, monthlyLimit REAL NOT NULL)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_card_budgets_methodId ON card_budgets(methodId)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN linkedDepositId INTEGER")
                db.execSQL("ALTER TABLE transactions ADD COLUMN recurringId INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS recurring_payments (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, kind TEXT NOT NULL, name TEXT NOT NULL, amount REAL NOT NULL, " +
                        "categoryId INTEGER NOT NULL, paymentMethod TEXT NOT NULL, nextDate INTEGER NOT NULL, cycle TEXT NOT NULL, " +
                        "active INTEGER NOT NULL, note TEXT NOT NULL, remindedFor INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS recurring_runs (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, recurringId INTEGER NOT NULL, transactionId INTEGER NOT NULL, " +
                        "dueDay INTEGER NOT NULL, amount REAL NOT NULL, paidAt INTEGER NOT NULL, undone INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_recurring_runs_recurringId ON recurring_runs(recurringId)")
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "money.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build().also { instance = it }
        }
    }
}
