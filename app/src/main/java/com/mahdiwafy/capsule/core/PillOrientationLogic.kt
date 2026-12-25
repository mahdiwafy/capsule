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

    /** Notch (top-centre, horizontal axis): leading content goes to
     *  the end on the camera side, so it mirrors with the direction
     *  instead of always sitting left. */
    fun notchLeadingOnRight(o: Orientation): Boolean =
        o == Orientation.LANDSCAPE_CAMERA_RIGHT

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

    /** Side-pill content STARTS near the camera (1.4.20, Wafy:
     *  "konten mulai dekat kamera, margin bisa diatur"): each
     *  host's content sits on the camera-facing side of its host
     *  (top host -> BOTTOM, bottom host -> TOP), offset from the
     *  hole edge by the user's camera margin. 1.4.19 pinned
     *  content to the pill ends, so on a long pill the content
     *  start sat far from the camera; the leftover length now
     *  pads the rounded ends instead. Leading/trailing host
     *  assignment is unchanged (1.4.17). */
    fun sideContentCameraEnd(hostIsTop: Boolean): End =
        if (hostIsTop) End.BOTTOM else End.TOP

    /** Layout inset from the camera-facing host edge so the
     *  VISUAL camera-facing edge of side content sits exactly
     *  [marginPx] from the hole edge (the gap view is exactly
     *  the hole diameter, so host edge == hole edge), clamped
     *  so the visual far edge never crosses [endPadPx] inside
     *  the rounded pill end when the margin + content exceed
     *  the host (max-length / screen / queue-circle cap wins
     *  over the margin). Rotated trailing content spans its
     *  layout width along the pill axis, hence the visual
     *  extent correction via [sideEndInsetPx]. */
    fun sideCameraMarginInsetPx(visualExtentPx: Int, layoutHeightPx: Int,
                                marginPx: Int, hostHeightPx: Int,
                                endPadPx: Int): Int {
        val desired = sideEndInsetPx(visualExtentPx, layoutHeightPx, marginPx)
        val maxInset = hostHeightPx - visualExtentPx - endPadPx
        return desired.coerceIn(0, maxOf(0, maxInset))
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

    /** Side pill window X: centred on the camera, clamped with the
     *  SAME margin on both landscape directions (the old branch
     *  clamped left and right differently). */
    fun sidePillXPx(camCenterXPx: Int, pillWPx: Int, screenWPx: Int, marginPx: Int): Int =
        (camCenterXPx - pillWPx / 2).coerceIn(marginPx, maxOf(marginPx, screenWPx - pillWPx - marginPx))
}
