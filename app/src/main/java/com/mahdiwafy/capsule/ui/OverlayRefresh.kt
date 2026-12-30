package com.mahdiwafy.capsule.ui

import com.mahdiwafy.capsule.core.CustomizePreviewLogic
import androidx.core.view.isVisible
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind

/**
 * Core refresh state machine: stack selection, portrait/landscape classification, render dispatch. Extension function on IslandOverlay, extracted mechanically — same code, no behavior change.
 */
internal fun IslandOverlay.refresh(force: Boolean = false) {
    if (!attached) return
    val orientationChanged = syncOrientation()
    updateAnchoredDot()
    if (input != null && !force && !orientationChanged) return // don't rebuild while the user is typing
    // Forget dismissals for activities that are gone, so the next one with the same
    // id/hash (e.g. the next call from the same person) is not born dismissed.
    val visible = IslandRepository.activities.value.values
        .filter { isVisible(it) }
        .sortedWith(compareByDescending<IslandActivity> { com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(it.kind, it.incoming, it.priority) }.thenByDescending { it.updatedAt }.thenBy { it.id })
    // A new call takes the island back from whatever the user switched to.
    preferredId = com.mahdiwafy.capsule.core.IslandStack.keepPreferred(preferredId, visible, previousIds, { it.id }, { (it.kind == Kind.CALL && it.incoming) || (it.peek && it.kind == Kind.MESSAGE) })
    // Poni24: the shown activity is sticky. Periodic updates (timer tick,
    // download progress, reconcile re-adding state) used to re-sort by
    // updatedAt and rotate the island every second or two. Keep showing
    // the current one unless a brand-new call/message peek or a brand-new
    // higher-priority activity legitimately takes over, or it goes away.
    if (preferredId == null) {
        val shown = visible.firstOrNull { it.id == shownPrimaryId }
        val takeover = visible.any { it.id != shownPrimaryId &&
            // 1.4.60: a follow-up in the same chat reuses the notification
            // id, so "brand-new id" never fired and the sticky shown
            // activity (music/timer/system) kept the island; a fresh
            // message peek (updatedAt moves only on changed peek) takes over.
            ((it.peek && shown != null && it.updatedAt > shown.updatedAt &&
                com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(it.kind, it.incoming, it.priority) >
                com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(shown.kind, shown.incoming, shown.priority)) ||
                (it.peek && it.kind == Kind.MESSAGE && it.updatedAt > (shown?.updatedAt ?: 0L)) ||
                (it.id !in previousIds && ((it.kind == Kind.CALL && it.incoming) || (it.peek && it.kind == Kind.MESSAGE) ||
                (shown != null && com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(it.kind, it.incoming, it.priority) > com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(shown.kind, shown.incoming, shown.priority))))) }
        if (shown != null && !takeover) preferredId = shown.id
    }
    // The user's ongoing choice survives periodic updates from the others (a recorder
    // re-posting every second must not steal the camera pill back); only a brand-new
    // call takes it over, same rule as the main island.
    val ongoingVisible = visible.filter {
        com.mahdiwafy.capsule.core.CallPeekLogic.showsInIslandCompact(it.kind, it.incoming) }
    sidePreferredId = com.mahdiwafy.capsule.core.IslandStack.keepPreferred(sidePreferredId, ongoingVisible, previousIds, { it.id }, { (it.kind == Kind.CALL && it.incoming) || (it.peek && it.kind == Kind.MESSAGE) })
    if (sidePreferredId == null) {
        val shownSide = ongoingVisible.firstOrNull { it.id == shownSideId }
        val sideTakeover = ongoingVisible.any { it.id !in previousIds && it.id != shownSideId &&
            ((it.kind == Kind.CALL && it.incoming) || (shownSide != null && com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(it.kind, it.incoming, it.priority) > com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(shownSide.kind, shownSide.incoming, shownSide.priority))) }
        if (shownSide != null && !sideTakeover) sidePreferredId = shownSide.id
    }
    previousIds = visible.mapTo(HashSet()) { it.id }
    // A RINGING call is priority number one: ordinary notifications must
    // not take over peek/expanded/compact (a WhatsApp group message once
    // pushed the ringing call off the island). An ACTIVE call is
    // different (1.3.4): it keeps the main spot and the side pill, but
    // important notifications peek briefly over it and then the island
    // returns to the call, with the queue circle beside the call
    // showing what is waiting. Before, any call filtered notifications
    // out entirely, so nothing surfaced during a long call.
    val call = visible.firstOrNull { it.kind == Kind.CALL }
    activeCall = call?.takeIf { !it.incoming }
    if (call == null || !call.incoming) callShrunkId = null
    if (call != null) {
        if (call.incoming) sidePreferredId = call.id // answered call: ordinary ongoing, no forced side spot (1.4.1)
        if (call.incoming) {
            preferredId = call.id
            stickyPeekId = call.id
            if (callShrunkId != call.id && expandedId != call.id) {
                // Ringing opens expanded first (priority one), then shrinks to the
                // compact call after a reasonable peek instead of staying huge.
                expandedId = call.id
                rescheduleCollapse(callPeekMs())
            }
        }
        // 1.4.62: an active call is NOT forced primary. Forcing
        // preferredId=call whenever it was null overrode the sorted
        // ladder (message 95 / system 90 / navigation 80 all lost to
        // the 45 call in compact, queue and circle) — keepPreferred
        // clears preferredId exactly when a fresh message arrives, so
        // the call took the island back in the same refresh and the
        // message never got its time. With no preference the arrange
        // below picks the ladder winner; the call is resting primary
        // only when nothing above it is showing, and returns by
        // itself when the peek above it expires/dismisses.
    }
    // Landscape splits the island in two: app notifications go to the top poni,
    // ongoing activities (music, timer, navigation, call…) stay at the side camera.
    // Ringing: the poni is the call's alone. Active call: important
    // notifications peek in the poni while the call stays on the side.
    val mainVisible = visible.filter {
        com.mahdiwafy.capsule.core.CallPeekLogic.showsInMain(
            it.kind, geo.landscape,
            ringingCall = call?.incoming == true,
            activeCall = call != null && !call.incoming)
    }
    stack = com.mahdiwafy.capsule.core.IslandStack.arrange(mainVisible, preferredId) { it.id }
    primary = stack.primary
    shownPrimaryId = primary?.id
    secondary = stack.bubble
    sideStack = com.mahdiwafy.capsule.core.IslandStack.arrange(ongoingVisible, sidePreferredId) { it.id }
    sidePrimary = if (geo.landscape) sideStack.primary else null
    shownSideId = sideStack.primary?.id
    if (expandedId == IslandOverlay.STACK_ID && stack.count < 2) expandedId = null
    if (expandedId == IslandOverlay.SIDE_STACK_ID && sideStack.count < 2) expandedId = null

    // A sticky peek (incoming call) closes as soon as it is no longer a peek (answered / ended).
    stickyPeekId?.let { id ->
        val a = visible.firstOrNull { it.id == id }
        if (a == null || !a.incoming) {
            stickyPeekId = null; callShrunkId = null
            if (expandedId == id) expandedId = null
        }
    }
    val exp = expandedId
    val expActivity = if (exp != null && !IslandOverlay.isPanel(exp)) visible.firstOrNull { it.id == exp } else null
    if (exp != null && !IslandOverlay.isPanel(exp) && expActivity == null && exp != IslandOverlay.PREVIEW_ID) expandedId = null
    // Drop interaction holds for notifications that are gone or no longer
    // expanded (e.g. a call took the island), so expiry cannot leak and a
    // later re-post with the same id is not born timer-proof.
    userExpandedNotificationId?.let { id ->
        if (expandedId != id) {
            userExpandedNotificationId = null
            if (touchHeldNotificationId != id) {
                val a = IslandRepository.get(id)
                releaseNotificationHold(id, if (a != null) previewMsFor(a) + prefs.pillSeconds * 1000L else 0L)
            }
        }
    }
    touchHeldNotificationId?.let { id ->
        if (IslandRepository.get(id) == null) {
            touchHeldNotificationId = null
            IslandRepository.release(id)
        }
    }

    // 1.4.5 customization preview: the sample activity takes the
    // island with real geometry while a customization page is open.
    // A ringing call always wins; a real peek that already took the
    // island keeps it until it collapses (previewSuspendedFor), then
    // the preview returns. Real activities stay in the repository
    // untouched, so nothing is lost behind the preview.
    val pm = previewMode
    if (pm != null) {
        val suspended = previewSuspendedFor
        if (suspended != null && IslandRepository.get(suspended) == null)
            previewSuspendedFor = null
        if (!CustomizePreviewLogic.previewYields(
                ringingCall = call?.incoming == true,
                suspendedForRealPeek = previewSuspendedFor != null &&
                    (expandedId == previewSuspendedFor ||
                        (geo.landscape && primary?.id == previewSuspendedFor)))) {
            previewSuspendedFor = null
            val (target, act) = applyPreviewState(pm)
            render(target, act)
            renderSide()
            scheduleBlankWatchdog()
            return
        }
    }

    // Landscape poni: a peek expands from the top edge, then shrinks back to a small
    // compact notch that stays while the notification/activity is still active, so it
    // can be tapped open again. Only the idle pill stays hidden in landscape.
    val target = when {
        hiddenByEnvironment() -> IslandOverlay.Mode.HIDDEN
        // Landscape volume (compact AND expanded, strip
        // included) lives in the sidepill at the physical
        // camera — never the notch (Wafy 2026-12-26 10:36;
        // 1.4.40 wrongly put the strip in the notch).
        geo.landscape && expandedId == IslandOverlay.VOLUME_ID -> IslandOverlay.Mode.HIDDEN
        IslandOverlay.isPanel(expandedId) -> IslandOverlay.Mode.EXPANDED
        expActivity != null -> IslandOverlay.Mode.EXPANDED
        primary != null -> IslandOverlay.Mode.COMPACT
        geo.landscape -> IslandOverlay.Mode.HIDDEN
        prefs.showIdle || prefs.calibrate -> IslandOverlay.Mode.IDLE
        else -> IslandOverlay.Mode.HIDDEN
    }
    render(target, if (target == IslandOverlay.Mode.EXPANDED) expActivity else primary)
    renderSide()
    scheduleBlankWatchdog()
}

