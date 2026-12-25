package com.mahdiwafy.capsule.core

/**
 * One privacy dot, everywhere (1.3.7 audit).
 *
 * Before, the dot was 7dp compact/landscape but 8dp expanded, pure
 * Color.GREEN at attach vs 0xFF30D158 in render, centred vertically in
 * the poni but glued to the top edge (4/6dp margin) in landscape
 * expanded/volume, missing entirely from the landscape side pill (the
 * surface that actually hugs the camera), and faded in/out by the morph
 * crossfade — a blink on every transition. Now every surface uses the
 * same size and colours, the dot sits snug on the LEFT of the camera
 * (portrait island / landscape side pill), and alpha never rides the
 * morph: it is either on or off with the camera/mic state.
 * Pure Kotlin so it is unit-tested.
 */
object PrivacyDotLogic {
    const val SIZE_DP = 7
    /** User position offset range in dp (1.4.3); 0 = automatic position. */
    const val OFFSET_MIN_DP = -40
    const val OFFSET_MAX_DP = 40

    /** 1.4.3: the user may shift the one dot from its automatic centre.
     *  Default offset 0 keeps the 1.4.2 position exactly; still one dot,
     *  still anchored, alpha never animated (no blink). */
    fun userOffsetCenterPx(baseCenterPx: Float, offsetPx: Int): Float =
        baseCenterPx + offsetPx
    const val CAMERA_COLOR = 0xFF30D158.toInt()
    const val MIC_COLOR = 0xFFFF9F0A.toInt()

    fun color(cameraInUse: Boolean): Int = if (cameraInUse) CAMERA_COLOR else MIC_COLOR

    fun visible(prefOn: Boolean, cameraInUse: Boolean, micInUse: Boolean): Boolean =
        prefOn && (cameraInUse || micInUse)

    /** Gap between the dot's edge and the punch-hole edge. */
    const val GAP_DP = 2

    /**
     * Portrait dot centre (1.4.0): computed from the cutout bounds —
     * [camCenterXPx]/[camCenterYPx] are the cutout rect centre (with the
     * padded-rect correction in computeGeo) and [camDPx] its effective
     * diameter (smaller rect side). The dot sits snug LEFT of the hole:
     * its right edge is [gapPx] from the hole's left edge, and its centre
     * Y is exactly the camera centre Y. No manual right/down nudges
     * (1.3.9's +4dp/+3dp put it off the camera axis on Wafy's phone).
     * Same in compact, expanded, volume, panel, ringing and active
     * call — the camera never moves, so the anchored dot never blinks.
     */
    fun portraitCenterXPx(camCenterXPx: Int, camDPx: Int, dotSizePx: Int, gapPx: Int): Float =
        camCenterXPx - camDPx / 2f - gapPx - dotSizePx / 2f

    fun portraitCenterYPx(camCenterYPx: Int): Float = camCenterYPx.toFloat()

    /** 1.4.2: dot centre Y = island row centre (pill top + compactH/2),
     *  so it is always vertically centred in the pill even when the OEM
     *  cutout rect centre sits above the real hole (dot glued top-left). */
    fun portraitRowCenterYPx(pillTopPx: Int, compactHPx: Int): Float =
        pillTopPx + compactHPx / 2f

    /** Offset from the pill/camera centre, for the (hidden) in-pill dot. */
    fun portraitOffsetXPx(camDPx: Int, dotSizePx: Int, gapPx: Int): Float =
        -(camDPx / 2f + gapPx + dotSizePx / 2f)

    /**
     * Landscape poni (only when the side pill is not showing — the side
     * pill hugs the camera, so the single dot lives there instead):
     * offset toward the camera side, same magnitude compact/expanded/
     * volume/panel.
     */
    fun poniOffsetXPx(camSideLeft: Boolean, dp44Px: Int): Float =
        if (camSideLeft) -dp44Px.toFloat() else dp44Px.toFloat()

    /** Landscape poni expanded/volume/panel: dot centre Y in the top strip. */
    const val PONI_TOP_CENTER_DP = 11

    /**
     * Landscape dot centre (1.4.17): on the LEADING side of the
     * camera, persistent with portrait (dot left of the hole =
     * leading side). Camera-left rotates portrait-left DOWN (dot
     * snug below the hole); camera-right rotates it UP (dot above).
     * Before it was always above — leading in one direction,
     * trailing in the other, jumping when flipping landscape.
     * Centre X is the cutout centre X exactly.
     */
    fun landscapeCenterXPx(camCenterXPx: Int): Float = camCenterXPx.toFloat()

    fun landscapeCenterYPx(camCenterYPx: Int, camDPx: Int, dotSizePx: Int, gapPx: Int,
                           camSideLeft: Boolean): Float =
        camCenterYPx + PillOrientationLogic.dotAxisSign(
            PillOrientationLogic.of(landscape = true, camSideLeft)) *
            (camDPx / 2f + gapPx + dotSizePx / 2f)

    /** Landscape side pill: dot centre offset from the camera centre
     *  toward the leading end (below camera-left, above camera-right). */
    fun sideOffsetYPx(camDPx: Int, dotSizePx: Int, gapPx: Int, camSideLeft: Boolean): Float =
        PillOrientationLogic.dotAxisSign(
            PillOrientationLogic.of(landscape = true, camSideLeft)) *
            (camDPx / 2f + gapPx + dotSizePx / 2f)
}
