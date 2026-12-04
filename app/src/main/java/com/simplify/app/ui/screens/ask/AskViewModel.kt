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
import com.simplify.app.data.db.AiConversationSummary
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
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
    data class Failed(override val key: String, val question: String, val stopped: Boolean = false) : ChatItem
}

data class AskUiState(
    val items: List<ChatItem>,
    val input: String = "",
    /** False on a new account: the intro says to add payments first. */
    val hasPayments: Boolean = true,
    val sending: Boolean = false,
    val conversationId: String? = null,
    val conversationTitle: String = "New conversation",
    val conversations: List<AiConversationSummary> = emptyList(),
    val history: List<AiConversationSummary> = emptyList(),
    val historyQuery: String = "",
    val historyError: String? = null,
    val loadingHistory: Boolean = false,
    val canLoadEarlier: Boolean = false,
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
    private data class Selection(val id: String?, val limit: Int = 100)
    private var activeTurn: AiChatTurnEntity? = null
    private var activeJob: Job? = null
    private val selection = MutableStateFlow(Selection(repo.conversations.value.firstOrNull()?.id))
    private val search = MutableStateFlow("")
    private val drafts = mutableMapOf<String, String>()
    private var rows = selection.value.id?.let { repo.conversationSnapshot(it, 100) }.orEmpty()

    /** Restores local history. Opening or switching a conversation never calls Simplify AI. */
    private val _state = MutableStateFlow(AskUiState(historyItems(rows), hasPayments = repo.expenses.value.isNotEmpty(),
        conversationId = selection.value.id, conversationTitle = repo.conversations.value.firstOrNull()?.title ?: "New conversation",
        conversations = repo.conversations.value, history = repo.conversations.value,
        canLoadEarlier = (repo.conversations.value.firstOrNull()?.turnCount ?: 0) > rows.size))
    val state: StateFlow<AskUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { repo.expenses.collect { p -> _state.update { it.copy(hasPayments = p.isNotEmpty()) } } }
        viewModelScope.launch {
            selection.collectLatest { selected ->
                if (selected.id == null) { rows = emptyList(); publish(); return@collectLatest }
                repo.observeConversation(selected.id, selected.limit).collect { saved ->
                    rows = saved
                    _state.update { it.copy(loadingHistory = false) }
                    publish()
                }
            }
        }
        viewModelScope.launch {
            combine(repo.conversations, search) { all, query -> all to query }.collectLatest { (all, query) ->
                val matches = try { if (query.isBlank()) null else repo.findConversations(query.trim()) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { _state.update { it.copy(historyError = "Couldn't search local conversations. Try again.") }; emptySet() }
                _state.update { it.copy(conversations = all, history = all.filter { matches == null || it.id in matches }) }
                publish()
            }
        }
    }

    fun onInput(v: String) {
        val value = v.take(4000)
        drafts[selection.value.id ?: "new"] = value
        _state.update { it.copy(input = value) }
    }
    fun onHistoryQuery(v: String) {
        val query = v.take(200)
        _state.update { it.copy(historyQuery = query, historyError = null) }
        search.value = query
    }
    fun newConversation() {
        drafts.remove("new")
        if (selection.value.id == null) onInput("") else select(null)
    }
    fun openConversation(id: String) {
        if (_state.value.conversations.any { it.id == id }) select(id)
    }
    private fun select(id: String?) {
        if (id == selection.value.id) return
        drafts[selection.value.id ?: "new"] = _state.value.input
        rows = emptyList()
        _state.update { it.copy(input = drafts[id ?: "new"].orEmpty(), historyError = null, loadingHistory = id != null) }
        selection.value = Selection(id)
        publish()
    }
    fun loadEarlier() {
        if (!_state.value.canLoadEarlier || _state.value.loadingHistory) return
        _state.update { it.copy(loadingHistory = true) }
        selection.value = selection.value.copy(limit = selection.value.limit + 100)
    }
    fun stop() { activeJob?.cancel() }
    suspend fun renameConversation(id: String, title: String): Boolean {
        if (title.isBlank()) { _state.update { it.copy(historyError = "Enter a conversation title.") }; return false }
        return try {
            repo.renameConversation(id, title)
            _state.update { it.copy(historyError = null) }; true
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { _state.update { it.copy(historyError = "Couldn't rename this conversation. Try again.") }; false }
    }
    suspend fun deleteConversation(id: String): Boolean = try {
        if (activeTurn?.conversationId == id) activeJob?.cancelAndJoin()
        repo.deleteConversation(id)
        if (selection.value.id == id) newConversation()
        _state.update { it.copy(historyError = null) }; true
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { _state.update { it.copy(historyError = "Couldn't delete this conversation. Try again.") }; false }

    /** Send what's typed, and clear the field. */
    fun sendTyped() {
        if (_state.value.busy || _state.value.loadingHistory || _state.value.input.isBlank()) return
        val q = _state.value.input
        onInput("")
        send(q)
    }

    /** Send a question (typed, a suggestion chip, or from another screen); ignored while an answer is on its way. */
    fun send(text: String) {
        val q = text.trim()
        if (q.isEmpty()) return
        if (activeTurn != null || _state.value.busy || _state.value.loadingHistory) {
            onInput(q)
            _state.update { it.copy(historyError = "Finish or stop the current response, then send this question. Your question is kept below.") }
            return
        }
        ask(q)
    }

    /** Retry the question that failed; it stays on screen, only the notice goes. */
    fun retry(key: String? = null) {
        val failed = _state.value.items.filterIsInstance<ChatItem.Failed>().lastOrNull { key == null || it.key == key } ?: return
        if (activeTurn != null) return
        ask(failed.question, rows.firstOrNull { "${it.id}-failed" == failed.key })
    }

    private fun ask(q: String, retry: AiChatTurnEntity? = null) {
        val request = request(q)
        val epoch = repo.aiEpoch
        val id = selection.value.id ?: UUID.randomUUID().toString()
        val turn = AiChatTurnEntity(retry?.id ?: UUID.randomUUID().toString(), q, now(),
            AiRequestBuilder.weekStart(q)?.let { "$it – ${it.plusDays(6)}" }
                ?: repo.currentMonth().month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH).uppercase(Locale.ENGLISH),
            request.recent.size, "pending", conversationId = id, createdAtMillis = retry?.createdAtMillis ?: System.currentTimeMillis())
        activeTurn = turn
        selection.value = selection.value.copy(id = id)
        _state.update { it.copy(historyError = null) }
        publish()
        activeJob = viewModelScope.launch {
            var stored = retry != null
            try {
                if (retry == null) repo.beginChat(turn, epoch)
                else if (!repo.retryChat(turn, epoch)) return@launch
                stored = true
                val result = ai.ask(request)
                repo.finishChat(turn.id, "complete", LocalAiCodec.encode(result), epoch)
            } catch (e: CancellationException) {
                withContext(NonCancellable) { runCatching { repo.interruptChat(turn.id, epoch) } }
                rows = rows.map { if (it.id == turn.id && it.status == "pending") it.copy(status = "stopped") else it }
                throw e
            } catch (_: Exception) {
                try { repo.finishChat(turn.id, "failed", null, epoch) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Keep the unsaved retry on this screen. */ }
                if (!stored) _state.update { it.copy(input = q, historyError = "Couldn't save your question on this phone. Try again.") }
            } finally {
                activeTurn = null
                activeJob = null
                publish()
            }
        }
    }

    private fun publish() {
        val selected = selection.value.id
        val saved = rows.filter { it.conversationId == selected }
        val active = activeTurn?.takeIf { it.conversationId == selected }
        val visible = if (active != null && saved.none { it.id == active.id }) saved + active else saved
        val info = _state.value.conversations.firstOrNull { it.id == selected }
        _state.update { it.copy(items = historyItems(visible), conversationId = selected,
            conversationTitle = info?.title ?: active?.question?.take(60) ?: "New conversation",
            sending = activeTurn != null, canLoadEarlier = (info?.turnCount ?: 0) > visible.size) }
    }

    private fun historyItems(rows: List<AiChatTurnEntity>): List<ChatItem> =
        if (rows.isEmpty()) listOf(ChatItem.Intro("intro")) else rows.flatMap { turn ->
            val response = if (turn.status == "complete") LocalAiCodec.answer(turn.responseJson) else null
            listOf(ChatItem.Question("${turn.id}-q", turn.question), when {
                response != null -> answer(response, turn)
                turn.id == activeTurn?.id -> ChatItem.Waiting("${turn.id}-waiting", turn.time, turn.payments)
                else -> ChatItem.Failed("${turn.id}-failed", turn.question, turn.status == "stopped")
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
        AiRequestBuilder.weekStart(q)?.let { return AiRequestBuilder.askWeek(q, repo.expenses.value, it) }
        val budget = repo.budgets.value.forMonth(repo.currentMonth())
        return AiRequestBuilder.ask(q, repo.expenses.value, repo.today(), budget.monthlySen) { budget.limit(it) }
    }

    private fun now(): String = repo.now().format(DateTimeFormatter.ofPattern("HH:mm"))
}
