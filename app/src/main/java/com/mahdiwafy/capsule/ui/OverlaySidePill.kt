package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import com.mahdiwafy.capsule.core.Haptics
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.animation.doOnEnd
import androidx.core.view.isVisible
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind
import com.mahdiwafy.capsule.core.Prefs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Landscape sidepill (ongoing at the side camera): render, morph, bubble, swap. Extension functions on IslandOverlay, extracted mechanically from IslandOverlay.kt — same code, no behavior change. State lives in IslandOverlay fields (internal).
 */
/** The small vertical pill at the landscape side camera, for the ongoing activity. */
internal fun IslandOverlay.renderSide() {
    if (!sideAttached) return
    // 1.3.8: landscape Dynamic Island volume lives IN the sidepill
    // at the camera (vertical sliders), not a poni card over it.
    // Compact AND expanded all-streams live here at the
    // physical camera, strip included (Wafy 2026-12-26 10:36:
    // 1.4.40 wrongly moved the strip to the notch). Expanded
    // is the portrait expanded card rotated: strip column at
    // the camera edge, one column per stream inward.
    if (geo.landscape && expandedId == IslandOverlay.VOLUME_ID) {
        val call = callActive()
        val sig = "volume|$call|${geo.camSideLeft}|$volumeExpanded"
        if (sig == sideSig) return
        sideSig = sig
        // 1.4.30: entering volume is a content swap like any
        // other — kill any leftover swap fade/ghost first, and
        // if activity content was showing, fade volume in alone
        // instead of snapping it over the morph.
        val wasWrapVisible = sideWrap.visibility == View.VISIBLE
        val wasShowingContent = wasWrapVisible && sideCol.isVisible
        finishSideFade()
        if (wasShowingContent) captureSideGhost()
        sideWrap.animate().cancel(); sideWrap.alpha = 1f
        sideWrap.visibility = View.VISIBLE
        // 1.4.32: outgoing activity content stays live and
        // fades out on portrait's outgoing curve while volume
        // fades in (it used to vanish in one frame, leaving a
        // black pill — half the ghost). It keeps its own final
        // size and compact axis; finishSideFade hides it.
        sideOutgoing = if (wasShowingContent) sideCol else null
        sideVolumeTransition = true
        sideCol.isVisible = wasShowingContent
        sideGhost.isVisible = false; sideBadge.isVisible = false
        sideQueueNext = null; bindSideBubble()
        // 1.4.31 (Wafy: landscape volume = portrait volume
        // rotated, consistency — no landscape design of its
        // own): portrait card is 264dp long x camera-strip +
        // 38/70dp thick; landscape is that pair swapped. The
        // old landscape-only 54x196dp (102dp in a call) was far
        // thicker than the compact sidepill and far shorter
        // than portrait, so it read as a separate big pill
        // appearing beside the camera instead of the sidepill
        // itself growing.
        val camStrip = geo.compactH - dp(4) +
            dp(com.mahdiwafy.capsule.core.VolumeLogic.STRIP_EXTRA_DP)
        val (w, h) = com.mahdiwafy.capsule.core.PillGeometryLogic
            .volumeSizePx(
                minOf(dp(com.mahdiwafy.capsule.core.VolumeLogic.LENGTH_DP), geo.screenH - dp(24)),
                // 1.4.43: same strip+row growth as portrait (40dp rows,
                // fatter 13dp bar, strip +10dp) — grows inward by the same
                // 4/8dp portrait grows downward.
                camStrip + dp(com.mahdiwafy.capsule.core.VolumeLogic.ROW_DP) *
                    (if (volumeExpanded)
                        com.mahdiwafy.capsule.core.VolumeLogic.expandedStreams(
                            call, assistantStreamAvailable()).size
                    else if (call) 2 else 1) +
                    dp(com.mahdiwafy.capsule.core.VolumeLogic.BOTTOM_PAD_DP),
                landscape = true)
        val box = sideVolumeBox(call, camStrip, geo.camSideLeft)
        if (box.parent !== sidePill) {
            box.detachFromParent()
            sidePill.addView(box, FrameLayout.LayoutParams(w, h, Gravity.CENTER))
        }
        // 1.4.30: lock the volume box to the FINAL pill size,
        // centred in the morph slack box like sideCol. It was
        // MATCH_PARENT, so during the morph it stretched to
        // target+slack and jumped back at settle — shake-volume
        // ghost/stretch even with no pill showing before.
        (box.layoutParams as FrameLayout.LayoutParams).apply {
            width = MorphLogic.sideContentHostPx(w, dp(36))
            height = MorphLogic.sideContentHostPx(h, dp(36))
            gravity = Gravity.CENTER
        }
        box.requestLayout()
        box.isVisible = true
        val sideStreams = if (volumeExpanded)
            com.mahdiwafy.capsule.core.VolumeLogic.expandedStreams(
                call, assistantStreamAvailable())
        else com.mahdiwafy.capsule.core.VolumeLogic.streamsFor(call)
        for (stream in sideStreams)
            sideExpandedVolumeController(stream).refreshFromSystem()
        syncVolumeStrip()
        // Fill follows hardware buttons by redraw only — never a
        // re-render/morph of the sidepill (1.4.8 jiggle).
        sideTickers.clear()
        for (stream in sideStreams) {
            val c = sideExpandedVolumeController(stream)
            sideTickers += { c.syncFromSystem() }
        }
        sideTickers += { syncVolumeStrip() }
        startTicking()
        sideBg.setColor(Color.BLACK)
        sideBg.setStroke(if (prefs.hairlineOutline) dp(1f) else 0,
            if (prefs.hairlineOutline) 0x33FFFFFF else Color.TRANSPARENT)
        // Incoming alpha starts on the fade curve NOW, before
        // the first drawn frame (1.4.32): finishSideFade reset
        // it to 1, so volume content flashed at full opacity
        // clipped inside the still-compact pill, then dropped
        // to the curve — a one-frame ghost slice of icon/track.
        box.alpha = MorphLogic.sideContentAlpha(0f, sideSwapFade)
        // Returning from a faded-out sidepill: grow back out
        // of the hole pill instead of popping in full-size.
        if (!wasWrapVisible) {
            sideCurW = 0; sideCurH = 0; sideCurWF = 0f; sideCurHF = 0f
        }
        lockSide(w, h)
        animateSide(w, h, radiusPx = dp(com.mahdiwafy.capsule.core.VolumeLogic.RADIUS_DP).toFloat())
        return
    }
    val wasVolume = sideVolumeBox?.isVisible == true
    // 1.4.32: leaving volume, the volume box stays live as the
    // outgoing host and fades out while the activity fades in
    // (hidden below if nothing shows / suppressed). It used to
    // vanish in one frame.
    if (!wasVolume) sideVolumeBox?.isVisible = false
    sideCol.isVisible = true
    // 1.4.29: while an ongoing item is expanded in the notch,
    // do NOT promote the next ongoing item into the sidepill.
    // That promotion (1.4.8) rebound the sidepill to another
    // activity — video: music expanded in the notch while the
    // sidepill stretched into a long hotspot pill with vertical
    // text, then swapped back with a ghost on collapse, looking
    // like the sidepill itself morph-expanding. Instead the
    // sidepill fades out untouched and returns compact.
    val expandedActivity = expandedId?.let { IslandRepository.get(it) }
    val suppressed = geo.landscape &&
        com.mahdiwafy.capsule.core.CallPeekLogic.sidepillSuppressedWhileExpanded(
            expandedActivity?.kind, expandedActivity?.incoming == true)
    val a = if (suppressed) null else sidePrimary?.takeIf { expandedId != it.id }
        ?: sideStack.all.firstOrNull {
            it.id != expandedId &&
            com.mahdiwafy.capsule.core.CallPeekLogic.inIslandQueue(it.kind, it.incoming) }
    // 1.4.6: an active call stays on this island even while a
    // notification shows in the notch (the surfaces coexist);
    // it only leaves while its own expanded form is open in the
    // notch, and returns on collapse.
    val show = geo.landscape && a != null && expandedId != a.id &&
        com.mahdiwafy.capsule.core.CallPeekLogic.inIslandQueue(a.kind, a.incoming) &&
        !(hiddenByEnvironment() && a.kind != Kind.CALL)
    val privacySide = com.mahdiwafy.capsule.core.PrivacyDotLogic.visible(
        prefs.fPrivacyDots, IslandRepository.cameraInUse.value, IslandRepository.micInUse.value)
    val sig = if (show) sigOf(a) + "|" + geo.camSideLeft + "|" + sideStack.count +
        "|" + privacySide + "|" + IslandRepository.cameraInUse.value +
        "|" + prefs.cameraMarginDp + "|" + prefs.endMarginDp else "hidden"
    // 1.4.7 jiggle fix: an unchanged signature returns here even
    // for chrono activities. Before, chronoBase != 0 bypassed
    // this check, so EVERY refresh (media/progress/reconcile
    // re-posts) rebound the sidepill and re-ran animateSide,
    // resizing its window/box and resetting its morph progress
    // — the island visibly adjusted/shifted over and over. The
    // chrono text itself stays current via sideTickers.
    if (sig == sideSig) return
    sideSig = sig
    if (!show || a == null) {
        // 1.4.32: volume timing out with nothing ongoing
        // shrinks back into the hole AS volume. Before, the
        // box hid in one frame and sideCol (stale activity
        // content) was set visible at the top of renderSide,
        // so the shrink showed the old activity ghosting
        // inside a still-thick pill, then it vanished.
        if (wasVolume) {
            sideCol.isVisible = false
            sideOutgoing = sideVolumeBox; sideVolumeTransition = true
            lastSideT = 0f
        } else {
            sideVolumeBox?.isVisible = false
            sideOutgoing = null; sideVolumeTransition = false
        }
        sideTickers.clear()
        sidePrivacyDot.isVisible = false
        sideQueueNext = null; bindSideBubble()
        if (suppressed) {
            // Fade out in place: no resize, no rebind, no ghost.
            // Keep sideCurW/H and lastSideShownId so collapse
            // restores the same compact pill without a swap.
            sideAnimator?.cancel(); sideSpring.cancel(zeroVelocity = true)
            sideContentSpring.cancel(); sideMorphOverride = null
            sideRetracting = false; finishSideFade()
            if (sideWrap.visibility == View.VISIBLE && sideWrap.alpha > 0f) {
                sideWrap.animate().cancel()
                sideWrap.animate().alpha(0f)
                    .setDuration((140 / prefs.animSpeed).roundToInt().toLong())
                    .withEndAction {
                        if (sideSig == "hidden") {
                            sideWrap.visibility = View.INVISIBLE
                            setSideWindow(1, 1)
                        }
                    }.start()
            } else {
                sideWrap.visibility = View.INVISIBLE
                setSideWindow(1, 1)
            }
            return
        }
        sideWrap.animate().cancel(); sideWrap.alpha = 1f
        lastSideShownId = null
        if (!reducedMotion() && sideWrap.visibility == View.VISIBLE &&
            (sideCurH > geo.idleH + dp(4) || sideCurW > geo.idleW + dp(4))) {
            // Shrink back into the camera-only idle pill (1.4.35:
            // hole-sized, on the compact axis) with the content
            // fading on the same spring, instead of stopping at
            // compact thickness x hole+8dp and vanishing — the
            // closing pop Wafy still saw. Portrait collapses to
            // the same hole-sized idle pill.
            sideRetracting = true
            sideContentSpring.cancel(); sideMorphOverride = null
            animateSide(geo.idleW, geo.idleH) {
                if (sidePrimary == null || !geo.landscape || expandedId == sidePrimary?.id) {
                    sideWrap.visibility = View.INVISIBLE
                    sideCurH = 0; sideCurW = 0; sideCurHF = 0f; sideCurWF = 0f; setSideWindow(1, 1)
                }
                sideRetracting = false; finishSideFade()
            }
            applySideProgress()
        } else {
            sideAnimator?.cancel(); sideSpring.cancel(zeroVelocity = true)
            sideRetracting = false; finishSideFade()
            sideWrap.visibility = View.INVISIBLE
            sideCurH = 0; sideCurW = 0; sideCurHF = 0f; sideCurWF = 0f
            setSideWindow(1, 1)
        }
        return
    }
    sideRetracting = false
    // 1.4.32: volume -> activity crossfade (see volume entry).
    sideOutgoing = if (wasVolume) sideVolumeBox else null
    sideVolumeTransition = wasVolume
    if (wasVolume) captureSideGhost()
    // Same-size swap (queue switch): snapshot before rebinding in place.
    if (((lastSideShownId != null && lastSideShownId != a.id) || wasVolume) &&
        sideWrap.visibility == View.VISIBLE && sideCol.width > 0) captureSideGhost()
    val returningFromSuppressed = sideWrap.alpha < 1f
    lastSideShownId = a.id
    sideWrap.visibility = View.VISIBLE
    sideWrap.animate().cancel()
    if (returningFromSuppressed) {
        sideWrap.alpha = 0f
        sideWrap.animate().alpha(1f)
            .setDuration((160 / prefs.animSpeed).roundToInt().toLong()).start()
    } else sideWrap.alpha = 1f
    sidePill.contentDescription = "${a.title}. ${a.text ?: ""}" +
        if (sideQueueNext != null) ". Swipe toward the small circle to switch" else ""
    sideBadge.isVisible = false // queue circle replaces the +N badge
    // Single privacy dot, at the camera: sidepill wins over poni.
    sidePrivacyDot.background = circle(com.mahdiwafy.capsule.core.PrivacyDotLogic.color(IslandRepository.cameraInUse.value))
    sidePrivacyDot.translationY = com.mahdiwafy.capsule.core.PrivacyDotLogic.sideOffsetYPx(
        geo.camD, dp(prefs.privacyDotSizeDp),
        dp(com.mahdiwafy.capsule.core.PrivacyDotLogic.GAP_DP), geo.camSideLeft)
    sidePrivacyDot.alpha = 1f
    sidePrivacyDot.isVisible = false // 1.3.8 anchored dot window
    // Second ongoing activity: small circle beyond one end of the pill.
    // During a call nothing queues beside it (call is priority number one).
    sideQueueNext = sideStack.all.firstOrNull {
        it.id != a.id && it.id != expandedId &&
        com.mahdiwafy.capsule.core.CallPeekLogic.inIslandQueue(it.kind, it.incoming) }
    bindSideBubble()
    (sideGap.layoutParams as LinearLayout.LayoutParams).height = geo.camD // exactly the hole: host edge == hole edge (camera-margin minimum)
    sideTickers.clear()
    // 1.4.17 leading/trailing standard: logo (portrait-left) goes to
    // the end portrait-left rotates to — BOTTOM camera-left, TOP
    // camera-right; label/timer to the opposite end. Before the logo
    // was always on top (the trailing end camera-left).
    val leadingHost = if (geo.camSideLeft) sideBottom else sideTop
    val trailingHost = if (geo.camSideLeft) sideTop else sideBottom
    // Chrono digit bearing re-compensation toward the trailing
    // outer end (1.4.25): up when camera-left (trailing on top),
    // down when camera-right.
    binder.trailingChronoInkAdjust = { tv, delta ->
        tv.translationY = (if (geo.camSideLeft) -delta else delta).toFloat() }
    bindingSide = true
    try {
        binder.bindCompact(a, leadingHost, trailingHost, (geo.compactH * 0.74f).roundToInt()) // same content scale as island (1.4.21)
    } finally { bindingSide = false }
    sideBg.setColor(Color.BLACK)
    sideBg.setStroke(if (prefs.hairlineOutline) dp(1f) else 0,
        if (prefs.hairlineOutline) 0x33FFFFFF else Color.TRANSPARENT)
    val w = geo.compactH // 1.4.21: sidepill width = island thickness (compact height)
    // A real Capsule pill, rotated: fully rounded on every corner and
    // floating around the camera hole — not a notch flush with the side edge.
    // (The top-edge poni stays flush; that one is only for notifications.)
    // 1.3.4: length is only what the camera + content need. The hole
    // sits in the middle (gap = camD + 6dp), icon in the slot above
    // it, timer/text in the slot below; the old fixed 140/180/160dp
    // (poni21) left long empty ends around a small icon and timer.
    // 1.4.24: ACTUAL content extents, same as portrait needs —
    // the old per-kind estimate (24-42dp scaled) sized the
    // sidepill differently from the island for the same
    // activity, and with end alignment a different length means
    // a different visual camera margin at the same slider.
    // Trailing text extent is its glyph width (capped like
    // portrait), NOT its MATCH_PARENT layout width (= pill
    // thickness), which truncated/measured it wrong sideways.
    val contentSize = (geo.compactH * 0.74f).roundToInt()
    val trailingChild = trailingHost.getChildAt(0)
    val trailingExtent = when (trailingChild) {
        is TextView -> minOf(
            trailingChild.paint.measureText(trailingChild.text.toString())
                .roundToInt() + 1, dp(120))
        else -> trailingChild?.layoutParams?.width?.takeIf { it > 0 }
            ?: contentSize
    }
    val contentEach = maxOf(contentSize, trailingExtent)
    // 1.4.16: length is content-sized between the user's
    // minimum/maximum length bounds, like the portrait pill
    // width and the notch width — the sidepill was the one
    // surface the 1.4.15 landscape = portrait pass missed.
    // Screen/queue-circle cap always wins: reserve the queue
    // circle's room beyond one end even when no second item is
    // queued, so the pill never resizes just because a circle
    // appeared. Dragging a length slider previews that exact
    // length on the real sidepill (cap still applies).
    val lengthCap = (geo.screenH - dp(16) - (geo.compactH + dp(8))) // reserve ongoing circle = thickness
        .coerceAtLeast(dp(60))
    val exactLength = if (isPreviewId(a.id))
        com.mahdiwafy.capsule.core.CustomizePreviewLogic.exactSideLengthPx(
            previewFocus, dp(prefs.pillMinWidthDp), dp(prefs.pillMaxWidthDp))
    else null
    // One length formula with portrait (1.4.24): same natural
    // length, same 4dp quantize, same shared min/max clamp.
    val h = exactLength?.coerceIn(1, lengthCap)
        ?: com.mahdiwafy.capsule.core.PillGeometryLogic.pillLengthPx(
            dp(prefs.pillMinWidthDp), dp(prefs.pillMaxWidthDp), lengthCap,
            com.mahdiwafy.capsule.core.PillGeometryLogic.naturalLengthPx(
                geo.camD, dp(prefs.cameraMarginDp), contentEach,
                dp(prefs.endMarginDp)),
            dp(4))
    // End-aligned content (1.4.22, Wafy Word analogy: rata
    // ujung, not rata tengah): logo aligns to the leading end,
    // label to the trailing end, empty space around the camera
    // in the middle; camera margin is the minimum distance
    // from the hole edge, kept by the natural length and, in a
    // short host, by shrinking the end pad before the margin.
    // Logo never rotates (upright like portrait); trailing
    // text/equaliser rotates along the pill.
    val hostH = ((h - geo.camD) / 2).coerceAtLeast(0)
    // One effective end margin for BOTH ends (1.4.25): shrinks
    // symmetrically (widest content) in a short host before the
    // camera-margin minimum, exactly like the portrait island;
    // per-host ink compensation below then makes the leading
    // and trailing INK margins identical to it.
    // 1.4.27: ellipsizable message text must not shrink the end
    // margin (WhatsApp vanished, Discord chrono fine); only the
    // fixed avatar / chrono / media / progress extent counts.
    val trailingFixed = if (trailingChild is TextView && a.chronoBase <= 0)
        contentSize else contentEach
    val effectiveEnd = com.mahdiwafy.capsule.core.PillGeometryLogic
        .effectiveEndMarginPx(dp(prefs.endMarginDp), hostH,
            dp(prefs.cameraMarginDp), trailingFixed)
    for (host in listOf(sideTop, sideBottom)) {
        val child = host.getChildAt(0) ?: continue
        val lp = child.layoutParams as? FrameLayout.LayoutParams ?: continue
        val outerTop = com.mahdiwafy.capsule.core.PillOrientationLogic
            .sideContentOuterEnd(host === sideTop) ==
            com.mahdiwafy.capsule.core.PillOrientationLogic.End.TOP
        lp.gravity = (if (outerTop) Gravity.TOP else Gravity.BOTTOM) or
            Gravity.CENTER_HORIZONTAL
        val trailing = host === trailingHost
        // Rotated text: layout width maps onto the pill axis, so
        // it must be the glyph extent (like portrait), not
        // MATCH_PARENT = thickness (1.4.24).
        if (trailing && child is TextView) {
            if (a.chronoBase > 0) lp.width = trailingExtent
            else {
                // 1.4.28: same as island — truncated text fills
                // the whole slot area (not the capped 120dp
                // extent) anchored at the camera side, so its
                // first letter sits at the camera margin and the
                // ellipsis at the end margin in both directions.
                val textArea = com.mahdiwafy.capsule.core.PillGeometryLogic
                    .trailingTextAreaPx(hostH, dp(prefs.cameraMarginDp), effectiveEnd)
                    .coerceAtLeast(dp(24))
                lp.width = if (binder.ellipsizeTrailingToSlot(child, textArea))
                    textArea else minOf(trailingExtent, textArea)
            }
        }
        child.rotation = if (trailing)
            com.mahdiwafy.capsule.core.PillOrientationLogic
                .sideTrailingRotationDeg(geo.camSideLeft)
        else com.mahdiwafy.capsule.core.PillOrientationLogic.sideLogoRotationDeg()
        // 1.4.23: measure the child, never guess its size. The
        // trailing label/timer is MATCH_PARENT x WRAP_CONTENT, so
        // the old fallbacks (compactH x dp(20)) fed a wrong layout
        // height into the rotated-inset math and its visual end
        // margin came out a few dp tighter than the leading
        // logo's end pad. MATCH_PARENT measures at the host width
        // (= pill thickness); WRAP_CONTENT measures naturally
        // (the call Answer pill is far wider than the thickness).
        val widthSpec = if (lp.width == FrameLayout.LayoutParams.MATCH_PARENT)
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
        else View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        child.measure(widthSpec,
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val layoutW = if (lp.width > 0) lp.width else child.measuredWidth
        val layoutH = if (lp.height > 0) lp.height else child.measuredHeight
        // Ink inset facing the outer end: leading logo glyph
        // inset on its outer (top/bottom) edge; rotated trailing
        // content's right-edge inset (text bearing; equalizer/
        // ring/Answer draw to their box edge = 0).
        val inkInset = if (trailing)
            InkBounds.inkInsetPx(child, InkBounds.Edge.RIGHT)
        else InkBounds.inkInsetPx(child,
            if (outerTop) InkBounds.Edge.TOP else InkBounds.Edge.BOTTOM)
        val inset = com.mahdiwafy.capsule.core.PillOrientationLogic
            .sideEndAlignedInsetPx(
                if (trailing) layoutW else layoutH, layoutH,
                effectiveEnd, hostH, dp(prefs.cameraMarginDp), inkInset,
                fixedExtentPx = if (trailing) trailingFixed else layoutH)
        lp.topMargin = if (outerTop) inset else 0
        lp.bottomMargin = if (outerTop) 0 else inset
        child.layoutParams = lp
    }
    lockSide(w, h)
    // Incoming alpha on the curve before first frame (1.4.32).
    if (sideSwapFade) sideCol.alpha = MorphLogic.sideContentAlpha(0f, true)
    animateSide(w, h)
    if (tickers.isNotEmpty() || sideTickers.isNotEmpty()) startTicking() else stopTicking()
}

internal fun IslandOverlay.lockSide(w: Int, h: Int) {
    val lp = sideCol.layoutParams as FrameLayout.LayoutParams
    if (lp.width != w || lp.height != h) { lp.width = w; lp.height = h; sideCol.layoutParams = lp }
    sideCol.pivotX = w / 2f; sideCol.pivotY = h / 2f
}

internal fun IslandOverlay.animateSide(w: Int, h: Int, radiusPx: Float? = null,
                                       onEnd: (() -> Unit)? = null) {
    // 1.4.7 jiggle fix: retargeting the size the spring is
    // already heading to must be a no-op. Before, every periodic
    // refresh during a morph re-ran setSideWindow(target+slack)
    // with a box derived from the CURRENT size and reset
    // sideFromH, so the window/clip/scale kept shifting — the
    // landscape island and volume pill jiggling and "adjusting
    // themselves" before settling. Only the end callback is
    // swapped in.
    if (MorphLogic.isSameMorphTarget(sideSpring.running || sideAnimator?.isRunning == true,
            sideTargetW, sideTargetH, w, h)) {
        if (onEnd != null) sideOnEnd = onEnd
        return
    }
    // 1.4.31: capture morph cross-axis endpoints. From = the
    // axis the pill visually has right now (interpolated if a
    // morph is interrupted; the compact/idle axis when nothing
    // shows, so volume grows out of the pill position at the
    // camera). To = target axis with the same edge clamp
    // setSideWindow applies.
    // 1.4.34: axis of ANY thickness from the compact pill's
    // camera edge (sideAnchoredAxisPx), not re-centred on the
    // hole per width — re-centring clamped volume to 6dp off
    // the edge while an unclamped compact pill sits further
    // in, so volume lived a little further out than the
    // arranged compact position until it closed.
    // 1.4.35: axis is a pure function of current thickness
    // (MorphLogic.sideAnchoredAxisForWidthPx) — compact axis
    // at/below compact thickness (idle camera-only included),
    // compact camera edge above it (volume). Interrupted
    // morphs therefore re-anchor exactly where they visually
    // are, opening from idle included.
    fun axisOf(widthPx: Float) = MorphLogic.sideAnchoredAxisForWidthPx(
        sideCompactXPx(), geo.compactH, widthPx, geo.camSideLeft)
    sideAxisFromPx = axisOf(if (sideCurW > 0) sideCurWF else geo.idleW.toFloat())
    sideFromW = if (sideCurW > 0) sideCurW else geo.idleW
    sideAxisToPx = axisOf(w.toFloat())
    // 1.4.32 radius endpoints: from wherever the radius
    // visually is now, to the target (volume 30dp portrait
    // card radius; activity pillRadius of its thickness).
    sideFromRadiusPx = if (sideCurRadiusPx > 0f) sideCurRadiusPx
        else if (sideCurW > 0) pillRadius(sideCurW) else geo.idleH / 2f
    sideToRadiusPx = radiusPx ?: pillRadius(w)
    sideTargetW = w; sideTargetH = h; sideOnEnd = onEnd
    if (sideCurH <= 0) lastSideT = 0f
    sideFromH = if (sideCurH > 0) sideCurH else geo.idleH; sideToH = h
    if (reducedMotion()) {
        sideSpring.cancel(zeroVelocity = true)
        sideAnimator?.cancel()
        val from = if (sideCurH > 0) sideCurH else geo.idleH
        val fromW = if (sideCurW > 0) sideCurW else geo.idleW
        if (from == h && fromW == w) { sideCurH = h; sideCurW = w; sideCurHF = h.toFloat(); sideCurWF = w.toFloat(); setSideWindow(w, h); if (!sideRetracting) finishSideFade(); sideOnEnd?.invoke(); sideOnEnd = null; return }
        setSideWindow(max(fromW, w) + dp(24), max(from, h) + dp(24))
        sideAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (300 / prefs.animSpeed).roundToInt().toLong()
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                // 1.4.33: both axes interpolate, like portrait
                // reduced motion — thickness used to snap to the
                // target on frame one, only length animated.
                sideCurHF = (from + (h - from) * t).coerceAtLeast(1f)
                sideCurWF = (fromW + (w - fromW) * t).coerceAtLeast(1f)
                sideCurH = sideCurHF.roundToInt().coerceAtLeast(1)
                sideCurW = sideCurWF.roundToInt().coerceAtLeast(1)
                applySidePill(sideCurWF, sideCurHF)
                applySideProgress()
            }
            doOnEnd { sideCurH = h; sideCurW = w; sideCurHF = h.toFloat(); sideCurWF = w.toFloat(); setSideWindow(w, h); sideOnEnd?.invoke(); sideOnEnd = null }
            start()
        }
        return
    }
    sideAnimator?.cancel()
    if (!sideSpring.running && sideCurH <= 0) {
        // Grow out of the camera-only idle pill, like the
        // portrait island (1.4.35): seed at the hole-sized idle
        // pill on the compact axis, not compact thickness x
        // hole+8dp — that seed popped a full-thickness pill in
        // on the first shake-volume frame, unanchored from the
        // idle hole Wafy was looking at.
        sideCurW = geo.idleW; sideCurH = geo.idleH
        sideCurWF = sideCurW.toFloat(); sideCurHF = sideCurH.toFloat()
        sideSpring.snap(sideCurWF, sideCurHF)
    }
    if (!sideSpring.running && sideCurW == w && sideCurH == h) {
        setSideWindow(w, h)
        if (sideSwapFade && !sideRetracting) {
            // Same-size swap: crossfade on a spring with the morph's physics.
            if (!sideContentSpring.running) sideContentSpring.snap(0f)
            else if (sideContentSpring.values[0] > 350f) sideContentSpring.snap(350f)
            sideMorphOverride = sideContentSpring.values[0] / 1000f
            applySideProgress()
            sideContentSpring.animateTo(1000f, response = 0.42f, dampingRatio = 0.82f,
                speed = prefs.animSpeed) { finishSideFade(); sideOnEnd?.invoke(); sideOnEnd = null }
        } else {
            // 1.4.32: also hide any outgoing host (volume box
            // leaving at the same size) instead of leaving it
            // visible over the settled pill.
            finishSideFade()
            sideOnEnd?.invoke(); sideOnEnd = null
        }
        return
    }
    // 1.4.33: expanding by area + portrait's exact spring
    // (MorphLogic.morphSpring) — length-only judgement with a
    // slower/bouncier spring made landscape volume settle in
    // visible steps where portrait is smooth.
    val expanding = w.toLong() * h >= sideCurW.toLong() * sideCurH
    sideContentSpring.cancel(); sideMorphOverride = null
    setSideWindow(max(sideCurW, w) + dp(24), max(sideCurH, h) + dp(36))
    // Alpha/scale on the curve synchronously, before the first
    // spring frame draws (1.4.32 first-frame flash).
    applySideProgress()
    val (resp, zeta) = MorphLogic.morphSpring(expanding)
    sideSpring.animateTo(
        w.toFloat(), h.toFloat(),
        response = resp,
        dampingRatio = zeta,
        speed = prefs.animSpeed,
    ) {
        setSideWindow(w, h)
        if (!sideRetracting) finishSideFade(); sideOnEnd?.invoke(); sideOnEnd = null
    }
}

/** Per-frame sidepill morph step: clip + background rect only. */
internal fun IslandOverlay.applySidePill(w: Float, h: Float) {
    if (sideBoxW <= 0) { sideBoxW = w.roundToInt(); sideBoxH = h.roundToInt() }
    // 1.4.33: same float size = nothing to redraw, like
    // portrait applyPill's early return (setSideWindow resets
    // the guard when the box/window moves under the same size).
    if (w == sideAppliedWF && h == sideAppliedHF) return
    sideAppliedWF = w; sideAppliedHF = h
    // 1.4.31: clip left from the interpolated visual axis, not
    // centred in the slack box — centring jumped the compact
    // pill slack/2 inward on the first morph frame because the
    // box window X is edge-clamped (Wafy: volume did not grow
    // out of the pill). Content hosts translate by the same
    // delta so they stay centred in the clip, not the box.
    val left = MorphLogic.sideAnchoredLeftPx(
        sideWindowXPx, sideCompactXPx(), geo.compactH, w,
        geo.camSideLeft)
    val top = (sideBoxH - h) / 2f
    val contentDx = left + w / 2f - sideBoxW / 2f
    sideContentDxPx = contentDx
    // 1.4.32: the outgoing host stays centred on ITS axis
    // (compact axis entering volume, volume axis leaving it),
    // not dragged to the morphing clip centre; the incoming
    // host rides the clip centre. applySideProgress adds the
    // volume-transition translate offset on top for incoming.
    val outgoingDx = sideAxisFromPx - sideWindowXPx - sideBoxW / 2f
    sideCol.translationX = if (sideOutgoing === sideCol) outgoingDx else contentDx
    sideVolumeBox?.translationX =
        if (sideOutgoing === sideVolumeBox) outgoingDx else contentDx
    // Clip rect rounds the float edges (anchored edge rounds
    // to the same pixel every frame); the drawn background
    // below keeps the exact float edges.
    sideMorphRect.set(left.roundToInt(), top.roundToInt(),
        (left + w).roundToInt(), (top + h).roundToInt())
    sidePill.clipBounds = sideMorphRect
    // 1.4.32: radius interpolates compact pillRadius -> volume
    // 30dp (portrait card radius); pillRadius(w) alone gave
    // 33dp single / 49dp call against portrait's fixed 30dp.
    val rt = MorphLogic.sideMorphT(w, h, sideFromW, sideFromH, sideTargetW, sideTargetH)
    sideCurRadiusPx = if (sideToRadiusPx > 0f)
        MorphLogic.sideRadiusPx(rt, sideFromRadiusPx, sideToRadiusPx)
        else pillRadius(w.roundToInt())
    sideBg.setMorphF(left, top, left + w, top + h, sideCurRadiusPx, squareTop = false)
    sidePill.invalidateOutline()
    sidePill.invalidate()
}

/** Lay out + size the side windows ONCE per morph (box = target +
 *  slack, centred on the camera); frames only clip via applySidePill.
 *  At settle animateSide calls this again with the exact target. */
/** Compact sidepill X: centred on the hole, 6dp edge clamp —
 *  the one position every other thickness anchors to (1.4.34). */
internal fun IslandOverlay.sideCompactXPx(): Int =
    com.mahdiwafy.capsule.core.PillOrientationLogic.sidePillXPx(
        geo.camCenterX, geo.compactH, geo.screenW, dp(6))

internal fun IslandOverlay.setSideWindow(w: Int, h: Int) {
    if (!sideAttached) return
    sideBoxW = w; sideBoxH = h
    // 1.4.34: window X anchored to the compact camera edge for
    // every box width (morph slack box and settle alike), so
    // the settled volume pill cannot jump to the 6dp clamp
    // the morph axis no longer uses. Camera-left the box
    // starts at the compact edge; camera-right it ends there.
    val x = MorphLogic.sideAnchoredXPx(
        sideCompactXPx(), geo.compactH, w, geo.camSideLeft)
    sideWindowXPx = x
    val y = (geo.camCenterY - h / 2).coerceIn(0, max(0, geo.screenH - h))
    val pad = sideShadow.pad
    sideParams.width = w + pad * 2; sideParams.height = h + pad * 2
    sideParams.x = x - pad; sideParams.y = y - pad
    (sidePill.layoutParams as FrameLayout.LayoutParams).apply { width = w; height = h }
    (sideShadow.layoutParams as FrameLayout.LayoutParams).apply { width = w + pad * 2; height = h + pad * 2 }
    sideWrap.requestLayout()
    if (sideApplied[0] != x || sideApplied[1] != y || sideApplied[2] != w || sideApplied[3] != h) {
        sideApplied[0] = x; sideApplied[1] = y; sideApplied[2] = w; sideApplied[3] = h
        try { wm.updateViewLayout(sideWrap, sideParams) } catch (_: Exception) {}
    }
    sideAppliedWF = -1f; sideAppliedHF = -1f // box/window moved: re-apply
    applySidePill(sideCurWF.coerceAtLeast(1f), sideCurHF.coerceAtLeast(1f))
    positionSideBubble()
    if (sideTouchAttached) {
        sideTouchParams.width = w; sideTouchParams.height = h
        sideTouchParams.x = x; sideTouchParams.y = y
        sideTouchParams.flags = if (w > 1) sideTouchParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            else sideTouchParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        if (sideTouchApplied[0] != x || sideTouchApplied[1] != y ||
            sideTouchApplied[2] != w || sideTouchApplied[3] != h ||
            sideTouchApplied[4] != sideTouchParams.flags) {
            sideTouchApplied[0] = x; sideTouchApplied[1] = y
            sideTouchApplied[2] = w; sideTouchApplied[3] = h
            sideTouchApplied[4] = sideTouchParams.flags
            try { wm.updateViewLayout(sideTouchView, sideTouchParams) } catch (_: Exception) {}
        }
    }
}

internal fun IslandOverlay.bindSideBubble() {
    val a = sideQueueNext
    if (a == null || !sideBubbleAttached) {
        sideBubble.tag = null
        fun hideNow() {
            sideBubble.visibility = View.INVISIBLE
            if (sideBubbleAttached) { sideBubbleParams.width = 1; sideBubbleParams.height = 1
                try { wm.updateViewLayout(sideBubble, sideBubbleParams) } catch (_: Exception) {} }
            if (sideBubbleTouchAttached) { sideBubbleTouchParams.width = 1; sideBubbleTouchParams.height = 1
                sideBubbleTouchParams.flags = sideBubbleTouchParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                try { wm.updateViewLayout(sideBubbleTouchView, sideBubbleTouchParams) } catch (_: Exception) {} }
            sideBubbleApplied.fill(Int.MIN_VALUE)
        }
        if (!reducedMotion() && sideBubbleAttached && sideBubble.visibility == View.VISIBLE) {
            sideBubbleSpring.animateTo(0.55f, response = 0.36f, dampingRatio = 0.88f,
                speed = prefs.animSpeed) { if (sideBubble.tag == null) hideNow() }
        } else hideNow()
        return
    }
    val size = com.mahdiwafy.capsule.core.PillGeometryLogic.circleDiameterPx(geo.compactH) // ongoing circle = thickness (1.4.21)
    val sideChanged = sideBubble.tag != a.id
    if (sideChanged) {
        sideBubbleCircle.removeAllViews()
        val inner = size - dp(10)
        sideBubbleCircle.addView(binder.bubbleIcon(a, inner), FrameLayout.LayoutParams(inner, inner, Gravity.CENTER))
    }
    (sideBubbleCircle.layoutParams as FrameLayout.LayoutParams).apply { width = size; height = size }
    (sideBubbleShadow.layoutParams as FrameLayout.LayoutParams).apply {
        width = size + sideBubbleShadow.pad * 2; height = size + sideBubbleShadow.pad * 2
    }
    sideBubbleShadow.shape(size, size, size / 2f)
    val wasVisible = sideBubble.visibility == View.VISIBLE
    sideBubble.tag = a.id
    sideBubble.contentDescription = "Switch to ${a.title}"
    sideBubble.visibility = View.VISIBLE
    if (!reducedMotion() && sideChanged) {
        if (!wasVisible) sideBubbleSpring.snap(0.55f)
        sideBubbleSpring.animateTo(1f, response = 0.42f, dampingRatio = 0.72f, speed = prefs.animSpeed)
    } else if (reducedMotion()) { sideBubble.scaleX = 1f; sideBubble.scaleY = 1f; sideBubble.alpha = 1f }
    if (sideCurW > 0) positionSideBubble()
}

internal fun IslandOverlay.positionSideBubble() {
    if (!sideBubbleAttached || sideQueueNext == null) return
    val size = com.mahdiwafy.capsule.core.PillGeometryLogic.circleDiameterPx(geo.compactH) // ongoing circle = thickness (1.4.21)
    sideBubbleBelow = geo.camCenterY < geo.screenH / 2
    // 1.4.26: circle axis = sidepill axis (same clamped pill X as
    // setSideWindow, dp(6) edge margin), NOT the camera axis —
    // the pill is correct, the circle was off by up to that 6dp
    // clamp. Gap = portrait's 6dp (was 8dp here).
    val bx = com.mahdiwafy.capsule.core.PillGeometryLogic.sideQueueCircleXPx(
        geo.camCenterX, geo.compactH, geo.screenW, dp(6))
    val gap = dp(com.mahdiwafy.capsule.core.PillGeometryLogic.QUEUE_CIRCLE_GAP_DP)
    val morphBottom = geo.camCenterY + sideCurH / 2
    val morphTop = geo.camCenterY - sideCurH / 2
    val by = if (sideBubbleBelow) morphBottom + gap else morphTop - size - gap
    val cy = by.coerceIn(0, max(0, geo.screenH - size))
    if (sideBubbleApplied[0] == bx && sideBubbleApplied[1] == cy && sideBubbleApplied[2] == size) return
    sideBubbleApplied[0] = bx; sideBubbleApplied[1] = cy; sideBubbleApplied[2] = size
    val bpad = sideBubbleShadow.pad
    sideBubbleParams.width = size + bpad * 2; sideBubbleParams.height = size + bpad * 2
    sideBubbleParams.x = bx - bpad; sideBubbleParams.y = cy - bpad
    try { wm.updateViewLayout(sideBubble, sideBubbleParams) } catch (_: Exception) {}
    if (sideBubbleTouchAttached) {
        sideBubbleTouchParams.width = size; sideBubbleTouchParams.height = size
        sideBubbleTouchParams.x = bx; sideBubbleTouchParams.y = cy
        sideBubbleTouchParams.flags = sideBubbleTouchParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        try { wm.updateViewLayout(sideBubbleTouchView, sideBubbleTouchParams) } catch (_: Exception) {}
    }
}

/** Swap the sidepill with its queue circle (tap circle / swipe toward it). */
internal fun IslandOverlay.swapSideTo(a: IslandActivity) {
    if (isPreviewId(a.id)) { haptic(Haptics.Moment.SWAP); return }
    sidePreferredId = a.id; haptic(Haptics.Moment.SWAP); refresh() // island queue only; notch choice untouched
}
