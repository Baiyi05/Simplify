package com.simplify.app.data.reminders

import com.simplify.app.data.model.*
import com.simplify.app.util.Money
import java.time.*
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class ReminderKind { Budget80, Sunday }
data class BudgetReminder(val key: String, val kind: ReminderKind, val title: String, val body: String)

/** Pure local calculations: no AI call, no network, no account identifiers in the content. */
object BudgetReminderPolicy {
    fun due(now: LocalDateTime, payments: List<Payment>, budgets: BudgetBook, settings: AccountSettings,
        categoryTitle: (Category) -> String = { it.name }): List<BudgetReminder> {
        val result = mutableListOf<BudgetReminder>()
        val month = YearMonth.from(now)
        val limit = budgets.forMonth(month).monthlySen
        val spent = payments.filter { it.kind == com.simplify.app.data.model.PaymentKind.Expense }.filter { YearMonth.from(it.time) == month }.sumOf { it.amountSen }
        if (settings.alertAt80 && limit != null && spent > 0 &&
            (limit == 0L || spent.toBigInteger() * 5.toBigInteger() >= limit.toBigInteger() * 4.toBigInteger())) {
            val percent = if (limit > 0) (spent.toBigInteger() * 100.toBigInteger() / limit.toBigInteger()).toString() else null
            result += BudgetReminder("budget80:$month", ReminderKind.Budget80,
                if (percent != null) "Monthly budget: $percent% used" else "Your zero budget has been exceeded",
                "Spent RM ${Money.format(spent)} of RM ${Money.format(limit)} in ${month.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)}. Tap to review your budget.")
        }
        if (settings.sundaySummary) {
            var sunday = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
            if (now < sunday.atTime(20, 0)) sunday = sunday.minusWeeks(1)
            val due = sunday.atTime(20, 0)
            // Allow the OS to deliver late until Monday 20:00, without spamming stale weeks later.
            if (now >= due && now < due.plusDays(1)) {
                val start = sunday.minusDays(6)
                val end = sunday.plusDays(1).atStartOfDay()
                val rows = payments.filter { it.kind == com.simplify.app.data.model.PaymentKind.Expense }.filter { it.time >= start.atStartOfDay() && it.time < end && it.time <= now }
                val total = rows.sumOf { it.amountSen }
                val top = rows.groupBy { it.category }.mapValues { (_, p) -> p.sumOf { it.amountSen } }.maxByOrNull { it.value }
                val date = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
                val cutoff = if (now < end) "so far" else "completed week"
                val text = "${start.format(date)} – ${sunday.format(date)} ($cutoff): RM ${Money.format(total)} across ${rows.paymentCount()} ${if (rows.paymentCount() == 1) "payment" else "payments"}." +
                    (top?.let { " Top category: ${categoryTitle(it.key)}, RM ${Money.format(it.value)}." } ?: " No spending recorded.")
                result += BudgetReminder("sunday:$start", ReminderKind.Sunday, "Your Sunday spending summary", text)
            }
        }
        return result
    }
}
