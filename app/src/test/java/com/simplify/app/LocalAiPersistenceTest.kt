package com.simplify.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.simplify.app.data.ai.*
import com.simplify.app.data.db.*
import com.simplify.app.data.model.*
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import com.simplify.app.ui.screens.add.*
import com.simplify.app.ui.screens.ask.*
import com.simplify.app.ui.screens.spending.SpendingToasts
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalAiPersistenceTest {
    @get:Rule val folder = TemporaryFolder()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val dispatcher = UnconfinedTestDispatcher()
    private val stores = mutableListOf<ViewModelStore>()
    private val uid = "18d873d6-41f5-4be5-a50e-7bf4a6e79543"
    private val otherUid = "2b5a2bab-897a-4398-967e-d9ccbd77522c"
    private val storage = object : SessionStorage {
        var saved = Session(SessionMode.None)
        override fun read() = saved
        override fun write(s: Session) { saved = s }
    }
    private val reply = AskResponse("Saved local answer", "RM 12.50", listOf(TableRowDto("Food", 12.5)), 0)

    private fun open() {
        Accounts.initForTests { name -> Room.databaseBuilder(context, AccountDatabase::class.java, folder.root.resolve(name).path)
            .addMigrations(AccountDatabase.MIGRATION_1_2, AccountDatabase.MIGRATION_2_3, AccountDatabase.MIGRATION_3_4, AccountDatabase.MIGRATION_4_5, AccountDatabase.MIGRATION_5_6).build() }
        SessionStore.start(storage)
    }
    private fun <T : ViewModel> keep(vm: T): T = vm.also {
        stores += ViewModelStore().apply { put(UUID.randomUUID().toString(), vm) }
    }
    private fun closeScreens() { stores.forEach { it.clear() }; stores.clear() }
    private fun restart() { closeScreens(); Accounts.closeCurrent(); open() }
    private suspend fun <T> StateFlow<T>.await(ok: (T) -> Boolean): T = withTimeout(5_000) { first(ok) }

    @Before fun setup() { Dispatchers.setMain(dispatcher); open(); SessionStore.signedIn("Same name", uid) }
    @After fun teardown() { closeScreens(); SessionStore.signOut(); Accounts.closeCurrent(); Dispatchers.resetMain() }

    @Test fun batchEditsAndRemovalSaveOnlyOnConfirmation() = runBlocking {
        val api = object : AiApi by FakeAiApi(0), BatchQuickAdd {
            override suspend fun drafts(request: QuickAddRequest): List<QuickAddResponse> {
                val food = QuickAddResponse(6.50, "Breakfast", null, "Food", "", emptyList())
                return listOf(food, food.copy(merchant = "Lunch", amount = 12.0),
                    food.copy(merchant = "Grab", amount = 18.0), food.copy(merchant = "Allowance", amount = 100.0, kind = "Income"))
            }
        }
        val repo = Accounts.current
        val vm = keep(com.simplify.app.ui.screens.spending.QuickAddViewModel(api))
        vm.onText("早餐6.5 午餐12 Grab18 收到100")
        dispatcher.scheduler.advanceTimeBy(601)
        assertEquals(4, vm.state.value.reviewed.size)
        vm.selectDraft(1)
        vm.onAmount("")
        assertFalse(vm.state.value.canSave)
        vm.onAmount("13")
        vm.selectDraft(2)
        vm.removeDraft()
        assertTrue(repo.payments.value.isEmpty())
        vm.save()
        vm.save()
        val saved = repo.payments.await { it.size == 3 }
        assertEquals(1950L, saved.filter { it.kind == PaymentKind.Expense }.sumOf { it.amountSen })
        assertEquals(10000L, saved.single { it.kind == PaymentKind.Income }.amountSen)
    }

    @Test fun chatScopesStayWithConversationAcrossRestart() = runBlocking {
        val api = object : AiApi by FakeAiApi(0) {
            override suspend fun intent(input: IntentInput): QueryScope {
                assertNull(input.previous)
                return QueryScope(input.today.substring(0, 8) + "01", input.today, category = "Food")
            }
            override suspend fun ask(request: AskRequest): AskResponse = reply
        }
        val vm = keep(AskViewModel(api))
        vm.send("吃饭")
        vm.state.await { !it.busy && it.items.any { item -> item is ChatItem.Answer } }
        restart()
        val restored = keep(AskViewModel(api))
        restored.send("那上个月呢？")
        restored.state.await { !it.busy && it.items.filterIsInstance<ChatItem.Answer>().size == 2 }
        restored.send("只算周末。")
        restored.state.await { !it.busy && it.items.filterIsInstance<ChatItem.Answer>().size == 3 }
        val turns = Accounts.current.conversationSnapshot(restored.state.value.conversationId!!, 3)
        val scope = LocalAiCodec.answer(turns.last().responseJson)!!.context!!.scope
        assertEquals("Food", scope.category)
        assertEquals("weekend", scope.days)
        assertNotNull(scope.compareStart)
        restored.newConversation()
        restored.send("新问题")
        restored.state.await { !it.busy && it.items.any { item -> item is ChatItem.Answer } }
        Unit
    }

    @Test fun agentRequiresConfirmationAndUndoDoesNotOverwriteLaterChanges() = runBlocking {
        val repo = Accounts.current
        repo.addConfirmed(Payment(0, "Grab", 1200, Category.Food, repo.now(), source = PaymentSource.Manual))
        val original = repo.payments.await { it.size == 1 }.single()
        val api = object : AiApi by FakeAiApi(0) {
            override suspend fun intent(input: IntentInput) = QueryScope(input.today, input.today,
                merchant = "Grab", action = ActionSpec("categorize", "Transport"))
        }
        val vm = keep(AskViewModel(api))
        vm.send("Move Grab to transport")
        vm.state.await { it.canConfirm && !it.busy && it.items.any { item -> item is ChatItem.Answer } }
        assertEquals(original, repo.payments.value.single())
        vm.cancelAction()
        vm.applyAction()
        assertEquals(original, repo.payments.value.single())
        vm.send("Move Grab to transport")
        vm.state.await { it.canConfirm && !it.busy && it.items.filterIsInstance<ChatItem.Answer>().size == 2 }
        vm.applyAction()
        vm.applyAction()
        vm.state.await { it.canUndo }
        repo.payments.await { it.single().category == Category.Transport }
        vm.applyAction(true)
        repo.payments.await { it.single() == original }
        val proposal = repo.propose(ActionSpec("categorize", "Bills"), listOf(original.id), "", api)
        repo.updateConfirmed(original.copy(amountSen = 2000), false, false)
        assertTrue(runCatching { repo.confirmProposal(proposal) }.isFailure)
        repo.payments.await { it.single().amountSen == 2000L }
        val move = repo.propose(ActionSpec("categorize", "Bills"), listOf(original.id), "", api)
        val undo = repo.confirmProposal(move)
        repo.updateConfirmed(original.copy(amountSen = 3000), false, false)
        assertTrue(runCatching { undo() }.isFailure)
    }

    @Test fun agentCreatesAndReversesCategoryBudgetRuleBillAndSplit() = runBlocking {
        val repo = Accounts.current
        val api = FakeAiApi(0)
        suspend fun apply(spec: ActionSpec, ids: List<Long> = emptyList()) =
            repo.confirmProposal(repo.propose(spec, ids, "test", api))
        val categoryUndo = apply(ActionSpec("category", name = "Aquarium"))
        val pets = repo.categories.await { list -> list.any { it.title == "Aquarium" } }.first { it.title == "Aquarium" }
        categoryUndo()
        repo.categories.await { list -> list.none { it.id == pets.id } }
        val month = repo.currentMonth()
        val undo = apply(ActionSpec("budget", "Food", amount = 150.0))
        repo.budgets.await { it.forMonth(month).limit(Category.Food) == 15000L }
        undo()
        repo.budgets.await { it.forMonth(month).limit(Category.Food) == null }
        val rule = apply(ActionSpec("rule", "Food", name = "Cafe"))
        rule()
        val bill = apply(ActionSpec("bill", "Bills", "Phone", 40.0, repo.today().toString()))
        repo.templates.await { it.singleOrNull()?.amountSen == 4000L }
        bill()
        repo.templates.await { it.isEmpty() }
        repo.addConfirmed(Payment(0, "Market", 10000, Category.Other, repo.now()))
        val original = repo.payments.await { it.size == 1 }.single()
        val split = ActionSpec("split", parts = listOf(Allocation("Food", 70.0), Allocation("Shopping", 30.0)))
        val merge = apply(split, listOf(original.id))
        val parts = repo.payments.await { it.size == 2 }
        assertEquals(10000L, parts.sumOf { it.amountSen })
        merge()
        repo.payments.await { it.singleOrNull() == original }
        Unit
    }

    @Test fun combinedBudgetAndBreakfastConfirmAndUndoTogether() = runBlocking {
        val repo = Accounts.current
        var extracted = ""
        val api = object : AiApi by FakeAiApi(0), BatchQuickAdd {
            override suspend fun intent(input: IntentInput) = QueryScope(input.today, input.today, actions = listOf(
                ActionSpec("budget", "Food", amount = 1200.0, instruction = "Set food budget RM1200"),
                ActionSpec("add", instruction = "Breakfast today RM10")))
            override suspend fun drafts(request: QuickAddRequest): List<QuickAddResponse> {
                extracted = request.text
                return listOf(QuickAddResponse(10.0, "Breakfast", null, "Food", "", emptyList()))
            }
        }
        val vm = keep(AskViewModel(api))
        vm.send("Set food budget 1200 and breakfast today 10rm")
        vm.state.await { it.canConfirm && !it.busy && it.items.any { row -> row is ChatItem.Answer } }
        assertEquals("Breakfast today RM10", extracted)
        assertTrue(repo.payments.value.isEmpty())
        val savedPreview = repo.chatHistory.await { list -> list.any { it.status == "complete" } }.last { it.status == "complete" }
        assertTrue(LocalAiCodec.answer(savedPreview.responseJson)!!.answer.contains("1,200.00"))
        vm.applyAction()
        vm.state.await { it.canUndo }
        repo.payments.await { it.size == 1 }
        repo.budgets.await { it.forMonth(repo.currentMonth()).limit(Category.Food) == 120000L }
        vm.applyAction(true)
        vm.state.await { it.actionStatus == "Undone." }
        repo.payments.await { it.isEmpty() }
        repo.budgets.await { it.forMonth(repo.currentMonth()).limit(Category.Food) == null }
        val original = repo.budgets.value.forMonth(repo.currentMonth())
        val invalid = Proposal(LedgerEdit.Batch(listOf(
            LedgerEdit.Limit(repo.currentMonth(), Category.Food, 120000, original),
            LedgerEdit.Move(listOf(Payment(9999, "Missing", 100, Category.Food, repo.now())), Category.Bills)
        )), "", repo.aiEpoch)
        assertTrue(runCatching { repo.confirmProposal(invalid) }.isFailure)
        assertEquals(original, repo.budgets.value.forMonth(repo.currentMonth()))
    }

    @Test fun partialChatIsVisibleButOnlyCompleteAnswerIsPersisted() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val api = object : AiApi by FakeAiApi(0), StreamingAskApi {
            override suspend fun intent(input: IntentInput) = QueryScope(input.today, input.today)
            override fun streamAsk(request: AskRequest) = kotlinx.coroutines.flow.flow {
                emit(AskStreamEvent("delta", "First "))
                gate.await()
                emit(AskStreamEvent("delta", "second"))
                emit(AskStreamEvent("done", response = AskResponse("First second", "", emptyList(), 0)))
            }
        }
        val vm = keep(AskViewModel(api))
        vm.send("Explain spending")
        vm.state.await { it.items.filterIsInstance<ChatItem.Answer>().any { a -> a.text == "First " && a.streaming } }
        assertTrue(vm.state.value.busy)
        assertFalse(Accounts.current.chatHistory.value.any { it.status == "complete" })
        gate.complete(Unit)
        vm.state.await { !it.busy && it.items.filterIsInstance<ChatItem.Answer>().any { a -> a.text == "First second" && !a.streaming } }
        restart()
        val restored = keep(AskViewModel(api))
        assertEquals("First second", restored.state.value.items.filterIsInstance<ChatItem.Answer>().single().text)
    }

    @Test fun stoppingPartialChatDoesNotPersistAnAnswer() = runBlocking {
        val api = object : AiApi by FakeAiApi(0), StreamingAskApi {
            override suspend fun intent(input: IntentInput) = QueryScope(input.today, input.today)
            override fun streamAsk(request: AskRequest) = kotlinx.coroutines.flow.flow {
                emit(AskStreamEvent("delta", "Partial"))
                awaitCancellation()
            }
        }
        val vm = keep(AskViewModel(api))
        vm.send("Explain spending")
        vm.state.await { it.items.filterIsInstance<ChatItem.Answer>().any { a -> a.streaming } }
        vm.stop()
        vm.state.await { !it.busy && it.items.any { a -> a is ChatItem.Failed && a.stopped } }
        assertFalse(Accounts.current.chatHistory.value.any { it.status == "complete" })
    }

    @Test fun askAnswersSurviveRestartAndOpeningNeverCallsAi() = runBlocking {
        var calls = 0
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse { calls++; return reply }
        }
        val vm = keep(AskViewModel(ai))
        vm.send("My spending?")
        vm.state.await { it.items.any { item -> item is ChatItem.Answer } }
        restart()
        val restored = keep(AskViewModel(ai))
        val answer = restored.state.value.items.filterIsInstance<ChatItem.Answer>().single()
        assertEquals(reply.answer, answer.text)
        assertEquals(reply.highlight, answer.highlight)
        assertEquals("12.50", answer.table.single().value)
        assertEquals(1, calls)
        assertEquals(uid, SessionStore.session.value.userId)
    }

    @Test fun failedAndInterruptedQuestionsRemainRetryableWithoutDuplicatingTurns() = runBlocking {
        var calls = 0
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse {
                calls++
                if (calls == 1) throw AiException("offline")
                return reply
            }
        }
        val vm = keep(AskViewModel(ai))
        vm.send("Retry this")
        vm.state.await { !it.busy && it.items.lastOrNull() is ChatItem.Failed }
        restart()
        val restored = keep(AskViewModel(ai))
        assertTrue(restored.state.value.items.last() is ChatItem.Failed)
        assertEquals(1, calls)
        restored.retry()
        restored.state.await { it.items.lastOrNull() is ChatItem.Answer }
        assertEquals(1, Accounts.current.chatHistory.value.size)
        assertEquals(2, calls)

        val blocked = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse = awaitCancellation()
        }
        val pending = keep(AskViewModel(blocked))
        pending.send("Interrupted")
        Accounts.current.chatHistory.await { it.lastOrNull()?.question == "Interrupted" }
        restart()
        val recovered = keep(AskViewModel(ai))
        assertTrue(recovered.state.value.items.last() is ChatItem.Failed)
        assertFalse(recovered.state.value.busy)
        assertEquals(2, calls)
    }

    @Test fun retryingAnOlderFailedQuestionPreservesTheNewerAnswerAndOrder() = runBlocking {
        var calls = 0
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse {
                calls++
                if (calls == 1) throw AiException("offline")
                return reply.copy(answer = "Answer: ${request.question}")
            }
        }
        val vm = keep(AskViewModel(ai))
        vm.send("Older")
        val failed = vm.state.await { !it.busy && it.items.lastOrNull() is ChatItem.Failed }.items.last() as ChatItem.Failed
        vm.send("Newer")
        vm.state.await { !it.busy && it.items.lastOrNull() is ChatItem.Answer }
        vm.retry(failed.key)
        val done = vm.state.await { it.items.filterIsInstance<ChatItem.Answer>().size == 2 }
        assertEquals(listOf("Answer: Older", "Answer: Newer"), done.items.filterIsInstance<ChatItem.Answer>().map { it.text })
        assertEquals(2, Accounts.current.chatHistory.value.size)
        assertEquals(3, calls)
    }

    @Test fun insightsAreCachedOnDiskAndChangingTransactionsRegeneratesThem() = runBlocking {
        var calls = 0
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun insights(request: InsightsRequest): InsightsResponse {
                calls++; return InsightsResponse(listOf(InsightNoteDto("Food", "analysis-$calls")))
            }
        }
        val repo = Accounts.current
        val day = WeekMath.lastWeekStart(repo.today()).atTime(12, 0)
        repo.addConfirmed(Payment(0, "Cafe", 1000, Category.Food, day, "", PaymentSource.Manual))
        repo.payments.await { it.size == 1 }
        val vm = keep(InsightsViewModel(ai))
        vm.state.await { it.notes?.firstOrNull()?.text == "analysis-1" }
        restart()
        val restored = keep(InsightsViewModel(ai))
        restored.state.await { it.notes?.firstOrNull()?.text == "analysis-1" }
        assertEquals(1, calls)
        val payment = Accounts.current.payments.value.single().copy(amountSen = 2000)
        Accounts.current.updateConfirmed(payment, false, false)
        restored.state.await { it.notes?.firstOrNull()?.text == "analysis-2" }
        assertEquals(2, calls)
    }

    @Test fun switchingSameNamedUsersIsolatesHistoryCachesDraftsAndLateToasts() = runBlocking {
        val old = Accounts.current
        old.beginChat(AiChatTurnEntity("one", "Private question", "12:00", "DECEMBER", 0, "complete", LocalAiCodec.encode(reply)), old.aiEpoch)
        val request = InsightsRequest("2026-11-23", listOf(TransactionDto("2026-11-23", "Cafe", 10.0, "Food")))
        old.cacheInsight(request, InsightsResponse(listOf(InsightNoteDto("Food", "Private analysis"))), old.aiEpoch)
        ImportSession.pendingUri = Uri.parse("content://private/statement")
        ImportSession.plan = ImportPlan("private.pdf", emptyList(), emptyList(), emptyList())
        QuickAddPrefill.set(QuickAddPrefill.Prefill("Private merchant", 1000, Category.Food, null))
        SpendingToasts.saved("10.00", Category.Food) {}
        AskRequests.events.send("Private question")
        val generation = SessionStore.generation
        SessionStore.signedIn("Same name", otherUid)
        assertTrue(Accounts.current.chatHistory.value.isEmpty())
        assertNull(Accounts.current.cachedInsight(request))
        assertNull(ImportSession.plan)
        assertNull(ImportSession.pendingUri)
        assertNull(QuickAddPrefill.take())
        assertNotEquals(generation, SessionStore.generation)
        SpendingToasts.saved(old, "10.00", Category.Food) {}
        assertNull(withTimeoutOrNull(100) { SpendingToasts.events.flow.first() })
        assertNull(withTimeoutOrNull(100) { AskRequests.events.flow.first() })
        SessionStore.signedIn("Renamed", uid)
        assertEquals("Private question", Accounts.current.chatHistory.value.single().question)
        assertNotNull(Accounts.current.cachedInsight(request))
    }

    @Test fun deletingAccountDataCannotBeUndoneByAnInFlightAiResponse() = runBlocking {
        val gate = CompletableDeferred<AskResponse>()
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse = gate.await()
        }
        val repo = Accounts.current
        val epoch = repo.aiEpoch
        val vm = keep(AskViewModel(ai))
        vm.send("Delete while waiting")
        repo.chatHistory.await { it.isNotEmpty() }
        repo.clearAllConfirmed()
        gate.complete(reply)
        vm.state.await { !it.busy && it.items.none { row -> row is ChatItem.Answer || row is ChatItem.Question } }
        val request = InsightsRequest("2026-11-23", emptyList())
        repo.cacheInsight(request, InsightsResponse(emptyList()), epoch)
        assertNull(repo.cachedInsight(request))
        restart()
        assertTrue(Accounts.current.chatHistory.value.isEmpty())
    }

    @Test fun conversationsCanBeReopenedSearchedRenamedAndDeletedWithoutAiCalls() = runBlocking {
        var calls = 0
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse { calls++; return reply }
        }
        val vm = keep(AskViewModel(ai))
        vm.send("Food 50%_discount")
        val first = vm.state.await { !it.busy && it.items.lastOrNull() is ChatItem.Answer }.conversationId!!
        vm.state.await { it.conversations.size == 1 }
        vm.onInput("First draft")
        vm.newConversation()
        vm.send("Toll spending")
        val second = vm.state.await { !it.busy && it.items.lastOrNull() is ChatItem.Answer }.conversationId!!
        vm.state.await { it.conversations.size == 2 }
        assertNotEquals(first, second)
        assertTrue(vm.renameConversation(first, "Food plan"))
        vm.onHistoryQuery("%_")
        vm.state.await { it.historyQuery == "%_" && it.history.size == 1 }
        assertEquals(first, vm.state.value.history.single().id)
        vm.openConversation(first)
        val reopened = vm.state.await { !it.loadingHistory && it.items.filterIsInstance<ChatItem.Question>().singleOrNull()?.text == "Food 50%_discount" }
        assertEquals("First draft", reopened.input)
        assertEquals("Food plan", reopened.conversationTitle)
        assertEquals(2, calls)
        assertTrue(vm.deleteConversation(first))
        vm.state.await { it.conversations.size == 1 && it.conversationId == null }
        restart()
        val restored = keep(AskViewModel(ai))
        assertEquals(second, restored.state.value.conversationId)
        assertEquals("Toll spending", restored.state.value.items.filterIsInstance<ChatItem.Question>().single().text)
        assertEquals(2, calls)
    }

    @Test fun stoppingAndDeletingPendingConversationCannotResurrectMessages() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse { entered.complete(Unit); return awaitCancellation() }
        }
        val vm = keep(AskViewModel(ai))
        vm.send("Stop this")
        entered.await()
        vm.stop()
        val stopped = vm.state.await { !it.busy && (it.items.lastOrNull() as? ChatItem.Failed)?.stopped == true }
        assertTrue((stopped.items.last() as ChatItem.Failed).stopped)
        assertTrue(vm.deleteConversation(stopped.conversationId!!))
        restart()
        assertTrue(Accounts.current.chatHistory.value.isEmpty())
        assertTrue(Accounts.current.conversations.value.isEmpty())
    }

    @Test fun questionFromAnotherScreenIsKeptWhileAResponseIsRunning() = runBlocking {
        var calls = 0
        val entered = CompletableDeferred<Unit>()
        val ai = object : AiApi by FakeAiApi(0) {
            override suspend fun ask(request: AskRequest): AskResponse {
                calls++
                if (calls == 1) { entered.complete(Unit); return awaitCancellation() }
                return reply
            }
        }
        val vm = keep(AskViewModel(ai))
        vm.send("First question")
        entered.await()
        vm.send("Question from last week")
        assertEquals("Question from last week", vm.state.value.input)
        assertNotNull(vm.state.value.historyError)
        assertEquals(1, calls)
        vm.stop()
        vm.state.await { !it.busy }
        vm.sendTyped()
        vm.state.await { !it.busy && it.items.lastOrNull() is ChatItem.Answer }
        assertEquals(2, calls)
    }

    @Test fun longConversationCanLoadAllTurnsBeyondTheOldTwoHundredLimit() = runBlocking {
        val repo = Accounts.current
        repeat(205) { index -> repo.beginChat(AiChatTurnEntity("turn-$index", "Question $index", "12:00", "DECEMBER", 0,
            "complete", LocalAiCodec.encode(reply), conversationId = "long", createdAtMillis = index.toLong() + 1), repo.aiEpoch) }
        repo.conversations.await { it.singleOrNull()?.turnCount == 205 }
        val vm = keep(AskViewModel(FakeAiApi(0)))
        assertEquals(100, vm.state.value.items.filterIsInstance<ChatItem.Question>().size)
        assertTrue(vm.state.value.canLoadEarlier)
        vm.loadEarlier()
        vm.state.await { !it.loadingHistory && it.items.filterIsInstance<ChatItem.Question>().size == 200 }
        vm.loadEarlier()
        val all = vm.state.await { !it.loadingHistory && !it.canLoadEarlier }
        assertEquals(205, all.items.filterIsInstance<ChatItem.Question>().size)
        assertEquals("Question 0", all.items.filterIsInstance<ChatItem.Question>().first().text)
    }

    @Test fun versionFourChatHistoryMigratesToLegacyConversationWithoutTruncation() = runBlocking {
        val path = folder.root.resolve("v4-chat.db")
        Room.databaseBuilder(context, AccountDatabase::class.java, path.path).build().let { fresh ->
            fresh.openHelper.writableDatabase
            fresh.close()
        }
        SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READWRITE).use { old ->
            old.execSQL("DROP TABLE ai_chat_turns")
            old.execSQL("DROP TABLE ai_conversations")
            old.execSQL("DROP TABLE room_master_table")
            old.execSQL("CREATE TABLE ai_chat_turns (id TEXT NOT NULL PRIMARY KEY, question TEXT NOT NULL, time TEXT NOT NULL, monthName TEXT NOT NULL, payments INTEGER NOT NULL, status TEXT NOT NULL, responseJson TEXT)")
            old.beginTransaction()
            try {
                repeat(205) { old.execSQL("INSERT INTO ai_chat_turns VALUES (?, ?, '12:00', 'DECEMBER', 0, 'failed', NULL)", arrayOf("old-$it", "Old question $it")) }
                old.setTransactionSuccessful()
            } finally { old.endTransaction() }
            old.execSQL("ALTER TABLE payments DROP COLUMN kind")
            old.execSQL("ALTER TABLE payments DROP COLUMN splitGroup")
            old.execSQL("ALTER TABLE payments DROP COLUMN needsTypeReview")
            old.execSQL("DROP TABLE categories")
            old.execSQL("DROP TABLE payment_templates")
            old.version = 4
        }
        val migrated = Room.databaseBuilder(context, AccountDatabase::class.java, path.path)
            .addMigrations(AccountDatabase.MIGRATION_4_5, AccountDatabase.MIGRATION_5_6).build()
        try {
            val legacy = migrated.dao().conversations().single()
            assertEquals("Previous chats", legacy.title)
            assertEquals(205, legacy.turnCount)
            assertEquals(0L, legacy.createdAtMillis)
            assertEquals(205, migrated.dao().conversationTurns("legacy", 300).size)
            assertEquals("Old question 0", migrated.dao().conversationTurns("legacy", 300).last().question)
        } finally { migrated.close() }
    }

    @Test fun existingVersionOneLedgerMigratesWithoutLosingPayments() = runBlocking {
        val path = folder.root.resolve("legacy.db")
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL("CREATE TABLE payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, merchant TEXT NOT NULL, merchantKey TEXT NOT NULL, amountSen INTEGER NOT NULL, category TEXT NOT NULL, time TEXT NOT NULL, note TEXT NOT NULL, source TEXT NOT NULL)")
            db.execSQL("CREATE INDEX index_payments_time ON payments(time)")
            db.execSQL("CREATE INDEX index_payments_merchantKey ON payments(merchantKey)")
            db.execSQL("CREATE TABLE category_rules (merchantKey TEXT NOT NULL PRIMARY KEY, category TEXT NOT NULL)")
            db.execSQL("CREATE TABLE category_limits (month TEXT NOT NULL, category TEXT NOT NULL, limitSen INTEGER, PRIMARY KEY(month, category))")
            db.execSQL("CREATE TABLE month_budgets (month TEXT NOT NULL PRIMARY KEY, monthlySen INTEGER)")
            db.execSQL("CREATE TABLE account_settings (id INTEGER NOT NULL PRIMARY KEY, alertAt80 INTEGER NOT NULL, sundaySummary INTEGER NOT NULL)")
            db.execSQL("INSERT INTO payments VALUES (1, 'Existing Cafe', 'existing cafe', 1250, 'Food', '2026-12-01 12:00:00', '', 'Manual')")
            db.version = 1
        }
        val db = Room.databaseBuilder(context, AccountDatabase::class.java, path.path)
            .addMigrations(AccountDatabase.MIGRATION_1_2, AccountDatabase.MIGRATION_2_3, AccountDatabase.MIGRATION_3_4, AccountDatabase.MIGRATION_4_5, AccountDatabase.MIGRATION_5_6).build()
        try {
            assertEquals(1250L, db.dao().payments().single().amountSen)
            db.dao().insertChatTurn(AiChatTurnEntity("new", "Still works", "12:00", "DECEMBER", 1, "pending"))
            assertEquals("Still works", db.dao().chatHistory().single().question)
        } finally { db.close() }
    }
}
