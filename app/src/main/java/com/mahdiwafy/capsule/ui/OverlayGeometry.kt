package com.mahdiwafy.capsule.ui

import com.mahdiwafy.capsule.core.CustomizePreview
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.view.Display
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.mahdiwafy.capsule.core.IslandDebug
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Geometry from the real camera cutout + visibility/orientation sync. Extension functions on IslandOverlay, extracted mechanically — same code, no behavior change.
 */
internal fun IslandOverlay.statusBarHeight(): Int {
    val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
    val h = if (id > 0) ctx.resources.getDimensionPixelSize(id) else 0
    return if (h in dp(16)..dp(64)) h else dp(28)
}

/**
 * Size everything from what the system reports, so the island adapts to the phone, its
 * camera hole and the "Display size" setting. OEM cutout rects are sanity-checked: HyperOS
 * often pads the cutout to the full status-bar height, which made the old pill a big block.
 */
/** [forceLandscape]: 1.4.5 Landscape customization preview while
 *  the phone is portrait — real poni/side-pill geometry (flush top
 *  poni, side pill at the edge) on the portrait screen, so poni
 *  width/length can be judged without rotating the phone. */
internal fun IslandOverlay.computeGeo(forceLandscape: Boolean = false): IslandOverlay.Geo {
    val bounds = wm.maximumWindowMetrics.bounds
    val sw = bounds.width(); val sh = bounds.height()
    val sbH = statusBarHeight()
    val display = ctx.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    val cut = try {
        display?.cutout?.boundingRects
            ?.filter { it.top < sbH && it.width() in 1 until sw / 4 && it.height() in 1..sbH * 2 }
            ?.minByOrNull { abs(it.centerX() - sw / 2) }
    } catch (e: Exception) { null }

    // A punch hole is round: its real diameter is the smaller side of the (possibly padded) rect.
    val maxCam = (sbH * 0.6f).roundToInt()
    val camD = (cut?.let { minOf(it.width(), it.height()) }?.takeIf { it >= dp(5) } ?: (sbH * 0.5f).roundToInt())
        .coerceAtMost(maxCam)
    // Orientation from the actual window bounds, not the service context configuration:
    // the latter can lag/stay stale after rotation, which leaked the landscape
    // no-auto-expand rule into portrait (poni14/15 regression).
    val actualLandscape = if (sw != sh) sw > sh else ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val landscape = forceLandscape || actualLandscape
    // Landscape poni: centred on the top edge, ignoring the side camera entirely.
    val cx = if (landscape) sw / 2 else cut?.centerX() ?: (sw / 2)
    val camCy = if (cut != null && cut.height() <= cut.width() * 1.3f) cut.centerY() else (cut?.let { it.top + camD / 2 } ?: (sbH / 2))
    // In landscape the punch-hole sits on a side edge: find its rect there so ongoing
    // activities can stay at the camera, exactly where portrait puts them.
    val sideCut = if (actualLandscape) try {
        display?.cutout?.boundingRects
            ?.filter { it.width() in 1 until sw / 4 && it.height() in 1 until sh / 2 }
            ?.minByOrNull { minOf(it.left, sw - it.right) }
    } catch (e: Exception) { null } else null
    // 1.4.17: camera side from display rotation first — deterministic
    // for a top punch-hole (ROTATION_90 = device counter-clockwise =
    // camera edge LEFT; ROTATION_270 = camera RIGHT). The old fallback
    // read 270 as camera-left, backwards, so side pill/dot landed on
    // the wrong side in right landscape when the cutout rect was
    // missing; the cutout rect is only a cross-check now.
    val rotation = display?.rotation ?: android.view.Surface.ROTATION_0
    val camSideLeft = when {
        actualLandscape && (rotation == android.view.Surface.ROTATION_90 ||
            rotation == android.view.Surface.ROTATION_270) ->
            com.mahdiwafy.capsule.core.PillOrientationLogic.camSideLeft(
                com.mahdiwafy.capsule.core.PillOrientationLogic
                    .fromSurfaceRotation(rotation, landscape = true))
        forceLandscape && !actualLandscape -> true
        else -> sideCut?.let { it.centerX() < sw / 2 } ?: true
    }
    // 1.4.0: geo always carries the real cutout centre + diameter
    // (portrait: top punch-hole; landscape: side punch-hole), so
    // the privacy dot and camera gap derive from the cutout bounds
    // automatically on every phone — no per-device dp offsets.
    val camCenterY = if (landscape) sideCut?.centerY() ?: (sh / 2) else camCy
    // Forced-landscape preview: the side camera sits mid-left edge;
    // the anchored dot then lands above the side pill's hole.
    val camCenterX = if (landscape) sideCut?.centerX() ?: if (camSideLeft) sbH / 2 else sw - sbH / 2 else cx
    val sideCamD = if (landscape)
        (sideCut?.let { minOf(it.width(), it.height()) }?.takeIf { it >= dp(5) } ?: camD)
            .coerceAtMost(maxCam)
    else camD
    // 1.4.24: one physical hole — landscape thickness/gap derive
    // from the SIDE cutout diameter, portrait from the top cutout.
    // Before, landscape compactH came from the portrait-filtered
    // rect (absent sideways -> status-bar fallback), so thickness,
    // end pad and content scale differed from portrait and the
    // camera margin looked different at the same slider value.
    val effCamD = com.mahdiwafy.capsule.core.PillGeometryLogic
        .effectiveCamDPx(camD, sideCamD, landscape)
    // Resting island = exactly the camera hole (black on black → invisible). Fine-tune with holeAdjust.
    val idle = (effCamD + prefs.holeAdjust).coerceAtLeast(dp(4))
    val baseH = (effCamD + dp(10)).coerceIn(dp(20), (sbH * 0.95f).roundToInt().coerceAtLeast(dp(20)))
    // The compact pill always goes around the camera hole: at least 1 dp of black on each side (issue #3).
    val compactH = (baseH * prefs.heightScale).roundToInt().coerceAtLeast(idle + dp(2))
    val compactW = (compactH * 2.6f).roundToInt().coerceAtLeast(effCamD + dp(14)) // 1.4.6: no Width % setting
    // The window's top is the compact pill's top; smaller shapes are centred on the camera inside it.
    val top = if (landscape) 0 else max(0, camCy - compactH / 2)
    IslandDebug.geometry = "statusBar=${sbH}px cutout=${cut?.toShortString() ?: "none"} cam=${effCamD}px idle=${idle}px compact=${compactW}x${compactH}px landscape=$landscape"

    // Pop-up width (Settings → Look → Pop-ups): narrow, standard (today's) or wide.
    // In landscape the poni card keeps a portrait-like width instead of spanning the long edge.
    // Landscape poni: wider and shorter beats tall — the long edge has room sideways,
    // while height is what covers the video/game underneath.
    // Margin formula: margin = top-edge distance to the expanded card's
    // top (compact top + user offset Y, clamped 8..28dp; pop-up width
    // setting scales the margin), expanded width = screenW - 2*margin,
    // so left = right = top margin. Landscape keeps its width cap (a
    // full-width card would be absurd there) with a 16dp top margin.
    val expandedMargin = if (landscape) dp(12)
        else MorphLogic.expandedMarginPx(top, dp(prefs.offsetY), prefs.popupWidth, dp(8), dp(28))
    val expandedW = if (landscape) when (prefs.popupWidth) { 0 -> dp(340); 2 -> dp(420); else -> dp(380) } // 1.3.6: was 470/560/640, mostly empty right side
        .coerceAtMost(sw - 2 * expandedMargin)
    else sw - 2 * expandedMargin
    binder.expandedScale = when {
        landscape && prefs.popupLargeText -> 1.02f
        landscape -> 0.92f // 1.3.6: narrower card, text back near portrait size
        prefs.popupLargeText -> 1.18f
        else -> 1f
    }
    // 1.4.21 island = sidepill: camGap is the hole plus the shared
    // camera margin on both sides, so island content starts near
    // the camera exactly like sidepill content (notch overrides
    // its gap in OverlayRender; notch is a separate surface).
    return IslandOverlay.Geo(sw, sh, cx, top, idle, idle,
        effCamD + dp(prefs.cameraMarginDp) * 2, expandedW, compactH, compactW, landscape,
        camSideLeft, camCenterY, effCamD, camCenterX, expandedMargin, rotation)
}

// ------------------------------------------------------------------ state machine

internal fun IslandOverlay.isVisible(a: IslandActivity): Boolean {
    if (!prefs.kindEnabled(a.kind)) return false
    // A ringing call always shows, even if an earlier call from the same person was
    // dismissed (same id + hash would otherwise suppress it forever).
    if (IslandRepository.isDismissed(a) && !(a.kind == Kind.CALL && a.incoming)) return false
    if (foregroundSuppressionApplies(a)) return false
    return true
}

internal fun IslandOverlay.hiddenByEnvironment(): Boolean {
    // Calls are never hidden by the environment rules: with heads-up banners off,
    // the island is the only place a ringing/ongoing call can be seen or answered.
    if (IslandRepository.activities.value.values.any { it.kind == Kind.CALL && isVisible(it) }) {
        IslandDebug.hiddenReason = "-"; return false
    }
    val landscape = geo.landscape
    if (landscape && prefs.hideLandscape) { IslandDebug.hiddenReason = "landscape"; return true }
    if (statusBarHidden && prefs.hideFullscreen && expandedId == null) {
        // Still show calls even in full screen.
        val hide = IslandRepository.activities.value.values.none { it.kind == Kind.CALL && isVisible(it) }
        IslandDebug.hiddenReason = if (hide) "full-screen app" else "-"
        return hide
    }
    IslandDebug.hiddenReason = "-"
    return false
}

/** Recompute geometry if the display rotated since geo was cached. geo is only
 *  recomputed on attach/settings/config-change, and a missed or lagging config
 *  change left geo.landscape=true in portrait, suppressing portrait auto-expand. */
internal fun IslandOverlay.syncOrientation(): Boolean {
    val b = wm.maximumWindowMetrics.bounds
    // 1.4.5: Landscape preview forces landscape geometry on a
    // portrait screen; only a real size change recomputes it.
    val forceLandscape = previewMode == CustomizePreview.Mode.LANDSCAPE
    // 1.4.17: flipping landscape-left <-> right keeps identical
    // bounds, so bounds alone never recomputed and side pill/dot
    // kept the previous direction. Rotation is geometry identity.
    val rotationNow = ctx.getSystemService(DisplayManager::class.java)
        ?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
        ?: android.view.Surface.ROTATION_0
    // 1.4.18: ANY rotation change recomputes immediately (DisplayListener
    // calls this in the same frame); bounds alone miss 90<->270 flips.
    if (com.mahdiwafy.capsule.core.OrientationResyncLogic
            .rotationFlipNeedsImmediateRecompute(
                geo.rotation, geo.landscape, rotationNow, forceLandscape)) {
        geo = computeGeo(false)
        (compactGap.layoutParams as? LinearLayout.LayoutParams)?.width = geo.camGap
        compactGap.requestLayout()
        (sideGap.layoutParams as? LinearLayout.LayoutParams)?.height = geo.camD // hole only, margin is host space (1.4.24)
        sideGap.requestLayout()
        lastKey = ""; lastSig = ""; sideSig = ""
        return true
    }
    if (!com.mahdiwafy.capsule.core.OrientationResyncLogic.needsRecompute(
            geo.screenW, geo.screenH, geo.landscape,
            b.width(), b.height(), forceLandscape)) return false
    geo = computeGeo(forceLandscape)
    (compactGap.layoutParams as? LinearLayout.LayoutParams)?.width = geo.camGap
    compactGap.requestLayout()
    (sideGap.layoutParams as? LinearLayout.LayoutParams)?.height = geo.camD // hole only, margin is host space (1.4.24)
    sideGap.requestLayout()
    lastKey = ""; lastSig = ""; sideSig = ""
    return true
}

/** 1.4.12: leaving the Landscape customization page stuck
 *  landscape geometry in portrait (side island left, notch in
 *  the corner, dot alone). The exit stops the preview and
 *  requests portrait while the display is still landscape, and
 *  the config-change recompute can read lagging landscape
 *  bounds; after that no refresh arrives (a call timer ticks
 *  by itself), so stale geometry stayed until app restart.
 *  Re-check on a short delayed schedule; each check recomputes
 *  and re-renders only if the bounds actually moved. */
