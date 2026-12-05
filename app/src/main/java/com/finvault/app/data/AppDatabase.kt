package com.finvault.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.finvault.app.data.dao.AccountDao
import com.finvault.app.data.dao.BudgetDao
import com.finvault.app.data.dao.ObligationDao
import com.finvault.app.data.dao.TransactionDao
import com.finvault.app.data.entities.AccountEntity
import com.finvault.app.data.entities.BudgetEntity
import com.finvault.app.data.entities.ObligationEntity
import com.finvault.app.data.entities.TransactionEntity
import com.finvault.app.security.DatabaseKeyProvider
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory

@Database(
    entities = [TransactionEntity::class, ObligationEntity::class, BudgetEntity::class, AccountEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun obligationDao(): ObligationDao
    abstract fun budgetDao(): BudgetDao
    abstract fun accountDao(): AccountDao

    companion object {

        /** v2 adds the `accounts` table (banks + credit lines). Additive, no data touched. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `accounts` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`balance` REAL NOT NULL, " +
                        "`creditLimit` REAL NOT NULL, " +
                        "`spent` REAL NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
            }
        }
        /** v3 adds per-bank SMS-matching (last4) and a balance anchor timestamp. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `last4` TEXT")
                db.execSQL("ALTER TABLE `accounts` ADD COLUMN `balanceAsOf` INTEGER NOT NULL DEFAULT 0")
            }
        }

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
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
        }
    }
}
