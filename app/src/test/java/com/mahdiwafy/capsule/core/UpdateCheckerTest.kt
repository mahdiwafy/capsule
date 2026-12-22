package com.mahdiwafy.capsule.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private fun releaseJson(tag: String, asset: String, url: String, extra: String = "") =
        """{"tag_name":"$tag",$extra"assets":[{"name":"$asset","browser_download_url":"$url"}]}"""

    @Test fun semverCompare() {
        assertTrue(UpdateChecker.isNewer("1.1.0", "1.0.0"))
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewer("2.0.0", "1.99.99"))
        assertFalse(UpdateChecker.isNewer("1.1.0", "1.1.0"))
        assertFalse(UpdateChecker.isNewer("1.0.9", "1.1.0"))
        assertFalse(UpdateChecker.isNewer("v1.2", "1.1.0"))
        assertFalse(UpdateChecker.isNewer("1.2.0-beta", "1.1.0"))
        assertNull(UpdateChecker.parseSemver("1.2"))
        assertEquals(listOf(1, 2, 3), UpdateChecker.parseSemver("v1.2.3"))
    }

    @Test fun parsesExpectedAsset() {
        val r = UpdateChecker.parseRelease(releaseJson("v1.2.0", "Capsule-1.2.0.apk",
            "https://github.com/mahdiwafy/capsule/releases/download/v1.2.0/Capsule-1.2.0.apk"))
        assertEquals("1.2.0", r?.version)
        assertEquals("Capsule-1.2.0.apk", r?.apkName)
    }

    @Test fun rejectsWrongAssetOrHost() {
        // Wrong asset name for the version.
        assertNull(UpdateChecker.parseRelease(releaseJson("v1.2.0", "capsule.apk",
            "https://github.com/mahdiwafy/capsule/releases/download/v1.2.0/capsule.apk")))
        // Right name, wrong repo/host.
        assertNull(UpdateChecker.parseRelease(releaseJson("v1.2.0", "Capsule-1.2.0.apk",
            "https://github.com/someone/else/releases/download/v1.2.0/Capsule-1.2.0.apk")))
        assertNull(UpdateChecker.parseRelease(releaseJson("v1.2.0", "Capsule-1.2.0.apk",
            "https://example.com/mahdiwafy/capsule/releases/download/v1.2.0/Capsule-1.2.0.apk")))
        // Asset for a different version than the tag.
        assertNull(UpdateChecker.parseRelease(releaseJson("v1.2.0", "Capsule-9.9.9.apk",
            "https://github.com/mahdiwafy/capsule/releases/download/v1.2.0/Capsule-9.9.9.apk")))
    }

    @Test fun rejectsDraftPrereleaseAndGarbage() {
        val url = "https://github.com/mahdiwafy/capsule/releases/download/v1.2.0/Capsule-1.2.0.apk"
        assertNull(UpdateChecker.parseRelease(releaseJson("v1.2.0", "Capsule-1.2.0.apk", url, "\"draft\":true,")))
        assertNull(UpdateChecker.parseRelease(releaseJson("v1.2.0", "Capsule-1.2.0.apk", url, "\"prerelease\":true,")))
        assertNull(UpdateChecker.parseRelease("not json"))
        assertNull(UpdateChecker.parseRelease("{}"))
        assertNull(UpdateChecker.parseRelease("""{"tag_name":"v1.2.0","assets":[]}"""))
    }

    @Test fun autoCheckGate() {
        val day = UpdateChecker.DAY_MS
        assertTrue(UpdateChecker.shouldAutoCheck(true, 0L, 1_000L))
        assertFalse(UpdateChecker.shouldAutoCheck(true, 1_000L, 1_000L + day - 1))
        assertTrue(UpdateChecker.shouldAutoCheck(true, 1_000L, 1_000L + day))
        assertFalse(UpdateChecker.shouldAutoCheck(false, 0L, Long.MAX_VALUE / 2))
    }
}
