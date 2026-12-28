package com.mahdiwafy.capsule.core

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeLogicTest {
    @Test fun streamChoiceFollowsCallState() {
        assertEquals(AudioManager.STREAM_MUSIC, VolumeLogic.chooseStream(AudioManager.MODE_NORMAL))
        assertEquals(AudioManager.STREAM_MUSIC, VolumeLogic.chooseStream(AudioManager.MODE_RINGTONE))
        assertEquals(AudioManager.STREAM_VOICE_CALL, VolumeLogic.chooseStream(AudioManager.MODE_IN_CALL))
        assertEquals(AudioManager.STREAM_VOICE_CALL,
            VolumeLogic.chooseStream(AudioManager.MODE_IN_COMMUNICATION))
    }

    @Test fun mediaAlwaysCallSliderOnlyDuringCall() {
        assertEquals(listOf(AudioManager.STREAM_MUSIC), VolumeLogic.streamsFor(false))
        assertEquals(
            listOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_VOICE_CALL),
            VolumeLogic.streamsFor(true))
    }

    @Test fun levelFractionRoundTrip() {
        for (max in listOf(1, 5, 15, 25, 100)) {
            for (level in 0..max) {
                assertEquals(level, VolumeLogic.fractionToLevel(
                    VolumeLogic.levelToFraction(level, max), max))
            }
        }
    }

    @Test fun styleDefaultsToPanelAndMigratesLegacy() {
        // Fresh install / no stored choice: the panel.
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(null, 0))
        // 1.2.0 backup: island slider -> panel, system stays system.
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(null, 0))
        assertEquals(VolumeLogic.Style.SYSTEM, VolumeLogic.style(null, 1))
        // Stored choice wins over the legacy key, all three styles.
        // Ordinal 0 was the standalone vertical pill in 1.3.0; it is the
        // panel since 1.3.1, so that choice carries over to the panel.
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(0, 1))
        assertEquals(VolumeLogic.Style.DYNAMIC_ISLAND, VolumeLogic.style(1, 0))
        assertEquals(VolumeLogic.Style.SYSTEM, VolumeLogic.style(2, 0))
        // Corrupt values fall back to the default, never crash.
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(99, 0))
        assertEquals(VolumeLogic.Style.PANEL, VolumeLogic.style(-1, 1))
    }

    @Test fun touchFractionVerticalAndHorizontal() {
        // Vertical: top full, bottom silent, middle half; margin clamps.
        assertEquals(1f, VolumeLogic.touchFraction(true, 0f, 0f, 68f, 316f), 0.001f)
        assertEquals(0f, VolumeLogic.touchFraction(true, 0f, 316f, 68f, 316f), 0.001f)
        assertEquals(0.5f, VolumeLogic.touchFraction(true, 0f, 158f, 68f, 316f), 0.001f)
        assertEquals(1f, VolumeLogic.touchFraction(true, 0f, -40f, 68f, 316f), 0.001f)
        assertEquals(0f, VolumeLogic.touchFraction(true, 0f, 400f, 68f, 316f), 0.001f)
        // The whole right-edge column works, not just the pill's x range.
        assertEquals(0.5f, VolumeLogic.touchFraction(true, 999f, 158f, 68f, 316f), 0.001f)
        // Horizontal: left silent, right full.
        assertEquals(0f, VolumeLogic.touchFraction(false, 0f, 0f, 316f, 68f), 0.001f)
        assertEquals(1f, VolumeLogic.touchFraction(false, 316f, 0f, 316f, 68f), 0.001f)
        assertEquals(0.25f, VolumeLogic.touchFraction(false, 79f, 0f, 316f, 68f), 0.001f)
        assertEquals(0f, VolumeLogic.touchFraction(false, -10f, 0f, 316f, 68f), 0.001f)
        assertEquals(1f, VolumeLogic.touchFraction(false, 999f, 0f, 316f, 68f), 0.001f)
        // Degenerate sizes never divide by zero.
        assertTrue(VolumeLogic.touchFraction(true, 0f, 0f, 0f, 0f) == 0f)
        assertTrue(VolumeLogic.touchFraction(false, 0f, 0f, 0f, 0f) == 0f)
        // A mid-pill tap lands on the matching stream step.
        assertEquals(8, VolumeLogic.fractionToLevel(
            VolumeLogic.touchFraction(true, 0f, 150f, 68f, 316f), 15))
    }

    @Test fun relativeSlidingFollowsDeltaNotFingerPosition() {
        // Wafy's example: volume 70%, finger starts at the 100 spot and
        // slides to the 60 spot (delta -40) -> 30%, never a jump to 60/100.
        assertEquals(30, VolumeLogic.relativePercent(70, 60f - 100f))
        assertEquals(30, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = false,
            dx = 120f - 200f, dy = 0f, width = 200f, height = 48f))
        assertEquals(30, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = true,
            dx = 0f, dy = 68f, width = 48f, height = 170f))
        assertEquals(90, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = true,
            dx = 0f, dy = -34f, width = 48f, height = 170f))
        // 1.4.31 camera-right: leading at top, drag toward the
        // trailing bottom raises, drag up lowers (rotated
        // portrait drag-right).
        assertEquals(90, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = true,
            dx = 0f, dy = 34f, width = 48f, height = 170f,
            verticalLeadingAtBottom = false))
        assertEquals(30, VolumeLogic.relativeLevel(
            startLevel = 70, max = 100, vertical = true,
            dx = 0f, dy = -68f, width = 48f, height = 170f,
            verticalLeadingAtBottom = false))
        // A tap (zero delta) never changes the level, wherever it lands.
        assertEquals(70, VolumeLogic.relativeLevel(70, 100, false, 0f, 0f, 200f, 48f))
        assertEquals(70, VolumeLogic.relativeLevel(70, 100, true, 0f, 0f, 48f, 170f))
        // Real stream steps: media max 15, start 10, slide -1/3 travel -> 5.
        assertEquals(5, VolumeLogic.relativeLevel(10, 15, false, -80f, 0f, 240f, 48f))
    }

    @Test fun relativeSlidingClampsToRange() {
        assertEquals(100, VolumeLogic.relativePercent(70, 80f))
        assertEquals(0, VolumeLogic.relativePercent(70, -120f))
        assertEquals(15, VolumeLogic.relativeLevel(10, 15, false, 999f, 0f, 240f, 48f))
        assertEquals(0, VolumeLogic.relativeLevel(10, 15, true, 0f, 999f, 48f, 170f))
        assertEquals(0, VolumeLogic.relativeLevel(10, 0, false, 50f, 0f, 240f, 48f))
        assertEquals(10, VolumeLogic.relativeLevel(10, 15, false, 50f, 0f, 0f, 0f))
    }

    @Test fun mappingClampsAndPercents() {
        assertEquals(0, VolumeLogic.fractionToLevel(-0.5f, 15))
        assertEquals(15, VolumeLogic.fractionToLevel(1.5f, 15))
        assertEquals(0, VolumeLogic.percent(0, 15))
        assertEquals(100, VolumeLogic.percent(15, 15))
        assertEquals(47, VolumeLogic.percent(7, 15))
        assertEquals(0, VolumeLogic.percent(3, 0))
        assertEquals(0, VolumeLogic.fractionToLevel(0.5f, 0))
    }

    @Test fun islandVolumeGeometryOneSetBothOrientations() {
        // 1.4.32 (Wafy: portrait volume good, extend downward a
        // little, bar fatter; landscape identical rotated).
        // Track 6 -> 10dp, row 32 -> 36dp: with a 28dp camera
        // strip the card is 264x70dp single (was 264x66), call
        // 264x106 (was 264x98); landscape swaps the pair.
        assertEquals(13, VolumeLogic.TRACK_DP)
        assertEquals(40, VolumeLogic.ROW_DP)
        assertEquals(264, VolumeLogic.LENGTH_DP)
        assertEquals(30, VolumeLogic.RADIUS_DP)
        assertEquals(38, VolumeLogic.cameraStripDp(32))
        assertEquals(84, VolumeLogic.thicknessDp(38, callActive = false))
        assertEquals(124, VolumeLogic.thicknessDp(38, callActive = true))
        // Inside the slider, portrait insets both ways: icon
        // centre 22, track 40 -> 264-22. No percent since 1.4.38
        // (Wafy): the track stretches into the old percent slot
        // and ends 22dp from the trailing edge — the icon-centre
        // distance — so both ends balance and trailing is clean.
        // Track length 202dp portrait AND landscape (one set of
        // numbers, rotated; drag span identical both ways).
        assertEquals(22, VolumeLogic.ICON_CENTER_DP)
        assertEquals(40, VolumeLogic.TRACK_START_DP)
        assertEquals(22, VolumeLogic.TRACK_END_INSET_DP)
        assertEquals(VolumeLogic.ICON_CENTER_DP, VolumeLogic.TRACK_END_INSET_DP)
        assertEquals(202, VolumeLogic.trackLengthDp())
        assertEquals(40, VolumeLogic.ICON_TAP_ZONE_DP)
    }

    @Test fun flickWhileVolumeOpenExtendsNeverToggles() {
        // 1.4.8 landscape jiggle: shake tail retriggered the flick
        // while the pill was open and toggled it closed/open.
        assertEquals(VolumeLogic.FlickAction.EXTEND, VolumeLogic.flickAction(
            VolumeLogic.Style.DYNAMIC_ISLAND, volumeOpen = true, panelOpen = false))
        assertEquals(VolumeLogic.FlickAction.OPEN, VolumeLogic.flickAction(
            VolumeLogic.Style.DYNAMIC_ISLAND, volumeOpen = false, panelOpen = false))
        assertEquals(VolumeLogic.FlickAction.EXTEND, VolumeLogic.flickAction(
            VolumeLogic.Style.PANEL, volumeOpen = false, panelOpen = true))
        assertEquals(VolumeLogic.FlickAction.SYSTEM, VolumeLogic.flickAction(
            VolumeLogic.Style.SYSTEM, volumeOpen = true, panelOpen = true))
    }

    @Test fun volumeStepChoicesAndSanitize() {
        assertEquals(listOf(0, 1, 2, 5, 10), VolumeLogic.STEP_CHOICES)
        // Default/absent/corrupt = System (old feel).
        assertEquals(0, VolumeLogic.stepPercent(null))
        assertEquals(0, VolumeLogic.stepPercent(0))
        assertEquals(0, VolumeLogic.stepPercent(3))
        assertEquals(0, VolumeLogic.stepPercent(-5))
        for (c in VolumeLogic.STEP_CHOICES) assertEquals(c, VolumeLogic.stepPercent(c))
    }

    @Test fun volumeStepLevelsOnRealStreams() {
        // System = one stream step everywhere.
        assertEquals(1, VolumeLogic.stepLevels(15, 0))
        assertEquals(1, VolumeLogic.stepLevels(5, 0))
        // Media max 15: 1/2/5% are below stream granularity and
        // collapse to one level; 10% = 2 levels (1.5 rounds up).
        assertEquals(1, VolumeLogic.stepLevels(15, 1))
        assertEquals(1, VolumeLogic.stepLevels(15, 2))
        assertEquals(1, VolumeLogic.stepLevels(15, 5))
        assertEquals(2, VolumeLogic.stepLevels(15, 10))
        // In-call max 5: every percent choice is one level.
        for (c in listOf(1, 2, 5, 10)) assertEquals(1, VolumeLogic.stepLevels(5, c))
        // A fine stream honours the percent.
        assertEquals(1, VolumeLogic.stepLevels(100, 1))
        assertEquals(2, VolumeLogic.stepLevels(100, 2))
        assertEquals(5, VolumeLogic.stepLevels(100, 5))
        assertEquals(10, VolumeLogic.stepLevels(100, 10))
        assertEquals(1, VolumeLogic.stepLevels(0, 10))
    }

    @Test fun volumeStepQuantizesDragFromStart() {
        // 10% on max 100, start 70: raw 73 is under half a step
        // (no move), 76 snaps to 80, 64 snaps to 60, tap = 70.
        assertEquals(70, VolumeLogic.quantizeFromStart(70, 70f, 100, 10))
        assertEquals(70, VolumeLogic.quantizeFromStart(70, 73f, 100, 10))
        assertEquals(80, VolumeLogic.quantizeFromStart(70, 76f, 100, 10))
        assertEquals(60, VolumeLogic.quantizeFromStart(70, 64f, 100, 10))
        // Start offset preserved (relative): start 73, +10 raw -> 83.
        assertEquals(83, VolumeLogic.quantizeFromStart(73, 83f, 100, 10))
        // Ends always reachable even off-grid.
        assertEquals(100, VolumeLogic.quantizeFromStart(95, 130f, 100, 10))
        assertEquals(0, VolumeLogic.quantizeFromStart(5, -30f, 100, 10))
        // System step = plain rounding, the old behaviour.
        assertEquals(73, VolumeLogic.quantizeFromStart(70, 73.4f, 100, 0))
    }

    @Test fun volumeStepAppliesToRelativeDragBothOrientations() {
        // Portrait drag right 30% of span from 70, step 10%:
        // ticks at 2/12/22% -> 3 steps -> 100. 4% of span
        // already crossed the early first tick (1.4.53;
        // 1.4.52 truncate left it dead) -> 80. Under the
        // first tick (1% of span) still stays.
        assertEquals(100, VolumeLogic.relativeLevel(70, 100, false,
            dx = 60f, dy = 0f, width = 200f, height = 48f, stepPercent = 10))
        assertEquals(80, VolumeLogic.relativeLevel(70, 100, false,
            dx = 8f, dy = 0f, width = 200f, height = 48f, stepPercent = 10))
        assertEquals(70, VolumeLogic.relativeLevel(70, 100, false,
            dx = 2f, dy = 0f, width = 200f, height = 48f, stepPercent = 10))
        // Landscape camera-left (leading bottom): drag up = raise.
        // 17px (8.4% of span) crosses the first 10% tick now;
        // 21px (10.4%) is still one tick (next at 12%).
        assertEquals(80, VolumeLogic.relativeLevel(70, 100, true,
            dx = 0f, dy = -17f, width = 48f, height = 202f,
            verticalLeadingAtBottom = true, stepPercent = 10))
        assertEquals(80, VolumeLogic.relativeLevel(70, 100, true,
            dx = 0f, dy = -21f, width = 48f, height = 202f,
            verticalLeadingAtBottom = true, stepPercent = 10))
        // Landscape camera-right (leading top): drag down = raise.
        assertEquals(80, VolumeLogic.relativeLevel(70, 100, true,
            dx = 0f, dy = 21f, width = 48f, height = 202f,
            verticalLeadingAtBottom = false, stepPercent = 10))
        // Media max 15 step 10% = 2 levels per tick: start 10,
        // 20% travel -> ticks at 2/12% -> 14; 9% travel -> one
        // tick -> 12 (1.4.52: dead until 10%).
        assertEquals(14, VolumeLogic.relativeLevel(10, 15, false,
            dx = 40.4f, dy = 0f, width = 202f, height = 48f, stepPercent = 10))
        assertEquals(12, VolumeLogic.relativeLevel(10, 15, false,
            dx = 18f, dy = 0f, width = 202f, height = 48f, stepPercent = 10))
        // Tap (zero delta) never moves, any step.
        assertEquals(70, VolumeLogic.relativeLevel(70, 100, false,
            0f, 0f, 200f, 48f, stepPercent = 10))
    }

    @Test fun volumeStepSwipeEarlyFirstTickAllChoices() {
        // 1.4.53 (Wafy: swipe susah setelah 1.4.52): truncate
        // meant under one full step nothing moved — dead zone
        // 20.2dp at step 10% on the 202dp track. Now the first
        // tick lands after min(half step, 2% of travel) and
        // later ticks keep the step spacing. Media max 15,
        // start 7, span 200px: under the first tick = no move,
        // just over = one step (1 level for 1/2/5%, 2 for 10%).
        for ((step, underPx, overPx, landed) in listOf(
            listOf(1, 0, 2, 8), listOf(2, 1, 3, 8),
            listOf(5, 3, 5, 8), listOf(10, 3, 5, 9))) {
            assertEquals(7, VolumeLogic.relativeLevel(7, 15, false,
                dx = underPx.toFloat(), dy = 0f, width = 200f,
                height = 48f, stepPercent = step))
            assertEquals(landed, VolumeLogic.relativeLevel(7, 15, false,
                dx = overPx.toFloat(), dy = 0f, width = 200f,
                height = 48f, stepPercent = step))
            // Reverse swipe mirrors it.
            assertEquals(7 - (landed - 7),
                VolumeLogic.relativeLevel(7, 15, false,
                    dx = -overPx.toFloat(), dy = 0f, width = 200f,
                    height = 48f, stepPercent = step))
        }
        // Step spacing after the first tick is unchanged:
        // step 10% ticks at 2/12/22% of travel, so 11% is one
        // tick and 13% is two.
        assertEquals(9, VolumeLogic.relativeLevel(7, 15, false,
            dx = 22f, dy = 0f, width = 200f, height = 48f, stepPercent = 10))
        assertEquals(11, VolumeLogic.relativeLevel(7, 15, false,
            dx = 26f, dy = 0f, width = 200f, height = 48f, stepPercent = 10))
        // System gets the same early tick: media spacing is
        // one level (6.7% of travel), first tick at 2%, second
        // at 8.7% — 3px stays, 5px ticks, 17px still one,
        // 19px two. Call max 5 System spacing is 20% of travel
        // (40dp; half-step rounding was a 20dp dead zone):
        // first tick still at 2%, second at 22%.
        assertEquals(7, VolumeLogic.relativeLevel(7, 15, false,
            dx = 3f, dy = 0f, width = 200f, height = 48f, stepPercent = 0))
        assertEquals(8, VolumeLogic.relativeLevel(7, 15, false,
            dx = 5f, dy = 0f, width = 200f, height = 48f, stepPercent = 0))
        assertEquals(8, VolumeLogic.relativeLevel(7, 15, false,
            dx = 17f, dy = 0f, width = 200f, height = 48f, stepPercent = 0))
        assertEquals(9, VolumeLogic.relativeLevel(7, 15, false,
            dx = 19f, dy = 0f, width = 200f, height = 48f, stepPercent = 0))
        assertEquals(3, VolumeLogic.relativeLevel(2, 5, false,
            dx = 5f, dy = 0f, width = 200f, height = 48f, stepPercent = 0))
        assertEquals(3, VolumeLogic.relativeLevel(2, 5, false,
            dx = 43f, dy = 0f, width = 200f, height = 48f, stepPercent = 0))
        assertEquals(4, VolumeLogic.relativeLevel(2, 5, false,
            dx = 45f, dy = 0f, width = 200f, height = 48f, stepPercent = 0))
        // Ends reachable by swiping far, any step.
        assertEquals(15, VolumeLogic.steppedDragLevel(13, 15, 0.5f, 10))
        assertEquals(0, VolumeLogic.steppedDragLevel(2, 15, -0.5f, 10))
        assertEquals(15, VolumeLogic.steppedDragLevel(7, 15, 1f, 1))
        assertEquals(0, VolumeLogic.steppedDragLevel(7, 15, -1f, 5))
        assertEquals(15, VolumeLogic.steppedDragLevel(7, 15, 1f, 0))
        assertEquals(0, VolumeLogic.steppedDragLevel(7, 15, -1f, 0))
        // Panel vertical (leading top, drag down raises) and
        // expanded rows share relativeLevel via VolumeController;
        // vertical travel obeys the same early tick.
        assertEquals(8, VolumeLogic.relativeLevel(7, 15, true,
            dx = 0f, dy = 9f, width = 48f, height = 200f,
            verticalLeadingAtBottom = false, stepPercent = 5))
        assertEquals(7, VolumeLogic.relativeLevel(7, 15, true,
            dx = 0f, dy = 3f, width = 48f, height = 200f,
            verticalLeadingAtBottom = false, stepPercent = 5))
    }

    @Test fun volumeStepTapStep() {
        assertEquals(80, VolumeLogic.steppedLevel(70, 100, 1, 10))
        assertEquals(60, VolumeLogic.steppedLevel(70, 100, -1, 10))
        assertEquals(71, VolumeLogic.steppedLevel(70, 100, 1, 0))
        assertEquals(100, VolumeLogic.steppedLevel(98, 100, 1, 10))
        assertEquals(0, VolumeLogic.steppedLevel(2, 100, -1, 10))
        // In-call max 5, step 10% still one level.
        assertEquals(4, VolumeLogic.steppedLevel(3, 5, 1, 10))
    }

    @Test fun soundModeCyclesRingVibrateSilent() {
        assertEquals(VolumeLogic.SoundMode.VIBRATE,
            VolumeLogic.nextSoundMode(VolumeLogic.SoundMode.RING))
        assertEquals(VolumeLogic.SoundMode.SILENT,
            VolumeLogic.nextSoundMode(VolumeLogic.SoundMode.VIBRATE))
        assertEquals(VolumeLogic.SoundMode.RING,
            VolumeLogic.nextSoundMode(VolumeLogic.SoundMode.SILENT))
        // Full cycle returns to start.
        var m = VolumeLogic.SoundMode.RING
        repeat(3) { m = VolumeLogic.nextSoundMode(m) }
        assertEquals(VolumeLogic.SoundMode.RING, m)
        // Ringer-mode mapping round-trips.
        for (mode in VolumeLogic.SoundMode.entries) {
            assertEquals(mode, VolumeLogic.soundMode(VolumeLogic.ringerMode(mode)))
        }
        assertEquals(AudioManager.RINGER_MODE_NORMAL,
            VolumeLogic.ringerMode(VolumeLogic.SoundMode.RING))
        assertEquals(VolumeLogic.SoundMode.RING, VolumeLogic.soundMode(-99))
    }

    @Test fun soundModeOutcomeJudgesActualMode() {
        // Applied: system reports the target.
        assertEquals(VolumeLogic.SoundModeOutcome.APPLIED,
            VolumeLogic.soundModeOutcome(VolumeLogic.SoundMode.SILENT,
                AudioManager.RINGER_MODE_SILENT, policyAccessGranted = false))
        // Refused Silent without policy access: tell + settings.
        assertEquals(VolumeLogic.SoundModeOutcome.NEEDS_POLICY_ACCESS,
            VolumeLogic.soundModeOutcome(VolumeLogic.SoundMode.SILENT,
                AudioManager.RINGER_MODE_VIBRATE, policyAccessGranted = false))
        // Refused despite access: plain failure, not permission.
        assertEquals(VolumeLogic.SoundModeOutcome.FAILED,
            VolumeLogic.soundModeOutcome(VolumeLogic.SoundMode.SILENT,
                AudioManager.RINGER_MODE_VIBRATE, policyAccessGranted = true))
        // Leaving Silent refused without access: same honest path.
        assertEquals(VolumeLogic.SoundModeOutcome.NEEDS_POLICY_ACCESS,
            VolumeLogic.soundModeOutcome(VolumeLogic.SoundMode.RING,
                AudioManager.RINGER_MODE_SILENT, policyAccessGranted = false))
    }

    @Test fun iconTapZoneIsLeadingEndOnly() {
        // Portrait 264x36dp at density 1: icon zone x<40.
        assertTrue(VolumeLogic.inIconTapZone(false, true, 22f, 18f, 264f, 36f, 40f))
        assertTrue(!VolumeLogic.inIconTapZone(false, true, 100f, 18f, 264f, 36f, 40f))
        assertTrue(!VolumeLogic.inIconTapZone(false, true, 250f, 18f, 264f, 36f, 40f))
        // Landscape camera-left: leading (icon) at the bottom.
        assertTrue(VolumeLogic.inIconTapZone(true, true, 18f, 242f, 36f, 264f, 40f))
        assertTrue(!VolumeLogic.inIconTapZone(true, true, 18f, 22f, 36f, 264f, 40f))
        // Landscape camera-right: leading (icon) at the top.
        assertTrue(VolumeLogic.inIconTapZone(true, false, 18f, 22f, 36f, 264f, 40f))
        assertTrue(!VolumeLogic.inIconTapZone(true, false, 18f, 242f, 36f, 264f, 40f))
    }

    @Test fun muteRestorePerStreamExact() {
        // Tap icon above minimum: drop to 0/lowest, remember exact.
        assertEquals(VolumeLogic.MuteToggle(0, 11),
            VolumeLogic.muteToggle(11, minLevel = 0, maxLevel = 15, savedLevel = null))
        // Tap again: restore exactly, memory forgotten.
        assertEquals(VolumeLogic.MuteToggle(11, null),
            VolumeLogic.muteToggle(0, minLevel = 0, maxLevel = 15, savedLevel = 11))
        // In-call minimum is 1, not 0: mute lands there.
        assertEquals(VolumeLogic.MuteToggle(1, 4),
            VolumeLogic.muteToggle(4, minLevel = 1, maxLevel = 5, savedLevel = null))
        assertEquals(VolumeLogic.MuteToggle(4, null),
            VolumeLogic.muteToggle(1, minLevel = 1, maxLevel = 5, savedLevel = 4))
        // No memory at minimum (reached by hand): unmute to half.
        assertEquals(VolumeLogic.MuteToggle(7, null),
            VolumeLogic.muteToggle(0, minLevel = 0, maxLevel = 15, savedLevel = null))
        // Per stream: memories are independent values.
        val media = VolumeLogic.muteToggle(9, 0, 15, null)
        val alarm = VolumeLogic.muteToggle(3, 0, 7, null)
        assertEquals(9, VolumeLogic.muteToggle(0, 0, 15, media.savedLevel).targetLevel)
        assertEquals(3, VolumeLogic.muteToggle(0, 0, 7, alarm.savedLevel).targetLevel)
    }

    @Test fun manualDragFromZeroCancelsRestore() {
        assertTrue(VolumeLogic.manualMoveCancelsRestore(0, 3, minLevel = 0))
        assertTrue(VolumeLogic.manualMoveCancelsRestore(1, 2, minLevel = 1))
        // Drag that stays at minimum, or moves above it, keeps memory.
        assertTrue(!VolumeLogic.manualMoveCancelsRestore(0, 0, minLevel = 0))
        assertTrue(!VolumeLogic.manualMoveCancelsRestore(5, 8, minLevel = 0))
        assertTrue(!VolumeLogic.manualMoveCancelsRestore(5, 0, minLevel = 0))
    }

    @Test fun expandedStreamOrder() {
        // Media, Notification, Ringtone, Alarm, AI assistant.
        assertEquals(listOf(AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_RING,
            AudioManager.STREAM_ALARM, VolumeLogic.STREAM_ASSISTANT),
            VolumeLogic.expandedStreams(callActive = false))
        // In-call only during a call, directly under Media.
        assertEquals(listOf(AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_VOICE_CALL,
            AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_RING,
            AudioManager.STREAM_ALARM, VolumeLogic.STREAM_ASSISTANT),
            VolumeLogic.expandedStreams(callActive = true))
        // Assistant stream unreadable on this phone: row omitted,
        // order of the rest unchanged. Stream 11 is the hidden
        // @SystemApi STREAM_ASSISTANT value.
        assertEquals(11, VolumeLogic.STREAM_ASSISTANT)
        assertEquals(listOf(AudioManager.STREAM_MUSIC,
            AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_RING,
            AudioManager.STREAM_ALARM),
            VolumeLogic.expandedStreams(callActive = false,
                assistantAvailable = false))
    }

    @Test fun soundModeCycleLabelsAndHighlights() {
        // Strip cycle Sound -> Vibrate -> Mute -> Sound.
        assertEquals("Sound", VolumeLogic.soundModeLabel(VolumeLogic.SoundMode.RING))
        assertEquals("Vibrate", VolumeLogic.soundModeLabel(VolumeLogic.SoundMode.VIBRATE))
        assertEquals("Mute", VolumeLogic.soundModeLabel(VolumeLogic.SoundMode.SILENT))
        // Answer-pill highlights: green / yellow-orange / red.
        assertEquals(0xFF34C759.toInt(),
            VolumeLogic.soundModeHighlight(VolumeLogic.SoundMode.RING))
        assertEquals(0xFFFF9F0A.toInt(),
            VolumeLogic.soundModeHighlight(VolumeLogic.SoundMode.VIBRATE))
        assertEquals(0xFFFF453A.toInt(),
            VolumeLogic.soundModeHighlight(VolumeLogic.SoundMode.SILENT))
        // DND red active, grey inactive.
        assertEquals(0xFFFF453A.toInt(), VolumeLogic.dndHighlight(true))
        assertEquals(0xFF3A3A3C.toInt(), VolumeLogic.dndHighlight(false))
    }

    @Test fun dndOutcomeJudgesActualFilter() {
        val all = 1 // INTERRUPTION_FILTER_ALL
        val priority = 2
        assertEquals(VolumeLogic.DndOutcome.APPLIED,
            VolumeLogic.dndOutcome(true, priority, all, policyAccessGranted = true))
        assertEquals(VolumeLogic.DndOutcome.APPLIED,
            VolumeLogic.dndOutcome(false, all, all, policyAccessGranted = false))
        // Silently refused without policy access: toast + settings.
        assertEquals(VolumeLogic.DndOutcome.NEEDS_POLICY_ACCESS,
            VolumeLogic.dndOutcome(true, all, all, policyAccessGranted = false))
        assertEquals(VolumeLogic.DndOutcome.NEEDS_POLICY_ACCESS,
            VolumeLogic.dndOutcome(false, priority, all, policyAccessGranted = false))
        // Refused despite access: plain failure.
        assertEquals(VolumeLogic.DndOutcome.FAILED,
            VolumeLogic.dndOutcome(true, all, all, policyAccessGranted = true))
    }

    @Test fun volumeGesturesPortrait() {
        val t = 24f
        // Compact: up hides, down expands.
        assertEquals(VolumeLogic.VolumeGesture.HIDE,
            VolumeLogic.volumeGesture(false, false, true, 0f, -40f, t))
        assertEquals(VolumeLogic.VolumeGesture.EXPAND,
            VolumeLogic.volumeGesture(false, false, true, 0f, 40f, t))
        // Expanded: up hides, down again (swipe back) collapses.
        assertEquals(VolumeLogic.VolumeGesture.HIDE,
            VolumeLogic.volumeGesture(false, true, true, 0f, -40f, t))
        assertEquals(VolumeLogic.VolumeGesture.COLLAPSE,
            VolumeLogic.volumeGesture(false, true, true, 0f, 40f, t))
        // Sliding drag (horizontal dominant) / short swipe: none.
        assertEquals(VolumeLogic.VolumeGesture.NONE,
            VolumeLogic.volumeGesture(false, false, true, 80f, 30f, t))
        assertEquals(VolumeLogic.VolumeGesture.NONE,
            VolumeLogic.volumeGesture(false, false, true, 0f, 10f, t))
    }

    @Test fun volumeGesturesLandscapeRotatedBar() {
        val t = 24f
        // Camera-left compact bar: toward camera (left) hides,
        // away (right) expands.
        assertEquals(VolumeLogic.VolumeGesture.HIDE,
            VolumeLogic.volumeGesture(true, false, camSideLeft = true, -40f, 0f, t))
        assertEquals(VolumeLogic.VolumeGesture.EXPAND,
            VolumeLogic.volumeGesture(true, false, camSideLeft = true, 40f, 0f, t))
        // Camera-right: mirrored.
        assertEquals(VolumeLogic.VolumeGesture.HIDE,
            VolumeLogic.volumeGesture(true, false, camSideLeft = false, 40f, 0f, t))
        assertEquals(VolumeLogic.VolumeGesture.EXPAND,
            VolumeLogic.volumeGesture(true, false, camSideLeft = false, -40f, 0f, t))
        // Vertical sliding along the bar never triggers it.
        assertEquals(VolumeLogic.VolumeGesture.NONE,
            VolumeLogic.volumeGesture(true, false, true, 30f, 80f, t))
        // Expanded in the sidepill (1.4.42): rotated gesture —
        // toward camera hides, away collapses to compact.
        assertEquals(VolumeLogic.VolumeGesture.HIDE,
            VolumeLogic.volumeGesture(true, true, true, -40f, 0f, t))
        assertEquals(VolumeLogic.VolumeGesture.COLLAPSE,
            VolumeLogic.volumeGesture(true, true, true, 40f, 0f, t))
        assertEquals(VolumeLogic.VolumeGesture.HIDE,
            VolumeLogic.volumeGesture(true, true, false, 40f, 0f, t))
        assertEquals(VolumeLogic.VolumeGesture.COLLAPSE,
            VolumeLogic.volumeGesture(true, true, false, -40f, 0f, t))
    }

    @Test fun cameraStripGeometryLandscapeEqualsPortrait() {
        // Wafy 2026-12-26 10:36: landscape strip is this exact
        // portrait strip rotated into the sidepill at the side
        // camera (never the notch) — same numbers, no variant.
        assertEquals(44, VolumeLogic.STRIP_GAP_DP)
        assertEquals(12, VolumeLogic.STRIP_MARGIN_DP)
        // 1.4.51 (Wafy: 84x28 read as a stretched ellipse):
        // capped at 80dp, centred in the 110dp half, so 15dp
        // margin at the pill end and 15dp before the hole gap;
        // inset 4dp on the 38dp strip = 30dp button height.
        assertEquals(80, VolumeLogic.STRIP_BUTTON_MAX_DP)
        assertEquals(80, VolumeLogic.stripButtonWidthDp(264))
        assertEquals(15, VolumeLogic.stripButtonMarginDp(264))
        assertEquals(4, VolumeLogic.STRIP_BUTTON_INSET_DP)
        assertEquals(30, 38 - 2 * VolumeLogic.STRIP_BUTTON_INSET_DP)
        // Narrower card: margin floor wins over the cap.
        assertEquals(64, VolumeLogic.stripButtonWidthDp(220))
        assertEquals(12, VolumeLogic.stripButtonMarginDp(220))
        assertEquals(VolumeLogic.stripButtonWidthDp(VolumeLogic.LENGTH_DP),
            VolumeLogic.stripButtonWidthDp(264))
    }
}
