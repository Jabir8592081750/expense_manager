package com.moneytrack.app.account

import androidx.room.withTransaction
import com.moneytrack.app.data.AppDatabase
import com.moneytrack.app.data.Budget
import com.moneytrack.app.data.CardBudget
import com.moneytrack.app.data.Category
import com.moneytrack.app.data.PayType
import com.moneytrack.app.data.PaymentMethod
import com.moneytrack.app.data.SavingsDeposit
import com.moneytrack.app.data.SavingsGoal
import com.moneytrack.app.data.Transaction
import com.moneytrack.app.data.TxType
import org.json.JSONArray
import org.json.JSONObject

/** Serializes the whole local dataset to/from JSON for account backup and restore. */
object SnapshotCodec {

    suspend fun export(db: AppDatabase): JSONObject {
        val d = db.snapshotSource()
        return JSONObject().apply {
            put("categories", arr(d.categories()) { c ->
                obj("id" to c.id, "name" to c.name, "emoji" to c.emoji, "color" to c.color, "type" to c.type.name)
            })
            put("transactions", arr(d.transactions()) { t ->
                obj("id" to t.id, "amount" to t.amount, "type" to t.type.name, "categoryId" to t.categoryId,
                    "note" to t.note, "date" to t.date, "paymentMethod" to t.paymentMethod)
            })
            put("budgets", arr(d.budgets()) { b -> obj("id" to b.id, "categoryId" to b.categoryId, "monthlyLimit" to b.monthlyLimit) })
            put("paymentMethods", arr(d.paymentMethods()) { m ->
                obj("id" to m.id, "label" to m.label, "type" to m.type.name, "last4" to m.last4, "color" to m.color, "isCredit" to m.isCredit)
            })
            put("cardBudgets", arr(d.cardBudgets()) { c -> obj("id" to c.id, "methodId" to c.methodId, "monthlyLimit" to c.monthlyLimit) })
            put("goals", arr(d.goals()) { g ->
                obj("id" to g.id, "name" to g.name, "emoji" to g.emoji, "target" to g.target,
                    "deadline" to (g.deadline ?: JSONObject.NULL), "createdAt" to g.createdAt, "shared" to g.shared)
            })
            put("deposits", arr(d.deposits()) { dep ->
                obj("id" to dep.id, "goalId" to dep.goalId, "amount" to dep.amount, "date" to dep.date, "note" to dep.note)
            })
        }
    }

    /** Replaces all local data with the snapshot, atomically. */
    suspend fun restore(db: AppDatabase, snap: JSONObject) {
        val d = db.snapshotSource()
        val categories = list(snap, "categories") { o ->
            Category(o.optLong("id"), o.optString("name"), o.optString("emoji", "🏷️"), o.optLong("color", 0xFF616161), txType(o.optString("type")))
        }
        val transactions = list(snap, "transactions") { o ->
            Transaction(o.optLong("id"), o.optDouble("amount", 0.0), txType(o.optString("type")), o.optLong("categoryId"),
                o.optString("note"), o.optLong("date"), o.optString("paymentMethod", "Card"))
        }
        val budgets = list(snap, "budgets") { o -> Budget(o.optLong("id"), o.optLong("categoryId"), o.optDouble("monthlyLimit", 0.0)) }
        val methods = list(snap, "paymentMethods") { o ->
            PaymentMethod(o.optLong("id"), o.optString("label"), payType(o.optString("type")), o.optString("last4"), o.optLong("color", 0xFF1565C0), o.optBoolean("isCredit"))
        }
        val cardBudgets = list(snap, "cardBudgets") { o -> CardBudget(o.optLong("id"), o.optLong("methodId"), o.optDouble("monthlyLimit", 0.0)) }
        val goals = list(snap, "goals") { o ->
            SavingsGoal(o.optLong("id"), o.optString("name"), o.optString("emoji", "🎯"), o.optDouble("target", 0.0),
                if (o.isNull("deadline")) null else o.optLong("deadline"), o.optLong("createdAt", System.currentTimeMillis()), o.optBoolean("shared"))
        }
        val deposits = list(snap, "deposits") { o ->
            SavingsDeposit(o.optLong("id"), o.optLong("goalId"), o.optDouble("amount", 0.0), o.optLong("date"), o.optString("note"))
        }
        db.withTransaction {
            d.clearDeposits(); d.clearGoals(); d.clearCardBudgets(); d.clearPaymentMethods(); d.clearBudgets(); d.clearTransactions(); d.clearCategories()
            d.putCategories(categories); d.putPaymentMethods(methods); d.putTransactions(transactions)
            d.putBudgets(budgets); d.putCardBudgets(cardBudgets); d.putGoals(goals); d.putDeposits(deposits)
        }
    }

    private fun txType(s: String) = runCatching { TxType.valueOf(s) }.getOrDefault(TxType.EXPENSE)
    private fun payType(s: String) = runCatching { PayType.valueOf(s) }.getOrDefault(PayType.CARD)

    private fun <T> arr(items: List<T>, map: (T) -> JSONObject) = JSONArray().apply { items.forEach { put(map(it)) } }
    private fun obj(vararg pairs: Pair<String, Any?>) = JSONObject().apply { pairs.forEach { (k, v) -> put(k, v) } }
    private fun <T> list(snap: JSONObject, key: String, map: (JSONObject) -> T): List<T> {
        val a = snap.optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).map { map(a.getJSONObject(it)) }
    }
}
