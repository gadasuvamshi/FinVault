package com.finvault.app.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["dedupeKey"], unique = true),
        Index(value = ["timestamp"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val direction: String,          // Direction.DEBIT / Direction.CREDIT
    val category: String,
    val merchant: String? = null,
    val account: String? = null,    // e.g. "HDFC xx1234" or "PhonePe"
    val source: String,             // Source.SMS / MANUAL / NOTIFICATION
    val note: String? = null,
    val timestamp: Long,            // epoch millis
    val rawMessage: String? = null, // original SMS body, for reference
    /**
     * Stable hash for SMS-sourced rows so the same message is never imported
     * twice. NULL for manual entries (SQLite allows many NULLs in a unique index).
     */
    val dedupeKey: String? = null
)
