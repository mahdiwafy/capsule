package com.mahdiwafy.capsule.ui

import com.mahdiwafy.capsule.core.Haptics
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.view.isVisible
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind
import kotlin.math.max

/**
 * Queue circles beside the pill/notch: bind, position, tap-swap, cycle, dismiss-and-advance, render signatures. Extension functions on IslandOverlay, extracted mechanically — same code, no behavior change.
 */
/** Queue circles left/right of the pill or poni. Containers are symmetric so the pill stays centred. */
internal fun IslandOverlay.setBubbles(next: IslandActivity?, prev: IslandActivity?) {
    // 1.3.7 call-left: prev is the active call beside a displayed
    // notification. Circle capped at 34dp so it covers the green
    // chip without swallowing the expanded card's header/avatar.
    val callLeft = prev != null && prev.kind == Kind.CALL && !prev.incoming &&
        prev.id == activeCall?.id && mode != IslandOverlay.Mode.HIDDEN && mode != IslandOverlay.Mode.IDLE &&
        !IslandOverlay.isPanel(expandedId)
    if (callLeft != callLeftActive) {
        callLeftActive = callLeft
        if (reducedMotion()) {
            callLeftSpring.cancel(zeroVelocity = true)
            callLeftProg = if (callLeft) 1f else 0f
        } else {
            // Apple front-loaded spring (~240ms feel): slide left
            // as the notification morphs in, slide back on return.
            callLeftSpring.animateTo(if (callLeft) 1f else 0f,
                response = 0.34f, dampingRatio = 0.86f, speed = prefs.animSpeed)
        }
    }
    // 1.4.6: circles follow the surface they sit beside — notch
    // length in landscape, pill height in portrait (call-left
    // keeps its 34dp cap over the green chip). No size setting.
    val size = when {
        // 1.4.8: floating notch circle, proportional to the
        // notch (length - 2dp) with a visible top gap (below).
        geo.landscape -> MorphLogic.notchCirclePx(
            dp(prefs.notchLengthDp), dp(2), dp(6)).first
        callLeft -> minOf(geo.compactH, dp(34))
        else -> geo.compactH
    }
    callLeftSize = size
    // Keep the reserved width while a circle is shrinking out, so the pill
    // recentres on the spring instead of jumping when the queue empties.
    if (next != null || prev != null) bubbleW = size + dp(com.mahdiwafy.capsule.core.PillGeometryLogic.QUEUE_CIRCLE_GAP_DP) // one gap, island = sidepill (1.4.26)
    else if (!bubble.isVisible && !leftBubble.isVisible) bubbleW = 0
    // Host widths set once per render; position is translation
    // (applyBubblePositions) and never shifts the pill (1.4.0).
    for (host in listOf(bubble, leftBubble)) {
        val lp = host.layoutParams as? FrameLayout.LayoutParams ?: continue
        if (lp.width != bubbleW) { lp.width = bubbleW; host.layoutParams = lp }
    }
    applyBubblePositions()
    // Hosts are size+6dp wide; the 6dp is the gap beside the pill on
    // both sides, so circles sit mirror-symmetric around the pill.
    bindBubble(bubble, bubbleCircle, next, size, Gravity.END, bubbleSpring)
    bindBubble(leftBubble, leftBubbleCircle, prev, size, Gravity.START, leftBubbleSpring)
    bubbleBadge.isVisible = false // queue circles replace the +N badge
    leftBubble.translationZ = if (callLeftActive) dp(2).toFloat() else 0f
    applyCallLeft()
}

/** Tap a queue circle: landscape call-left expands the call card in
 *  the poni (the call has no compact poni form); otherwise swap. */
internal fun IslandOverlay.onQueueCircleTap(a: IslandActivity) {
    // 1.4.8: notch circles are notifications only; if an ongoing
    // item ever reaches here in landscape it goes to the island
    // group, never expands out of a notch circle.
    if (geo.landscape && !isNotification(a)) {
        sidePreferredId = a.id; haptic(Haptics.Moment.SWAP); refresh()
    } else swapTo(a)
}

/**
 * Call circle position (1.3.9): Wafy relaxed the rigid far-left
 * placement — the persistent call simply stays as the adjacent
 * queue circle beside the notification (left host, reserved width,
 * pill centred on camera). What matters is the fresh message keeps
 * the main spot for its full preview+pill duration and is never
 * displaced by the call. No translation slide.
 */
internal fun IslandOverlay.applyCallLeft() {
    if (!geoInitialized) return
    // 1.4.0: the call circle is the adjacent left queue circle,
    // placed by applyBubblePositions beside the camera-centred
    // pill (clamped on screen over a wide expanded card). No slide
    // translation of its own, and it never moves the pill.
    applyBubblePositions()
    updateCallLeftTouch()
}

internal fun IslandOverlay.updateCallLeftTouch() {
    if (!callLeftTouchAttached || !geoInitialized) return
    val show = callLeftActive && leftBubble.isVisible && callLeftSize > 0
    val size = if (show) max(callLeftSize, dp(40)) else 1
    val x = if (show) callCircleLeftPx - (size - callLeftSize) / 2 else 0
    val top = geo.top + if (geo.landscape) 0 else dp(prefs.offsetY)
    val y = if (show) top + max(0, (geo.compactH - callLeftSize) / 2) - (size - callLeftSize) / 2 else 0
    if (callLeftApplied[0] == x && callLeftApplied[1] == y &&
        callLeftApplied[2] == size && callLeftApplied[3] == if (show) 1 else 0) return
    callLeftApplied[0] = x; callLeftApplied[1] = y
    callLeftApplied[2] = size; callLeftApplied[3] = if (show) 1 else 0
    callLeftTouchParams.width = size; callLeftTouchParams.height = size
    callLeftTouchParams.x = x; callLeftTouchParams.y = y
    callLeftTouchParams.flags = if (show)
        callLeftTouchParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
    else callLeftTouchParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    try { wm.updateViewLayout(callLeftTouchView, callLeftTouchParams) } catch (_: Exception) {}
}

internal fun IslandOverlay.bindBubble(
    host: FrameLayout, circleView: FrameLayout, a: IslandActivity?, size: Int,
    gravity: Int, spring: SpringMotion,
) {
    (host.layoutParams as FrameLayout.LayoutParams).apply {
        width = bubbleW
        height = if (geo.landscape) size else geo.compactH
        // Circle centre on the camera row (portrait) / poni row
        // (landscape), independent of expanded card height.
        // 1.4.8: landscape circle floats below the top edge
        // (explicit 6dp gap), roughly centred on the notch row
        // but never glued to the screen edge.
        topMargin = if (geo.landscape) MorphLogic.notchCirclePx(
            dp(prefs.notchLengthDp), dp(2), dp(6)).second
                    else max(0, (geo.compactH - size) / 2)
        this.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
    }
    if (a == null) {
        host.tag = null
        if (!host.isVisible) { applyBubble(host, IslandOverlay.BUBBLE_HIDDEN); return }
        if (reducedMotion()) {
            spring.cancel(zeroVelocity = true); host.isVisible = false
            applyBubble(host, IslandOverlay.BUBBLE_HIDDEN); bubbleOutDone(); return
        }
        // Shrink/fade out on the same spring; width follows, pill recentres.
        spring.animateTo(floatArrayOf(0.55f, 0f), response = 0.36f, dampingRatio = 0.88f,
            speed = prefs.animSpeed) {
            if (host.tag == null) { host.isVisible = false; bubbleOutDone() }
        }
        return
    }
    val changed = host.tag != a.id
    host.tag = a.id
    if (changed) {
        circleView.removeAllViews()
        val inner = size - dp(10)
        circleView.addView(binder.bubbleIcon(a, inner), FrameLayout.LayoutParams(inner, inner, Gravity.CENTER))
    }
    (circleView.layoutParams as FrameLayout.LayoutParams).apply {
        width = size; height = size
        // Flush with the host's inner (pill-side) edge; the 6dp
        // remainder of the host is the gap beside the pill.
        this.gravity = (if (host === bubble) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
    }
    val shadow = if (host === bubble) bubbleShadow else leftBubbleShadow
    (shadow.layoutParams as FrameLayout.LayoutParams).apply {
        width = size + shadow.pad * 2; height = size + shadow.pad * 2
        this.gravity = gravity or Gravity.CENTER_VERTICAL
        // Centre the shadow on the circle: it extends pad past the host
        // edge the circle is flush with (clipChildren is off).
        if (host === bubble) marginStart = -shadow.pad else marginEnd = -shadow.pad
    }
    shadow.shape(size, size, size / 2f)
    host.contentDescription = "Switch to ${a.title}"
    val wasVisible = host.isVisible
    host.isVisible = true
    host.requestLayout()
    if (reducedMotion()) {
        spring.cancel(zeroVelocity = true)
        spring.snap(1f, bubbleW.toFloat()); applyBubble(host, bubbleShownValues())
    } else if (!wasVisible) {
        spring.snap(0.55f, 0f); applyBubble(host, IslandOverlay.BUBBLE_HIDDEN)
        spring.animateTo(floatArrayOf(1f, bubbleW.toFloat()), response = 0.42f, dampingRatio = 0.72f, speed = prefs.animSpeed)
    } else {
        // Icon swap / width change mid-flight: retarget, keep velocity.
        spring.animateTo(floatArrayOf(1f, bubbleW.toFloat()), response = 0.42f, dampingRatio = 0.72f, speed = prefs.animSpeed)
    }
}

internal fun IslandOverlay.bubbleOutDone() {
    if (!bubble.isVisible && !leftBubble.isVisible && bubbleW != 0) {
        bubbleW = 0
        if (!dragActive) pillWrap.translationX = 0f
        if (!callLeftActive) { callLeftProg = 0f; leftBubble.translationX = 0f; updateCallLeftTouch() }
        for (host in listOf(bubble, leftBubble)) {
            (host.layoutParams as? FrameLayout.LayoutParams)?.let {
                if (it.width != 0) { it.width = 0; host.layoutParams = it }
            }
        }
        setWindow(curW, curH)
    }
}

/** Swap the displayed activity with a queue circle (tap circle / swipe sideways). */
internal fun IslandOverlay.swapTo(a: IslandActivity) {
    if (isPreviewId(a.id)) {
        previewSwapped = !previewSwapped
        haptic(Haptics.Moment.SWAP); lastSig = ""; refresh(force = true); return
    }
    if (stickyPeekId != null) return // ringing call owns the island
    // 1.4.8: an ongoing item never swaps into the notch compact
    // spot; it takes the island spot (expand only via island tap).
    if (geo.landscape && !isNotification(a)) {
        sidePreferredId = a.id; haptic(Haptics.Moment.SWAP); refresh(); return
    }
    preferredId = a.id
    if (!isNotification(a)) sidePreferredId = a.id
    haptic(Haptics.Moment.SWAP)
    if (mode == IslandOverlay.Mode.EXPANDED) expand(a.id) else refresh()
}

internal fun IslandOverlay.switchQueue(dir: Int) {
    val target = (if (dir > 0) queueNext else queuePrev) ?: queueNext ?: queuePrev ?: return
    swapTo(target)
}

/** Swipe up: remove only what is shown; the next queued activity rises in its place. */
internal fun IslandOverlay.dismissAndAdvance(a: IslandActivity) {
    // 1.3.7: no next notification => the far-left call returns.
    val next = queueNext ?: queuePrev?.takeIf {
        !geo.landscape && it.kind == Kind.CALL && !it.incoming }
    val wasExpanded = mode == IslandOverlay.Mode.EXPANDED
    val wasTouchHeld = touchHeldNotificationId == a.id
    dismissIsland(a)
    if (next != null && next.id != a.id) {
        preferredId = next.id
        // Landscape never auto-expands: the next notification rises compact
        // in the poni and only opens when the user taps it. Portrait
        // (1.4.61): only a queued NOTIFICATION rises expanded; an
        // ongoing next (media/timer/navigation/progress) rises
        // compact instead of sitting expanded without a tap.
        if (wasExpanded && !geo.landscape &&
            com.mahdiwafy.capsule.core.CallPeekLogic.queueAdvanceAutoExpands(next.kind, next.incoming)) {
            // Shrink halus dulu, baru next expand — no snatch.
            refresh()
            handler.postDelayed({
                // Still the chosen next, still alive, nothing else
                // (volume, ringing, user) took the island meanwhile.
                if (expandedId == null && !geo.landscape && preferredId == next.id &&
                    IslandRepository.get(next.id) != null) expand(next.id, userInitiated = false)
            }, 420)
        } else refresh()
        if (wasTouchHeld && isNotification(next)) {
            // Finger is still down on the risen notification: keep its
            // preview paused until release, then endNotificationTouch
            // starts a fresh full countdown.
            touchHeldNotificationId = next.id
            IslandRepository.hold(next.id)
            handler.removeCallbacks(collapseRunnable)
            collapseDeadlineUptime = 0L
        }
    }
}

/**
 * 1.4.56 sidepill layout signature: only what changes the
 * STRUCTURE/length of the compact sidepill. Deliberately
 * excludes progress, indeterminate, isPlaying, compactText,
 * title/text and accent — those update the existing views
 * in place (renderSide/updateSideContentInPlace) without
 * rebind, morph restart or alpha dip. Before, sigOf fed the
 * sidepill too, so every media/progress/chrono re-post
 * rebound the pill and, when the quantized length wobbled,
 * restarted animateSide at t=0 (alpha 0.25) — the expand/
 * shrink jiggling Wafy reported. Portrait keeps sigOf.
 */
internal fun IslandOverlay.sideLayoutSigOf(a: IslandActivity?): String =
    if (a == null) "-" else listOf(
        a.id, a.kind, a.incoming, a.silenced, a.chronoBase > 0, a.countDown,
        hideContent(a), a.actions.joinToString(",") { it.title },
        a.image != null, a.icon != null, a.tintIcon,
        // Letter avatar is drawn from the title: structural
        // only when there is no image/icon to show instead.
        if (a.image == null && a.icon == null) a.title else "",
        if (a.kind == Kind.CALL && a.incoming) a.title else "",
    ).joinToString("¦")

/** Everything about an activity that changes how it looks (not its Drawable objects, which are new on every post). */
internal fun IslandOverlay.sigOf(a: IslandActivity?): String = if (a == null) "-" else listOf(
    a.id, a.kind, a.title, a.text, a.lines.joinToString("\n"), a.compactText, a.progress, a.indeterminate, a.chronoBase, a.countDown, a.incoming, a.silenced, a.isPlaying,
    a.accent, a.image?.let { imageSig(it) }, a.actions.joinToString(",") { it.title }, hideContent(a),
).joinToString("¦")

/**
 * Apps send a new copy of the same picture with every update, and each copy has a new generationId, so
 * the island used to rebuild every second for a recorder or a download (issue #3). Compare a few pixels
 * instead; hardware bitmaps can't be read, so those fall back to the old id.
 */
internal fun IslandOverlay.imageSig(b: android.graphics.Bitmap): String = try {
    var h = 17
    for (i in 0 until 4) for (j in 0 until 4) {
        h = h * 31 + b.getPixel((b.width - 1) * (2 * i + 1) / 8, (b.height - 1) * (2 * j + 1) / 8)
    }
    "${b.width}x${b.height}:$h"
} catch (e: Exception) {
    "${b.width}x${b.height}:${b.generationId}"
}

// ------------------------------------------------------------------ info pill (2.4)

