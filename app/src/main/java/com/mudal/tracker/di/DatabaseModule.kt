package com.mudal.tracker.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mudal.tracker.data.database.MudalDatabase
import com.mudal.tracker.data.database.dao.AccountBalanceDao
import com.mudal.tracker.data.database.dao.ProfileDao
import com.mudal.tracker.data.database.dao.BankNotificationDao
import com.mudal.tracker.data.database.dao.BudgetDao
import com.mudal.tracker.data.database.dao.BudgetSnapshotDao
import com.mudal.tracker.data.database.dao.CardDao
import com.mudal.shared.data.bootstrap.DefaultCategoryData
import com.mudal.tracker.data.database.dao.CategoryDao
import com.mudal.tracker.data.database.dao.ChatDao
import com.mudal.tracker.data.database.dao.ExchangeRateDao
import com.mudal.tracker.data.database.dao.LoanDao
import com.mudal.tracker.data.database.dao.TransactionGroupDao
import com.mudal.tracker.data.database.dao.MerchantMappingDao
import com.mudal.tracker.data.database.dao.MerchantAliasDao
import com.mudal.tracker.data.database.dao.RuleApplicationDao
import com.mudal.tracker.data.database.dao.RecurringTransactionDao
import com.mudal.tracker.data.database.dao.RuleDao
import com.mudal.tracker.data.database.dao.SubscriptionDao
import com.mudal.tracker.data.database.dao.TagDao
import com.mudal.tracker.data.database.dao.TransactionDao
import com.mudal.tracker.data.database.dao.TransactionSplitDao
import com.mudal.tracker.data.database.dao.UnrecognizedSmsDao
import com.mudal.tracker.data.database.dao.WebhookProfileDao
import com.mudal.tracker.data.database.dao.WebhookLogDao
import com.mudal.tracker.data.database.dao.WebhookCursorDao
import com.mudal.tracker.data.database.dao.GoalDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Singleton

/**
 * Hilt module that provides database-related dependencies.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    
    /**
     * Provides the singleton instance of MudalDatabase.
     * 
     * @param context Application context
     * @return Configured Room database instance
     */
    @Provides
    @Singleton
    fun provideKeyStoreHelper(): com.mudal.tracker.data.database.KeyStoreHelper {
        return com.mudal.tracker.data.database.AndroidKeyStoreHelper()
    }

    @Provides
    @Singleton
    fun provideMudalDatabase(
        @ApplicationContext context: Context,
        databaseKeyManager: com.mudal.tracker.data.database.DatabaseKeyManager
    ): MudalDatabase {
        try {
            System.loadLibrary("sqlcipher")
        } catch (t: Throwable) {
            android.util.Log.e("DatabaseModule", "Could not load sqlcipher native library: ${t.message}", t)
            throw t
        }

        val dbFile = context.getDatabasePath(MudalDatabase.DATABASE_NAME)
        val openHelperFactory = try {
            val passphrase = databaseKeyManager.getOrCreatePassphrase()
            com.mudal.tracker.data.database.PlaintextDatabaseMigrator
                .migrateIfNeeded(dbFile, passphrase)
                .getOrThrow()
            com.mudal.tracker.data.database.KeyAwareOpenHelperFactory(
                delegate = net.zetetic.database.sqlcipher.SupportOpenHelperFactory(passphrase),
                databaseKeyManager = databaseKeyManager
            )
        } catch (e: Exception) {
            val message = e.message ?: "Failed to initialize encrypted database"
            android.util.Log.e("DatabaseModule", "Encrypted database initialization failed: $message", e)
            databaseKeyManager.markError(message, e)
            com.mudal.tracker.data.database.FailingOpenHelperFactory(message, e)
        }

        return Room.databaseBuilder(
            context,
            MudalDatabase::class.java,
            MudalDatabase.DATABASE_NAME
        )
            .openHelperFactory(openHelperFactory)
            .addMigrations(*MudalDatabase.ALL_MIGRATIONS)
            .addCallback(DatabaseCallback())
            .build()
    }

    /**
     * Provides the TransactionDao from the database.
     * 
     * @param database The MudalDatabase instance
     * @return TransactionDao for accessing transaction data
     */
    @Provides
    @Singleton
    fun provideTransactionDao(database: MudalDatabase): TransactionDao {
        return database.transactionDao()
    }
    
    /**
     * Provides the SubscriptionDao from the database.
     * 
     * @param database The MudalDatabase instance
     * @return SubscriptionDao for accessing subscription data
     */
    @Provides
    @Singleton
    fun provideSubscriptionDao(database: MudalDatabase): SubscriptionDao {
        return database.subscriptionDao()
    }
    
    /**
     * Provides the ChatDao from the database.
     * 
     * @param database The MudalDatabase instance
     * @return ChatDao for accessing chat message data
     */
    @Provides
    @Singleton
    fun provideChatDao(database: MudalDatabase): ChatDao {
        return database.chatDao()
    }
    
    /**
     * Provides the MerchantMappingDao from the database.
     * 
     * @param database The MudalDatabase instance
     * @return MerchantMappingDao for accessing merchant mapping data
     */
    @Provides
    @Singleton
    fun provideMerchantMappingDao(database: MudalDatabase): MerchantMappingDao {
        return database.merchantMappingDao()
    }

    /**
     * Provides the MerchantAliasDao from the database.
     *
     * @param database The MudalDatabase instance
     * @return MerchantAliasDao for accessing merchant alias data
     */
    @Provides
    @Singleton
    fun provideMerchantAliasDao(database: MudalDatabase): MerchantAliasDao {
        return database.merchantAliasDao()
    }

    /**
     * Provides the CategoryDao from the database.
     * 
     * @param database The MudalDatabase instance
     * @return CategoryDao for accessing category data
     */
    @Provides
    @Singleton
    fun provideCategoryDao(database: MudalDatabase): CategoryDao {
        return database.categoryDao()
    }
    
    /**
     * Provides the AccountBalanceDao from the database.
     * 
     * @param database The MudalDatabase instance
     * @return AccountBalanceDao for accessing account balance data
     */
    @Provides
    @Singleton
    fun provideAccountBalanceDao(database: MudalDatabase): AccountBalanceDao {
        return database.accountBalanceDao()
    }
    
    /**
     * Provides the UnrecognizedSmsDao from the database.
     * 
     * @param database The MudalDatabase instance
     * @return UnrecognizedSmsDao for accessing unrecognized SMS data
     */
    @Provides
    @Singleton
    fun provideUnrecognizedSmsDao(database: MudalDatabase): UnrecognizedSmsDao {
        return database.unrecognizedSmsDao()
    }
    
    /**
     * Provides the CardDao from the database.
     *
     * @param database The MudalDatabase instance
     * @return CardDao for accessing card data
     */
    @Provides
    @Singleton
    fun provideCardDao(database: MudalDatabase): CardDao {
        return database.cardDao()
    }

    /**
     * Provides the RuleDao from the database.
     *
     * @param database The MudalDatabase instance
     * @return RuleDao for accessing rule data
     */
    @Provides
    @Singleton
    fun provideRuleDao(database: MudalDatabase): RuleDao {
        return database.ruleDao()
    }

    /**
     * Provides the RuleApplicationDao from the database.
     *
     * @param database The MudalDatabase instance
     * @return RuleApplicationDao for accessing rule application data
     */
    @Provides
    @Singleton
    fun provideRuleApplicationDao(database: MudalDatabase): RuleApplicationDao {
        return database.ruleApplicationDao()
    }

    /**
     * Provides the ExchangeRateDao from the database.
     *
     * @param database The MudalDatabase instance
     * @return ExchangeRateDao for accessing exchange rate data
     */
    @Provides
    @Singleton
    fun provideExchangeRateDao(database: MudalDatabase): ExchangeRateDao {
        return database.exchangeRateDao()
    }

    /**
     * Provides the BudgetDao from the database.
     *
     * @param database The MudalDatabase instance
     * @return BudgetDao for accessing budget data
     */
    @Provides
    @Singleton
    fun provideBudgetDao(database: MudalDatabase): BudgetDao {
        return database.budgetDao()
    }

    /**
     * Provides the TransactionSplitDao from the database.
     *
     * @param database The MudalDatabase instance
     * @return TransactionSplitDao for accessing transaction split data
     */
    @Provides
    @Singleton
    fun provideTransactionSplitDao(database: MudalDatabase): TransactionSplitDao {
        return database.transactionSplitDao()
    }

    @Provides
    @Singleton
    fun provideBankNotificationDao(database: MudalDatabase): BankNotificationDao {
        return database.bankNotificationDao()
    }

    @Provides
    @Singleton
    fun provideLoanDao(database: MudalDatabase): LoanDao {
        return database.loanDao()
    }

    @Provides
    @Singleton
    fun provideTransactionGroupDao(database: MudalDatabase): TransactionGroupDao {
        return database.transactionGroupDao()
    }

    @Provides
    @Singleton
    fun provideBudgetSnapshotDao(database: MudalDatabase): BudgetSnapshotDao {
        return database.budgetSnapshotDao()
    }

    @Provides
    @Singleton
    fun provideProfileDao(database: MudalDatabase): ProfileDao {
        return database.profileDao()
    }

    @Provides
    @Singleton
    fun provideTagDao(database: MudalDatabase): TagDao {
        return database.tagDao()
    }

    @Provides
    @Singleton
    fun provideRecurringTransactionDao(database: MudalDatabase): RecurringTransactionDao {
        return database.recurringTransactionDao()
    }

    @Provides @Singleton fun provideWebhookProfileDao(database: MudalDatabase): WebhookProfileDao = database.webhookProfileDao()
    @Provides @Singleton fun provideWebhookLogDao(database: MudalDatabase): WebhookLogDao = database.webhookLogDao()
    @Provides @Singleton fun provideWebhookCursorDao(database: MudalDatabase): WebhookCursorDao = database.webhookCursorDao()
    @Provides @Singleton fun provideGoalDao(database: MudalDatabase): GoalDao = database.goalDao()
}

/**
 * Database callback to seed initial data when database is first created
 */
class DatabaseCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        
        // Seed default categories for new installations
        CoroutineScope(Dispatchers.IO).launch {
            seedCategories(db)
            seedProfiles(db)
        }
    }
    
    private fun seedCategories(db: SupportSQLiteDatabase) {
        val categories = DefaultCategoryData.ALL

        categories.forEachIndexed { index, seed ->
            db.execSQL("""
                INSERT OR IGNORE INTO categories (name, color, is_system, system_name, is_income, display_order, created_at, updated_at)
                VALUES (?, ?, 1, ?, ?, ?, datetime('now'), datetime('now'))
            """.trimIndent(), arrayOf<Any>(seed.name, seed.colorHex, seed.name, if (seed.isIncome) 1 else 0, index + 1))
        }
    }

    private fun seedProfiles(db: SupportSQLiteDatabase) {
        db.execSQL("INSERT OR IGNORE INTO profiles (id, name, color_hex, sort_order) VALUES (1, 'Personal', '#4CAF50', 0)")
        db.execSQL("INSERT OR IGNORE INTO profiles (id, name, color_hex, sort_order) VALUES (2, 'Business', '#2196F3', 1)")
    }
}
