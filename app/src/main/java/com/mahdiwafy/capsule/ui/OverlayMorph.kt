package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.animation.doOnEnd
import androidx.core.view.isVisible
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Morph/animation: pill box layout, spring animateTo, content progress crossfade, ghost capture, side-pill progress. Per-frame hot path — no layout/allocation here. Extension functions on IslandOverlay, extracted mechanically — same code, no behavior change.
 */
internal fun IslandOverlay.expandedTopOffset(): Int {
    // Portrait (poni31): the expanded card's top edge stays exactly
    // where the compact pill's top edge was — no downward shift while
    // expanding. Poni28 grew in an offset so top margin == side
    // margins, but with the compact top only a few dp from the screen
    // edge the 8dp minimum margin visibly pushed the card down
    // mid-morph. Side margins still come from the poni28 formula.
    // Landscape poni keeps its float: notch at the edge, card 16dp
    // below it.
    // 1.4.6: expanded landscape opens IN the notch, flush with
    // the top edge (square top corners), not as a floating card
    // below it. Volume never reaches here in landscape (it stays
    // in the side island).
    if (geo.landscape) return 0
    // Horizontal volume pill (1.3.4): drop below the punch-hole so
    // the camera never cuts through the pill; the drop eases in with
    // The tools panel
    // needs no drop: its content already starts below the camera
    // (topPad = compactH + 6dp), so the vertical pill is clear.
    // 1.3.6: volume is the island growing around the camera, so it
    // never drops away from it (the 1.3.4 drop read as a detached
    // card under a separate camera dot).
    return 0
}

internal fun IslandOverlay.currentTopOffset(h: Int): Int =
    // The slim volume pill is only ~12dp taller than compact, so its
    // drop must complete within that growth or it would settle still
    // overlapping the camera; cards ease over a longer range.
    MorphLogic.topOffsetPx(h, geo.compactH, expandedTopOffset(),
        if (expandedId == IslandOverlay.VOLUME_ID) dp(8) else dp(48))

/** Top margin the morphing pill wants at height [h] (camera-centred
 *  when shorter than compact, expanded offset when taller). */
internal fun IslandOverlay.pillTopFor(h: Int): Int =
    (if (geo.landscape) 0 else max(0, (geo.compactH - h) / 2)) + currentTopOffset(h)

/** Lay out pill/pillWrap ONCE at the morph bounding box. Called from
 *  animateTo (target + slack) and again at morph end (exact target),
 *  never per frame. */
internal fun IslandOverlay.layoutPillBox(boxW: Int, boxH: Int, topMargin: Int) {
    if (boxW == pillBoxW && boxH == pillBoxH && topMargin == pillBoxTop) return
    pillBoxW = boxW; pillBoxH = boxH; pillBoxTop = topMargin
    (pillWrap.layoutParams as? FrameLayout.LayoutParams)?.apply {
        width = boxW; height = boxH; this.topMargin = topMargin
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
    }
    (pill.layoutParams as? FrameLayout.LayoutParams)?.apply { width = boxW; height = boxH }
    (pillShadow.layoutParams as? FrameLayout.LayoutParams)?.apply {
        width = boxW; height = boxH; this.topMargin = 0
    }
    pillWrap.requestLayout()
    appliedPillW = -1 // force clip/translation re-apply at the new box
}

/** Per-frame morph step (1.3.2): clip + outline + translation only.
 *  No layoutParams mutation, no requestLayout, no window update, no
 *  allocation — the box was laid out once in animateTo. */
internal fun IslandOverlay.applyPill(w: Int, h: Int, r: Float) {
    if (pillBoxW <= 0) layoutPillBox(w, h, pillTopFor(h))
    if (w == appliedPillW && h == appliedPillH && r == appliedPillR) return
    appliedPillW = w; appliedPillH = h; appliedPillR = r
    val topOffset = currentTopOffset(h)
    pill.translationY = (pillTopFor(h) - pillBoxTop).toFloat()
    val left = (pillBoxW - w) / 2
    morphRect.set(left, 0, left + w, h)
    pill.clipBounds = morphRect
    // Landscape main surface is always the notch: flush top,
    // square top corners, rounded bottom — compact, expanded
    // and preview alike (1.4.6).
    pillBg.setMorph(morphRect, MorphLogic.clampRadius(r, w, h),
        squareTop = geo.landscape)
    // clipToOutline caches the background outline; without this the clip
    // shape lags the spring radius and can slice the card's corners.
    pill.invalidateOutline()
    pill.invalidate()
    // Privacy dot sits at the morph edge, not the box edge.
    privacyDot.translationX = -(pillBoxW - w) / 2f + privacyOffsetX
    // Queue circles ride beside the morphing pill edge (1.4.0);
    // the pill centre itself is fixed on the camera.
    if (bubbleW > 0) applyBubblePositions()
    if (callLeftActive || callLeftProg > 0f) applyCallLeft()
    pill.pivotX = pillBoxW / 2f
    pill.pivotY = h / 2f
}

/**
 * Morph the pill to a new size. Normally a real spring (mass-stiffness-damping,
 * integrated per frame): expand is fast and front-loaded with only a
 * whisper of overshoot (ζ≈0.86, response≈0.34s since 1.3.1 — 0.42s
 * felt sluggish), collapse a touch more damped (ζ≈0.92, ≈0.28s).
 * Retargeting mid-flight keeps position and velocity, so reversing
 * feels fluid. Reduced motion falls back to a short decelerate resize.
 */
internal fun IslandOverlay.animateTo(w: Int, h: Int, r: Float, onEnd: (() -> Unit)? = null) {
    // 1.4.7 jiggle fix, same as animateSide: a retarget to the
    // size already being morphed to (periodic progress/chrono
    // re-posts re-render with the same target) must not resize
    // the layout box/window again or restart the spring — that
    // repeated box resize is what made the island shift around
    // before settling. Swap in the end callback only.
    if (MorphLogic.isSameMorphTarget(spring.running || animator?.isRunning == true,
            springTargetW, springTargetH, w, h)) {
        if (onEnd != null) morphOnEnd = onEnd
        return
    }
    springTargetW = w; springTargetH = h; morphOnEnd = onEnd
    if (reducedMotion()) {
        spring.cancel(zeroVelocity = true)
        animator?.cancel()
        val fw = curW; val fh = curH; val fr = curR
        if (fw == w && fh == h) {
            layoutPillBox(w, h, pillTopFor(h))
            applyPill(w, h, r); curR = r; setWindow(w, h)
            if (!pendingGhost) finishContentFade()
            morphOnEnd?.invoke(); morphOnEnd = null; return
        }
        val gen = ++morphAnimatorGen
        // Window + layout box once (target + slack); frames only clip.
        layoutPillBox(max(fw, w) + dp(24), max(fh, h) + dp(24),
            minOf(pillTopFor(fh), pillTopFor(h)))
        setWindow(max(fw, w) + dp(24), max(fh, h) + dp(24))
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (320 / prefs.animSpeed).roundToInt().toLong()
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                curW = (fw + (w - fw) * t).roundToInt().coerceAtLeast(1)
                curH = (fh + (h - fh) * t).roundToInt().coerceAtLeast(1)
                curR = fr + (r - fr) * t
                applyPill(curW, curH, curR)
                applyContentProgress()
            }
            doOnEnd {
                if (gen != morphAnimatorGen) return@doOnEnd
                curW = w; curH = h; curR = r
                layoutPillBox(w, h, pillTopFor(h))
                applyPill(w, h, r); setWindow(w, h); morphOnEnd?.invoke(); morphOnEnd = null
            }
            start()
        }
        return
    }
    animator?.cancel(); morphAnimatorGen++
    if (!spring.running && curW == w && curH == h) {
        curR = r; spring.snap(w.toFloat(), h.toFloat(), r)
        layoutPillBox(w, h, pillTopFor(h))
        applyPill(w, h, r); setWindow(w, h)
        if (!pendingGhost) finishContentFade()
        morphOnEnd?.invoke(); morphOnEnd = null; return
    }
    // 1.3.2: window + layout box set ONCE here (target + overshoot
    // slack); the spring frames only move clip/outline/translation.
    // At settle both shrink back to the exact target, once.
    layoutPillBox(max(curW, w) + dp(36), max(curH, h) + dp(36),
        minOf(pillTopFor(curH), pillTopFor(h)))
    setWindow(max(curW, w) + dp(36), max(curH, h) + dp(36))
    val expanding = w.toLong() * h >= curW.toLong() * curH
    springTargetW = w; springTargetH = h
    springStartDist = max(1f, kotlin.math.hypot((w - curW).toFloat(), (h - curH).toFloat()))
    val (resp, zeta) = MorphLogic.morphSpring(expanding)
    spring.animateTo(
        w.toFloat(), h.toFloat(), r,
        response = resp,
        dampingRatio = zeta,
        speed = prefs.animSpeed,
    ) {
        layoutPillBox(w, h, pillTopFor(h))
        applyPill(w, h, r)
        setWindow(w, h)
        if (!contentSpring.running) finishContentFade()
        morphOnEnd?.invoke(); morphOnEnd = null
    }
}

/** Lock a content host to its FINAL size so text never reflows mid-morph;
 *  the pill (clipToOutline) reveals it as the spring grows/shrinks. */
internal fun IslandOverlay.lockHost(host: View, w: Int, h: Int) {
    val lp = host.layoutParams as FrameLayout.LayoutParams
    if (lp.width != w || lp.height != h) { lp.width = w; lp.height = h; host.layoutParams = lp }
}

internal fun IslandOverlay.smooth(a: Float, b: Float, t: Float): Float {
    val x = ((t - a) / (b - a)).coerceIn(0f, 1f); return x * x * (3f - 2f * x)
}

/**
 * poni25: incoming AND outgoing content ride the pill spring's own progress
 * (geometric projection of spring position from->to, so overshoot and
 * mid-flight reversal move content exactly with size/radius). Overlapping
 * alpha curves: never an empty black frame. Shared elements (avatar,
 * title/name, Answer pill) FLIP from their outgoing rect to the incoming
 * rect on the same progress, so nothing teleports.
 */
internal fun IslandOverlay.applyContentProgress() {
    val v = fadeView ?: return
    val dw = (morphToW - morphFromW).toFloat(); val dh = (morphToH - morphFromH).toFloat()
    val denom = dw * dw + dh * dh
    val t = morphOverride
        ?: if (denom < 1f) 1f else (((curW - morphFromW) * dw + (curH - morphFromH) * dh) / denom)
    val tc = max(t.coerceIn(0f, 1f), lastMorphT).also { lastMorphT = it }
    // Halo rides the same morph progress: in as the activity appears,
    // out as it retracts to the idle dot / hidden.
    pillShadow.setStrength(shadowFrom + (shadowTo - shadowFrom) * smooth(0f, 0.85f, tc))
    if (retracting || fadeOutOnly) {
        // Gone well before the pill is small enough to clip it into
        // partial letters at the edge.
        v.alpha = 1f - smooth(0.05f, 0.55f, tc)
        val s = 1f - 0.04f * tc; v.scaleX = s; v.scaleY = s
        v.translationY = -tc * dp(6).toFloat()
        // 1.3.7: privacy dot alpha never rides the morph (blink).
        if (privacyDot.isVisible) privacyDot.alpha = 1f
        return
    }
    val expanding = morphToH >= morphFromH
    // Overlapping curves with a floor: at no point are both layers near
    // transparent, so there is never a blank black frame.
    // 1.3.6: incoming content fades in late (its final-size text
    // was clipped by the still-small pill and read as cut-off
    // letters); the outgoing layer holds until then, so there is
    // never an empty black frame either.
    v.alpha = if (morphOut == null) 0.35f + 0.65f * smooth(0.25f, 0.85f, tc)
              else smooth(0.38f, 0.88f, tc)
    val scale = (if (expanding) 0.94f else 0.97f) + (if (expanding) 0.06f else 0.03f) * tc
    v.scaleX = scale; v.scaleY = scale
    v.translationY = (1f - tc) * dp(if (expanding) 7 else -4).toFloat()
    morphOut?.let { o ->
        // Answer pill lives in outgoing compact: hold it a little longer so
        // the green pill reads as morphing into the big button, not vanishing.
        o.alpha = 1f - smooth(0.30f, 0.80f, tc)
        val os = 1f - 0.035f * tc; o.scaleX = os; o.scaleY = os
        o.translationY = MorphLogic.outgoingDy(expanding, tc, dp(5).toFloat())
    }
    for (f in flips) {
        val k = 1f - tc
        f.view.translationX = f.dx * k; f.view.translationY = f.dy * k
        f.view.scaleX = 1f + (f.sx - 1f) * k; f.view.scaleY = 1f + (f.sy - 1f) * k
    }
    declineView?.let { d ->
        d.alpha = smooth(0.32f, 0.88f, tc)
        d.translationX = (1f - tc) * dp(22).toFloat()
    }
    if (privacyDot.isVisible) privacyDot.alpha = 1f
}

internal fun IslandOverlay.resetMorphView(v: View?) {
    v ?: return
    v.animate().cancel(); v.alpha = 1f; v.scaleX = 1f; v.scaleY = 1f
    v.translationX = 0f; v.translationY = 0f
}

internal fun IslandOverlay.finishContentFade() {
    contentSpring.cancel(); morphOverride = null; retracting = false
    val wasFadeOutOnly = fadeOutOnly; fadeOutOnly = false
    pillShadow.setStrength(shadowTo)
    pendingGhost = false; lastMorphT = 0f
    resetMorphView(fadeView)
    morphOut?.takeIf { it !== fadeView }?.let { resetMorphView(it); it.isVisible = false }
    // Single-representation invariant: exactly one host may stay visible
    // (the incoming one), whatever path the morph took — interrupt,
    // retarget, re-post while expanded, retract. poni27 only hid
    // morphOut, so a snapshotted live compact host stayed on screen.
    // Plain idle keeps NOTHING: compactRow still holds the last
    // activity's views, and resurrecting it here leaked clipped
    // content ("●nc") inside the idle pill. Only the info pill
    // (which rebinds compactRow itself) keeps it.
    val keep = if (wasFadeOutOnly) null else fadeView ?: when (mode) {
        IslandOverlay.Mode.EXPANDED -> expandedHost
        IslandOverlay.Mode.COMPACT -> compactRow
        IslandOverlay.Mode.IDLE -> if (prefs.idleStyle == com.mahdiwafy.capsule.core.IdleInfo.Style.INFO && !prefs.calibrate) compactRow else null
        IslandOverlay.Mode.HIDDEN -> null
    }
    for (host in listOf(compactRow, expandedHost)) {
        if (host !== keep || (mode == IslandOverlay.Mode.EXPANDED && host === compactRow) ||
            (mode == IslandOverlay.Mode.COMPACT && host === expandedHost)) {
            resetMorphView(host); host.isVisible = false
        }
    }
    keep?.let { if (mode != IslandOverlay.Mode.HIDDEN) it.isVisible = true }
    if (ghost.isVisible) { ghost.isVisible = false; resetMorphView(ghost) }
    ghost.setImageBitmap(null); ghostBitmap?.recycle(); ghostBitmap = null
    for (f in flips) resetMorphView(f.view)
    declineView?.let { resetMorphView(it) }
    privacyDot.alpha = 1f
    fadeView = null; morphOut = null; flips = emptyList(); declineView = null
}

/** Snapshot the currently shown content (host + any outgoing layer still
 *  crossfading) into the ghost, sized like the host, top-centre aligned. */
internal fun IslandOverlay.captureGhost(host: View): View? {
    if (!host.isVisible || host.width <= 0 || host.height <= 0) return null
    val layers = listOfNotNull(
        morphOut?.takeIf { it.isVisible && it !== host && it !== ghost && it.width > 0 },
        ghost.takeIf { it.isVisible && ghostBitmap != null },
        host,
    )
    val w = layers.maxOf { it.width }; val h = layers.maxOf { it.height }
    if (w <= 0 || h <= 0) return null
    // A host rebound moments ago may not be laid out yet; drawing it then
    // yields a transparent bitmap and a blank crossfade. Lay it out at its
    // locked size first (same bounds it already occupies in the pill).
    if (host.width > 0 && host.height > 0) {
        host.measure(View.MeasureSpec.makeMeasureSpec(host.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(host.height, View.MeasureSpec.EXACTLY))
        host.layout(host.left, host.top, host.left + host.width, host.top + host.height)
    }
    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    for (layer in layers) {
        val dx = (w - layer.width) / 2f
        val save = canvas.saveLayerAlpha(dx, 0f, dx + layer.width, layer.height.toFloat(),
            (layer.alpha * 255).roundToInt().coerceIn(0, 255))
        canvas.translate(dx, 0f)
        if (layer === ghost) ghostBitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        else layer.draw(canvas)
        canvas.restoreToCount(save)
    }
    // Never crossfade from a blank snapshot.
    var anyInk = false
    var sy = 0
    while (sy < h && !anyInk) {
        var sx = 0
        while (sx < w) { if (android.graphics.Color.alpha(bmp.getPixel(sx, sy)) > 8) { anyInk = true; break }; sx += 7 }
        sy += 7
    }
    if (!anyInk) { bmp.recycle(); return null }
    pendingGhost = true
    ghost.setImageBitmap(bmp)
    ghostBitmap?.takeIf { it !== bmp }?.recycle()
    ghostBitmap = bmp
    ghost.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
    ghost.alpha = 1f; ghost.scaleX = 1f; ghost.scaleY = 1f
    ghost.translationX = 0f; ghost.translationY = 0f
    ghost.isVisible = true
    return ghost
}

internal fun IslandOverlay.tagged(root: View, out: MutableMap<String, View>) {
    (root.tag as? String)?.takeIf { it.startsWith("morph-") }?.let { if (it !in out) out[it] = root }
    if (root is ViewGroup) for (i in 0 until root.childCount) tagged(root.getChildAt(i), out)
}

internal fun IslandOverlay.rectOnScreen(v: View): FloatArray {
    val loc = IntArray(2); v.getLocationOnScreen(loc)
    return floatArrayOf(loc[0].toFloat(), loc[1].toFloat(), v.width.toFloat(), v.height.toFloat())
}

/** Side (landscape camera) pill content fades with its spring.
 *  1.4.30: exactly one content layer, no bitmap ghost and no
 *  scale — the ghost crossfade showed outgoing + incoming
 *  rotated text at once (duplicate/stretch), and scaleY<1
 *  squeezed the vertical text during every morph. */
internal fun IslandOverlay.applySideProgress() {
    // 1.4.32: progress projected over both axes like portrait
    // (length-only jumped for a long compact pill entering
    // volume, whose length barely changes).
    val rawT = sideMorphOverride
        ?: MorphLogic.sideMorphT(sideCurWF, sideCurHF, sideFromW, sideFromH,
            sideTargetW, sideTargetH)
    val t = max(rawT, lastSideT).also { lastSideT = it }
    if (sideRetracting) {
        // Fade whichever host is showing (activity, or volume
        // timing out with nothing ongoing — 1.4.32).
        // 1.4.56: fade late — alpha used to hit 0 at t=0.72
        // while the pill was still large, leaving a shrinking
        // empty black tail. Content now rides the shrink and
        // only leaves as the pill reaches the idle hole size.
        val a = 1f - smooth(0.45f, 0.98f, t)
        sideCol.alpha = a; sideCol.scaleX = 1f; sideCol.scaleY = 1f
        sideVolumeBox?.let { it.alpha = a; it.scaleX = 1f; it.scaleY = 1f }
        return
    }
    // 1.4.56: same-activity retarget keeps alpha 1 (no dip);
    // alpha is only for appearance / swap / volume.
    val alpha = MorphLogic.sideContentAlpha(t, sideSwapFade,
        sameActivity = sideNoDip && !sideVolumeTransition)
    // Incoming host: whichever of sideCol / volume box is not
    // the outgoing one. Outgoing fades on portrait's outgoing
    // curve, live at its own size/axis — no bitmap, no
    // duplicate, and no one-frame vanish (1.4.32).
    val incoming: View? = if (expandedId == IslandOverlay.VOLUME_ID) sideVolumeBox else sideCol
    val outgoing = sideOutgoing
    // Volume transition rides portrait's incoming curve
    // rotated: scale 0.94 -> 1 about the camera edge and a
    // 7dp inward offset settling to 0 (portrait: pivot top,
    // translateY +7 -> 0). Plain activity morphs keep the
    // 1.4.30 no-scale rule for rotated text.
    val scale = if (sideVolumeTransition) 0.94f + 0.06f * t else 1f
    val inward = if (sideVolumeTransition)
        (1f - t) * dp(7).toFloat() * (if (geo.camSideLeft) 1f else -1f) else 0f
    for (host in listOfNotNull(sideCol, sideVolumeBox)) {
        when (host) {
            outgoing -> {
                host.alpha = MorphLogic.sideOutgoingAlpha(t)
                host.scaleX = 1f; host.scaleY = 1f
            }
            incoming -> {
                host.alpha = alpha
                host.scaleX = scale; host.scaleY = scale
                if (sideVolumeTransition) {
                    host.pivotX = if (geo.camSideLeft) 0f
                        else (host.layoutParams?.width?.takeIf { it > 0 } ?: host.width).toFloat()
                    // 1.4.33: final layout height, not host.height —
                    // before the first layout pass height is the old
                    // (or zero) size, so the scale pivot jumped when
                    // layout landed mid-morph. Portrait pivots on
                    // layoutParams the same way.
                    host.pivotY = (host.layoutParams?.height?.takeIf { it > 0 }
                        ?: host.height) / 2f
                    host.translationX = sideContentDxPx + inward
                }
            }
            else -> { host.alpha = alpha; host.scaleX = 1f; host.scaleY = 1f }
        }
    }
}

/** Mark a same-size content swap: incoming content fades in
 *  alone (1.4.30). No snapshot is taken — the old bitmap ghost
 *  is exactly the duplicate Wafy reported. */
internal fun IslandOverlay.captureSideGhost() {
    lastSideT = 0f
    sideSwapFade = true
    sideGhost.isVisible = false
    sideGhost.setImageBitmap(null); sideGhostBitmap?.recycle(); sideGhostBitmap = null
}

internal fun IslandOverlay.finishSideFade() {
    sideContentSpring.cancel(); sideMorphOverride = null; lastSideT = 0f
    sideSwapFade = false
    // 1.4.32: outgoing host leaves now (settle / interrupt),
    // incoming resets to identity. Callers that immediately
    // start a new swap re-show what they need.
    sideOutgoing?.let { it.isVisible = false }
    sideOutgoing = null; sideVolumeTransition = false
    // 1.4.57: end-tracking ends with the morph (dy is 0 at
    // settle; clear anyway so an interrupted morph cannot
    // leave content offset in the next appearance).
    sideEndTrack = false
    sideTop.getChildAt(0)?.translationY = 0f
    sideBottom.getChildAt(0)?.translationY = 0f
    sideCol.alpha = 1f; sideCol.scaleX = 1f; sideCol.scaleY = 1f
    sideVolumeBox?.let { it.alpha = 1f; it.scaleX = 1f; it.scaleY = 1f }
    sideGhost.isVisible = false; sideGhost.alpha = 1f
    sideGhost.setImageBitmap(null); sideGhostBitmap?.recycle(); sideGhostBitmap = null
}
