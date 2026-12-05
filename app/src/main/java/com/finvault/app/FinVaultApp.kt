package com.finvault.app

import android.app.Application
import com.finvault.app.data.AppDatabase
import com.finvault.app.data.FinanceRepository
import com.finvault.app.notifications.ReminderScheduler

class FinVaultApp : Application() {

    lateinit var repository: FinanceRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.get(this)
        repository = FinanceRepository(
            db.transactionDao(),
            db.obligationDao(),
            db.budgetDao(),
            db.accountDao()
        )
        ReminderScheduler.ensureChannel(this)
        ReminderScheduler.schedule(this)
    }
}
