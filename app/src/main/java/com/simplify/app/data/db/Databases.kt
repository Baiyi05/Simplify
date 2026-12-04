package com.simplify.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * One database per account (the demo account, each signed-in account), so switching
 * accounts never mixes their data and Delete all my data clears only the current one.
 */
@Database(
    entities = [PaymentEntity::class, CategoryRuleEntity::class, CategoryLimitEntity::class, MonthBudgetEntity::class, AccountSettingsEntity::class, AiChatTurnEntity::class, AiInsightEntity::class, NotificationCaptureEntity::class, BudgetReminderReceipt::class, AiConversationEntity::class, CategoryEntity::class, PaymentTemplateEntity::class],
    version = 6,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AccountDatabase : RoomDatabase() {
    abstract fun dao(): AccountDao

    companion object {
        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE payments ADD COLUMN kind TEXT NOT NULL DEFAULT 'Expense'")
                db.execSQL("ALTER TABLE payments ADD COLUMN splitGroup TEXT")
                db.execSQL("ALTER TABLE payments ADD COLUMN needsTypeReview INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE payments SET needsTypeReview = 1 WHERE source = 'AutoLog' AND note = 'DuitNow transfer'")
                db.execSQL("CREATE TABLE IF NOT EXISTS categories (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, nameKey TEXT NOT NULL, icon TEXT NOT NULL, archived INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_categories_nameKey ON categories(nameKey)")
                db.execSQL("CREATE TABLE IF NOT EXISTS payment_templates (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, merchant TEXT NOT NULL, amountSen INTEGER NOT NULL, category TEXT NOT NULL, kind TEXT NOT NULL, note TEXT NOT NULL, intervalMonths INTEGER NOT NULL, nextDate TEXT NOT NULL, anchorDay INTEGER NOT NULL, paused INTEGER NOT NULL, notifiedDate TEXT)")
            }
        }
        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ai_chat_turns ADD COLUMN conversationId TEXT NOT NULL DEFAULT 'legacy'")
                db.execSQL("ALTER TABLE ai_chat_turns ADD COLUMN createdAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_chat_turns_conversationId ON ai_chat_turns(conversationId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS ai_conversations (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, createdAtMillis INTEGER NOT NULL, updatedAtMillis INTEGER NOT NULL)")
                db.execSQL("INSERT INTO ai_conversations SELECT 'legacy', 'Previous chats', 0, 0 WHERE EXISTS (SELECT 1 FROM ai_chat_turns)")
            }
        }
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS budget_reminder_receipts (`key` TEXT NOT NULL PRIMARY KEY, sentAt TEXT NOT NULL)")
            }
        }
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
