package com.mahdiwafy.capsule.ui

import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * Queue-circle bubble springs/positions (portrait pill + landscape notch circles). Extension functions on IslandOverlay, extracted mechanically — same code, no behavior change.
 */
internal fun IslandOverlay.bubbleShownValues(): FloatArray {
    bubbleShown[1] = bubbleW.toFloat(); return bubbleShown
}
internal fun IslandOverlay.applyBubble(host: FrameLayout, v: FloatArray) {
    host.scaleX = v[0]; host.scaleY = v[0]
    host.alpha = if (mode == IslandOverlay.Mode.EXPANDED) 0f
        else ((v[0] - 0.55f) / 0.45f).coerceIn(0f, 1f) // 1.4.2 behind expanded pill
    (if (host === bubble) bubbleShadow else leftBubbleShadow).setStrength(host.alpha)
    // 1.4.0: NO pill compensation translation. The pill is centred
    // in the root FrameLayout by gravity and circles are placed by
    // translation beside it (applyBubblePositions); the old
    // compensation (for a LinearLayout group that already reserved
    // both hosts symmetrically) double-counted and left the pill
    // shifted ~bubbleW/2 right whenever one side had no circle —
    // the expanded card menceng kanan, compact text sliding behind
    // the camera. pillWrap.translationX stays 0 forever.
    // 1.4.63: not while a swipe drag-follow owns the translation.
    if (!dragActive && pillWrap.translationX != 0f) pillWrap.translationX = 0f
    applyBubblePositions()
}

/**
 * Place both queue-circle hosts beside the pill's CURRENT visual
 * width, clamped on screen. Translation only — called from the
 * bubble springs and from applyPill (morph frames), never layout.
 * The island centre never moves: circles follow the pill, not the
 * other way round.
 */
internal fun IslandOverlay.applyBubblePositions() {
    if (!geoInitialized || bubbleW <= 0) return
    val gap = dp(com.mahdiwafy.capsule.core.PillGeometryLogic.QUEUE_CIRCLE_GAP_DP)
    val size = (bubbleW - gap).coerceAtLeast(1)
    val centre = geo.cx + if (geo.landscape) 0 else dp(prefs.offsetX)
    val maxOffset = minOf(centre, geo.screenW - centre) - dp(4) - size / 2
    // 1.4.2: expanded -> circles stack BEHIND the pill (fully
    // inside its width, invisible), never shifted out to the corner.
    val offset = if (mode == IslandOverlay.Mode.EXPANDED)
        MorphLogic.expandedCircleOffsetPx(curW.coerceAtLeast(1), size)
    else MorphLogic.circleCenterOffsetPx(curW.coerceAtLeast(1), size, gap, maxOffset)
    // Host is bubbleW wide (circle + 6dp gap on the pill side);
    // host centre sits bubbleW/2 - size/2 = 3dp beyond the circle
    // centre toward the pill... circle is flush with the host's
    // inner edge, so host centre = circle centre ∓ 3dp.
    val hostOffset = offset + gap / 2
    leftBubble.translationX = -hostOffset.toFloat()
    bubble.translationX = hostOffset.toFloat()
    // Call-circle touch target follows the left circle exactly.
    callCircleLeftPx = centre - offset - size / 2
    if (callLeftActive) updateCallLeftTouch()
}

