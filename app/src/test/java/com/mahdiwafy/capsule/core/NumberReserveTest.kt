package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 1.4.68 digit-count reserve (Wafy: "antisipasi sampai berapa
 * digit?"): tnum equalises per-digit advance only; the slot must
 * anticipate the full format so 9:59 -> 10:00 and 9% -> 100%
 * never resize the pill.
 */
class NumberReserveTest {
    private fun act(base: Long, countDown: Boolean) = IslandActivity(
        id = "t", kind = Kind.TIMER, packageName = "x", title = "Timer",
        chronoBase = base, countDown = countDown)

    @Test fun countUpAnticipatesFullHourFormatFromFirstSecond() {
        val now = 1_000_000_000L
        // Active call / stopwatch / recording: 5 digits from 0:01.
        assertEquals("8:88:88", chronoReserveTemplate(act(now - 1_000, false), now))
        assertEquals("8:88:88", chronoReserveTemplate(act(now - 599_000, false), now)) // 9:59
        assertEquals("8:88:88", chronoReserveTemplate(act(now - 600_000, false), now)) // 10:00
        assertEquals("8:88:88", chronoReserveTemplate(act(now - 3_599_000, false), now)) // 59:59
        assertEquals("8:88:88", chronoReserveTemplate(act(now - 3_600_000, false), now)) // 1:00:00
        assertEquals("88:88:88", chronoReserveTemplate(act(now - 36_000_000, false), now)) // 10h
    }

    @Test fun countdownAnticipatesRemainingMagnitudeMinimumFourDigits() {
        val now = 1_000_000_000L
        assertEquals("88:88", chronoReserveTemplate(act(now + 59_000, true), now)) // 0:59
        assertEquals("88:88", chronoReserveTemplate(act(now + 599_000, true), now)) // 9:59
        assertEquals("88:88", chronoReserveTemplate(act(now + 600_000, true), now)) // 10:00
        assertEquals("88:88", chronoReserveTemplate(act(now + 3_599_000, true), now)) // 59:59
        assertEquals("8:88:88", chronoReserveTemplate(act(now + 3_600_000, true), now)) // 1:00:00
        assertEquals("8:88:88", chronoReserveTemplate(act(now + 35_999_000, true), now))
        assertEquals("88:88:88", chronoReserveTemplate(act(now + 36_000_000, true), now)) // 10h
    }

    @Test fun clockReserveFollowsTrackDuration() {
        assertEquals("88:88", clockReserveTemplate(59_000))
        assertEquals("88:88", clockReserveTemplate(3_599_000))
        assertEquals("8:88:88", clockReserveTemplate(3_600_000))
        assertEquals("88:88:88", clockReserveTemplate(36_000_000))
    }

    @Test fun compactPercentClockAndCountReserve() {
        assertEquals("888%", compactReserveTemplate("9%"))
        assertEquals("888%", compactReserveTemplate("64%"))
        assertEquals("888%", compactReserveTemplate("100%"))
        assertEquals("88:88", compactReserveTemplate("9:59"))
        assertEquals("8:88:88", compactReserveTemplate("1:00:00"))
        assertEquals("88:88:88", compactReserveTemplate("10:00:00"))
        assertEquals("88", compactReserveTemplate("9"))
        assertEquals("+88", compactReserveTemplate("+9"))
        // Free text from other apps: unbounded, no reserve.
        assertNull(compactReserveTemplate("Priya"))
        assertNull(compactReserveTemplate("Rp50.000"))
        assertNull(compactReserveTemplate("5 min"))
        assertNull(compactReserveTemplate(null))
        assertNull(compactReserveTemplate(""))
    }

    @Test fun idleCellsCarryReserveTemplates() {
        val n = IdleInfo.Now(
            hour = 9, minute = 59, is24h = true, weekday = "Fri", day = 1,
            battery = 9, charging = true, alarm = 9 to 5, unread = 9,
            net = IdleInfo.Net.WIFI)
        assertEquals("88:88", IdleInfo.cell(IdleInfo.Item.TIME, n)?.reserve)
        assertEquals("Fri 88", IdleInfo.cell(IdleInfo.Item.DATE, n)?.reserve)
        assertEquals("888%", IdleInfo.cell(IdleInfo.Item.BATTERY, n)?.reserve)
        assertEquals("88:88", IdleInfo.cell(IdleInfo.Item.ALARM, n)?.reserve)
        assertEquals("88+", IdleInfo.cell(IdleInfo.Item.UNREAD, n)?.reserve)
    }
}
