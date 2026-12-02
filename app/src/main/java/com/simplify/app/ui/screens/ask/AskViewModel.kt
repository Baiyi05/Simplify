package com.simplify.app.ui.screens.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.ai.AiApi
import com.simplify.app.data.ai.AiApiProvider
import com.simplify.app.data.ai.AiException
import com.simplify.app.data.ai.AiRequestBuilder
import com.simplify.app.data.ai.AskResponse
import com.simplify.app.data.ai.FakeAiAnswers
import com.simplify.app.data.ai.FakeAiApi
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.ui.components.TableRow
import com.simplify.app.ui.screens.spending.QuickAddViewModel
import com.simplify.app.util.Money
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One thing in the conversation, top to bottom. */
sealed interface ChatItem {
    val key: String

    data class Stamp(override val key: String, val text: String) : ChatItem
    data class Question(override val key: String, val text: String) : ChatItem
    data class Answer(
        override val key: String,
        val time: String,
        /** `**bold**` allowed. */
        val text: String,
        val highlight: String?,
        val table: List<TableRow>,
        val basedOn: Int,
        val monthName: String,
    ) : ChatItem
    data class Waiting(override val key: String, val time: String, val payments: Int) : ChatItem
    /** Couldn't reach Simplify AI; [question] is kept for Retry. */
    data class Failed(override val key: String, val question: String) : ChatItem
}

data class AskUiState(val items: List<ChatItem>, val input: String = "") {
    val busy: Boolean get() = items.any { it is ChatItem.Waiting }
}

/** Questions sent from other screens ("Ask Simplify AI about last week"). One-shot. */
object AskRequests {
    val events = OneShotEvents<String>()
}

class AskViewModel(
    private val ai: AiApi = AiApiProvider.api,
    private val repo: AccountRepository = Accounts.current,
) : ViewModel() {
    private var nextKey = 0
    private fun key() = "k${nextKey++}"

    private val _state = MutableStateFlow(AskUiState(seed()))
    val state: StateFlow<AskUiState> = _state.asStateFlow()

    init {
        if (ai !is FakeAiApi) send("Where did my money go this month?")
    }

    fun onInput(v: String) = _state.update { it.copy(input = v) }

    /** Send what's typed, and clear the field. */
    fun sendTyped() {
        if (_state.value.busy || _state.value.input.isBlank()) return
        val q = _state.value.input
        _state.update { it.copy(input = "") }
        send(q)
    }

    /** Send a question (typed, a suggestion chip, or from another screen); ignored while an answer is on its way. */
    fun send(text: String) {
        val q = text.trim()
        if (q.isEmpty() || _state.value.busy) return
        _state.update { it.copy(items = it.items + ChatItem.Question(key(), q)) }
        ask(q)
    }

    /** Retry the question that failed; it stays on screen, only the notice goes. */
    fun retry() {
        val failed = _state.value.items.lastOrNull() as? ChatItem.Failed ?: return
        _state.update { it.copy(items = it.items - failed) }
        ask(failed.question)
    }

    private fun ask(q: String) {
        val request = request(q)
        val waiting = ChatItem.Waiting(key(), now(), request.recent.size)
        _state.update { it.copy(items = it.items + waiting) }
        viewModelScope.launch {
            val reply: ChatItem = try {
                answer(ai.ask(request), now())
            } catch (e: AiException) {
                ChatItem.Failed(key(), q)
            }
            _state.update { s -> s.copy(items = s.items.map { if (it.key == waiting.key) reply else it }) }
        }
    }

    private fun answer(r: AskResponse, time: String) = ChatItem.Answer(
        key = key(),
        time = time,
        text = r.answer,
        highlight = r.highlight,
        table = r.table.map { TableRow(it.label, Money.format(BigDecimal(it.value.toString()).movePointRight(2).toLong())) },
        basedOn = r.based_on,
        monthName = repo.currentMonth().month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH).uppercase(Locale.ENGLISH),
    )

    /**
     * The design's opening exchange, so the tab isn't empty in the demo. Step 4 keeps the real
     * conversation in the database instead.
     */
    private fun seed(): List<ChatItem> {
        if (ai !is FakeAiApi) return emptyList()
        val q = "Where did my money go this month?"
        val req = request(q)
        val day = repo.today().format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)).uppercase(Locale.ENGLISH)
        return listOf(
            ChatItem.Stamp(key(), "$day │ 09:41"),
            ChatItem.Question(key(), q),
            answer(FakeAiAnswers.ask(req), "09:41"),
        )
    }

    /** The account's payments and this month's budget, as they are now. */
    private fun request(q: String): com.simplify.app.data.ai.AskRequest {
        val budget = repo.budgets.value.forMonth(repo.currentMonth())
        return AiRequestBuilder.ask(q, repo.payments.value, repo.today(), budget.monthlySen) { budget.limit(it) }
    }

    private fun now(): String = QuickAddViewModel.now().format(DateTimeFormatter.ofPattern("HH:mm"))
}
