package com.moneytrack.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.moneytrack.app.data.AppDatabase
import com.moneytrack.app.data.Budget
import com.moneytrack.app.data.Category
import com.moneytrack.app.data.DefaultCategories
import com.moneytrack.app.data.PendingSms
import com.moneytrack.app.sms.SmsTracker
import com.moneytrack.app.data.Prefs
import com.moneytrack.app.data.SavingsDeposit
import com.moneytrack.app.data.SavingsGoal
import com.moneytrack.app.data.Transaction
import com.moneytrack.app.data.TxType
import com.moneytrack.app.util.CsvExporter
import com.moneytrack.app.util.Period
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class CategoryTotal(val category: Category, val total: Double)

data class BudgetStatus(val category: Category, val limit: Double, val spent: Double) {
    val fraction: Float get() = if (limit <= 0) 0f else (spent / limit).toFloat()
    val remaining: Double get() = limit - spent
}

data class GoalStatus(val goal: SavingsGoal, val saved: Double, val deposits: List<SavingsDeposit>) {
    val fraction: Float get() = if (goal.target <= 0) 0f else (saved / goal.target).toFloat().coerceIn(0f, 1f)
}

data class PeriodTotal(val period: Period, val income: Double, val expense: Double)

data class UiState(
    val loaded: Boolean = false,
    val currency: String = "AED",
    val monthStartDay: Int = 1,
    val categories: List<Category> = emptyList(),
    val categoryMap: Map<Long, Category> = emptyMap(),
    val allTransactions: List<Transaction> = emptyList(),
    val periodOffset: Int = 0,
    val period: Period = Period.forOffset(LocalDate.now(), 1, 0),
    val periodTransactions: List<Transaction> = emptyList(),
    val income: Double = 0.0,
    val expense: Double = 0.0,
    val byCategory: List<CategoryTotal> = emptyList(),
    val budgets: List<BudgetStatus> = emptyList(),
    val totalBudget: Double = 0.0,
    val goals: List<GoalStatus> = emptyList(),
    val totalSaved: Double = 0.0,
    val trend: List<PeriodTotal> = emptyList(),
    val allDeposits: List<SavingsDeposit> = emptyList(),
    val pendingSms: List<PendingSms> = emptyList(),
    val smsEnabled: Boolean = false,
    val theme: String = "dark",
) {
    val balance: Double get() = income - expense
    val expenseCategories: List<Category> get() = categories.filter { it.type == TxType.EXPENSE }
    val incomeCategories: List<Category> get() = categories.filter { it.type == TxType.INCOME }
}

private data class DbData(
    val categories: List<Category>,
    val transactions: List<Transaction>,
    val budgets: List<Budget>,
    val goals: List<SavingsGoal>,
    val deposits: List<SavingsDeposit>,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    val prefs = Prefs(app)
    private val periodOffset = MutableStateFlow(0)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (db.categories().count() == 0) db.categories().insertAll(DefaultCategories)
        }
    }

    private val dbData = combine(
        db.categories().observeAll(),
        db.transactions().observeAll(),
        db.budgets().observeAll(),
        db.savings().observeGoals(),
        db.savings().observeDeposits(),
    ) { c, t, b, g, d -> DbData(c, t, b, g, d) }

    private data class Settings(val currency: String, val startDay: Int, val sms: Boolean, val theme: String, val offset: Int)

    private val settings = combine(prefs.currency, prefs.monthStartDay, prefs.smsEnabled, prefs.theme, periodOffset) { c, d, sms, t, o ->
        Settings(c, d, sms, t, o)
    }

    val state: StateFlow<UiState> = combine(dbData, db.pendingSms().observePending(), settings) { data, pending, st ->
        build(data, st.currency, st.startDay, st.offset).copy(pendingSms = pending, smsEnabled = st.sms, theme = st.theme)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState(theme = prefs.theme.value))

    /** SMS review popup: open flag and the SMS to show first (from a notification tap). */
    val reviewOpen = MutableStateFlow(false)
    val reviewPreferredId = MutableStateFlow<Long?>(null)

    fun openReview(preferredId: Long? = null) {
        reviewPreferredId.value = preferredId
        reviewOpen.value = true
    }
    fun closeReview() { reviewOpen.value = false; reviewPreferredId.value = null }

    fun saveFromSms(sms: PendingSms, t: Transaction) = io {
        db.transactions().upsert(t)
        db.pendingSms().setStatus(sms.id, PendingSms.STATUS_DONE)
        SmsTracker.cancel(getApplication(), sms.id)
        if (reviewPreferredId.value == sms.id) reviewPreferredId.value = null
    }

    fun ignoreSms(sms: PendingSms) = io {
        db.pendingSms().setStatus(sms.id, PendingSms.STATUS_IGNORED)
        SmsTracker.cancel(getApplication(), sms.id)
        if (reviewPreferredId.value == sms.id) reviewPreferredId.value = null
    }

    fun ignoreAllSms() = io { db.pendingSms().ignoreAll() }

    fun scanInbox(days: Int, onDone: (Int) -> Unit) = viewModelScope.launch {
        val n = withContext(Dispatchers.IO) { SmsTracker.scanInbox(getApplication(), days) }
        onDone(n)
    }

    private fun build(d: DbData, currency: String, startDay: Int, offset: Int): UiState {
        val today = LocalDate.now()
        val period = Period.forOffset(today, startDay, offset)
        val catMap = d.categories.associateBy { it.id }
        val inPeriod = d.transactions.filter { period.contains(it.date) }
        val expenses = inPeriod.filter { it.type == TxType.EXPENSE }
        val income = inPeriod.filter { it.type == TxType.INCOME }.sumOf { it.amount }
        val expense = expenses.sumOf { it.amount }
        val spentByCat = expenses.groupBy { it.categoryId }.mapValues { e -> e.value.sumOf { it.amount } }
        val byCategory = spentByCat.mapNotNull { (id, total) -> catMap[id]?.let { CategoryTotal(it, total) } }
            .sortedByDescending { it.total }
        val budgets = d.budgets.mapNotNull { b ->
            catMap[b.categoryId]?.let { BudgetStatus(it, b.monthlyLimit, spentByCat[b.categoryId] ?: 0.0) }
        }.sortedByDescending { it.fraction }
        val depositsByGoal = d.deposits.groupBy { it.goalId }
        val goals = d.goals.map { g ->
            val deps = depositsByGoal[g.id].orEmpty()
            GoalStatus(g, deps.sumOf { it.amount }, deps)
        }
        val trend = (-5..0).map { o ->
            val p = Period.forOffset(today, startDay, offset + o)
            val tx = d.transactions.filter { p.contains(it.date) }
            PeriodTotal(
                p,
                tx.filter { it.type == TxType.INCOME }.sumOf { it.amount },
                tx.filter { it.type == TxType.EXPENSE }.sumOf { it.amount },
            )
        }
        return UiState(
            loaded = true,
            currency = currency,
            monthStartDay = startDay,
            categories = d.categories,
            categoryMap = catMap,
            allTransactions = d.transactions,
            periodOffset = offset,
            period = period,
            periodTransactions = inPeriod,
            income = income,
            expense = expense,
            byCategory = byCategory,
            budgets = budgets,
            totalBudget = budgets.sumOf { it.limit },
            goals = goals,
            totalSaved = goals.sumOf { it.saved },
            trend = trend,
            allDeposits = d.deposits,
        )
    }

    fun shiftPeriod(delta: Int) { periodOffset.value = (periodOffset.value + delta).coerceAtMost(0) }
    fun resetPeriod() { periodOffset.value = 0 }

    private fun io(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block() }

    fun saveTransaction(t: Transaction) = io { db.transactions().upsert(t) }
    fun deleteTransaction(t: Transaction) = io { db.transactions().delete(t) }

    fun saveCategory(c: Category) = io { db.categories().upsert(c) }

    /** Deletes a category only if no transactions use it. Returns false via callback otherwise. */
    fun deleteCategory(c: Category, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            if (db.transactions().countForCategory(c.id) > 0) false
            else {
                db.budgets().deleteForCategory(c.id)
                db.categories().delete(c)
                true
            }
        }
        onResult(ok)
    }

    fun setBudget(categoryId: Long, limit: Double) = io {
        db.budgets().deleteForCategory(categoryId)
        db.budgets().put(Budget(categoryId = categoryId, monthlyLimit = limit))
    }
    fun removeBudget(categoryId: Long) = io { db.budgets().deleteForCategory(categoryId) }

    fun saveGoal(g: SavingsGoal) = io { db.savings().upsertGoal(g) }
    fun deleteGoal(g: SavingsGoal) = io {
        db.savings().deleteDepositsForGoal(g.id)
        db.savings().deleteGoal(g)
    }
    fun addDeposit(d: SavingsDeposit) = io { db.savings().insertDeposit(d) }
    fun deleteDeposit(d: SavingsDeposit) = io { db.savings().deleteDeposit(d) }

    fun exportCsv(uri: Uri, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val s = state.value
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                CsvExporter.write(getApplication(), uri, s.currency, s.allTransactions, s.categoryMap, s.goals.map { it.goal }, s.allDeposits)
            }.isSuccess
        }
        onDone(ok)
    }
}
