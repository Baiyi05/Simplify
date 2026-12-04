package com.simplify.app.ui.screens.spending

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.data.model.PaymentKind
import com.simplify.app.util.Money
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.time.LocalDateTime

/** What the user said to "Always put Shopee in Shopping?". */
enum class RuleChoice { Undecided, Always, JustOnce }

data class PaymentDetailUiState(
    val original: Payment,
    val amount: String = Money.format(original.amountSen),
    val merchant: String = original.merchant,
    val kind: PaymentKind = original.kind,
    val category: Category = original.category,
    val time: LocalDateTime = original.time,
    val dateChoice: DateChoice = DateChoice.Picked,
    val dateOpen: Boolean = false,
    val note: String = original.note,
    val rule: RuleChoice = RuleChoice.Undecided,
    val moveEarlier: Boolean = true,
    /** Other payments from this merchant that would move with the rule. */
    val earlierCount: Int = 0,
    val confirmDelete: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
) {
    val canSave: Boolean get() = parseSen(amount) != null && merchant.isNotBlank() && merchant.trim().length <= 240 && !saving
    fun payment() = original.copy(amountSen = parseSen(amount) ?: original.amountSen, merchant = merchant.trim(),
        kind = kind, category = category, time = time, note = note.trim(), needsTypeReview = false)
    val askRule: Boolean = category != original.category && rule == RuleChoice.Undecided
    val ruleSaved: Boolean = category != original.category && rule == RuleChoice.Always
}

/*
 * @JvmOverloads: the default ViewModel factory needs a (SavedStateHandle) constructor;
 * without it, opening Payment detail crashed (NoSuchMethodException).
 */
class PaymentDetailViewModel @JvmOverloads constructor(
    handle: SavedStateHandle,
    private val repo: AccountRepository = Accounts.current,
) : ViewModel() {
    private val id: Long = checkNotNull(handle.get<Long>(ARG_ID))
    private val _state = MutableStateFlow(repo.get(id)?.let { PaymentDetailUiState(it, dateChoice = choiceFor(it.time)) })

    /** null when the payment no longer exists (deleted elsewhere). */
    val state: StateFlow<PaymentDetailUiState?> = _state.asStateFlow()

    /** One-shot "finished (saved or deleted), leave this screen" signal. */
    val done = OneShotEvents<Unit>()
    private var finished = false

    fun toggleDate() = _state.update { it?.copy(dateOpen = !it.dateOpen) }
    fun onAmount(v: String) = _state.update { it?.copy(amount = v) }
    fun onMerchant(v: String) = _state.update { it?.copy(merchant = v.take(240)) }
    fun onKind(v: PaymentKind) = _state.update { it?.copy(kind = v) }
    fun onNote(v: String) = _state.update { it?.copy(note = v) }
    fun onMoveEarlier(v: Boolean) = _state.update { it?.copy(moveEarlier = v) }
    fun onRule(choice: RuleChoice) = _state.update { it?.copy(rule = choice) }
    fun askDelete(show: Boolean) = _state.update { it?.copy(confirmDelete = show) }

    fun onCategory(c: Category) = _state.update { s ->
        s?.copy(
            category = c,
            rule = RuleChoice.Undecided,
            earlierCount = repo.othersToMove(s.original, c).size,
        )
    }

    fun onDateChoice(choice: DateChoice) = _state.update { s ->
        val today = QuickAddViewModel.now().toLocalDate()
        when {
            s == null -> null
            choice == DateChoice.Today -> s.copy(dateChoice = choice, time = today.atTime(s.time.toLocalTime()))
            choice == DateChoice.Yesterday -> s.copy(dateChoice = choice, time = today.minusDays(1).atTime(s.time.toLocalTime()))
            else -> s
        }
    }

    fun onPicked(t: LocalDateTime) = _state.update { it?.copy(time = t, dateChoice = choiceFor(t)) }

    /** Saves and asks the list for "Saved changes to Shopee." with Undo covering everything. */
    fun save() {
        if (finished) return
        val s = _state.value ?: return
        if (!s.canSave) return
        finished = true
        perform {
            val undo = repo.updateConfirmed(
                s.payment(),
                rememberRule = s.rule == RuleChoice.Always && s.category != s.original.category,
                moveEarlier = s.moveEarlier,
            )
            SpendingToasts.edited(repo, s.merchant.trim(), undo)
        }
    }

    fun split(parts: List<Pair<Category, Long>>) {
        if (finished) return
        val s = _state.value ?: return
        finished = true
        perform { val undo = repo.splitConfirmed(s.original, parts); SpendingToasts.edited(repo, s.original.merchant, undo) }
    }

    fun delete() {
        if (finished) return
        val s = _state.value ?: return
        finished = true
        _state.update { it?.copy(confirmDelete = false) }
        perform { repo.deleteConfirmed(s.original.id) }
    }

    private fun perform(change: suspend () -> Unit) {
        _state.update { it?.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                change()
                done.send(Unit)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                finished = false
                _state.update { it?.copy(saving = false, saveFailed = true) }
            }
        }
    }

    private fun choiceFor(t: LocalDateTime): DateChoice {
        val today = QuickAddViewModel.now().toLocalDate()
        return when (t.toLocalDate()) {
            today -> DateChoice.Today
            today.minusDays(1) -> DateChoice.Yesterday
            else -> DateChoice.Picked
        }
    }

    companion object {
        const val ARG_ID = "id"
    }
}
