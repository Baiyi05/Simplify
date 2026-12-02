package com.simplify.app.data.fake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Auto-log and widget status (Add tab, Settings). Fake until step 5
 * (NotificationListenerService) and step 6 (Glance widget) report the real state.
 */
object FakeLogStatus {
    private val _autoLogOn = MutableStateFlow(true)
    val autoLogOn: StateFlow<Boolean> = _autoLogOn.asStateFlow()
    fun setAutoLog(on: Boolean) { _autoLogOn.value = on }

    const val CAUGHT = 46
    const val LAST_CAUGHT_MINUTES_AGO = 2
    const val WIDGET_ADDED = true
}
