package com.simplify.app.ui.screens.ask

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.ai.AiApi
import com.simplify.app.data.ai.AiApiProvider
import com.simplify.app.data.ai.AiException
import com.simplify.app.data.ai.AiRequestBuilder
import com.simplify.app.data.ai.AskResponse
import com.simplify.app.data.ai.LocalAiCodec
import com.simplify.app.data.db.AiChatTurnEntity
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.ui.components.TableRow
import com.simplify.app.util.Money
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.util.UUID
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One thing in the conversation, top to bottom. */
sealed interface ChatItem {
    val key: String

    /** The opening card: what Ask AI is for. Nothing has been sent yet. */
    data class Intro(override val key: String) : ChatItem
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

data class AskUiState(
    val items: List<ChatItem>,
    val input: String = "",
    /** False on a new account: the intro says to add payments first. */
    val hasPayments: Boolean = true,
    val sending: Boolean = false,
) {
    val busy: Boolean get() = sending || items.any { it is ChatItem.Waiting }
}

/** Questions sent from other screens ("Ask Simplify AI about last week"). One-shot. */
object AskRequests {
    val events = OneShotEvents<String>()
    init { com.simplify.app.data.session.AccountSessionEffects.register(events::clearPending) }
}

class AskViewModel(
    private val ai: AiApi = AiApiProvider.api,
    private val repo: AccountRepository = Accounts.current,
) : ViewModel() {
    private var activeId: String? = null

    /** Opens on the intro only: Simplify AI is called when the user sends or taps a chip, never on open. */
    private val _state = MutableStateFlow(AskUiState(historyItems(repo.chatHistory.value), hasPayments = repo.payments.value.isNotEmpty()))
    val state: StateFlow<AskUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { repo.payments.collect { p -> _state.update { it.copy(hasPayments = p.isNotEmpty()) } } }
        viewModelScope.launch {
            repo.chatHistory.collect { rows ->
                // Keep the optimistic waiting card until the first Room insertion is observed.
                if (activeId == null || rows.any { it.id == activeId }) render(rows)
            }
        }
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
        if (q.isEmpty() || activeId != null || _state.value.busy) return
        ask(q)
    }

    /** Retry the question that failed; it stays on screen, only the notice goes. */
    fun retry(key: String? = null) {
        val failed = _state.value.items.filterIsInstance<ChatItem.Failed>().lastOrNull { key == null || it.key == key } ?: return
        if (activeId != null) return
        ask(failed.question, repo.chatHistory.value.firstOrNull { "${it.id}-failed" == failed.key })
    }

    private fun ask(q: String, retry: AiChatTurnEntity? = null) {
        val request = request(q)
        val epoch = repo.aiEpoch
        val turn = AiChatTurnEntity(retry?.id ?: UUID.randomUUID().toString(), q, now(),
            repo.currentMonth().month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH).uppercase(Locale.ENGLISH),
            request.recent.size, "pending")
        activeId = turn.id
        _state.update { it.copy(sending = true) }
        if (retry != null) render(repo.chatHistory.value)
        else _state.update { it.copy(items = historyItems(repo.chatHistory.value) +
            ChatItem.Question("${turn.id}-q", q) + ChatItem.Waiting("${turn.id}-waiting", turn.time, request.recent.size)) }
        viewModelScope.launch {
            try {
                if (retry == null) repo.beginChat(turn, epoch)
                else if (!repo.retryChat(turn, epoch)) return@launch
                val result = ai.ask(request)
                repo.finishChat(turn.id, "complete", LocalAiCodec.encode(result), epoch)
            } catch (e: CancellationException) {
                throw e // A pending saved question remains available for manual Retry after reopening.
            } catch (_: Exception) {
                try { repo.finishChat(turn.id, "failed", null, epoch) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Keep the unsaved retry on this screen. */ }
                _state.update { it.copy(items = it.items.map { row ->
                    if (row.key == "${turn.id}-waiting") ChatItem.Failed("${turn.id}-failed", q) else row
                }) }
            } finally {
                activeId = null
                if (repo.chatHistory.value.any { it.id == turn.id } || repo.aiEpoch != epoch) render(repo.chatHistory.value)
                _state.update { it.copy(sending = false) }
            }
        }
    }

    private fun render(rows: List<AiChatTurnEntity>) = _state.update { it.copy(items = historyItems(rows)) }

    private fun historyItems(rows: List<AiChatTurnEntity>): List<ChatItem> =
        listOf(ChatItem.Intro("intro")) + rows.flatMap { turn ->
            val response = if (turn.status == "complete") LocalAiCodec.answer(turn.responseJson) else null
            listOf(ChatItem.Question("${turn.id}-q", turn.question), when {
                response != null -> answer(response, turn)
                turn.id == activeId -> ChatItem.Waiting("${turn.id}-waiting", turn.time, turn.payments)
                else -> ChatItem.Failed("${turn.id}-failed", turn.question)
            })
        }

    private fun answer(r: AskResponse, turn: AiChatTurnEntity) = ChatItem.Answer(
        key = "${turn.id}-answer",
        time = turn.time,
        text = r.answer,
        highlight = r.highlight,
        table = r.table.map { TableRow(it.label, Money.format(BigDecimal(it.value.toString()).movePointRight(2).toLong())) },
        basedOn = r.based_on,
        monthName = turn.monthName,
    )

    /** The account's payments and this month's budget, as they are now. */
    private fun request(q: String): com.simplify.app.data.ai.AskRequest {
        val budget = repo.budgets.value.forMonth(repo.currentMonth())
        return AiRequestBuilder.ask(q, repo.payments.value, repo.today(), budget.monthlySen) { budget.limit(it) }
    }

    private fun now(): String = repo.now().format(DateTimeFormatter.ofPattern("HH:mm"))
}
