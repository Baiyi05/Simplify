package com.simplify.app.data.fake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Auto-log and widget status (Add tab, Settings). Fake until step 5
 * (NotificationListenerService) and step 6 (Glance widget) report the real state.
 */
object FakeLogStatus {
    private var demo = false
    private var demoAutoLog = true
    private val _autoLogOn = MutableStateFlow(false)
    val autoLogOn: StateFlow<Boolean> = _autoLogOn.asStateFlow()
    fun setAutoLog(on: Boolean) {
        if (demo) demoAutoLog = on
        _autoLogOn.value = demo && demoAutoLog
    }

    fun useDemo(isDemo: Boolean) {
        demo = isDemo
        _autoLogOn.value = demo && demoAutoLog
    }

    val CAUGHT: Int get() = if (demo) 46 else 0
    val LAST_CAUGHT_MINUTES_AGO: Int get() = if (demo) 2 else 0
    val WIDGET_ADDED: Boolean get() = demo
}
