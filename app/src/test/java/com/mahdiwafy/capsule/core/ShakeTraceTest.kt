package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShakeTraceTest {
    private val samples = listOf(
        ShakeTraceLogic.Sample(0, 0.12345f, 9.81f, -0.5f, false),
        ShakeTraceLogic.Sample(20, 3.25f, 8.0f, 0.25f, false),
        ShakeTraceLogic.Sample(40, -4.5f, 7.5f, 1.0f, true),
    )

    @Test fun csvRoundTripsSamplesAndMeta() {
        val csv = ShakeTraceLogic.csv(samples, linkedMapOf(
            "app_version" to "1.4.38", "sensitivity" to "2", "detected" to "1"))
        assertTrue(csv.startsWith("# capsule shake trace v1\n"))
        assertTrue(csv.contains("t_ms,x,y,z,triggered\n"))
        val parsed = ShakeTraceLogic.parseCsv(csv)
        assertEquals(samples.size, parsed.size)
        for ((a, b) in samples.zip(parsed)) {
            assertEquals(a.tMs, b.tMs)
            assertEquals(a.x, b.x, 0.0001f)
            assertEquals(a.y, b.y, 0.0001f)
            assertEquals(a.z, b.z, 0.0001f)
            assertEquals(a.triggered, b.triggered)
        }
        val meta = ShakeTraceLogic.metaOf(csv)
        assertEquals("1.4.38", meta["app_version"])
        assertEquals("2", meta["sensitivity"])
        assertEquals("1", meta["detected"])
    }

    @Test fun csvUsesDotDecimalsAndOneLinePerSample() {
        val csv = ShakeTraceLogic.csv(samples, emptyMap())
        // Header comment + column header + 3 samples.
        assertEquals(5, csv.trimEnd().lines().size)
        assertTrue(csv.contains("0,0.1235,9.8100,-0.5000,0"))
        assertTrue(csv.contains("40,-4.5000,7.5000,1.0000,1"))
    }

    @Test fun parseSkipsJunkLines() {
        val parsed = ShakeTraceLogic.parseCsv(
            "# meta=x\n\nt_ms,x,y,z,triggered\nbad,line\n60,1,2,3,1\n")
        assertEquals(1, parsed.size)
        assertEquals(60L, parsed[0].tMs)
        assertTrue(parsed[0].triggered)
    }

    @Test fun fileNameIsSafe() {
        assertEquals("shake-trace-20261226-090000.csv",
            ShakeTraceLogic.fileName("20261226-090000"))
        assertEquals("shake-trace-2026-12-26-09-00.csv",
            ShakeTraceLogic.fileName("2026/12/26 09:00"))
    }

    @Test fun recordedTraceReplaysThroughDetector() {
        // A synthetic quiet hold: detector must not fire, and the
        // recorded triggered column must match a fresh replay —
        // the property offline calibration relies on.
        val detector = ShakeDetector(2)
        val recorded = (0..50).map { i ->
            val fired = detector.feed(0f, 9.81f, 0f, i * 20L)
            ShakeTraceLogic.Sample(i * 20L, 0f, 9.81f, 0f, fired)
        }
        assertTrue(recorded.none { it.triggered })
        val replay = ShakeDetector(2)
        for (s in ShakeTraceLogic.parseCsv(ShakeTraceLogic.csv(recorded, emptyMap()))) {
            assertEquals(s.triggered, replay.feed(s.x, s.y, s.z, s.tMs))
        }
    }
}
