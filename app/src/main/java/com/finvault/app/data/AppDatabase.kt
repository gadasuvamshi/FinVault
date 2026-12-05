package com.finvault.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.finvault.app.data.dao.BudgetDao
import com.finvault.app.data.dao.ObligationDao
import com.finvault.app.data.dao.TransactionDao
import com.finvault.app.data.entities.BudgetEntity
import com.finvault.app.data.entities.ObligationEntity
import com.finvault.app.data.entities.TransactionEntity
import com.finvault.app.security.DatabaseKeyProvider
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory

@Database(
    entities = [TransactionEntity::class, ObligationEntity::class, BudgetEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun obligationDao(): ObligationDao
    abstract fun budgetDao(): BudgetDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun build(appContext: Context): AppDatabase {
            // Load the native SQLCipher libraries before opening the DB.
            SQLiteDatabase.loadLibs(appContext)

            val passphrase: ByteArray = DatabaseKeyProvider.getOrCreateKey(appContext)
            val factory = SupportFactory(passphrase)

            return Room.databaseBuilder(appContext, AppDatabase::class.java, "finvault.db")
                .openHelperFactory(factory)
                .fallbackToDestructiveMigration() // v1 only; replace with real migrations later
                .build()
        }
    }
}
