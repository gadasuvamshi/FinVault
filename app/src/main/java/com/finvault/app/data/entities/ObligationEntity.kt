package com.finvault.app.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A recurring payment the user owes every month: rent, an EMI, a loan
 * instalment, a subscription, etc. These drive the reminder notifications
 * and are factored into the monthly budget.
 */
@Entity(tableName = "obligations")
data class ObligationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,                     // "Home Rent", "Car EMI"
    val kind: String,                     // ObligationKind.*
    val amount: Double,
    val dueDayOfMonth: Int,               // 1..28 recommended
    val category: String,
    val reminderDaysBefore: Int = 2,
    val active: Boolean = true,
    val lastPaidMonth: String? = null,    // "yyyy-MM" of the last month marked paid
    val note: String? = null,
    // Optional loan tracking
    val principalRemaining: Double? = null,
    val interestRatePct: Double? = null,
    val totalInstallments: Int? = null,
    val paidInstallments: Int? = null
)
