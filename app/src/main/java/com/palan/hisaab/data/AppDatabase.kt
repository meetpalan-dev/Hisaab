package com.palan.hisaab.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.palan.hisaab.data.dao.AccountDao
import com.palan.hisaab.data.dao.RepaymentAllocationDao
import com.palan.hisaab.data.dao.SplitDao
import com.palan.hisaab.data.dao.TransactionDao
import com.palan.hisaab.data.entity.Account
import com.palan.hisaab.data.entity.RepaymentAllocation
import com.palan.hisaab.data.entity.SplitParticipantRecord
import com.palan.hisaab.data.entity.SplitRecord
import com.palan.hisaab.data.entity.Transaction

@Database(
    entities = [Account::class, Transaction::class, RepaymentAllocation::class, SplitRecord::class, SplitParticipantRecord::class],
    version = 12,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao
    abstract fun transactionDao(): TransactionDao
    abstract fun repaymentAllocationDao(): RepaymentAllocationDao
    abstract fun splitDao(): SplitDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN phoneNumber TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN settled INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN isRepayment INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS repayment_allocations (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        repaymentTransactionId INTEGER NOT NULL,
                        targetTransactionId INTEGER NOT NULL,
                        allocatedAmountMinor INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(repaymentTransactionId) REFERENCES transactions(id) ON DELETE CASCADE,
                        FOREIGN KEY(targetTransactionId) REFERENCES transactions(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_repayment_allocations_repaymentTransactionId ON repayment_allocations(repaymentTransactionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_repayment_allocations_targetTransactionId ON repayment_allocations(targetTransactionId)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS split_records (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        description TEXT NOT NULL,
                        totalMinor INTEGER NOT NULL,
                        payerName TEXT NOT NULL,
                        date INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS split_participants (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        splitId INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        amountMinor INTEGER NOT NULL,
                        isPayer INTEGER NOT NULL,
                        recorded INTEGER NOT NULL,
                        FOREIGN KEY(splitId) REFERENCES split_records(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_split_participants_splitId ON split_participants(splitId)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE split_records ADD COLUMN meTransactionId INTEGER")
                db.execSQL("ALTER TABLE split_participants ADD COLUMN transactionId INTEGER")
            }
        }

        /**
         * Removes LOAN_GIVEN/LOAN_TAKEN as separate transaction types, folding them into
         * Transaction.isLoan on a plain SPENT/RECEIVED row instead — see that field's doc comment
         * for the sign rules this preserves. Every existing LOAN_GIVEN row becomes SPENT+isLoan,
         * every LOAN_TAKEN row becomes RECEIVED+isLoan; nothing about the row's amount, date,
         * settled state, or its repayment allocations changes, so its outstanding/history status
         * carries over exactly as it was.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN isLoan INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE transactions SET isLoan = 1, type = 'SPENT' WHERE type = 'LOAN_GIVEN'")
                db.execSQL("UPDATE transactions SET isLoan = 1, type = 'RECEIVED' WHERE type = 'LOAN_TAKEN'")
            }
        }

        /** Adds transaction starred/pinned/archived markers and account pinning — all default to false, so every existing row behaves exactly as before. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN starred INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE accounts ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Adds the optional bill photo and the "AI filled this — please check" marker; both default to empty/false so every existing row is unchanged. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN photoPath TEXT")
                db.execSQL("ALTER TABLE transactions ADD COLUMN needsReview INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Adds the optional import source id used to skip already-imported payments; empty for every existing row. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN externalId TEXT")
            }
        }

        /** Records which UPI app/number an imported payment came from, and keeps the UPI account pinned. Existing Google Pay imports get a provisional source until their statement is shared again. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN upiSource TEXT")
                db.execSQL("UPDATE transactions SET upiSource = 'gpay:' WHERE externalId LIKE 'gpay:%'")
                db.execSQL("UPDATE accounts SET pinned = 1 WHERE name = 'UPI' COLLATE NOCASE")
            }
        }

        /** Adds the optional account photo; empty for every existing account. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN photoPath TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "hisaab.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12).build().also { INSTANCE = it }
            }
        }
    }
}
