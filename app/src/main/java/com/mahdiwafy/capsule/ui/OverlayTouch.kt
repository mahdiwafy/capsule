package com.mahdiwafy.capsule.ui

import com.mahdiwafy.capsule.core.Haptics
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import androidx.core.view.isVisible
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind
import kotlin.math.abs
import kotlin.math.max

/**
 * Overlay windows + touch forwarding + content fade + ticker start/stop. Extension functions on IslandOverlay, extracted mechanically — same code, no behavior change. Gesture listener objects stay in IslandOverlay.kt (they capture the outer this).
 */
internal fun IslandOverlay.setWindow(pillWIn: Int, pillHIn: Int) {
    if (!attached) return
    // The window must always cover the pill at its current spring size and
    // where it is heading (+ overshoot slack); a mid-morph setWindow(cur)
    // used to shrink it and clip the expanding card half-way.
    val morphing = (spring.running || animator?.isRunning == true) && mode != IslandOverlay.Mode.HIDDEN
    val pillW = if (morphing) max(max(pillWIn, curW), springTargetW) + dp(36) else pillWIn
    val pillH = if (morphing) max(max(pillHIn, curH), springTargetH) + dp(36) else pillHIn
    val c = geo.cx + if (geo.landscape) 0 else dp(prefs.offsetX)
    val h = max(pillH, geo.compactH)
    val y = geo.top + if (geo.landscape) 0 else dp(prefs.offsetY)
    // Drawing window: centred on the camera and at least as wide as the screen (so nothing on screen is
    // cut off), with a width that never changes: it never moves sideways; only its height changes, from
    // the top. With the camera in the middle it is exactly the screen (x = 0).
    val w = pillW + bubbleW * 2
    val half = max(c, geo.screenW - c).coerceAtLeast(1)
    // (If the touch window couldn't be added, the drawing window takes touches, so keep it island-sized.)
    params.width = if (touchAttached) half * 2 else w
    params.x = if (touchAttached) c - half else c - w / 2
    // +dp(24) top slack, compensated by root's top padding (see attach):
    // window always contains the pill, its soft shadow (18dp pad) and
    // morph overshoot above it too. Bottom slack likewise for the shadow.
    params.height = h + dp(24) + dp(24) + max(0, expandedTopOffset())
    params.y = y - dp(24)
    applyWindow(root, params, touch = false)
    // Touch window: exactly what the island shows, like the single window before 2.4.2.
    // Landscape poni gets extra grab room: the compact notch is short, and a swipe
    // that starts a few dp below it should still dismiss it.
    // 1.4.7: notch touch area is a user setting (dp, default 28 =
    // the old fixed grab room: 28dp each side, compact touch
    // height notch + 2x28 ~= the old 96dp zone).
    val touchPadX = if (geo.landscape) dp(prefs.notchTouchAreaDp) else 0
    touchParams.width = w + touchPadX * 2
    // Compact notch: taller grab zone so a finger landing below
    // the short notch still grabs it. Expanded needs no extra
    // height: the card itself is the target, and extra height
    // would only steal touches from the app underneath.
    touchParams.height = if (geo.landscape && mode == IslandOverlay.Mode.COMPACT)
        max(h, dp(prefs.notchLengthDp) + touchPadX * 2) else h
    touchParams.x = c - w / 2 - touchPadX
    touchParams.y = y + currentTopOffset(curH)
    if (touchAttached) applyWindow(touchView, touchParams, touch = true)
    if (callLeftActive || callLeftProg > 0f) applyCallLeft()
}

/** The touch window takes touches only while the island shows (the drawing window never does, unless it's alone). */
internal fun IslandOverlay.setTouchable(on: Boolean) {
    val lp = if (touchAttached) touchParams else params
    lp.flags = if (on) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
}

internal fun IslandOverlay.applyWindow(v: View, p: WindowManager.LayoutParams, touch: Boolean) {
    val a = if (touch) touchApplied else drawApplied
    if (a[0] == p.x && a[1] == p.y && a[2] == p.width && a[3] == p.height &&
        a[4] == p.flags && a[5] == p.softInputMode) return
    try {
        wm.updateViewLayout(v, p)
        a[0] = p.x; a[1] = p.y; a[2] = p.width; a[3] = p.height
        a[4] = p.flags; a[5] = p.softInputMode
    } catch (_: Exception) {}
}

/**
 * Hands a touch (or TalkBack hover) from the touch window to the island's views. rawX - x is where Android
 * had the touch window for this very event, so the island gets the right spot even while the touch window
 * is being resized mid-gesture.
 */
internal fun IslandOverlay.forward(e: MotionEvent, hover: Boolean): Boolean {
    if (!attached) return false
    if (!hover && (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE)) {
        // Pause preview/expiry before dispatch: buttons inside the expanded
        // card consume touches, so the pill listener alone would miss them.
        if (shownNotification() != null) beginNotificationTouch()
    }
    if (!hover && geo.landscape) {
        val poni = poniActivity()
        val expCall = if (mode == IslandOverlay.Mode.EXPANDED)
            expandedId?.let { IslandRepository.get(it) }?.takeIf { it.kind == Kind.CALL } else null
        if (poni != null || expCall != null) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    poniSwipeStartX = e.rawX; poniSwipeStartY = e.rawY; poniSwipeFired = false; thresholdHaptics.reset()
                    // Started in the invisible grab margin (below/beside the
                    // visual poni)? The pill's GestureDetector never sees
                    // those touches, so tap/sideways are handled here.
                    poniTouchOutsideVisual = e.rawY > geo.top + curH + dp(2) ||
                        abs(e.rawX - geo.cx) > (curW + bubbleW * 2) / 2 + dp(2)
                    poniVelocity?.clear() ?: run { poniVelocity = VelocityTracker.obtain() }
                    poniVelocity?.addMovement(e)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (poniSwipeFired) return true
                    poniVelocity?.addMovement(e)
                    val dx = e.rawX - poniSwipeStartX
                    val dy = e.rawY - poniSwipeStartY
                    followDrag(main = true, dx, dy)
                    thresholdHaptic("poni", maxOf(abs(dx) / dp(32), -dy / dp(14)) * dp(32), dp(32) * 0.72f)
                    // Sideways on the compact poni: switch queue (32dp,
                    // looser than portrait's 44dp; the grab margin makes
                    // starting the swipe easy, so travel can be short).
                    if (mode == IslandOverlay.Mode.COMPACT && poni != null &&
                        (queueNext != null || queuePrev != null) &&
                        abs(dx) > dp(32) && abs(dx) > abs(dy) * 1.2f) {
                        poniSwipeFired = true
                        switchQueue(if (dx > 0) 1 else -1)
                        return true
                    }
                    // 14dp travel (was 24dp), or a moderate upward fling
                    // (>=350dp/s) with at least 10dp of travel. A tap moves far
                    // less than 10dp, so taps/jitter never clear. 1.4.63:
                    // poni notification clears, expanded ringing call
                    // silences + shrinks, active call collapses.
                    poniVelocity?.computeCurrentVelocity(1000)
                    val velYdp = (poniVelocity?.yVelocity ?: 0f) / dp(1)
                    if (abs(dy) > abs(dx) * 0.8f &&
                        (dy < -dp(14) || (dy < -dp(10) && velYdp < -350f))) {
                        poniSwipeFired = true
                        swipeUpAction(poni ?: expCall)
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    settleDrag(main = true)
                    poniVelocity?.recycle(); poniVelocity = null
                    // Swallow the release so buttons under the finger cannot fire.
                    if (poniSwipeFired) {
                        poniSwipeFired = false
                        endNotificationTouch()
                        return true
                    }
                    // Tap that landed in the grab margin of the compact
                    // poni: expand, same as tapping the poni itself.
                    if (e.actionMasked == MotionEvent.ACTION_UP && mode == IslandOverlay.Mode.COMPACT &&
                        poni != null && poniTouchOutsideVisual &&
                        e.eventTime - e.downTime < 500 &&
                        abs(e.rawX - poniSwipeStartX) < dp(12) &&
                        abs(e.rawY - poniSwipeStartY) < dp(12)) {
                        haptic(Haptics.Moment.TAP); expand(poni.id)
                        endNotificationTouch()
                        return true
                    }
                }
            }
        }
    }
    if (!hover) {
        val compactCall = primary?.takeIf { mode == IslandOverlay.Mode.COMPACT && it.kind == Kind.CALL && it.incoming }
        if (compactCall != null) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    callSwipeStartX = e.rawX; callSwipeStartY = e.rawY; callSwipeFired = false; thresholdHaptics.reset()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (callSwipeFired) return true
                    val dx = e.rawX - callSwipeStartX
                    val dy = e.rawY - callSwipeStartY
                    followDrag(main = true, dx, dy)
                    thresholdHaptic("call", -dy, dp(18) * 0.72f)
                    if (!compactCall.silenced &&
                        com.mahdiwafy.capsule.core.GestureLogic.isUpSwipe(dx, dy, dp(18).toFloat())) {
                        callSwipeFired = true
                        silenceRingingCall(compactCall)
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    settleDrag(main = true)
                    // Swallow the release so the Answer pill cannot also fire.
                    if (callSwipeFired) { callSwipeFired = false; return true }
                }
            }
        }
    }
    // 1.4.63: swipe UP on ANY expanded card clears it (ringing
    // silences, active call collapses), tracked raw like pop-up
    // because action buttons inside the card consume touches.
    // Threshold 28dp wins over the pill detector's 36dp so the
    // action fires exactly once; swipe DOWN stays pop-up below.
    if (!hover && mode == IslandOverlay.Mode.EXPANDED && input == null &&
        expandedId != null && !IslandOverlay.isPanel(expandedId)) {
        val act = expandedId?.let { IslandRepository.get(it) }
        if (act != null) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    expUpStartX = e.rawX; expUpStartY = e.rawY; expUpFired = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (expUpFired) return true
                    val dx = e.rawX - expUpStartX
                    val dy = e.rawY - expUpStartY
                    if (dy < 0) followDrag(main = true, dx, dy)
                    if (com.mahdiwafy.capsule.core.GestureLogic.isUpSwipe(
                            dx, dy, dp(if (geo.landscape) 14 else 28).toFloat())) {
                        expUpFired = true
                        swipeUpAction(act)
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    settleDrag(main = true)
                    if (expUpFired) {
                        expUpFired = false
                        endNotificationTouch()
                        return true
                    }
                }
            }
        }
    }
    // 1.4.59 (Wafy): swipe DOWN on the expanded card opens the app in
    // Samsung pop-up view. Tracked raw before dispatch (buttons inside the
    // card consume touches), portrait + notch alike. Volume expanded keeps
    // swipe-down = stream list; panels/tools/input excluded.
    if (!hover && mode == IslandOverlay.Mode.EXPANDED && input == null &&
        expandedId != null && !IslandOverlay.isPanel(expandedId)) {
        val act = expandedId?.let { IslandRepository.get(it) }
            ?.takeIf { it.packageName != ctx.packageName &&
                com.mahdiwafy.capsule.core.PopupLogic.isPopupKind(it.kind) }
        if (act != null) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    popupSwipeStartX = e.rawX; popupSwipeStartY = e.rawY; popupSwipeFired = false
                    popupVelocity?.clear() ?: run { popupVelocity = VelocityTracker.obtain() }
                    popupVelocity?.addMovement(e)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (popupSwipeFired) return true
                    popupVelocity?.addMovement(e)
                    val dx = e.rawX - popupSwipeStartX
                    val dy = e.rawY - popupSwipeStartY
                    if (dy > 0) followDrag(main = true, dx, dy)
                    if (com.mahdiwafy.capsule.core.PopupLogic.isPopupSwipe(dx, dy, dp(28).toFloat())) {
                        popupSwipeFired = true
                        haptic(Haptics.Moment.EXPAND_SNAP)
                        launchPopUp(act)
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    // Short fast pull that ended before 28dp still counts.
                    if (!popupSwipeFired && e.actionMasked == MotionEvent.ACTION_UP) {
                        popupVelocity?.addMovement(e)
                        popupVelocity?.computeCurrentVelocity(1000)
                        val dx = e.rawX - popupSwipeStartX
                        val dy = e.rawY - popupSwipeStartY
                        if (com.mahdiwafy.capsule.core.PopupLogic.isPopupFling(
                                dx, dy, popupVelocity?.yVelocity ?: 0f, dp(14).toFloat())) {
                            popupSwipeFired = true
                            haptic(Haptics.Moment.EXPAND_SNAP)
                            launchPopUp(act)
                        }
                    }
                    popupVelocity?.recycle(); popupVelocity = null
                    settleDrag(main = true)
                    if (popupSwipeFired) {
                        popupSwipeFired = false
                        endNotificationTouch()
                        return true
                    }
                }
            }
        }
    }
    root.getLocationOnScreen(rootLoc)
    val ev = MotionEvent.obtain(e)
    ev.offsetLocation(e.rawX - e.x - rootLoc[0], e.rawY - e.y - rootLoc[1])
    val handled = try {
        if (hover) root.dispatchGenericMotionEvent(ev) else root.dispatchTouchEvent(ev)
    } finally {
        ev.recycle()
    }
    if (!hover && (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL)) {
        endNotificationTouch()
    }
    return handled
}

internal fun IslandOverlay.fadeIn(v: View, outIn: View? = null) {
    fadeOutOnly = false
    shadowFrom = pillShadow.strength
    // A view never crossfades against itself, and a recycled/blank ghost
    // is no outgoing layer at all (both left a blank black pill).
    val out = outIn?.takeIf { it !== v && !(it === ghost && ghostBitmap == null) }
    pendingGhost = false
    val gen = ++morphGen; lastMorphT = 0f
    v.animate().cancel(); out?.animate()?.cancel()
    // Capture outgoing shared-element rects BEFORE the next layout pass.
    val outTags = mutableMapOf<String, View>()
    val outRects = mutableMapOf<String, FloatArray>()
    if (out != null && out.isVisible) {
        tagged(out, outTags)
        for ((tag, view) in outTags) if (view.width > 0) outRects[tag] = rectOnScreen(view)
    }
    // Clear any previous morph cleanly (interrupt: roles swap, velocity kept by spring).
    if (fadeView !== v && fadeView !== out) fadeView?.let { resetMorphView(it); it.isVisible = false }
    if (morphOut !== out && morphOut !== v) morphOut?.let { resetMorphView(it); it.isVisible = false }
    if (out !== ghost && ghost.isVisible) {
        ghost.isVisible = false; resetMorphView(ghost)
        ghost.setImageBitmap(null); ghostBitmap?.recycle(); ghostBitmap = null
    }
    for (host in listOf(compactRow, expandedHost)) {
        if (host !== v && host !== out) { resetMorphView(host); host.isVisible = false }
    }
    for (f in flips) if (f.view.parent != null) resetMorphView(f.view)
    flips = emptyList(); declineView = null
    fadeView = v; morphOut = out
    morphFromW = curW; morphFromH = curH
    morphToW = springTargetW; morphToH = springTargetH
    if (morphToW == 0) { morphToW = curW; morphToH = curH }
    v.isVisible = true; out?.isVisible = true
    v.pivotY = 0f; v.pivotX = (v.layoutParams.width.takeIf { it > 0 } ?: v.width) / 2f
    out?.let { it.pivotY = 0f; it.pivotX = (it.layoutParams.width.takeIf { w -> w > 0 } ?: it.width) / 2f }
    val dw = (morphToW - morphFromW).toFloat(); val dh = (morphToH - morphFromH).toFloat()
    val smallMorph = dw * dw + dh * dh < dp(36).toFloat() * dp(36)
    if (reducedMotion()) {
        contentSpring.cancel(); morphOverride = null
        v.alpha = if (out == null) 0.55f else 0.18f
        v.animate().alpha(1f).setDuration(140)
            .withEndAction { if (gen == morphGen) finishContentFade() }.start()
        out?.animate()?.alpha(0f)?.setDuration(140)?.start()
        pillShadow.animate().alpha(shadowTo).setDuration(140).start()
        return
    }
    if (smallMorph || (!spring.running && animator?.isRunning != true)) {
        // No (or barely any) size morph to ride: drive the same alpha/scale
        // curves from a spring with the morph's own response/damping, so a
        // same-size swap feels like the same physics, not a timed fade.
        // Interrupt keeps some velocity instead of restarting from zero.
        if (!contentSpring.running) contentSpring.snap(0f)
        else if (contentSpring.values[0] > 350f) contentSpring.snap(350f)
        morphOverride = contentSpring.values[0] / 1000f
        applyContentProgress()
        contentSpring.animateTo(1000f, response = 0.42f, dampingRatio = 0.82f,
            speed = prefs.animSpeed) { if (gen == morphGen) finishContentFade() }
        return
    }
    contentSpring.cancel(); morphOverride = null
    applyContentProgress()
    // After layout, FLIP shared elements from outgoing to incoming rects.
    pill.post {
        // 1.4.62: a stale FLIP setup from a superseded morph must
        // not transform the new content with the old outgoing rects
        // (icon/title stranded at the compact rect = blank card).
        if (fadeView !== v || gen != morphGen) return@post
        val inTags = mutableMapOf<String, View>(); tagged(v, inTags)
        declineView = inTags["morph-decline"]
        val list = mutableListOf<IslandOverlay.Flip>()
        val pillLoc = IntArray(2); pill.getLocationOnScreen(pillLoc)
        for ((tag, view) in inTags) {
            if (tag == "morph-decline") continue
            val from = outRects[tag] ?: continue
            if (view.width <= 0 || view.height <= 0) continue
            val to = rectOnScreen(view)
            view.pivotX = 0f; view.pivotY = 0f
            list += IslandOverlay.Flip(view, from[0] - to[0], MorphLogic.flipDy(from[1], to[1], pillLoc[1].toFloat()),
                (from[2] / to[2]).coerceIn(0.45f, 1.6f), (from[3] / to[3]).coerceIn(0.45f, 1.6f))
        }
        flips = list
        applyContentProgress()
    }
}

/** Fade the outgoing host out with nothing incoming (shrink to plain
 *  idle). Rides the pill spring like fadeIn; applyContentProgress'
 *  fadeOutOnly branch drives alpha to 0 early, and finishContentFade
 *  hides the host instead of resurrecting it. */
internal fun IslandOverlay.fadeOut(out: View) {
    val gen = ++morphGen; lastMorphT = 0f
    fadeOutOnly = true
    shadowFrom = pillShadow.strength
    out.animate().cancel()
    if (fadeView !== out) fadeView?.let { resetMorphView(it); it.isVisible = false }
    if (morphOut !== out) morphOut?.let { resetMorphView(it); it.isVisible = false }
    if (out !== ghost && ghost.isVisible) {
        ghost.isVisible = false; resetMorphView(ghost)
        ghost.setImageBitmap(null); ghostBitmap?.recycle(); ghostBitmap = null
    }
    for (host in listOf(compactRow, expandedHost)) {
        if (host !== out) { resetMorphView(host); host.isVisible = false }
    }
    flips = emptyList(); declineView = null
    fadeView = out; morphOut = null
    morphFromW = curW; morphFromH = curH
    morphToW = springTargetW; morphToH = springTargetH
    if (morphToW == 0) { morphToW = curW; morphToH = curH }
    out.isVisible = true
    out.pivotY = 0f; out.pivotX = (out.layoutParams.width.takeIf { it > 0 } ?: out.width) / 2f
    if (reducedMotion()) {
        contentSpring.cancel(); morphOverride = null
        out.animate().alpha(0f).setDuration(140)
            .withEndAction { if (gen == morphGen) finishContentFade() }.start()
        pillShadow.animate().alpha(shadowTo).setDuration(140).start()
        return
    }
    val dw = (morphToW - morphFromW).toFloat(); val dh = (morphToH - morphFromH).toFloat()
    if (dw * dw + dh * dh < dp(36).toFloat() * dp(36) || (!spring.running && animator?.isRunning != true)) {
        if (!contentSpring.running) contentSpring.snap(0f)
        morphOverride = contentSpring.values[0] / 1000f
        applyContentProgress()
        contentSpring.animateTo(1000f, response = 0.38f, dampingRatio = 0.88f,
            speed = prefs.animSpeed) { if (gen == morphGen) finishContentFade() }
        return
    }
    contentSpring.cancel(); morphOverride = null
    applyContentProgress()
}

internal fun IslandOverlay.startTicking() {
    handler.removeCallbacks(tickRunnable)
    handler.post(tickRunnable)
}

internal fun IslandOverlay.stopTicking() = handler.removeCallbacks(tickRunnable)

// ------------------------------------------------------------------ gestures

/** Finger-follow for swipe gestures (1.4.63, strong resistance
 *  1.4.65): heavily resisted offset toward the swipe, capped so the
 *  pill never leaves its anchor neighbourhood. Reduced motion: no
 *  follow, settle is instant. Perf (1.4.65): raw trackers in
 *  forward() and the pill GestureDetector both call this for the
 *  same MOVE (expanded / poni / ringing call), so an identical
 *  (dx, dy) repeat is dropped — one exp pair + one translation
 *  write per MOVE instead of two, and snap2 allocates nothing.
 *  Translation only: no layout, no window resize, no rebind. */
internal fun IslandOverlay.followDrag(main: Boolean, dx: Float, dy: Float) {
    if (reducedMotion()) return
    if (dragActive && main == lastDragMain && dx == lastDragDx && dy == lastDragDy) return
    dragActive = true
    lastDragMain = main; lastDragDx = dx; lastDragDy = dy
    val spring = if (main) mainDragSpring else sideDragSpring
    // 1.4.66: much stronger resistance + small asymmetric caps.
    // Landscape main = notch, flush with the top edge: up follow is
    // pinned at 0. Sidepill outward (to the camera edge) likewise.
    val g = com.mahdiwafy.capsule.core.GestureLogic
    val ox: Float; val oy: Float
    when {
        main && geo.landscape -> { // notch
            ox = g.dragOffset(dx, dp(g.NOTCH_CAP_SIDE_DP).toFloat())
            oy = g.clampNotchY(g.dragOffsetAsym(dy, dp(g.NOTCH_CAP_DOWN_DP).toFloat(), 0f))
        }
        main -> { // island
            ox = g.dragOffset(dx, dp(g.ISLAND_CAP_SIDE_DP).toFloat())
            oy = g.dragOffsetAsym(dy, dp(g.ISLAND_CAP_DOWN_DP).toFloat(), dp(g.ISLAND_CAP_UP_DP).toFloat())
        }
        else -> { // sidepill: along = dy, inward/outward = dx sign by edge
            val inwardCap = dp(g.SIDE_CAP_INWARD_DP).toFloat()
            ox = g.clampSideX(
                g.dragOffsetAsym(dx,
                    if (geo.camSideLeft) inwardCap else 0f,
                    if (geo.camSideLeft) 0f else inwardCap),
                geo.camSideLeft)
            oy = g.dragOffset(dy, dp(g.SIDE_CAP_ALONG_DP).toFloat())
        }
    }
    spring.snap2(ox, oy)
    if (main) { pillWrap.translationX = ox; pillWrap.translationY = oy }
    else { sideWrap.translationX = ox; sideWrap.translationY = oy }
}

/** Release: spring back to the anchor with one soft overshoot
 *  (GestureLogic settle params) — bouncing, never jiggle: the
 *  spring settles exactly at 0 and stops. */
internal fun IslandOverlay.settleDrag(main: Boolean) {
    if (!dragActive) return
    dragActive = false
    lastDragDx = Float.NaN; lastDragDy = Float.NaN
    val spring = if (main) mainDragSpring else sideDragSpring
    val wrap = if (main) pillWrap else sideWrap
    if (reducedMotion() || (wrap.translationX == 0f && wrap.translationY == 0f)) {
        spring.snap(0f, 0f); wrap.translationX = 0f; wrap.translationY = 0f; return
    }
    spring.animateTo(0f, 0f,
        response = com.mahdiwafy.capsule.core.GestureLogic.SETTLE_RESPONSE,
        dampingRatio = com.mahdiwafy.capsule.core.GestureLogic.SETTLE_DAMPING,
        speed = prefs.animSpeed)
}
