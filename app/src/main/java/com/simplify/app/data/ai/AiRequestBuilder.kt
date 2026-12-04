package com.simplify.app.data.ai

import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Builds API.md requests from the payments on the phone. Only date, merchant, amount and
 * category ever leave the phone: no notes, no wallet ID, no phone number, no notification text.
 */
object AiRequestBuilder {
    private fun rm(sen: Long) = BigDecimal(sen).movePointLeft(2).toDouble()

    fun dto(p: Payment) = TransactionDto(p.time.toLocalDate().toString(), p.merchant, rm(p.amountSen), p.category.name)

    fun ask(question: String, payments: List<Payment>, today: LocalDate, budgetSen: Long?, limitFor: (Category) -> Long?): AskRequest {
        val month = YearMonth.from(today)
        val inMonth = payments.filter { it.kind == com.simplify.app.data.model.PaymentKind.Expense }.filter { YearMonth.from(it.time) == month }.sortedByDescending { it.time }
        val byCat = (Category.entries + currentCategoryOptions().map { Category(it.id) } + inMonth.map { it.category }).distinct().mapNotNull { c ->
            val spent = inMonth.filter { it.category == c }.sumOf { it.amountSen }
            val limit = limitFor(c)
            if (spent == 0L && limit == null) null else CategorySpendDto(c.name, rm(spent), rm(limit ?: 0L), limit_set = limit != null)
        }
        return AskRequest(
            question = question,
            month = month.toString(),
            budget = rm(budgetSen ?: 0L),
            spent = rm(inMonth.sumOf { it.amountSen }),
            days_left = ChronoUnit.DAYS.between(today, month.atEndOfMonth()).toInt(),
            by_category = byCat,
            recent = inMonth.take(500).map(::dto),
            budget_set = budgetSen != null,
        )
    }

    fun insights(weekStart: LocalDate, payments: List<Payment>): InsightsRequest =
        InsightsRequest(
            week_start = weekStart.toString(),
            transactions = payments
                .filter { it.kind == com.simplify.app.data.model.PaymentKind.Expense }
                .filter { val d = it.time.toLocalDate(); !d.isBefore(weekStart) && d.isBefore(weekStart.plusDays(7)) }
                .sortedBy { it.time }
                .map(::dto),
        )

    /** Human-readable scope survives saving/retrying a chat without a backend API change. */
    fun weekQuestion(question: String, start: LocalDate) = "$question\nPeriod: $start to ${start.plusDays(6)}"

    fun weekStart(question: String): LocalDate? {
        val match = Regex("""\nPeriod: (\d{4}-\d{2}-\d{2}) to (\d{4}-\d{2}-\d{2})$""").find(question) ?: return null
        return runCatching { LocalDate.parse(match.groupValues[1]).takeIf { it.plusDays(6) == LocalDate.parse(match.groupValues[2]) } }.getOrNull()
    }

    fun askWeek(question: String, payments: List<Payment>, start: LocalDate): AskRequest {
        val inWeek = payments.filter { it.kind == com.simplify.app.data.model.PaymentKind.Expense }.filter { val day = it.time.toLocalDate(); !day.isBefore(start) && day.isBefore(start.plusDays(7)) }.sortedByDescending { it.time }
        return AskRequest(
            question = "$question\nThe supplied spending totals and recent records cover only this seven-day period, not a full month. No weekly budget is configured.",
            month = YearMonth.from(start).toString(), budget = 0.0,
            spent = rm(inWeek.sumOf { it.amountSen }), days_left = 0,
            by_category = (Category.entries + inWeek.map { it.category }).distinct().mapNotNull { c ->
                val spent = inWeek.filter { it.category == c }.sumOf { it.amountSen }
                if (spent == 0L) null else CategorySpendDto(c.name, rm(spent), 0.0, limit_set = false)
            },
            recent = inWeek.take(500).map(::dto), budget_set = false,
        )
    }
}
