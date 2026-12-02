package com.simplify.app.util

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Events that must happen exactly once: "show this toast", "this screen is done, navigate".
 *
 * Unlike a StateFlow, an event is not a value that sits there to be read again. Each event
 * is delivered to one collector, one time. If nobody is collecting yet, it waits in the
 * buffer and is delivered when a collector arrives (e.g. the Spending screen opening after
 * an import). Once delivered it is gone, so switching tabs, rotating or recomposing can
 * never replay it.
 */
class OneShotEvents<T : Any> {
    private val channel = Channel<T>(Channel.BUFFERED)

    /** Collect from exactly one place (a ViewModel or a screen's LaunchedEffect). */
    val flow: Flow<T> = channel.receiveAsFlow()

    fun send(event: T) {
        channel.trySend(event)
    }

    fun clearPending() { while (channel.tryReceive().isSuccess) { /* Drop obsolete account events. */ } }
}
