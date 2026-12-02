package com.simplify.app.ui.screens.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.model.AccountSettings
import com.simplify.app.data.model.Budget
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.ui.theme.BudgetStatus
import com.simplify.app.ui.theme.budgetStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.YearMonth

/** [limitSen] and [status] are null while the limit is not set. */
data class CategoryBudgetRow(val category: Category, val spentSen: Long, val limitSen: Long?, val status: BudgetStatus?)

data class BudgetUiState(
    val budget: Budget,
    val rows: List<CategoryBudgetRow>,
    val open: Category?,
    val settings: AccountSettings = AccountSettings(),
)

/** "Budget saved. Food & mamak limit is now RM 450." with Undo. */
data class BudgetToast(val id: Long, val category: Category, val limitSen: Long, val undo: () -> Unit)

object BudgetMath {
    /** Rows in the design's order, with this month's spending. */
    fun rows(budget: Budget, payments: List<Payment>, month: YearMonth): List<CategoryBudgetRow> {
        val spent = payments.filter { YearMonth.from(it.time) == month }.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amountSen } }
        return listOf(Category.Food, Category.Transport, Category.Shopping, Category.Toll, Category.Bills, Category.Other).map { c ->
            val s = spent[c] ?: 0L
            val l = budget.limit(c)
            CategoryBudgetRow(c, s, l, l?.let { budgetStatus(s, it) })
        }
    }

    /** "Add to Other": put whatever isn't assigned yet on Other. */
    fun otherAfterAdding(budget: Budget): Long = (budget.limit(Category.Other) ?: 0L) + (budget.unassignedSen ?: 0L).coerceAtLeast(0)

    /** Field text to sen; empty = not set. Whole ringgit, as in the design. */
    fun parseRm(text: String): Long? = text.filter(Char::isDigit).take(7).toLongOrNull()?.times(100)
}

/** This month's budget. Saved per month in the account's database; edits show on Summary at once. */
class BudgetViewModel(private val repo: AccountRepository = Accounts.current) : ViewModel() {
    private val month = repo.currentMonth()

    // Design: Food starts open. A new account (no budget) starts with every row closed.
    private val open = MutableStateFlow(if (repo.budgets.value.forMonth(month).isSet) Category.Food else null)

    val state: StateFlow<BudgetUiState> =
        combine(repo.budgets, repo.payments, repo.settings, open) { b, p, s, o ->
            val budget = b.forMonth(month)
            BudgetUiState(budget, BudgetMath.rows(budget, p, month), o, s)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial())

    private fun initial(): BudgetUiState {
        val budget = repo.budgets.value.forMonth(month)
        return BudgetUiState(budget, BudgetMath.rows(budget, repo.payments.value, month), open.value, repo.settings.value)
    }

    private val _toast = MutableStateFlow<BudgetToast?>(null)
    val toast: StateFlow<BudgetToast?> = _toast.asStateFlow()
    private var nextToast = 1L

    fun toggle(c: Category) { open.value = if (open.value == c) null else c }

    /** −50 / +50. From "not set", +50 sets RM 50 and −50 does nothing. */
    fun step(c: Category, deltaSen: Long) {
        val now = state.value.budget.limit(c)
        if (now == null && deltaSen < 0) return
        setLimit(c, (now ?: 0L) + deltaSen)
    }

    /** −50 / +50 / Add to Other: saved straight away, with a toast and Undo. */
    private fun setLimit(c: Category, sen: Long) {
        val v = sen.coerceAtLeast(0)
        val undo = repo.setLimit(month, c, v)
        _toast.value = BudgetToast(nextToast++, c, v, undo)
    }

    /** Typing in a limit field: saved quietly (no toast for every keystroke). */
    fun typeLimit(c: Category, text: String) { repo.setLimit(month, c, BudgetMath.parseRm(text)) }

    /** Saving a monthly amount sets the budget (Summary stops saying NOT SET). */
    fun typeMonthly(text: String) { repo.setMonthly(month, BudgetMath.parseRm(text)) }

    fun addToOther() = setLimit(Category.Other, BudgetMath.otherAfterAdding(state.value.budget))

    fun setAlertAt80(on: Boolean) = repo.setAlertAt80(on)
    fun setSundaySummary(on: Boolean) = repo.setSundaySummary(on)

    fun undo(t: BudgetToast) {
        if (_toast.value?.id != t.id) return
        _toast.value = null
        t.undo()
    }

    fun dismiss(t: BudgetToast) { if (_toast.value?.id == t.id) _toast.value = null }
    fun onLeave() { _toast.value = null }
}
