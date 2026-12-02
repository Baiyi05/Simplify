package com.simplify.app.data.fake

/**
 * Auto-log and widget status shown on the Add tab ("Auto-log ON │ 46 CAUGHT │ LAST 2 MIN AGO",
 * "Home screen widget ADDED"). Fake until step 5 (NotificationListenerService) and
 * step 6 (Glance widget) report the real state.
 */
object FakeLogStatus {
    const val AUTO_LOG_ON = true
    const val CAUGHT = 46
    const val LAST_CAUGHT_MINUTES_AGO = 2
    const val WIDGET_ADDED = true
}
