package com.simplify.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.data.model.PaymentSource
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * One payment. Only what Simplify keeps: amount, merchant, time, category, the user's own
 * note and where it came from. Never wallet ID, phone number or notification text.
 */
@Entity(tableName = "payments", indices = [Index("time"), Index("merchantKey")])
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchant: String,
    /** Lower-case merchant, for rules and "other payments from Shopee". */
    val merchantKey: String,
    val amountSen: Long,
    val category: Category,
    val time: LocalDateTime,
    val note: String,
    val source: PaymentSource,
    @androidx.room.ColumnInfo(defaultValue = "'Expense'") val kind: String = "Expense",
    val splitGroup: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "0") val needsTypeReview: Boolean = false,
) {
    fun toModel() = Payment(id, merchant, amountSen, category, time, note, source,
        com.simplify.app.data.model.PaymentKind.valueOf(kind), splitGroup, needsTypeReview)

    companion object {
        fun of(p: Payment, keepId: Boolean = true) =
            PaymentEntity(if (keepId) p.id else 0, p.merchant, p.merchant.lowercase(), p.amountSen, p.category, p.time, p.note, p.source, p.kind.name, p.splitGroup, p.needsTypeReview)
    }
}

@Entity(tableName = "categories", indices = [Index(value = ["nameKey"], unique = true)])
data class CategoryEntity(@PrimaryKey val id: String, val title: String, val nameKey: String, val icon: String,
    val archived: Boolean = false)

/** intervalMonths=0 is a reusable template, otherwise an explicitly confirmed monthly bill. */
@Entity(tableName = "payment_templates")
data class PaymentTemplateEntity(@PrimaryKey val id: String, val title: String, val merchant: String,
    val amountSen: Long, val category: Category, val kind: String, val note: String,
    val intervalMonths: Int, val nextDate: String, val anchorDay: Int, val paused: Boolean = false,
    val notifiedDate: String? = null)

/** "Always put Shopee in Shopping." */
@Entity(tableName = "category_rules")
data class CategoryRuleEntity(@PrimaryKey val merchantKey: String, val category: Category)

/** A month's budget ("2026-11"); null = not set. */
@Entity(tableName = "month_budgets")
data class MonthBudgetEntity(@PrimaryKey val month: String, val monthlySen: Long?)

/** A category's limit for a month; null = not set. */
@Entity(tableName = "category_limits", primaryKeys = ["month", "category"])
data class CategoryLimitEntity(val month: String, val category: Category, val limitSen: Long?)

/** Per-account switches (single row). */
@Entity(tableName = "account_settings")
data class AccountSettingsEntity(@PrimaryKey val id: Int = 0, val alertAt80: Boolean = true, val sundaySummary: Boolean = true,
    @androidx.room.ColumnInfo(defaultValue = "0") val autoLogEnabled: Boolean = false,
    @androidx.room.ColumnInfo(defaultValue = "0") val autoLogSince: Long = 0)

/** Who is signed in (single row, app database). */
@Entity(tableName = "session")
data class SessionEntity(@PrimaryKey val id: Int = 0, val mode: String, val name: String, val userId: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "0") val captureSince: Long = 0)

class Converters {
    @TypeConverter fun categoryName(c: Category): String = c.name
    @TypeConverter fun categoryFromName(value: String): Category = Category(value)
    @TypeConverter fun fromTime(t: LocalDateTime): String = t.format(TIME)
    @TypeConverter fun toTime(s: String): LocalDateTime = LocalDateTime.parse(s, TIME)

    private companion object {
        /** Fixed width, so text order is time order. */
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
    }
}

/** One Ask exchange. Pending exchanges become retryable after reopening, never auto-resubmitted. */
@Entity(tableName = "ai_chat_turns", indices = [Index("conversationId")])
data class AiChatTurnEntity(
    @PrimaryKey val id: String,
    val question: String,
    val time: String,
    val monthName: String,
    val payments: Int,
    val status: String,
    val responseJson: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "'legacy'") val conversationId: String = "legacy",
    @androidx.room.ColumnInfo(defaultValue = "0") val createdAtMillis: Long = 0,
)

@Entity(tableName = "ai_conversations")
data class AiConversationEntity(@PrimaryKey val id: String, val title: String, val createdAtMillis: Long, val updatedAtMillis: Long)
data class AiConversationSummary(val id: String, val title: String, val createdAtMillis: Long,
    val updatedAtMillis: Long, val turnCount: Int, val lastQuestion: String?)

/** An exact-input cache: changing any transaction produces a different request key. */
@Entity(tableName = "ai_insights")
data class AiInsightEntity(@PrimaryKey val requestKey: String, val weekStart: String, val responseJson: String)

/** A deduplication tombstone survives Undo; notification text is never stored. */
@Entity(tableName = "notification_captures")
data class NotificationCaptureEntity(@PrimaryKey val fingerprint: String, val paymentId: Long, val receivedAt: Long)
data class CaptureStats(val count: Int, val lastAt: Long?)

/** Notification receipts are local to the account and survive app/process restarts. */
@Entity(tableName = "budget_reminder_receipts")
data class BudgetReminderReceipt(@PrimaryKey val key: String, val sentAt: String)
