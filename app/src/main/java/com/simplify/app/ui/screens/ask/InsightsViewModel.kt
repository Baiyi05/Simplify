package com.simplify.app.ui.screens.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.ai.AiApi
import com.simplify.app.data.ai.AiApiProvider
import com.simplify.app.data.ai.AiException
import com.simplify.app.data.ai.comparedWeek
import com.simplify.app.data.ai.CategoryOptionDto
import com.simplify.app.data.ai.AiRequestBuilder
import com.simplify.app.data.ai.InsightsRequest
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.ui.components.DayBar
import com.simplify.app.util.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToLong

/** Last week's numbers, worked out on the phone. */
data class WeekNumbers(
    val range: String,
    val spent: String,
    val change: String,
    val topDay: String,
    val topDayName: String,
    val bars: List<DayBar>,
)

data class Note(val category: Category, val text: String)

data class InsightsUiState(
    val week: WeekNumbers,
    val notes: List<Note>? = null,
    val failed: Boolean = false,
) {
    val reading: Boolean get() = notes == null && !failed
}

object WeekMath {
    /** The Monday-to-Sunday week before the one [today] is in. */
    fun lastWeekStart(today: LocalDate): LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)

    fun numbers(payments: List<Payment>, start: LocalDate): WeekNumbers {
        fun total(from: LocalDate) = payments.filter { it.kind == com.simplify.app.data.model.PaymentKind.Expense }.filter { val d = it.time.toLocalDate(); !d.isBefore(from) && d.isBefore(from.plusDays(7)) }.sumOf { it.amountSen }
        val days = (0L..6L).map { start.plusDays(it) }
        val perDay = days.map { d -> payments.filter { it.kind == com.simplify.app.data.model.PaymentKind.Expense }.filter { it.time.toLocalDate() == d }.sumOf { it.amountSen } }
        val max = perDay.max().coerceAtLeast(1)
        val topIndex = perDay.indexOf(perDay.max())
        val now = total(start)
        val before = total(start.minusDays(7))
        val change = if (before == 0L) "—" else ((now - before) * 100.0 / before).roundToLong().let { if (it >= 0) "+$it%" else "−${-it}%" }
        val end = start.plusDays(6)
        return WeekNumbers(
            range = "${start.dayOfMonth} – ${end.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)).uppercase(Locale.ENGLISH)}",
            spent = Money.format(now),
            change = change,
            topDay = Money.format(perDay[topIndex]),
            topDayName = if (now == 0L) "—" else days[topIndex].dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
            bars = days.mapIndexed { i, d ->
                DayBar(
                    day = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(Locale.ENGLISH),
                    value = ((perDay[i] + 50) / 100).toString(), // whole ringgit, as in the design
                    fraction = perDay[i].toFloat() / max,
                    top = i == topIndex && perDay[i] > 0,
                )
            },
        )
    }
}

class InsightsViewModel(
    private val ai: AiApi = AiApiProvider.api,
    private val repo: AccountRepository = Accounts.current,
) : ViewModel() {
    private val start = WeekMath.lastWeekStart(repo.today())
    fun question(text: String) = AiRequestBuilder.weekQuestion(text, start)
    private val _state = MutableStateFlow(InsightsUiState(WeekMath.numbers(repo.expenses.value, start)))
    val state: StateFlow<InsightsUiState> = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(repo.expenses, repo.categories, repo.budgets) { payments, categories, budgets ->
                comparedWeek(start, payments, budgets, categories.map { CategoryOptionDto(it.id, it.title, !it.archived) })
            }.distinctUntilChanged().collect { load(it) }
        }
        // The numbers and bars follow every change to the payments.
        viewModelScope.launch { repo.expenses.collect { p -> _state.update { it.copy(week = WeekMath.numbers(p, start)) } } }
    }

    fun retry() {
        load(comparedWeek(start, repo.expenses.value, repo.budgets.value, repo.categories.value.map { CategoryOptionDto(it.id, it.title, !it.archived) }))
    }

    private fun load(request: InsightsRequest) {
        loadJob?.cancel()
        val empty = request.transactions.isEmpty() && (request.comparison?.previous ?: 0.0) == 0.0
        _state.update { it.copy(failed = false, notes = if (empty) emptyList() else null) }
        if (empty) return
        val epoch = repo.aiEpoch
        loadJob = viewModelScope.launch {
            try {
                val cached = repo.cachedInsight(request)
                val r = cached ?: ai.insights(request)
                ensureActive()
                if (cached == null) repo.cacheInsight(request, r, epoch)
                ensureActive()
                if (repo.aiEpoch != epoch) return@launch
                _state.update { s ->
                    s.copy(notes = r.notes.map { n -> Note(repo.categories.value.firstOrNull { it.id == n.category }?.let { Category(it.id) } ?: Category.Other, n.text) })
                }
            } catch (e: AiException) {
                _state.update { it.copy(failed = true) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { _state.update { it.copy(failed = true) } }
        }
    }
}
