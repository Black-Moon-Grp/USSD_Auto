package com.ussdautomator

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

data class SimOption(
    val label: String,
    val handle: PhoneAccountHandle?,
)

object UssdDialer {

    /**
     * Builds a tel: URI, encoding each # as %23 so the digit is sent as a USSD
     * terminator rather than as a URI fragment.
     */
    fun toTelUri(code: String): Uri {
        val trimmed = code.trim()
        val encoded = buildString {
            var i = 0
            while (i < trimmed.length) {
                when {
                    trimmed.startsWith("%23", i, ignoreCase = true) -> {
                        append("%23")
                        i += 3
                    }
                    trimmed[i] == '#' -> {
                        append("%23")
                        i += 1
                    }
                    else -> {
                        append(trimmed[i])
                        i += 1
                    }
                }
            }
        }
        return Uri.parse("tel:$encoded")
    }

    fun hasCallPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun hasPhoneStatePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun listSims(context: Context, defaultLabel: String): List<SimOption> {
        val options = mutableListOf(SimOption(defaultLabel, null))
        if (!hasPhoneStatePermission(context)) return options
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            ?: return options
        val accounts = try {
            telecom.callCapablePhoneAccounts
        } catch (_: SecurityException) {
            return options
        }
        val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        accounts.forEachIndexed { index, handle ->
            val account = try {
                telecom.getPhoneAccount(handle)
            } catch (_: SecurityException) {
                null
            }
            val labelFromAccount = account?.label?.toString()?.trim().orEmpty()
            val slot = slotLabel(subMgr, handle, index)
            val label = when {
                labelFromAccount.isNotEmpty() && slot != null -> "$slot — $labelFromAccount"
                labelFromAccount.isNotEmpty() -> labelFromAccount
                slot != null -> slot
                else -> "SIM ${index + 1}"
            }
            options += SimOption(label, handle)
        }
        return options
    }

    private fun slotLabel(
        subMgr: SubscriptionManager?,
        handle: PhoneAccountHandle,
        index: Int,
    ): String? {
        if (subMgr == null) return null
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                // id of the phone account is often the subscription id as a string
                val id = handle.id
                val subId = id.toIntOrNull()
                if (subId != null) {
                    val info = subMgr.getActiveSubscriptionInfo(subId)
                    if (info != null) {
                        val slot = info.simSlotIndex + 1
                        val name = info.displayName?.toString()?.trim().orEmpty()
                        val carrier = info.carrierName?.toString()?.trim().orEmpty()
                        val extra = name.ifEmpty { carrier }
                        return if (extra.isNotEmpty()) "SIM $slot ($extra)" else "SIM $slot"
                    }
                }
            }
            "SIM ${index + 1}"
        } catch (_: Exception) {
            null
        }
    }

    fun placeCall(context: Context, code: String, handle: PhoneAccountHandle?) {
        if (!hasCallPermission(context)) {
            throw SecurityException("CALL_PHONE not granted")
        }
        val intent = Intent(Intent.ACTION_CALL, toTelUri(code)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (handle != null) {
                putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
            }
        }
        context.startActivity(intent)
    }
    fun serializeHandle(handle: PhoneAccountHandle?): String? {
        if (handle == null) return null
        return handle.componentName.flattenToString() + "\u0000" + handle.id
    }

    fun deserializeHandle(context: Context, key: String?): PhoneAccountHandle? {
        if (key.isNullOrBlank()) return null
        if (!hasPhoneStatePermission(context)) return null
        val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return null
        val accounts = try {
            telecom.callCapablePhoneAccounts
        } catch (_: SecurityException) {
            return null
        }
        val parts = key.split("\u0000", limit = 2)
        if (parts.size != 2) return null
        val cn = ComponentName.unflattenFromString(parts[0])
        return accounts.firstOrNull { it.componentName == cn && it.id == parts[1] }
            ?: accounts.firstOrNull { it.id == parts[1] }
    }
}
