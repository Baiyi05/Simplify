package com.simplify.app.ui.screens.summary

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.model.Budget
import com.simplify.app.data.model.BudgetBook
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.ui.screens.ask.WeekMath
import java.time.LocalDate
import com.simplify.app.ui.theme.BudgetLevel
import com.simplify.app.ui.theme.BudgetStatus
import com.simplify.app.ui.theme.budgetStatus
import com.simplify.app.util.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class StatKind { Left, Over, Budget, DaysLeft, Payments }

@Immutable
data class StatUi(val value: String, val kind: StatKind)

@Immutable
data class CategoryRowUi(
    val category: Category,
    val amount: String,
    val status: BudgetStatus,
    val shareOfSpending: Float,
    val overByRm: String?,
)

/** The red callout under "Where it went". Wording lives in strings.xml. */
sealed interface CalloutUi {
    data class Note(val text: String) : CalloutUi
    data class Near(val percent: Int, val daysLeft: Int, val perDayRm: String) : CalloutUi
    data class Reached(val daysLeft: Int) : CalloutUi
    data class Over(val overBy: String, val daysLeft: Int, val note: String?) : CalloutUi
}

@Immutable
data class MonthOption(val month: YearMonth, val label: String)

sealed interface SummaryUiState {
    /** Changes when a different month or budget is shown; the screen scrolls to top. */
    val contentKey: String

    /** Month short label for the header, e.g. "NOV 2026". */
    val headerMonth: String
    val monthTitle: String
    val monthName: String

    data class Content(
        override val contentKey: String,
        override val headerMonth: String,
        override val monthTitle: String,
        override val monthName: String,
        val day: Int,
        val daysInMonth: Int,
        val amount: String,
        val status: BudgetStatus,
        val stats: List<StatUi>,
        val rows: List<CategoryRowUi>,
        val callout: CalloutUi?,
        val lastWeekRange: String?,
        val lastWeekAmount: String?,
        val months: List<MonthOption>,
        val selectedMonth: YearMonth,
    ) : SummaryUiState

    data class FirstRun(
        override val contentKey: String,
        override val headerMonth: String,
        override val monthTitle: String,
        override val monthName: String,
        /** "RM 1,200" once the user has saved a budget; null = NOT SET. */
        val budget: String? = null,
        /** Spent this month ("0.00" for a new account). */
        val amount: String = "0.00",
    ) : SummaryUiState
}

class SummaryViewModel(private val repo: AccountRepository = Accounts.current) : ViewModel() {
    private val selectedMonth = MutableStateFlow(repo.currentMonth())

    /** Live: any payment or budget change anywhere shows here at once. */
    val state: StateFlow<SummaryUiState> =
        combine(repo.payments, repo.budgets, selectedMonth) { p, b, m -> SummaryStateFactory.build(p, b, m, repo.today()) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                SummaryStateFactory.build(repo.payments.value, repo.budgets.value, selectedMonth.value, repo.today()),
            )

    fun selectMonth(month: YearMonth) {
        selectedMonth.value = month
    }
}

/** Turns the account's payments and budgets into what the Summary shows. Pure, so it is unit-tested. */
object SummaryStateFactory {
    fun build(payments: List<Payment>, budgets: BudgetBook, month: YearMonth, today: LocalDate): SummaryUiState {
        val current = YearMonth.from(today)
        val headerMonth = current.format(SHORT).uppercase(Locale.ENGLISH)
        val budget = budgets.forMonth(month)
        val inMonth = payments.filter { YearMonth.from(it.time) == month }
        val spentSen = inMonth.sumOf { it.amountSen }
        val key = "$month-${budget.monthlySen}"

        // A new account (no payments yet) or no budget: the first-run receipt.
        val budgetSen = budget.monthlySen
        if (payments.isEmpty() || budgetSen == null) {
            return SummaryUiState.FirstRun(
                key, headerMonth, current.format(LONG), current.format(NAME),
                budget = budgetSen?.let { "RM " + Money.formatShort(it) },
                amount = Money.format(payments.filter { YearMonth.from(it.time) == current }.sumOf { it.amountSen }),
            )
        }

        val isCurrent = month == current
        val daysLeft = if (isCurrent) ChronoUnit.DAYS.between(today, month.atEndOfMonth()).toInt() else 0
        val status = budgetStatus(spentSen, budgetSen)
        val leftSen = budgetSen - spentSen
        val lastWeekStart = WeekMath.lastWeekStart(today)
        val lastWeekSen = payments.filter { it.time.toLocalDate() in lastWeekStart..lastWeekStart.plusDays(6) }.sumOf { it.amountSen }

        return SummaryUiState.Content(
            contentKey = key,
            headerMonth = headerMonth,
            monthTitle = month.format(LONG),
            monthName = month.format(NAME),
            day = today.dayOfMonth,
            daysInMonth = current.lengthOfMonth(),
            amount = Money.format(spentSen),
            status = status,
            stats = listOf(
                if (leftSen >= 0) StatUi(Money.format(leftSen), StatKind.Left) else StatUi(Money.format(-leftSen), StatKind.Over),
                StatUi(Money.formatShort(budgetSen), StatKind.Budget),
                if (isCurrent) StatUi(daysLeft.toString(), StatKind.DaysLeft) else StatUi(inMonth.size.toString(), StatKind.Payments),
            ),
            rows = rows(inMonth, budget),
            callout = if (isCurrent) callout(payments, month, today, status, leftSen, daysLeft) else null,
            lastWeekRange = weekRange(lastWeekStart).takeIf { isCurrent && lastWeekSen > 0 },
            lastWeekAmount = ("RM " + Money.format(lastWeekSen)).takeIf { isCurrent && lastWeekSen > 0 },
            months = (payments.map { YearMonth.from(it.time) } + current).distinct().sortedDescending().map { MonthOption(it, it.format(LONG)) },
            selectedMonth = month,
        )
    }

    private fun rows(inMonth: List<Payment>, budget: Budget): List<CategoryRowUi> {
        val spent = inMonth.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amountSen } }.filterValues { it > 0 }
        val max = spent.values.maxOrNull() ?: return emptyList()
        return spent.entries.sortedByDescending { it.value }.map { (c, s) ->
            val limit = budget.limit(c)
            // No limit set: no warning colour, the bar just shows its share of spending.
            val st = if (limit == null) budgetStatus(0, 1) else budgetStatus(s, limit)
            CategoryRowUi(
                category = c,
                amount = Money.format(s),
                status = st,
                shareOfSpending = s.toFloat() / max,
                overByRm = if (limit != null && st.level == BudgetLevel.Over) Money.wholeRm(s - limit) else null,
            )
        }
    }

    private fun callout(payments: List<Payment>, month: YearMonth, today: LocalDate, status: BudgetStatus, leftSen: Long, daysLeft: Int): CalloutUi? =
        when (status.level) {
            BudgetLevel.OnTrack -> SummaryNotes.onTrack(payments, today)?.let { CalloutUi.Note(it) }
            BudgetLevel.NearLimit -> CalloutUi.Near(
                status.percent, daysLeft,
                Money.wholeRm(if (daysLeft > 0) leftSen / daysLeft else leftSen),
            )
            BudgetLevel.LimitReached -> CalloutUi.Reached(daysLeft)
            BudgetLevel.Over -> CalloutUi.Over(Money.format(-leftSen), daysLeft, SummaryNotes.wentUp(payments, month))
        }

    /** "16–22 NOV", or "30 NOV–6 DEC" across months. */
    private fun weekRange(start: LocalDate): String {
        val end = start.plusDays(6)
        val mon = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
        val text = if (start.month == end.month) "${start.dayOfMonth}–${end.dayOfMonth} ${end.format(mon)}"
        else "${start.dayOfMonth} ${start.format(mon)}–${end.dayOfMonth} ${end.format(mon)}"
        return text.uppercase(Locale.ENGLISH)
    }

    private val SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
    private val LONG: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    private val NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
}

/** The plain-language line in the Summary callout, worked out from the payments (always true). */
object SummaryNotes {
    private val names = mapOf(
        Category.Food to "food", Category.Transport to "Grab", Category.Toll to "toll",
        Category.Shopping to "shopping", Category.Bills to "bills", Category.Other to "other spending",
    )

    private fun name(c: Category) = names.getValue(c)
    private fun cap(s: String) = s.replaceFirstChar { it.uppercase() }

    /**
     * "Toll is 2× your usual this week." The last 7 days against the 3 weeks before; only
     * when a category is at least 1.5× its usual and RM 10 or more.
     */
    fun spike(payments: List<Payment>, today: LocalDate): String? {
        fun sum(c: Category, from: LocalDate, to: LocalDate) =
            payments.filter { it.category == c && it.time.toLocalDate() in from..to }.sumOf { it.amountSen }
        return Category.entries.mapNotNull { c ->
            val week = sum(c, today.minusDays(6), today)
            val usual = sum(c, today.minusDays(27), today.minusDays(7)) / 3.0
            if (usual <= 0 || week < 1_000 || week < usual * 1.5) null else c to week / usual
        }.maxByOrNull { it.second }?.let { (c, ratio) ->
            val half = Math.round(ratio * 2) / 2.0
            val times = if (half % 1.0 == 0.0) half.toLong().toString() else half.toString()
            "${cap(name(c))} is $times× your usual this week."
        }
    }

    /** On track: a spending spike if there is one, else this week's biggest payment. */
    fun onTrack(payments: List<Payment>, today: LocalDate): String? = spike(payments, today) ?: biggestThisWeek(payments, today)

    /** "Biggest payment this week: Unifi, RM 100.00." (the last 7 days) */
    fun biggestThisWeek(payments: List<Payment>, today: LocalDate): String? =
        payments.filter { it.time.toLocalDate() in today.minusDays(6)..today }.maxByOrNull { it.amountSen }
            ?.let { "Biggest payment this week: ${it.merchant}, RM ${Money.format(it.amountSen)}." }

    /** "Toll and food went up the most." Against the month before. */
    fun wentUp(payments: List<Payment>, month: YearMonth): String? {
        fun totals(m: YearMonth) = payments.filter { YearMonth.from(it.time) == m }.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amountSen } }
        val now = totals(month)
        val before = totals(month.minusMonths(1))
        if (before.isEmpty()) return null
        val up = Category.entries.map { it to (now[it] ?: 0L) - (before[it] ?: 0L) }.filter { it.second > 0 }.sortedByDescending { it.second }
        return when (up.size) {
            0 -> null
            1 -> "${cap(name(up[0].first))} went up the most."
            else -> "${cap(name(up[0].first))} and ${name(up[1].first)} went up the most."
        }
    }
}
