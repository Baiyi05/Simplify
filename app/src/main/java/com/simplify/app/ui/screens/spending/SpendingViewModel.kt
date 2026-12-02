package com.simplify.app.ui.screens.spending

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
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
    data class Row(override val key: String, val id: Long, val merchant: String, val category: Category, val amount: String, val lastOfDay: Boolean) : SpendingItem
}

data class SpendingUiState(
    val query: String = "",
    val filter: SpendingFilter = SpendingFilter.All,
    val items: List<SpendingItem> = emptyList(),
)

class SpendingViewModel(private val repo: AccountRepository = Accounts.current) : ViewModel() {
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(SpendingFilter.All)

    val state: StateFlow<SpendingUiState> =
        combine(repo.payments, query, filter) { payments, q, f -> SpendingUiState(q, f, items(payments, q, f, repo.today())) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpendingUiState(items = items(repo.payments.value, "", SpendingFilter.All, repo.today())))

    private val slot = ToastSlot()
    val toast: StateFlow<SpendingToast?> = slot.visible

    fun setQuery(q: String) { query.value = q }
    fun setFilter(f: SpendingFilter) { filter.value = f }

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
                        total = Money.format(list.sumOf { it.amountSen }),
                    )
                ) + list.mapIndexed { i, p ->
                    SpendingItem.Row("p${p.id}", p.id, p.merchant, p.category, Money.format(p.amountSen), i == list.lastIndex)
                }
            }
        }
    }
}
