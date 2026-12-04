package com.simplify.app.ui.screens.spending

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.ai.AiApi
import com.simplify.app.data.ai.AiApiProvider
import com.simplify.app.data.ai.AiException
import com.simplify.app.data.ai.QuickAddRequest
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.data.model.PaymentSource
import com.simplify.app.data.model.PaymentKind
import com.simplify.app.ui.screens.add.QuickAddPrefill
import com.simplify.app.util.Money
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

enum class DateChoice { Today, Yesterday, Picked }

private enum class Field { Amount, Merchant, Time, Note, Category }

data class QuickAddUiState(
    val text: String = "",
    val reading: Boolean = false,
    /** The AI read the text but found no amount: red notice, REQUIRED tag, red field. */
    val noAmountFound: Boolean = false,
    val readFailed: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val amount: String = "",
    val merchant: String = "",
    val time: LocalDateTime = QuickAddViewModel.now(),
    val dateChoice: DateChoice = DateChoice.Today,
    /** Words the time was guessed from ("this morning"), or null. */
    val guessedFrom: String? = null,
    val note: String = "",
    val category: Category = Category.Food,
    val kind: PaymentKind = PaymentKind.Expense,
) {
    val amountSen: Long? = parseSen(amount)
    val canSave: Boolean = amountSen != null && amountSen > 0 && !reading && !saving
    val showAmountError: Boolean = noAmountFound && amountSen == null
}

/** "6.5" → 650 sen; anything that isn't a plain positive amount → null. */
fun parseSen(text: String): Long? {
    val t = text.trim().removePrefix("RM").removePrefix("rm").trim()
    if (!Regex("""(?:\d{1,6}|\d{1,3},\d{3})(\.\d{0,2})?""").matches(t)) return null
    return BigDecimal(t.replace(",", "")).movePointRight(2).toLong().takeIf { it > 0 }
}

class QuickAddViewModel(
    private val ai: AiApi = AiApiProvider.api,
    private val repo: AccountRepository = Accounts.current,
) : ViewModel() {
    private val _state = MutableStateFlow(QuickAddUiState())
    val state: StateFlow<QuickAddUiState> = _state.asStateFlow()

    /** One-shot "saved, leave this screen" signal. */
    val done = OneShotEvents<Unit>()
    private var finished = false

    /** Fields the user changed by hand; the AI never overwrites these. */
    private val touched = mutableSetOf<Field>()
    private var readJob: Job? = null
    private var source = PaymentSource.Manual

    init {
        // Opened from "Choose screenshot": start from what the AI read off the receipt.
        QuickAddPrefill.take()?.let { p ->
            source = p.source
            touched += listOf(Field.Merchant, Field.Category, Field.Time) + if (p.amountSen != null) listOf(Field.Amount) else emptyList()
            _state.update { s ->
                s.copy(
                    merchant = p.merchant,
                    amount = p.amountSen?.let { Money.format(it) } ?: "",
                    noAmountFound = p.amountSen == null,
                    category = p.category ?: s.category,
                    time = p.time ?: s.time,
                    dateChoice = p.time?.let { choiceFor(it) } ?: s.dateChoice,
                    note = p.note, kind = p.kind,
                )
            }
        }
    }

    fun onText(raw: String) {
        val text = raw.take(4000)
        _state.update {
            it.copy(
                text = text, reading = text.isNotBlank(), readFailed = false, noAmountFound = false,
                amount = if (Field.Amount in touched) it.amount else "",
                merchant = if (Field.Merchant in touched) it.merchant else "",
                note = if (Field.Note in touched) it.note else "",
                category = if (Field.Category in touched) it.category else Category.Other,
                time = if (Field.Time in touched) it.time else now(),
                dateChoice = if (Field.Time in touched) it.dateChoice else DateChoice.Today,
                guessedFrom = null,
            )
        }
        readJob?.cancel()
        if (text.isBlank()) {
            _state.update { it.copy(reading = false, noAmountFound = false, readFailed = false, guessedFrom = null) }
            return
        }
        readJob = viewModelScope.launch {
            delay(600) // wait until typing pauses
            _state.update { it.copy(reading = true, readFailed = false) }
            try {
                val r = ai.quickAdd(QuickAddRequest(text, now().atOffset(MYT).toString()))
                _state.update { s ->
                    val time = r.`when`?.let { OffsetDateTime.parse(it).toLocalDateTime() } ?: s.time
                    s.copy(
                        reading = false,
                        noAmountFound = "amount" in r.missing,
                        amount = if (Field.Amount in touched) s.amount
                        else r.amount?.let { Money.format(BigDecimal(it.toString()).movePointRight(2).toLong()) }.orEmpty(),
                        merchant = if (Field.Merchant in touched) s.merchant else r.merchant ?: s.merchant,
                        time = if (Field.Time in touched) s.time else time,
                        dateChoice = if (Field.Time in touched) s.dateChoice else choiceFor(time),
                        guessedFrom = if (Field.Time in touched) null else guessedPhrase(text),
                        note = if (Field.Note in touched) s.note else r.note ?: s.note,
                        category = if (Field.Category in touched) s.category
                        else repo.categoryRuleFor(r.merchant ?: s.merchant)
                            ?: r.category?.let { name -> repo.resolveCategory(name) } ?: s.category,
                    )
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                _state.update { it.copy(reading = false, readFailed = true) }
            }
        }
    }

    fun onAmount(v: String) { touched += Field.Amount; _state.update { it.copy(amount = v) } }
    fun onMerchant(v: String) { touched += Field.Merchant; _state.update { it.copy(merchant = v) } }
    fun onNote(v: String) { touched += Field.Note; _state.update { it.copy(note = v) } }
    fun onCategory(c: Category) { touched += Field.Category; _state.update { it.copy(category = c) } }
    fun onKind(kind: PaymentKind) { _state.update { it.copy(kind = kind) } }

    fun onDateChoice(choice: DateChoice) {
        touched += Field.Time
        val today = now().toLocalDate()
        _state.update {
            when (choice) {
                DateChoice.Today -> it.copy(dateChoice = choice, time = today.atTime(it.time.toLocalTime()), guessedFrom = null)
                DateChoice.Yesterday -> it.copy(dateChoice = choice, time = today.minusDays(1).atTime(it.time.toLocalTime()), guessedFrom = null)
                DateChoice.Picked -> it.copy(dateChoice = choice)
            }
        }
    }

    fun onPicked(time: LocalDateTime) {
        touched += Field.Time
        _state.update { it.copy(time = time, dateChoice = choiceFor(time), guessedFrom = null) }
    }

    /**
     * Saves and tells the Spending list to show "Saved RM 6.50 to Food & mamak.", then
     * sends [done] once. A second tap (double tap, or tap during the exit) does nothing.
     */
    fun save() {
        if (finished || !_state.value.canSave) return
        val s = _state.value
        val sen = s.amountSen ?: return
        finished = true
        readJob?.cancel()
        _state.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                val undo = repo.addConfirmed(
                    Payment(
                        id = 0,
                        merchant = s.merchant.trim().ifBlank { s.note.trim().ifBlank { "Payment" } },
                        amountSen = sen,
                        category = s.category,
                        time = s.time,
                        note = s.note.trim(),
                        source = source,
                        kind = s.kind,
                    )
                )
                SpendingToasts.saved(repo, Money.format(sen), s.category, undo)
                _state.update { it.copy(saving = false) }
                done.send(Unit)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                finished = false
                _state.update { it.copy(saving = false, saveFailed = true) }
            }
        }
    }

    private fun choiceFor(t: LocalDateTime): DateChoice {
        val today = now().toLocalDate()
        return when (t.toLocalDate()) {
            today -> DateChoice.Today
            today.minusDays(1) -> DateChoice.Yesterday
            else -> DateChoice.Picked
        }
    }

    companion object {
        private val MYT: ZoneOffset = ZoneOffset.ofHours(8)
        private val PHRASES = listOf("this morning", "this afternoon", "this evening", "tonight", "last night", "yesterday", "breakfast", "lunch", "dinner")

        /** The account's clock (the demo account stays on the design's day, 24 Nov 2026). */
        fun now(): LocalDateTime = Accounts.current.now()

        fun guessedPhrase(text: String): String? = PHRASES.firstOrNull { text.contains(it, ignoreCase = true) }
    }
}
