package com.moneytrack.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.moneytrack.app.data.AppDatabase
import com.moneytrack.app.data.Budget
import com.moneytrack.app.data.CardBudget
import com.moneytrack.app.data.Category
import com.moneytrack.app.data.DefaultCategories
import com.moneytrack.app.data.DefaultPaymentMethods
import com.moneytrack.app.data.PaymentMethod
import com.moneytrack.app.data.PendingSms
import com.moneytrack.app.data.RecurringPayment
import com.moneytrack.app.data.RecurringRun
import com.moneytrack.app.data.SAVINGS_CATEGORY
import com.moneytrack.app.data.SUBSCRIPTIONS_CATEGORY
import com.moneytrack.app.recurring.RecurringEngine
import com.moneytrack.app.data.SharedDeposit
import com.moneytrack.app.family.AppForeground
import com.moneytrack.app.family.FamilyJson
import com.moneytrack.app.family.Household
import com.moneytrack.app.family.Member
import com.moneytrack.app.family.MemberData
import com.moneytrack.app.family.RemotePot
import com.moneytrack.app.family.RemoteTx
import com.moneytrack.app.family.SyncManager
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import com.moneytrack.app.account.AccountClient
import com.moneytrack.app.account.AccountStore
import com.moneytrack.app.account.DevicePair
import com.moneytrack.app.account.SnapshotCodec
import com.moneytrack.app.sms.SmsTracker
import com.moneytrack.app.update.AppRelease
import com.moneytrack.app.update.Updater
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

/** One payment method on the Audit tab: its optional monthly limit and spend this period. */
data class CardAuditStatus(val method: PaymentMethod, val limit: Double?, val spent: Double) {
    val fraction: Float get() = if (limit == null || limit <= 0) 0f else (spent / limit).toFloat()
    val over: Boolean get() = limit != null && spent > limit
    val remaining: Double? get() = limit?.let { it - spent }
}

data class FamilyDepositView(val memberName: String, val amount: Double, val date: Long, val note: String)

data class GoalStatus(
    val goal: SavingsGoal,
    val saved: Double,
    val deposits: List<SavingsDeposit>,
    val familyDeposits: List<FamilyDepositView> = emptyList(),
) {
    val fraction: Float get() = if (goal.target <= 0) 0f else (saved / goal.target).toFloat().coerceIn(0f, 1f)
}

data class RemotePotStatus(
    val member: Member,
    val pot: RemotePot,
    val saved: Double,
    val mine: Double,
) {
    val fraction: Float get() = if (pot.target <= 0) 0f else (saved / pot.target).toFloat().coerceIn(0f, 1f)
}

data class MemberPeriod(val name: String, val isMe: Boolean, val sharing: Boolean, val income: Double, val expense: Double)

data class FamilyState(
    val joined: Boolean = false,
    val household: Household? = null,
    val sharing: Boolean = false,
    val members: List<MemberData> = emptyList(),
    val sharedDeposits: List<SharedDeposit> = emptyList(),
    val lastSync: Long = 0L,
    val error: String? = null,
    val serverUrl: String = "",
)

data class PeriodTotal(val period: Period, val income: Double, val expense: Double)

data class UiState(
    val loaded: Boolean = false,
    val currency: String = "AED",
    val monthStartDay: Int = 1,
    val categories: List<Category> = emptyList(),
    val categoryMap: Map<Long, Category> = emptyMap(),
    val paymentMethods: List<PaymentMethod> = emptyList(),
    val cardAudit: List<CardAuditStatus> = emptyList(),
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
    val family: FamilyState = FamilyState(),
    val familyPots: List<RemotePotStatus> = emptyList(),
    val familyPeriod: List<MemberPeriod> = emptyList(),
    val familyTransactions: List<Pair<String, RemoteTx>> = emptyList(),
    val recurring: List<RecurringPayment> = emptyList(),
    val recurringRuns: List<RecurringRun> = emptyList(),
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

private data class CardData(
    val methods: List<PaymentMethod>,
    val cardBudgets: List<CardBudget>,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    val prefs = Prefs(app)
    private val periodOffset = MutableStateFlow(0)
    val sync = SyncManager.get(app)
    private val syncStatus = MutableStateFlow(0L to (null as String?))
    private val kick = Channel<Unit>(Channel.CONFLATED)

    private val familyFlow = combine(
        db.family().observeSnapshots(),
        db.family().observeSharedDeposits(),
        sync.store.household,
        sync.store.sharing,
        syncStatus,
    ) { snaps, shared, h, sharing, status ->
        val members = snaps.mapNotNull { rs ->
            val m = h?.members?.firstOrNull { it.id == rs.memberId } ?: return@mapNotNull null
            FamilyJson.memberData(m, rs.json)
        }
        FamilyState(sync.store.joined, h, sharing, members, shared, status.first, status.second, sync.store.serverUrl)
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            if (db.categories().count() == 0) db.categories().insertAll(DefaultCategories)
            if (db.paymentMethods().count() == 0) db.paymentMethods().insertAll(DefaultPaymentMethods)
            // Categories added in later versions.
            listOf(SAVINGS_CATEGORY, SUBSCRIPTIONS_CATEGORY).forEach { n ->
                if (db.ledger().categoryByName(n, TxType.EXPENSE.name) == null) {
                    DefaultCategories.firstOrNull { it.name == n }?.let { db.ledger().insertCategory(it) }
                }
            }
            RecurringEngine.run(getApplication())
        }
        // Live family sync: every 10 s while the app is on screen, and right after local changes.
        viewModelScope.launch {
            while (true) {
                if (AppForeground.visible && sync.store.joined) {
                    try {
                        sync.syncOnce()
                        syncStatus.value = System.currentTimeMillis() to null
                    } catch (e: Exception) {
                        syncStatus.value = syncStatus.value.first to (e.message ?: "Sync failed")
                    }
                }
                withTimeoutOrNull(10_000) { kick.receive() }
            }
        }
    }

    fun requestSync() { kick.trySend(Unit) }

    // ---- In-app updates (from the project's public GitHub Releases) ----
    val updateAvailable = MutableStateFlow<AppRelease?>(null)
    val updateInstalling = MutableStateFlow(false)

    fun currentVersionName(): String = Updater.currentVersionName(getApplication())

    /** Checks for a newer release. [onDone] gets a human message (used by the manual check). */
    fun checkForUpdate(onDone: (String?) -> Unit = {}) = viewModelScope.launch {
        val rel = try {
            Updater.updateAvailable(getApplication())
        } catch (e: Exception) {
            onDone(e.message ?: "Couldn't check for updates"); return@launch
        }
        updateAvailable.value = rel
        onDone(if (rel != null) "Update ${rel.versionName} is available" else "You're on the latest version")
    }

    fun installUpdate(onError: (String) -> Unit) = viewModelScope.launch {
        val rel = updateAvailable.value ?: return@launch
        updateInstalling.value = true
        val file = try { Updater.download(getApplication(), rel) } catch (e: Exception) { null }
        updateInstalling.value = false
        if (file == null) onError("Download failed. Check your connection and try again.")
        else Updater.install(getApplication(), file)
    }

    fun dismissUpdate() { updateAvailable.value = null }

    // ---- Account login + restore/backup (items 1 & 2) ----
    val accountStore = AccountStore(getApplication())

    /**
     * Signs in against the backend. On success: stores the token, then either restores this
     * account's history (if the server has a snapshot and the device has no transactions yet)
     * or backs up the local data. Reports (ok, errorMessage).
     */
    fun accountLogin(email: String, password: String, onResult: (ok: Boolean, error: String?) -> Unit) = viewModelScope.launch {
        val outcome = withContext(Dispatchers.IO) {
            try {
                val login = AccountClient().login(email.trim().lowercase(), password)
                accountStore.save(login.token, login.email)
                val authed = AccountClient(login.token)
                val localEmpty = db.snapshotSource().transactions().isEmpty()
                if (login.hasSnapshot && localEmpty) {
                    authed.pull()?.let { SnapshotCodec.restore(db, it) }
                } else {
                    authed.push(SnapshotCodec.export(db))
                }
                null
            } catch (e: Exception) {
                e.message ?: "Sign in failed"
            }
        }
        onResult(outcome == null, outcome)
    }

    /** Pushes the current local data to the account (no-op when signed out). */
    fun accountBackup() = viewModelScope.launch(Dispatchers.IO) {
        if (!accountStore.signedIn) return@launch
        runCatching { AccountClient(accountStore.token).push(SnapshotCodec.export(db)) }
    }

    fun accountLogout() = viewModelScope.launch(Dispatchers.IO) {
        if (accountStore.signedIn) AccountClient(accountStore.token).logout()
        accountStore.clear()
    }

    // --- Screen viewing: device pairing (item 8) ---

    val accountToken: String get() = accountStore.token

    private val _pairs = MutableStateFlow<List<DevicePair>>(emptyList())
    val pairs: StateFlow<List<DevicePair>> = _pairs

    fun refreshPairs() = viewModelScope.launch(Dispatchers.IO) {
        if (!accountStore.signedIn) return@launch
        runCatching { AccountClient(accountStore.token).listPairs() }
            .onSuccess { _pairs.value = it }
    }

    /** On the phone to be viewed: get a one-time code for the other phone to enter. */
    fun pairStart(label: String, onResult: (code: String?, error: String?) -> Unit) = viewModelScope.launch {
        val r = withContext(Dispatchers.IO) {
            runCatching { AccountClient(accountStore.token).pairStart(label) }
        }
        onResult(r.getOrNull(), r.exceptionOrNull()?.message)
    }

    /** On the viewing phone: redeem the code shown on the other phone. */
    fun pairClaim(code: String, label: String, onResult: (ok: Boolean, error: String?) -> Unit) = viewModelScope.launch {
        val r = withContext(Dispatchers.IO) {
            runCatching { AccountClient(accountStore.token).pairClaim(code, label) }
        }
        if (r.isSuccess) refreshPairs()
        onResult(r.isSuccess, r.exceptionOrNull()?.message)
    }

    fun unpair(roomId: String) = viewModelScope.launch(Dispatchers.IO) {
        runCatching { AccountClient(accountStore.token).unpair(roomId) }
        refreshPairs()
    }

    private val dbData = combine(
        db.categories().observeAll(),
        db.transactions().observeAll(),
        db.budgets().observeAll(),
        db.savings().observeGoals(),
        db.savings().observeDeposits(),
    ) { c, t, b, g, d -> DbData(c, t, b, g, d) }

    private val cardData = combine(
        db.paymentMethods().observeAll(),
        db.cardBudgets().observeAll(),
    ) { m, cb -> CardData(m, cb) }

    private data class Settings(val currency: String, val startDay: Int, val sms: Boolean, val theme: String, val offset: Int)

    private val settings = combine(prefs.currency, prefs.monthStartDay, prefs.smsEnabled, prefs.theme, periodOffset) { c, d, sms, t, o ->
        Settings(c, d, sms, t, o)
    }

    private val baseState = combine(dbData, cardData, db.pendingSms().observePending(), settings, familyFlow) { data, cards, pending, st, fam ->
        val base = build(data, st.currency, st.startDay, st.offset).copy(pendingSms = pending, smsEnabled = st.sms, theme = st.theme)
        withFamily(withCards(base, cards), fam)
    }

    val state: StateFlow<UiState> = combine(baseState, db.recurring().observeAll(), db.recurring().observeRuns()) { base, rec, runs ->
        base.copy(recurring = rec, recurringRuns = runs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState(theme = prefs.theme.value))

    private fun withCards(s: UiState, c: CardData): UiState {
        val limitByMethod = c.cardBudgets.associate { it.methodId to it.monthlyLimit }
        val spentByDisplay = s.periodTransactions
            .filter { it.type == TxType.EXPENSE }
            .groupBy { it.paymentMethod }
            .mapValues { e -> e.value.sumOf { it.amount } }
        val audit = c.methods.map { m ->
            CardAuditStatus(m, limitByMethod[m.id], spentByDisplay[m.display] ?: 0.0)
        }.sortedWith(compareByDescending<CardAuditStatus> { it.over }.thenByDescending { it.spent })
        return s.copy(paymentMethods = c.methods, cardAudit = audit)
    }

    /** SMS review popup: open flag and the SMS to show first (from a notification tap). */
    val reviewOpen = MutableStateFlow(false)
    val reviewPreferredId = MutableStateFlow<Long?>(null)

    fun openReview(preferredId: Long? = null) {
        reviewPreferredId.value = preferredId
        reviewOpen.value = true
    }
    fun closeReview() { reviewOpen.value = false; reviewPreferredId.value = null }

    fun saveFromSms(sms: PendingSms, t: Transaction) = io {
        val id = db.ledger().putTransaction(t)
        offerUndo("Saved ${t.amount.fmt()} from SMS") {
            db.ledger().deleteTransaction(id)
            db.pendingSms().setStatus(sms.id, PendingSms.STATUS_PENDING)
        }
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

    /**
     * Turn monitoring of one SIM on or off. [allSubIds] is every active SIM, so that the first
     * change can be stored as an explicit set (before that, an unset list means "monitor all").
     */
    fun setSimMonitored(subId: Int, on: Boolean, allSubIds: List<Int>) {
        val current = prefs.monitoredSims.value
        val effective = (current ?: allSubIds.map { it.toString() }.toSet()).toMutableSet()
        if (on) effective.add(subId.toString()) else effective.remove(subId.toString())
        prefs.setMonitoredSims(effective)
    }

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

    private fun withFamily(s: UiState, f: FamilyState): UiState {
        if (!f.joined || f.household == null) return s.copy(family = f)
        val me = f.household.me
        val nameOf = f.household.members.associate { it.id to it.name }
        // All deposits anyone made, keyed by (ownerId, potUid)
        data class Dep(val by: String, val owner: Int, val potUid: String, val amount: Double, val date: Long, val note: String)
        val remoteDeps = f.members.flatMap { md -> md.deposits.map { Dep(md.member.name, it.potOwner, it.potUid, it.amount, it.date, it.note) } }
        val myShared = f.sharedDeposits.map { Dep(nameOf[me] ?: "Me", it.ownerMemberId, it.potUid, it.amount, it.date, it.note) }

        val goals = s.goals.map { g ->
            val fromOthers = remoteDeps.filter { it.owner == me && it.potUid == "p${g.goal.id}" }
            if (fromOthers.isEmpty()) g
            else g.copy(
                saved = g.saved + fromOthers.sumOf { it.amount },
                familyDeposits = fromOthers.map { FamilyDepositView(it.by, it.amount, it.date, it.note) }.sortedByDescending { it.date },
            )
        }
        val pots = f.members.flatMap { md ->
            md.pots.map { pot ->
                val all = remoteDeps.filter { it.owner == md.member.id && it.potUid == pot.uid } +
                    myShared.filter { it.owner == md.member.id && it.potUid == pot.uid }
                RemotePotStatus(md.member, pot, all.sumOf { it.amount }, myShared.filter { it.owner == md.member.id && it.potUid == pot.uid }.sumOf { it.amount })
            }
        }.sortedWith(compareByDescending<RemotePotStatus> { it.pot.shared }.thenBy { it.member.name })

        val period = s.period
        val periodRows = buildList {
            add(MemberPeriod(nameOf[me] ?: "Me", true, f.sharing, s.income, s.expense))
            f.household.others.forEach { m ->
                val md = f.members.firstOrNull { it.member.id == m.id }
                val tx = md?.transactions?.filter { period.contains(it.date) }.orEmpty()
                add(MemberPeriod(m.name, false, m.sharing && md != null,
                    tx.filter { it.type == "INCOME" }.sumOf { it.amount }, tx.filter { it.type != "INCOME" }.sumOf { it.amount }))
            }
        }
        val famTx = f.members.flatMap { md -> md.transactions.filter { period.contains(it.date) }.map { md.member.name to it } }
            .sortedByDescending { it.second.date }
        return s.copy(
            family = f,
            goals = goals,
            totalSaved = goals.sumOf { it.saved },
            familyPots = pots,
            familyPeriod = periodRows,
            familyTransactions = famTx,
        )
    }

    // ---- Family sync actions (all report errors through onDone) ----
    private fun fam(onDone: (String?) -> Unit, block: suspend () -> Unit) = viewModelScope.launch {
        val err = try { block(); syncStatus.value = System.currentTimeMillis() to null; null } catch (e: Exception) { e.message ?: "Something went wrong" }
        onDone(err)
    }
    fun familyTest(url: String, onDone: (String?) -> Unit) = fam(onDone) { sync.testServer(url) }
    fun familyCreate(url: String, name: String, household: String, onDone: (String?) -> Unit) = fam(onDone) { sync.create(url, name, household) }
    fun familyJoin(url: String, name: String, code: String, share: Boolean, onDone: (String?) -> Unit) = fam(onDone) { sync.join(url, name, code, share) }
    fun familySetSharing(on: Boolean) = viewModelScope.launch { sync.setSharing(on) }
    fun familyNewCode(onDone: (String?) -> Unit) = fam(onDone) { sync.newCode() }
    fun familyLeave(onDone: (String?) -> Unit) = fam(onDone) { sync.leave() }
    fun familySyncNow(onDone: (String?) -> Unit) = fam(onDone) { sync.syncOnce() }
    fun addToFamilyPot(p: RemotePotStatus, amount: Double, note: String) = io {
        db.family().insertSharedDeposit(SharedDeposit(ownerMemberId = p.member.id, potUid = p.pot.uid, amount = amount, date = System.currentTimeMillis(), note = note))
    }

    fun shiftPeriod(delta: Int) { periodOffset.value = (periodOffset.value + delta).coerceAtMost(0) }
    fun resetPeriod() { periodOffset.value = 0 }

    private fun io(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block(); requestSync() }

    /**
     * Saves a transaction. When [savingsGoalId] is set (expense filed under "Savings"),
     * the amount is also deposited into that pot, and the two stay linked.
     */
    fun saveTransaction(t: Transaction, savingsGoalId: Long? = null) = io {
        val led = db.ledger()
        val old = if (t.id != 0L) led.transaction(t.id) else null
        val oldDeposit = old?.linkedDepositId?.let { led.deposit(it) }
        oldDeposit?.let { led.deleteDeposit(it.id) }
        var linked: Long? = null
        if (savingsGoalId != null && t.type == TxType.EXPENSE) {
            linked = led.putDeposit(
                SavingsDeposit(goalId = savingsGoalId, amount = t.amount, date = t.date, note = t.note.ifBlank { "From expense" }),
            )
        }
        val id = led.putTransaction(t.copy(linkedDepositId = linked))
        val goalName = savingsGoalId?.let { gid -> state.value.goals.firstOrNull { it.goal.id == gid }?.goal?.name }
        val label = when {
            old == null && goalName != null -> "Added ${t.amount.fmt()} to $goalName"
            old == null -> "Saved ${t.amount.fmt()}"
            else -> "Updated ${t.amount.fmt()}"
        }
        offerUndo(label) {
            linked?.let { led.deleteDeposit(it) }
            if (old == null) led.deleteTransaction(id)
            else {
                oldDeposit?.let { led.putDeposit(it) }
                led.putTransaction(old)
            }
        }
    }

    fun deleteTransaction(t: Transaction) = io {
        val led = db.ledger()
        val current = led.transaction(t.id) ?: t
        val dep = current.linkedDepositId?.let { led.deposit(it) }
        dep?.let { led.deleteDeposit(it.id) }
        led.deleteTransaction(current.id)
        val run = db.recurring().runForTransaction(current.id)
        run?.let { db.recurring().setRunUndone(it.id, true) }
        offerUndo("Deleted ${current.amount.fmt()}") {
            dep?.let { led.putDeposit(it) }
            led.putTransaction(current)
            run?.let { db.recurring().setRunUndone(it.id, false) }
        }
    }

    // ---- Undo (any payment) ----
    data class UndoAction(val id: Long, val label: String, val revert: suspend () -> Unit)
    private val _undo = MutableStateFlow<UndoAction?>(null)
    val undo: StateFlow<UndoAction?> = _undo

    private fun offerUndo(label: String, revert: suspend () -> Unit) {
        _undo.value = UndoAction(System.nanoTime(), label, revert)
    }
    fun performUndo(a: UndoAction) {
        if (_undo.value?.id == a.id) _undo.value = null
        viewModelScope.launch(Dispatchers.IO) { a.revert(); requestSync() }
    }
    fun dismissUndo(a: UndoAction) { if (_undo.value?.id == a.id) _undo.value = null }

    private fun Double.fmt() = com.moneytrack.app.util.formatMoney(this, state.value.currency)

    // ---- Subscriptions and scheduled payments ----
    fun saveRecurring(r: RecurringPayment) = io {
        val today = LocalDate.now()
        val fixed = if (r.active && r.nextDate < today.toEpochDay()) RecurringEngine.rollForward(r, today) else r
        val old = if (r.id != 0L) db.recurring().get(r.id) else null
        val keepReminder = old != null && old.nextDate == fixed.nextDate
        val id = db.recurring().upsert(fixed.copy(remindedFor = if (keepReminder) old!!.remindedFor else 0))
        RecurringEngine.run(getApplication())
        offerUndo(if (old == null) "Added ${r.name}" else "Updated ${r.name}") {
            if (old == null) db.recurring().get(if (r.id != 0L) r.id else id)?.let { db.recurring().delete(it) }
            else db.recurring().upsert(old)
        }
    }

    fun setRecurringActive(r: RecurringPayment, active: Boolean, method: String? = null, amount: Double? = null) = io {
        val old = db.recurring().get(r.id) ?: r
        var upd = old.copy(active = active, paymentMethod = method ?: old.paymentMethod, amount = amount ?: old.amount)
        if (active) upd = RecurringEngine.rollForward(upd)
        db.recurring().upsert(upd)
        RecurringEngine.cancelReminder(getApplication(), r.id)
        offerUndo(if (active) "${r.name} is active" else "${r.name} deactivated") { db.recurring().upsert(old) }
    }

    fun deleteRecurring(r: RecurringPayment) = io {
        db.recurring().delete(r)
        offerUndo("Deleted ${r.name}") { db.recurring().upsert(r) }
    }

    /** Reverses one automatic payment from the payment history. */
    fun undoRun(run: RecurringRun) = io {
        val tx = db.ledger().transaction(run.transactionId)
        db.ledger().deleteTransaction(run.transactionId)
        db.recurring().setRunUndone(run.id, true)
        offerUndo("Payment reversed") {
            tx?.let { db.ledger().putTransaction(it) }
            db.recurring().setRunUndone(run.id, false)
        }
    }

    /** Reminder popup opened from the "due tomorrow" notification. */
    val reminderFor = MutableStateFlow<Long?>(null)
    fun openReminder(id: Long) { reminderFor.value = id }
    fun closeReminder() { reminderFor.value = null }

    fun runRecurringNow() = viewModelScope.launch(Dispatchers.IO) { RecurringEngine.run(getApplication()) }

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

    fun savePaymentMethod(m: PaymentMethod) = io { db.paymentMethods().upsert(m) }
    fun deletePaymentMethod(m: PaymentMethod) = io {
        db.cardBudgets().deleteForMethod(m.id)
        db.paymentMethods().delete(m)
    }
    fun setCardBudget(methodId: Long, limit: Double) = io {
        db.cardBudgets().deleteForMethod(methodId)
        db.cardBudgets().put(CardBudget(methodId = methodId, monthlyLimit = limit))
    }
    fun removeCardBudget(methodId: Long) = io { db.cardBudgets().deleteForMethod(methodId) }

    fun saveGoal(g: SavingsGoal) = io { db.savings().upsertGoal(g) }
    fun deleteGoal(g: SavingsGoal) = io {
        db.savings().deleteDepositsForGoal(g.id)
        db.savings().deleteGoal(g)
    }
    fun addDeposit(d: SavingsDeposit) = io {
        val id = db.ledger().putDeposit(d)
        offerUndo(if (d.amount >= 0) "Added ${d.amount.fmt()} to savings" else "Withdrew ${(-d.amount).fmt()}") { db.ledger().deleteDeposit(id) }
    }
    fun deleteDeposit(d: SavingsDeposit) = io {
        db.savings().deleteDeposit(d)
        offerUndo("Deleted savings entry") { db.ledger().putDeposit(d) }
    }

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
