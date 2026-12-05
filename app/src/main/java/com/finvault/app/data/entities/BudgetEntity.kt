package com.finvault.app.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A user-set monthly spending limit for one category. */
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val category: String,
    val monthlyLimit: Double
)
