package com.simplify.app.data.demo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Which version of this month the demo shows (Settings › Demo data). */
enum class DemoScenario { OnTrack, NearLimit, Over, FirstRun }

/**
 * In-memory for now (step 3, fake data). Step 4 moves this into the Room-backed
 * demo account so it survives restarts.
 */
object DemoScenarioStore {
    private val _scenario = MutableStateFlow(DemoScenario.OnTrack)
    val scenario: StateFlow<DemoScenario> = _scenario.asStateFlow()

    fun set(value: DemoScenario) {
        _scenario.value = value
    }
}
