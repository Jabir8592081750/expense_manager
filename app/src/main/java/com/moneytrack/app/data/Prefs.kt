package com.moneytrack.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _currency = MutableStateFlow(sp.getString(KEY_CURRENCY, "AED") ?: "AED")
    val currency: StateFlow<String> = _currency

    private val _monthStartDay = MutableStateFlow(sp.getInt(KEY_MONTH_START, 1))
    /** Day of month the budget cycle starts on (e.g. salary day). 1..28 */
    val monthStartDay: StateFlow<Int> = _monthStartDay

    private val _smsEnabled = MutableStateFlow(sp.getBoolean(KEY_SMS, false))
    val smsEnabled: StateFlow<Boolean> = _smsEnabled

    fun setSmsEnabled(v: Boolean) {
        sp.edit().putBoolean(KEY_SMS, v).apply()
        _smsEnabled.value = v
    }

    /** Subscription ids (as strings) of the SIMs to monitor. null = not configured yet = monitor all. */
    private val _monitoredSims = MutableStateFlow(sp.getStringSet(KEY_SIMS, null)?.toSet())
    val monitoredSims: StateFlow<Set<String>?> = _monitoredSims

    fun setMonitoredSims(ids: Set<String>) {
        sp.edit().putStringSet(KEY_SIMS, ids).apply()
        _monitoredSims.value = ids.toSet()
    }

    private val _theme = MutableStateFlow(sp.getString(KEY_THEME, "dark") ?: "dark")
    val theme: StateFlow<String> = _theme

    fun setTheme(v: String) {
        sp.edit().putString(KEY_THEME, v).apply()
        _theme.value = v
    }

    fun setCurrency(code: String) {
        sp.edit().putString(KEY_CURRENCY, code).apply()
        _currency.value = code
    }

    fun setMonthStartDay(day: Int) {
        val d = day.coerceIn(1, 28)
        sp.edit().putInt(KEY_MONTH_START, d).apply()
        _monthStartDay.value = d
    }

    private companion object {
        const val KEY_CURRENCY = "currency"
        const val KEY_MONTH_START = "month_start"
        const val KEY_SMS = "sms_enabled"
        const val KEY_SIMS = "monitored_sims"
        const val KEY_THEME = "theme"
    }
}
