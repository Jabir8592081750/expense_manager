package com.moneytrack.app.family

/** True while an app screen is visible; live sync only runs then. */
object AppForeground {
    @Volatile var visible: Boolean = false
}
