package com.simplify.app.data.autolog

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import com.simplify.app.platform.TngNotificationListener
import com.simplify.app.widget.SimplifyWidgets
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class AutoLogStatus(val access: Boolean = false, val enabled: Boolean = false, val connected: Boolean = false,
    val canNotify: Boolean = false, val captured: Int = 0, val lastAt: Long? = null,
    val widgetAdded: Boolean = false, val message: String = "Waiting for a TNG payment") {
    val listening: Boolean get() = access && enabled && connected
}

object AutoLogRuntime {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _status = MutableStateFlow(AutoLogStatus())
    val status: StateFlow<AutoLogStatus> = _status.asStateFlow()
    private var initialized = false
    private var connected = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        scope.launch {
            SessionStore.session.collectLatest { session ->
                _status.value = _status.value.copy(message = "Waiting for a TNG payment")
                if (session.mode == SessionMode.None) { refresh(app); return@collectLatest }
                val repo = runCatching { Accounts.current }.getOrNull() ?: return@collectLatest
                combine(repo.settings, repo.captureStats, repo.expenses, repo.budgets, repo.categories) { _, _, _, _, _ -> Unit }.collect { refresh(app) }
            }
        }
    }

    fun hasAccess(context: Context): Boolean {
        val component = ComponentName(context, TngNotificationListener::class.java)
        return if (Build.VERSION.SDK_INT >= 27) context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component)
        else Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == component }
    }

    fun refresh(context: Context) {
        val session = SessionStore.session.value
        val repo = if (session.mode != SessionMode.None) runCatching { Accounts.current }.getOrNull() else null
        val stats = repo?.captureStats?.value
        _status.value = _status.value.copy(access = hasAccess(context),
            enabled = session.mode == SessionMode.Google && session.userId != null && repo?.settings?.value?.autoLogEnabled == true,
            connected = connected, canNotify = com.simplify.app.platform.CaptureNotifications.allowed(context),
            captured = stats?.count ?: 0, lastAt = stats?.lastAt,
            widgetAdded = SimplifyWidgets.hasWidgets(context))
        SimplifyWidgets.refresh(context)
    }

    fun connection(context: Context, value: Boolean) { connected = value; refresh(context) }
    fun report(context: Context, message: String) { _status.value = _status.value.copy(message = message); refresh(context) }

    suspend fun setEnabled(context: Context, enabled: Boolean) {
        val session = SessionStore.session.value
        if (session.mode != SessionMode.Google || session.userId == null) return
        if (enabled && !hasAccess(context)) return
        val repo = Accounts.current
        repo.setAutoLogEnabled(enabled)
        if (!Accounts.isCurrent(repo)) return
        refresh(context)
        if (enabled && hasAccess(context)) requestConnection(context)
    }

    fun reconnect(context: Context) {
        if (!hasAccess(context) || !_status.value.enabled) return
        requestConnection(context)
    }
    private fun requestConnection(context: Context) {
        try { NotificationListenerService.requestRebind(ComponentName(context, TngNotificationListener::class.java)) }
        catch (_: Exception) { report(context, "Open setup to restore notification access") }
    }
}
