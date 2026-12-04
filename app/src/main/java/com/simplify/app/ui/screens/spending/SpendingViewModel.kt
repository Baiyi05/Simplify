package com.simplify.app.ui.screens.spending

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.data.model.PaymentKind
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.simplify.app.util.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The four filter chips. "More" is everything except Food and Transport (design). */
enum class SpendingFilter { All, Food, Transport, More;

    fun keeps(c: Category): Boolean = when (this) {
        All -> true
        Food -> c == Category.Food
        Transport -> c == Category.Transport
        More -> c != Category.Food && c != Category.Transport
    }
}

@Immutable
sealed interface SpendingItem {
    val key: String

    /** "24 NOV │ TODAY ……… RM 6.50". [isToday] swaps the weekday for TODAY. */
    data class Day(override val key: String, val date: String, val weekday: String, val isToday: Boolean, val total: String) : SpendingItem
    data class Row(override val key: String, val id: Long, val merchant: String, val category: Category, val amount: String, val lastOfDay: Boolean,
        val kind: PaymentKind = PaymentKind.Expense, val needsTypeReview: Boolean = false, val splitPart: Boolean = false) : SpendingItem
}

data class LedgerFilters(val from: LocalDate? = null, val to: LocalDate? = null, val category: Category? = null,
    val minSen: Long? = null, val maxSen: Long? = null, val kind: PaymentKind? = null) {
    fun keeps(p: Payment): Boolean = (from == null || p.time.toLocalDate() >= from) && (to == null || p.time.toLocalDate() <= to) &&
        (category == null || p.category == category) && (kind == null || p.kind == kind) &&
        (minSen == null || p.amountSen >= minSen) && (maxSen == null || p.amountSen <= maxSen)
    fun valid() = (from == null || to == null || from <= to) && (minSen == null || maxSen == null || minSen <= maxSen) &&
        (minSen == null || minSen >= 0) && (maxSen == null || maxSen >= 0)
}

data class SpendingUiState(
    val query: String = "",
    val filter: SpendingFilter = SpendingFilter.All,
    val items: List<SpendingItem> = emptyList(),
    val filters: LedgerFilters = LedgerFilters(),
    val count: Int = 0,
    val expenseSen: Long = 0, val incomeSen: Long = 0, val transferSen: Long = 0,
)

class SpendingViewModel(private val repo: AccountRepository = Accounts.current) : ViewModel() {
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(SpendingFilter.All)
    private val advanced = MutableStateFlow(LedgerFilters())

    private val _state = MutableStateFlow(build(repo.payments.value, "", SpendingFilter.All, LedgerFilters()))
    val state: StateFlow<SpendingUiState> = _state
    init { viewModelScope.launch {
        combine(repo.payments, query, filter, advanced) { p, q, f, a -> build(p, q, f, a) }.collect { data ->
            _state.update { data.copy(query = it.query, filter = filter.value, filters = advanced.value) }
        }
    } }
    private fun build(p: List<Payment>, q: String, f: SpendingFilter, a: LedgerFilters): SpendingUiState {
        val shown = p.filter { a.keeps(it) && f.keeps(it.category) && (q.isBlank() || it.merchant.contains(q.trim(), true) || it.note.contains(q.trim(), true)) }
        fun sum(kind: PaymentKind) = shown.filter { it.kind == kind }.sumOf { it.amountSen }
        return SpendingUiState(q, f, items(shown, "", SpendingFilter.All, repo.today()), a, shown.size, sum(PaymentKind.Expense), sum(PaymentKind.Income), sum(PaymentKind.Transfer))
    }

    private val slot = ToastSlot()
    val toast: StateFlow<SpendingToast?> = slot.visible

    fun setQuery(q: String) { val text = q.take(200); _state.update { it.copy(query = text) }; query.value = text }
    fun setFilter(f: SpendingFilter) { _state.update { it.copy(filter = f) }; filter.value = f }
    fun setFilters(f: LedgerFilters) { require(f.valid()); _state.update { it.copy(filters = f) }; advanced.value = f; setFilter(SpendingFilter.All) }

    /** Call while the screen is shown: takes each pending toast off the queue, once. */
    suspend fun receiveToasts() = SpendingToasts.events.flow.collect { slot.show(it) }

    fun undo(t: SpendingToast) = slot.undo(t.id)
    fun dismiss(t: SpendingToast) = slot.dismiss(t.id)

    /** The screen went away (tab switch, opened a payment): its toast goes with it. */
    fun onLeave() = slot.leave()

    companion object {
        private val DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        private val WEEKDAY = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

        /** Newest first, grouped by day; search matches merchant or note. Pure, unit-tested. */
        fun items(payments: List<Payment>, query: String, filter: SpendingFilter, today: LocalDate): List<SpendingItem> {
            val q = query.trim()
            val shown = payments
                .filter { filter.keeps(it.category) }
                .filter { q.isEmpty() || it.merchant.contains(q, ignoreCase = true) || it.note.contains(q, ignoreCase = true) }
                .sortedByDescending { it.time }
            return shown.groupBy { it.time.toLocalDate() }.flatMap { (day, list) ->
                listOf<SpendingItem>(
                    SpendingItem.Day(
                        key = "d$day",
                        date = day.format(DATE).uppercase(Locale.ENGLISH),
                        weekday = day.format(WEEKDAY).uppercase(Locale.ENGLISH),
                        isToday = day == today,
                        total = Money.format(list.filter { it.kind == PaymentKind.Expense }.sumOf { it.amountSen }),
                    )
                ) + list.mapIndexed { i, p ->
                    SpendingItem.Row("p${p.id}", p.id, p.merchant, p.category, Money.format(p.amountSen), i == list.lastIndex, p.kind, p.needsTypeReview, p.splitGroup != null)
                }
            }
        }
    }
}
