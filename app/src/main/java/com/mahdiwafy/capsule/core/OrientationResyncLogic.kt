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
