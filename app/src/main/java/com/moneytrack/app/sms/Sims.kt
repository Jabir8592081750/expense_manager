package com.moneytrack.app.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

/** One SIM the app can offer to monitor for bank SMS. */
data class SimOption(val subId: Int, val label: String, val slot: Int)

object Sims {
    fun hasPhoneStatePermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    /** Active SIMs, or empty if the permission is missing or the device has no telephony. */
    fun active(ctx: Context): List<SimOption> {
        if (!hasPhoneStatePermission(ctx)) return emptyList()
        val sm = ctx.getSystemService(SubscriptionManager::class.java) ?: return emptyList()
        return try {
            sm.activeSubscriptionInfoList?.map { info ->
                val name = info.displayName?.toString()?.takeIf { it.isNotBlank() } ?: "SIM ${info.simSlotIndex + 1}"
                val carrier = info.carrierName?.toString()?.takeIf { it.isNotBlank() }
                val label = if (carrier != null && !name.equals(carrier, ignoreCase = true)) "$name · $carrier" else name
                SimOption(info.subscriptionId, label, info.simSlotIndex)
            }?.sortedBy { it.slot } ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        }
    }
}
