package com.moneytrack.app.auth

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Local-only account. The password is never stored: only a salted PBKDF2 hash.
 */
class AuthStore(context: Context) {
    private val sp = context.getSharedPreferences("auth", Context.MODE_PRIVATE)

    val hasAccount: Boolean get() = sp.contains(KEY_HASH)
    val email: String get() = sp.getString(KEY_EMAIL, "") ?: ""
    val name: String get() = sp.getString(KEY_NAME, "") ?: ""
    var biometricEnabled: Boolean
        get() = sp.getBoolean(KEY_BIO, false)
        set(v) { sp.edit().putBoolean(KEY_BIO, v).apply() }

    fun createAccount(name: String, email: String, password: String, biometric: Boolean) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp.edit()
            .putString(KEY_NAME, name.trim())
            .putString(KEY_EMAIL, email.trim().lowercase())
            .putString(KEY_SALT, b64(salt))
            .putString(KEY_HASH, b64(hash(password, salt)))
            .putBoolean(KEY_BIO, biometric)
            .apply()
    }

    fun verify(email: String, password: String): Boolean {
        if (!hasAccount) return false
        if (email.trim().lowercase() != this.email) return false
        return checkPassword(password)
    }

    fun checkPassword(password: String): Boolean {
        val salt = Base64.decode(sp.getString(KEY_SALT, "") ?: "", Base64.NO_WRAP)
        val expected = Base64.decode(sp.getString(KEY_HASH, "") ?: "", Base64.NO_WRAP)
        return MessageDigest.isEqual(expected, hash(password, salt))
    }

    fun changePassword(newPassword: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp.edit().putString(KEY_SALT, b64(salt)).putString(KEY_HASH, b64(hash(newPassword, salt))).apply()
    }

    private fun hash(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    private companion object {
        const val KEY_NAME = "name"
        const val KEY_EMAIL = "email"
        const val KEY_SALT = "salt"
        const val KEY_HASH = "hash"
        const val KEY_BIO = "biometric"
    }
}

/** App-wide lock state, survives activity recreation but not process death. */
object LockState {
    @Volatile var unlocked: Boolean = false
    @Volatile var backgroundedAt: Long = 0L
    const val RELOCK_AFTER_MS = 60_000L
}
