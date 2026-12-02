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
        val inMonth = payments.filter { YearMonth.from(it.time) == month }.sortedByDescending { it.time }
        val byCat = Category.entries.mapNotNull { c ->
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
                .filter { val d = it.time.toLocalDate(); !d.isBefore(weekStart) && d.isBefore(weekStart.plusDays(7)) }
                .sortedBy { it.time }
                .map(::dto),
        )
}
