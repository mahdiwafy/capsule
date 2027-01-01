package com.mahdiwafy.capsule.ui

import com.mahdiwafy.capsule.core.CustomizePreviewLogic
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.core.view.isVisible
import com.mahdiwafy.capsule.core.ActionStyle
import com.mahdiwafy.capsule.core.IslandDebug
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Main pill/notch render: compact/expanded sizing and content binding decisions. Extension functions on IslandOverlay, extracted mechanically — same code, no behavior change.
 */
internal fun IslandOverlay.measureCompactText(text: CharSequence, sp: Float): Int {
    compactPaint.textSize = android.util.TypedValue.applyDimension(
        android.util.TypedValue.COMPLEX_UNIT_SP, sp, ctx.resources.displayMetrics)
    return kotlin.math.ceil(compactPaint.fixedDigitsWidthPx(text)).toInt() // 1.4.69 forced digit slots
}

/** Width of a full-format reserve template (1.4.68), widest-digit
 *  measured so it holds even if the font ignores tnum. This —
 *  not the current text — sizes the pill for changing numbers. */
internal fun IslandOverlay.measureCompactReserve(template: String, sp: Float): Int {
    compactPaint.textSize = android.util.TypedValue.applyDimension(
        android.util.TypedValue.COMPLEX_UNIT_SP, sp, ctx.resources.displayMetrics)
    return compactPaint.reserveWidthPx(template)
}

internal fun IslandOverlay.render(target: IslandOverlay.Mode, a: IslandActivity?) {
    // 1.4.68: forget reserve peaks of activities that left.
    if (chronoReservePeak.isNotEmpty()) {
        val live = stack.all.mapTo(HashSet()) { it.id }
        a?.let { live += it.id }
        chronoReservePeak.keys.retainAll(live)
    }
    val privacyNow = previewActive ||
        (prefs.fPrivacyDots && (IslandRepository.cameraInUse.value || IslandRepository.micInUse.value))
    // Queue circles around the displayed activity: next on the right, previous on
    // the left. A ringing call never has a queue beside it; an active
    // call does (1.3.4) so waiting notifications stay visible/tappable,
    // and the call itself circles beside a notification shown over it.
    val queue = when {
        a == null || IslandOverlay.isPanel(expandedId) -> emptyList()
        a.kind == Kind.CALL && a.incoming -> emptyList()
        // 1.4.8 two landscape queues, never crossing: circles
        // left/right of the notch are app notifications ONLY.
        // An ongoing item expanded in the notch gets no notch
        // circles; its group queues above/below the island.
        geo.landscape && !isNotification(a) -> emptyList()
        geo.landscape -> stack.all.filter {
            com.mahdiwafy.capsule.core.CallPeekLogic.inNotchQueue(it.kind, it.incoming) }
        a.kind == Kind.CALL -> stack.all.filter { it.id != a.id }
        else -> stack.all.filter { it.kind != Kind.CALL || !it.incoming }
    }
    val qi = queue.indexOfFirst { it.id == a?.id }
    queueNext = if (qi >= 0 && queue.size > 1) queue[(qi + 1) % queue.size] else null
    queuePrev = if (qi >= 0 && queue.size > 2) queue[(qi - 1 + queue.size) % queue.size] else null
    // 1.3.7: a displayed notification + active call => the call is
    // ALWAYS the far-left circle (over the green chip), never the
    // right queue circle and never hidden behind an expanded card.
    // Landscape: the call is not in the poni stack at all, so take
    // it from the tracked active call.
    val callLeft = a != null && !IslandOverlay.isPanel(expandedId) &&
        com.mahdiwafy.capsule.core.CallPeekLogic.callSlidesLeft(
            a.kind, activeCall != null, geo.landscape) &&
        a.id != activeCall?.id
    if (callLeft) {
        queuePrev = activeCall
        queueNext = queue.firstOrNull { it.id != a!!.id && it.id != activeCall!!.id }
    }
    val sig = listOf(target, geo.landscape, geo.camSideLeft, expandedId, volumeExpanded,
        if (expandedId == IslandOverlay.VOLUME_ID) callActive() else false,
        inputFor, sigOf(a), sigOf(queueNext), sigOf(queuePrev), privacyNow, IslandRepository.cameraInUse.value,
        previewMode, previewFocus, previewSwapped,
        prefs.cameraMarginDp, prefs.endMarginDp,
        if (target == IslandOverlay.Mode.EXPANDED && expandedId == IslandOverlay.TOOLS_ID)
            panelInfoAt else 0).joinToString("|")
    // Blank-black guard (1.4.61): an unchanged sig must not skip
    // rendering when the settled host was left invisible/alpha 0/
    // childless by an interrupted fade — that is exactly how the
    // blank pill persisted until expand or a content update
    // changed the sig. A live morph still early-returns.
    if (sig == lastSig && target != IslandOverlay.Mode.HIDDEN &&
        !mainHostBlank(target, a)) return
    lastSig = sig
    val key = "$target:${a?.id}:$expandedId:$inputFor"
    val swap = key != lastKey
    lastKey = key
    val prevMode = mode
    mode = target
    // Halo only while an activity (or the info pill) is showing; the
    // plain idle camera dot and hidden get none.
    shadowTo = when (target) {
        IslandOverlay.Mode.COMPACT, IslandOverlay.Mode.EXPANDED -> 1f
        IslandOverlay.Mode.IDLE -> if (!previewPlainIdle && prefs.idleStyle == com.mahdiwafy.capsule.core.IdleInfo.Style.INFO && !prefs.calibrate) 1f else 0f
        IslandOverlay.Mode.HIDDEN -> 0f
    }
    IslandDebug.mode = "$target ${a?.kind ?: ""} ${a?.title ?: ""}".trim()
    tickers.clear()
    val g = geo
    val privacyAll = previewActive || com.mahdiwafy.capsule.core.PrivacyDotLogic.visible(
        prefs.fPrivacyDots, IslandRepository.cameraInUse.value, IslandRepository.micInUse.value)
    // Single dot (1.3.7): in landscape it lives on the sidepill at
    // the camera while that shows; the poni dot is only for when no
    // sidepill is up. Portrait: always left of the punch-hole,
    // same 7dp, same camera-row centre, compact/expanded/volume/
    // panel/ringing/active alike. Alpha never rides the morph.
    val sideShowing = geo.landscape && sidePrimary != null &&
        expandedId != sidePrimary?.id &&
        !(sidePrimary?.kind == Kind.CALL && sidePrimary?.incoming == true) &&
        !(callLeft && sidePrimary?.kind == Kind.CALL)
    val privacy = privacyAll && !sideShowing
    privacyDot.background = circle(com.mahdiwafy.capsule.core.PrivacyDotLogic.color(IslandRepository.cameraInUse.value))
    privacyDot.alpha = 1f
    privacyOffsetX = if (!geo.landscape)
        com.mahdiwafy.capsule.core.PrivacyDotLogic.portraitOffsetXPx(
            geo.camD, dp(prefs.privacyDotSizeDp),
            dp(com.mahdiwafy.capsule.core.PrivacyDotLogic.GAP_DP))
    else com.mahdiwafy.capsule.core.PrivacyDotLogic.poniOffsetXPx(geo.camSideLeft, dp(44))
    val dotPx = dp(prefs.privacyDotSizeDp)
    privacyDot.layoutParams = when {
        !geo.landscape ->
            FrameLayout.LayoutParams(dotPx, dotPx, Gravity.CENTER_HORIZONTAL or Gravity.TOP)
                // Centre Y = cutout centre Y relative to the pill top (geo.top).
                .apply { topMargin = max(0, geo.camCenterY - geo.top - dotPx / 2) }
        target == IslandOverlay.Mode.EXPANDED ->
            FrameLayout.LayoutParams(dotPx, dotPx, Gravity.CENTER_HORIZONTAL or Gravity.TOP)
                .apply { topMargin = max(0, dp(com.mahdiwafy.capsule.core.PrivacyDotLogic.PONI_TOP_CENTER_DP) - dotPx / 2) }
        else ->
            FrameLayout.LayoutParams(dotPx, dotPx, Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL)
    }
    // Keep the dot above content/ghost in every state (z-order),
    // without reordering root children.
    privacyDot.translationZ = dp(2).toFloat()
    binder.privacyDotVisible = privacyAll && !geo.landscape
    val outHost: View? = if (!swap || prevMode == target) null else when (prevMode) {
        IslandOverlay.Mode.EXPANDED -> expandedHost
        IslandOverlay.Mode.COMPACT, IslandOverlay.Mode.IDLE -> compactRow
        IslandOverlay.Mode.HIDDEN -> null
    }
    // Same-mode swap (queue switch, peek takeover, plugin card
    // replacing another): the host is rebound in place, so snapshot what is
    // showing NOW, before the when() below replaces it, and crossfade that.
    val incomingHost = if (target == IslandOverlay.Mode.EXPANDED) expandedHost else compactRow
    val interrupting = fadeView != null || morphOut != null || contentSpring.running
    val morphOutHost: View? = when {
        // Outgoing == incoming host (compact -> idle reuses compactRow):
        // fading a view against itself drove its alpha to 0 and then hid
        // it — the blank black pill. Snapshot it instead.
        swap && outHost === incomingHost -> captureGhost(incomingHost)
        // Mid-morph interrupt: the live outgoing host's alpha is part-way
        // through the old crossfade; a composite snapshot keeps exactly
        // what is on screen instead of snapping it back to full opacity.
        swap && interrupting && outHost != null -> captureGhost(outHost) ?: outHost
        outHost != null -> outHost
        swap && prevMode == target && target == IslandOverlay.Mode.COMPACT -> captureGhost(compactRow)
        swap && prevMode == target && target == IslandOverlay.Mode.EXPANDED -> captureGhost(expandedHost)
        else -> null
    }
    if (target == IslandOverlay.Mode.HIDDEN) {
        // Hidden renders repeat on every refresh; don't let one kill a
        // retract that is still shrinking/fading out.
        if (prevMode == IslandOverlay.Mode.HIDDEN && retracting && root.visibility == View.VISIBLE) return
        setBubbles(null, null)
        setTouchable(false)
        stopTicking()
        val out = when (prevMode) {
            IslandOverlay.Mode.EXPANDED -> expandedHost
            IslandOverlay.Mode.COMPACT, IslandOverlay.Mode.IDLE -> compactRow
            IslandOverlay.Mode.HIDDEN -> null
        }
        if (!hiddenByEnvironment() && !reducedMotion() &&
            root.visibility == View.VISIBLE && curH > dp(10) && out != null && out.isVisible) {
            // Retract on the pill spring with the content crossfading out on
            // the same progress (landscape poni into the top edge; portrait
            // back into the camera hole) instead of clipped-then-gone.
            val tw = if (g.landscape) g.compactW else g.idleW
            val th = if (g.landscape) dp(4) else g.idleH
            retracting = true; morphGen++; lastMorphT = 0f; shadowFrom = pillShadow.strength
            contentSpring.cancel(); morphOverride = null
            // A ghost/other host from an interrupted morph must not ride
            // the retract or resurface on the next opening.
            if (ghost.isVisible) { ghost.isVisible = false; resetMorphView(ghost) }
            ghost.setImageBitmap(null); ghostBitmap?.recycle(); ghostBitmap = null
            for (host in listOf(compactRow, expandedHost)) if (host !== out) { resetMorphView(host); host.isVisible = false }
            fadeView = out; morphOut = null; flips = emptyList(); declineView = null
            morphFromW = curW; morphFromH = curH; morphToW = tw; morphToH = th
            animateTo(tw, th, if (g.landscape) dp(18).toFloat() else th / 2f) {
                // A new peek may have cancelled the retract and reopened meanwhile.
                if (mode == IslandOverlay.Mode.HIDDEN) {
                    root.visibility = View.INVISIBLE
                    setWindow(1, 1)
                    finishContentFade()
                }
            }
            applyContentProgress()
        } else {
            finishContentFade()
            root.visibility = View.INVISIBLE
            setWindow(1, 1)
        }
        return
    }
    retracting = false
    root.visibility = View.VISIBLE
    setTouchable(true)
    pill.contentDescription = a?.let { "${it.title}. ${it.text ?: ""}" } ?: "Capsule"

    when (target) {
        IslandOverlay.Mode.IDLE -> if (!previewPlainIdle && prefs.idleStyle == com.mahdiwafy.capsule.core.IdleInfo.Style.INFO && !prefs.calibrate) {
            // Info pill (2.4): one item left and one right of the camera, kept current every second.
            expandedHost.isVisible = morphOutHost === expandedHost || (!swap && morphOut === expandedHost)
            compactRow.isVisible = true
            privacyDot.isVisible = false // 1.3.8 anchored dot window
            setBubbles(null, null)
            // One end margin (1.4.25), same slider as compact:
            // bindInfoPill sets the ink-compensated host padding.
            idleKey = ""
            // Restore the portrait two-host + camera-gap row in
            // case the last compact render was the notch layout.
            compactRow.layoutDirection = android.view.View.LAYOUT_DIRECTION_LTR
            (compactLeft.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                width = 0; weight = 1f }
            (compactRight.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                width = 0; weight = 1f }
            (compactGap.layoutParams as? android.widget.LinearLayout.LayoutParams)?.width = g.camGap
            compactRow.requestLayout()
            bindInfoPill()
            tickers += { bindInfoPill() }
            applyLook(null)
            // Width follows the end margin around its 6dp default
            // so a larger margin pads the ends instead of squeezing
            // the cells toward the camera (min/max still clamp).
            val extra = (g.compactH * 3.4f).roundToInt() +
                2 * (dp(prefs.endMarginDp) -
                    dp(com.mahdiwafy.capsule.core.Prefs.END_MARGIN_DEFAULT_DP))
            // Same user min/max bounds as the compact pill.
            val (infoMinW, infoMaxW) = MorphLogic.pillBoundsPx(
                dp(prefs.pillMinWidthDp), dp(prefs.pillMaxWidthDp), g.screenW - dp(24))
            val tw = MorphLogic.clampPillWidthPx(g.compactW + extra, infoMinW, infoMaxW)
            lockHost(compactRow, tw, g.compactH)
            animateTo(tw, g.compactH, pillRadius(g.compactH))
            if (swap) fadeIn(compactRow, morphOutHost)
        } else {
            compactRow.isVisible = morphOutHost === compactRow || (!swap && morphOut === compactRow)
            expandedHost.isVisible = morphOutHost === expandedHost || (!swap && morphOut === expandedHost)
            privacyDot.isVisible = false // 1.3.8 anchored dot window
            setBubbles(null, null)
            applyLook(null, idle = true)
            // Plain idle has no incoming content: the outgoing activity
            // fades out cleanly instead of compactRow fading back in
            // with stale content clipped inside the small pill ("●nc").
            if (morphOutHost !== compactRow) { compactLeft.removeAllViews(); compactRight.removeAllViews() }
            compactRow.isVisible = morphOutHost === compactRow
            // Grows out of the camera hole only when there's a camera/mic dot to show.
            // Preview plain-idle stays exactly hole-sized (dot beside it).
            if (privacy && !previewPlainIdle) animateTo(g.compactH * 2, g.compactH, pillRadius(g.compactH))
            else animateTo(g.idleW, g.idleH, g.idleH / 2f)
            if (swap && morphOutHost != null) fadeOut(morphOutHost)
        }
        IslandOverlay.Mode.COMPACT -> {
            val act = a!!
            expandedHost.isVisible = morphOutHost === expandedHost || (!swap && morphOut === expandedHost)
            compactRow.isVisible = true
            privacyDot.isVisible = false // 1.3.8 anchored dot window
            // 1.4.22 end-aligned (rata ujung): leading/trailing
            // align to the pill ends; camGap (hole + 2x camera
            // margin) keeps the margin minimum from the hole even
            // when the width cap wins. 1.4.25: the island end
            // margin is the ONE user slider (both ends symmetric,
            // same key as the sidepill); the notch keeps its own
            // fixed 14dp. sidePad is that desired margin in the
            // width need below; the host padding actually applied
            // after the width is known is ink-compensated per side
            // (InkBounds) so the ink — not the layout box — sits
            // exactly sidePad from each end.
            val sidePad = if (g.landscape) dp(14) else dp(prefs.endMarginDp)
            val hidden = hideContent(act)
            compactLeft.setPadding(sidePad, 0, 0, 0)
            compactRight.setPadding(0, 0, sidePad, 0)
            // 1.4.58: the compact notch has NO camera gap and does
            // NOT mirror in ROTATION_270 (Wafy 2026-12-30: no
            // punch-hole blocks the top-centre, so logo left +
            // title flowing across the centre, identical in both
            // rotations like the expanded notch; the 1.4.17
            // camera-side mirror is gone). The left host (logo +
            // title) takes all spare width, the right host wraps
            // the trailing element, and the old gap view is just
            // the 8dp title/trailing spacing. Portrait keeps the
            // two equal hosts around the real hole, unchanged.
            compactRow.layoutDirection = android.view.View.LAYOUT_DIRECTION_LTR
            (compactLeft.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                width = 0; weight = 1f }
            (compactRight.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                if (g.landscape) { width = android.view.ViewGroup.LayoutParams.WRAP_CONTENT; weight = 0f }
                else { width = 0; weight = 1f } }
            (compactGap.layoutParams as? android.widget.LinearLayout.LayoutParams)?.width =
                if (g.landscape) {
                    if (ContentBinder.notchHasTrailing(act, hidden)) dp(8) else 0
                } else g.camGap
            compactRow.requestLayout()
            binder.trailingChronoInkAdjust = { tv, delta ->
                tv.translationX = delta.toFloat() }
            binder.bindCompact(act, compactLeft, compactRight,
                (g.compactH * if (g.landscape) 0.62f else 0.74f).roundToInt(),
                notch = g.landscape)
            val leadInk = InkBounds.inkInsetPx(
                compactLeft.getChildAt(0), InkBounds.Edge.LEFT)
            val trailInk = InkBounds.inkInsetPx(
                compactRight.getChildAt(0), InkBounds.Edge.RIGHT)
            applyLook(act)
            // Queue circles beside the poni/pill: swipe or tap one to swap.
            setBubbles(queueNext, queuePrev)
            // 1.4.0: measure the actual trailing/leading content so
            // the portrait pill can grow SYMMETRICALLY around the
            // camera until the text fits its slot (or ellipsizes at
            // the camera-gap edge) — never behind the punch-hole.
            val avatarPx = (g.compactH * 0.74f).roundToInt()
            val leftNeed: Int; val rightNeed: Int
            // 1.4.58 notch trailing extent (0 = title only), for
            // the content-sized notch width below.
            var notchTrailingW = 0
            // 1.4.27: extent that cannot ellipsize (avatar, answer
            // pill, chrono, media/progress glyph). Message text
            // truncates in its slot and must not shrink the end
            // margin to 0 (WhatsApp at slider 6dp).
            var fixedEach = avatarPx
            if (act.kind == Kind.CALL && act.incoming) {
                val name = if (hidden) (act.appLabel ?: "Call") else act.title
                leftNeed = sidePad + avatarPx + dp(8) +
                    minOf(measureCompactText(name, 13f), dp(130)) +
                    if (binder.privacyDotVisible) dp(14) else 0
                val answer = act.actions.firstOrNull {
                    it.style == com.mahdiwafy.capsule.core.ActionStyle.POSITIVE }
                val answerW = if (answer != null)
                    max(dp(88), measureCompactText(
                        answer.title?.toString()?.takeIf { it.isNotBlank() } ?: "Answer", 13f) + dp(40))
                else measureCompactText("Call", 13f)
                rightNeed = sidePad + answerW
                notchTrailingW = answerW
                fixedEach = maxOf(avatarPx, answerW)
            } else {
                leftNeed = sidePad + avatarPx
                val trailingW = when {
                    act.kind == Kind.MEDIA -> (avatarPx * 0.85f).roundToInt()
                    act.kind == Kind.PROGRESS -> (avatarPx * 0.8f).roundToInt()
                    // 1.4.68: size by the reserved full format, not
                    // today's digit count (9:59 pill == 10:00 pill;
                    // call/stopwatch reserve 8:88:88 from second 1).
                    act.chronoBase > 0 -> measureCompactReserve(chronoReserve(act), 14f)
                    else -> {
                        val txt = if (hidden) (act.appLabel ?: "Message")
                            else (act.compactText ?: act.title)
                        val tpl = com.mahdiwafy.capsule.core.compactReserveTemplate(txt)
                        if (tpl != null) measureCompactReserve(tpl, 13f)
                        else minOf(measureCompactText(txt, 13f), dp(120))
                    }
                }
                rightNeed = sidePad + trailingW
                val notchLogoPx = (g.compactH * 0.62f).roundToInt()
                notchTrailingW = when {
                    act.kind == Kind.MEDIA -> (notchLogoPx * 0.85f).roundToInt()
                    act.kind == Kind.PROGRESS -> (notchLogoPx * 0.8f).roundToInt()
                    act.chronoBase > 0 -> trailingW
                    else -> ContentBinder.notchTrailingText(act, hidden)
                        ?.let { txt ->
                            com.mahdiwafy.capsule.core.compactReserveTemplate(txt)
                                ?.let { measureCompactReserve(it, 13f) }
                                ?: measureCompactText(txt, 13f)
                        } ?: 0
                }
                if (act.kind == Kind.MEDIA || act.kind == Kind.PROGRESS ||
                    act.chronoBase > 0) fixedEach = maxOf(avatarPx, trailingW)
            }
            if (g.landscape) {
                // Small notch hanging from the top edge. Poni20: poni19
                // (0.72x height, ~33dp) felt too small and the avatar sat
                // awkwardly in it, so widen notably (+18%, caps 340/380
                // -> 420/460dp) and lift height to 0.82x (~38dp, still
                // below poni18 0.92x/~42dp that felt too tall). Avatar
                // 0.52x -> 0.62x compactH keeps it proportional inside.
                // Invisible 96dp grab zone kept.
                val h = dp(prefs.notchLengthDp) // 1.4.7 user notch length, absolute dp
                // 1.3.6: content-sized poni — no camera gap to span
                // in landscape, so the old 280-420dp width was mostly
                // empty black between icon and text.
                // 1.4.15: no fixed 300/340dp cap anymore — the user
                // maximum (up to 480dp) is real; only the screen /
                // queue-circle room caps the notch. Notch stays
                // centred; circles clamp beside it.
                // 1.4.6: the notch has its own width/length settings
                // and design floor/cap — pill min/max (now at most
                // 200dp) no longer squeeze it, so a ringing call's
                // Answer pill and notification text keep their room.
                // Only the Size-page preview in landscape shows the
                // exact pill minimum/maximum on the notch sample.
                val notchCap = (g.screenW - dp(24) - bubbleW * 2).coerceAtLeast(dp(160))
                // 1.4.21: island/sidepill min/max share keys, so on
                // the Landscape page those focus keys preview the
                // sidepill length, not the notch width.
                val notchFocus = if (com.mahdiwafy.capsule.core.CustomizePreview.mode ==
                    com.mahdiwafy.capsule.core.CustomizePreview.Mode.LANDSCAPE &&
                    (previewFocus == com.mahdiwafy.capsule.core.Prefs.PILL_MIN_WIDTH ||
                     previewFocus == com.mahdiwafy.capsule.core.Prefs.PILL_MAX_WIDTH)) null
                    else previewFocus
                val exactNotchW = if (isPreviewId(act.id))
                    CustomizePreviewLogic.exactWidthPx(notchFocus,
                        dp(prefs.pillMinWidthDp), dp(prefs.pillMaxWidthDp),
                        dp(prefs.notchMinWidthDp), dp(prefs.notchMaxWidthDp))
                else null
                // 1.4.15: content-sized between the user's notch
                // min/max. 1.4.58: the need is the free-title row
                // itself — pad + logo + 8dp + title (+ 8dp +
                // trailing) + pad, no fictional camera gap and no
                // equal-host waste, so the width paid for actually
                // reaches the title; it ellipsizes only past the
                // user maximum. Quantized (4dp, as portrait) so
                // periodic updates cannot resize/jiggle the notch.
                val notchNeed = MorphLogic.notchCompactNeedPx(
                    sidePad, (g.compactH * 0.62f).roundToInt(), dp(8),
                    measureCompactText(ContentBinder.notchTitleText(act, hidden), 13f),
                    notchTrailingW)
                val w = exactNotchW ?: MorphLogic.notchWidthPx(
                    dp(prefs.notchMinWidthDp), dp(prefs.notchMaxWidthDp),
                    MorphLogic.quantizePx(notchNeed, dp(4)),
                    notchCap, act.kind == Kind.CALL && act.incoming)
                // Notch ink margins equal too (fixed 14dp value;
                // the End margin slider is island/sidepill only).
                compactLeft.setPadding(
                    com.mahdiwafy.capsule.core.PillGeometryLogic
                        .inkCompensatedInsetPx(sidePad, leadInk), 0, 0, 0)
                compactRight.setPadding(0, 0,
                    com.mahdiwafy.capsule.core.PillGeometryLogic
                        .inkCompensatedInsetPx(sidePad, trailInk), 0)
                lockHost(compactRow, w, h)
                animateTo(w, h, h / 2f)
            } else {
                // Symmetric around the camera (MorphLogic): slot
                // width from measured content; circles still reserve
                // their room. 1.4.3: floor/cap are user settings —
                // defaults are the 1.4.2 values (floor geo.compactW,
                // cap 340dp), so initial behaviour is unchanged.
                // Past the cap the content ellipsizes inside its
                // slot instead of widening the pill.
                val (minW, cappedW) = MorphLogic.pillBoundsPx(
                    dp(prefs.pillMinWidthDp), dp(prefs.pillMaxWidthDp),
                    g.screenW - dp(24) - bubbleW * 2)
                val maxW = cappedW.coerceAtLeast(g.camGap + dp(40))
                // Preview: width sliders show their exact dimension
                // on the real pill at the punch hole (1.4.5).
                val exactW = if (isPreviewId(act.id)) CustomizePreviewLogic.exactWidthPx(
                    previewFocus, dp(prefs.pillMinWidthDp), dp(prefs.pillMaxWidthDp)) else null
                // One length formula with the sidepill (1.4.24):
                // natural length from the actual widest content
                // extent (= old compactWidthPx when need-driven),
                // same 4dp quantize, same shared min/max clamp —
                // so island and sidepill get the same length and
                // the same visual camera margin for one activity.
                val naturalW = com.mahdiwafy.capsule.core.PillGeometryLogic
                    .naturalLengthPx(g.camD, dp(prefs.cameraMarginDp),
                        maxOf(leftNeed, rightNeed) - sidePad, sidePad)
                val w = exactW ?: com.mahdiwafy.capsule.core.PillGeometryLogic
                    .pillLengthPx(minOf(minW, maxW), maxW, maxW, naturalW, dp(4))
                // One effective end margin for BOTH ends (1.4.25):
                // in a short slot (max/screen cap, exact preview
                // minimum) it shrinks first — symmetrically, from
                // the widest content — before the camera-margin
                // minimum is touched; host padding is then
                // ink-compensated per side so leading and trailing
                // ink margins are identical, like the sidepill.
                val effectiveEnd = com.mahdiwafy.capsule.core.PillGeometryLogic
                    .effectiveEndMarginPx(sidePad,
                        ((w - g.camD) / 2).coerceAtLeast(0),
                        dp(prefs.cameraMarginDp), fixedEach)
                // 1.4.28: truncated trailing text anchors at the
                // camera margin and fills its slot character-wise,
                // so the first letter does not shift with ellipsize
                // slack (long Telegram vs WhatsApp/hotspot). Short
                // text keeps rata-ujung end alignment untouched.
                var trailInkNow = trailInk
                val trailChild = compactRight.getChildAt(0)
                if (trailChild is android.widget.TextView && act.chronoBase <= 0) {
                    val slot = ((w - g.camD) / 2).coerceAtLeast(0)
                    val textArea = com.mahdiwafy.capsule.core.PillGeometryLogic
                        .trailingTextAreaPx(slot, dp(prefs.cameraMarginDp), effectiveEnd)
                    if (binder.ellipsizeTrailingToSlot(trailChild, textArea + trailInk))
                        trailInkNow = InkBounds.inkInsetPx(
                            trailChild, InkBounds.Edge.RIGHT)
                }
                compactLeft.setPadding(
                    com.mahdiwafy.capsule.core.PillGeometryLogic
                        .inkCompensatedInsetPx(effectiveEnd, leadInk), 0, 0, 0)
                compactRight.setPadding(0, 0,
                    com.mahdiwafy.capsule.core.PillGeometryLogic
                        .inkCompensatedInsetPx(effectiveEnd, trailInkNow), 0)
                lockHost(compactRow, w, g.compactH)
                animateTo(w, g.compactH, pillRadius(g.compactH))
            }
            if (swap) fadeIn(compactRow, morphOutHost)
        }
        IslandOverlay.Mode.EXPANDED -> {
            compactRow.isVisible = morphOutHost === compactRow || (!swap && morphOut === compactRow)
            privacyDot.isVisible = false // 1.3.8 anchored dot window
            setBubbles(null, if (callLeft) queuePrev else null)
            expandedHost.isVisible = true
            val topPad = if (g.landscape) dp(12) else g.compactH - dp(4)
            if (expandedId == IslandOverlay.VOLUME_ID) {
                // Volume card (portrait only here; landscape
                // volume incl. strip+expanded is the sidepill,
                // renderSide — never the notch, Wafy 2026-12-26
                // 10:36). Camera strip on top (sound left of the
                // hole, DND right), thin slider rows below;
                // swipe down expands all streams downward.
                val callActive = callActive()
                val logic = com.mahdiwafy.capsule.core.VolumeLogic
                val camStrip = g.compactH - dp(4) + dp(logic.STRIP_EXTRA_DP)
                val ew = minOf(dp(logic.LENGTH_DP), g.screenW - dp(24))
                val streams = if (volumeExpanded)
                    logic.expandedStreams(callActive, assistantStreamAvailable())
                else logic.streamsFor(callActive)
                val box: View = horizontalVolumeBox(callActive, camStripPx = camStrip)
                for (stream in streams) {
                    val c = expandedVolumeController(stream)
                    c.refreshFromSystem()
                    addTicker { c.syncFromSystem() }
                }
                addTicker { syncVolumeStrip() }
                val eh = camStrip + dp(logic.ROW_DP) * streams.size +
                    dp(logic.BOTTOM_PAD_DP)
                if (expandedHost.getChildAt(0) !== box) {
                    expandedHost.removeAllViews()
                    box.detachFromParent()
                    expandedHost.addView(box,
                        FrameLayout.LayoutParams(ew, eh, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
                } else {
                    (box.layoutParams as FrameLayout.LayoutParams).apply {
                        width = ew; height = eh
                    }
                    box.requestLayout()
                }
                applyLook(a)
                lockHost(expandedHost, ew, eh)
                if (compactRow.layoutParams.width <= 0) lockHost(compactRow, g.compactW, g.compactH)
                // Rounded-rect card radius, never eh/2 (that made
                // the dual-slider card a fat oval in 1.3.4).
                animateTo(ew, eh, dp(if (g.landscape) 22
                    else logic.RADIUS_DP).toFloat())
                if (swap) fadeIn(expandedHost, morphOutHost)
            } else if (expandedId == IslandOverlay.TOOLS_ID && input == null) {
                // Cached panel view: morph starts this frame, no rebuild.
                if (System.currentTimeMillis() - panelInfoAt > 30_000) loadPanelInfo()
                val content = cachedTools(topPad)
                panelVolume?.let { c -> c.refreshFromSystem(); addTicker { c.syncFromSystem() } }
                if (callActive()) panelCallVolume?.let { c ->
                    c.refreshFromSystem(); addTicker { c.syncFromSystem() } }
                if (expandedHost.getChildAt(0) !== content) {
                    expandedHost.removeAllViews()
                    content.detachFromParent()
                    expandedHost.addView(content, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT))
                }
                applyLook(a)
                val eh = max(cachedToolsHeight, (g.compactH * if (g.landscape) 1.5f else 2f).roundToInt())
                lockHost(expandedHost, g.expandedW, eh)
                if (compactRow.layoutParams.width <= 0) lockHost(compactRow, g.compactW, g.compactH)
                animateTo(g.expandedW, eh, dp(8) + dp(26) * prefs.roundness)
                if (swap) fadeIn(expandedHost, morphOutHost)
            } else {
                expandedHost.removeAllViews()
                val content = if (expandedId == IslandOverlay.TOOLS_ID) {
                    if (System.currentTimeMillis() - panelInfoAt > 30_000) loadPanelInfo()
                    val info = panelInfo.ifEmpty { panelInfoPlaceholders() }
                    binder.expanded { buildTools(topPad, info, prefs.tools.mapNotNull { toolCell(it) }, g.landscape, input, null) }
                } else if (expandedId == IslandOverlay.INBOX_ID) {
                    binder.expanded { buildInbox(topPad, inboxCache, inboxUnread, isLocked()) }
                } else if (expandedId == IslandOverlay.STACK_ID) {
                    binder.expanded { buildStack(topPad, stack.all.take(com.mahdiwafy.capsule.core.IslandStack.LIST_MAX), stack.primary?.id, stack.count) }
                } else if (expandedId == IslandOverlay.SIDE_STACK_ID) {
                    binder.expanded { buildStack(topPad, sideStack.all.take(com.mahdiwafy.capsule.core.IslandStack.LIST_MAX), sideStack.primary?.id, sideStack.count) }
                } else {
                    binder.expanded { buildExpanded(a!!, topPad, if (inputFor == a.id) input else null) }
                }
                // 1.4.62: explicit MATCH_PARENT — wrap_content here
                // collapsed the header text column to one character.
                expandedHost.addView(content, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT))
                val ew2 = if (g.landscape && a?.kind == Kind.SYSTEM && input == null)
                    minOf(g.expandedW, dp(300)) else g.expandedW
                val heightCap = if (g.landscape) (g.screenH * 0.8f).roundToInt() else g.screenH / 2
                content.measure(
                    View.MeasureSpec.makeMeasureSpec(ew2, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(heightCap, View.MeasureSpec.AT_MOST),
                )
                applyLook(a)
                val eh = max(content.measuredHeight, (g.compactH * if (g.landscape) 1.5f else 2f).roundToInt())
                lockHost(expandedHost, ew2, eh)
                if (compactRow.layoutParams.width <= 0) lockHost(compactRow, g.compactW, g.compactH)
                animateTo(ew2, eh, dp(8) + dp(26) * prefs.roundness)
                if (swap) fadeIn(expandedHost, morphOutHost)
            }
        }
        IslandOverlay.Mode.HIDDEN -> Unit
    }
    // Re-post/refresh of the same activity (swap=false) with no morph
    // running must not leave a stale compact/ghost layer over the card.
    if (!swap && !spring.running && !contentSpring.running && animator?.isRunning != true) finishContentFade()
    if (tickers.isNotEmpty() || sideTickers.isNotEmpty()) startTicking() else stopTicking()
}

/** Is the main host settled-blank while an activity should show? */
internal fun IslandOverlay.mainHostBlank(
    target: IslandOverlay.Mode, a: IslandActivity?,
): Boolean {
    val host = when (target) {
        IslandOverlay.Mode.COMPACT -> compactRow
        IslandOverlay.Mode.EXPANDED -> expandedHost
        else -> return false
    }
    val children = if (target == IslandOverlay.Mode.COMPACT)
        compactLeft.childCount + compactRight.childCount
    else expandedHost.childCount
    val animating = spring.running || contentSpring.running ||
        animator?.isRunning == true
    // 1.4.62: settled expanded card with a collapsed-width content
    // child (the vertical "ppppp" blank card) also repairs.
    val narrow = target == IslandOverlay.Mode.EXPANDED &&
        expandedId != IslandOverlay.VOLUME_ID &&
        com.mahdiwafy.capsule.core.BlankRenderLogic.contentTooNarrow(
            host.layoutParams?.width ?: 0,
            expandedHost.getChildAt(0)?.width ?: 0, animating)
    // Settled host / FLIP element still transformed = icon+title
    // stuck at the compact rect, card reads blank (1.4.62).
    val stuck = com.mahdiwafy.capsule.core.BlankRenderLogic.transformStuck(
            host.translationX, host.translationY, host.scaleX, host.scaleY, animating) ||
        flips.any { f -> f.view.parent != null &&
            com.mahdiwafy.capsule.core.BlankRenderLogic.transformStuck(
                f.view.translationX, f.view.translationY,
                f.view.scaleX, f.view.scaleY, animating) }
    return narrow || stuck || com.mahdiwafy.capsule.core.BlankRenderLogic.needsRepair(
        activityPresent = a != null || IslandOverlay.isPanel(expandedId),
        showing = true,
        hostVisible = host.isVisible && root.visibility == View.VISIBLE,
        hostAlpha = host.alpha,
        childCount = children,
        artworkRecycled = a?.image?.isRecycled == true,
        animationRunning = animating,
    )
}

/** Is the sidepill host settled-blank while an activity should show? */
internal fun IslandOverlay.sideHostBlank(a: IslandActivity?): Boolean {
    val volume = expandedId == IslandOverlay.VOLUME_ID
    val host = if (volume) sideVolumeBox else sideCol
    val children = if (volume) (sideVolumeBox?.childCount ?: 0)
        else sideTop.childCount + sideBottom.childCount
    return com.mahdiwafy.capsule.core.BlankRenderLogic.needsRepair(
        activityPresent = a != null || volume,
        showing = geo.landscape,
        hostVisible = host?.isVisible == true &&
            sideWrap.visibility == View.VISIBLE,
        hostAlpha = minOf(host?.alpha ?: 0f, sideWrap.alpha),
        childCount = children,
        artworkRecycled = a?.image?.isRecycled == true,
        animationRunning = sideSpring.running || sideContentSpring.running ||
            sideAnimator?.isRunning == true,
    )
}

internal fun IslandOverlay.scheduleBlankWatchdog() {
    handler.removeCallbacks(blankWatchdog)
    handler.postDelayed(blankWatchdog,
        com.mahdiwafy.capsule.core.BlankRenderLogic.CHECK_DELAY_MS)
}

/**
 * Safe re-render watchdog (1.4.61): 700ms after a refresh, if an
 * activity should be showing but its settled host is blank
 * (invisible / alpha < 1 with no spring running / no children /
 * recycled artwork), finish any stuck fade, clear the render
 * sigs and rebind once. Capped per shown item; healthy resets.
 */
internal fun IslandOverlay.checkBlankRender() {
    if (!attached || input != null || previewActive) return
    val mainA = when (mode) {
        IslandOverlay.Mode.EXPANDED ->
            expandedId?.let { IslandRepository.get(it) } ?: primary
        IslandOverlay.Mode.COMPACT -> primary
        else -> null
    }
    val mainBlank = (mode == IslandOverlay.Mode.COMPACT ||
        mode == IslandOverlay.Mode.EXPANDED) && mainHostBlank(mode, mainA)
    val sideA = if (geo.landscape) sidePrimary?.takeIf { expandedId != it.id } else null
    val sideBlank = geo.landscape &&
        (sideA != null || expandedId == IslandOverlay.VOLUME_ID) &&
        sideHostBlank(sideA)
    if (!mainBlank && !sideBlank) {
        blankWatchdogKey = ""; blankWatchdogAttempts = 0; return
    }
    val key = "$mode|$expandedId|${mainA?.id}|${sideA?.id}"
    if (key != blankWatchdogKey) {
        blankWatchdogKey = key; blankWatchdogAttempts = 0
    }
    if (!com.mahdiwafy.capsule.core.BlankRenderLogic.mayRepair(blankWatchdogAttempts)) return
    blankWatchdogAttempts++
    // Unstick fades first (alpha/visibility identity), then force
    // a full rebind by clearing every render signature.
    finishContentFade(); finishSideFade()
    resetMorphView(compactRow); resetMorphView(expandedHost)
    sideCol.alpha = 1f; sideWrap.alpha = 1f
    sideVolumeBox?.alpha = 1f
    lastSig = ""; lastKey = ""; sideSig = ""; sideLayoutSig = ""
    refresh(force = true)
}
