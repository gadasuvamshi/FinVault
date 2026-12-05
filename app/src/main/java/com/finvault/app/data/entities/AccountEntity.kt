package com.finvault.app.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A bank account (money you hold) or a credit line (money you can borrow). */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,               // AccountKind.BANK / AccountKind.CREDIT
    val balance: Double = 0.0,      // BANK: the real amount you have in it
    val creditLimit: Double = 0.0,  // CREDIT: your total credit limit
    val spent: Double = 0.0,        // CREDIT: how much of that limit you've used
    val last4: String? = null,      // BANK: account's last 4 digits, to match SMS
    val balanceAsOf: Long = 0L,     // BANK: when `balance` was set; only later SMS adjust it
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
) {
    /** CREDIT only: credit still available to spend. */
    val available: Double get() = (creditLimit - spent).coerceAtLeast(0.0)
}

object AccountKind {
    const val BANK = "BANK"
    const val CREDIT = "CREDIT"
}
