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
) {
    fun toModel() = Payment(id, merchant, amountSen, category, time, note, source)

    companion object {
        fun of(p: Payment, keepId: Boolean = true) =
            PaymentEntity(if (keepId) p.id else 0, p.merchant, p.merchant.lowercase(), p.amountSen, p.category, p.time, p.note, p.source)
    }
}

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
data class AccountSettingsEntity(@PrimaryKey val id: Int = 0, val alertAt80: Boolean = true, val sundaySummary: Boolean = true)

/** Who is signed in (single row, app database). */
@Entity(tableName = "session")
data class SessionEntity(@PrimaryKey val id: Int = 0, val mode: String, val name: String)

class Converters {
    @TypeConverter fun fromTime(t: LocalDateTime): String = t.format(TIME)
    @TypeConverter fun toTime(s: String): LocalDateTime = LocalDateTime.parse(s, TIME)

    private companion object {
        /** Fixed width, so text order is time order. */
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
    }
}
