package com.ahmed.safi.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
        StatementPayment::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): SafiDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "safi.db"
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        // Single clean default account so fresh install works immediately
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
