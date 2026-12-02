package com.simplify.app

import com.simplify.app.data.ai.QuickAddParser
import com.simplify.app.data.fake.FakePayments
import com.simplify.app.data.model.Category
import com.simplify.app.ui.screens.spending.SpendingFilter
import com.simplify.app.ui.screens.spending.SpendingItem
import com.simplify.app.ui.screens.spending.SpendingViewModel
import com.simplify.app.ui.screens.spending.parseSen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class FakePaymentsTest {
    private val nov = FakePayments.november

    @Test fun has46Payments() = assertEquals(46, nov.size)

    @Test fun categoryTotalsMatchSummary() {
        val totals = nov.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amountSen } }
        assertEquals(31_240L, totals[Category.Food])
        assertEquals(18_400L, totals[Category.Transport])
        assertEquals(15_000L, totals[Category.Shopping])
        assertEquals(10_000L, totals[Category.Bills])
        assertEquals(9_620L, totals[Category.Toll])
        assertEquals(84_260L, nov.sumOf { it.amountSen })
    }

    @Test fun lastWeekIs309_40() {
        val week = nov.filter { it.time.toLocalDate() in LocalDate.of(2026, 11, 16)..LocalDate.of(2026, 11, 22) }
        assertEquals(30_940L, week.sumOf { it.amountSen })
    }

    @Test fun fourteenMamakVisits() = assertEquals(14, nov.count { it.merchant.contains("Mamak") })

    @Test fun threeEarlierShopee() = assertEquals(4, nov.count { it.merchant == "Shopee" })

    @Test fun topOfListIsTheDesign() {
        val top = nov.sortedByDescending { it.time }.take(9).map { it.merchant to it.amountSen }
        assertEquals(
            listOf(
                "Mamak Ali Corner" to 650L, "Grab" to 1420L, "Kopitiam Lim" to 900L, "Shopee" to 4200L,
                "PLUS Toll" to 2380L, "Parking Sunway Pyramid" to 500L, "7-Eleven Jalan SS15" to 890L,
                "Unifi" to 10_000L, "LRT Reload" to 2000L,
            ),
            top,
        )
    }

    @Test fun importSampleIs11In5Categories() {
        val batch = FakePayments.importSample()
        assertEquals(11, batch.size)
        assertEquals(5, batch.map { it.category }.distinct().size)
    }
}

class QuickAddParserTest {
    private val now = LocalDateTime.of(2026, 11, 24, 12, 30)

    @Test fun designExample() {
        val r = QuickAddParser.parse("teh tarik + roti canai 6.50 at mamak this morning", now)
        assertEquals(6.50, r.amount!!, 0.0)
        assertEquals("Mamak", r.merchant)
        assertEquals("Food", r.category)
        assertEquals("teh tarik + roti canai", r.note)
        assertTrue(r.`when`!!.startsWith("2026-11-24T08:42"))
        assertTrue(r.missing.isEmpty())
    }

    @Test fun noAmount() {
        val r = QuickAddParser.parse("nasi lemak at mamak", now)
        assertNull(r.amount)
        assertEquals(listOf("amount"), r.missing)
        assertEquals("Mamak", r.merchant)
    }

    @Test fun sevenElevenIsNotAnAmount() {
        val r = QuickAddParser.parse("coffee at 7-Eleven", now)
        assertNull(r.amount)
    }

    @Test fun rmPrefixAndYesterday() {
        val r = QuickAddParser.parse("grab RM14.20 yesterday", now)
        assertEquals(14.20, r.amount!!, 0.0)
        assertEquals("Transport", r.category)
        assertTrue(r.`when`!!.startsWith("2026-11-23"))
    }

    @Test fun parseSenRejectsJunk() {
        assertEquals(650L, parseSen("6.50"))
        assertEquals(650L, parseSen("6.5"))
        assertEquals(120_000L, parseSen("1,200"))
        assertNull(parseSen(""))
        assertNull(parseSen("abc"))
        assertNull(parseSen("0"))
    }
}

class SpendingListTest {
    private val nov = FakePayments.november
    private val today = LocalDate.of(2026, 11, 24)

    @Test fun groupsByDayWithTodayFirst() {
        val items = SpendingViewModel.items(nov, "", SpendingFilter.All, today)
        val first = items.first() as SpendingItem.Day
        assertTrue(first.isToday)
        assertEquals("24 NOV", first.date)
        assertEquals("6.50", first.total)
        val second = items.filterIsInstance<SpendingItem.Day>()[1]
        assertEquals("MON", second.weekday)
        assertEquals("23.20", second.total)
    }

    @Test fun moreMeansNotFoodOrTransport() {
        val rows = SpendingViewModel.items(nov, "", SpendingFilter.More, today).filterIsInstance<SpendingItem.Row>()
        assertTrue(rows.none { it.category == Category.Food || it.category == Category.Transport })
        assertEquals(nov.count { it.category != Category.Food && it.category != Category.Transport }, rows.size)
    }

    @Test fun searchMatchesMerchantOrNote() {
        val byNote = SpendingViewModel.items(nov, "phone case", SpendingFilter.All, today).filterIsInstance<SpendingItem.Row>()
        assertEquals(listOf("Shopee"), byNote.map { it.merchant })
        val byMerchant = SpendingViewModel.items(nov, "shopee", SpendingFilter.All, today).filterIsInstance<SpendingItem.Row>()
        assertEquals(4, byMerchant.size)
    }
}
