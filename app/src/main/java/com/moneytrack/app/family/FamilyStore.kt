package com.moneytrack.app.family

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** Local sync settings. The token identifies this phone to the household server. */
class FamilyStore(context: Context) {
    private val sp = context.getSharedPreferences("family", Context.MODE_PRIVATE)

    var serverUrl: String
        get() = sp.getString("server", "") ?: ""
        set(v) { sp.edit().putString("server", v.trim()).apply() }

    val token: String get() = sp.getString("token", "") ?: ""
    val joined: Boolean get() = token.isNotEmpty()

    private val _sharing = MutableStateFlow(sp.getBoolean("sharing", false))
    val sharing: StateFlow<Boolean> = _sharing

    private val _household = MutableStateFlow(sp.getString("household", null)?.let { runCatching { FamilyJson.household(JSONObject(it)) }.getOrNull() })
    val household: StateFlow<Household?> = _household

    var lastPushedHash: String
        get() = sp.getString("pushed_hash", "") ?: ""
        set(v) { sp.edit().putString("pushed_hash", v).apply() }

    fun saveJoin(token: String, h: Household) {
        sp.edit().putString("token", token).apply()
        setHousehold(h)
    }

    fun setHousehold(h: Household) {
        sp.edit().putString("household", FamilyJson.householdToJson(h)).apply()
        _household.value = h
    }

    fun setSharing(v: Boolean) {
        sp.edit().putBoolean("sharing", v).putString("pushed_hash", "").apply()
        _sharing.value = v
    }

    fun clear() {
        sp.edit().remove("token").remove("household").remove("sharing").remove("pushed_hash").apply()
        _household.value = null
        _sharing.value = false
    }
}
