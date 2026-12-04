package com.simplify.app.platform

import android.content.Context
import androidx.work.*
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object BudgetReminderScheduler {
    const val WORK_NAME = "simplify-local-budget-reminders"
    fun update(context: Context, enabled: Boolean) {
        val manager = WorkManager.getInstance(context)
        if (!enabled) { manager.cancelUniqueWork(WORK_NAME); return }
        val request = PeriodicWorkRequestBuilder<BudgetReminderWorker>(15, TimeUnit.MINUTES)
            .setInitialDelay(15, TimeUnit.MINUTES).build()
        manager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

/** WorkManager survives process death/reboots. It deliberately uses no network constraints. */
class BudgetReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        withContext(Dispatchers.Main.immediate) { SessionStore.init(applicationContext) }
        BudgetReminderRuntime.evaluate(applicationContext)
        Result.success()
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { Result.retry() }
}

object BudgetReminderRuntime {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var initialized = false
    private val _permissions = MutableStateFlow(ReminderPermission(false, false))
    val permissions: StateFlow<ReminderPermission> = _permissions.asStateFlow()

    @OptIn(FlowPreview::class)
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        BudgetNotifications.channels(app)
        BillNotifications.channel(app)
        AccountSessionEffects.register { BudgetNotifications.cancelVisible(app) }
        AccountSessionEffects.register { BillNotifications.cancelVisible(app) }
        refreshPermissions(app)
        scope.launch {
            SessionStore.session.collectLatest { session ->
                if (session.mode != SessionMode.Google) { BudgetReminderScheduler.update(app, false); return@collectLatest }
                val repo = runCatching { Accounts.current }.getOrNull() ?: return@collectLatest
                combine(repo.payments, repo.budgets, repo.settings, repo.templates, _permissions) { _, _, _, _, _ -> repo.settings.value }
                    .debounce(1000) // Do not warn on intermediate budget digits while the user is typing.
                    .collect { settings ->
                        BudgetReminderScheduler.update(app, settings.alertAt80 || settings.sundaySummary || repo.templates.value.any { it.intervalMonths > 0 && !it.paused })
                        try { evaluate(app) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { /* Retry at the next committed change or scheduled check. */ }
                    }
            }
        }
    }
    fun refreshPermissions(context: Context) { _permissions.value = BudgetNotifications.permissions(context) }
    fun checkNow(context: Context) {
        refreshPermissions(context)
        scope.launch {
            try { evaluate(context.applicationContext) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Scheduled work will retry. */ }
        }
    }
    suspend fun evaluate(context: Context, now: LocalDateTime = LocalDateTime.now()): Int {
        if (SessionStore.session.value.mode != SessionMode.Google) return 0
        val repo = runCatching { Accounts.current }.getOrNull() ?: return 0
        val generation = SessionStore.generation
        val owner = AppEntryRequests.owner()
        BillNotifications.cancelInactive(context, owner, repo.templates.value.filter {
            !it.paused && it.intervalMonths > 0 && java.time.LocalDate.parse(it.nextDate) <= now.toLocalDate()
        }.map { it.id }.toSet())
        BudgetNotifications.channels(context)
        return repo.deliverBudgetReminders(now, generation) { BudgetNotifications.post(context, it, owner, generation) } +
            repo.deliverBillReminders(now, generation) { BillNotifications.post(context, it, owner, generation) }
    }
}
