package com.mahdiwafy.capsule.ui

import com.mahdiwafy.capsule.core.Haptics
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Kind
import kotlin.math.roundToInt

/**
 * Volume controllers/boxes (panel, horizontal pill, side pill) and tools-panel cache. showVolume() and the VolumeController inner class stay in IslandOverlay.kt. Extension functions, extracted mechanically — same code, no behavior change.
 */
/** A call is active (not ringing): in-call slider + peeks apply. */
internal fun IslandOverlay.callActive(): Boolean =
    IslandRepository.activities.value.values.any {
        it.kind == Kind.CALL && !it.incoming && isVisible(it)
    } || ctx.getSystemService(android.media.AudioManager::class.java)?.mode in
        setOf(android.media.AudioManager.MODE_IN_CALL,
            android.media.AudioManager.MODE_IN_COMMUNICATION)

internal fun IslandOverlay.panelVolumeController(): IslandOverlay.VolumeController =
    panelVolume ?: this.VolumeController(
        vertical = true, touchPadDp = 8, activeId = IslandOverlay.TOOLS_ID,
        stream = android.media.AudioManager.STREAM_MUSIC,
        label = "Media volume", iconRes = R.drawable.ic_volume,
        holdMs = { if (panelViaShake) IslandOverlay.PANEL_SHAKE_MS else IslandOverlay.PANEL_IDLE_MS },
    ).also { panelVolume = it }

internal fun IslandOverlay.panelCallVolumeController(): IslandOverlay.VolumeController =
    panelCallVolume ?: this.VolumeController(
        vertical = true, touchPadDp = 8, activeId = IslandOverlay.TOOLS_ID,
        stream = android.media.AudioManager.STREAM_VOICE_CALL,
        label = "Call volume", iconRes = R.drawable.ic_phone,
        holdMs = { if (panelViaShake) IslandOverlay.PANEL_SHAKE_MS else IslandOverlay.PANEL_IDLE_MS },
    ).also { panelCallVolume = it }


/** Panel sliders side by side: media always, in-call only in a call. */
internal fun IslandOverlay.panelVolumeBox(): LinearLayout {
    val box = panelVolumeBox ?: LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(panelVolumeController().pill,
            LinearLayout.LayoutParams(dp(48), LinearLayout.LayoutParams.MATCH_PARENT))
        addView(panelCallVolumeController().pill,
            LinearLayout.LayoutParams(dp(48), LinearLayout.LayoutParams.MATCH_PARENT)
                .apply { marginStart = dp(6) })
    }.also { panelVolumeBox = it }
    panelCallVolumeController().pill.isVisible = callActive()
    return box
}

internal fun IslandOverlay.horizontalVolumeController(): IslandOverlay.VolumeController =
    horizontalVolume ?: this.VolumeController(
        vertical = false, touchPadDp = 4, activeId = IslandOverlay.VOLUME_ID,
        stream = android.media.AudioManager.STREAM_MUSIC,
        label = "Media volume", iconRes = R.drawable.ic_volume,
        holdMs = { if (volumeExpanded) IslandOverlay.VOLUME_EXPANDED_MS else IslandOverlay.VOLUME_PILL_MS }, gestureEnabled = true,
    ).also { horizontalVolume = it }

internal fun IslandOverlay.horizontalCallVolumeController(): IslandOverlay.VolumeController =
    horizontalCallVolume ?: this.VolumeController(
        vertical = false, touchPadDp = 4, activeId = IslandOverlay.VOLUME_ID,
        stream = android.media.AudioManager.STREAM_VOICE_CALL,
        label = "Call volume", iconRes = R.drawable.ic_phone,
        holdMs = { if (volumeExpanded) IslandOverlay.VOLUME_EXPANDED_MS else IslandOverlay.VOLUME_PILL_MS }, gestureEnabled = true,
    ).also { horizontalCallVolume = it }


/** Camera strip (1.4.40): ONE horizontal row, sound mode left
 *  of the hole, DND right, identical portrait and landscape
 *  (Wafy correction 10:13 — never rotated). Portrait it is the
 *  top strip of the volume card; landscape it sits in the
 *  notch while the bar is at the side camera. */
internal fun IslandOverlay.volumeStripView(): VolumeStripView =
    volumeStrip ?: VolumeStripView(ctx).apply {
        onSoundTap = { cycleSoundModeFromStrip() }
        onDndTap = { toggleDndFromStrip() }
        onSwipe = { dx, dy ->
            // Raw travel, judged in the current orientation:
            // portrait up/down, landscape toward/away from the
            // camera edge (strip rotated with the sidepill).
            val g = com.mahdiwafy.capsule.core.VolumeLogic.volumeGesture(
                landscape = geo.landscape, expanded = volumeExpanded,
                camSideLeft = geo.camSideLeft, dx = dx, dy = dy,
                thresholdPx = dp(24).toFloat())
            if (g != com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.NONE)
                handleVolumeGesture(g)
        }
    }.also { volumeStrip = it }

/** Strip state from the system (ringer mode + DND filter),
 *  never from what we last requested. */
internal fun IslandOverlay.syncVolumeStrip() {
    val strip = volumeStrip ?: return
    val am = ctx.getSystemService(android.media.AudioManager::class.java)
    strip.soundMode = com.mahdiwafy.capsule.core.VolumeLogic.soundMode(
        am?.ringerMode ?: android.media.AudioManager.RINGER_MODE_NORMAL)
    val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
    strip.dndOn = nm != null &&
        nm.currentInterruptionFilter !=
            android.app.NotificationManager.INTERRUPTION_FILTER_ALL
}

/** Strip sound button: Sound -> Vibrate -> Mute -> Sound,
 *  judged by the ringer mode the system reports afterwards;
 *  refused without Do Not Disturb access = toast + open the
 *  policy-access screen, never a silent failure (1.4.38 rule,
 *  moved from the speaker icon to the strip in 1.4.40). */
internal fun IslandOverlay.cycleSoundModeFromStrip() {
    val audio = ctx.getSystemService(android.media.AudioManager::class.java) ?: return
    val logic = com.mahdiwafy.capsule.core.VolumeLogic
    val target = logic.nextSoundMode(logic.soundMode(audio.ringerMode))
    try { audio.ringerMode = logic.ringerMode(target) } catch (_: Exception) {}
    val granted = com.mahdiwafy.capsule.screens.Setup.notificationPolicyAccess(ctx)
    when (logic.soundModeOutcome(target, audio.ringerMode, granted)) {
        com.mahdiwafy.capsule.core.VolumeLogic.SoundModeOutcome.APPLIED -> haptic(Haptics.Moment.TAP)
        com.mahdiwafy.capsule.core.VolumeLogic.SoundModeOutcome.NEEDS_POLICY_ACCESS -> {
            haptic(Haptics.Moment.TOOL_OFF)
            android.widget.Toast.makeText(ctx,
                "Mute needs Do Not Disturb access for Capsule",
                android.widget.Toast.LENGTH_LONG).show()
            com.mahdiwafy.capsule.screens.Setup.openNotificationPolicyAccess(ctx)
        }
        com.mahdiwafy.capsule.core.VolumeLogic.SoundModeOutcome.FAILED -> {
            haptic(Haptics.Moment.TOOL_OFF)
            android.widget.Toast.makeText(ctx,
                "Couldn't change sound mode",
                android.widget.Toast.LENGTH_LONG).show()
        }
    }
    syncVolumeStrip()
    scheduleCollapse(if (volumeExpanded) IslandOverlay.VOLUME_EXPANDED_MS
        else IslandOverlay.VOLUME_PILL_MS)
}

/** Strip DND button: toggle Do Not Disturb, judged by the
 *  interruption filter the system reports afterwards; refused
 *  without policy access = toast + open that settings screen. */
internal fun IslandOverlay.toggleDndFromStrip() {
    val nm = ctx.getSystemService(android.app.NotificationManager::class.java) ?: return
    val logic = com.mahdiwafy.capsule.core.VolumeLogic
    val all = android.app.NotificationManager.INTERRUPTION_FILTER_ALL
    val targetOn = nm.currentInterruptionFilter == all
    try {
        nm.setInterruptionFilter(
            if (targetOn) android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else all)
    } catch (_: Exception) {}
    val granted = com.mahdiwafy.capsule.screens.Setup.notificationPolicyAccess(ctx)
    when (logic.dndOutcome(targetOn, nm.currentInterruptionFilter, all, granted)) {
        com.mahdiwafy.capsule.core.VolumeLogic.DndOutcome.APPLIED -> haptic(Haptics.Moment.TAP)
        com.mahdiwafy.capsule.core.VolumeLogic.DndOutcome.NEEDS_POLICY_ACCESS -> {
            haptic(Haptics.Moment.TOOL_OFF)
            android.widget.Toast.makeText(ctx,
                "Do Not Disturb needs access for Capsule",
                android.widget.Toast.LENGTH_LONG).show()
            com.mahdiwafy.capsule.screens.Setup.openNotificationPolicyAccess(ctx)
        }
        com.mahdiwafy.capsule.core.VolumeLogic.DndOutcome.FAILED -> {
            haptic(Haptics.Moment.TOOL_OFF)
            android.widget.Toast.makeText(ctx,
                "Couldn't change Do Not Disturb",
                android.widget.Toast.LENGTH_LONG).show()
        }
    }
    syncVolumeStrip()
    scheduleCollapse(if (volumeExpanded) IslandOverlay.VOLUME_EXPANDED_MS
        else IslandOverlay.VOLUME_PILL_MS)
}

/** Swipe hide/expand/collapse on the volume bar or strip
 *  (1.4.40). Hide closes the volume entirely; expand shows
 *  all streams; collapse returns to the compact bar. */
internal fun IslandOverlay.handleVolumeGesture(
    g: com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture,
) {
    when (g) {
        com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.HIDE -> {
            haptic(Haptics.Moment.COLLAPSE); collapse()
        }
        com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.EXPAND -> {
            if (!volumeExpanded) {
                volumeExpanded = true
                haptic(Haptics.Moment.EXPAND_SNAP)
                lastSig = ""; sideSig = ""
                refresh(force = true)
            }
            scheduleCollapse(IslandOverlay.VOLUME_EXPANDED_MS)
        }
        com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.COLLAPSE -> {
            if (volumeExpanded) {
                volumeExpanded = false
                haptic(Haptics.Moment.COLLAPSE)
                lastSig = ""; sideSig = ""
                refresh(force = true)
            }
            scheduleCollapse(IslandOverlay.VOLUME_PILL_MS)
        }
        com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.NONE -> Unit
    }
}

/** Expanded-stream controller (notification/ring/alarm/
 *  assistant rows; media/call reuse the compact controllers). */
internal fun IslandOverlay.expandedVolumeController(
    stream: Int,
): IslandOverlay.VolumeController {
    if (stream == android.media.AudioManager.STREAM_MUSIC)
        return horizontalVolumeController()
    if (stream == android.media.AudioManager.STREAM_VOICE_CALL)
        return horizontalCallVolumeController()
    return expandedVolumeControllers.getOrPut(stream) {
        val (label, icon) = when (stream) {
            android.media.AudioManager.STREAM_NOTIFICATION ->
                "Notification volume" to R.drawable.ic_bell
            android.media.AudioManager.STREAM_RING ->
                "Ringtone volume" to R.drawable.ic_ringtone
            android.media.AudioManager.STREAM_ALARM ->
                "Alarm volume" to R.drawable.ic_alarm
            else -> "AI assistant volume" to R.drawable.ic_spark
        }
        this.VolumeController(
            vertical = false, touchPadDp = 4,
            activeId = IslandOverlay.VOLUME_ID,
            stream = stream, label = label, iconRes = icon,
            holdMs = { IslandOverlay.VOLUME_EXPANDED_MS },
            gestureEnabled = true,
        )
    }
}

/** AI-assistant stream readable on this phone? Stream 11 is
 *  @SystemApi/@hide; no readable range = row omitted (1.4.40). */
internal fun IslandOverlay.assistantStreamAvailable(): Boolean {
    val am = ctx.getSystemService(android.media.AudioManager::class.java)
        ?: return false
    return try {
        am.getStreamMaxVolume(
            com.mahdiwafy.capsule.core.VolumeLogic.STREAM_ASSISTANT) > 0
    } catch (_: Exception) { false }
}

/** Island volume rows: camera strip on top, then slider
 *  row(s) — compact media (+call), or every stream expanded
 *  (1.4.40). Portrait card and landscape notch share this box;
 *  the landscape compact bar is the sidepill instead. */
internal fun IslandOverlay.horizontalVolumeBox(
    callActive: Boolean, camStripPx: Int,
): LinearLayout {
    val logic = com.mahdiwafy.capsule.core.VolumeLogic
    val streams = if (volumeExpanded)
        logic.expandedStreams(callActive, assistantStreamAvailable())
    else logic.streamsFor(callActive)
    val box = horizontalVolumeBox ?: LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
    }.also { horizontalVolumeBox = it }
    // Rebuild rows when the stream set changes (expand/collapse,
    // call starts/ends); controllers themselves are cached.
    val key = streams.joinToString(",")
    if (box.tag != key || volumeStripView().parent !== box) {
        box.tag = key
        box.removeAllViews()
        // 1.4.42 crash fix: the strip is ONE cached view shared
        // by portrait card and landscape sidepill. 1.4.40 added
        // it here without detaching, so expanding after the
        // strip had lived in the landscape notch box threw
        // IllegalStateException (child already has a parent),
        // killing the accessibility service — and shake with it.
        volumeStripView().vertical = false
        volumeStripView().detachFromParent()
        box.addView(volumeStripView(),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, camStripPx))
        for (stream in streams) {
            val c = expandedVolumeController(stream)
            c.pill.detachFromParent()
            box.addView(c.pill,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(logic.ROW_DP)))
        }
    } else {
        // Strip height follows the camera strip of this render.
        (volumeStripView().layoutParams as? LinearLayout.LayoutParams)
            ?.height = camStripPx
    }
    box.setPadding(0, 0, 0, dp(logic.BOTTOM_PAD_DP))
    syncVolumeStrip()
    return box
}

internal fun IslandOverlay.sideVolumeController(): IslandOverlay.VolumeController =
    sideVolume ?: this.VolumeController(
        vertical = true, touchPadDp = 8, activeId = IslandOverlay.VOLUME_ID,
        stream = android.media.AudioManager.STREAM_MUSIC,
        label = "Media volume", iconRes = R.drawable.ic_volume,
        holdMs = { if (volumeExpanded) IslandOverlay.VOLUME_EXPANDED_MS else IslandOverlay.VOLUME_PILL_MS },
        rotatedRow = true, // portrait row rotated (1.4.32)
        gestureEnabled = true,
    ).also { sideVolume = it }
internal fun IslandOverlay.sideCallVolumeController(): IslandOverlay.VolumeController =
    sideCallVolume ?: this.VolumeController(
        vertical = true, touchPadDp = 8, activeId = IslandOverlay.VOLUME_ID,
        stream = android.media.AudioManager.STREAM_VOICE_CALL,
        label = "Call volume", iconRes = R.drawable.ic_phone,
        holdMs = { if (volumeExpanded) IslandOverlay.VOLUME_EXPANDED_MS else IslandOverlay.VOLUME_PILL_MS },
        rotatedRow = true, gestureEnabled = true,
    ).also { sideCallVolume = it }
/**
 * Landscape volume = portrait volume rotated (1.4.31), strip
 * included (1.4.42): the portrait camera strip becomes the
 * column at the camera edge of the sidepill (sound leading,
 * DND trailing, same size/margins/highlights, rotated with
 * the pill — Wafy 2026-12-26 10:36, never the notch), then
 * one slider column per stream inward, media nearest the
 * strip like portrait. Compact = media (+call); expanded =
 * every stream, the portrait expanded card rotated.
 */
internal fun IslandOverlay.sideExpandedVolumeController(
    stream: Int,
): IslandOverlay.VolumeController {
    if (stream == android.media.AudioManager.STREAM_MUSIC)
        return sideVolumeController()
    if (stream == android.media.AudioManager.STREAM_VOICE_CALL)
        return sideCallVolumeController()
    return sideExpandedVolumeControllers.getOrPut(stream) {
        val (label, icon) = when (stream) {
            android.media.AudioManager.STREAM_NOTIFICATION ->
                "Notification volume" to R.drawable.ic_bell
            android.media.AudioManager.STREAM_RING ->
                "Ringtone volume" to R.drawable.ic_ringtone
            android.media.AudioManager.STREAM_ALARM ->
                "Alarm volume" to R.drawable.ic_alarm
            else -> "AI assistant volume" to R.drawable.ic_spark
        }
        this.VolumeController(
            vertical = true, touchPadDp = 8,
            activeId = IslandOverlay.VOLUME_ID,
            stream = stream, label = label, iconRes = icon,
            holdMs = { IslandOverlay.VOLUME_EXPANDED_MS },
            rotatedRow = true, gestureEnabled = true,
        )
    }
}

internal fun IslandOverlay.sideVolumeBox(
    callActive: Boolean, camStripPx: Int, camSideLeft: Boolean,
): LinearLayout {
    val logic = com.mahdiwafy.capsule.core.VolumeLogic
    val streams = if (volumeExpanded)
        logic.expandedStreams(callActive, assistantStreamAvailable())
    else logic.streamsFor(callActive)
    val box = sideVolumeBox ?: LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
    }.also { sideVolumeBox = it }
    val key = streams.joinToString(",") + "|" + camSideLeft
    if (box.tag != key || volumeStripView().parent !== box) {
        box.tag = key
        box.removeAllViews()
        val strip = volumeStripView()
        strip.vertical = true
        strip.soundAtBottom = camSideLeft
        strip.detachFromParent() // shared cached view, see 1.4.42
        val stripLp = LinearLayout.LayoutParams(
            camStripPx, LinearLayout.LayoutParams.MATCH_PARENT)
        fun addStream(stream: Int) {
            val c = sideExpandedVolumeController(stream)
            c.pill.leadingAtBottom = camSideLeft
            c.pill.detachFromParent()
            box.addView(c.pill, LinearLayout.LayoutParams(
                dp(logic.ROW_DP), LinearLayout.LayoutParams.MATCH_PARENT))
        }
        // Camera edge first: strip, then streams inward.
        // Camera-right mirrors the whole row.
        if (camSideLeft) {
            box.addView(strip, stripLp)
            streams.forEach(::addStream)
        } else {
            streams.reversed().forEach(::addStream)
            box.addView(strip, stripLp)
        }
    } else {
        (volumeStripView().layoutParams as? LinearLayout.LayoutParams)
            ?.width = camStripPx
        volumeStripView().soundAtBottom = camSideLeft
        for (stream in streams)
            sideExpandedVolumeController(stream).pill.leadingAtBottom =
                camSideLeft
    }
    box.layoutDirection = android.view.View.LAYOUT_DIRECTION_LTR
    // Portrait bottom pad, on the inward edge.
    if (camSideLeft) box.setPadding(0, 0, dp(logic.BOTTOM_PAD_DP), 0)
    else box.setPadding(dp(logic.BOTTOM_PAD_DP), 0, 0, 0)
    syncVolumeStrip()
    return box
}

/** Reused views (cached panel, volume pills) must leave their old
 *  parent before joining a new one, or addView throws and takes the
 *  whole accessibility service down with it. */
internal fun View.detachFromParent() {
    (parent as? ViewGroup)?.removeView(this)
}

/** Cached tools-panel view (built once, reused across opens). */
internal fun IslandOverlay.cachedTools(topPad: Int): View {
    val info = panelInfo.ifEmpty { panelInfoPlaceholders() }
    val key = buildString {
        append(geo.landscape).append('|').append(geo.expandedW).append('|').append(topPad)
        append('|').append(panelInfoAt).append('|').append(prefs.tools.joinToString(","))
        append('|').append(prefs.theme).append('|').append(prefs.hairlineOutline)
        append('|').append(prefs.popupLargeText)
        append('|').append(callActive()) // in-call slider joins/leaves
        for (c in info) append('|').append(c.title).append('/').append(c.subtitle)
    }
    cachedToolsView?.let { if (key == cachedToolsKey) return it }
    // Rebuilding: the old cached panel may still be on screen; the new
    // one reuses the same volume pill, so the old panel must let go of
    // both itself and (via buildTools) the pill before the rebuild.
    cachedToolsView?.detachFromParent()
    val view = binder.expanded {
        buildTools(topPad, info, prefs.tools.mapNotNull { toolCell(it) },
            geo.landscape, null, panelVolumeBox())
    }
    val heightCap = if (geo.landscape) (geo.screenH * 0.8f).roundToInt()
        else (geo.screenH * 0.78f).roundToInt()
    view.measure(
        View.MeasureSpec.makeMeasureSpec(geo.expandedW, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(heightCap, View.MeasureSpec.AT_MOST),
    )
    cachedToolsView = view; cachedToolsKey = key
    cachedToolsHeight = view.measuredHeight
    return view
}

/** Build the panel ahead of the flick so opening never rebuilds sync. */
internal fun IslandOverlay.prewarmToolsPanel() {
    if (!attached || input != null || expandedId == IslandOverlay.TOOLS_ID) return
    // Prewarming is an optimisation only: a failure here must never
    // crash the accessibility service and take the island with it
    // (that is exactly how 1.3.2 died on the A51).
    try {
        if (System.currentTimeMillis() - panelInfoAt > 30_000) loadPanelInfo()
        val topPad = if (geo.landscape) dp(12) else geo.compactH - dp(4)
        cachedTools(topPad)
        horizontalVolumeController() // pill view ready for the morph too
    } catch (_: Exception) {
        cachedToolsView = null; cachedToolsKey = ""
    }
}

/** Full outer top margin for the expanded card: side margin of the card
 *  (clamped 8..16dp) minus where the compact pill's top already sits, so
 *  expanded top margin == side margins. Landscape poni top is the screen
 *  edge, so the expanded card floats 16dp below it like a card. */

internal fun IslandOverlay.showVolume(): Boolean {
    if (!attached || input != null || !prefs.islandOn) return false
    // 1.4.61 priority ladder: volume (48) sits above an active call
    // (45) but must never steal from ringing (100) or a fresh
    // message peek (95). Consumed (true) so the shake does not fall
    // back to the system volume panel over them. Landscape: a fresh
    // message rests in the notch while volume lives in the sidepill,
    // so only a message actually expanded over the island blocks.
    val now = System.currentTimeMillis()
    val ringing = stickyPeekId != null || IslandRepository.activities.value.values
        .any { it.kind == Kind.CALL && it.incoming && isVisible(it) }
    val freshMessage = IslandRepository.activities.value.values.any { a ->
        com.mahdiwafy.capsule.core.PriorityLogic.isFreshMessageShowing(
            a.kind, a.peek,
            showing = expandedId == a.id || (!geo.landscape && primary?.id == a.id),
            updatedAt = a.updatedAt, peekMs = a.peekMs, now = now)
    }
    if (!com.mahdiwafy.capsule.core.PriorityLogic.volumeMayShow(ringing, freshMessage))
        return true
    // 1.4.62: volume never disturbs an expanded card. Any expanded
    // notification/message/call/ongoing (or inbox/stack) is busy:
    // the flick is swallowed (true, no system panel) and the card
    // stays. Compact ongoing — incl. an active call — may still be
    // covered. Landscape: a notification expanded in the notch does
    // not block sidepill volume; an ongoing card expanded there does.
    val expandedAct = expandedId?.takeIf { !IslandOverlay.isPanel(it) }
        ?.let { IslandRepository.get(it) }
    if (com.mahdiwafy.capsule.core.PriorityLogic.volumeBusy(
            expandedAct?.kind, expandedAct?.incoming == true,
            expandedId == IslandOverlay.VOLUME_ID || expandedId == IslandOverlay.TOOLS_ID,
            expandedId == IslandOverlay.INBOX_ID || expandedId == IslandOverlay.STACK_ID ||
                expandedId == IslandOverlay.SIDE_STACK_ID,
            geo.landscape))
        return true
    val style = prefs.volumeSliderStyle
    // 1.4.8: flick while already open extends, never toggles
    // closed (shake tail retriggering made the landscape volume
    // pill morph in/out — the remaining jiggle).
    when (com.mahdiwafy.capsule.core.VolumeLogic.flickAction(
        style, expandedId == IslandOverlay.VOLUME_ID, expandedId == IslandOverlay.TOOLS_ID)) {
        com.mahdiwafy.capsule.core.VolumeLogic.FlickAction.SYSTEM -> return false
        com.mahdiwafy.capsule.core.VolumeLogic.FlickAction.EXTEND -> {
            scheduleCollapse(
                if (style == com.mahdiwafy.capsule.core.VolumeLogic.Style.PANEL)
                    IslandOverlay.PANEL_SHAKE_MS
                else if (volumeExpanded) IslandOverlay.VOLUME_EXPANDED_MS
                else IslandOverlay.VOLUME_PILL_MS)
            return true
        }
        com.mahdiwafy.capsule.core.VolumeLogic.FlickAction.OPEN -> Unit
    }
    haptic(Haptics.Moment.EXPAND_SNAP)
    if (style == com.mahdiwafy.capsule.core.VolumeLogic.Style.DYNAMIC_ISLAND) {
        panelViaShake = false
        volumeExpanded = false // always opens compact (1.4.40)
        expand(IslandOverlay.VOLUME_ID)
        if (expandedId != IslandOverlay.VOLUME_ID) return false
        scheduleCollapse(IslandOverlay.VOLUME_PILL_MS)
        return true
    }
    panelViaShake = true
    expand(IslandOverlay.TOOLS_ID)
    if (expandedId != IslandOverlay.TOOLS_ID) { panelViaShake = false; return false }
    scheduleCollapse(IslandOverlay.PANEL_SHAKE_MS)
    return true
}

/**
 * One volume slider (panel vertical / horizontal pill) with RELATIVE
 * sliding (1.3.2): a drag moves the level by the finger's delta from
 * drag start (VolumeLogic.relativeLevel) — touching at the 100% spot
 * and sliding to 60% from a 70% start lands at 30%, and a tap never
 * jumps the level. Haptic tick per stream step, follows hardware
 * buttons while open, touching holds the island open and letting go
 * re-arms the shrink timer. Fixed stream (1.3.4): media and
 * in-call get separate sliders instead of one switching stream.
 */
