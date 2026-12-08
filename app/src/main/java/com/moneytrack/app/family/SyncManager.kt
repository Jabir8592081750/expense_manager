package com.moneytrack.app.family

import android.content.Context
import com.moneytrack.app.data.AppDatabase
import com.moneytrack.app.data.RemoteSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

class SyncManager private constructor(context: Context) {
    private val app = context.applicationContext
    private val db = AppDatabase.get(app)
    val store = FamilyStore(app)
    private val lock = Mutex()

    private fun client() = SyncClient(store.serverUrl, store.token)

    /** Everything this member shares: transactions, pots and deposits. Never SMS text or login details. */
    private suspend fun buildSnapshot(me: Int): JSONObject {
        val src = db.snapshotSource()
        val cats = src.categories().associateBy { it.id }
        val tx = JSONArray()
        src.transactions().forEach { t ->
            val c = cats[t.categoryId]
            tx.put(JSONObject().apply {
                put("uid", "t${t.id}"); put("amount", t.amount); put("type", t.type.name)
                put("category", c?.name ?: "Other"); put("emoji", c?.emoji ?: "📦"); put("color", c?.color ?: 0xFF616161)
                put("note", t.note); put("date", t.date); put("method", t.paymentMethod)
            })
        }
        val pots = JSONArray()
        src.goals().forEach { g ->
            pots.put(JSONObject().apply {
                put("uid", "p${g.id}"); put("name", g.name); put("emoji", g.emoji); put("target", g.target); put("shared", g.shared)
            })
        }
        val deps = JSONArray()
        src.deposits().forEach { d ->
            deps.put(JSONObject().apply {
                put("uid", "d${d.id}"); put("potUid", "p${d.goalId}"); put("potOwner", me)
                put("amount", d.amount); put("date", d.date); put("note", d.note)
            })
        }
        db.family().allSharedDeposits().forEach { d ->
            deps.put(JSONObject().apply {
                put("uid", "s${d.id}"); put("potUid", d.potUid); put("potOwner", d.ownerMemberId)
                put("amount", d.amount); put("date", d.date); put("note", d.note)
            })
        }
        return JSONObject().apply { put("transactions", tx); put("pots", pots); put("deposits", deps) }
    }

    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    suspend fun create(serverUrl: String, name: String, householdName: String) = withContext(Dispatchers.IO) {
        store.serverUrl = serverUrl
        val r = SyncClient(serverUrl).call("create", JSONObject().put("name", name).put("householdName", householdName))
        store.saveJoin(r.getString("token"), FamilyJson.household(r))
        store.setSharing(true)
        syncOnce()
    }

    suspend fun join(serverUrl: String, name: String, code: String, share: Boolean) = withContext(Dispatchers.IO) {
        store.serverUrl = serverUrl
        val r = SyncClient(serverUrl).call("join", JSONObject().put("name", name).put("inviteCode", code))
        store.saveJoin(r.getString("token"), FamilyJson.household(r))
        store.setSharing(share)
        syncOnce()
    }

    suspend fun testServer(serverUrl: String) = withContext(Dispatchers.IO) { SyncClient(serverUrl).call("ping") }

    suspend fun setSharing(on: Boolean) {
        store.setSharing(on)
        runCatching { syncOnce() }
    }

    suspend fun newCode() = withContext(Dispatchers.IO) {
        val r = client().call("newcode")
        store.setHousehold(FamilyJson.household(r))
    }

    suspend fun leave() = withContext(Dispatchers.IO) {
        runCatching { client().call("leave") }
        store.clear()
        db.family().clearSnapshots()
        db.family().clearSharedDeposits()
    }

    /** One push + pull round. Throws SyncException on network/server errors. */
    suspend fun syncOnce() = withContext(Dispatchers.IO) {
        if (!store.joined) return@withContext
        lock.withLock {
            try {
                val c = client()
                val me = store.household.value?.me ?: 0
                if (store.sharing.value) {
                    val snap = buildSnapshot(me)
                    val hash = sha1(snap.toString())
                    if (hash != store.lastPushedHash) {
                        c.call("push", JSONObject().put("sharing", true).put("snapshot", snap))
                        store.lastPushedHash = hash
                    }
                } else if (store.lastPushedHash != "off") {
                    c.call("push", JSONObject().put("sharing", false))
                    store.lastPushedHash = "off"
                }
                val existing = db.family().allSnapshots().associateBy { it.memberId }
                val known = JSONObject().apply { existing.values.forEach { put(it.memberId.toString(), it.version) } }
                val r = c.call("pull", JSONObject().put("known", known))
                val h = FamilyJson.household(r)
                store.setHousehold(h)
                val snaps = r.optJSONArray("snapshots") ?: JSONArray()
                for (i in 0 until snaps.length()) {
                    val s = snaps.getJSONObject(i)
                    val id = s.getInt("memberId")
                    val name = h.members.firstOrNull { it.id == id }?.name ?: "Member"
                    db.family().putSnapshot(RemoteSnapshot(id, name, s.getInt("version"), s.optJSONObject("data")?.toString() ?: "{}"))
                }
                // Drop data from people who stopped sharing or left.
                val keep = h.others.filter { it.sharing && it.version > 0 }.map { it.id }
                db.family().deleteSnapshotsExcept(if (keep.isEmpty()) listOf(-1) else keep)
            } catch (e: SyncException) {
                if (e.code == 401) {
                    store.clear()
                    db.family().clearSnapshots()
                }
                throw e
            }
        }
    }

    companion object {
        @Volatile private var instance: SyncManager? = null
        fun get(context: Context): SyncManager = instance ?: synchronized(this) {
            instance ?: SyncManager(context).also { instance = it }
        }
    }
}
