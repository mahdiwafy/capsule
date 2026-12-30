package com.mahdiwafy.capsule.core

/**
 * One rotated pill model for every orientation (1.4.17, Wafy).
 *
 * The portrait pill has a LEADING end (logo/avatar, left of the
 * camera) and a TRAILING end (label/timer, right of the camera).
 * Landscape is that same pill rotated with the phone, never a
 * separate ad-hoc layout:
 *
 *  - Portrait: leading = left, trailing = right.
 *  - Landscape, camera LEFT (device turned counter-clockwise,
 *    Surface.ROTATION_90): the portrait-left end now points DOWN,
 *    so leading = bottom, trailing = top.
 *  - Landscape, camera RIGHT (device turned clockwise,
 *    Surface.ROTATION_270): the portrait-left end now points UP,
 *    so leading = top, trailing = bottom.
 *
 * Before this, the side pill always put the logo on top (which is
 * the portrait-RIGHT/trailing end when the camera is on the left),
 * the privacy dot always sat above the camera (leading side only
 * when the camera is on the right), and the camera-side fallback
 * read ROTATION_270 as camera-left — backwards, so the side pill
 * landed on the wrong side in right landscape whenever the cutout
 * rect was missing. Pure Kotlin, unit-tested for all three.
 */
object PillOrientationLogic {
    enum class Orientation { PORTRAIT, LANDSCAPE_CAMERA_LEFT, LANDSCAPE_CAMERA_RIGHT }
    enum class End { LEFT, RIGHT, TOP, BOTTOM }

    /** Surface rotation constants: 0 portrait, 1 = ROTATION_90
     *  (device counter-clockwise, top/camera edge to the LEFT),
     *  3 = ROTATION_270 (device clockwise, camera edge RIGHT). */
    fun fromSurfaceRotation(rotation: Int, landscape: Boolean): Orientation = when {
        !landscape -> Orientation.PORTRAIT
        rotation == 3 -> Orientation.LANDSCAPE_CAMERA_RIGHT
        else -> Orientation.LANDSCAPE_CAMERA_LEFT
    }

    fun of(landscape: Boolean, camSideLeft: Boolean): Orientation = when {
        !landscape -> Orientation.PORTRAIT
        camSideLeft -> Orientation.LANDSCAPE_CAMERA_LEFT
        else -> Orientation.LANDSCAPE_CAMERA_RIGHT
    }

    fun camSideLeft(o: Orientation): Boolean = o != Orientation.LANDSCAPE_CAMERA_RIGHT

    /** Where the logo/avatar (portrait-left) end sits. */
    fun leadingEnd(o: Orientation): End = when (o) {
        Orientation.PORTRAIT -> End.LEFT
        Orientation.LANDSCAPE_CAMERA_LEFT -> End.BOTTOM
        Orientation.LANDSCAPE_CAMERA_RIGHT -> End.TOP
    }

    /** Where the label/timer (portrait-right) end sits. */
    fun trailingEnd(o: Orientation): End = when (o) {
        Orientation.PORTRAIT -> End.RIGHT
        Orientation.LANDSCAPE_CAMERA_LEFT -> End.TOP
        Orientation.LANDSCAPE_CAMERA_RIGHT -> End.BOTTOM
    }

    /** Privacy dot lives on the LEADING side of the camera in every
     *  orientation (portrait: left of the hole). Sign along the pill
     *  axis: portrait -x, camera-left +y (below), camera-right -y. */
    fun dotAxisSign(o: Orientation): Int =
        if (o == Orientation.LANDSCAPE_CAMERA_LEFT) 1 else -1

    // Notch (top-centre, horizontal axis) deliberately has NO
    // orientation rule here (1.4.58, Wafy 2026-12-30): no
    // punch-hole blocks its middle, so compact and expanded are
    // identical in both landscape rotations — logo left, title
    // flowing across the centre — and never mirror with the
    // camera side. Only the sidepill rotates with the phone.

    /** User dot offset is set in portrait axes (sideways/down);
     *  rotate it with the phone so the same setting means the same
     *  physical shift in all three orientations. Returns (x, y). */
    fun rotateOffset(o: Orientation, offXPx: Int, offYPx: Int): Pair<Int, Int> = when (o) {
        Orientation.PORTRAIT -> offXPx to offYPx
        // Device CCW: portrait +x (right) points up, +y (down) right.
        Orientation.LANDSCAPE_CAMERA_LEFT -> offYPx to -offXPx
        // Device CW: portrait +x points down, +y points left.
        Orientation.LANDSCAPE_CAMERA_RIGHT -> -offYPx to offXPx
    }

    /** Sidepill content is END-aligned (1.4.22, Wafy Word
     *  analogy: rata ujung, not rata tengah): each host's content
     *  aligns to its OUTER end (top host -> TOP, bottom host ->
     *  BOTTOM), like left/right-aligned text on one line. The
     *  1.4.20 camera-facing gravity clustered logo+label around
     *  the camera centre on a long pill. Leading/trailing host
     *  assignment is unchanged (1.4.17), so camera-left logo
     *  bottom/label top, camera-right logo top/label bottom. */
    fun sideContentOuterEnd(hostIsTop: Boolean): End =
        if (hostIsTop) End.TOP else End.BOTTOM

    /** Layout inset from the OUTER host end for end-aligned
     *  sidepill content: the visual inset is the end margin, shrunk
     *  by PillGeometryLogic.endAlignedVisualInsetPx when the
     *  host is too short to keep the camera-margin minimum from
     *  the hole edge (host edge == hole edge, gap = hole
     *  diameter). Rotated trailing content spans its layout
     *  width along the pill axis, hence the visual-extent
     *  correction via [sideEndInsetPx] with pad 0. */
    fun sideEndAlignedInsetPx(visualExtentPx: Int, layoutHeightPx: Int,
                              endMarginPx: Int, hostHeightPx: Int,
                              marginPx: Int, inkInsetPx: Int = 0,
                              fixedExtentPx: Int = visualExtentPx): Int {
        // 1.4.27: only fixed content shrinks the end margin;
        // ellipsizable message text truncates in the host.
        val visualInset = PillGeometryLogic.effectiveEndMarginPx(
            endMarginPx, hostHeightPx, marginPx, fixedExtentPx)
        // 1.4.25: compensate the content's own ink inset (icon
        // glyph padding on the leading end, text right bearing on
        // the rotated trailing end) so the INK margin equals the
        // one end-margin slider value on both ends, like portrait.
        return sideEndInsetPx(visualExtentPx, layoutHeightPx,
            PillGeometryLogic.inkCompensatedInsetPx(visualInset, inkInsetPx))
    }

    /** App logo never rotates (1.4.19, Wafy): upright like
     *  portrait in both landscape directions. Only the trailing
     *  label/timer rotates to read along the pill. */
    fun sideLogoRotationDeg(): Float = 0f

    fun sideTrailingRotationDeg(camSideLeft: Boolean): Float =
        if (camSideLeft) -90f else 90f

    /** Margin that pins the VISUAL end of side content inside the
     *  pill end: rotated trailing text occupies its layout width
     *  along the pill axis, so its layout box needs half the
     *  difference as extra inset or the visual end overflows the
     *  rounded tip. Upright logo: visual extent = layout height. */
    fun sideEndInsetPx(visualExtentPx: Int, layoutHeightPx: Int, padPx: Int): Int =
        padPx + maxOf(0, (visualExtentPx - layoutHeightPx) / 2)

    /** Visual margin from the pill end that a layout inset actually
     *  produces for rotated content (1.4.23): the inverse of
     *  [sideEndInsetPx]. The trailing label/timer must be measured
     *  first — feeding a guessed layout height (the old dp(20)
     *  fallback for WRAP_CONTENT) made its visual end margin
     *  end margin + (actualHeight - 20dp)/2, a few dp tighter than the
     *  leading logo's end margin, in both landscape directions. With
     *  measured extents this returns exactly the end margin, matching
     *  the leading end and the portrait island. */
    fun visualEndMarginPx(layoutInsetPx: Int, visualExtentPx: Int,
                          layoutHeightPx: Int): Int =
        layoutInsetPx - maxOf(0, (visualExtentPx - layoutHeightPx) / 2)

    /** Side pill window X: centred on the camera, clamped
     *  EXACTLY like portrait (1.4.57). Portrait top is
     *  max(0, camCy - compactH/2) + offsetY: flush at the
     *  edge when the hole is nearer than thickness/2, hole
     *  then sits off the pill axis toward the edge — never
     *  negative/off-screen. 1.4.56 removed the old 6dp
     *  landscape clamp by removing clamping entirely, so
     *  the sidepill sat at X<0 (axis on the hole, edge cut
     *  off) while portrait sat flush (edge 0, axis
     *  thickness/2): Wafy 2026-12-30 "posisi tidak sesuai
     *  portrait". Margin 0 now means the portrait flush
     *  clamp coerceIn(0, screenW-pillW); the caller adds
     *  the rotated user offset (rotateOffset) on top, like
     *  portrait adds offsetY to its top. Centre rounds
     *  instead of truncating pillWPx/2, so an odd thickness
     *  is at most 0.5px off, never 1. */
    fun sidePillXPx(camCenterXPx: Int, pillWPx: Int, screenWPx: Int, marginPx: Int): Int {
        val centred = kotlin.math.round(camCenterXPx - pillWPx / 2f).toInt()
        val m = maxOf(0, marginPx)
        return centred.coerceIn(m, maxOf(m, screenWPx - pillWPx - m))
    }
}
