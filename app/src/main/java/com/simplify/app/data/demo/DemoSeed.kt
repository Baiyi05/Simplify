package com.simplify.app.data.demo

import com.simplify.app.data.model.Budget
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Category.Companion.Bills
import com.simplify.app.data.model.Category.Companion.Food
import com.simplify.app.data.model.Category.Companion.Other
import com.simplify.app.data.model.Category.Companion.Shopping
import com.simplify.app.data.model.Category.Companion.Toll
import com.simplify.app.data.model.Category.Companion.Transport
import com.simplify.app.data.model.Payment
import com.simplify.app.data.model.PaymentSource
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** Which version of this month the demo shows (Settings › Demo data). */
enum class DemoScenario { OnTrack, NearLimit, Over, FirstRun }

/**
 * What "Try the demo account" puts in the demo database:
 *  - the 46 November payments from the design ([DemoPayments]),
 *  - October (calm, 60 % of the budget) and September (84 %, near the limit) for the Month picker,
 *  - budgets for all three months.
 * Settings › Demo data rebuilds it in another state: Near limit and Over budget add the
 * design boards' extra payments (58 and 64 payments in November); First run is empty.
 */
object DemoSeed {
    /** The design's "today": 24 Nov 2026 (DAY 24 / 30). The demo account's clock stays on it. */
    val TODAY: LocalDate = LocalDate.of(2026, 11, 24)
    val NOVEMBER: YearMonth = YearMonth.from(TODAY)
    val OCTOBER: YearMonth = NOVEMBER.minusMonths(1)
    val SEPTEMBER: YearMonth = NOVEMBER.minusMonths(2)

    fun payments(s: DemoScenario): List<Payment> = when (s) {
        DemoScenario.FirstRun -> emptyList()
        DemoScenario.OnTrack -> base
        DemoScenario.NearLimit -> base + nearExtras
        DemoScenario.Over -> base + overExtras
    }

    fun budgets(s: DemoScenario): Map<YearMonth, Budget> {
        if (s == DemoScenario.FirstRun) return emptyMap()
        // The boards' near/over states have the RM 180 assigned to Other.
        val november = if (s == DemoScenario.OnTrack) Budget.DEMO else ALL_ASSIGNED
        return mapOf(SEPTEMBER to ALL_ASSIGNED, OCTOBER to ALL_ASSIGNED, NOVEMBER to november)
    }

    /** RM 1,200 with every ringgit assigned (Other RM 180). */
    private val ALL_ASSIGNED = Budget.DEMO.copy(limits = Budget.DEMO.limits + (Other to 18_000L))

    private val base: List<Payment> by lazy { DemoPayments.november + DemoPayments.earlier + october + september }

    // ---- Earlier months (category totals chosen to differ; unit-tested) ----

    private val october: List<Payment> by lazy {
        spread(OCTOBER, Food, 28_000, 15, 1) +
            spread(OCTOBER, Transport, 11_350, 6, 2) + // + the 16.50 Grab ride in DemoPayments.earlier = 130.00
            fixed(OCTOBER, Bills, 3, 9, "Unifi", 10_000) +
            spread(OCTOBER, Shopping, 7_500, 4, 3) +
            spread(OCTOBER, Other, 7_500, 5, 4) +
            spread(OCTOBER, Toll, 6_000, 6, 5)
    }

    private val september: List<Payment> by lazy {
        spread(SEPTEMBER, Food, 35_200, 18, 6) +
            spread(SEPTEMBER, Other, 16_600, 7, 7) +
            spread(SEPTEMBER, Transport, 15_000, 8, 8) +
            fixed(SEPTEMBER, Bills, 3, 9, "Unifi", 10_000) + fixed(SEPTEMBER, Bills, 12, 10, "TNB", 5_000) +
            spread(SEPTEMBER, Shopping, 10_000, 5, 9) +
            spread(SEPTEMBER, Toll, 9_000, 9, 10)
    }

    // ---- The design boards' other November states, dated 1–15 Nov so the top of Spending and Last week stay as designed ----

    private val nearExtras: List<Payment> by lazy {
        spread(NOVEMBER, Food, 7_760, 5, 11, days = 1..15) +
            spread(NOVEMBER, Transport, 1_200, 1, 12, days = 1..15) +
            fixed(NOVEMBER, Bills, 14, 9, "TNB", 5_000) +
            spread(NOVEMBER, Toll, 2_180, 2, 13, days = 1..15) +
            spread(NOVEMBER, Other, 10_000, 3, 14, days = 1..15)
    }

    private val overExtras: List<Payment> by lazy {
        spread(NOVEMBER, Food, 8_000, 5, 15, days = 1..15) +
            spread(NOVEMBER, Transport, 5_200, 4, 16, days = 1..15) +
            spread(NOVEMBER, Toll, 11_380, 5, 17, days = 1..15) +
            fixed(NOVEMBER, Bills, 14, 9, "Air Selangor", 4_000) +
            spread(NOVEMBER, Other, 14_000, 3, 18, days = 1..15)
    }

    private val merchants = mapOf(
        Food to listOf("Mamak Ali Corner", "Kopitiam Lim", "Nasi Kandar Pelita", "Restoran Mamak Bistro", "Tealive SS15", "Mamak Sri Ganesh"),
        Transport to listOf("Grab", "LRT Reload", "Petronas Subang Jaya"),
        Toll to listOf("PLUS Toll", "Parking Sunway Pyramid", "LDP Toll", "SMART Tunnel"),
        Shopping to listOf("AEON Big Subang", "Watsons SS15", "Mr DIY"),
        Other to listOf("Guardian Pharmacy", "Popular Bookstore", "GSC Cinema"),
    )
    private val hours = mapOf(Food to listOf(8, 13, 20), Transport to listOf(8, 18), Toll to listOf(9, 17), Shopping to listOf(21), Other to listOf(16))

    /**
     * [total] sen split into [n] payments of different sizes (whole 10 sen, the last one takes
     * the rest), spread over the month. Deterministic: the same seed always gives the same list.
     */
    private fun spread(month: YearMonth, c: Category, total: Long, n: Int, seed: Int, days: IntRange = 1..month.lengthOfMonth()): List<Payment> {
        val weights = (0 until n).map { 3 + (it * 7 + seed) % 5 }
        val parts = weights.dropLast(1).map { total * it / weights.sum() / 10 * 10 }
        val amounts = parts + (total - parts.sum())
        val span = days.last - days.first + 1
        val names = merchants.getValue(c)
        val hrs = hours.getValue(c)
        return amounts.mapIndexed { i, sen ->
            val day = days.first + (i * span / n + seed) % span
            val time = LocalDateTime.of(month.year, month.month, day, hrs[(i + seed) % hrs.size], (i * 17 + seed * 7) % 60)
            Payment(0, names[(i + seed) % names.size], sen, c, time, "", if (i % 3 == 0) PaymentSource.Statement else PaymentSource.AutoLog)
        }
    }

    private fun fixed(month: YearMonth, c: Category, day: Int, hour: Int, merchant: String, sen: Long) =
        listOf(Payment(0, merchant, sen, c, LocalDateTime.of(month.year, month.month, day, hour, 0), "", PaymentSource.AutoLog))
}
