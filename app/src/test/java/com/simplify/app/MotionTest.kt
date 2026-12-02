package com.simplify.app

import com.simplify.app.ui.motion.countUp
import org.junit.Assert.assertEquals
import org.junit.Test

/** Count-up animations must start at zero and end on the exact text the screen shows. */
class MotionTest {
    @Test fun countUp_endsOnTheExactValue() {
        listOf("842.60", "1,104.00", "1,268.40", "357.40", "1,200", "6", "0.00", "RM 5", "−68.40").forEach {
            assertEquals(it, countUp(it, 1f))
        }
    }

    @Test fun countUp_startsAtZero_inTheSameFormat() {
        assertEquals("0.00", countUp("842.60", 0f))
        assertEquals("0.00", countUp("1,104.00", 0f))
        assertEquals("0", countUp("1,200", 0f))
        assertEquals("0", countUp("6", 0f))
    }

    @Test fun countUp_halfway_keepsDecimalsAndCommas() {
        assertEquals("421.30", countUp("842.60", 0.5f))
        assertEquals("1,000.00", countUp("2,000.00", 0.5f))
        assertEquals("600", countUp("1,200", 0.5f))
    }

    @Test fun countUp_leavesNonNumbersAlone() {
        assertEquals("RM 5", countUp("RM 5", 0.3f))
        assertEquals("—", countUp("—", 0f))
    }
}
