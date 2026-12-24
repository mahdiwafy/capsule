package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {

    private val sample = mapOf(
        "island" to mapOf<String, Any?>(
            "theme" to "ocean",
            "haptic_intensity" to 3,
            "shake_volume" to true,
            "shake_sensitivity" to 1,
            "shake_volume_style" to 1,
            "volume_slider_style" to 2, // 1.3.0: System slider
            "hairline_outline" to false,
            "tools" to "note,inbox,otp",
            "blocked_apps" to setOf("com.example.a", "com.example.b"),
            "note" to "Gate B12",
            "peek_seconds" to 5,
            // 1.4.3 settings: pill min/max width + privacy dot offset.
            // Backup enumerates every SharedPreferences key, so these
            // must round-trip without any manual list.
            "pill_min_width" to 180,
            "pill_max_width" to 300,
            "privacy_dot_offset_x" to -12,
            "privacy_dot_offset_y" to 8,
            // 1.4.4 settings: poni/circle/side-pill/dot sizes.
            "poni_width_scale" to 130,
            "poni_length_scale" to 80,
            "circle_size_scale" to 120,
            "side_pill_scale" to 90,
            "privacy_dot_size" to 10,
            // 1.4.7 settings: landscape sizes in dp + notch touch area.
            "notch_width_dp" to 240,
            "notch_length_dp" to 40,
            "notch_touch_area_dp" to 36,
            "side_pill_dp" to 48,
        ),
        "plugins" to mapOf<String, Any?>("enabled_weather" to true, "enabled_calendar" to false),
        "plugin_calendar" to mapOf<String, Any?>("lead" to 30, "calendars" to setOf("4", "7")),
        "plugin_weather" to mapOf<String, Any?>(
            "place" to "Surabaya", "lat" to -7.25f, "lon" to 112.75f,
            "forecast" to "{big cache}", "fetched" to 123456789L, // cache: excluded
        ),
        "plugin_future" to mapOf<String, Any?>("x" to 1), // future plugin: included
        "../evil" to mapOf<String, Any?>("x" to 2), // unsafe name: dropped
    )

    @Test fun roundTripPreservesTypesAndValues() {
        val json = Backup.encode(sample, exportedAt = 1_700_000_000_000L, appVersion = "2.4.2")
        val data = Backup.decode(json)
        assertEquals(1_700_000_000_000L, data.exportedAt)
        assertEquals("2.4.2", data.appVersion)
        assertEquals("ocean", data.files["island"]?.get("theme"))
        assertEquals(3, data.files["island"]?.get("haptic_intensity"))
        assertEquals(true, data.files["island"]?.get("shake_volume"))
        assertEquals(1, data.files["island"]?.get("shake_volume_style"))
        assertEquals(2, data.files["island"]?.get("volume_slider_style"))
        assertEquals(false, data.files["island"]?.get("hairline_outline"))
        assertEquals(setOf("com.example.a", "com.example.b"), data.files["island"]?.get("blocked_apps"))
        assertEquals(180, data.files["island"]?.get("pill_min_width"))
        assertEquals(300, data.files["island"]?.get("pill_max_width"))
        assertEquals(-12, data.files["island"]?.get("privacy_dot_offset_x"))
        assertEquals(8, data.files["island"]?.get("privacy_dot_offset_y"))
        assertEquals(130, data.files["island"]?.get("poni_width_scale"))
        assertEquals(80, data.files["island"]?.get("poni_length_scale"))
        assertEquals(120, data.files["island"]?.get("circle_size_scale"))
        assertEquals(90, data.files["island"]?.get("side_pill_scale"))
        assertEquals(10, data.files["island"]?.get("privacy_dot_size"))
        assertEquals(240, data.files["island"]?.get("notch_width_dp"))
        assertEquals(40, data.files["island"]?.get("notch_length_dp"))
        assertEquals(36, data.files["island"]?.get("notch_touch_area_dp"))
        assertEquals(48, data.files["island"]?.get("side_pill_dp"))
        assertEquals(false, data.files["plugins"]?.get("enabled_calendar"))
        assertEquals(setOf("4", "7"), data.files["plugin_calendar"]?.get("calendars"))
        assertEquals(-7.25f, data.files["plugin_weather"]?.get("lat"))
        assertEquals(112.75f, data.files["plugin_weather"]?.get("lon"))
    }

    @Test fun cacheExcludedFuturePluginIncludedUnsafeDropped() {
        val data = Backup.decode(Backup.encode(sample, 0L, ""))
        assertTrue("forecast cache must not be backed up", data.files["plugin_weather"]?.containsKey("forecast") != true)
        assertTrue(data.files["plugin_weather"]?.containsKey("fetched") != true)
        assertEquals(1, data.files["plugin_future"]?.get("x"))
        assertTrue("../evil" !in data.files)
    }

    @Test fun fullRoundTripIsIdentical() {
        // Export -> import -> export produces the same settings state.
        val first = Backup.decode(Backup.encode(sample, 42L, "2.4.2"))
        val second = Backup.decode(Backup.encode(first.files, 42L, "2.4.2"))
        assertEquals(first.files, second.files)
    }

    @Test fun longSurvives() {
        val json = Backup.encode(mapOf("island" to mapOf("big" to 9_000_000_000L)), 0L, "")
        assertEquals(9_000_000_000L, Backup.decode(json).files["island"]?.get("big"))
    }

    @Test fun rejectsNonBackup() {
        assertThrows(Backup.BackupException::class.java) { Backup.decode("not json") }
        assertThrows(Backup.BackupException::class.java) { Backup.decode("""{"format":"other","version":1,"files":{}}""") }
        assertThrows(Backup.BackupException::class.java) { Backup.decode("""{"format":"capsule-backup","version":1,"files":{}}""") }
    }

    @Test fun rejectsNewerVersion() {
        val e = assertThrows(Backup.BackupException::class.java) {
            Backup.decode("""{"format":"capsule-backup","version":99,"files":{"island":{}}}""")
        }
        assertTrue(e.message!!.contains("newer"))
    }
}
