package com.simplify.app

import com.simplify.app.data.ai.*
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.ui.screens.add.ImportPlanner
import com.simplify.app.ui.screens.budget.BudgetMath
import com.simplify.app.ui.screens.ask.WeekMath
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class LogicAuditTest {
    @Test fun quickAddRejectsMalformedThousandsSeparators() {
        assertEquals(123450L, com.simplify.app.ui.screens.spending.parseSen("RM 1,234.50"))
        for (invalid in listOf("1,2", "12,34", "1,,000", "-12.00")) assertNull(invalid, com.simplify.app.ui.screens.spending.parseSen(invalid))
    }

    @Test fun askingAboutLastWeekAcrossMonthBoundaryUsesThatWeekAndNoMonthlyAllowance() {
        val start = LocalDate.of(2026, 11, 23)
        val question = AiRequestBuilder.weekQuestion("How did last week go?", start)
        assertEquals(start, AiRequestBuilder.weekStart(question))
        val payments = listOf(
            Payment(1, "Last week cafe", 1250, Category.Food, start.atTime(12, 0)),
            Payment(2, "This month", 5000, Category.Shopping, LocalDate.of(2026, 12, 1).atStartOfDay()),
            Payment(3, "Earlier", 600, Category.Toll, start.minusDays(1).atStartOfDay()),
        )
        val request = AiRequestBuilder.askWeek(question, payments, start)
        assertEquals(12.5, request.spent, 0.0)
        assertEquals("Last week cafe", request.recent.single().merchant)
        assertFalse(request.budget_set)
        assertFalse(request.by_category.single().limit_set)
        assertNull(AiRequestBuilder.weekStart("How did last week go?"))
        assertNull(AiRequestBuilder.weekStart("Question\nPeriod: 2026-11-23 to 2026-12-12"))
    }

    @Test fun unsetBudgetAndLimitsAreDistinctFromAnExplicitZero() {
        val day = LocalDate.of(2026, 11, 24)
        val payment = Payment(1, "Cafe", 1250, Category.Food, day.atTime(12, 0))
        val missing = AiRequestBuilder.ask("overview", listOf(payment), day, null) { null }
        assertFalse(missing.budget_set)
        assertFalse(missing.by_category.single().limit_set)
        val zero = AiRequestBuilder.ask("overview", listOf(payment), day, 0) { 0 }
        assertTrue(zero.budget_set)
        assertTrue(zero.by_category.all { it.limit_set })
    }

    @Test fun askCapsRecentRowsButKeepsFullMonthTotals() {
        val day = LocalDate.of(2026, 11, 24)
        val payments = (1..600).map { Payment(it.toLong(), "Cafe", 100, Category.Food, day.atStartOfDay()) }
        val request = AiRequestBuilder.ask("overview", payments, day, 120_000) { 40_000 }
        assertEquals(500, request.recent.size)
        assertEquals(600.0, request.spent, 0.0)
        assertEquals(600.0, request.by_category.first { it.category == "Food" }.spent, 0.0)
    }

    @Test fun budgetAmountsDoNotSilentlyDropSignsOrDecimalPoints() {
        assertEquals(120_000L, BudgetMath.parseRm("RM 1,200"))
        assertEquals(0L, BudgetMath.parseRm("0"))
        for (invalid in listOf("-50", "12.50", "abc1200", "1,2", "100000000")) assertNull(invalid, BudgetMath.parseRm(invalid))
    }

    @Test fun rememberedMerchantRuleAppliesToStatementImports() {
        val response = ParseStatementResponse(listOf(TransactionDto("2026-11-19", "Cafe", 12.5, "Other")), emptyList())
        val plan = ImportPlanner.plan(response, emptyList(), "statement.pdf") { if (it == "Cafe") Category.Food else null }
        assertEquals(Category.Food, plan.sorted.single().category)
    }

    @Test fun noSpendingWeekDoesNotClaimMondayWasTheBiggestDay() {
        val week = WeekMath.numbers(emptyList(), LocalDate.of(2026, 11, 16))
        assertEquals("—", week.topDayName)
        assertTrue(week.bars.none { it.top })
    }

    @Test fun csvNeutralizesFormulasHiddenBehindWhitespace() {
        assertEquals("'  =1+1", com.simplify.app.util.PaymentsCsv.cell("  =1+1"))
        assertEquals("'\t@SUM(A1)", com.simplify.app.util.PaymentsCsv.cell("\t@SUM(A1)"))
        assertEquals("\"A\rB\"", com.simplify.app.util.PaymentsCsv.cell("A\rB"))
    }
}
