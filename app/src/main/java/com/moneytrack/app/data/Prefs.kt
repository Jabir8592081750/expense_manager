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
    }
}
