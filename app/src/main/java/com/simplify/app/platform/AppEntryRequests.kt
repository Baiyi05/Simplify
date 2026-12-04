package com.simplify.app.platform

import android.content.Context
import android.content.Intent
import com.simplify.app.MainActivity
import com.simplify.app.data.session.Session
import com.simplify.app.data.session.SessionMode
import com.simplify.app.data.session.SessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.MessageDigest

data class AppEntry(val action: String, val paymentId: Long = 0, val owner: String? = null)

object AppEntryRequests {
    const val QUICK_ADD = "com.simplify.app.QUICK_ADD"
    const val SPENDING = "com.simplify.app.SPENDING"
    const val BUDGET = "com.simplify.app.BUDGET"
    const val ASK = "com.simplify.app.ASK"
    const val SETUP = "com.simplify.app.AUTOLOG_SETUP"
    const val PAYMENT = "com.simplify.app.PAYMENT"
    private val _pending = MutableStateFlow<AppEntry?>(null)
    val pending: StateFlow<AppEntry?> = _pending
    fun owner(session: Session = SessionStore.session.value): String = MessageDigest.getInstance("SHA-256")
        .digest("${session.mode}:${session.userId ?: session.name}".toByteArray(Charsets.UTF_8)).take(16).joinToString("") { "%02x".format(it) }
    fun intent(context: Context, action: String, id: Long = 0, owner: String? = null) = Intent(context, MainActivity::class.java)
        .setAction(action).putExtra("paymentId", id).putExtra("owner", owner)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    fun accept(intent: Intent?) {
        val action = intent?.action ?: return
        if (action in setOf(QUICK_ADD, SPENDING, SETUP, PAYMENT, BUDGET, ASK))
            _pending.value = AppEntry(action, intent.getLongExtra("paymentId", 0), intent.getStringExtra("owner"))
    }
    fun consume(entry: AppEntry) { if (_pending.value == entry) _pending.value = null }
}
