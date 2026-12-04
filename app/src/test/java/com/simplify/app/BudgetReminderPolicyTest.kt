package com.simplify.app

import com.simplify.app.data.model.*
import com.simplify.app.data.reminders.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth

class BudgetReminderPolicyTest {
    @Test fun customCategoryAndSplitPaymentNamesStayAccurateInSundaySummary() {
        val sunday = LocalDateTime.of(2026, 12, 6, 20, 30)
        val category = Category("custom_pets")
        val a = payment(7000, sunday.minusHours(2)).copy(category = category, splitGroup = "split-one")
        val b = a.copy(id = 2, amountSen = 3000)
        val income = a.copy(id = 3, amountSen = 20000, kind = PaymentKind.Income, splitGroup = null)
        val reminder = BudgetReminderPolicy.due(sunday, listOf(a, b, income), BudgetBook(), AccountSettings(alertAt80 = false)) { "Pet care" }.single()
        assertTrue(reminder.body.contains("RM 100.00 across 1 payment"))
        assertTrue(reminder.body.contains("Top category: Pet care"))
        assertFalse(reminder.body.contains("custom_pets"))
    }
    private val now = LocalDateTime.of(2026, 12, 4, 12, 0)
    private fun payment(sen: Long, time: LocalDateTime = now) = Payment(1, "Cafe", sen, Category.Food, time, "", PaymentSource.Manual)
    private fun budget(sen: Long?) = BudgetBook(mapOf(YearMonth.from(now) to Budget(sen, emptyMap())))
    @Test fun exactEightyPercentAndOverBudgetTriggerButBelowDoesNot() {
        assertTrue(BudgetReminderPolicy.due(now, listOf(payment(7999)), budget(10000), AccountSettings()).isEmpty())
        val alert = BudgetReminderPolicy.due(now, listOf(payment(8000)), budget(10000), AccountSettings()).single()
        assertTrue(alert.title.contains("80%"))
        assertTrue(alert.body.contains("80.00 of RM 100.00"))
        assertTrue(BudgetReminderPolicy.due(now, listOf(payment(15000)), budget(10000), AccountSettings()).single().title.contains("150%"))
    }
    @Test fun unsetZeroDisabledAndPreviousMonthsAreHandledSeparately() {
        assertTrue(BudgetReminderPolicy.due(now, listOf(payment(100)), budget(null), AccountSettings()).isEmpty())
        assertTrue(BudgetReminderPolicy.due(now, emptyList(), budget(0), AccountSettings()).isEmpty())
        assertEquals(ReminderKind.Budget80, BudgetReminderPolicy.due(now, listOf(payment(100)), budget(0), AccountSettings()).single().kind)
        assertTrue(BudgetReminderPolicy.due(now, listOf(payment(10000)), budget(10000), AccountSettings(alertAt80 = false)).isEmpty())
        assertTrue(BudgetReminderPolicy.due(now, listOf(payment(10000, now.minusMonths(1))), budget(10000), AccountSettings()).isEmpty())
    }
    @Test fun carriedBudgetAndFractionalSenThresholdsStayExact() {
        val carried = BudgetBook(mapOf(YearMonth.from(now).minusMonths(1) to Budget(101, emptyMap())))
        assertTrue(BudgetReminderPolicy.due(now, listOf(payment(80)), carried, AccountSettings()).isEmpty())
        assertEquals(1, BudgetReminderPolicy.due(now, listOf(payment(81)), carried, AccountSettings()).size)
    }
    @Test fun sundaySummaryRunsFromTwentyAndExcludesOtherWeeksAndFutureTransactions() {
        val sunday = LocalDateTime.of(2026, 12, 6, 20, 0)
        val rows = listOf(payment(1000, sunday.minusDays(6)), payment(2500, sunday.minusHours(1)),
            payment(9900, sunday.minusDays(7)), payment(8800, sunday.plusHours(2)))
        assertTrue(BudgetReminderPolicy.due(sunday.minusMinutes(1), rows, BudgetBook(), AccountSettings()).isEmpty())
        val summary = BudgetReminderPolicy.due(sunday, rows, BudgetBook(), AccountSettings()).single()
        assertEquals("sunday:2026-11-30", summary.key)
        assertTrue(summary.body.contains("RM 35.00 across 2 payments"))
        assertTrue(summary.body.contains("so far"))
        assertTrue(BudgetReminderPolicy.due(sunday, rows, BudgetBook(), AccountSettings(sundaySummary = false)).isEmpty())
    }
    @Test fun delayedSundayDeliveryHasOneDayGraceWithoutIncludingMonday() {
        val monday = LocalDateTime.of(2026, 12, 7, 9, 0)
        val rows = listOf(payment(1000, monday.minusDays(1)), payment(9999, monday))
        val summary = BudgetReminderPolicy.due(monday, rows, BudgetBook(), AccountSettings()).single()
        assertTrue(summary.body.contains("RM 10.00 across 1 payment"))
        assertTrue(summary.body.contains("completed week"))
        assertTrue(BudgetReminderPolicy.due(monday.withHour(20), rows, BudgetBook(), AccountSettings()).isEmpty())
    }
}
