package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.core.Colors
import com.mahdiwafy.capsule.core.CustomizePreview
import com.mahdiwafy.capsule.core.Haptics
import com.mahdiwafy.capsule.core.ThresholdHapticTracker
import com.mahdiwafy.capsule.core.inbox.InboxEntry
import com.mahdiwafy.capsule.core.inbox.InboxStore
import com.mahdiwafy.capsule.core.tools.ToolCatalog
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.view.Display
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.ActionStyle
import com.mahdiwafy.capsule.core.IslandAction
import com.mahdiwafy.capsule.core.IslandDebug
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.IslandTools
import com.mahdiwafy.capsule.core.Kind
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.plugins.weather.Weather
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Poni32: the poni29-31 grey halo is gone. Wafy found the thick grey ring
 * around the pill and side circles dirty, and a real Muse-style backdrop
 * blur is not available here: cross-window blur (FLAG_BLUR_BEHIND /
 * backgroundBlurRadius, API 31+) is unsupported on Samsung One UI
 * (isCrossWindowBlurEnabled is false on Galaxy phones), blur-behind would
 * blur the whole screen rather than the pill, and background blur takes
 * its shape from an activity window background drawable, which a morphing
 * TYPE_ACCESSIBILITY_OVERLAY pill does not have -- it would be a frosted
 * rectangle around the pill. So the clean edge is a solid pill with a
 * hairline outline (see applyLook), no halo, nothing at idle. This stub
 * keeps the old call sites compiling; it draws nothing and reserves no pad.
 */
class IslandOverlay(
    base: Context,
    internal val prefs: Prefs,
) : ContentBinder.Host {

    enum class Mode { HIDDEN, IDLE, COMPACT, EXPANDED }

    internal data class Geo(
        val screenW: Int, val screenH: Int, val cx: Int, val top: Int,
        val idleW: Int, val idleH: Int, val camGap: Int, val expandedW: Int,
        /** Height of the compact pill; the idle pill is just the camera hole. */
        val compactH: Int, val compactW: Int,
        /** Landscape: notifications hang from the top edge as a "poni" (notch). */
        val landscape: Boolean = false,
        /** Landscape camera position: ongoing activities stay there, as in portrait. */
        val camSideLeft: Boolean = false, val camCenterY: Int = 0, val camD: Int = 0, val camCenterX: Int = 0,
        /** Outer margin of the expanded card: left = right = top (poni28 formula). */
        val expandedMargin: Int = 0,
        /** Surface rotation at compute time (1.4.17: landscape-left
         *  vs right have identical bounds). */
        val rotation: Int = 0,
    )

    companion object {
        const val TOOLS_ID = "__tools"
        /** Horizontal volume pill: island morphs into a slim pill (1.3.2). */
        const val VOLUME_ID = "__volume"
        const val DIGEST_ID = "sys:digest"
        const val REPLY_LABEL = "Suggest replies"
        const val INBOX_ID = "__inbox"
        /** Long-press the circle: every running activity in a list. */
        const val STACK_ID = "__stack"
        const val SIDE_STACK_ID = "__side_stack"
        /** 1.4.5 customization preview sample (never in the repository). */
        const val PREVIEW_ID = "__preview"
        const val PREVIEW_QUEUE_ID = "__preview_queue"
        const val PREVIEW_SIDE_QUEUE_ID = "__preview_side_queue"
        const val PREVIEW_NOTCH_QUEUE_ID = "__preview_notch_queue"
        /** Flick-opened panel shrinks back after this long untouched. */
        const val PANEL_SHAKE_MS = 6_000L
        /** 1.4.8: Behaviour Panel preview shows only this long, so
         *  it can never cover/lock the settings controls. */
        const val PREVIEW_PANEL_MS = 4_000L
        /** Long-press panel shrink timer after touching the volume pill. */
        const val PANEL_IDLE_MS = 10_000L
        /** Horizontal pill shrinks back after this long untouched. */
        const val VOLUME_PILL_MS = 4_000L
        /** Expanded all-streams volume stays a little longer (1.4.40). */
        const val VOLUME_EXPANDED_MS = 6_000L
        internal val BUBBLE_HIDDEN = floatArrayOf(0.55f, 0f)
        fun isPanel(id: String?) = id == TOOLS_ID || id == VOLUME_ID || id == INBOX_ID || id == STACK_ID ||
            id == SIDE_STACK_ID
    }

    internal val ctx: Context = ContextThemeWrapper(base, R.style.Theme_Island_Overlay)
    internal val wm = base.getSystemService(WindowManager::class.java)
    internal val handler = Handler(Looper.getMainLooper())
    internal val binder = ContentBinder(ctx, this)
    // Horizontal flick volume (1.3.2): no separate overlay window — the
    // island itself morphs into a slim horizontal pill (VOLUME_ID).
    // The vertical pill lives inside the tools panel (buildPanelVolume).
    internal fun dp(v: Int) = ctx.dp(v)
    internal fun dp(v: Float) = ctx.dp(v)

    // ---- views
    /**
     * 1.4.0: root is a FrameLayout and the pill is centred in it
     * (Gravity.CENTER_HORIZONTAL) — the drawing window is centred on
     * the camera, so the island centre IS the camera centre by
     * construction. Queue circles are siblings placed by translation
     * (applyBubblePositions) and take no part in the pill's layout.
     * The old horizontal LinearLayout group (left host + pill + right
     * host) plus a compensation translation shifted the pill/expanded
     * card right by ~bubbleW/2 whenever only one side had a circle
     * (expanded portrait shows only the left/call circle), and the
     * group overflowed the screen when the card was near full width.
     */
    internal val root = FrameLayout(ctx).apply {
        clipChildren = false; clipToPadding = false
    }
    internal val pillBg = PillBackground()
    internal val pill = FrameLayout(ctx).apply {
        background = pillBg
        clipToOutline = true
        contentDescription = "Capsule"
    }
    /** Wrapper so the explicit soft shadow can extend past the pill bounds. */
    internal val pillWrap = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false }
    internal val pillShadow = SoftShadowView(ctx)
    internal val bubbleShadow = SoftShadowView(ctx)
    internal val leftBubbleShadow = SoftShadowView(ctx)
    internal val compactRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    internal val compactLeft = FrameLayout(ctx)
    internal val compactGap = View(ctx)
    internal val compactRight = FrameLayout(ctx)
    internal val expandedHost = FrameLayout(ctx)
    /** Snapshot of outgoing same-host content (compact->compact, expanded->expanded
     *  swaps rebind in place, so the old content is kept as a bitmap to crossfade). */
    internal val ghost = android.widget.ImageView(ctx).apply {
        scaleType = android.widget.ImageView.ScaleType.FIT_XY; isVisible = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    internal var ghostBitmap: android.graphics.Bitmap? = null
    internal val privacyDot = View(ctx)
    internal var privacyOffsetX = 0f
    /** Landscape side-pill privacy dot (1.3.7): the side pill hugs the
     *  camera, so the single dot lives there while it shows; the poni
     *  dot only shows when no side pill is up. Same size/colour. */
    internal val sidePrivacyDot = View(ctx)
    /** 1.3.8: ONE privacy dot in its own tiny window anchored to the
     * camera. Two in-pill dots swapping windows blinked/moved on morph. */
    internal val anchoredDot = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    internal val anchoredDotParams = WindowManager.LayoutParams(
        1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "CapsulePrivacyDot"
    }
    internal var anchoredDotAttached = false
    internal val anchoredDotApplied = IntArray(5) { Int.MIN_VALUE }
    internal fun updateAnchoredDot() {
        if (!anchoredDotAttached) return
        // 1.4.5: while customizing, the dot always shows at its real
        // anchored position so its sliders can be judged on the phone.
        val show = previewActive || com.mahdiwafy.capsule.core.PrivacyDotLogic.visible(
            prefs.fPrivacyDots, IslandRepository.cameraInUse.value, IslandRepository.micInUse.value)
        val size = dp(prefs.privacyDotSizeDp)
        // 1.4.0: centre derived automatically from the cutout bounds
        // (geo.camCenterX/Y + geo.camD from computeGeo) — snug left of
        // the hole in portrait with centre Y exactly on the camera
        // axis, snug above it in landscape. No manual dp nudges.
        val gap = dp(com.mahdiwafy.capsule.core.PrivacyDotLogic.GAP_DP)
        // 1.4.3: user offset (Settings -> Look -> Fit), default 0,0 keeps
        // the automatic 1.4.2 position. One anchored dot, no blink.
        // 1.4.17: user offset rotates with the phone (portrait axes).
        val (offX, offY) = com.mahdiwafy.capsule.core.PillOrientationLogic.rotateOffset(
            com.mahdiwafy.capsule.core.PillOrientationLogic.of(geo.landscape, geo.camSideLeft),
            dp(prefs.privacyDotOffsetXDp), dp(prefs.privacyDotOffsetYDp))
        val cxPx: Int; val cyPx: Int
        if (geo.landscape) {
            cxPx = com.mahdiwafy.capsule.core.PrivacyDotLogic.userOffsetCenterPx(
                com.mahdiwafy.capsule.core.PrivacyDotLogic.landscapeCenterXPx(geo.camCenterX), offX).toInt()
            cyPx = com.mahdiwafy.capsule.core.PrivacyDotLogic.userOffsetCenterPx(
                com.mahdiwafy.capsule.core.PrivacyDotLogic.landscapeCenterYPx(
                    geo.camCenterY, geo.camD, size, gap, geo.camSideLeft), offY).toInt()
        } else {
            cxPx = com.mahdiwafy.capsule.core.PrivacyDotLogic.userOffsetCenterPx(
                com.mahdiwafy.capsule.core.PrivacyDotLogic.portraitCenterXPx(geo.camCenterX, geo.camD, size, gap), offX).toInt()
            cyPx = com.mahdiwafy.capsule.core.PrivacyDotLogic.userOffsetCenterPx(
                com.mahdiwafy.capsule.core.PrivacyDotLogic.portraitRowCenterYPx(geo.top, geo.compactH), offY).toInt()
        }
        val x = cxPx - size / 2; val y = cyPx - size / 2
        val color = if (previewActive && !IslandRepository.cameraInUse.value && !IslandRepository.micInUse.value)
            com.mahdiwafy.capsule.core.PrivacyDotLogic.color(true)
        else com.mahdiwafy.capsule.core.PrivacyDotLogic.color(IslandRepository.cameraInUse.value)
        val key = intArrayOf(x, y, if (show) size else 1, color,
            if (geo.landscape) (if (geo.camSideLeft) 1 else 2) else 0)
        if (key.contentEquals(anchoredDotApplied)) return
        key.copyInto(anchoredDotApplied)
        anchoredDot.background = circle(color)
        anchoredDot.alpha = 1f
        anchoredDot.visibility = if (show) View.VISIBLE else View.INVISIBLE
        anchoredDotParams.width = if (show) size else 1
        anchoredDotParams.height = if (show) size else 1
        anchoredDotParams.x = x; anchoredDotParams.y = y
        try { wm.updateViewLayout(anchoredDot, anchoredDotParams) } catch (_: Exception) {}
    }
    /** Active call shown while a notification is displayed (1.3.7). */
    internal var activeCall: IslandActivity? = null
    /** Call circle slid to the far left over the system green chip. */
    internal var callLeftActive = false
    internal var callLeftProg = 0f
    internal var callLeftSize = 0
    internal var callCircleLeftPx = 0
    internal val callLeftSpring = SpringMotion(1, settlePos = 0.004f, settleVel = 0.05f) { v ->
        callLeftProg = v[0].coerceIn(0f, 1f); applyCallLeft()
    }
    internal val callLeftTouchView = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    internal val callLeftTouchParams = WindowManager.LayoutParams(
        1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "CapsuleCallLeftTouch"
    }
    internal var callLeftTouchAttached = false
    internal val callLeftApplied = IntArray(4) { Int.MIN_VALUE }
    /** Small queue circles beside the island/poni: next activity right, previous left (iPhone-style). */
    internal val bubble = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false; isLongClickable = true }
    internal val bubbleCircle = FrameLayout(ctx).apply { background = circle(Color.BLACK); clipToOutline = true }
    internal val leftBubble = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false; isLongClickable = true }
    internal val leftBubbleCircle = FrameLayout(ctx).apply { background = circle(Color.BLACK); clipToOutline = true }
    internal val bubbleBadge = android.widget.TextView(ctx).tabularNums().apply {
        setTextColor(Color.WHITE); textSize = 9.5f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; includeFontPadding = false
        reserveWidth("+88", Gravity.CENTER)
        background = ContinuousDrawable(0xFF0A84FF.toInt(), dp(9f).toFloat()).apply { setStroke(dp(1.5f), Color.BLACK) }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        isVisible = false
    }

    // ---- landscape ongoing pill: a small vertical pill hugging the side camera,
    // separate from the top-edge poni that is only for app notifications.
    internal val sideBg = PillBackground()
    internal val sidePill = FrameLayout(ctx).apply {
        background = sideBg; clipToOutline = true; contentDescription = "Capsule"
    }
    internal val sideWrap = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false }
    internal val sideShadow = SoftShadowView(ctx)
    internal val sideBubbleShadow = SoftShadowView(ctx)
    internal val sideCol = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
    }
    internal val sideBadge = android.widget.TextView(ctx).tabularNums().apply {
        setTextColor(Color.WHITE); textSize = 9.5f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; includeFontPadding = false
        reserveWidth("+88", Gravity.CENTER)
        background = ContinuousDrawable(0xFF0A84FF.toInt(), dp(9f).toFloat()).apply { setStroke(dp(1.5f), Color.BLACK) }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        isVisible = false
    }
    internal val sideGhost = android.widget.ImageView(ctx).apply {
        scaleType = android.widget.ImageView.ScaleType.FIT_XY; isVisible = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    internal var sideGhostBitmap: android.graphics.Bitmap? = null
    internal val sideTop = FrameLayout(ctx)
    internal val sideGap = View(ctx)
    internal val sideBottom = FrameLayout(ctx)
    /** Second ongoing activity as a small circle beyond one end of the side pill. */
    internal val sideBubble = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false }
    internal val sideBubbleCircle = FrameLayout(ctx).apply { background = circle(Color.BLACK); clipToOutline = true }
    internal val sideBubbleParams = WindowManager.LayoutParams(
        1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "DynamicIslandSideBubble"
    }
    internal val sideBubbleTouchView = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    internal val sideBubbleTouchParams = WindowManager.LayoutParams(
        1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "DynamicIslandSideBubbleTouch"
    }
    internal val sideParams = WindowManager.LayoutParams(
        1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "DynamicIslandSide"
    }
    internal val sideTouchView = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    internal val sideTouchParams = WindowManager.LayoutParams(
        1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "DynamicIslandSideTouch"
    }

    /**
     * The island is drawn in one window and touched through another (issues #3 and #5).
     *
     * The drawing window never moves sideways: it is centred on the camera and only its height changes,
     * from the top. Android applies a window's new position before the island has redrawn at the new size,
     * so when one window was moved and resized on every expand and collapse, the old picture showed for a
     * frame in the wrong place: the island jumped sideways and back ("shiver", flicker). It takes no touches,
     * so the wide window doesn't block the status bar around the island.
     *
     * The touch window is invisible and covers exactly what the island shows (as the single window did);
     * it hands every touch and hover (TalkBack) to the drawing window's views.
     */
    internal val params = WindowManager.LayoutParams(
        1, 1,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "DynamicIsland"
        softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
    }

    /** Invisible, sized and placed like the island; passes its touches to the island's views. */
    internal val touchView = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    internal val touchParams = WindowManager.LayoutParams(
        1, 1,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "DynamicIslandTouch"
    }

    // ---- state
    internal var attached = false
    internal var touchAttached = false
    /** What each window was last given, so an update that changes nothing doesn't make Android lay it out again. */
    // Last applied window geometry (x,y,w,h,flags,softInput): compared as
    // ints, so deduping a window update allocates no string per frame.
    internal val drawApplied = IntArray(6) { Int.MIN_VALUE }
    internal val touchApplied = IntArray(6) { Int.MIN_VALUE }
    internal val rootLoc = IntArray(2)
    internal lateinit var geo: Geo
    /** Extension files cannot read the lateinit backing field; they ask here. */
    internal val geoInitialized get() = ::geo.isInitialized
    internal var mode = Mode.HIDDEN
    internal var lastKey = ""
    /** What was last drawn, so an update that changes nothing visible doesn't rebuild the island (issue #2). */
    internal var lastSig = ""
    internal var curW = 0
    internal var curH = 0
    internal var curR = 0f
    // 1.3.2 morph box: pill/pillWrap are laid out ONCE per morph at this
    // bounding box (target + slack); per frame only clip/translation move.
    internal var pillBoxW = 0
    internal var pillBoxH = 0
    internal var pillBoxTop = 0
    internal val morphRect = Rect()
    internal var appliedPillW = -1
    internal var appliedPillH = -1
    internal var appliedPillR = -1f
    internal var sideBoxW = 0
    internal var sideBoxH = 0
    internal val sideMorphRect = Rect()
    // Queue-circle host width (circle + 6dp gap). 1.4.0: hosts are
    // translation-placed siblings; they never affect pill layout.
    internal var bubbleW = 0
    internal var animator: ValueAnimator? = null // reduced-motion path only
    /** Apple-style spring driving width/height/radius together; retargeting keeps velocity. */
    internal val spring = SpringMotion(3) { v ->
        curW = v[0].roundToInt().coerceAtLeast(1)
        curH = v[1].roundToInt().coerceAtLeast(1)
        curR = v[2].coerceAtLeast(0f)
        // 1.3.2: window + layout were set ONCE in animateTo (target +
        // slack); per frame only clip/outline/translation change here.
        applyPill(curW, curH, curR)
        applyContentProgress()
    }
    internal var springTargetW = 0
    internal var springTargetH = 0
    internal var springStartDist = 1f
    internal var fadeView: View? = null
    // poni25 morph: outgoing + incoming content crossfade on the SAME spring
    // that drives pill size/radius (progress derived from spring position).
    internal var morphOut: View? = null
    internal var morphFromW = 0; internal var morphFromH = 0
    internal var morphToW = 0; internal var morphToH = 0
    internal data class Flip(val view: View, val dx: Float, val dy: Float, val sx: Float, val sy: Float)
    internal var flips: List<Flip> = emptyList()
    internal var declineView: View? = null
    /** Crossfade progress (0..1000) on the same spring physics, for swaps whose
     *  pill size barely changes and so have no size morph to ride. */
    internal var morphOverride: Float? = null
    internal var retracting = false
    /** Outgoing content fades out with nothing incoming (shrink to plain
     *  idle): the old compact content must not fade back in as "incoming"
     *  and leak clipped letters ("●nc") inside the small idle pill. */
    internal var fadeOutOnly = false
    /** Halo strength morph endpoints: 0 around the idle camera dot, 1 with
     *  an activity showing; interpolated on the morph progress. */
    internal var shadowFrom = 0f
    internal var shadowTo = 0f
    /** Bumped per morph; stale animator/spring end-callbacks must not finish a newer morph. */
    internal var morphGen = 0
    /** Reduced-motion size animator generation, separate from the
     *  content-fade morphGen: fadeIn bumps morphGen right after
     *  animateTo, which used to make the animator's end callback
     *  always stale, so exact layout/window/finish never ran. */
    internal var morphAnimatorGen = 0
    /** Blank-black watchdog (1.4.61): item key + repair attempts. */
    internal var blankWatchdogKey = ""
    internal var blankWatchdogAttempts = 0
    internal val blankWatchdog = Runnable { checkBlankRender() }
    /** Morph progress never runs backwards: spring overshoot used to re-fade the
     *  incoming content out and resurrect the outgoing one (half-shown card). */
    internal var lastMorphT = 0f
    /** A ghost was captured for the swap render() is about to start; animateTo's
     *  same-size early return must not finish/recycle it before fadeIn runs. */
    internal var pendingGhost = false
    internal var lastSideT = 0f
    internal val contentSpring = SpringMotion(1, settlePos = 2f, settleVel = 30f) { v ->
        morphOverride = (v[0] / 1000f).coerceIn(0f, 1f); applyContentProgress()
    }
    internal var sideFromH = 0; internal var sideToH = 0
    // 1.4.31: sidepill morph cross-axis endpoints (compact axis ->
    // target axis) + morph box window X, so the clip grows out of
    // the compact pill instead of jumping slack/2 inward.
    internal var sideFromW = 0
    internal var sideAxisFromPx = 0f; internal var sideAxisToPx = 0f
    // 1.4.33: float spring size + last applied float size, so
    // the side morph is sub-pixel continuous like portrait's
    // anchored edge instead of Int-quantized (loncat-loncat).
    internal var sideCurWF = 0f; internal var sideCurHF = 0f
    internal var sideAppliedWF = -1f; internal var sideAppliedHF = -1f
    internal var sideWindowXPx = 0
    // 1.4.32: sidepill morph radius endpoints (volume = portrait
    // 30dp card radius, activity = pillRadius), the live
    // outgoing host for activity <-> volume crossfade (no
    // bitmap), whether this morph is a volume transition
    // (incoming rides portrait's scale/translate curve), and
    // the clip-centre translation applySidePill computed so
    // applySideProgress can add the rotated translate offset.
    internal var sideFromRadiusPx = 0f; internal var sideToRadiusPx = 0f
    internal var sideCurRadiusPx = 0f
    internal var sideOutgoing: android.view.View? = null
    internal var sideVolumeTransition = false
    internal var sideContentDxPx = 0f
    // 1.4.56 jiggle fix state: layout-only signature of what
    // the sidepill currently shows (content updates in place
    // when it matches), same-activity retarget flag (alpha
    // stays 1), fixed session box geometry key (box resets
    // only when orientation/geometry changes or pill hides),
    // and touch-window origin (volume touch events are offset
    // from the target-sized touch window into box coords).
    internal var sideLayoutSig = ""
    internal var sideNoDip = false
    // 1.4.57: end-aligned content tracks the morphing pill
    // ends during a swap/retarget of a showing pill.
    internal var sideEndTrack = false
    internal var sideBoxGeoKey = ""
    internal var sideTouchXPx = 0
    internal var sideTouchYPx = 0
    internal var expandedId: String? = null
    internal var stickyPeekId: String? = null
    /** Horizontal volume pill is dropped below the camera (1.3.4); kept
     *  through the collapse morph after expandedId clears, so the pill
     *  slides back up into the island instead of snapping to the hole. */
    // 1.3.7: no poni-return timer — a notification over an active call
    // stays in the poni until it expires/is dismissed; the old timer
    // handed the poni back after the preview and displaced it.
    /** Ringing call the user (or the peek timeout) shrank to compact: refresh must not force it back open. */
    internal var callShrunkId: String? = null
    /** Notification the user opened themselves: no preview timer while it stays expanded. */
    internal var userExpandedNotificationId: String? = null
    /** Notification currently under the user's finger (touch / hold / drag). */
    internal var touchHeldNotificationId: String? = null
    internal var collapseDeadlineUptime = 0L
    internal var preferredId: String? = null
    internal var shownPrimaryId: String? = null
    internal var shownSideId: String? = null
    /** Weather + agenda cards for the one-page panel, loaded off the main thread. */
    @Volatile internal var panelInfo: List<ContentBinder.InfoCard> = emptyList()
    @Volatile internal var panelInfoAt = 0L
    @Volatile internal var panelInfoLoading = false
    // 1.3.2 panel cache: the tools view is built once (prewarmed after
    // attach / info load) and reused, so opening the panel starts the
    // morph on the first frame instead of removeAllViews+rebuild sync.
    internal var cachedToolsView: View? = null
    internal var cachedToolsKey = ""
    internal var cachedToolsHeight = 0
    internal var panelVolume: VolumeController? = null
    internal var panelCallVolume: VolumeController? = null
    internal var panelVolumeBox: LinearLayout? = null
    internal var horizontalVolume: VolumeController? = null
    internal var horizontalCallVolume: VolumeController? = null
    internal var horizontalVolumeBox: LinearLayout? = null
    internal var sideVolume: VolumeController? = null
    internal var sideCallVolume: VolumeController? = null
    internal var sideVolumeBox: LinearLayout? = null
    // 1.4.40 volume: expanded = all streams (portrait below the
    // island, landscape in the sidepill); compact = media (+call).
    internal var volumeExpanded = false
    /** Per-stream pre-mute level for icon-tap restore (1.4.40),
     *  shared by portrait/landscape/panel controllers. */
    internal val volumeRestoreLevels = mutableMapOf<Int, Int>()
    internal var horizontalVolumeBoxExpanded: LinearLayout? = null
    internal val expandedVolumeControllers = mutableMapOf<Int, VolumeController>()
    internal var volumeStrip: VolumeStripView? = null
    internal val sideExpandedVolumeControllers = mutableMapOf<Int, VolumeController>()
    @Volatile internal var inboxCache: List<InboxEntry> = emptyList()
    @Volatile internal var inboxUnread = 0
    internal val suppressedPeekIds = mutableSetOf<String>()
    internal var foregroundPkg: String? = null
    internal var statusBarHidden = false
    internal var seenStatusBar = false
    internal var input: ContentBinder.InputState? = null
    internal var inputFor: String? = null
    internal var primary: IslandActivity? = null
    internal var secondary: IslandActivity? = null
    internal var queueNext: IslandActivity? = null
    internal var queuePrev: IslandActivity? = null
    internal var sideQueueNext: IslandActivity? = null
    internal var sideBubbleBelow = true
    internal var sideBubbleAttached = false
    internal var sideBubbleTouchAttached = false
    // Queue circles: scale + host width on one spring, so the pill recentres
    // gradually instead of jumping when a circle appears/disappears.
    internal val bubbleSpring = SpringMotion(2, settlePos = 0.004f, settleVel = 0.05f) { v -> applyBubble(bubble, v) }
    internal val leftBubbleSpring = SpringMotion(2, settlePos = 0.004f, settleVel = 0.05f) { v -> applyBubble(leftBubble, v) }
    // 1.4.56: scale/alpha on the circle itself, not the
    // bubble window — the draw window is now fixed full-height
    // and the circle rides it by float translation per morph
    // frame, so scaling the window would pivot around the
    // screen centre instead of the circle.
    internal val sideBubbleSpring = SpringMotion(1, settlePos = 0.004f, settleVel = 0.05f) { v ->
        sideBubbleCircle.scaleX = v[0]; sideBubbleCircle.scaleY = v[0]
        sideBubbleCircle.alpha = ((v[0] - 0.55f) / 0.45f).coerceIn(0f, 1f)
        sideBubbleShadow.setStrength(sideBubbleCircle.alpha)
    }
    internal var sideMorphOverride: Float? = null
    /** 1.4.30: same-size sidepill swap fades incoming content in alone, no bitmap ghost. */
    internal var sideSwapFade = false
    internal var sideRetracting = false
    internal var lastSideShownId: String? = null
    internal val sideContentSpring = SpringMotion(1, settlePos = 2f, settleVel = 30f) { v ->
        sideMorphOverride = (v[0] / 1000f).coerceIn(0f, 1f); applySideProgress()
    }
    /** Landscape ongoing activity shown at the side camera (music, timer, call…). */
    internal var sidePrimary: IslandActivity? = null
    internal var sidePreferredId: String? = null
    internal var sideStack: com.mahdiwafy.capsule.core.IslandStack<IslandActivity> = com.mahdiwafy.capsule.core.IslandStack(null, null, 0, emptyList())
    // ---- 1.4.5 customization preview in the real overlay ----
    internal var previewMode: CustomizePreview.Mode? = null
    internal var previewFocus: String? = null
    /** 1.4.8: Panel preview must never lock the settings UI (Wafy:
     *  choosing Panel left the panel up forever, menus unreachable).
     *  It shows briefly, then falls back to the compact sample;
     *  choosing Panel again (or re-entering Behaviour) shows it
     *  again, swipe-up/tap-outside dismisses it at once. */
    internal var previewPanelShownAt = 0L
    internal var previewPanelDismissed = false
    internal val previewPanelTimeout = Runnable {
        if (previewMode == CustomizePreview.Mode.BEHAVIOUR) {
            previewPanelDismissed = true; lastSig = ""; refresh(force = true)
        }
    }
    internal var previewSwapped = false
    internal var previewPlainIdle = false
    /** Real peek currently owning the island over the preview. */
    internal var previewSuspendedFor: String? = null
    /** Messages held so they cannot expire unseen behind the preview. */
    internal val previewHeldIds = mutableSetOf<String>()
    internal var previewSaved = false
    internal var savedExpandedId: String? = null
    internal var savedPreferredId: String? = null
    internal var savedSidePreferredId: String? = null
    internal val previewListener = { onCustomizePreviewChanged() }
    internal val previewMain: IslandActivity by lazy {
        IslandActivity(
            id = PREVIEW_ID, kind = Kind.MESSAGE, packageName = ctx.packageName,
            title = "Priya", text = "Dinner at 7? I booked the table",
            accent = Colors.GREEN, compactText = "WhatsApp", appLabel = "WhatsApp",
            actions = listOf(
                IslandAction("Reply", onClick = {}),
                IslandAction("Mark read", onClick = {}),
            ),
            contentHash = 145,
        )
    }
    internal val previewQueue: IslandActivity by lazy {
        IslandActivity(
            id = PREVIEW_QUEUE_ID, kind = Kind.MEDIA, packageName = ctx.packageName,
            title = "Song", text = "Artist",
            icon = ContextCompat.getDrawable(ctx, R.drawable.ic_play), tintIcon = true,
            accent = Colors.BLUE, compactText = "Song", isPlaying = true,
            contentHash = 146,
        )
    }
    internal val previewSideQueue: IslandActivity by lazy {
        IslandActivity(
            id = PREVIEW_SIDE_QUEUE_ID, kind = Kind.TIMER, packageName = ctx.packageName,
            title = "Timer", text = "1:05",
            icon = ContextCompat.getDrawable(ctx, R.drawable.ic_stopwatch), tintIcon = true,
            accent = Colors.ORANGE, compactText = "1:05",
            chronoBase = System.currentTimeMillis() - 65_000L,
            contentHash = 147,
        )
    }
    /** Second notification sample: the queue circle beside the
     *  landscape notch (ongoing samples queue beside the island). */
    internal val previewNotchQueue: IslandActivity by lazy {
        IslandActivity(
            id = PREVIEW_NOTCH_QUEUE_ID, kind = Kind.MESSAGE, packageName = ctx.packageName,
            title = "Discord", text = "Wafy: notch",
            accent = Colors.BLUE, compactText = "Discord", appLabel = "Discord",
            contentHash = 148,
        )
    }
    internal fun isPreviewId(id: String?) = id == PREVIEW_ID || id == PREVIEW_QUEUE_ID ||
        id == PREVIEW_SIDE_QUEUE_ID || id == PREVIEW_NOTCH_QUEUE_ID
    internal val previewActive get() = previewMode != null

    internal var sideAttached = false
    internal var sideTouchAttached = false
    internal var sideCurH = 0
    internal var sideCurW = 0
    internal var sideAnimator: ValueAnimator? = null // reduced-motion path only
    internal val sideSpring = SpringMotion(2) { v ->
        sideCurWF = v[0].coerceAtLeast(1f); sideCurHF = v[1].coerceAtLeast(1f)
        sideCurW = sideCurWF.roundToInt().coerceAtLeast(1)
        sideCurH = sideCurHF.roundToInt().coerceAtLeast(1)
        applySidePill(sideCurWF, sideCurHF)
        applySideProgress()
    }
    internal var sideSig = ""
    internal var sideTargetW = 0
    internal var sideTargetH = 0
    internal var sideOnEnd: (() -> Unit)? = null
    internal val sideApplied = IntArray(4) { Int.MIN_VALUE }
    internal val sideTouchApplied = IntArray(5) { Int.MIN_VALUE }
    internal val sideBubbleApplied = IntArray(5) { Int.MIN_VALUE }
    internal fun isNotification(a: IslandActivity) =
        a.kind == Kind.MESSAGE || a.kind == Kind.GENERIC || a.kind == Kind.SYSTEM
    /** All visible activities, how many are behind the badge, and what was running last refresh. */
    internal var stack: com.mahdiwafy.capsule.core.IslandStack<IslandActivity> = com.mahdiwafy.capsule.core.IslandStack(null, null, 0, emptyList())
    internal var previousIds: Set<String> = emptySet()
    internal val tickers = mutableListOf<() -> Unit>()
    /** Side-island tickers (chrono text) live apart from the main
     *  surface's: render() clearing the main list must not kill the
     *  side chrono, and renderSide() no longer needs to rebind the
     *  whole side pill every refresh just to keep its clock alive
     *  (that rebind was a jiggle source, 1.4.7). */
    internal val sideTickers = mutableListOf<() -> Unit>()
    internal var bindingSide = false

    internal val collapseRunnable = Runnable {
        collapseDeadlineUptime = 0L
        // Never auto-collapse a notification the user is touching or opened.
        if (input == null && touchHeldNotificationId == null &&
            !(expandedId != null && expandedId == userExpandedNotificationId)) collapse()
    }
    internal val tickRunnable = object : Runnable {
        override fun run() {
            tickers.forEach { it() }; sideTickers.forEach { it() }
            // poni34 battery: everything ticked here is second-resolution
            // (chrono text, media progress, info pill). Align to the next
            // wall-clock second instead of polling twice a second.
            handler.postDelayed(this, 1_020L - (System.currentTimeMillis() % 1_000L))
        }
    }

    // ------------------------------------------------------------------ lifecycle

    fun attach() {
        if (attached) return
        CustomizePreview.addListener(previewListener)
        try {
            ctx.getSystemService(DisplayManager::class.java)
                ?.registerDisplayListener(displayListener, handler)
        } catch (_: Exception) {}
        previewMode = CustomizePreview.mode; previewFocus = CustomizePreview.focusKey
        geo = computeGeo()
        compactRow.addView(compactLeft, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        compactRow.addView(compactGap, LinearLayout.LayoutParams(geo.camGap, 1))
        compactRow.addView(compactRight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        pill.addView(compactRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        pill.addView(expandedHost, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        pill.addView(ghost, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        privacyDot.background = circle(com.mahdiwafy.capsule.core.PrivacyDotLogic.color(IslandRepository.cameraInUse.value))
        privacyDot.isVisible = false
        pill.addView(privacyDot, FrameLayout.LayoutParams(dp(prefs.privacyDotSizeDp), dp(prefs.privacyDotSizeDp), Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL))
        pillWrap.addView(pillShadow, FrameLayout.LayoutParams(geo.idleW + pillShadow.pad * 2, geo.idleH + pillShadow.pad * 2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        pillWrap.addView(pill, FrameLayout.LayoutParams(geo.idleW, geo.idleH, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        // Pill first: queue circles draw above it when they clamp onto
        // a near-full-width expanded card's top corner (1.4.0).
        root.addView(pillWrap, FrameLayout.LayoutParams(geo.idleW, geo.idleH, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        leftBubble.addView(leftBubbleShadow, FrameLayout.LayoutParams(geo.compactH + leftBubbleShadow.pad * 2, geo.compactH + leftBubbleShadow.pad * 2, Gravity.END or Gravity.CENTER_VERTICAL))
        leftBubble.addView(leftBubbleCircle, FrameLayout.LayoutParams(geo.compactH, geo.compactH, Gravity.END or Gravity.CENTER_VERTICAL))
        leftBubble.isVisible = false
        root.addView(leftBubble, FrameLayout.LayoutParams(0, geo.compactH, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        bubble.addView(bubbleShadow, FrameLayout.LayoutParams(geo.compactH + bubbleShadow.pad * 2, geo.compactH + bubbleShadow.pad * 2, Gravity.START or Gravity.CENTER_VERTICAL))
        bubble.addView(bubbleCircle, FrameLayout.LayoutParams(geo.compactH, geo.compactH, Gravity.START or Gravity.CENTER_VERTICAL))
        bubble.addView(bubbleBadge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(14), Gravity.TOP or Gravity.END))
        root.addView(bubble, FrameLayout.LayoutParams(geo.compactH, geo.compactH, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        bubble.isVisible = false
        expandedHost.isVisible = false
        leftBubble.setOnClickListener { queuePrev?.let { onQueueCircleTap(it) } }
        callLeftTouchView.setOnClickListener { queuePrev?.let { onQueueCircleTap(it) } }

        val detector = GestureDetector(ctx, gestures)
        pill.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    if (shownNotification() != null) beginNotificationTouch()
                    else if (e.actionMasked == MotionEvent.ACTION_DOWN && mode == Mode.EXPANDED) rescheduleCollapse()
                }
            }
            detector.onTouchEvent(e)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) {
                settleDrag(main = true)
                endNotificationTouch()
            }
            true
        }
        // Tap the circle: it becomes the island, and the next running activity moves into the circle.
        bubble.setOnClickListener { (queueNext ?: secondary)?.let { swapTo(it) } }
        // Touch and hold: all running activities in a list (the only way to reach a fourth one quickly).
        bubble.setOnLongClickListener { primary?.let { haptic(Haptics.Moment.EXPAND_SNAP); expand(it.id) }; true }
        leftBubble.setOnLongClickListener { primary?.let { haptic(Haptics.Moment.EXPAND_SNAP); expand(it.id) }; true }
        touchView.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                if (mode == Mode.EXPANDED && input == null) {
                    if (expandedId == VOLUME_ID && volumeExpanded)
                        handleVolumeGesture(
                            com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.COLLAPSE)
                    else collapse()
                }
                return@setOnTouchListener false
            }
            forward(e, hover = false)
            true
        }
        // TalkBack's explore-by-touch arrives as hover events in the touch window.
        touchView.setOnHoverListener { _, e -> forward(e, hover = true) }
        // Hide while an app is full-screen (status bar hidden): videos, games, camera.
        // Some ROMs (HyperOS) never report the status bar as visible to an overlay window, which
        // would hide the island forever. So only trust "hidden" after we've seen it visible once.
        root.setOnApplyWindowInsetsListener { v, insets ->
            val sbVisible = insets.isVisible(WindowInsets.Type.statusBars())
            if (sbVisible) seenStatusBar = true
            val hidden = seenStatusBar && !sbVisible
            IslandDebug.statusBarReported = if (sbVisible) "visible" else "hidden"
            if (hidden != statusBarHidden) { statusBarHidden = hidden; handler.post { refresh() } }
            v.onApplyWindowInsets(insets)
        }

        // Top slack inside the drawing window (setWindow shifts the window up
        // by the same amount, so the pill stays exactly where it was): the
        // pill is never flush with the window's top edge while it morphs.
        root.setPadding(0, dp(24), 0, 0)
        // Soft edge (poni29): explicit SoftShadowView layers behind the
        // pill/circles/side pill (see class doc) — elevation shadows were
        // invisible/clipped in poni28.
        curW = geo.idleW; curH = geo.idleH; curR = geo.idleH / 2f
        spring.snap(curW.toFloat(), curH.toFloat(), curR)
        applyPill(curW, curH, curR)
        try {
            wm.addView(root, params)
            attached = true
            IslandDebug.overlayAttached = "yes"
        } catch (e: Exception) {
            IslandDebug.overlayAttached = "FAILED: ${e.javaClass.simpleName}: ${e.message}"
            return
        }
        try {
            wm.addView(touchView, touchParams)
            touchAttached = true
        } catch (e: Exception) {
            // Without the touch window, let the drawing window take touches itself so the island still works.
            IslandDebug.overlayAttached = "yes (touch window FAILED: ${e.javaClass.simpleName}: ${e.message})"
            root.setOnTouchListener { _, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE && mode == Mode.EXPANDED && input == null) {
                    if (expandedId == VOLUME_ID && volumeExpanded)
                        handleVolumeGesture(
                            com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.COLLAPSE)
                    else collapse()
                }
                false
            }
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        // Landscape ongoing pill windows (kept 1x1/invisible in portrait).
        sideCol.addView(sideTop, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        sideCol.addView(sideGap, LinearLayout.LayoutParams(1, geo.camD)) // hole only (1.4.24)
        sideCol.addView(sideBottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        sidePill.addView(sideCol, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        sidePill.addView(sideGhost, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        sidePill.addView(sideBadge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(14), Gravity.BOTTOM or Gravity.END))
        sidePrivacyDot.background = circle(com.mahdiwafy.capsule.core.PrivacyDotLogic.color(IslandRepository.cameraInUse.value))
        sidePrivacyDot.isVisible = false
        sidePill.addView(sidePrivacyDot, FrameLayout.LayoutParams(dp(prefs.privacyDotSizeDp), dp(prefs.privacyDotSizeDp), Gravity.CENTER))
        sideWrap.addView(sideShadow, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        sideWrap.addView(sidePill, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        sideWrap.visibility = View.INVISIBLE
        val sideDetector = GestureDetector(ctx, sideGestures)
        sideTouchView.setOnTouchListener { _, e ->
            if (geo.landscape && expandedId == VOLUME_ID) {
                val copy = MotionEvent.obtain(e)
                // 1.4.56: touch window is target-sized inside the
                // fixed draw box; shift into sidePill box coords.
                copy.offsetLocation(
                    (sideTouchXPx - sideWindowXPx).toFloat(),
                    (sideTouchYPx - (sideCentreYPx() - sideBoxH / 2)).toFloat())
                sidePill.dispatchTouchEvent(copy); copy.recycle(); true
            } else {
                sideDetector.onTouchEvent(e)
                if (e.actionMasked == MotionEvent.ACTION_UP ||
                    e.actionMasked == MotionEvent.ACTION_CANCEL) settleDrag(main = false)
                true
            }
        }
        try { wm.addView(sideWrap, sideParams); sideAttached = true } catch (_: Exception) {}
        try { wm.addView(sideTouchView, sideTouchParams); sideTouchAttached = true } catch (_: Exception) {}
        sideBubble.addView(sideBubbleShadow, FrameLayout.LayoutParams(geo.compactH + sideBubbleShadow.pad * 2, geo.compactH + sideBubbleShadow.pad * 2, Gravity.CENTER))
        sideBubble.addView(sideBubbleCircle, FrameLayout.LayoutParams(geo.compactH, geo.compactH, Gravity.CENTER))
        sideBubble.visibility = View.INVISIBLE
        sideBubbleTouchView.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_UP) sideQueueNext?.let { swapSideTo(it) }
            true
        }
        try { wm.addView(sideBubble, sideBubbleParams); sideBubbleAttached = true } catch (_: Exception) {}
        try { wm.addView(sideBubbleTouchView, sideBubbleTouchParams); sideBubbleTouchAttached = true } catch (_: Exception) {}
        // Far-left call circle touch target (the drawing window is full
        // width but the island touch window only covers the island).
        try { wm.addView(callLeftTouchView, callLeftTouchParams); callLeftTouchAttached = true } catch (_: Exception) {}
        try { wm.addView(anchoredDot, anchoredDotParams); anchoredDotAttached = true } catch (_: Exception) {}
        setWindow(curW, curH)
        refresh()
        handler.post { prewarmToolsPanel() }
    }

    fun detach() {
        CustomizePreview.removeListener(previewListener)
        try {
            ctx.getSystemService(DisplayManager::class.java)
                ?.unregisterDisplayListener(displayListener)
        } catch (_: Exception) {}
        handler.removeCallbacksAndMessages(null)
        collapseDeadlineUptime = 0L
        userExpandedNotificationId?.let { IslandRepository.release(it) }
        touchHeldNotificationId?.let { IslandRepository.release(it) }
        userExpandedNotificationId = null; touchHeldNotificationId = null
        finishContentFade(); animator?.cancel(); sideAnimator?.cancel(); spring.cancel(zeroVelocity = true); sideSpring.cancel(zeroVelocity = true); bubbleSpring.cancel(); leftBubbleSpring.cancel(); sideBubbleSpring.cancel(); callLeftSpring.cancel(); contentSpring.cancel(); sideContentSpring.cancel()
        if (anchoredDotAttached) try { wm.removeView(anchoredDot) } catch (_: Exception) {}
        anchoredDotAttached = false; anchoredDotApplied.fill(Int.MIN_VALUE)
        if (callLeftTouchAttached) try { wm.removeView(callLeftTouchView) } catch (_: Exception) {}
        callLeftTouchAttached = false; callLeftActive = false
        if (sideBubbleTouchAttached) try { wm.removeView(sideBubbleTouchView) } catch (_: Exception) {}
        if (sideBubbleAttached) try { wm.removeView(sideBubble) } catch (_: Exception) {}
        sideBubbleAttached = false; sideBubbleTouchAttached = false
        if (sideTouchAttached) try { wm.removeView(sideTouchView) } catch (_: Exception) {}
        if (sideAttached) try { wm.removeView(sideWrap) } catch (_: Exception) {}
        sideAttached = false; sideTouchAttached = false
        if (touchAttached) try { wm.removeView(touchView) } catch (_: Exception) {}
        if (attached) try { wm.removeView(root) } catch (_: Exception) {}
        attached = false; touchAttached = false
        drawApplied.fill(Int.MIN_VALUE); touchApplied.fill(Int.MIN_VALUE)
    }

    fun onSettingsChanged() {
        cachedToolsView = null; cachedToolsKey = "" // style/tools may have changed
        panelVolume = null; panelCallVolume = null; panelVolumeBox = null
        horizontalVolume = null; horizontalCallVolume = null; horizontalVolumeBox = null
        sideVolume = null; sideCallVolume = null; sideVolumeBox = null
        horizontalVolumeBoxExpanded = null; expandedVolumeControllers.clear()
        volumeStrip = null; sideExpandedVolumeControllers.clear()
        if (!attached) return
        geo = computeGeo(previewMode == CustomizePreview.Mode.LANDSCAPE)
        (compactGap.layoutParams as LinearLayout.LayoutParams).width = geo.camGap
        compactGap.requestLayout()
        (sideGap.layoutParams as LinearLayout.LayoutParams).height = geo.camD // hole only (1.4.24)
        sideGap.requestLayout()
        lastKey = ""; lastSig = ""; sideSig = ""; sideLayoutSig = ""
        refresh()
        scheduleOrientationResync()
        handler.post { prewarmToolsPanel() }
    }

    fun setForeground(pkg: String?) {
        if (pkg == foregroundPkg) return
        foregroundPkg = pkg
        // 1.4.12 safety net: a customization preview only exists
        // while Capsule settings are in front. If foreground moved
        // to another app with a preview still set (missed page
        // pause), clear it so forced landscape geometry cannot
        // stick in portrait.
        if (pkg != null && pkg != ctx.packageName && previewMode != null)
            CustomizePreview.stop()
        IslandDebug.foreground = pkg ?: "-"
        refresh()
        // A peek that arrived while its app was foreground was consumed by
        // suppression; leaving the app must surface it immediately, once.
        val ready = suppressedPeekIds.filter { id ->
            IslandRepository.get(id)?.let { it.packageName != pkg && isVisible(it) } == true
        }
        suppressedPeekIds.removeAll(ready.toSet())
        ready.forEach { onPeek(it) }
    }

    /** Fresh environment check at notification time: a stale foreground package
     *  must not suppress notifications after leaving the app / locking. */
    internal fun foregroundSuppressionApplies(a: IslandActivity): Boolean {
        if (!prefs.hideForegroundApp || a.kind == Kind.CALL || a.kind == Kind.SYSTEM) return false
        if (a.packageName == ctx.packageName || a.packageName != foregroundPkg) return false
        val pm = ctx.getSystemService(android.os.PowerManager::class.java)
        if (pm?.isInteractive == false) return false
        val km = ctx.getSystemService(android.app.KeyguardManager::class.java)
        if (km?.isKeyguardLocked == true) return false
        return true
    }

    // ------------------------------------------------------------------ geometry

    internal val orientationResyncs = mutableListOf<Runnable>()

    /**
     * 1.4.18: instant landscape-left <-> right flip. Bounds and
     * Configuration.orientation are identical for ROTATION_90/270, so
     * onConfigurationChanged may never fire for a flip and the overlay
     * waited for the next refresh or the 120-2000ms resync timers
     * (Wafy: flip "kurang instan"). DisplayManager reports the rotation
     * change immediately; recompute + re-render in the same frame.
     * The delayed resync stays only as the bounds-lag safety net.
     */
    internal val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) {}
        override fun onDisplayChanged(displayId: Int) {
            if (!attached || displayId != Display.DEFAULT_DISPLAY) return
            val rotationNow = ctx.getSystemService(DisplayManager::class.java)
                ?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: return
            if (com.mahdiwafy.capsule.core.OrientationResyncLogic
                    .rotationFlipNeedsImmediateRecompute(
                        geo.rotation, geo.landscape, rotationNow,
                        previewMode == CustomizePreview.Mode.LANDSCAPE)) {
                if (syncOrientation()) {
                    updateAnchoredDot()
                    refresh(force = true)
                }
            }
        }
    }

    /** Lightweight config-change path: geometry + render only. The old
     *  path ran onSettingsChanged (cache clears + tools-panel prewarm),
     *  which added felt lag to every rotation. */
    fun onConfigurationChanged() {
        if (!attached) return
        if (syncOrientation()) {
            updateAnchoredDot()
            refresh(force = true)
        }
        // Safety net for lagging bounds (1.4.12 portrait-exit case).
        scheduleOrientationResync()
    }
    fun scheduleOrientationResync() {
        if (!attached) return
        orientationResyncs.forEach { handler.removeCallbacks(it) }
        orientationResyncs.clear()
        for (delay in com.mahdiwafy.capsule.core.OrientationResyncLogic.RESYNC_DELAYS_MS) {
            val r = Runnable {
                if (attached && syncOrientation()) {
                    updateAnchoredDot()
                    refresh(force = true)
                }
            }
            orientationResyncs += r
            handler.postDelayed(r, delay)
        }
    }

    internal val bubbleShown = floatArrayOf(1f, 0f)

    internal val sideGestures = object : GestureDetector.SimpleOnGestureListener() {
        private var sideSwipeFired = false
        override fun onDown(e: MotionEvent): Boolean { sideSwipeFired = false; thresholdHaptics.reset(); return true }
        // Distance-based, like the poni: a slow outward swipe must dismiss the pill too
        // (fling-only made an ongoing call feel impossible to get rid of by hand).
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (sideSwipeFired || e1 == null) return true
            val a = sidePrimary ?: return true
            val dx = e2.x - e1.x; val dy = e2.y - e1.y
            thresholdHaptic("side", maxOf(abs(dx) / dp(36), abs(dy) / dp(40)) * dp(36), dp(36) * 0.72f)
            followDrag(main = false, dx, dy)
            when {
                com.mahdiwafy.capsule.core.GestureLogic.isSideQueueSwipe(dx, dy, dp(40).toFloat()) &&
                    sideQueueNext != null -> {
                    // Along the pill = queue only (rotated sideways).
                    sideSwipeFired = true; swapSideTo(sideQueueNext!!)
                }
                com.mahdiwafy.capsule.core.GestureLogic.isSideInwardSwipe(dx, dy, geo.camSideLeft, dp(36).toFloat()) -> {
                    sideSwipeFired = true; expand(a.id)
                }
                com.mahdiwafy.capsule.core.GestureLogic.isSideOutwardSwipe(dx, dy, geo.camSideLeft, dp(36).toFloat()) -> {
                    // Outward to the camera edge = the rotated swipe
                    // UP: clear, or silence a ringing call. An active
                    // call is never cleared by hand.
                    sideSwipeFired = true
                    when {
                        a.kind == Kind.CALL && a.incoming && !a.silenced -> silenceRingingCall(a)
                        a.kind != Kind.CALL -> { IslandRepository.dismiss(a.id, a.contentHash); haptic(Haptics.Moment.DISMISS); refresh() }
                    }
                }
            }
            return true
        }
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            sidePrimary?.let { haptic(Haptics.Moment.TAP); expand(it.id) }
            return true
        }
        override fun onLongPress(e: MotionEvent) {
            haptic(Haptics.Moment.EXPAND_SNAP)
            sidePrimary?.let { expand(it.id) }
        }
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val a = sidePrimary ?: return true
            if (abs(velocityY) > abs(velocityX)) {
                // Swipe along the pill: cycle through the running ongoing activities
                // (screen recording + music no longer fight over the one slot).
                sideQueueNext?.let { swapSideTo(it) }
                return true
            }
            // Inward expands; outward = rotated swipe-up: clear /
            // silence ringing, never clear an active call.
            val inward = if (geo.camSideLeft) velocityX > 600 else velocityX < -600
            if (inward) expand(a.id)
            else when {
                a.kind == Kind.CALL && a.incoming && !a.silenced -> silenceRingingCall(a)
                a.kind != Kind.CALL -> { IslandRepository.dismiss(a.id, a.contentHash); haptic(Haptics.Moment.DISMISS); refresh() }
            }
            return true
        }
    }


    /** Measure compact label text at the binder's size/weight (13sp
     *  bold; chrono 14sp) so pill width follows real text, not length
     *  guesses — the automatic-geometry rule (1.4.0). */
    // Tabular (1.4.67): the measure must match the rendered
    // label, or pill width is computed for proportional digits.
    internal val compactPaint = android.graphics.Paint().tabularNums().apply {
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        isAntiAlias = true
    }

    /** Digit-count reserve peak per activity id (1.4.68): a
     *  countdown first seen at 1:30:00 keeps its "8:88:88" slot
     *  after crossing to 59:59, so the pill never shrinks mid-run
     *  either. Pruned to live ids in render(). */
    internal val chronoReservePeak = mutableMapOf<String, String>()

    override fun chronoReserve(a: IslandActivity): String {
        val t = com.mahdiwafy.capsule.core.chronoReserveTemplate(a)
        val old = chronoReservePeak[a.id]
        val best = if (old != null && old.length > t.length) old else t
        chronoReservePeak[a.id] = best
        return best
    }

    internal var idleKey = ""
    internal var unreadAt = 0L
    /**
     * The unread count lives in the encrypted inbox: read it off the main
     * thread. Event-driven (poni34): InboxStore.version changes call this
     * via onInboxChanged; the 20 s floor only coalesces bursts.
     */
    /** Colour, transparency and optional accent outline chosen in settings. */
    override val palette get() = Themes.byId(prefs.theme)

    /** Panel was opened by the flick: it auto-shrinks sooner (see showVolume). */
    internal var panelViaShake = false

    /**
     * Flick volume (1.3.1): by default the flick morphs the island open
     * into the tools panel — weather/agenda info on the left, the
     * vertical volume pill on the right of the panel — per Settings ->
     * Behaviour -> Shake -> Volume slider style (Panel / Horizontal
     * pill / System slider). Flicking again while the panel is open
     * shrinks it back. False = cannot take it (island off, ringing call
     * owns the island, input open, system style) and the caller falls
     * back to the system panel.
     */
    internal inner class VolumeController(
        vertical: Boolean,
        touchPadDp: Int,
        private val activeId: String,
        private val stream: Int,
        private val label: String,
        iconRes: Int,
        private val holdMs: () -> Long,
        rotatedRow: Boolean = false,
        /** Island volume bars take swipe hide/expand gestures
         *  (1.4.40); the tools-panel sliders do not. */
        private val gestureEnabled: Boolean = false,
    ) {
        val pill = VolumePillView(ctx, vertical, prefs.hairlineOutline, touchPadDp, iconRes, rotatedRow)
        private val am = ctx.getSystemService(android.media.AudioManager::class.java)
        private var max = 15
        private var min = 0
        private var level = 0
        private var dragging = false
        private var startX = 0f
        private var startY = 0f
        private var startLevel = 0
        private var describedPercent = -1
        private var describedMuted: Boolean? = null
        /** Touch started on the stream icon: a tap there
         *  mutes/restores this stream (1.4.40), a drag slides. */
        private var downOnIcon = false
        private var gestureFired = false
        private val isMedia = stream == android.media.AudioManager.STREAM_MUSIC

        init {
            pill.isMediaIcon = isMedia
            pill.onStep = { delta ->
                // Accessibility step honours the volume-step
                // setting (1.4.38), every stream alike. Stepping
                // up from the minimum is a manual move: it
                // cancels the restore memory (1.4.40).
                val target = com.mahdiwafy.capsule.core.VolumeLogic.steppedLevel(
                    level, max, delta, prefs.volumeStepPercent)
                if (com.mahdiwafy.capsule.core.VolumeLogic
                        .manualMoveCancelsRestore(level, target, min))
                    volumeRestoreLevels.remove(stream)
                applyLevel(target, fromUser = true, animateFill = true)
                scheduleCollapse(holdMs())
            }
            pill.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dragging = true; gestureFired = false
                        startX = e.x; startY = e.y; startLevel = level
                        downOnIcon = com.mahdiwafy.capsule.core.VolumeLogic.inIconTapZone(
                            pill.vertical, pill.leadingAtBottom, e.x, e.y,
                            pill.width.toFloat(), pill.height.toFloat(),
                            pill.iconTapZonePx())
                        handler.removeCallbacks(collapseRunnable)
                        collapseDeadlineUptime = 0L
                        // 1.4.55: deliver MOVE unbuffered so the
                        // fill tracks the finger per frame instead
                        // of in batched bursts (patah-patah).
                        v.requestUnbufferedDispatch(e)
                        true // tap alone changes nothing (relative sliding)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!dragging) { dragging = true; startX = e.x; startY = e.y; startLevel = level }
                        if (gestureFired) return@setOnTouchListener true
                        // Swipe hide/expand (1.4.40) wins over
                        // sliding once the cross axis dominates:
                        // restore the pre-swipe level first so a
                        // swipe never also changes the volume.
                        if (gestureEnabled) {
                            val g = com.mahdiwafy.capsule.core.VolumeLogic.volumeGesture(
                                landscape = geo.landscape,
                                expanded = volumeExpanded,
                                camSideLeft = geo.camSideLeft,
                                dx = e.x - startX, dy = e.y - startY,
                                thresholdPx = dp(24).toFloat())
                            if (g != com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.NONE) {
                                gestureFired = true
                                if (level != startLevel)
                                    applyLevel(startLevel, fromUser = true, animateFill = false)
                                handleVolumeGesture(g)
                                return@setOnTouchListener true
                            }
                        }
                        val span = pill.dragSpanPx()
                        // 1.4.55: fill follows the finger
                        // continuously; only the audio level
                        // below is quantized to the step grid.
                        pill.setFraction(
                            com.mahdiwafy.capsule.core.VolumeLogic.relativeFraction(
                                startLevel, max, pill.vertical,
                                dx = e.x - startX, dy = e.y - startY,
                                width = span, height = span,
                                verticalLeadingAtBottom = pill.leadingAtBottom))
                        val target = com.mahdiwafy.capsule.core.VolumeLogic.relativeLevel(
                            startLevel, max, pill.vertical,
                            dx = e.x - startX, dy = e.y - startY,
                            width = span,
                            height = span,
                            verticalLeadingAtBottom = pill.leadingAtBottom,
                            stepPercent = prefs.volumeStepPercent,
                        )
                        // Manual drag up from the minimum cancels
                        // the restore memory (1.4.40).
                        if (com.mahdiwafy.capsule.core.VolumeLogic
                                .manualMoveCancelsRestore(startLevel, target, min))
                            volumeRestoreLevels.remove(stream)
                        applyLevel(target, fromUser = true, animateFill = false,
                            dragVisual = true)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        // Icon tap (1.4.40): down on the icon and
                        // up within the touch slop = mute/restore
                        // this stream. Anything further was a drag
                        // (or a swipe gesture) and already acted;
                        // the two never both happen. 1.4.53: the
                        // early first tick means a few dp of drag
                        // from the icon already moved the level
                        // inside the slop — that was a drag, so
                        // only toggle when the level never moved.
                        if (e.actionMasked == MotionEvent.ACTION_UP && downOnIcon &&
                            !gestureFired && level == startLevel &&
                            kotlin.math.hypot(e.x - startX, e.y - startY) < dp(12)) {
                            toggleMute()
                        }
                        downOnIcon = false
                        dragging = false
                        // 1.4.55: settle the continuous fill onto
                        // the quantized level the finger left.
                        if (!gestureFired) pill.setLevel(level, max, animate = true)
                        if (!gestureFired && expandedId == activeId)
                            scheduleCollapse(holdMs())
                        true
                    }
                    else -> false
                }
            }
        }

        /** Read the real stream range/level. Stream 11 (AI
         *  assistant, @SystemApi) may throw or report no range
         *  on One UI: max stays 0 and the row is omitted. */
        fun refreshFromSystem() {
            max = try { (am?.getStreamMaxVolume(stream) ?: 0).coerceAtLeast(0) }
                catch (_: Exception) { 0 }
            min = try { (am?.getStreamMinVolume(stream) ?: 0).coerceIn(0, max) }
                catch (_: Exception) { 0 }
            level = com.mahdiwafy.capsule.core.VolumeLogic.clampLevel(
                try { am?.getStreamVolume(stream) ?: 0 } catch (_: Exception) { 0 }, max)
            pill.setLevel(level, max, animate = false)
            pill.muted = level <= min
            describe()
        }

        /** Tap the stream icon: drop to 0/lowest, tap again
         *  restores the exact previous level (1.4.40). Judged
         *  by read-back — a stream the system will not let us
         *  set (AI assistant) says so instead of pretending. */
        private fun toggleMute() {
            val logic = com.mahdiwafy.capsule.core.VolumeLogic
            val toggle = logic.muteToggle(level, min, max,
                volumeRestoreLevels[stream])
            if (toggle.savedLevel != null)
                volumeRestoreLevels[stream] = toggle.savedLevel
            else volumeRestoreLevels.remove(stream)
            applyLevel(toggle.targetLevel, fromUser = true, animateFill = true)
            if (level == toggle.targetLevel) {
                haptic(Haptics.Moment.TAP)
            } else {
                // Refused: put the memory back as it was and
                // tell the user plainly.
                if (toggle.savedLevel != null) volumeRestoreLevels.remove(stream)
                haptic(Haptics.Moment.TOOL_OFF)
                android.widget.Toast.makeText(ctx,
                    "$label isn't available on this phone",
                    android.widget.Toast.LENGTH_LONG).show()
            }
        }

        fun syncFromSystem() {
            if (dragging || expandedId != activeId) return
            val now = com.mahdiwafy.capsule.core.VolumeLogic.clampLevel(
                try { am?.getStreamVolume(stream) ?: level }
                catch (_: Exception) { level }, max)
            if (now != level) {
                // Hardware keys raising a muted stream by hand
                // cancel the restore memory too (1.4.40).
                if (com.mahdiwafy.capsule.core.VolumeLogic
                        .manualMoveCancelsRestore(level, now, min))
                    volumeRestoreLevels.remove(stream)
                applyLevel(now, fromUser = false, animateFill = true)
            }
        }

        private fun describe() {
            val p = com.mahdiwafy.capsule.core.VolumeLogic.percent(level, max)
            if (p == describedPercent && pill.muted == describedMuted) return
            describedPercent = p; describedMuted = pill.muted
            pill.contentDescription = label + " " + p + " percent" +
                if (pill.muted) ", muted. Tap the icon to restore" else
                    ". Tap the icon to mute"
        }

        private fun applyLevel(newLevel: Int, fromUser: Boolean, animateFill: Boolean,
                               dragVisual: Boolean = false) {
            val clamped = com.mahdiwafy.capsule.core.VolumeLogic.clampLevel(newLevel, max)
            // During a drag the fill is already drawn at the
            // finger's continuous fraction (1.4.55); same level
            // means no setStreamVolume, no haptic, no redraw
            // from here — those only fire on a real level change,
            // so MOVE stays cheap and jank-free.
            if (clamped == level && !animateFill) return
            if (clamped != level) {
                level = clamped
                if (fromUser) {
                    try { am?.setStreamVolume(stream, level, 0) } catch (_: Exception) {}
                    // Read back the truth (1.4.40): linked
                    // ring/notification streams, DND policy
                    // refusals and the hidden assistant stream
                    // can all land elsewhere — the bar shows
                    // what the system reports, never the request.
                    val actual = try { am?.getStreamVolume(stream) }
                        catch (_: Exception) { null }
                    if (actual != null)
                        level = com.mahdiwafy.capsule.core.VolumeLogic
                            .clampLevel(actual, max)
                    haptic(Haptics.Moment.THRESHOLD) // one tick per step
                }
            }
            pill.muted = level <= min
            // Dragging: keep the finger's continuous fill; the
            // settle on release glides it to this level.
            if (!dragVisual) pill.setLevel(level, max, animateFill)
            describe()
        }
    }

    internal var morphOnEnd: (() -> Unit)? = null
    // Compact ringing call swipe-up-to-decline, tracked here at the touch entry
    // point so it works starting anywhere on the compact (name, avatar, even the
    // Answer pill, whose click would otherwise swallow the gesture). A plain tap
    // moves far less than the threshold, so answering/expanding stay safe.
    internal var callSwipeStartX = 0f
    internal var callSwipeStartY = 0f
    internal var callSwipeFired = false
    // Landscape poni swipe-up, also tracked at the touch entry point. The poni
    // is flush with the top edge and its expanded card is filled with buttons
    // that consume touches, so the pill's GestureDetector never saw the swipe
    // (compact: the finger leaves the short notch before the 36dp scroll
    // threshold; expanded: child views swallow the gesture). Tracking raw
    // movement here, before dispatch, makes swipe-up work from anywhere on
    // the poni, compact or expanded, like the compact-call decline above.
    internal var poniSwipeStartX = 0f
    internal var poniSwipeStartY = 0f
    internal var poniSwipeFired = false
    internal var poniTouchOutsideVisual = false
    internal var popupSwipeStartX = 0f
    internal var popupSwipeStartY = 0f
    internal var popupSwipeFired = false
    internal var expUpStartX = 0f
    internal var expUpStartY = 0f
    internal var expUpFired = false
    internal var popupVelocity: android.view.VelocityTracker? = null
    internal var poniVelocity: VelocityTracker? = null

    internal val gestures = object : GestureDetector.SimpleOnGestureListener() {
        private var swipeFired = false
        override fun onDown(e: MotionEvent): Boolean { swipeFired = false; thresholdHaptics.reset(); return true }

        // Distance-based swipe: onFling alone missed the slower swipes people make on
        // the small compact poni, so it felt like it could not be dismissed by hand.
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (swipeFired || e1 == null) return true
            // Consistent everywhere: swipe sideways = switch to the queue circle on
            // that side, swipe up = remove only what is shown (next in queue rises).
            val dx = e2.x - e1.x
            val dy = e2.y - e1.y
            thresholdHaptic("main", maxOf(abs(dx) / dp(44), -dy / dp(36)) * dp(44), dp(44) * 0.72f)
            // 1.4.63 fluidity: the pill follows the finger (rubber
            // band) while swiping; release settles it back with a
            // soft spring (settleDrag in the touch listener).
            if (expandedId != VOLUME_ID) followDrag(main = true, dx, dy)
            // 1.4.63: swipe up EXPANDED clears too (island + notch),
            // ringing silences + shrinks, active call/panel collapse.
            // Swipe DOWN expanded message = pop-up (OverlayTouch,
            // unchanged); sideways expanded = queue only (onFling).
            if (mode == Mode.EXPANDED && input == null) {
                val expAct = expandedId?.let { if (isPanel(it)) null else IslandRepository.get(it) }
                if (com.mahdiwafy.capsule.core.GestureLogic.isUpSwipe(dx, dy, dp(36).toFloat())) {
                    swipeFired = true; swipeUpAction(expAct, isPanel = expandedId?.let { isPanel(it) } == true)
                } else if (expAct != null &&
                    com.mahdiwafy.capsule.core.GestureLogic.isSideSwipe(dx, dy, dp(44).toFloat()) &&
                    (queueNext != null || queuePrev != null)) {
                    swipeFired = true; switchQueue(if (dx > 0) 1 else -1)
                }
                return true
            }
            // Compact ringing call: swipe up SILENCES (1.4.63, never
            // rejects; decline is the expanded button). Already
            // silenced: swipe up does nothing. Sideways: nothing.
            val compactCall = primary?.takeIf { mode == Mode.COMPACT && it.kind == Kind.CALL && it.incoming }
            if (compactCall != null) {
                // Short threshold: the compact is only ~46dp tall, so 36dp of
                // travel felt like hard work. 18dp still clears tap jitter.
                if (!compactCall.silenced &&
                    com.mahdiwafy.capsule.core.GestureLogic.isUpSwipe(dx, dy, dp(18).toFloat())) {
                    swipeFired = true; silenceRingingCall(compactCall)
                }
                return true
            }
            val poni = poniActivity()
            val a = poni ?: primary?.takeIf { mode == Mode.COMPACT && it.kind != Kind.CALL } ?: return true
            // Landscape poni is looser than portrait (32/14dp vs 44/36dp);
            // portrait thresholds are untouched.
            val sideways = abs(dx) > dp(if (poni != null) 32 else 44) && abs(dx) > abs(dy) * 1.2f
            val up = dy < -dp(if (poni != null) 14 else 36) && abs(dy) > abs(dx) * if (poni != null) 0.8f else 1f
            when {
                sideways && (queueNext != null || queuePrev != null) -> { swipeFired = true; switchQueue(if (dx > 0) 1 else -1) }
                up -> { swipeFired = true; swipeUpAction(a) }
            }
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            when (mode) {
                Mode.IDLE -> if (IslandRepository.hasDismissals()) { IslandRepository.clearDismissals(); haptic(Haptics.Moment.TAP); refresh() } else bounce()
                Mode.COMPACT -> primary?.let {
                    // "Preview first": show the full content in the island; tap again (or Open) to go to the app.
                    // The landscape poni always expands on tap, so a shrunk notification can be reopened.
                    if ((prefs.tapPreview || geo.landscape || it.kind == Kind.CALL) && it.kind != Kind.TOOL) { haptic(Haptics.Moment.TAP); expand(it.id) } else open(it)
                }
                Mode.EXPANDED -> {
                    val id = expandedId
                    val a = if (id != null && !isPanel(id)) IslandRepository.get(id) else null
                    if (id == VOLUME_ID && volumeExpanded && input == null)
                        handleVolumeGesture(
                            com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.COLLAPSE)
                    else if (a != null && input == null) open(a) else if (input == null) { haptic(Haptics.Moment.COLLAPSE); collapse() }
                }
                Mode.HIDDEN -> Unit
            }
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            when (mode) {
                Mode.IDLE -> { haptic(Haptics.Moment.LONG_PRESS_TOOLS); expand(TOOLS_ID) }
                Mode.COMPACT -> primary?.let {
                    haptic(Haptics.Moment.EXPAND_SNAP)
                    if (geo.landscape && stack.count > 1) expand(STACK_ID) else expand(it.id)
                }
                Mode.EXPANDED -> if (input == null) { haptic(Haptics.Moment.COLLAPSE); collapse() }
                Mode.HIDDEN -> Unit
            }
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (swipeFired) return true
            if (abs(velocityY) > abs(velocityX)) {
                if (velocityY > 0) { // swipe down = expand
                    if (mode == Mode.EXPANDED && expandedId == VOLUME_ID && volumeExpanded)
                        handleVolumeGesture(
                            com.mahdiwafy.capsule.core.VolumeLogic.VolumeGesture.COLLAPSE)
                    else when (mode) {
                        Mode.COMPACT -> primary?.let { haptic(Haptics.Moment.EXPAND_SNAP); expand(it.id) }
                        Mode.IDLE -> if (prefs.inboxEnabled) { haptic(Haptics.Moment.EXPAND_SNAP); openInboxPanel() } else { haptic(Haptics.Moment.LONG_PRESS_TOOLS); expand(TOOLS_ID) }
                        else -> Unit
                    }
                } else { // swipe up = collapse / dismiss
                    val poni = poniActivity()
                    // Moderate fling counts, but only with real upward travel
                    // (>=10dp), so a tap with jitter never dismisses.
                    if (poni != null) { if (e1 != null && e2.y - e1.y < -dp(10)) swipeUpAction(poni) }
                    else when (mode) {
                        Mode.EXPANDED -> if (input == null) {
                            // 1.4.63: expanded swipe-up fling clears like
                            // the slow swipe; ringing silences, active
                            // call/panel only collapse.
                            val expAct = expandedId?.let { if (isPanel(it)) null else IslandRepository.get(it) }
                            swipeUpAction(expAct, isPanel = expandedId?.let { isPanel(it) } == true)
                        }
                        Mode.COMPACT -> primary?.let {
                            if (it.kind == Kind.CALL && it.incoming) {
                                // Moderate fling counts, but only with real upward
                                // travel, so a tap with jitter never silences.
                                val dy = if (e1 != null) e2.y - e1.y else 0f
                                if (dy < -dp(10) && !it.silenced) silenceRingingCall(it)
                            }
                            else if (it.kind != Kind.CALL) swipeUpAction(it)
                        }
                        else -> Unit
                    }
                }
            } else { // swipe sideways = switch to the queue circle on that side
                val poni = poniActivity()
                if (poni != null && (queueNext != null || queuePrev != null)) {
                    if (e1 != null && abs(e2.x - e1.x) > dp(16)) switchQueue(if (velocityX > 0) 1 else -1)
                    return true
                }
                when (mode) {
                    // 1.4.63: sideways is queue-only everywhere; with
                    // no queue it does nothing (clear is swipe up).
                    Mode.EXPANDED -> if (expandedId != TOOLS_ID && input == null && (queueNext != null || queuePrev != null)) {
                        switchQueue(if (velocityX > 0) 1 else -1)
                    }
                    Mode.COMPACT -> {
                        // Swipe toward a queue circle swaps the two; with no queue,
                        // sideways does nothing (swipe up removes what is shown).
                        if (queueNext != null || queuePrev != null) switchQueue(if (velocityX > 0) 1 else -1)
                    }
                    else -> Unit
                }
            }
            return true
        }
    }

    // 1.4.63 drag-follow: pillWrap/sideWrap translation while a
    // swipe is in flight, spring-settled back to the anchor on
    // release. Translation only — no layout/window/sig changes, so
    // the 1.4.56/57 sidepill jiggle and blank-host paths are not
    // touched. dragActive guards applyBubble's translationX reset.
    internal var dragActive = false
    // 1.4.65: last followDrag input, to drop the duplicate call the
    // raw tracker + GestureDetector make for the same MOVE event.
    internal var lastDragMain = true
    internal var lastDragDx = Float.NaN
    internal var lastDragDy = Float.NaN
    internal val mainDragSpring = SpringMotion(2, settlePos = 0.4f, settleVel = 8f) { v ->
        // 1.4.66: notch (landscape main) settle overshoot must never
        // lift it above the flush top edge either.
        pillWrap.translationX = v[0]
        pillWrap.translationY = if (geo.landscape)
            com.mahdiwafy.capsule.core.GestureLogic.clampNotchY(v[1]) else v[1]
    }
    internal val sideDragSpring = SpringMotion(2, settlePos = 0.4f, settleVel = 8f) { v ->
        sideWrap.translationX =
            com.mahdiwafy.capsule.core.GestureLogic.clampSideX(v[0], geo.camSideLeft)
        sideWrap.translationY = v[1]
    }

    internal val bounceSpring = SpringMotion(1, settlePos = 0.002f, settleVel = 0.02f) { v ->
        pill.scaleX = v[0]; pill.scaleY = v[0]
    }

    internal val thresholdHaptics = ThresholdHapticTracker()
    override fun hideContent(a: IslandActivity): Boolean {
        if (!prefs.privacyLock || (a.kind != Kind.MESSAGE && a.kind != Kind.GENERIC)) return false
        return ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
    }

    override fun open(a: IslandActivity) {
        haptic(Haptics.Moment.TAP)
        when {
            a.onTap != null -> a.onTap.invoke()
            a.contentIntent == null && (a.packageName == ctx.packageName || a.id.startsWith("mod:")) -> { expand(a.id); return }
            else -> launch(a.contentIntent, a.packageName)
        }
        if (mode == Mode.EXPANDED) collapse()
        if (a.kind == Kind.MESSAGE || a.kind == Kind.GENERIC) IslandRepository.remove(a.id)
    }

    override fun perform(a: IslandActivity, act: IslandAction) {
        haptic(when {
            a.kind == Kind.CALL && act.style == ActionStyle.POSITIVE -> Haptics.Moment.ANSWER
            a.kind == Kind.CALL && act.style == ActionStyle.NEGATIVE -> Haptics.Moment.DECLINE
            else -> Haptics.Moment.TAP
        })
        when {
            act.onInput != null -> {
                val replyTo = if (a.kind == Kind.MESSAGE && !a.text.isNullOrBlank()) a.title.toString() to a.text.toString() else null
                startInput(a.id, act.inputHint ?: "Reply…", replyTo, act.onInput); return
            }
            act.onClick != null -> act.onClick.invoke()
            act.intent != null -> sendPending(act.intent)
        }
        if (a.kind == Kind.MESSAGE) IslandRepository.remove(a.id)
        collapse()
    }

    /** A row in the "all activities" list: make it the island's activity and show its card. */
    override fun stackPick(id: String) {
        haptic(Haptics.Moment.SWAP)
        preferredId = id
        IslandRepository.get(id)?.let { if (!isNotification(it)) sidePreferredId = id }
        val a = IslandRepository.get(id)
        if (a != null && (a.actions.isNotEmpty() || a.text != null)) expand(id) else collapse()
    }

    override fun media(a: IslandActivity, cmd: ContentBinder.MediaCmd) {
        haptic(Haptics.Moment.TAP)
        val c = a.media ?: return
        val tc = c.transportControls
        when (cmd) {
            ContentBinder.MediaCmd.PREV -> tc.skipToPrevious()
            ContentBinder.MediaCmd.NEXT -> tc.skipToNext()
            ContentBinder.MediaCmd.TOGGLE -> if (a.isPlaying) tc.pause() else tc.play()
        }
        rescheduleCollapse()
    }

    override fun tool(id: String) {
        haptic(Haptics.Moment.TAP)
        when {
            id == "note" -> startInput(TOOLS_ID, "Pin a note to the island…") { IslandTools.pinNote(ctx, it) }
            id == "inbox" -> openInboxPanel()
            id == "otp" -> copyLatestOtp()
            ToolCatalog.isApp(id) -> {
                collapse()
                ctx.packageManager.getLaunchIntentForPackage(ToolCatalog.appPackage(id))?.let { launchIntent(it) }
            }
        }
    }

    override fun openInbox(e: InboxEntry) {
        haptic(Haptics.Moment.TAP)
        InboxStore.markRead(ctx, e.id)
        collapse()
        val pi = InboxStore.liveIntents[e.key]
        if (pi != null) launch(pi, e.pkg) else ctx.packageManager.getLaunchIntentForPackage(e.pkg)?.let { launchIntent(it) }
    }

    override fun inboxAction(action: String) {
        haptic(Haptics.Moment.TAP)
        when (action) {
            "clear" -> { InboxStore.clearAll(ctx); inboxCache = emptyList(); inboxUnread = 0; lastKey = ""; lastSig = ""; refresh(force = true) }
            "all" -> { collapse(); launchIntent(Intent(ctx, com.mahdiwafy.capsule.InboxActivity::class.java)) }
        }
    }

    override fun addTicker(t: () -> Unit) { if (bindingSide) sideTickers += t else tickers += t }

    override fun submitInput(text: String) {
        val i = input ?: return
        if (text.isNotBlank()) i.onSend(text.trim())
        endInput()
        if (inputFor != TOOLS_ID) primary?.takeIf { it.kind == Kind.MESSAGE }?.let { IslandRepository.remove(it.id) }
        collapse()
    }

    override fun cancelInput() {
        endInput()
        collapse()
    }

    /** Draws Catch Me Up's state as an island card while the island is the one showing it. */
    internal var digestShown = false
    internal val digestListener = com.mahdiwafy.capsule.core.ai.CatchUp.Listener { st -> if (digestShown) renderDigest(st) }

    // Smart replies need an on-device AI plugin, not in this build (external modules retired).
    override val smartReplies: Boolean get() = false

    override fun suggestReplies(input: ContentBinder.InputState) {
        // No AI engine in this build (smartReplies is false); nothing to suggest.
        input.loading = false; input.suggestions = emptyList()
    }

}
