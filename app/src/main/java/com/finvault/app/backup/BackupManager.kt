package com.finvault.app.backup

import android.content.Context
import com.finvault.app.data.AppDatabase
import com.finvault.app.data.entities.BudgetEntity
import com.finvault.app.data.entities.ObligationEntity
import com.finvault.app.data.entities.TransactionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-protected, offline backup and restore.
 *
 * The export is a single `.fvault` file: an AES-256-GCM ciphertext whose key is
 * derived from the user's backup password (PBKDF2, 210k iterations, random
 * salt). Without that password the file cannot be read — so data can only ever
 * leave the device in a form you alone can unlock. Nothing is uploaded; you
 * move the file yourself.
 */
object BackupManager {

    private val MAGIC = "FVAULT01".toByteArray(Charsets.US_ASCII) // 8 bytes
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val FORMAT_VERSION = 1

    sealed interface ImportResult {
        data class Success(val transactions: Int, val obligations: Int, val budgets: Int) : ImportResult
        data class Failure(val message: String) : ImportResult
    }

    /** Builds the encrypted backup and writes it to [out]. Returns record count. */
    suspend fun export(context: Context, password: String, out: OutputStream): Int =
        withContext(Dispatchers.IO) {
            val db = AppDatabase.get(context)
            val txs = db.transactionDao().getAllOnce()
            val obligations = db.obligationDao().getAllOnce()
            val budgets = db.budgetDao().getAll()

            val json = JSONObject().apply {
                put("version", FORMAT_VERSION)
                put("exportedAt", System.currentTimeMillis())
                put("transactions", txArray(txs))
                put("obligations", obligationArray(obligations))
                put("budgets", budgetArray(budgets))
            }
            val plaintext = json.toString().toByteArray(Charsets.UTF_8)

            val salt = ByteArray(SALT_LEN).also { SecureRandom().nextBytes(it) }
            val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
            val key = deriveKey(password, salt)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val ciphertext = cipher.doFinal(plaintext)

            out.write(MAGIC)
            out.write(salt)
            out.write(iv)
            out.write(ciphertext)
            out.flush()

            txs.size + obligations.size + budgets.size
        }

    /** Reads, decrypts and merges a backup from [input]. */
    suspend fun import(context: Context, password: String, input: InputStream): ImportResult =
        withContext(Dispatchers.IO) {
            val bytes = input.readBytes()
            val header = MAGIC.size + SALT_LEN + IV_LEN
            if (bytes.size <= header) {
                return@withContext ImportResult.Failure("This file is not a FinVault backup.")
            }
            if (!bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
                return@withContext ImportResult.Failure("This file is not a FinVault backup.")
            }
            val salt = bytes.copyOfRange(MAGIC.size, MAGIC.size + SALT_LEN)
            val iv = bytes.copyOfRange(MAGIC.size + SALT_LEN, header)
            val ciphertext = bytes.copyOfRange(header, bytes.size)

            val plaintext = try {
                val key = deriveKey(password, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                cipher.doFinal(ciphertext)
            } catch (e: Exception) {
                // GCM tag mismatch => wrong password or tampered file.
                return@withContext ImportResult.Failure("Wrong password, or the backup file is damaged.")
            }

            val json = try {
                JSONObject(String(plaintext, Charsets.UTF_8))
            } catch (e: Exception) {
                return@withContext ImportResult.Failure("Backup content could not be read.")
            }

            val db = AppDatabase.get(context)
            var txCount = 0
            var obCount = 0
            var budgetCount = 0

            json.optJSONArray("transactions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val inserted = db.transactionDao().insert(parseTx(arr.getJSONObject(i)))
                    if (inserted != -1L) txCount++
                }
            }
            json.optJSONArray("obligations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    db.obligationDao().insert(parseObligation(arr.getJSONObject(i)))
                    obCount++
                }
            }
            json.optJSONArray("budgets")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    db.budgetDao().upsert(BudgetEntity(o.getString("category"), o.getDouble("monthlyLimit")))
                    budgetCount++
                }
            }

            ImportResult.Success(txCount, obCount, budgetCount)
        }

    // ---- JSON helpers ----

    private fun txArray(items: List<TransactionEntity>) = JSONArray().apply {
        items.forEach { t ->
            put(JSONObject().apply {
                put("amount", t.amount)
                put("direction", t.direction)
                put("category", t.category)
                putNullable("merchant", t.merchant)
                putNullable("account", t.account)
                put("source", t.source)
                putNullable("note", t.note)
                put("timestamp", t.timestamp)
                putNullable("rawMessage", t.rawMessage)
                putNullable("dedupeKey", t.dedupeKey)
            })
        }
    }

    private fun obligationArray(items: List<ObligationEntity>) = JSONArray().apply {
        items.forEach { o ->
            put(JSONObject().apply {
                put("name", o.name)
                put("kind", o.kind)
                put("amount", o.amount)
                put("dueDayOfMonth", o.dueDayOfMonth)
                put("category", o.category)
                put("reminderDaysBefore", o.reminderDaysBefore)
                put("active", o.active)
                putNullable("lastPaidMonth", o.lastPaidMonth)
                putNullable("note", o.note)
                putNullable("principalRemaining", o.principalRemaining)
                putNullable("interestRatePct", o.interestRatePct)
                putNullable("totalInstallments", o.totalInstallments)
                putNullable("paidInstallments", o.paidInstallments)
            })
        }
    }

    private fun budgetArray(items: List<BudgetEntity>) = JSONArray().apply {
        items.forEach { b ->
            put(JSONObject().apply {
                put("category", b.category)
                put("monthlyLimit", b.monthlyLimit)
            })
        }
    }

    private fun parseTx(o: JSONObject) = TransactionEntity(
        amount = o.getDouble("amount"),
        direction = o.getString("direction"),
        category = o.getString("category"),
        merchant = o.optStringOrNull("merchant"),
        account = o.optStringOrNull("account"),
        source = o.getString("source"),
        note = o.optStringOrNull("note"),
        timestamp = o.getLong("timestamp"),
        rawMessage = o.optStringOrNull("rawMessage"),
        dedupeKey = o.optStringOrNull("dedupeKey")
    )

    private fun parseObligation(o: JSONObject) = ObligationEntity(
        name = o.getString("name"),
        kind = o.getString("kind"),
        amount = o.getDouble("amount"),
        dueDayOfMonth = o.getInt("dueDayOfMonth"),
        category = o.getString("category"),
        reminderDaysBefore = o.optInt("reminderDaysBefore", 2),
        active = o.optBoolean("active", true),
        lastPaidMonth = o.optStringOrNull("lastPaidMonth"),
        note = o.optStringOrNull("note"),
        principalRemaining = if (o.isNull("principalRemaining")) null else o.optDouble("principalRemaining"),
        interestRatePct = if (o.isNull("interestRatePct")) null else o.optDouble("interestRatePct"),
        totalInstallments = if (o.isNull("totalInstallments")) null else o.optInt("totalInstallments"),
        paidInstallments = if (o.isNull("paidInstallments")) null else o.optInt("paidInstallments")
    )

    private fun JSONObject.putNullable(key: String, value: Any?) {
        if (value == null) put(key, JSONObject.NULL) else put(key, value)
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (isNull(key)) null else optString(key, null)

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
