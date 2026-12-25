package com.mahdiwafy.capsule.core

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {
    val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("island", Context.MODE_PRIVATE)

    init {
        // Run the 1.4.8 hide-in-landscape default-off reset once, so
        // the Settings switch (which reads the raw key) agrees.
        @Suppress("UNUSED_EXPRESSION") hideLandscape
    }

    private fun b(key: String, def: Boolean) = sp.getBoolean(key, def)
    fun set(key: String, value: Boolean) = sp.edit().putBoolean(key, value).apply()
    fun setInt(key: String, value: Int) = sp.edit().putInt(key, value).apply()

    // Features
    val fMessages get() = b(F_MESSAGES, true)
    val fMedia get() = b(F_MEDIA, true)
    val fCalls get() = b(F_CALLS, true)
    val fTimers get() = b(F_TIMERS, true)
    val fNav get() = b(F_NAV, true)
    val fProgress get() = b(F_PROGRESS, true)
    val fSystem get() = b(F_SYSTEM, true)
    val fPrivacyDots get() = b(F_PRIVACY_DOTS, true)
    val fAll get() = b(F_ALL, true)
    val fLive get() = b(F_LIVE, true)
    val fPayments get() = b(F_PAYMENTS, true)
    val fRecording get() = b(F_RECORDING, true)

    // Behaviour
    val showIdle get() = b(SHOW_IDLE, true)
    /** When nothing runs: hidden, just the camera hole, or the info pill (2.4). */
    val idleStyle: IdleInfo.Style get() = when {
        !showIdle -> IdleInfo.Style.HIDDEN
        sp.getString(IDLE_STYLE, null) == IdleInfo.Style.INFO.name -> IdleInfo.Style.INFO
        else -> IdleInfo.Style.CAMERA
    }
    fun setIdleStyle(s: IdleInfo.Style) = sp.edit().putBoolean(SHOW_IDLE, s != IdleInfo.Style.HIDDEN)
        .putString(IDLE_STYLE, if (s == IdleInfo.Style.INFO) s.name else IdleInfo.Style.CAMERA.name).apply()
    val idleLeft get() = item(IDLE_LEFT, IdleInfo.Item.TIME)
    val idleRight get() = item(IDLE_RIGHT, IdleInfo.Item.BATTERY)
    private fun item(key: String, def: IdleInfo.Item) = runCatching { IdleInfo.Item.valueOf(sp.getString(key, def.name)!!) }.getOrDefault(def)
    fun setIdleItem(left: Boolean, item: IdleInfo.Item) = sp.edit().putString(if (left) IDLE_LEFT else IDLE_RIGHT, item.name).apply()

    /** Pop-up (expanded island) width: 0 narrow, 1 standard, 2 wide. */
    val popupWidth get() = sp.getInt(POPUP_WIDTH, 1).coerceIn(0, 2)
    val popupLargeText get() = b(POPUP_LARGE_TEXT, false)
    val peek get() = b(PEEK, true)
    /** Tap the compact island to preview the full notification instead of opening the app. */
    val tapPreview get() = b(TAP_PREVIEW, true)
    val unlockAnim get() = b(UNLOCK_ANIM, true)
    val connectivity get() = b(CONNECTIVITY, true)
    val haptics get() = hapticIntensity > 0
    /** 0 off, 1 soft, 2 normal, 3 strong; migrates the old on/off toggle. */
    val hapticIntensity get() = if (sp.contains(HAPTIC_INTENSITY)) sp.getInt(HAPTIC_INTENSITY, 2).coerceIn(0, 3)
        else if (b(HAPTICS, true)) 2 else 0
    fun setHapticIntensity(level: Int) = sp.edit()
        .putInt(HAPTIC_INTENSITY, level.coerceIn(0, 3))
        .putBoolean(HAPTICS, level > 0).apply()
    /** Shake the phone to show Android's volume panel (poni34, ex-MacroDroid). */
    val shakeVolume get() = b(SHAKE_VOLUME, true)
    /** 1 hard shake only, 2 normal, 3 light shake. */
    val shakeSensitivity get() = sp.getInt(SHAKE_SENSITIVITY, 2).coerceIn(1, 3)
    /**
     * Volume slider style: Panel with vertical pill (default, 1.3.1),
     * Horizontal pill, or System slider. Migrates the 1.2.0 two-way
     * choice; the old
     * key is kept in sync so a backup restored into 1.2.0 still means
     * island-vs-system there.
     */
    val volumeSliderStyle: VolumeLogic.Style get() = VolumeLogic.style(
        if (sp.contains(VOLUME_SLIDER_STYLE)) sp.getInt(VOLUME_SLIDER_STYLE, 0) else null,
        sp.getInt(SHAKE_VOLUME_STYLE, 0),
    )
    fun setVolumeSliderStyle(style: VolumeLogic.Style) = sp.edit()
        .putInt(VOLUME_SLIDER_STYLE, style.ordinal)
        .putInt(SHAKE_VOLUME_STYLE, if (style == VolumeLogic.Style.SYSTEM) 1 else 0)
        .apply()
    val privacyLock get() = b(PRIVACY_LOCK, true)
    /** Hide in landscape: default OFF (Wafy 1.4.8 — the notch/island
     *  landscape design must show; hiding is opt-in). The default was
     *  already false here and in Settings, so an ON switch means a
     *  stored true from an old default/backup; a stored true cannot
     *  be distinguished from a deliberate opt-in. Wafy explicitly
     *  directed the default off, so 1.4.8 resets it off ONCE
     *  (marker key); re-enabling it afterwards sticks. */
    val hideLandscape: Boolean get() {
        if (!sp.contains(HIDE_LANDSCAPE_DEFAULT_OFF_148)) {
            sp.edit().putBoolean(HIDE_LANDSCAPE, false)
                .putBoolean(HIDE_LANDSCAPE_DEFAULT_OFF_148, true).apply()
            return false
        }
        return b(HIDE_LANDSCAPE, false)
    }
    val hideFullscreen get() = b(HIDE_FULLSCREEN, false)
    val hideForegroundApp get() = b(HIDE_FG_APP, true)

    // Geometry (dp offsets / percent scale) and timing
    val offsetX get() = sp.getInt(OFFSET_X, 0)
    val offsetY get() = sp.getInt(OFFSET_Y, 0)
    /** Compact pill width bounds in dp (1.4.6 ranges, Wafy: the old
     *  0-260 / 180-420 ranges started and ended far too large):
     *  minimum 80-180 (default 120), maximum 110-260 (default 180); widened 1.4.15 at Wafy direction (generous ranges), defaults unchanged.
     *  Stored values from older versions clamp into the new ranges on
     *  read (Auto 0 -> 100, old default maximum 340 -> 200), and the
     *  pair always resolves with minimum <= maximum. */
    val pillMinWidthDp get() = PillWidthLogic.resolve(
        sp.getInt(PILL_MIN_WIDTH, PILL_MIN_WIDTH_DEFAULT_DP),
        sp.getInt(PILL_MAX_WIDTH, PILL_MAX_WIDTH_DEFAULT_DP)).first
    val pillMaxWidthDp get() = PillWidthLogic.resolve(
        sp.getInt(PILL_MIN_WIDTH, PILL_MIN_WIDTH_DEFAULT_DP),
        sp.getInt(PILL_MAX_WIDTH, PILL_MAX_WIDTH_DEFAULT_DP)).second
    /** User offset for the one privacy dot, dp (1.4.3); 0,0 = the 1.4.2
     *  position (camera axis, snug left of the hole). */
    val privacyDotOffsetXDp get() = sp.getInt(PRIVACY_DOT_OFFSET_X, 0)
        .coerceIn(PrivacyDotLogic.OFFSET_MIN_DP, PrivacyDotLogic.OFFSET_MAX_DP)
    val privacyDotOffsetYDp get() = sp.getInt(PRIVACY_DOT_OFFSET_Y, 0)
        .coerceIn(PrivacyDotLogic.OFFSET_MIN_DP, PrivacyDotLogic.OFFSET_MAX_DP)
    /** Legacy fixed notch width (1.4.7-1.4.14), read only to migrate
     *  into the 1.4.15 min/max pair. Null when the user never set a
     *  notch width in any form (fresh install -> pair defaults). */
    private val legacyNotchWidthDp: Int? get() = when {
        sp.contains(NOTCH_WIDTH_DP) -> sp.getInt(NOTCH_WIDTH_DP, NOTCH_WIDTH_DEFAULT_DP)
        sp.contains(PONI_WIDTH_SCALE) -> LandscapeSizeLogic.migratePercent(
            sp.getInt(PONI_WIDTH_SCALE, 100), NOTCH_WIDTH_DEFAULT_DP,
            NOTCH_WIDTH_MIN_DP, NOTCH_WIDTH_MAX_DP)
        else -> null
    }
    /** Landscape notch width bounds in dp (1.4.15, Wafy: landscape
     *  customization the same as portrait) — the notch counterpart of
     *  pill min/max: minimum slider 120-280, maximum slider 140-480 (generous ranges, Wafy 2026-12-25: do not be stingy with the minimum; screen/circle cap still wins),
     *  content-sized between them. A legacy fixed width migrates to
     *  min == max == that width (snapped to the 5dp slider grid, the
     *  208dp crash lesson) so the notch does not jump on upgrade; the
     *  user then widens the range as wanted. Fresh installs default
     *  180/260. Resolved pair always has minimum <= maximum. */
    val notchMinWidthDp get() = NotchWidthLogic.resolve(
        sp.getInt(NOTCH_MIN_WIDTH, Int.MIN_VALUE),
        sp.getInt(NOTCH_MAX_WIDTH, Int.MIN_VALUE),
        legacyNotchWidthDp).first
    val notchMaxWidthDp get() = NotchWidthLogic.resolve(
        sp.getInt(NOTCH_MIN_WIDTH, Int.MIN_VALUE),
        sp.getInt(NOTCH_MAX_WIDTH, Int.MIN_VALUE),
        legacyNotchWidthDp).second
    /** Landscape notch length (hanging height) in dp (1.4.7);
     *  24-56, default 36 (~0.82 x compactH on Wafy's phone, the old
     *  100%). Queue circles follow it automatically. Migrates the
     *  old poni_length_scale % the same way. */
    val notchLengthDp get() = if (sp.contains(NOTCH_LENGTH_DP))
        sp.getInt(NOTCH_LENGTH_DP, NOTCH_LENGTH_DEFAULT_DP)
            .coerceIn(NOTCH_LENGTH_MIN_DP, NOTCH_LENGTH_MAX_DP)
    else LandscapeSizeLogic.migratePercent(
        sp.getInt(PONI_LENGTH_SCALE, 100), NOTCH_LENGTH_DEFAULT_DP,
        NOTCH_LENGTH_MIN_DP, NOTCH_LENGTH_MAX_DP)
    /** Extra touch area around the landscape notch in dp (1.4.7):
     *  0-48, default 28 = the old fixed grab room (28dp each side,
     *  compact notch touch height = notch + 2x this, ~96dp before). */
    val notchTouchAreaDp get() = sp.getInt(NOTCH_TOUCH_AREA_DP, NOTCH_TOUCH_AREA_DEFAULT_DP)
        .coerceIn(NOTCH_TOUCH_AREA_MIN_DP, NOTCH_TOUCH_AREA_MAX_DP)
    // 1.4.6: no Width % and no Circle size setting. Width was redundant
    // with pill min/max; circles follow the pill/notch size. Old
    // width_scale / circle_size_scale keys in a restored backup are
    // simply never read again.
    /** Landscape side-pill width in dp (1.4.7: absolute dp, not
     *  percent); 28-64, default 42 (~0.82 x compactH + 4dp, the old
     *  100%). Content slots scale with it proportionally. Migrates
     *  the old side_pill_scale % when the dp key was never written. */
    val sidePillDp get() = if (sp.contains(SIDE_PILL_DP))
        sp.getInt(SIDE_PILL_DP, SIDE_PILL_DEFAULT_DP)
            .coerceIn(SIDE_PILL_MIN_DP, SIDE_PILL_MAX_DP)
    else LandscapeSizeLogic.migratePercent(
        sp.getInt(SIDE_PILL_SCALE, 100), SIDE_PILL_DEFAULT_DP,
        SIDE_PILL_MIN_DP, SIDE_PILL_MAX_DP)
    /** Landscape side-pill LENGTH bounds in dp (1.4.16, Wafy:
     *  "kamu lupa dengan side pill nya?" — the 1.4.15 landscape =
     *  portrait pass gave the notch min/max width but left the
     *  side pill with only a width slider). The side pill is the
     *  portrait pill rotated, so its length gets the same min/max
     *  treatment: minimum slider 70-240, maximum slider 90-420
     *  (generous ranges, Wafy: do not be stingy with the minimum;
     *  screen/queue-circle cap still wins in the overlay),
     *  content-sized between them. There was no legacy length
     *  setting to migrate — length was purely content-derived
     *  (~80-115dp depending on kind/width) — so the defaults
     *  80/200 bracket today's natural lengths and the pill does
     *  not jump on upgrade. Resolved pair: minimum <= maximum,
     *  snapped to the 5dp slider grid. */
    val sidePillMinLengthDp get() = SidePillLengthLogic.resolve(
        sp.getInt(SIDE_PILL_MIN_LENGTH, Int.MIN_VALUE),
        sp.getInt(SIDE_PILL_MAX_LENGTH, Int.MIN_VALUE)).first
    val sidePillMaxLengthDp get() = SidePillLengthLogic.resolve(
        sp.getInt(SIDE_PILL_MIN_LENGTH, Int.MIN_VALUE),
        sp.getInt(SIDE_PILL_MAX_LENGTH, Int.MIN_VALUE)).second
    /** Side-pill content margin from the camera hole edge in dp
     *  (1.4.20, Wafy: content starts near the camera, margin
     *  adjustable — 1.4.19 end-pinning put the content start far
     *  from the camera on a long pill). Slider 0-80 (generous),
     *  default 8 = close to the hole but not touching it.
     *  Integer dp on a 1dp slider grid; restored values clamp
     *  on read (slider step-grid lesson). */
    val sidePillCameraMarginDp get() =
        sp.getInt(SIDE_PILL_CAMERA_MARGIN, SIDE_PILL_CAMERA_MARGIN_DEFAULT_DP)
            .coerceIn(SIDE_PILL_CAMERA_MARGIN_MIN_DP, SIDE_PILL_CAMERA_MARGIN_MAX_DP)
    /** Privacy dot diameter dp (1.4.4); default 7 = PrivacyDotLogic.SIZE_DP. */
    val privacyDotSizeDp get() = sp.getInt(PRIVACY_DOT_SIZE, PrivacyDotLogic.SIZE_DP).coerceIn(4, 14)
    val heightScale get() = sp.getInt(HEIGHT_SCALE, 100) / 100f
    /** 0 = square corners, 100 = full pill. */
    val roundness get() = sp.getInt(ROUNDNESS, 100) / 100f
    val islandColor get() = sp.getInt(ISLAND_COLOR, 0xFF000000.toInt())
    /** 20..100 % opacity of the island background (content stays fully visible). */
    val opacity get() = sp.getInt(OPACITY, 100) / 100f
    val outline get() = b(OUTLINE, false)
    /** Hairline edge highlight on pill/poni/queue circles/side pill (1.2.0, default on). */
    val hairlineOutline get() = b(HAIRLINE_OUTLINE, true)
    val theme get() = sp.getString(THEME, "black")
    /** Fine-tune the resting island to the exact camera hole (px, can be negative). */
    val holeAdjust get() = sp.getInt(HOLE_ADJUST, 0)
    val calibrate get() = b(CALIBRATE, false)
    /** 50..200 % animation speed. */
    val animSpeed get() = sp.getInt(ANIM_SPEED, 100) / 100f

    // Per-app control
    fun seenApps(): Set<String> = sp.getStringSet(SEEN_APPS, emptySet()) ?: emptySet()
    fun blockedApps(): Set<String> = sp.getStringSet(BLOCKED_APPS, emptySet()) ?: emptySet()
    fun isBlocked(pkg: String) = pkg in blockedApps()
    fun markSeen(pkg: String) { val s = seenApps(); if (pkg !in s) sp.edit().putStringSet(SEEN_APPS, s + pkg).apply() }
    fun setBlocked(pkgs: Set<String>) = sp.edit().putStringSet(BLOCKED_APPS, pkgs).apply()

    fun resetLook() = sp.edit().remove("width_scale").remove(HEIGHT_SCALE).remove(ROUNDNESS)
        .remove(ISLAND_COLOR).remove(THEME).remove(HOLE_ADJUST).remove(ANIM_SPEED).remove(OPACITY).remove(OUTLINE).remove(HAIRLINE_OUTLINE).remove(OFFSET_X).remove(OFFSET_Y)
        .remove(PILL_MIN_WIDTH).remove(PILL_MAX_WIDTH).remove(PRIVACY_DOT_OFFSET_X).remove(PRIVACY_DOT_OFFSET_Y)
        .remove(PONI_WIDTH_SCALE).remove(PONI_LENGTH_SCALE).remove("circle_size_scale").remove(SIDE_PILL_SCALE).remove(PRIVACY_DOT_SIZE)
        .remove(NOTCH_WIDTH_DP).remove(NOTCH_MIN_WIDTH).remove(NOTCH_MAX_WIDTH).remove(NOTCH_LENGTH_DP).remove(NOTCH_TOUCH_AREA_DP).remove(SIDE_PILL_DP)
        .remove(SIDE_PILL_MIN_LENGTH).remove(SIDE_PILL_MAX_LENGTH).remove(SIDE_PILL_CAMERA_MARGIN).apply()
    /** Expanded preview duration: auto-expand -> auto-shrink. */
    val peekSeconds get() = sp.getInt(PEEK_SECONDS, 5).coerceIn(2, 10)
    /** Compact pill duration after shrink, before the notification leaves (1.3.9). */
    val pillSeconds get() = sp.getInt(PILL_SECONDS, 6).coerceIn(0, 15)

    // Island tools (one page, poni34; layout sanitized by ToolLayout)
    var tools: List<String>
        get() = com.mahdiwafy.capsule.core.tools.ToolLayout.parse(sp.getString(TOOLS, null))
        set(v) = sp.edit().putString(TOOLS, com.mahdiwafy.capsule.core.tools.ToolLayout.join(v)).apply()

    /** The master switch: false hides the island (the Inbox keeps working). */
    val islandOn get() = b(ISLAND_ON, true)

    // Notification inbox
    val inboxEnabled get() = b(INBOX_ENABLED, true)
    val inboxDays get() = sp.getInt(INBOX_DAYS, 7).coerceIn(1, 90)

    // Smart Inbox
    val smartDigest get() = b(SMART_DIGEST, false)
    val smartReplies get() = b(SMART_REPLIES, false)

    // Pop-up duplicates: apps whose notifications are moved out of the shade into the island
    val autoUpdate get() = b(AUTO_UPDATE, true)
    fun moveApps(): Set<String> = sp.getStringSet(MOVE_APPS, emptySet()) ?: emptySet()
    fun setMoveApps(pkgs: Set<String>) = sp.edit().putStringSet(MOVE_APPS, pkgs).apply()


    var note: String
        get() = sp.getString(NOTE, "") ?: ""
        set(v) = sp.edit().putString(NOTE, v).apply()

    fun kindEnabled(k: Kind) = when (k) {
        Kind.CALL -> fCalls
        Kind.MEDIA -> fMedia
        Kind.MESSAGE -> fMessages
        Kind.TIMER -> fTimers
        Kind.NAVIGATION -> fNav
        Kind.PROGRESS -> fProgress
        Kind.SYSTEM, Kind.TOOL -> fSystem
        Kind.NOTE -> true
        Kind.GENERIC -> fAll
        Kind.LIVE -> fLive
        Kind.PERSISTENT -> fSystem
    }

    companion object {
        const val F_MESSAGES = "f_messages"
        const val F_MEDIA = "f_media"
        const val F_CALLS = "f_calls"
        const val F_TIMERS = "f_timers"
        const val F_NAV = "f_nav"
        const val F_PROGRESS = "f_progress"
        const val F_SYSTEM = "f_system"
        const val F_PRIVACY_DOTS = "f_privacy_dots"
        const val F_ALL = "f_all"
        const val F_LIVE = "f_live"
        const val F_PAYMENTS = "f_payments"
        const val F_RECORDING = "f_recording"
        const val SHOW_IDLE = "show_idle"
        const val IDLE_STYLE = "idle_style"
        const val IDLE_LEFT = "idle_left"
        const val IDLE_RIGHT = "idle_right"
        const val POPUP_WIDTH = "popup_width"
        const val POPUP_LARGE_TEXT = "popup_large_text"
        const val PEEK = "peek"
        const val TAP_PREVIEW = "tap_preview"
        const val UNLOCK_ANIM = "unlock_anim"
        const val CONNECTIVITY = "connectivity"
        const val HAPTICS = "haptics"
        const val HAPTIC_INTENSITY = "haptic_intensity"
        const val PRIVACY_LOCK = "privacy_lock"
        const val SHAKE_VOLUME = "shake_volume"
        const val SHAKE_SENSITIVITY = "shake_sensitivity"
        const val SHAKE_VOLUME_STYLE = "shake_volume_style"
        const val VOLUME_SLIDER_STYLE = "volume_slider_style"
        const val HIDE_LANDSCAPE = "hide_landscape"
        const val HIDE_LANDSCAPE_DEFAULT_OFF_148 = "hide_landscape_default_off_148"
        const val HIDE_FULLSCREEN = "hide_fullscreen"
        const val HIDE_FG_APP = "hide_fg_app"
        const val OFFSET_X = "offset_x"
        const val OFFSET_Y = "offset_y"
        const val PILL_MIN_WIDTH = "pill_min_width"
        const val PILL_MAX_WIDTH = "pill_max_width"
        const val PRIVACY_DOT_OFFSET_X = "privacy_dot_offset_x"
        const val PRIVACY_DOT_OFFSET_Y = "privacy_dot_offset_y"
        const val PONI_WIDTH_SCALE = "poni_width_scale" // legacy % (pre-1.4.7), migrated on read
        const val PONI_LENGTH_SCALE = "poni_length_scale" // legacy %
        const val SIDE_PILL_SCALE = "side_pill_scale" // legacy %
        const val NOTCH_WIDTH_DP = "notch_width_dp" // legacy fixed width (<=1.4.14), migrated to min/max on read
        const val NOTCH_MIN_WIDTH = "notch_min_width"
        const val NOTCH_MAX_WIDTH = "notch_max_width"
        const val NOTCH_LENGTH_DP = "notch_length_dp"
        const val NOTCH_TOUCH_AREA_DP = "notch_touch_area_dp"
        const val SIDE_PILL_DP = "side_pill_dp"
        const val SIDE_PILL_MIN_LENGTH = "side_pill_min_length"
        const val SIDE_PILL_MAX_LENGTH = "side_pill_max_length"
        const val SIDE_PILL_CAMERA_MARGIN = "side_pill_camera_margin"
        const val NOTCH_WIDTH_MIN_DP = 150
        const val NOTCH_WIDTH_MAX_DP = 320
        const val NOTCH_WIDTH_DEFAULT_DP = 210
        const val NOTCH_MIN_WIDTH_MIN_DP = 120
        const val NOTCH_MIN_WIDTH_MAX_DP = 280
        const val NOTCH_MIN_WIDTH_DEFAULT_DP = 180
        const val NOTCH_MAX_WIDTH_MIN_DP = 140
        const val NOTCH_MAX_WIDTH_MAX_DP = 480
        const val NOTCH_MAX_WIDTH_DEFAULT_DP = 260
        const val NOTCH_LENGTH_MIN_DP = 20
        const val NOTCH_LENGTH_MAX_DP = 72
        const val NOTCH_LENGTH_DEFAULT_DP = 36
        const val NOTCH_TOUCH_AREA_MIN_DP = 0
        const val NOTCH_TOUCH_AREA_MAX_DP = 64
        const val NOTCH_TOUCH_AREA_DEFAULT_DP = 28
        const val SIDE_PILL_MIN_DP = 24 // width slider bounds
        const val SIDE_PILL_MAX_DP = 80
        const val SIDE_PILL_DEFAULT_DP = 42
        const val SIDE_PILL_MIN_LENGTH_MIN_DP = 70
        const val SIDE_PILL_MIN_LENGTH_MAX_DP = 240
        const val SIDE_PILL_MIN_LENGTH_DEFAULT_DP = 80
        const val SIDE_PILL_MAX_LENGTH_MIN_DP = 90
        const val SIDE_PILL_MAX_LENGTH_MAX_DP = 420
        const val SIDE_PILL_MAX_LENGTH_DEFAULT_DP = 200
        const val SIDE_PILL_CAMERA_MARGIN_MIN_DP = 0
        const val SIDE_PILL_CAMERA_MARGIN_MAX_DP = 80
        const val SIDE_PILL_CAMERA_MARGIN_DEFAULT_DP = 8
        const val PRIVACY_DOT_SIZE = "privacy_dot_size"
        const val PILL_MIN_WIDTH_MIN_DP = 80
        const val PILL_MIN_WIDTH_MAX_DP = 180
        const val PILL_MIN_WIDTH_DEFAULT_DP = 120
        const val PILL_MAX_WIDTH_MIN_DP = 110
        const val PILL_MAX_WIDTH_MAX_DP = 260
        const val PILL_MAX_WIDTH_DEFAULT_DP = 180
        const val HEIGHT_SCALE = "height_scale"
        const val ROUNDNESS = "roundness"
        const val ISLAND_COLOR = "island_color"
        const val OPACITY = "opacity"
        const val OUTLINE = "outline"
        const val HAIRLINE_OUTLINE = "hairline_outline"
        const val THEME = "theme"
        const val HOLE_ADJUST = "hole_adjust"
        const val CALIBRATE = "calibrate"
        const val ANIM_SPEED = "anim_speed"
        const val SEEN_APPS = "seen_apps"
        const val BLOCKED_APPS = "blocked_apps"
        const val PEEK_SECONDS = "peek_seconds"
        const val PILL_SECONDS = "pill_seconds"
        const val NOTE = "note"
        const val TOOLS = "tools"
        const val INBOX_ENABLED = "inbox_enabled"
        const val ISLAND_ON = "island_on"
        const val INBOX_DAYS = "inbox_days"
        const val SMART_DIGEST = "smart_digest"
        const val SMART_REPLIES = "smart_replies"
        const val MOVE_APPS = "move_apps"
        const val AUTO_UPDATE = "auto_update_check"
    }
}

/** Pure pill width-bound resolution (1.4.6), unit-tested. */
object PillWidthLogic {
    /**
     * Clamp stored minimum/maximum dp into the 1.4.6 ranges
     * (minimum 80-180, maximum 110-260) and resolve a conflicting
     * pair (minimum above maximum, e.g. min 160 / max 130 from a
     * restore) by raising the effective maximum to the minimum, so
     * minimum <= maximum always and neither slider's preview lies
     * about the bound it shows.
     */
    fun resolve(minDp: Int, maxDp: Int): Pair<Int, Int> {
        val min = minDp.coerceIn(Prefs.PILL_MIN_WIDTH_MIN_DP, Prefs.PILL_MIN_WIDTH_MAX_DP)
        val max = maxDp.coerceIn(Prefs.PILL_MAX_WIDTH_MIN_DP, Prefs.PILL_MAX_WIDTH_MAX_DP)
        return min to maxOf(max, min)
    }
}

/** Pure notch width-bound resolution (1.4.15), unit-tested. */
object NotchWidthLogic {
    /** Snap to the 5dp slider step grid (the 208dp crash lesson:
     *  an off-grid value fed to a Material Slider throws on layout). */
    fun snap5(dp: Int): Int = ((dp + 2) / 5) * 5

    /**
     * Resolve stored notch minimum/maximum dp. [Int.MIN_VALUE] means
     * the key was never written: both absent + a [legacyDp] fixed
     * width (<=1.4.14) migrates to min == max == legacy (snapped,
     * clamped per slider range) so the notch keeps its exact width;
     * both absent + no legacy = fresh defaults 180/260. One absent
     * (partial restore) falls back to that bound's default. Values
     * are snapped to the 5dp grid and clamped into their slider
     * ranges; a conflicting pair raises the maximum to the minimum,
     * so minimum <= maximum always (same rule as PillWidthLogic).
     */
    fun resolve(minDp: Int, maxDp: Int, legacyDp: Int?): Pair<Int, Int> {
        if (minDp == Int.MIN_VALUE && maxDp == Int.MIN_VALUE) {
            if (legacyDp == null)
                return Prefs.NOTCH_MIN_WIDTH_DEFAULT_DP to Prefs.NOTCH_MAX_WIDTH_DEFAULT_DP
            val w = snap5(legacyDp)
            val min = w.coerceIn(Prefs.NOTCH_MIN_WIDTH_MIN_DP, Prefs.NOTCH_MIN_WIDTH_MAX_DP)
            val max = w.coerceIn(Prefs.NOTCH_MAX_WIDTH_MIN_DP, Prefs.NOTCH_MAX_WIDTH_MAX_DP)
            return min to maxOf(max, min)
        }
        val min = snap5(if (minDp == Int.MIN_VALUE) Prefs.NOTCH_MIN_WIDTH_DEFAULT_DP else minDp)
            .coerceIn(Prefs.NOTCH_MIN_WIDTH_MIN_DP, Prefs.NOTCH_MIN_WIDTH_MAX_DP)
        val max = snap5(if (maxDp == Int.MIN_VALUE) Prefs.NOTCH_MAX_WIDTH_DEFAULT_DP else maxDp)
            .coerceIn(Prefs.NOTCH_MAX_WIDTH_MIN_DP, Prefs.NOTCH_MAX_WIDTH_MAX_DP)
        return min to maxOf(max, min)
    }
}

/** Pure side-pill length-bound resolution (1.4.16), unit-tested. */
object SidePillLengthLogic {
    /**
     * Resolve stored side-pill minimum/maximum length dp, the
     * rotated counterpart of NotchWidthLogic. [Int.MIN_VALUE]
     * means the key was never written: both absent = defaults
     * 80/200 (bracketing the pre-1.4.16 content-derived lengths,
     * so no jump on upgrade; there is no legacy length key).
     * One absent (partial restore) falls back to that bound's
     * default. Values are snapped to the 5dp slider grid (the
     * 208dp crash lesson) and clamped into their slider ranges;
     * a conflicting pair raises the maximum to the minimum, so
     * minimum <= maximum always.
     */
    fun resolve(minDp: Int, maxDp: Int): Pair<Int, Int> {
        val min = NotchWidthLogic.snap5(
            if (minDp == Int.MIN_VALUE) Prefs.SIDE_PILL_MIN_LENGTH_DEFAULT_DP else minDp)
            .coerceIn(Prefs.SIDE_PILL_MIN_LENGTH_MIN_DP, Prefs.SIDE_PILL_MIN_LENGTH_MAX_DP)
        val max = NotchWidthLogic.snap5(
            if (maxDp == Int.MIN_VALUE) Prefs.SIDE_PILL_MAX_LENGTH_DEFAULT_DP else maxDp)
            .coerceIn(Prefs.SIDE_PILL_MAX_LENGTH_MIN_DP, Prefs.SIDE_PILL_MAX_LENGTH_MAX_DP)
        return min to maxOf(max, min)
    }
}

/** Pure landscape-size migration (1.4.7), unit-tested. */
object LandscapeSizeLogic {
    /**
     * Convert a legacy percent setting (100 = the old design size,
     * [defaultDp]) into absolute dp, clamped into the new range, so
     * upgrading / restoring an old backup keeps roughly the size the
     * user had instead of jumping to the default.
     */
    fun migratePercent(percent: Int, defaultDp: Int, minDp: Int, maxDp: Int): Int =
        (defaultDp * percent.coerceIn(10, 400) / 100f).let {
            kotlin.math.round(it).toInt()
        }.coerceIn(minDp, maxDp)
}
