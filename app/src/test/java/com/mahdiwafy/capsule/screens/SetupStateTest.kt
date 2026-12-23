package com.mahdiwafy.capsule.screens

import com.mahdiwafy.capsule.screens.Setup.AccessibilityState
import org.junit.Assert.assertEquals
import org.junit.Test

/** The A51 1.3.2 failure: Capsule stayed in the enabled list while the
 *  crashed service was not bound — setup must not call that "on". */
class SetupStateTest {
    @Test fun listedButNotRunningIsStoppedNotOn() {
        assertEquals(AccessibilityState.ENABLED_NOT_RUNNING,
            Setup.accessibilityState(listed = true, running = false))
    }

    @Test fun runningWins() {
        assertEquals(AccessibilityState.RUNNING,
            Setup.accessibilityState(listed = true, running = true))
        assertEquals(AccessibilityState.RUNNING,
            Setup.accessibilityState(listed = false, running = true))
    }

    @Test fun notListedNotRunningIsOff() {
        assertEquals(AccessibilityState.OFF,
            Setup.accessibilityState(listed = false, running = false))
    }
}
