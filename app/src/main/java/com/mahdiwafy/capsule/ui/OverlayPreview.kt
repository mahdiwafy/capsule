package com.mahdiwafy.capsule.ui

import com.mahdiwafy.capsule.core.CustomizePreview
import com.mahdiwafy.capsule.core.CustomizePreviewLogic
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Prefs

/**
 * Customization preview state applied to the real overlay (real punch-hole preview). Extension functions on IslandOverlay, extracted mechanically — same code, no behavior change.
 */
/** Point the island at the preview sample; returns render target. */
internal fun IslandOverlay.applyPreviewState(pm: CustomizePreview.Mode): Pair<IslandOverlay.Mode, IslandActivity?> {
    val rawForm = CustomizePreviewLogic.form(
        pm, previewFocus, prefs.volumeSliderStyle)
    // Panel preview is transient (1.4.8): after its brief show,
    // or once dismissed, the sample rests compact so the
    // settings controls above stay reachable.
    val form = if (rawForm == CustomizePreviewLogic.Form.PANEL &&
        (previewPanelDismissed ||
            System.currentTimeMillis() - previewPanelShownAt > IslandOverlay.PREVIEW_PANEL_MS))
        CustomizePreviewLogic.Form.COMPACT else rawForm
    previewPlainIdle = form == CustomizePreviewLogic.Form.PLAIN_IDLE
    activeCall = null
    // Landscape queue beside the notch is a second notification;
    // portrait queue beside the pill is the ongoing sample.
    val main = when {
        previewSwapped && geo.landscape -> previewNotchQueue
        previewSwapped -> previewQueue
        else -> previewMain
    }
    val queue = when {
        geo.landscape -> if (previewSwapped) previewMain else previewNotchQueue
        previewSwapped -> previewMain
        else -> previewQueue
    }
    // Landscape (real or forced): ongoing sample at the side
    // camera with its own queue circle, poni sample on top.
    if (geo.landscape) {
        sideStack = com.mahdiwafy.capsule.core.IslandStack(
            previewQueue, previewSideQueue, 0,
            listOf(previewQueue, previewSideQueue))
        sidePrimary = previewQueue
        shownSideId = previewQueue.id
    } else {
        sidePrimary = null; shownSideId = null
    }
    return when (form) {
        CustomizePreviewLogic.Form.IDLE,
        CustomizePreviewLogic.Form.PLAIN_IDLE -> {
            expandedId = null; primary = null; secondary = null
            stack = com.mahdiwafy.capsule.core.IslandStack(null, null, 0, emptyList())
            shownPrimaryId = null
            IslandOverlay.Mode.IDLE to null
        }
        CustomizePreviewLogic.Form.EXPANDED -> {
            expandedId = IslandOverlay.PREVIEW_ID
            primary = main; secondary = queue
            stack = com.mahdiwafy.capsule.core.IslandStack(
                main, queue, 0, listOf(main, queue))
            shownPrimaryId = main.id
            IslandOverlay.Mode.EXPANDED to main
        }
        CustomizePreviewLogic.Form.VOLUME -> {
            expandedId = IslandOverlay.VOLUME_ID
            primary = main; secondary = queue
            stack = com.mahdiwafy.capsule.core.IslandStack(
                main, queue, 0, listOf(main, queue))
            shownPrimaryId = main.id
            // Real landscape volume lives in the side pill; the
            // poni stays hidden (renderSide draws the sliders).
            if (geo.landscape) IslandOverlay.Mode.HIDDEN to null else IslandOverlay.Mode.EXPANDED to main
        }
        CustomizePreviewLogic.Form.PANEL -> {
            expandedId = IslandOverlay.TOOLS_ID
            primary = main; secondary = queue
            stack = com.mahdiwafy.capsule.core.IslandStack(
                main, queue, 0, listOf(main, queue))
            shownPrimaryId = main.id
            IslandOverlay.Mode.EXPANDED to main
        }
        CustomizePreviewLogic.Form.COMPACT -> {
            // User tapped the sample open: stay expanded until the
            // collapse timer / a slider drag returns it to compact.
            val userExpanded = expandedId == IslandOverlay.PREVIEW_ID
            if (!userExpanded && IslandOverlay.isPanel(expandedId)) expandedId = null
            primary = main; secondary = queue
            stack = com.mahdiwafy.capsule.core.IslandStack(
                main, queue, 0, listOf(main, queue))
            shownPrimaryId = main.id
            if (userExpanded) IslandOverlay.Mode.EXPANDED to main else IslandOverlay.Mode.COMPACT to main
        }
    }
}

internal fun IslandOverlay.onCustomizePreviewChanged() {
    val newMode = CustomizePreview.mode
    val newFocus = CustomizePreview.focusKey
    val modeChanged = newMode != previewMode
    if (newMode != null && !previewSaved) {
        // Remember what the island was doing; restored on exit so a
        // real expanded card / queue choice is not lost.
        savedExpandedId = expandedId; savedPreferredId = preferredId
        savedSidePreferredId = sidePreferredId; previewSaved = true
        previewSwapped = false
    }
    if (modeChanged) previewSwapped = false
    // Dragging a slider returns an expanded sample to the form the
    // page previews (compact pill / poni / volume), live.
    if (newFocus != null && expandedId == IslandOverlay.PREVIEW_ID &&
        newMode != CustomizePreview.Mode.POPUP) expandedId = null
    val enteringBehaviour = newMode == CustomizePreview.Mode.BEHAVIOUR &&
        (modeChanged || newFocus == Prefs.VOLUME_SLIDER_STYLE)
    if (enteringBehaviour) {
        previewPanelDismissed = false
        previewPanelShownAt = System.currentTimeMillis()
        handler.removeCallbacks(previewPanelTimeout)
        handler.postDelayed(previewPanelTimeout, IslandOverlay.PREVIEW_PANEL_MS)
    }
    if (newMode == null) handler.removeCallbacks(previewPanelTimeout)
    previewMode = newMode; previewFocus = newFocus
    if (newMode == null) {
        previewSuspendedFor = null; previewPlainIdle = false
        // Held messages get a fresh preview+pill grace on exit.
        val held = previewHeldIds.toList(); previewHeldIds.clear()
        held.forEach {
            releaseNotificationHold(it,
                prefs.peekSeconds * 1000L + prefs.pillSeconds * 1000L)
        }
        if (previewSaved) {
            expandedId = savedExpandedId?.takeIf {
                IslandOverlay.isPanel(it) || IslandRepository.get(it) != null }
            preferredId = savedPreferredId; sidePreferredId = savedSidePreferredId
            previewSaved = false
        }
        handler.removeCallbacks(collapseRunnable); collapseDeadlineUptime = 0L
    }
    if (!attached) return
    lastSig = ""; sideSig = ""
    refresh(force = true)
    // 1.4.12: exiting a customization page (above all the
    // Landscape page, which forced landscape) rotates the
    // display back; bounds can lag, so re-check delayed.
    if (newMode == null) scheduleOrientationResync()
    if (enteringBehaviour &&
        prefs.volumeSliderStyle == com.mahdiwafy.capsule.core.VolumeLogic.Style.SYSTEM) {
        // System style has no island form: show the real system
        // volume panel once, without changing the volume.
        try {
            ctx.getSystemService(android.media.AudioManager::class.java)
                ?.adjustStreamVolume(
                    android.media.AudioManager.STREAM_MUSIC,
                    android.media.AudioManager.ADJUST_SAME,
                    android.media.AudioManager.FLAG_SHOW_UI)
        } catch (_: Exception) {}
    }
    if (newFocus == Prefs.ANIM_SPEED && newMode != null) bounce()
}

