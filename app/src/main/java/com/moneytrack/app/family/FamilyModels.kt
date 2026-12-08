package com.moneytrack.app.family

import org.json.JSONArray
import org.json.JSONObject

data class Member(val id: Int, val name: String, val sharing: Boolean, val lastSeen: Long, val version: Int)

data class Household(
    val id: Int,
    val name: String,
    val inviteCode: String,
    val me: Int,
    val members: List<Member>,
) {
    val others: List<Member> get() = members.filter { it.id != me }
}

data class RemoteTx(
    val uid: String, val amount: Double, val type: String, val category: String, val emoji: String,
    val color: Long, val note: String, val date: Long, val method: String,
)

data class RemotePot(val uid: String, val name: String, val emoji: String, val target: Double, val shared: Boolean)

/** potOwner = member id that owns the pot the money went into. */
data class RemoteDeposit(val uid: String, val potUid: String, val potOwner: Int, val amount: Double, val date: Long, val note: String)

data class MemberData(
    val member: Member,
    val transactions: List<RemoteTx>,
    val pots: List<RemotePot>,
    val deposits: List<RemoteDeposit>,
)

object FamilyJson {
    fun household(o: JSONObject): Household {
        val arr = o.optJSONArray("members") ?: JSONArray()
        val members = (0 until arr.length()).map { i ->
            val m = arr.getJSONObject(i)
            Member(m.getInt("id"), m.optString("name"), m.optBoolean("sharing"), m.optLong("lastSeen"), m.optInt("version"))
        }
        return Household(o.getInt("householdId"), o.optString("householdName"), o.optString("inviteCode"), o.getInt("me"), members)
    }

    fun householdToJson(h: Household): String = JSONObject().apply {
        put("householdId", h.id); put("householdName", h.name); put("inviteCode", h.inviteCode); put("me", h.me)
        put("members", JSONArray().apply {
            h.members.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id); put("name", m.name); put("sharing", m.sharing); put("lastSeen", m.lastSeen); put("version", m.version)
                })
            }
        })
    }.toString()

    fun memberData(member: Member, json: String): MemberData {
        val o = runCatching { JSONObject(json) }.getOrElse { JSONObject() }
        fun arr(k: String) = o.optJSONArray(k) ?: JSONArray()
        val tx = arr("transactions").let { a ->
            (0 until a.length()).map { i ->
                val t = a.getJSONObject(i)
                RemoteTx(
                    t.optString("uid"), t.optDouble("amount", 0.0), t.optString("type", "EXPENSE"), t.optString("category"),
                    t.optString("emoji", "📦"), t.optLong("color", 0xFF616161), t.optString("note"), t.optLong("date"), t.optString("method"),
                )
            }
        }
        val pots = arr("pots").let { a ->
            (0 until a.length()).map { i ->
                val p = a.getJSONObject(i)
                RemotePot(p.optString("uid"), p.optString("name"), p.optString("emoji", "🎯"), p.optDouble("target", 0.0), p.optBoolean("shared"))
            }
        }
        val deps = arr("deposits").let { a ->
            (0 until a.length()).map { i ->
                val d = a.getJSONObject(i)
                RemoteDeposit(d.optString("uid"), d.optString("potUid"), d.optInt("potOwner"), d.optDouble("amount", 0.0), d.optLong("date"), d.optString("note"))
            }
        }
        return MemberData(member, tx, pots, deps)
    }
}
