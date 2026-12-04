package com.simplify.app.platform

import android.content.Context
import com.simplify.app.data.autolog.AutoLogRuntime
import com.simplify.app.data.session.SessionStore

object BackgroundBootstrap {
    fun ensure(context: Context) {
        SessionStore.init(context)
        AutoLogRuntime.init(context)
        BudgetReminderRuntime.init(context)
        com.simplify.app.widget.SimplifyWidgets.publishPreviews(context)
    }
}
