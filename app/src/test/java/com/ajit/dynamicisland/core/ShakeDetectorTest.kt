package com.ajit.dynamicisland.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shake = two strong peaks with a valley between, inside the window, then cooldown. */
class ShakeDetectorTest {

    // Feed a total-acceleration magnitude in g along x (gravity included, like the sensor).
    private fun ShakeDetector.g(g: Float, atMs: Long) = feed(g * ShakeDetector.GRAVITY, 0f, 0f, atMs)

    @Test fun twoPeaksWithValleyTriggers() {
        val d = ShakeDetector(2)
        assertFalse(d.g(1.0f, 0))
        assertFalse(d.g(3.2f, 100))   // first peak
        assertFalse(d.g(0.8f, 250))   // valley: direction reverses
        assertTrue(d.g(2.6f, 400))    // second peak -> shake
    }

    @Test fun singlePeakNeverTriggers() {
        val d = ShakeDetector(2)
        assertFalse(d.g(4.0f, 0))     // bump / put down hard
        assertFalse(d.g(1.0f, 200))
        assertFalse(d.g(1.0f, 900))
    }

    @Test fun walkingNeverTriggers() {
        val d = ShakeDetector(3) // even at the lightest sensitivity
        var t = 0L
        repeat(20) {
            assertFalse(d.g(1.5f, t)); t += 250
            assertFalse(d.g(0.7f, t)); t += 250
        }
    }

    @Test fun slowPeaksAreNotOneShake() {
        val d = ShakeDetector(2)
        assertFalse(d.g(3.2f, 0))
        assertFalse(d.g(0.8f, 400))
        assertFalse(d.g(3.0f, 900))   // outside the 700 ms window: starts a new candidate
        assertFalse(d.g(0.8f, 1_050))
        assertTrue(d.g(2.6f, 1_200))  // ...which can still complete
    }

    @Test fun cooldownSuppressesRetrigger() {
        val d = ShakeDetector(2)
        assertFalse(d.g(3.2f, 0)); assertFalse(d.g(0.8f, 150)); assertTrue(d.g(2.8f, 300))
        // Same shake continuing: ignored during cooldown.
        assertFalse(d.g(3.2f, 500)); assertFalse(d.g(0.8f, 650)); assertFalse(d.g(2.8f, 800))
        // After cooldown a fresh shake works again.
        assertFalse(d.g(3.2f, 2_000)); assertFalse(d.g(0.8f, 2_150)); assertTrue(d.g(2.8f, 2_300))
    }

    @Test fun sensitivityThresholds() {
        val hard = ShakeDetector(1)
        assertFalse(hard.g(3.0f, 0)); assertFalse(hard.g(0.8f, 150)); assertFalse(hard.g(3.0f, 300))
        assertFalse(hard.g(3.8f, 1_000)); assertFalse(hard.g(0.8f, 1_150)); assertTrue(hard.g(3.0f, 1_300))

        val light = ShakeDetector(3)
        assertFalse(light.g(2.5f, 0)); assertFalse(light.g(0.8f, 150)); assertTrue(light.g(2.0f, 300))
    }

    @Test fun noValleyNoTrigger() {
        val d = ShakeDetector(2)
        assertFalse(d.g(3.2f, 0))
        assertFalse(d.g(2.0f, 150))   // stays high: sustained acceleration, not a shake
        assertFalse(d.g(3.2f, 300))
    }
}
