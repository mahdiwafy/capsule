package com.mahdiwafy.capsule.core

import android.media.AudioManager
import kotlin.math.roundToInt

/**
 * Pure volume mapping for the flick volume slider, unit-tested.
 * The slider works in stream steps (0..max) so every haptic tick is one
 * real volume step. No percent is drawn (1.4.38, Wafy); percent only
 * survives in the accessibility description and the step setting.
 */
object VolumeLogic {
    // Island volume geometry (1.4.32): ONE set of numbers for the
    // portrait island and the landscape sidepill — landscape is
    // this exact card rotated, never its own design. Wafy
    // 2026-12-26: portrait looks good, just extend it downward a
    // little, and make the bar fatter. So the track went 6 -> 10dp
    // and each slider row/column 32 -> 36dp; the card grows by
    // that 4dp per slider (8dp in a call) downward in portrait
    // and inward in landscape. Length and radius unchanged.
    const val LENGTH_DP = 264
    // 1.4.43 (Wafy, from the in-call render): the camera strip
    // read cramped against the top edge and the slider could be
    // fatter still. The strip extends 10dp further down (inward
    // in landscape, away from the anchored camera edge), rows
    // 36 -> 40dp, track 10 -> 13dp.
    const val STRIP_EXTRA_DP = 10
    const val ROW_DP = 40
    const val TRACK_DP = 13
    const val RADIUS_DP = 30
    const val BOTTOM_PAD_DP = 6
    // Inside one slider, from the leading end: icon centre,
    // track start; from the trailing end: track end inset.
    // Portrait left->right; landscape leading end is the bottom
    // (camera-left) or top (camera-right). Before 1.4.32 the
    // vertical slider had its own compressed 14/30/30/14 insets,
    // so its track was 204dp long against portrait's 170dp and
    // icon/percent were crammed into the ends — the "not
    // identical" look.
    // 1.4.38 (Wafy: percent removed): the trailing percent slot
    // is gone and the track stretches into it, ending 22dp from
    // the trailing edge — the same distance as the icon centre
    // from the leading edge, so both ends read balanced and the
    // trailing space is clean. Track 170 -> 202dp, identical
    // portrait and landscape (same numbers, rotated); length,
    // row, track thickness and radius unchanged (1.4.32 looks).
    const val ICON_CENTER_DP = 22
    const val TRACK_START_DP = 40
    const val TRACK_END_INSET_DP = 22
    /** Leading tap zone for the stream icon: everything before
     *  the track starts. A tap there mutes/restores that stream
     *  (1.4.40; sound mode moved to the camera strip); a drag
     *  starting there still slides. */
    const val ICON_TAP_ZONE_DP = TRACK_START_DP
    /** Camera-strip thickness from the compact pill height:
     *  compact - 4dp (the hole row) + the 1.4.43 downward
     *  extension. Top/camera edge stays anchored; the strip
     *  grows away from it. */
    fun cameraStripDp(compactDp: Int): Int =
        compactDp - 4 + STRIP_EXTRA_DP
    /** Card thickness: camera strip + slider row(s) + pad. */
    fun thicknessDp(camStripDp: Int, callActive: Boolean): Int =
        camStripDp + ROW_DP * (if (callActive) 2 else 1) + BOTTOM_PAD_DP
    /** Drawn track length, identical both orientations. */
    fun trackLengthDp(): Int = LENGTH_DP - TRACK_START_DP - TRACK_END_INSET_DP

    /**
     * Volume slider style, stored as its ordinal under
     * [Prefs.VOLUME_SLIDER_STYLE]: the tools panel with the vertical
     * pill on its right side (default since 1.3.1; ordinal 0 was the
     * standalone vertical pill in 1.3.0, so that choice becomes the
     * panel), the Dynamic Island slider (follows the island's
     * orientation: horizontal portrait, vertical landscape), or
     * Android's own volume panel. Settings labels exactly:
     * System / Dynamic Island / Panel.
     */
    enum class Style { PANEL, DYNAMIC_ISLAND, SYSTEM }

    /**
     * Resolve the stored style. [stored] is the 1.3.0+ value (null when
     * absent — fresh install or a backup from before 1.3.0); [legacy] is
     * the 1.2.0 two-way value (0 = island slider, 1 = system panel), so an
     * old "System slider" choice survives the upgrade and an old island
     * choice becomes the new default, the panel.
     */
    fun style(stored: Int?, legacy: Int): Style = when {
        stored != null -> Style.entries.getOrElse(stored) { Style.PANEL }
        legacy == 1 -> Style.SYSTEM
        else -> Style.PANEL
    }

    /**
     * Finger position inside the drawn pill -> volume fraction. Vertical:
     * top is full, bottom is silent. Horizontal: left is silent, right is
     * full. Positions outside the pill (the generous touch margin) clamp,
     * so sliding past an end still lands on 0 / 100 percent.
     */
    fun touchFraction(vertical: Boolean, x: Float, y: Float, width: Float, height: Float): Float =
        if (vertical) {
            if (height <= 0f) 0f else (1f - y / height).coerceIn(0f, 1f)
        } else {
            if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)
        }

    /** Which stream the flick controls: the call stream during a call, else media. */
    fun chooseStream(audioMode: Int): Int = when (audioMode) {
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION ->
            AudioManager.STREAM_VOICE_CALL
        else -> AudioManager.STREAM_MUSIC
    }

    fun isCallStream(stream: Int) = stream == AudioManager.STREAM_VOICE_CALL

    /** What a flick does (1.4.8 landscape volume jiggle): the shake
     *  detector cooldown is 1.5s but the volume pill stays 4s, and
     *  the tail of the same shake (or a second flick while adjusting)
     *  used to TOGGLE the pill closed, the next flick reopened it —
     *  the landscape side pill morphing in/out repeatedly, i.e. the
     *  jiggle Wafy still saw after 1.4.7 (that fix was the ongoing
     *  island path; this toggle path was untouched). A flick while
     *  the volume form is already open now only extends its timer;
     *  it closes by timeout, swipe, or tap outside. */
    enum class FlickAction { OPEN, EXTEND, SYSTEM }
    fun flickAction(style: Style, volumeOpen: Boolean, panelOpen: Boolean): FlickAction = when {
        style == Style.SYSTEM -> FlickAction.SYSTEM
        style == Style.DYNAMIC_ISLAND && volumeOpen -> FlickAction.EXTEND
        style == Style.PANEL && panelOpen -> FlickAction.EXTEND
        else -> FlickAction.OPEN
    }

    /** Sliders shown (1.3.4): media always, plus a second in-call
     *  slider only while a call is active — one slider silently
     *  switching stream meant the other volume was unreachable.
     *  Speaker icon = media, phone icon = in-call. */
    fun streamsFor(callActive: Boolean): List<Int> =
        if (callActive) listOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_VOICE_CALL)
        else listOf(AudioManager.STREAM_MUSIC)

    /** AI-assistant stream (1.4.40). AudioManager.STREAM_ASSISTANT
     *  is @SystemApi/@hide (value 11, requires
     *  MODIFY_AUDIO_ROUTING for the constant's own API surface),
     *  so it is not in the public SDK and a normal app may not
     *  be able to read or set it on One UI. The expanded volume
     *  card tries stream 11 through the public get/setStreamVolume
     *  and judges by read-back: no readable range = row omitted,
     *  a set the system ignores snaps back instead of pretending. */
    const val STREAM_ASSISTANT = 11

    /** Expanded volume order (1.4.40, Wafy): Media, In-call
     *  (only during a call, directly under Media), Notification,
     *  Ringtone, Alarm, AI assistant. [assistantAvailable] is
     *  false when stream 11 has no readable range on this phone. */
    fun expandedStreams(callActive: Boolean,
                        assistantAvailable: Boolean = true): List<Int> = buildList {
        add(AudioManager.STREAM_MUSIC)
        if (callActive) add(AudioManager.STREAM_VOICE_CALL)
        add(AudioManager.STREAM_NOTIFICATION)
        add(AudioManager.STREAM_RING)
        add(AudioManager.STREAM_ALARM)
        if (assistantAvailable) add(STREAM_ASSISTANT)
    }

    // ---- mute / restore per stream (1.4.40, Wafy) ----

    /** Result of tapping a stream icon: level to apply and the
     *  restore memory to keep afterwards (null = none). */
    data class MuteToggle(val targetLevel: Int, val savedLevel: Int?)

    /**
     * Tap the icon: above the minimum -> drop to the minimum
     * (0, or the stream's lowest level, e.g. in-call) and
     * remember the exact level; at the minimum -> restore the
     * remembered level exactly and forget it. No memory (the
     * user reached the minimum by hand) restores to half range
     * so the tap still unmutes. Per stream: callers keep one
     * saved level per stream id.
     */
    fun muteToggle(currentLevel: Int, minLevel: Int, maxLevel: Int,
                   savedLevel: Int?): MuteToggle {
        val min = minLevel.coerceIn(0, maxLevel.coerceAtLeast(0))
        val current = clampLevel(currentLevel, maxLevel)
        return if (current > min) MuteToggle(min, current)
        else {
            val restore = savedLevel?.takeIf { it > min }
                ?: maxOf(min + 1, maxLevel / 2)
            MuteToggle(clampLevel(restore, maxLevel), null)
        }
    }

    /** A manual drag/step away from the minimum cancels the
     *  restore memory (1.4.40): the level the user just chose
     *  by hand is the new truth, a later icon tap mutes from
     *  there instead of jumping back to the pre-mute level. */
    fun manualMoveCancelsRestore(startLevel: Int, newLevel: Int,
                                 minLevel: Int): Boolean =
        startLevel <= minLevel && newLevel > minLevel

    // ---- volume gestures (1.4.40, Wafy) ----

    enum class VolumeGesture { NONE, HIDE, EXPAND, COLLAPSE }

    /**
     * Swipe on the volume bar. Portrait: up hides, down expands
     * to all streams; from expanded, up hides and down again
     * (swipe back) collapses to the compact bar — tap outside
     * also collapses. Landscape compact bar (sidepill): the
     * portrait gesture rotated — swipe toward the camera edge
     * hides, away from it expands. Landscape expanded lives in
     * the notch as horizontal rows, so it takes the portrait
     * expanded gesture (up hides, down collapses). The camera
     * strip itself is never rotated (Wafy correction 10:13):
     * it is the portrait strip in both orientations and takes
     * the portrait gesture even in landscape compact, where it
     * sits in the notch while the bar is at the side camera.
     * [dx]/[dy]/[thresholdPx] in px; the swipe axis must
     * dominate so a relative-sliding drag never triggers it.
     */
    fun volumeGesture(landscape: Boolean, expanded: Boolean,
                      camSideLeft: Boolean,
                      dx: Float, dy: Float,
                      thresholdPx: Float): VolumeGesture {
        if (landscape) {
            // Sidepill, compact and expanded alike (1.4.42):
            // toward the camera edge hides, away expands /
            // collapses back to compact.
            if (kotlin.math.abs(dx) < thresholdPx ||
                kotlin.math.abs(dx) <= kotlin.math.abs(dy)) return VolumeGesture.NONE
            val towardCamera = if (camSideLeft) dx < 0 else dx > 0
            return when {
                towardCamera -> VolumeGesture.HIDE
                expanded -> VolumeGesture.COLLAPSE
                else -> VolumeGesture.EXPAND
            }
        }
        if (kotlin.math.abs(dy) < thresholdPx ||
            kotlin.math.abs(dy) <= kotlin.math.abs(dx)) return VolumeGesture.NONE
        return when {
            dy < 0 -> VolumeGesture.HIDE
            expanded -> VolumeGesture.COLLAPSE
            else -> VolumeGesture.EXPAND
        }
    }

    // ---- camera strip (1.4.40; landscape corrected 1.4.42) ----

    /** Strip: sound mode on the leading side of the punch
     *  hole, DND trailing. Portrait horizontal on top of the
     *  card; landscape the SAME strip rotated into the
     *  sidepill at the physical camera (Wafy 2026-12-26 10:36
     *  — 1.4.40 wrongly put it in the notch). One geometry set,
     *  identical-rotated like the rest of landscape volume. */
    const val STRIP_GAP_DP = 44
    /** Minimum clear space between a strip button and both the
     *  pill end and the punch-hole gap (1.4.41, Wafy: buttons
     *  stretched to the very end, too long). Buttons are capped
     *  at [STRIP_BUTTON_MAX_DP] — proportional to icon+label —
     *  and centred in their half, so on the 264dp card the real
     *  margin is 15dp at the end and 15dp before the hole gap.
     *  1.4.51 (Wafy, phone screenshot): 84x28 read as a stretched
     *  ellipse; rendered variants (qc-1411-strip-variants) chose
     *  narrower + a little taller, 80x30 — "Vibrate" (widest
     *  label, ~71.5dp icon+gap+text) still fits with ~4dp side
     *  padding, where 76dp left only ~2dp. */
    const val STRIP_MARGIN_DP = 12
    const val STRIP_BUTTON_MAX_DP = 80
    /** Button inset from the strip's camera edge (and the far
     *  edge): strip 38dp - 2x4 = 30dp button height (1.4.51,
     *  was 5 -> 28dp). Sampled corner gap 3.74dp. */
    const val STRIP_BUTTON_INSET_DP = 4
    fun stripButtonWidthDp(cardWidthDp: Int): Int =
        minOf(STRIP_BUTTON_MAX_DP,
            (cardWidthDp - STRIP_GAP_DP) / 2 - 2 * STRIP_MARGIN_DP)
            .coerceAtLeast(0)
    /** Actual end/hole-side margin once the capped button is
     *  centred in its half of the card. */
    fun stripButtonMarginDp(cardWidthDp: Int): Int =
        ((cardWidthDp - STRIP_GAP_DP) / 2 -
            stripButtonWidthDp(cardWidthDp)) / 2

    /** Sound-mode strip label (current mode, Wafy wording). */
    fun soundModeLabel(mode: SoundMode): String = when (mode) {
        SoundMode.RING -> "Sound"
        SoundMode.VIBRATE -> "Vibrate"
        SoundMode.SILENT -> "Mute"
    }

    /** Strip highlight colours, like the incoming-call Answer
     *  pill: Sound green, Vibrate yellow-orange, Mute red;
     *  DND red when active, grey when inactive. */
    fun soundModeHighlight(mode: SoundMode): Int = when (mode) {
        SoundMode.RING -> 0xFF34C759.toInt()
        SoundMode.VIBRATE -> 0xFFFF9F0A.toInt()
        SoundMode.SILENT -> 0xFFFF453A.toInt()
    }
    fun dndHighlight(active: Boolean): Int =
        if (active) 0xFFFF453A.toInt() else 0xFF3A3A3C.toInt()

    // ---- Do Not Disturb (1.4.40) ----

    enum class DndOutcome { APPLIED, NEEDS_POLICY_ACCESS, FAILED }

    /** Judge a DND toggle by the interruption filter the system
     *  reports afterwards, never by the request: without Do Not
     *  Disturb (notification policy) access the set is refused,
     *  sometimes silently — then toast + open policy access.
     *  [filterAll] is INTERRUPTION_FILTER_ALL (DND off). */
    fun dndOutcome(targetOn: Boolean, actualFilter: Int,
                   filterAll: Int,
                   policyAccessGranted: Boolean): DndOutcome = when {
        (actualFilter != filterAll) == targetOn -> DndOutcome.APPLIED
        !policyAccessGranted -> DndOutcome.NEEDS_POLICY_ACCESS
        else -> DndOutcome.FAILED
    }

    fun clampLevel(level: Int, max: Int) = level.coerceIn(0, max.coerceAtLeast(0))

    fun levelToFraction(level: Int, max: Int): Float =
        if (max <= 0) 0f else clampLevel(level, max).toFloat() / max

    fun fractionToLevel(fraction: Float, max: Int): Int =
        if (max <= 0) 0 else (fraction.coerceIn(0f, 1f) * max).roundToInt()

    /**
     * Relative sliding (1.3.2): the level follows the finger's DELTA from
     * where the drag started, never the finger's absolute position. Start
     * at 70%, touch at the 100% spot and slide to the 60% spot: the delta
     * is -40 points, so the level lands at 30%, not 60%. A plain tap
     * (zero delta) changes nothing. [dx]/[dy] are finger travel in px,
     * [width]/[height] the drawn pill's travel length in px, so sliding
     * the full pill length is a full 0..max sweep. Clamped to 0..max.
     */
    fun relativeLevel(startLevel: Int, max: Int, vertical: Boolean,
                      dx: Float, dy: Float, width: Float, height: Float,
                      verticalLeadingAtBottom: Boolean = true,
                      stepPercent: Int = 0): Int {
        if (max <= 0) return 0
        // Drag toward the trailing end raises the level, like
        // portrait drag right: up when leading is at the bottom
        // (camera-left), down when leading is at the top
        // (camera-right) — the rotated portrait slider (1.4.31).
        val delta = if (vertical) {
            if (height <= 0f) 0f
            else (if (verticalLeadingAtBottom) -dy else dy) / height
        } else {
            if (width <= 0f) 0f else dx / width
        }
        // 1.4.52: a percent step governs the swipe travel
        // itself (see steppedDragLevel); 1.4.53 makes the
        // first tick early so the drag never feels dead.
        return steppedDragLevel(startLevel, max, delta, stepPercent)
    }

    // ---- volume step (1.4.38, Wafy: step bisa diatur) ----

    /** Step choices in percent of the stream range; 0 = System
     *  (one stream step, the pre-1.4.38 feel and the default).
     *  Stored under [Prefs.VOLUME_STEP_PERCENT]. */
    val STEP_CHOICES = listOf(0, 1, 2, 5, 10)

    /** Sanitize a stored step (backup/restore of any vintage). */
    fun stepPercent(stored: Int?): Int =
        if (stored != null && stored in STEP_CHOICES) stored else 0

    /** Stream levels per step: percent of max, at least one real
     *  level — a coarse stream (media max 15, call max ~5) cannot
     *  honour 1/2/5% below its own granularity, so those collapse
     *  to one level there and only bite on finer streams. */
    fun stepLevels(max: Int, stepPercent: Int): Int =
        if (max <= 0 || stepPercent <= 0) 1
        else maxOf(1, (max * stepPercent / 100f).roundToInt())

    /**
     * Snap a raw (fractional) dragged level to the step grid
     * anchored at [startLevel]: the delta from where the drag
     * started is rounded to whole steps, so a tap (zero delta)
     * never moves, a drag shorter than half a step does not move
     * either, and the start offset is preserved (relative
     * sliding, 1.3.2). Clamped to 0..max; the ends are always
     * reachable even when max is not a multiple of the step.
     */
    fun quantizeFromStart(startLevel: Int, rawLevel: Float, max: Int,
                          stepPercent: Int): Int {
        if (max <= 0) return 0
        val step = stepLevels(max, stepPercent)
        val steps = ((rawLevel - startLevel) / step).roundToInt()
        return clampLevel(startLevel + steps * step, max)
    }

    /** First-tick cap (1.4.53): the first step of a drag
     *  lands after at most this fraction of track travel
     *  (2% of the 202dp track = ~4dp), whatever the step. */
    const val FIRST_TICK_MAX_FRACTION = 0.02f

    /** Swipe step (1.4.52, early first tick 1.4.53):
     *  [deltaFraction] is finger travel as a fraction of the
     *  drawn track. Ticks are spaced one step apart
     *  (stepPercent of travel, or one stream level of travel
     *  for System), each tick moving stepLevels levels
     *  (min 1) — so the chosen step still governs the swipe
     *  feel. But the whole tick train is shifted early: the
     *  first tick lands after min(half a step, 2% of travel)
     *  instead of a full step. 1.4.52 truncated toward zero,
     *  so under one full step nothing moved — a 20dp dead
     *  zone at step 10% on the 202dp track (10dp at 5%,
     *  20dp for System on a max-5 call stream), then a jump:
     *  the drag felt dead/hard (Wafy 2026-12-28). Now a
     *  ~4dp nudge always ticks once, later ticks keep the
     *  exact step spacing, a tap (zero travel) never moves,
     *  reverse mirrors, and 0/max stay reachable by swiping
     *  far (clamped). Curve: docs/screenshots/app/
     *  qc-1453-volume-swipe-curve.png. */
    fun steppedDragLevel(startLevel: Int, max: Int,
                         deltaFraction: Float, stepPercent: Int): Int {
        if (max <= 0) return 0
        val spacing = if (stepPercent <= 0) 1f / max
                      else stepPercent / 100f
        val firstTick = minOf(spacing / 2f, FIRST_TICK_MAX_FRACTION)
        val travel = kotlin.math.abs(deltaFraction)
        if (travel < firstTick) return clampLevel(startLevel, max)
        val steps = 1 + ((travel - firstTick) / spacing).toInt()
        val signed = if (deltaFraction < 0f) -steps else steps
        return clampLevel(
            startLevel + signed * stepLevels(max, stepPercent), max)
    }

    /** One accessibility/tap step of [direction] (+1/-1). */
    fun steppedLevel(level: Int, max: Int, direction: Int, stepPercent: Int): Int =
        clampLevel(level + direction.coerceIn(-1, 1) * stepLevels(max, stepPercent), max)

    // ---- sound mode (1.4.38, Wafy: change sound mode) ----

    /** Ringer mode cycled by tapping the camera-strip sound button (1.4.40; speaker-icon tap in 1.4.38). */
    enum class SoundMode { RING, VIBRATE, SILENT }

    fun soundMode(ringerMode: Int): SoundMode = when (ringerMode) {
        AudioManager.RINGER_MODE_VIBRATE -> SoundMode.VIBRATE
        AudioManager.RINGER_MODE_SILENT -> SoundMode.SILENT
        else -> SoundMode.RING
    }

    /** Ring -> Vibrate -> Silent -> Ring. */
    fun nextSoundMode(mode: SoundMode): SoundMode = when (mode) {
        SoundMode.RING -> SoundMode.VIBRATE
        SoundMode.VIBRATE -> SoundMode.SILENT
        SoundMode.SILENT -> SoundMode.RING
    }

    fun ringerMode(mode: SoundMode): Int = when (mode) {
        SoundMode.RING -> AudioManager.RINGER_MODE_NORMAL
        SoundMode.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
        SoundMode.SILENT -> AudioManager.RINGER_MODE_SILENT
    }

    enum class SoundModeOutcome { APPLIED, NEEDS_POLICY_ACCESS, FAILED }

    /**
     * Judge a setRingerMode attempt by what the system actually
     * reports afterwards (never assume): Android/One UI may
     * refuse Silent (or leaving Silent) without notification
     * policy (Do Not Disturb) access — silently on some builds,
     * SecurityException on others. Not applied + no policy
     * access = tell the user and open the policy-access screen;
     * not applied despite access = plain failure.
     */
    fun soundModeOutcome(target: SoundMode, actualRingerMode: Int,
                         policyAccessGranted: Boolean): SoundModeOutcome = when {
        soundMode(actualRingerMode) == target -> SoundModeOutcome.APPLIED
        !policyAccessGranted -> SoundModeOutcome.NEEDS_POLICY_ACCESS
        else -> SoundModeOutcome.FAILED
    }

    /**
     * Is a touch inside the leading speaker-icon tap zone?
     * Portrait: x before the track. Landscape rotated row:
     * leading end is the bottom (camera-left) or top
     * (camera-right). Panel vertical pill: leading end is the bottom.
     * [zonePx] is [ICON_TAP_ZONE_DP] in px (panel: its track
     * start). The rest of the pill is drag-only, so a tap on the
     * icon never fights the slider and a drag from the icon
     * still slides once it moves past the touch slop.
     */
    fun inIconTapZone(vertical: Boolean, leadingAtBottom: Boolean,
                      x: Float, y: Float, width: Float, height: Float,
                      zonePx: Float): Boolean = when {
        !vertical -> x < zonePx
        leadingAtBottom -> y > height - zonePx
        else -> y < zonePx
    }

    /** Same relative mapping in percent (display/test convenience). */
    fun relativePercent(startPercent: Int, deltaPercent: Float): Int =
        (startPercent + deltaPercent).roundToInt().coerceIn(0, 100)

    fun percent(level: Int, max: Int): Int =
        if (max <= 0) 0 else (levelToFraction(level, max) * 100).roundToInt()
}
