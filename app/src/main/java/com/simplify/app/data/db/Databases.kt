package com.simplify.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * One database per account (the demo account, each signed-in account), so switching
 * accounts never mixes their data and Delete all my data clears only the current one.
 */
@Database(
    entities = [PaymentEntity::class, CategoryRuleEntity::class, CategoryLimitEntity::class, MonthBudgetEntity::class, AccountSettingsEntity::class, AiChatTurnEntity::class, AiInsightEntity::class, NotificationCaptureEntity::class],
    version = 3,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AccountDatabase : RoomDatabase() {
    abstract fun dao(): AccountDao

    companion object {
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account_settings ADD COLUMN autoLogEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE account_settings ADD COLUMN autoLogSince INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS notification_captures (fingerprint TEXT NOT NULL PRIMARY KEY, paymentId INTEGER NOT NULL, receivedAt INTEGER NOT NULL)")
            }
        }
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS ai_chat_turns (id TEXT NOT NULL PRIMARY KEY, question TEXT NOT NULL, time TEXT NOT NULL, monthName TEXT NOT NULL, payments INTEGER NOT NULL, status TEXT NOT NULL, responseJson TEXT)")
                db.execSQL("CREATE TABLE IF NOT EXISTS ai_insights (requestKey TEXT NOT NULL PRIMARY KEY, weekStart TEXT NOT NULL, responseJson TEXT NOT NULL)")
            }
        }
    }
}

/** App-wide: who is signed in. */
@Database(entities = [SessionEntity::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun session(): SessionDao

    companion object {
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session ADD COLUMN captureSince INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE session ADD COLUMN userId TEXT")
            }
        }
    }
}
