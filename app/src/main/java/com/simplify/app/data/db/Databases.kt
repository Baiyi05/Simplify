package com.simplify.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * One database per account (the demo account, each signed-in account), so switching
 * accounts never mixes their data and Delete all my data clears only the current one.
 */
@Database(
    entities = [PaymentEntity::class, CategoryRuleEntity::class, MonthBudgetEntity::class, CategoryLimitEntity::class, AccountSettingsEntity::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AccountDatabase : RoomDatabase() {
    abstract fun dao(): AccountDao
}

/** App-wide: who is signed in. */
@Database(entities = [SessionEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun session(): SessionDao
}
