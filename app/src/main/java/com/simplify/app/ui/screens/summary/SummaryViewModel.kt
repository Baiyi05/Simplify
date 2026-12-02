package com.simplify.app.ui.screens.summary

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.demo.DemoScenarioStore
import com.simplify.app.data.fake.Budget
import com.simplify.app.data.fake.FakeBudgetStore
import com.simplify.app.data.fake.FakeSummaryData
import com.simplify.app.data.fake.MonthSummary
import com.simplify.app.data.model.Category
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
    /** Changes when a different month or demo state is shown; the screen scrolls to top. */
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
    ) : SummaryUiState
}

class SummaryViewModel : ViewModel() {
    private val selectedMonth = MutableStateFlow(FakeSummaryData.currentMonth)

    val state: StateFlow<SummaryUiState> =
        combine(DemoScenarioStore.scenario, selectedMonth, FakeBudgetStore.budget, SummaryStateFactory::build)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                SummaryStateFactory.build(DemoScenarioStore.scenario.value, selectedMonth.value, FakeBudgetStore.budget.value),
            )

    fun selectMonth(month: YearMonth) {
        selectedMonth.value = month
    }
}

/** Turns month data into what the Summary shows. Pure, so it is unit-tested. */
object SummaryStateFactory {
    fun build(scenario: DemoScenario, month: YearMonth, budget: Budget = Budget.DEMO): SummaryUiState {
        val today = FakeSummaryData.today
        val current = FakeSummaryData.currentMonth
        val headerMonth = current.format(SHORT).uppercase(Locale.ENGLISH)
        val summary = FakeSummaryData.summary(scenario, month, budget)
            ?: return SummaryUiState.FirstRun(
                "$scenario-$month", headerMonth, current.format(LONG), current.format(NAME),
                budget = budget.monthlySen?.let { "RM " + Money.formatShort(it) },
            )

        val isCurrent = month == current
        val daysLeft = if (isCurrent) ChronoUnit.DAYS.between(today, month.atEndOfMonth()).toInt() else 0
        val status = budgetStatus(summary.spentSen, summary.budgetSen)
        val leftSen = summary.budgetSen - summary.spentSen

        return SummaryUiState.Content(
            contentKey = "$scenario-$month",
            headerMonth = headerMonth,
            monthTitle = month.format(LONG),
            monthName = month.format(NAME),
            day = today.dayOfMonth,
            daysInMonth = current.lengthOfMonth(),
            amount = Money.format(summary.spentSen),
            status = status,
            stats = listOf(
                if (leftSen >= 0) StatUi(Money.format(leftSen), StatKind.Left) else StatUi(Money.format(-leftSen), StatKind.Over),
                StatUi(Money.formatShort(summary.budgetSen), StatKind.Budget),
                if (isCurrent) StatUi(daysLeft.toString(), StatKind.DaysLeft) else StatUi(summary.payments.toString(), StatKind.Payments),
            ),
            rows = rows(summary),
            callout = if (isCurrent) callout(summary, status, daysLeft) else null,
            lastWeekRange = summary.lastWeekRange.takeIf { isCurrent },
            lastWeekAmount = summary.lastWeekSen?.let { "RM " + Money.format(it) }.takeIf { isCurrent },
            months = FakeSummaryData.months(scenario).map { MonthOption(it, it.format(LONG)) },
            selectedMonth = month,
        )
    }

    private fun rows(summary: MonthSummary): List<CategoryRowUi> {
        val shown = summary.categories.filter { it.spentSen > 0 }.sortedByDescending { it.spentSen }
        val max = shown.maxOfOrNull { it.spentSen } ?: return emptyList()
        return shown.map {
            val st = budgetStatus(it.spentSen, it.limitSen)
            CategoryRowUi(
                category = it.category,
                amount = Money.format(it.spentSen),
                status = st,
                shareOfSpending = it.spentSen.toFloat() / max,
                overByRm = if (st.level == BudgetLevel.Over) Money.wholeRm(it.spentSen - it.limitSen) else null,
            )
        }
    }

    private fun callout(summary: MonthSummary, status: BudgetStatus, daysLeft: Int): CalloutUi? {
        val left = summary.budgetSen - summary.spentSen
        return when (status.level) {
            BudgetLevel.OnTrack -> summary.note?.let { CalloutUi.Note(it) }
            BudgetLevel.NearLimit -> CalloutUi.Near(
                status.percent, daysLeft,
                Money.wholeRm(if (daysLeft > 0) left / daysLeft else left),
            )
            BudgetLevel.LimitReached -> CalloutUi.Reached(daysLeft)
            BudgetLevel.Over -> CalloutUi.Over(Money.format(-left), daysLeft, summary.note)
        }
    }

    private val SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
    private val LONG: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    private val NAME: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
}
