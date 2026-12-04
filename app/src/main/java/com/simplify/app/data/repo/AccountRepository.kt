package com.simplify.app.data.repo

import android.util.Log
import androidx.room.withTransaction
import com.simplify.app.data.db.AccountDatabase
import com.simplify.app.data.db.AiChatTurnEntity
import com.simplify.app.data.db.AiInsightEntity
import com.simplify.app.data.ai.InsightsRequest
import com.simplify.app.data.ai.InsightsResponse
import com.simplify.app.data.ai.LocalAiCodec
import com.simplify.app.data.db.AccountSettingsEntity
import com.simplify.app.data.db.CategoryLimitEntity
import com.simplify.app.data.db.CategoryRuleEntity
import com.simplify.app.data.db.MonthBudgetEntity
import com.simplify.app.data.db.PaymentEntity
import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.demo.DemoSeed
import com.simplify.app.data.model.AccountSettings
import com.simplify.app.data.model.Budget
import com.simplify.app.data.model.BudgetBook
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * One account's data, from its own Room database. Every screen reads the [payments],
 * [budgets] and [settings] flows, so a change anywhere shows everywhere at once.
 *
 * Writes keep the simple shape the screens use: they return straight away with an
 * Undo, and run one after another in the order they were made (a single write queue),
 * so an Undo always runs after the change it undoes.
 */
class AccountRepository internal constructor(
    private val db: AccountDatabase,
    private val clock: () -> LocalDateTime,
    private val scope: CoroutineScope,
) {
    private val dao = db.dao()
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    /** Re-read committed data inside the write queue and only mark notifications actually posted. */
    suspend fun deliverBudgetReminders(now: LocalDateTime, generation: Long,
        send: (com.simplify.app.data.reminders.BudgetReminder) -> Boolean): Int = submit {
        db.withTransaction {
            if (generation != com.simplify.app.data.session.SessionStore.generation || !Accounts.isCurrent(this@AccountRepository)) return@withTransaction 0
            val settings = dao.settings().toModel()
            val reminders = com.simplify.app.data.reminders.BudgetReminderPolicy.due(now,
                dao.payments().map { it.toModel() }, book(dao.budgets(), dao.limits()), settings)
            var sent = 0
            for (reminder in reminders) {
                if (dao.reminderReceipt(reminder.key) == null && generation == com.simplify.app.data.session.SessionStore.generation && send(reminder)) {
                    dao.insertReminderReceipt(com.simplify.app.data.db.BudgetReminderReceipt(reminder.key, now.toString()))
                    sent++
                }
            }
            sent
        }
    }.await()
    val captureStats = dao.observeCaptureStats().stateIn(scope, SharingStarted.Eagerly, com.simplify.app.data.db.CaptureStats(0, null))

    suspend fun setAutoLogEnabled(enabled: Boolean, since: Long = System.currentTimeMillis()) {
        submit {
            val settings = dao.settings() ?: AccountSettingsEntity()
            dao.putSettings(settings.copy(autoLogEnabled = enabled,
                autoLogSince = if (enabled && !settings.autoLogEnabled) since else settings.autoLogSince))
        }.await()
    }

    /** Persist payment and deduplication receipt atomically. Replayed or disabled events do nothing. */
    suspend fun captureNotification(fingerprint: String, payment: Payment, postedAt: Long, generation: Long, eventAt: Long = postedAt): Payment? = submit {
        db.withTransaction {
            val settings = dao.settings()
            if (generation != com.simplify.app.data.session.SessionStore.generation || settings?.autoLogEnabled != true ||
                postedAt < settings.autoLogSince || eventAt < settings.autoLogSince || dao.capture(fingerprint) != null) return@withTransaction null
            val id = dao.insert(PaymentEntity.of(payment, keepId = false))
            dao.insertCapture(com.simplify.app.data.db.NotificationCaptureEntity(fingerprint, id, postedAt))
            payment.copy(id = id)
        }
    }.await()

    suspend fun undoCapture(fingerprint: String, paymentId: Long): Boolean = submit {
        db.withTransaction {
            if (dao.capture(fingerprint)?.paymentId != paymentId) return@withTransaction false
            if (dao.payment(paymentId)?.source != com.simplify.app.data.model.PaymentSource.AutoLog) return@withTransaction false
            dao.delete(paymentId)
            true // Keep the receipt so a reposted notification cannot resurrect the payment.
        }
    }.await()
    @Volatile var aiEpoch: Long = 0
        private set

    val chatHistory = dao.observeChatHistory().map { it.asReversed() }.stateIn(scope, SharingStarted.Eagerly,
        runBlocking(Dispatchers.IO) { dao.chatHistory().asReversed() })
    val conversations = dao.observeConversations().stateIn(scope, SharingStarted.Eagerly,
        runBlocking(Dispatchers.IO) { dao.conversations() })
    fun observeConversation(id: String, limit: Int) = dao.observeConversationTurns(id, limit).map { it.asReversed() }
    fun conversationSnapshot(id: String, limit: Int) = runBlocking(Dispatchers.IO) { dao.conversationTurns(id, limit).asReversed() }
    suspend fun findConversations(query: String): Set<String> {
        val escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return dao.searchConversations("%$escaped%").toSet()
    }
    suspend fun renameConversation(id: String, title: String) { submit { dao.renameConversation(id, title.trim().take(80)) }.await() }
    suspend fun deleteConversation(id: String) { submit { db.withTransaction { dao.deleteConversationTurns(id); dao.deleteConversation(id) } }.await() }
    suspend fun interruptChat(id: String, epoch: Long) { submit { if (epoch == aiEpoch) dao.interruptChat(id) }.await() }

    suspend fun beginChat(turn: AiChatTurnEntity, epoch: Long) {
        submit {
            check(epoch == aiEpoch) { "Account data was cleared" }
            db.withTransaction {
                if (dao.conversation(turn.conversationId) == null) dao.insertConversation(com.simplify.app.data.db.AiConversationEntity(
                    turn.conversationId, if (turn.conversationId == "legacy") "Previous chats" else turn.question.replace(Regex("\\s+"), " ").take(60),
                    turn.createdAtMillis, turn.createdAtMillis))
                dao.insertChatTurn(turn)
                dao.touchConversation(turn.conversationId, turn.createdAtMillis)
            }
        }.await()
    }

    suspend fun finishChat(id: String, status: String, response: String?, epoch: Long): Boolean =
        submit { if (epoch == aiEpoch) dao.updateChatTurn(id, status, response) > 0 else false }.await()

    suspend fun retryChat(turn: AiChatTurnEntity, epoch: Long): Boolean =
        submit { if (epoch == aiEpoch) dao.updateChat(turn) > 0 else false }.await()

    suspend fun cachedInsight(request: InsightsRequest): InsightsResponse? =
        LocalAiCodec.insights(dao.insight(LocalAiCodec.key(request))?.responseJson)

    suspend fun cacheInsight(request: InsightsRequest, result: InsightsResponse, epoch: Long) {
        submit {
            if (epoch == aiEpoch) dao.putInsight(AiInsightEntity(
                LocalAiCodec.key(request), request.week_start, LocalAiCodec.encode(result)))
        }.await()
    }

    init {
        scope.launch {
            for (job in queue) {
                try {
                    job()
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.e("Simplify", "Database write failed", e)
                }
            }
        }
    }

    /** Read once when the account opens, so screens never flash an empty state. */
    private val initial = runBlocking(Dispatchers.IO) {
        Triple(dao.payments().map { it.toModel() }, book(dao.budgets(), dao.limits()), dao.settings().toModel())
    }

    /** All payments, newest first. */
    val payments: StateFlow<List<Payment>> =
        dao.observePayments().map { list -> list.map { it.toModel() } }.stateIn(scope, SharingStarted.Eagerly, initial.first)

    val budgets: StateFlow<BudgetBook> =
        combine(dao.observeBudgets(), dao.observeLimits(), ::book).stateIn(scope, SharingStarted.Eagerly, initial.second)

    val settings: StateFlow<AccountSettings> =
        dao.observeSettings().map { it.toModel() }.stateIn(scope, SharingStarted.Eagerly, initial.third)

    private val rules: StateFlow<Map<String, Category>> =
        dao.observeRules().map { l -> l.associate { it.merchantKey to it.category } }
            .stateIn(scope, SharingStarted.Eagerly, runBlocking(Dispatchers.IO) { dao.rules().associate { it.merchantKey to it.category } })

    // ---- Clock (the demo account stays on the design's day) ----

    fun now(): LocalDateTime = clock()
    fun today(): LocalDate = clock().toLocalDate()
    fun currentMonth(): YearMonth = YearMonth.from(today())

    // ---- Payments ----

    fun get(id: Long): Payment? = payments.value.firstOrNull { it.id == id }

    fun categoryRuleFor(merchant: String): Category? = rules.value[merchant.lowercase()]

    /** Other payments from the same merchant that are not already in [category]. */
    fun othersToMove(payment: Payment, category: Category): List<Payment> =
        payments.value.filter { it.id != payment.id && it.merchant.equals(payment.merchant, ignoreCase = true) && it.category != category }

    fun add(payment: Payment): () -> Unit {
        val id = submit { dao.insert(PaymentEntity.of(payment, keepId = false)) }
        return { write { dao.delete(id.await()) } }
    }

    fun addAll(batch: List<Payment>): () -> Unit {
        val ids = submit { dao.insertAll(batch.map { PaymentEntity.of(it, keepId = false) }) }
        return { write { dao.deleteAll(ids.await()) } }
    }

    /** UI success is emitted only after Room has committed the write. */
    suspend fun addConfirmed(payment: Payment): () -> Unit {
        val id = submit { dao.insert(PaymentEntity.of(payment, keepId = false)) }.await()
        return { write { dao.delete(id) } }
    }

    suspend fun addAllConfirmed(batch: List<Payment>): () -> Unit {
        val ids = submit { dao.insertAll(batch.map { PaymentEntity.of(it, keepId = false) }) }.await()
        return { write { dao.deleteAll(ids) } }
    }

    suspend fun updateConfirmed(payment: Payment, rememberRule: Boolean, moveEarlier: Boolean): () -> Unit {
        val key = payment.merchant.lowercase()
        val previous = submit {
            db.withTransaction {
                val old = dao.payment(payment.id) ?: error("Payment no longer exists")
                val rule = if (rememberRule) dao.rule(key) else null
                val moved = if (rememberRule && moveEarlier) dao.sameMerchantNotIn(key, payment.category).filter { it.id != payment.id } else emptyList()
                dao.upsert(PaymentEntity.of(payment))
                if (rememberRule) {
                    dao.upsertRule(CategoryRuleEntity(key, payment.category))
                    dao.upsertAll(moved.map { it.copy(category = payment.category) })
                }
                Triple(old, rule, moved)
            }
        }.await()
        return {
            write {
                db.withTransaction {
                    dao.upsert(previous.first)
                    if (rememberRule) {
                        if (previous.second == null) dao.deleteRule(key) else dao.upsertRule(previous.second!!)
                        dao.upsertAll(previous.third)
                    }
                }
            }
        }
    }

    suspend fun deleteConfirmed(id: Long) { submit { dao.delete(id) }.await() }

    fun update(payment: Payment): () -> Unit {
        val before = submit {
            val old = dao.payment(payment.id)
            if (old != null) dao.upsert(PaymentEntity.of(payment))
            old
        }
        return { write { before.await()?.let { dao.upsert(it) } } }
    }

    fun delete(id: Long): () -> Unit {
        val before = submit {
            val old = dao.payment(id)
            dao.delete(id)
            old
        }
        return { write { before.await()?.let { dao.upsert(it) } } }
    }

    /** Saves "Always put [merchant] in [category]"; optionally moves its other payments too. */
    fun saveRule(merchant: String, category: Category, moveEarlier: Boolean): () -> Unit {
        val key = merchant.lowercase()
        val before = submit {
            db.withTransaction {
                val rule = dao.rule(key)
                val moved = if (moveEarlier) dao.sameMerchantNotIn(key, category) else emptyList()
                dao.upsertRule(CategoryRuleEntity(key, category))
                dao.upsertAll(moved.map { it.copy(category = category) })
                rule to moved
            }
        }
        return {
            write {
                val (rule, moved) = before.await()
                db.withTransaction {
                    if (rule == null) dao.deleteRule(key) else dao.upsertRule(rule)
                    dao.upsertAll(moved)
                }
            }
        }
    }

    // ---- Budgets (per month) ----

    /** Sets [month]'s monthly budget (null = not set). The month gets its own budget row. */
    fun setMonthly(month: YearMonth, sen: Long?) = editMonth(month) { it.copy(monthlySen = sen?.coerceAtLeast(0)) }

    /** Sets a category's limit for [month] (null = not set). Returns Undo for the toast. */
    fun setLimit(month: YearMonth, c: Category, sen: Long?): () -> Unit =
        editMonth(month) { it.copy(limits = it.limits + (c to sen?.coerceAtLeast(0))) }

    suspend fun setMonthlyConfirmed(month: YearMonth, sen: Long?) {
        confirmBudgetEdit(month) { it.copy(monthlySen = sen?.coerceAtLeast(0)) }
    }

    suspend fun setLimitConfirmed(month: YearMonth, c: Category, sen: Long?) {
        confirmBudgetEdit(month) { it.copy(limits = it.limits + (c to sen?.coerceAtLeast(0))) }
    }

    /** Increment against the latest database value, so rapid taps cannot lose updates. */
    suspend fun adjustLimit(month: YearMonth, c: Category, delta: Long): Pair<Long, () -> Unit> {
        val (budget, undo) = confirmBudgetEdit(month) { b ->
            b.copy(limits = b.limits + (c to ((b.limit(c) ?: 0L) + delta).coerceAtLeast(0)))
        }
        return (budget.limit(c) ?: 0L) to undo
    }

    suspend fun assignRemainingToOther(month: YearMonth): Pair<Long, () -> Unit> {
        val (budget, undo) = confirmBudgetEdit(month) { b ->
            b.copy(limits = b.limits + (Category.Other to ((b.limit(Category.Other) ?: 0L) + (b.unassignedSen ?: 0L).coerceAtLeast(0))))
        }
        return (budget.limit(Category.Other) ?: 0L) to undo
    }

    private data class BudgetChange(val previous: Pair<MonthBudgetEntity?, List<CategoryLimitEntity>>, val budget: Budget)

    private suspend fun confirmBudgetEdit(month: YearMonth, change: (Budget) -> Budget): Pair<Budget, () -> Unit> {
        val (done, undo) = editMonthOperation(month, change)
        return done.await().budget to undo
    }

    private fun editMonth(month: YearMonth, change: (Budget) -> Budget): () -> Unit = editMonthOperation(month, change).second

    private fun editMonthOperation(month: YearMonth, change: (Budget) -> Budget): Pair<CompletableDeferred<BudgetChange>, () -> Unit> {
        val key = month.toString()
        val before = submit {
            db.withTransaction {
                val previous = dao.budget(key) to dao.limitsFor(key)
                val now = book(dao.budgets(), dao.limits()).forMonth(month) // carried forward if the month has none yet
                val next = change(now)
                dao.upsertBudget(MonthBudgetEntity(key, next.monthlySen))
                dao.upsertLimits(Category.entries.map { CategoryLimitEntity(key, it, next.limit(it)) })
                BudgetChange(previous, next)
            }
        }
        val undo: () -> Unit = {
            write {
                val (b, limits) = before.await().previous
                db.withTransaction {
                    dao.deleteBudget(key)
                    dao.deleteLimits(key)
                    b?.let { dao.upsertBudget(it) }
                    dao.upsertLimits(limits)
                }
            }
        }
        return before to undo
    }

    fun setAlertAt80(on: Boolean) = write { dao.putSettings((dao.settings() ?: AccountSettingsEntity()).copy(alertAt80 = on)) }
    fun setSundaySummary(on: Boolean) = write { dao.putSettings((dao.settings() ?: AccountSettingsEntity()).copy(sundaySummary = on)) }
    suspend fun setAlertAt80Confirmed(on: Boolean) { submit { dao.putSettings((dao.settings() ?: AccountSettingsEntity()).copy(alertAt80 = on)) }.await() }
    suspend fun setSundaySummaryConfirmed(on: Boolean) { submit { dao.putSettings((dao.settings() ?: AccountSettingsEntity()).copy(sundaySummary = on)) }.await() }

    // ---- Whole account ----

    /** Settings › Delete all my data: this account only. */
    fun clearAll() = write { dao.clearAll(); aiEpoch++ }
    suspend fun clearAllConfirmed() { submit { dao.clearAll(); aiEpoch++ }.await() }

    /** Demo account: rebuild it in [scenario] (Settings › Demo data). */
    fun applyScenario(scenario: DemoScenario) = write { seed(db, scenario); aiEpoch++ }

    /** "Try the demo account" again on an open demo account: refill it if it was emptied. */
    internal suspend fun seedIfEmptyNow() {
        submit { seedIfEmpty(db) }.await()
    }

    /** Waits until every write made so far is saved (tests, and before closing). */
    suspend fun flush() {
        val done = CompletableDeferred<Unit>()
        queue.send { done.complete(Unit) }
        done.await()
    }

    /** Saves what is queued, stops the live queries, then closes the database file. */
    internal fun close() {
        runBlocking {
            flush()
            queue.close()
            scope.coroutineContext[Job]?.cancelAndJoin()
        }
        db.close()
    }

    private fun <T> submit(block: suspend () -> T): CompletableDeferred<T> {
        val result = CompletableDeferred<T>()
        val sent = queue.trySend {
            try { result.complete(block()) }
            catch (error: Exception) { result.completeExceptionally(error) }
        }
        if (sent.isFailure) result.completeExceptionally(IllegalStateException("Account is closed"))
        return result
    }

    private fun write(block: suspend () -> Unit) {
        queue.trySend(block)
    }

    internal companion object {
        /** "Try the demo account" on a demo database that is still empty. */
        suspend fun seedIfEmpty(db: AccountDatabase) {
            val dao = db.dao()
            if (dao.paymentCount() == 0 && dao.budgets().isEmpty()) seed(db, DemoScenario.OnTrack)
        }

        suspend fun seed(db: AccountDatabase, scenario: DemoScenario) = db.withTransaction {
            val dao = db.dao()
            dao.clearAll()
            dao.insertAll(DemoSeed.payments(scenario).map { PaymentEntity.of(it, keepId = false) })
            DemoSeed.budgets(scenario).forEach { (month, b) ->
                dao.upsertBudget(MonthBudgetEntity(month.toString(), b.monthlySen))
                dao.upsertLimits(Category.entries.map { CategoryLimitEntity(month.toString(), it, b.limit(it)) })
            }
        }

        fun book(budgets: List<MonthBudgetEntity>, limits: List<CategoryLimitEntity>): BudgetBook {
            val byMonth = limits.groupBy { it.month }
            return BudgetBook(
                budgets.associate { b ->
                    YearMonth.parse(b.month) to Budget(
                        b.monthlySen,
                        Category.entries.associateWith { c -> byMonth[b.month]?.firstOrNull { it.category == c }?.limitSen },
                    )
                }
            )
        }

        fun AccountSettingsEntity?.toModel() =
            this?.let { AccountSettings(it.alertAt80, it.sundaySummary, it.autoLogEnabled, it.autoLogSince) } ?: AccountSettings()
    }
}
