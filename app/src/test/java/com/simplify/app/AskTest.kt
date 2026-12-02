package com.simplify.app

import com.simplify.app.data.ai.AiRequestBuilder
import com.simplify.app.data.ai.FakeAiAnswers
import com.simplify.app.data.demo.DemoPayments
import com.simplify.app.data.demo.DemoSeed
import com.simplify.app.data.model.Budget
import com.simplify.app.ui.screens.ask.WeekMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AskTest {
    private val payments = DemoPayments.november + DemoPayments.earlier
    private fun request(q: String) =
        AiRequestBuilder.ask(q, payments, DemoSeed.TODAY, Budget.DEMO.monthlySen!!) { Budget.DEMO.limit(it) ?: 0L }

    @Test fun askRequest_hasTheMonthsNumbers_andOnlyAllowedFields() {
        val r = request("Where did my money go this month?")
        assertEquals("2026-11", r.month)
        assertEquals(842.60, r.spent, 0.001)
        assertEquals(1200.0, r.budget, 0.001)
        assertEquals(6, r.days_left)
        assertEquals(46, r.recent.size)                      // November only: the October Grab stays home
        // Notes never leave the phone ("phone case" is Shopee's note)
        assertTrue(r.recent.none { it.merchant.contains("phone case") })
    }

    @Test fun overview_answer_matchesTheDesign() {
        val a = FakeAiAnswers.ask(request("Where did my money go this month?"))
        assertTrue(a.answer.startsWith("You have spent RM 842.60 so far. Food & mamak"))
        assertEquals("RM 842.60", a.highlight)
        assertEquals(listOf("Food & mamak" to 312.40, "Grab & transit" to 184.00, "Shopping" to 150.00), a.table.map { it.label to it.value })
        assertEquals(46, a.based_on)
    }

    @Test fun concert_answer_matchesTheDesign() {
        val a = FakeAiAnswers.ask(request("Can I afford a RM 150 concert ticket?"))
        assertTrue(a.answer.startsWith("**Tight, but yes.** RM 357.40 left for 6 days"))
        assertEquals("about RM 17", a.highlight)
    }

    @Test fun toll_answer_usesTheRealTollDays() {
        val a = FakeAiAnswers.ask(request("How much did I spend on toll this month?"))
        assertTrue(a.answer, a.answer.contains("RM 96.20 on toll and parking"))
        assertTrue(a.answer, a.answer.contains("20 Nov: RM 28.80"))
    }

    @Test fun lastWeek_numbers() {
        val start = WeekMath.lastWeekStart(DemoSeed.TODAY)
        assertEquals(LocalDate.of(2026, 11, 16), start)
        val w = WeekMath.numbers(payments, start)
        assertEquals("16 – 22 NOV 2026", w.range)
        assertEquals("309.40", w.spent)                       // same as Summary's Last week link
        assertEquals("+25%", w.change)                       // 247.20 the week before
        assertEquals("109.70", w.topDay)
        assertEquals("Monday", w.topDayName)
        assertEquals(listOf("110", "20", "100", "9", "29", "42", "0"), w.bars.map { it.value })
        assertEquals(listOf(true, false, false, false, false, false, false), w.bars.map { it.top })
    }

    @Test fun insights_notes_areTrueForTheWeek() {
        val start = WeekMath.lastWeekStart(DemoSeed.TODAY)
        val notes = FakeAiAnswers.insights(AiRequestBuilder.insights(start, payments)).notes
        assertEquals(listOf("Toll", "Bills", "Shopping"), notes.map { it.category })
        assertEquals("Toll on 20 Nov: RM 28.80", notes[0].text)
        assertEquals("Biggest payment: Unifi, RM 100.00", notes[1].text)
    }
}
