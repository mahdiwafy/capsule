package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CornerRadiusTest {
    @Test fun nestedIsOuterMinusPadding() {
        assertEquals(22f, CornerRadius.nested(34f, 12f), 0f) // panel info card
        assertEquals(27f, CornerRadius.nested(32f, 5f), 0f) // tab bar indicator
        assertEquals(8f, CornerRadius.nested(10f, 2f), 0f) // segmented thumb
    }

    @Test fun nestedNeverNegative() {
        assertEquals(0f, CornerRadius.nested(16f, 20f), 0f)
        assertEquals(0f, CornerRadius.nested(0f, 12f), 0f)
    }

    @Test fun pillIsExactlyHalfHeight() {
        assertEquals(18f, CornerRadius.pill(36f), 0f) // action button
        assertEquals(16f, CornerRadius.pill(32f), 0f) // reply chip
        assertEquals(22f, CornerRadius.pill(44f), 0f) // input row
        assertEquals(6.5f, CornerRadius.pill(13f), 0f) // volume track
    }

    @Test fun nestedCappedAtPill() {
        // Expanded-card bottom row: 34-14=20 concentric, but a 36dp
        // button is a pill at 18 - the cap wins, gap never pinches.
        assertEquals(18f, CornerRadius.nestedCapped(34f, 14f, 36f), 0f)
        assertEquals(20f, CornerRadius.nestedCapped(34f, 14f, 40f), 0f)
        // Volume strip button in the 30dp card: pill cap wins.
        assertEquals(16f, CornerRadius.nestedCapped(30f, 5f, 32f), 0f)
    }

    @Test fun semanticScale() {
        assertEquals(34f, CornerRadius.expandedCard(1f), 0f)
        assertEquals(22f, CornerRadius.panelInfoCard(), 0f)
        assertEquals(9.68f, CornerRadius.artwork(44f), 0.01f)
    }
}
