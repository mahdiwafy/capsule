package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import com.mahdiwafy.capsule.core.CustomizePreview
import com.mahdiwafy.capsule.core.Haptics
import android.os.SystemClock
import androidx.core.view.isVisible
import com.mahdiwafy.capsule.core.ActionStyle
import com.mahdiwafy.capsule.core.IslandDebug
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind

/**
 * Expand/collapse timing, notification holds, call decline, bounce. collapse()/onPeek() stay in IslandOverlay.kt (public API). Extension functions, extracted mechanically — same code, no behavior change.
 */
/** Hide a notification island now (shade notification untouched, like portrait dismiss). */
internal fun IslandOverlay.dismissIsland(a: IslandActivity) {
    if (isPreviewId(a.id)) { haptic(Haptics.Moment.TAP); refresh(force = true); return }
    IslandRepository.dismiss(a.id, a.contentHash)
    if (expandedId == a.id) expandedId = null
    if (userExpandedNotificationId == a.id) userExpandedNotificationId = null
    if (touchHeldNotificationId == a.id) touchHeldNotificationId = null
    IslandRepository.release(a.id)
    stickyPeekId = null
    handler.removeCallbacks(collapseRunnable)
    collapseDeadlineUptime = 0L
    haptic(Haptics.Moment.DISMISS); refresh()
}

/** The notification currently shown as poni (compact or expanded), if any. */
internal fun IslandOverlay.poniActivity(): IslandActivity? {
    if (!geo.landscape || input != null) return null
    return when (mode) {
        IslandOverlay.Mode.COMPACT -> primary?.takeIf { isNotification(it) && !isPreviewId(it.id) }
        IslandOverlay.Mode.EXPANDED -> expandedId?.let { IslandRepository.get(it) }?.takeIf { isNotification(it) }
        else -> null
    }
}

/**
 * Swipe up while RINGING silences the call (1.4.63, Wafy): ringtone
 * + vibration stop at once, the call itself keeps ringing quietly
 * and stays visible with a clear Silenced state — never rejected.
 * Decline remains the expanded card's own button. From expanded,
 * silencing also shrinks to the compact silenced pill (the gesture
 * still puts the card away); a second swipe-up on the silenced
 * compact does nothing (GestureLogic COLLAPSE on a compact = no-op
 * in the callers), it never declines.
 */
internal fun IslandOverlay.silenceRingingCall(a: IslandActivity) {
    com.mahdiwafy.capsule.core.CallSilencer.silence(ctx, a)
    haptic(Haptics.Moment.DISMISS)
    if (mode == IslandOverlay.Mode.EXPANDED && expandedId == a.id) collapse()
    else refresh()
}

/**
 * The one global swipe-up (1.4.63): clear what is shown (compact or
 * expanded, island/notch; sidepill outward is the same gesture
 * rotated). Ringing silences, active call/panel only collapse.
 * Sideways never reaches here — it only switches queue.
 */
internal fun IslandOverlay.swipeUpAction(a: IslandActivity?, isPanel: Boolean = false) {
    when (com.mahdiwafy.capsule.core.GestureLogic.upAction(
        a?.kind, a?.incoming == true, a?.silenced == true, isPanel)) {
        com.mahdiwafy.capsule.core.GestureLogic.UpAction.CLEAR ->
            if (a != null) dismissAndAdvance(a)
        com.mahdiwafy.capsule.core.GestureLogic.UpAction.SILENCE_CALL ->
            if (a != null) silenceRingingCall(a)
        com.mahdiwafy.capsule.core.GestureLogic.UpAction.COLLAPSE -> {
            haptic(Haptics.Moment.COLLAPSE); collapse()
        }
        com.mahdiwafy.capsule.core.GestureLogic.UpAction.NONE -> Unit
    }
}

internal fun IslandOverlay.bounce() {
    if (reducedMotion()) return
    // Kick the spring out and let it settle back: same physics as the morph.
    if (!bounceSpring.running) bounceSpring.snap(1f)
    bounceSpring.animateTo(1.08f, response = 0.18f, dampingRatio = 0.9f, speed = prefs.animSpeed) {
        bounceSpring.animateTo(1f, response = 0.42f, dampingRatio = 0.62f, speed = prefs.animSpeed)
    }
}

/** Notification currently shown in the main island/poni, compact or expanded. */
internal fun IslandOverlay.shownNotification(): IslandActivity? = when (mode) {
    IslandOverlay.Mode.EXPANDED -> expandedId?.let { IslandRepository.get(it) }?.takeIf { isNotification(it) }
    IslandOverlay.Mode.COMPACT -> primary?.takeIf { isNotification(it) && !isPreviewId(it.id) }
    else -> null
}

internal fun IslandOverlay.previewMsFor(a: IslandActivity): Long =
    if (a.peekMs > 0) a.peekMs else prefs.peekSeconds * 1000L

/** Push expiry out while held, then release so expiry re-arms from the new deadline. */
internal fun IslandOverlay.releaseNotificationHold(id: String, extendMs: Long = 0L) {
    if (extendMs > 0) {
        IslandRepository.get(id)?.let { a ->
            if (a.expiresAt > 0) {
                val until = System.currentTimeMillis() + extendMs
                if (until > a.expiresAt) {
                    IslandRepository.upsert(a.copy(peek = false, expiresAt = until))
                }
            }
        }
    }
    IslandRepository.release(id)
}

/** Clear a user-opened notification hold (another surface is taking over). */
internal fun IslandOverlay.clearUserExpandedNotification(extend: Boolean = true) {
    val id = userExpandedNotificationId ?: return
    userExpandedNotificationId = null
    if (touchHeldNotificationId == id) return // finger still down; endNotificationTouch releases
    val a = IslandRepository.get(id)
    releaseNotificationHold(id, if (extend && a != null) previewMsFor(a) + prefs.pillSeconds * 1000L else 0L)
}

/** Finger down / dragging on a notification: preview timer and expiry pause. */
internal fun IslandOverlay.beginNotificationTouch() {
    val a = shownNotification() ?: return
    if (touchHeldNotificationId == a.id) return
    touchHeldNotificationId?.let { old ->
        if (old != userExpandedNotificationId) releaseNotificationHold(old)
    }
    touchHeldNotificationId = a.id
    IslandRepository.hold(a.id)
    handler.removeCallbacks(collapseRunnable)
    collapseDeadlineUptime = 0L
}

/**
 * Finger released. A notification the user opened stays expanded until they
 * shrink/dismiss it or tap outside. An auto-peek that was merely touched
 * gets a fresh full preview countdown from release, never an instant vanish.
 */
internal fun IslandOverlay.endNotificationTouch() {
    val id = touchHeldNotificationId ?: return
    touchHeldNotificationId = null
    val a = IslandRepository.get(id)
    when {
        a == null -> IslandRepository.release(id)
        userExpandedNotificationId == id && expandedId == id -> Unit // still user-opened; hold stays
        expandedId == id && isNotification(a) -> {
            val preview = previewMsFor(a)
            releaseNotificationHold(id, preview + prefs.pillSeconds * 1000L)
            scheduleCollapse(preview)
        }
        primary?.id == id && mode == IslandOverlay.Mode.COMPACT && isNotification(a) ->
            releaseNotificationHold(id, previewMsFor(a) + prefs.pillSeconds * 1000L)
        else -> releaseNotificationHold(id, previewMsFor(a) + prefs.pillSeconds * 1000L)
    }
}

internal fun IslandOverlay.expand(id: String, userInitiated: Boolean = true) {
    // A ringing call owns the island until it is answered/rejected/ended.
    if (stickyPeekId != null && id != stickyPeekId) return
    if (id == IslandOverlay.TOOLS_ID) loadPanelInfo()
    if (id != IslandOverlay.VOLUME_ID) volumeExpanded = false
    expandedId = id
    val a = IslandRepository.get(id)
    when {
        a != null && a.kind == Kind.CALL && a.incoming -> {
            clearUserExpandedNotification()
            stickyPeekId = id
            callShrunkId = null
            rescheduleCollapse(callPeekMs())
        }
        a != null && isNotification(a) && userInitiated -> {
            // User opened it: hold expiry and run no preview timer at all.
            if (userExpandedNotificationId != id) clearUserExpandedNotification()
            userExpandedNotificationId = id
            IslandRepository.hold(id)
            stickyPeekId = null
            handler.removeCallbacks(collapseRunnable)
            collapseDeadlineUptime = 0L
        }
        a != null && isNotification(a) -> {
            // Rose automatically (next in queue): fresh full preview timer.
            clearUserExpandedNotification()
            stickyPeekId = null
            scheduleCollapse(previewMsFor(a))
        }
        else -> {
            clearUserExpandedNotification()
            stickyPeekId = null
            rescheduleCollapse()
        }
    }
    refresh()
}

internal fun IslandOverlay.scheduleCollapse(ms: Long) {
    handler.removeCallbacks(collapseRunnable)
    val timeout = a11yTimeout(ms)
    collapseDeadlineUptime = SystemClock.uptimeMillis() + timeout
    handler.postDelayed(collapseRunnable, timeout)
}

internal fun IslandOverlay.rescheduleCollapse(ms: Long = 10_000) {
    // A touched / user-opened notification must not be timed out from
    // under the user by unrelated reschedule calls.
    val exp = expandedId
    if (exp != null && (exp == touchHeldNotificationId || exp == userExpandedNotificationId)) {
        handler.removeCallbacks(collapseRunnable)
        collapseDeadlineUptime = 0L
        return
    }
    scheduleCollapse(ms)
}

/** HIG: minimise time-boxed UI. Honour Android's "Time to take action" accessibility setting. */
internal fun IslandOverlay.a11yTimeout(ms: Long): Long = try {
    ctx.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        ?.getRecommendedTimeoutMillis(ms.toInt(), android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT or
            android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS)?.toLong()?.coerceAtLeast(ms) ?: ms
} catch (e: Exception) { ms }

/** "Remove animations" (or a 0 animator scale) is on. */
internal fun IslandOverlay.reducedMotion(): Boolean =
    !android.animation.ValueAnimator.areAnimatorsEnabled() ||
        android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** How long a ringing call stays expanded before shrinking to compact call. */
internal fun IslandOverlay.callPeekMs(): Long = maxOf(prefs.peekSeconds * 1000L, 8_000L)

internal fun IslandOverlay.collapse() {
    // 1.4.8: swipe-up/tap-outside on the Panel preview dismisses
    // the preview panel itself; it must not reopen on refresh.
    if (previewMode == CustomizePreview.Mode.BEHAVIOUR &&
        expandedId == IslandOverlay.TOOLS_ID) {
        previewPanelDismissed = true
        handler.removeCallbacks(previewPanelTimeout)
        expandedId = null; lastSig = ""; refresh(force = true); return
    }
    panelViaShake = false
    volumeExpanded = false // hide always resets to compact (1.4.40)
    handler.removeCallbacks(collapseRunnable)
    collapseDeadlineUptime = 0L
    val wasInput = input != null
    // Shrinking a ringing call lands on the compact call (answer button +
    // swipe-up silence stay reachable); it does not dismiss it and refresh
    // must not reopen it.
    val expA = expandedId?.let { IslandRepository.get(it) }
    if (expA != null && expA.kind == Kind.CALL && expA.incoming) {
        callShrunkId = expA.id
        stickyPeekId = expA.id
    } else {
        stickyPeekId = null
    }
    if (expA != null && isNotification(expA)) {
        val wasHeld = userExpandedNotificationId == expA.id ||
            touchHeldNotificationId == expA.id || inputFor == expA.id
        if (userExpandedNotificationId == expA.id) userExpandedNotificationId = null
        if (touchHeldNotificationId == expA.id) touchHeldNotificationId = null
        // Held long past its original expiry: give the compact form a
        // normal grace period instead of vanishing the moment it shrinks.
        releaseNotificationHold(expA.id, if (wasHeld) previewMsFor(expA) + prefs.pillSeconds * 1000L else 0L)
    }
    expandedId = null
    if (wasInput) endInput()
    // 1.3.7: a finished peek shrinks to its own compact form and
    // STAYS there (call circle at the far left) until the
    // notification expires or is dismissed — the 1.3.6 460ms timer
    // then handed the island back to the call and displaced a
    // still-live notification. On expiry/dismiss refresh() makes
    // the active call the resting primary again and it morphs
    // back from the left circle with the normal spring.
    if (expA != null && isNotification(expA)) preferredId = expA.id
    refresh(force = true)
}

internal fun IslandOverlay.onPeek(id: String) {
    if (attached) syncOrientation()
    IslandDebug.lastPeek = "$id (blocked)"
    if (input != null) return
    val a = IslandRepository.get(id) ?: return
    // 1.4.5: messages arriving during customization preview are
    // held so they cannot expire unseen behind it (released with
    // a fresh grace when the page closes).
    if (previewActive && (a.kind == Kind.MESSAGE || a.kind == Kind.GENERIC)) {
        previewHeldIds += id; IslandRepository.hold(id)
    }
    // Ringing calls pop even when preview peeks are turned off.
    // 1.3.6 poni restore: a landscape notification's compact poni is
    // its resting surface (tap to expand), not an auto-peek, so the
    // peek toggle must not swallow it — that is how the poni
    // vanished while the side pill kept working.
    val landscapePoni = geo.landscape && isNotification(a)
    if (!prefs.peek && !(a.kind == Kind.CALL && a.incoming) && !landscapePoni) return
    if (!isVisible(a)) {
        // Remember foreground-suppressed peeks so leaving the app replays them.
        if (foregroundSuppressionApplies(a)) suppressedPeekIds += id
        return
    }
    if (hiddenByEnvironment() && a.kind != Kind.CALL) return
    // Ringing call: nothing peeks over it. Active call (1.3.4):
    // important notifications peek briefly, generic ones only queue.
    val calls = IslandRepository.activities.value.values
        .filter { it.kind == Kind.CALL && isVisible(it) }
    val activeCall = calls.firstOrNull { !it.incoming }
    if (!com.mahdiwafy.capsule.core.CallPeekLogic.canPeek(
            a.kind, calls.any { it.incoming }, activeCall != null)) return
    // 1.4.5: a real peek takes the island from the customization
    // preview (ringing already yields in refresh); the preview
    // returns when the peek collapses/expires. Nothing is dropped.
    if (previewActive && !(a.kind == Kind.CALL && a.incoming)) {
        previewSuspendedFor = id
        if (isPreviewId(expandedId) || IslandOverlay.isPanel(expandedId)) expandedId = null
    }
    IslandDebug.lastPeek = "$id ${a.kind}"
    // Landscape: ongoing activities peek at the side camera only; the poni is for
    // app notifications (and incoming calls, which need their buttons).
    if (geo.landscape && !isNotification(a) && a.kind != Kind.CALL) { refresh(); return }
    // 1.4.61 auto-expand audit: GENERIC never pops open by itself
    // (priority 10; "Pop open" promises messages and calls). It
    // rests compact / in the queue circle until tapped. A changed
    // re-post therefore cannot re-expand it either.
    if (!com.mahdiwafy.capsule.core.CallPeekLogic.autoExpandsOnPeek(a.kind, a.incoming, geo.landscape) &&
        !geo.landscape) { refresh(); return }
    // Don't steal the island from something the user opened themselves (except calls).
    // Over an active call, a fresh important peek may replace the
    // previous auto-peek (Discord firing repeatedly) and may cover the
    // expanded call card; it returns to the call after the preview.
    // 1.4.62: a fresh peek replaces any expanded card below it in
    // the ladder (active call 45 above all, also expanded
    // media/navigation/timer/panel) for its peek window, then the
    // island returns to what was there. The old guard only replaced
    // an expanded call/panel/notification while an active call was
    // up, so a message arriving over any other expanded card — or
    // with no call at all — was dropped and never got its time.
    // A notification the user opened / is touching still wins.
    val expandedAct = expandedId?.takeIf { it != id && !IslandOverlay.isPanel(it) }
        ?.let { IslandRepository.get(it) }
    val replacingExpanded = expandedId != null && expandedId != id &&
        com.mahdiwafy.capsule.core.PriorityLogic.peekMayReplaceExpanded(
            a.kind, a.incoming, a.priority,
            expandedAct?.kind, expandedAct?.incoming == true,
            expandedAct?.priority ?: 0,
            IslandOverlay.isPanel(expandedId),
            userExpandedNotificationId != null, touchHeldNotificationId != null)
    if (expandedId != null && expandedId != id && stickyPeekId == null &&
        a.kind != Kind.CALL && !replacingExpanded && !landscapePoni) return
    // A poni notification replaces a transient panel (volume/tools)
    // instead of being dropped behind it; a user-opened notification
    // or ringing call still owns the island.
    if (landscapePoni && expandedId != null && expandedId != id &&
        (userExpandedNotificationId != null || stickyPeekId != null)) return
    // 1.3.8: a re-post of the already-expanded activity must not
    // restart the morph/collapse timer (expanded repeating in video).
    if (expandedId == id) { refresh(); return }
    // A re-post of the notification under the user's finger / opened by
    // them must not restart the preview timer or drop the hold.
    if (expandedId == id && (touchHeldNotificationId == id || userExpandedNotificationId == id)) {
        refresh(); return
    }
    if (geo.landscape && isNotification(a)) {
        // Landscape: a notification peek stays compact in the poni; it only
        // expands when the user taps it. (A ringing call still opens
        // expanded below so answer/decline are clear.) The repository
        // expiry (preview + grace) bounds how long the compact poni stays.
        preferredId = id
        if (expandedId == id || IslandOverlay.isPanel(expandedId)) expandedId = null
        stickyPeekId = null
        // 1.3.7: stays in the poni until expiry/dismiss; the active
        // call is the far-left circle meanwhile (side pill yields).
        refresh()
        return
    }
    if (a.kind == Kind.CALL) clearUserExpandedNotification()
    expandedId = id
    handler.removeCallbacks(collapseRunnable)
    collapseDeadlineUptime = 0L
    if (a.kind == Kind.CALL && a.incoming) {
        stickyPeekId = id
        callShrunkId = null
        scheduleCollapse(callPeekMs())
    } else if (a.peekMs > 0) {
        stickyPeekId = null
        scheduleCollapse(a.peekMs)
    } else if (activeCall != null) {
        // Timed peek over the active call: collapse returns the
        // island to the compact call (preferredId never moved).
        stickyPeekId = null
        scheduleCollapse(previewMsFor(a))
    } else {
        stickyPeekId = id
    }
    refresh()
}

