package com.ahmed.safi.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Account::class,
        Expense::class,
        Budget::class,
        Subscription::class,
        Installment::class,
        MerchantRule::class,
        LinkedDigit::class,
        PendingTransaction::class,
        StatementPayment::class,
        DebtItem::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SafiDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `personName` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `kind` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `settled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "safi.db"
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        db.execSQL(
                            """
                            INSERT INTO accounts (id, name, bank, kind, last4, linkedCardLast4, openingBalance, shortName, statementDay, statementDueDay, statementConfirmDay)
                            VALUES (1, 'حسابي', '', 'debit', '', NULL, 0, 'حسابي', 20, 15, 28)
                            """.trimIndent()
                        )
                    }
                })
                .build()
                .also { INSTANCE = it }
        }
    }
}
