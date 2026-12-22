package com.ajit.dynamicisland.core.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The internal plugin registry stays sane: unique ids/tools, calendar + weather present. */
class InternalPluginsTest {
    @Test fun idsAreUniqueAndKnown() {
        val ids = InternalPlugins.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue("calendar" in ids)
        assertTrue("weather" in ids)
    }

    @Test fun toolIdsAreUniquePerPlugin() {
        InternalPlugins.all.forEach { p ->
            val tools = p.tools.map { it.id }
            assertEquals("${p.id} tools", tools.size, tools.toSet().size)
        }
    }

    @Test fun weatherLocationIsOptionalCalendarIsNot() {
        // Weather works with a chosen city, so its card must not claim it
        // "needs" location; Calendar cannot work without calendar access.
        val weather = InternalPlugins.byId("weather")!!
        assertTrue(weather.permissions.single().optional)
        val calendar = InternalPlugins.byId("calendar")!!
        assertTrue(calendar.permissions.none { it.optional })
    }

    @Test fun permissionsAreDeclared() {
        val perms = InternalPlugins.all.flatMap { p -> p.permissions.map { it.permission } }
        assertTrue("android.permission.READ_CALENDAR" in perms)
        assertTrue("android.permission.ACCESS_COARSE_LOCATION" in perms)
    }
}
