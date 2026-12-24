package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** 1.4.7: landscape sizes are absolute dp; legacy percent migrates. */
class LandscapeSizeLogicTest {
    @Test fun percentMigratesAroundDefault() {
        // 100% = old design size = new default, no jump on upgrade.
        assertEquals(210, LandscapeSizeLogic.migratePercent(100, 210, 150, 320))
        assertEquals(36, LandscapeSizeLogic.migratePercent(100, 36, 24, 56))
        assertEquals(42, LandscapeSizeLogic.migratePercent(100, 42, 28, 64))
        // A user who had scaled up/down keeps roughly that size.
        assertEquals(273, LandscapeSizeLogic.migratePercent(130, 210, 150, 320))
        assertEquals(29, LandscapeSizeLogic.migratePercent(80, 36, 24, 56))
        assertEquals(38, LandscapeSizeLogic.migratePercent(90, 42, 28, 64))
    }

    @Test fun extremesClampIntoRange() {
        assertEquals(320, LandscapeSizeLogic.migratePercent(160, 210, 150, 320))
        assertEquals(150, LandscapeSizeLogic.migratePercent(60, 210, 150, 320))
        assertEquals(56, LandscapeSizeLogic.migratePercent(160, 36, 24, 56))
        assertEquals(24, LandscapeSizeLogic.migratePercent(60, 36, 24, 56))
        assertEquals(59, LandscapeSizeLogic.migratePercent(140, 42, 28, 64))
        assertEquals(29, LandscapeSizeLogic.migratePercent(70, 42, 28, 64))
        // Garbage from an old/foreign backup cannot escape the range.
        assertEquals(320, LandscapeSizeLogic.migratePercent(9999, 210, 150, 320))
        assertEquals(150, LandscapeSizeLogic.migratePercent(-50, 210, 150, 320))
    }
}
