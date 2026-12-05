package com.finvault.app.security

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * App-lock PIN management. The PIN is never stored — only a PBKDF2 hash with a
 * random salt, kept inside the Keystore-encrypted preferences.
 */
object AppLock {
    private const val PIN_HASH = "pin_hash_b64"
    private const val PIN_SALT = "pin_salt_b64"
    private const val LOCK_ENABLED = "lock_enabled"
    private const val BIOMETRIC_ENABLED = "biometric_enabled"

    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH = 256

    fun isLockEnabled(context: Context): Boolean =
        SecurePrefs.get(context).getBoolean(LOCK_ENABLED, false)

    fun isPinSet(context: Context): Boolean =
        SecurePrefs.get(context).contains(PIN_HASH)

    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt)
        SecurePrefs.get(context).edit()
            .putString(PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putBoolean(LOCK_ENABLED, true)
            .apply()
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val prefs = SecurePrefs.get(context)
        val saltB64 = prefs.getString(PIN_SALT, null) ?: return false
        val hashB64 = prefs.getString(PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = pbkdf2(pin, salt)
        return constantTimeEquals(expected, actual)
    }

    fun disableLock(context: Context) {
        SecurePrefs.get(context).edit()
            .remove(PIN_HASH)
            .remove(PIN_SALT)
            .putBoolean(LOCK_ENABLED, false)
            .putBoolean(BIOMETRIC_ENABLED, false)
            .apply()
    }

    fun isBiometricEnabled(context: Context): Boolean =
        SecurePrefs.get(context).getBoolean(BIOMETRIC_ENABLED, false)

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        SecurePrefs.get(context).edit().putBoolean(BIOMETRIC_ENABLED, enabled).apply()
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].toInt() xor b[i].toInt())
        return diff == 0
    }
}
