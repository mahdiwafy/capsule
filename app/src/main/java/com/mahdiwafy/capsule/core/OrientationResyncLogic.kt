package com.mahdiwafy.capsule.core

/** 1.4.12: pure decision for whether cached overlay geometry must be
 *  recomputed from the display bounds right now.
 *
 *  Bug (Wafy screenshot 2026-12-24 17:17): leaving the Landscape
 *  customization page left landscape geometry stuck in portrait —
 *  side island on the left edge, notch shape in the top corner,
 *  privacy dot alone at top centre. Restarting the app cleared it;
 *  plain home-screen rotation was fine. The exit path stops the
 *  preview and requests portrait while the display is still
 *  landscape, and the configuration-change recompute can read
 *  bounds that still lag in landscape. After that nothing refreshed
 *  the overlay (a call timer ticks by itself), so the stale
 *  landscape geometry stayed. The overlay now re-checks on a short
 *  delayed schedule after preview exit / config change, and this
 *  decides each check. */
object OrientationResyncLogic {
    /** Delays (ms) of the re-checks after leaving a customization
     *  page or a configuration change; covers the rotation
     *  animation and bounds lag without polling forever. */
    val RESYNC_DELAYS_MS = longArrayOf(120L, 400L, 1_000L, 2_000L)

    /**
     * 1.4.18: landscape-left <-> landscape-right flip must be instant.
     * Bounds and Configuration.orientation are identical for ROTATION_90
     * and ROTATION_270, so onConfigurationChanged may never fire and the
     * old path waited for the next refresh or the delayed resync timers
     * above (Wafy 2026-12-25: flip "kurang instan"). A DisplayListener
     * reports the rotation change immediately; this decides whether it
     * needs an immediate geometry recompute + re-render. The delayed
     * resync stays only as the bounds-lag safety net (portrait exit).
     */
    fun rotationFlipNeedsImmediateRecompute(
        geoRotation: Int, geoLandscape: Boolean,
        rotationNow: Int, forceLandscapePreview: Boolean,
    ): Boolean {
        if (forceLandscapePreview) return false
        if (rotationNow == geoRotation) return false
        // Any real rotation change recomputes now: 90<->270 flip,
        // portrait<->landscape, and reverse-portrait alike.
        return rotationNow in 0..3
    }

    fun needsRecompute(
        geoScreenW: Int, geoScreenH: Int, geoLandscape: Boolean,
        boundsW: Int, boundsH: Int, forceLandscape: Boolean,
    ): Boolean {
        if (boundsW <= 0 || boundsH <= 0) return false
        if (boundsW != geoScreenW || boundsH != geoScreenH) return true
        val landscapeNow = if (boundsW != boundsH) boundsW > boundsH else geoLandscape
        return if (forceLandscape) !geoLandscape else landscapeNow != geoLandscape
    }
}
