package com.simplify.app.ui.screens.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.fake.Budget
import com.simplify.app.data.fake.FakeBudgetStore
import com.simplify.app.data.fake.FakePaymentRepository
import com.simplify.app.data.fake.FakeSummaryData
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.ui.theme.BudgetStatus
import com.simplify.app.ui.theme.budgetStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth

data class CategoryBudgetRow(val category: Category, val spentSen: Long, val limitSen: Long, val status: BudgetStatus)

data class BudgetUiState(
    val budget: Budget,
    val rows: List<CategoryBudgetRow>,
    val open: Category?,
)

/** "Budget saved. Food & mamak limit is now RM 450." with Undo. */
data class BudgetToast(val id: Long, val category: Category, val limitSen: Long, val undo: () -> Unit)

object BudgetMath {
    /** Rows in the design's order, with this month's spending. */
    fun rows(budget: Budget, payments: List<Payment>, month: YearMonth): List<CategoryBudgetRow> {
        val spent = payments.filter { YearMonth.from(it.time) == month }.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amountSen } }
        return listOf(Category.Food, Category.Transport, Category.Shopping, Category.Toll, Category.Bills, Category.Other).map { c ->
            val s = spent[c] ?: 0L
            val l = budget.limits.getValue(c)
            CategoryBudgetRow(c, s, l, budgetStatus(s, l))
        }
    }

    /** "Add to Other": put whatever isn't assigned yet on Other. */
    fun otherAfterAdding(budget: Budget): Long = budget.limits.getValue(Category.Other) + budget.unassignedSen.coerceAtLeast(0)
}

class BudgetViewModel : ViewModel() {
    private val open = MutableStateFlow<Category?>(Category.Food) // design: Food starts open

    val state: StateFlow<BudgetUiState> =
        combine(FakeBudgetStore.budget, FakePaymentRepository.payments, open) { b, p, o ->
            BudgetUiState(b, BudgetMath.rows(b, p, FakeSummaryData.currentMonth), o)
        }.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5_000),
            BudgetUiState(FakeBudgetStore.budget.value, BudgetMath.rows(FakeBudgetStore.budget.value, FakePaymentRepository.payments.value, FakeSummaryData.currentMonth), Category.Food),
        )

    private val _toast = MutableStateFlow<BudgetToast?>(null)
    val toast: StateFlow<BudgetToast?> = _toast.asStateFlow()
    private var nextToast = 1L

    fun toggle(c: Category) { open.value = if (open.value == c) null else c }

    /** −50 / +50 / Add to Other: saved straight away, with a toast and Undo. */
    fun setLimit(c: Category, sen: Long) {
        val v = sen.coerceAtLeast(0)
        val undo = FakeBudgetStore.setLimit(c, v)
        _toast.value = BudgetToast(nextToast++, c, v, undo)
    }

    /** Typing in a limit field: saved quietly (no toast for every keystroke). */
    fun typeLimit(c: Category, text: String) {
        val digits = text.filter(Char::isDigit)
        FakeBudgetStore.setLimit(c, (digits.toLongOrNull() ?: 0L).coerceAtMost(9_999_999) * 100)
    }

    fun typeMonthly(text: String) {
        val digits = text.filter(Char::isDigit)
        FakeBudgetStore.setMonthly((digits.toLongOrNull() ?: 0L).coerceAtMost(9_999_999) * 100)
    }

    fun addToOther() = setLimit(Category.Other, BudgetMath.otherAfterAdding(state.value.budget))

    fun setAlertAt80(on: Boolean) = FakeBudgetStore.setAlertAt80(on)
    fun setSundaySummary(on: Boolean) = FakeBudgetStore.setSundaySummary(on)

    fun undo(t: BudgetToast) {
        if (_toast.value?.id != t.id) return
        _toast.value = null
        t.undo()
    }

    fun dismiss(t: BudgetToast) { if (_toast.value?.id == t.id) _toast.value = null }
    fun onLeave() { _toast.value = null }
}
