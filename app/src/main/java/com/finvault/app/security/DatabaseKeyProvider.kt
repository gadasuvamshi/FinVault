package com.finvault.app.security

import android.content.Context
import android.util.Base64
import java.security.SecureRandom

/**
 * Generates a random 256-bit passphrase the first time the app runs and keeps
 * it inside the Keystore-encrypted preferences. The SQLCipher database is
 * encrypted with this key, so the on-disk DB file is useless without it.
 */
object DatabaseKeyProvider {
    private const val KEY_PREF = "db_passphrase_b64"

    fun getOrCreateKey(context: Context): ByteArray {
        val prefs = SecurePrefs.get(context)
        val existing = prefs.getString(KEY_PREF, null)
        if (existing != null) {
            return Base64.decode(existing, Base64.NO_WRAP)
        }
        val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(KEY_PREF, Base64.encodeToString(fresh, Base64.NO_WRAP))
            .apply()
        return fresh
    }
}
