package com.simplify.app.data.session

/** Screens register their process-only handoffs so changing account drops private drafts/events. */
object AccountSessionEffects {
    private val clearers = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    fun register(clear: () -> Unit) { clearers.add(clear) }
    internal fun clear() { clearers.forEach { it() } }
}
