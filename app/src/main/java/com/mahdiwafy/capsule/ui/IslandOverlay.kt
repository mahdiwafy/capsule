package com.mahdiwafy.capsule.ui

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.core.Colors
import com.mahdiwafy.capsule.core.CustomizePreview
import com.mahdiwafy.capsule.core.CustomizePreviewLogic
import com.mahdiwafy.capsule.core.Haptics
import com.mahdiwafy.capsule.core.ThresholdHapticTracker
import com.mahdiwafy.capsule.core.NotificationParser
import com.mahdiwafy.capsule.core.inbox.InboxEntry
import com.mahdiwafy.capsule.core.inbox.InboxStore
import com.mahdiwafy.capsule.core.tools.ToolCatalog
import com.mahdiwafy.capsule.core.modules.ModuleRegistry
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.animation.doOnEnd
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
import com.mahdiwafy.capsule.plugins.calendar.Calendars
import com.mahdiwafy.capsule.plugins.weather.WPrefs
import com.mahdiwafy.capsule.plugins.weather.Weather
import com.mahdiwafy.capsule.plugins.weather.WeatherActivity
import android.net.Uri
import android.text.format.DateFormat
import java.util.Calendar
import java.util.Date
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
internal class SoftShadowView(ctx: Context) : View(ctx) {
    val pad: Int = 0
    var strength = 0f
        private set
    fun setStrength(v: Float) { strength = v.coerceIn(0f, 1f) }
    fun shape(w: Int, h: Int, r: Float, topSquare: Boolean = false) {}
    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        alpha = 0f
        isVisible = false
    }
}

/**
 * Morphing pill background (1.3.2 lag audit). The pill VIEW is laid out
 * once per morph at the bounding box (target + overshoot slack); per
 * frame only this drawable's rect/radius, the view's clipBounds/outline
 * and a translation change — no layoutParams, requestLayout or
 * updateViewLayout in the hot path, and no allocation (paints/path/
 * radii are reused). Content hosts stay locked at final size and are
 * revealed by the clip, exactly as the old resizing pill revealed them.
 */
internal class PillBackground : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val insetRect = RectF()
    private val path = Path()
    private val radii = FloatArray(8)
    private var radius = 0f
    private var topSquare = false

    fun setColor(c: Int) { if (fill.color != c) { fill.color = c; invalidateSelf() } }
    fun setStroke(width: Int, c: Int) {
        if (stroke.strokeWidth != width.toFloat() || stroke.color != c) {
            stroke.strokeWidth = width.toFloat(); stroke.color = c; invalidateSelf()
        }
    }
    /** Per-frame morph rect inside the laid-out box. Cheap: fields + invalidate. */
    fun setMorph(r: Rect, rad: Float, squareTop: Boolean) {
        rect.set(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
        radius = rad; topSquare = squareTop
        invalidateSelf()
    }
    override fun draw(canvas: Canvas) {
        if (rect.width() <= 0f || rect.height() <= 0f) return
        if (topSquare) {
            // Notch (1.4.6): square top corners merging into the
            // screen edge, rounded bottom corners only.
            MorphLogic.notchRadiiPx(radius).copyInto(radii)
            path.reset(); path.addRoundRect(rect, radii, Path.Direction.CW)
            canvas.drawPath(path, fill)
            if (stroke.strokeWidth > 0f) {
                // Stroke the sides/bottom only: extend the rect above
                // the top edge so no hairline separates the notch
                // from the screen edge it hangs from.
                val i = stroke.strokeWidth / 2f
                insetRect.set(rect.left + i, rect.top - stroke.strokeWidth,
                    rect.right - i, rect.bottom - i)
                path.reset(); path.addRoundRect(insetRect, radii, Path.Direction.CW)
                canvas.drawPath(path, stroke)
            }
        } else {
            canvas.drawRoundRect(rect, radius, radius, fill)
            if (stroke.strokeWidth > 0f) {
                val i = stroke.strokeWidth / 2f
                insetRect.set(rect.left + i, rect.top + i, rect.right - i, rect.bottom - i)
                canvas.drawRoundRect(insetRect, radius - i, radius - i, stroke)
            }
        }
    }
    override fun getOutline(outline: Outline) {
        if (topSquare) {
            // The clip outline must match the notch shape: a plain
            // round-rect outline rounded the top corners and clipped
            // the notch back into a floating pill (1.4.6 regression).
            MorphLogic.notchRadiiPx(radius).copyInto(radii)
            path.reset(); path.addRoundRect(rect, radii, Path.Direction.CW)
            outline.setPath(path)
        } else {
            outline.setRoundRect(rect.left.toInt(), rect.top.toInt(),
                rect.right.toInt(), rect.bottom.toInt(), radius)
        }
    }
    override fun setAlpha(alpha: Int) { fill.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(cf: android.graphics.ColorFilter?) { fill.colorFilter = cf; invalidateSelf() }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * The island itself: a black pill drawn around the punch-hole camera that morphs between
 * IDLE (just the pill), COMPACT (icon left of the camera, info right of it) and EXPANDED
 * (a full card with controls). Lives in a TYPE_ACCESSIBILITY_OVERLAY window, so it draws
 * above the status bar, the lock screen and full-screen apps without "draw over apps".
 */
class IslandOverlay(
    base: Context,
    private val prefs: Prefs,
) : ContentBinder.Host {

    enum class Mode { HIDDEN, IDLE, COMPACT, EXPANDED }

    private data class Geo(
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
        private val BUBBLE_HIDDEN = floatArrayOf(0.55f, 0f)
        fun isPanel(id: String?) = id == TOOLS_ID || id == VOLUME_ID || id == INBOX_ID || id == STACK_ID ||
            id == SIDE_STACK_ID
    }

    private val ctx: Context = ContextThemeWrapper(base, R.style.Theme_Island_Overlay)
    private val wm = base.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val binder = ContentBinder(ctx, this)
    // Horizontal flick volume (1.3.2): no separate overlay window — the
    // island itself morphs into a slim horizontal pill (VOLUME_ID).
    // The vertical pill lives inside the tools panel (buildPanelVolume).
    private fun dp(v: Int) = ctx.dp(v)
    private fun dp(v: Float) = ctx.dp(v)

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
    private val root = FrameLayout(ctx).apply {
        clipChildren = false; clipToPadding = false
    }
    private val pillBg = PillBackground()
    private val pill = FrameLayout(ctx).apply {
        background = pillBg
        clipToOutline = true
        contentDescription = "Capsule"
    }
    /** Wrapper so the explicit soft shadow can extend past the pill bounds. */
    private val pillWrap = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false }
    private val pillShadow = SoftShadowView(ctx)
    private val bubbleShadow = SoftShadowView(ctx)
    private val leftBubbleShadow = SoftShadowView(ctx)
    private val compactRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val compactLeft = FrameLayout(ctx)
    private val compactGap = View(ctx)
    private val compactRight = FrameLayout(ctx)
    private val expandedHost = FrameLayout(ctx)
    /** Snapshot of outgoing same-host content (compact->compact, expanded->expanded
     *  swaps rebind in place, so the old content is kept as a bitmap to crossfade). */
    private val ghost = android.widget.ImageView(ctx).apply {
        scaleType = android.widget.ImageView.ScaleType.FIT_XY; isVisible = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private var ghostBitmap: android.graphics.Bitmap? = null
    private val privacyDot = View(ctx)
    private var privacyOffsetX = 0f
    /** Landscape side-pill privacy dot (1.3.7): the side pill hugs the
     *  camera, so the single dot lives there while it shows; the poni
     *  dot only shows when no side pill is up. Same size/colour. */
    private val sidePrivacyDot = View(ctx)
    /** 1.3.8: ONE privacy dot in its own tiny window anchored to the
     * camera. Two in-pill dots swapping windows blinked/moved on morph. */
    private val anchoredDot = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val anchoredDotParams = WindowManager.LayoutParams(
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
    private var anchoredDotAttached = false
    private val anchoredDotApplied = IntArray(5) { Int.MIN_VALUE }
    private fun updateAnchoredDot() {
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
        val offX = dp(prefs.privacyDotOffsetXDp); val offY = dp(prefs.privacyDotOffsetYDp)
        val cxPx: Int; val cyPx: Int
        if (geo.landscape) {
            cxPx = com.mahdiwafy.capsule.core.PrivacyDotLogic.userOffsetCenterPx(
                com.mahdiwafy.capsule.core.PrivacyDotLogic.landscapeCenterXPx(geo.camCenterX), offX).toInt()
            cyPx = com.mahdiwafy.capsule.core.PrivacyDotLogic.userOffsetCenterPx(
                com.mahdiwafy.capsule.core.PrivacyDotLogic.landscapeCenterYPx(geo.camCenterY, geo.camD, size, gap), offY).toInt()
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
        val key = intArrayOf(x, y, if (show) size else 1, color, if (geo.landscape) 1 else 0)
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
    private var activeCall: IslandActivity? = null
    /** Call circle slid to the far left over the system green chip. */
    private var callLeftActive = false
    private var callLeftProg = 0f
    private var callLeftSize = 0
    private var callCircleLeftPx = 0
    private val callLeftSpring = SpringMotion(1, settlePos = 0.004f, settleVel = 0.05f) { v ->
        callLeftProg = v[0].coerceIn(0f, 1f); applyCallLeft()
    }
    private val callLeftTouchView = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private val callLeftTouchParams = WindowManager.LayoutParams(
        1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "CapsuleCallLeftTouch"
    }
    private var callLeftTouchAttached = false
    private val callLeftApplied = IntArray(4) { Int.MIN_VALUE }
    /** Small queue circles beside the island/poni: next activity right, previous left (iPhone-style). */
    private val bubble = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false; isLongClickable = true }
    private val bubbleCircle = FrameLayout(ctx).apply { background = circle(Color.BLACK); clipToOutline = true }
    private val leftBubble = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false; isLongClickable = true }
    private val leftBubbleCircle = FrameLayout(ctx).apply { background = circle(Color.BLACK); clipToOutline = true }
    private val bubbleBadge = android.widget.TextView(ctx).apply {
        setTextColor(Color.WHITE); textSize = 9.5f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; includeFontPadding = false
        background = GradientDrawable().apply { setColor(0xFF0A84FF.toInt()); cornerRadius = 999f; setStroke(dp(1.5f), Color.BLACK) }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        isVisible = false
    }

    // ---- landscape ongoing pill: a small vertical pill hugging the side camera,
    // separate from the top-edge poni that is only for app notifications.
    private val sideBg = PillBackground()
    private val sidePill = FrameLayout(ctx).apply {
        background = sideBg; clipToOutline = true; contentDescription = "Capsule"
    }
    private val sideWrap = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false }
    private val sideShadow = SoftShadowView(ctx)
    private val sideBubbleShadow = SoftShadowView(ctx)
    private val sideCol = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
    }
    private val sideBadge = android.widget.TextView(ctx).apply {
        setTextColor(Color.WHITE); textSize = 9.5f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; includeFontPadding = false
        background = GradientDrawable().apply { setColor(0xFF0A84FF.toInt()); cornerRadius = 999f; setStroke(dp(1.5f), Color.BLACK) }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        isVisible = false
    }
    private val sideGhost = android.widget.ImageView(ctx).apply {
        scaleType = android.widget.ImageView.ScaleType.FIT_XY; isVisible = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private var sideGhostBitmap: android.graphics.Bitmap? = null
    private val sideTop = FrameLayout(ctx)
    private val sideGap = View(ctx)
    private val sideBottom = FrameLayout(ctx)
    /** Second ongoing activity as a small circle beyond one end of the side pill. */
    private val sideBubble = FrameLayout(ctx).apply { clipChildren = false; clipToPadding = false }
    private val sideBubbleCircle = FrameLayout(ctx).apply { background = circle(Color.BLACK); clipToOutline = true }
    private val sideBubbleParams = WindowManager.LayoutParams(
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
    private val sideBubbleTouchView = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private val sideBubbleTouchParams = WindowManager.LayoutParams(
        1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        title = "DynamicIslandSideBubbleTouch"
    }
    private val sideParams = WindowManager.LayoutParams(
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
    private val sideTouchView = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private val sideTouchParams = WindowManager.LayoutParams(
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
    private val params = WindowManager.LayoutParams(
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
    private val touchView = View(ctx).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private val touchParams = WindowManager.LayoutParams(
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
    private var attached = false
    private var touchAttached = false
    /** What each window was last given, so an update that changes nothing doesn't make Android lay it out again. */
    // Last applied window geometry (x,y,w,h,flags,softInput): compared as
    // ints, so deduping a window update allocates no string per frame.
    private val drawApplied = IntArray(6) { Int.MIN_VALUE }
    private val touchApplied = IntArray(6) { Int.MIN_VALUE }
    private val rootLoc = IntArray(2)
    private lateinit var geo: Geo
    private var mode = Mode.HIDDEN
    private var lastKey = ""
    /** What was last drawn, so an update that changes nothing visible doesn't rebuild the island (issue #2). */
    private var lastSig = ""
    private var curW = 0
    private var curH = 0
    private var curR = 0f
    // 1.3.2 morph box: pill/pillWrap are laid out ONCE per morph at this
    // bounding box (target + slack); per frame only clip/translation move.
    private var pillBoxW = 0
    private var pillBoxH = 0
    private var pillBoxTop = 0
    private val morphRect = Rect()
    private var appliedPillW = -1
    private var appliedPillH = -1
    private var appliedPillR = -1f
    private var sideBoxW = 0
    private var sideBoxH = 0
    private val sideMorphRect = Rect()
    // Queue-circle host width (circle + 6dp gap). 1.4.0: hosts are
    // translation-placed siblings; they never affect pill layout.
    private var bubbleW = 0
    private var animator: ValueAnimator? = null // reduced-motion path only
    /** Apple-style spring driving width/height/radius together; retargeting keeps velocity. */
    private val spring = SpringMotion(3) { v ->
        curW = v[0].roundToInt().coerceAtLeast(1)
        curH = v[1].roundToInt().coerceAtLeast(1)
        curR = v[2].coerceAtLeast(0f)
        // 1.3.2: window + layout were set ONCE in animateTo (target +
        // slack); per frame only clip/outline/translation change here.
        applyPill(curW, curH, curR)
        applyContentProgress()
    }
    private var springTargetW = 0
    private var springTargetH = 0
    private var springStartDist = 1f
    private var fadeView: View? = null
    // poni25 morph: outgoing + incoming content crossfade on the SAME spring
    // that drives pill size/radius (progress derived from spring position).
    private var morphOut: View? = null
    private var morphFromW = 0; private var morphFromH = 0
    private var morphToW = 0; private var morphToH = 0
    private data class Flip(val view: View, val dx: Float, val dy: Float, val sx: Float, val sy: Float)
    private var flips: List<Flip> = emptyList()
    private var declineView: View? = null
    /** Crossfade progress (0..1000) on the same spring physics, for swaps whose
     *  pill size barely changes and so have no size morph to ride. */
    private var morphOverride: Float? = null
    private var retracting = false
    /** Outgoing content fades out with nothing incoming (shrink to plain
     *  idle): the old compact content must not fade back in as "incoming"
     *  and leak clipped letters ("●nc") inside the small idle pill. */
    private var fadeOutOnly = false
    /** Halo strength morph endpoints: 0 around the idle camera dot, 1 with
     *  an activity showing; interpolated on the morph progress. */
    private var shadowFrom = 0f
    private var shadowTo = 0f
    /** Bumped per morph; stale animator/spring end-callbacks must not finish a newer morph. */
    private var morphGen = 0
    /** Morph progress never runs backwards: spring overshoot used to re-fade the
     *  incoming content out and resurrect the outgoing one (half-shown card). */
    private var lastMorphT = 0f
    /** A ghost was captured for the swap render() is about to start; animateTo's
     *  same-size early return must not finish/recycle it before fadeIn runs. */
    private var pendingGhost = false
    private var lastSideT = 0f
    private val contentSpring = SpringMotion(1, settlePos = 2f, settleVel = 30f) { v ->
        morphOverride = (v[0] / 1000f).coerceIn(0f, 1f); applyContentProgress()
    }
    private var sideFromH = 0; private var sideToH = 0
    private var expandedId: String? = null
    private var stickyPeekId: String? = null
    /** Horizontal volume pill is dropped below the camera (1.3.4); kept
     *  through the collapse morph after expandedId clears, so the pill
     *  slides back up into the island instead of snapping to the hole. */
    // 1.3.7: no poni-return timer — a notification over an active call
    // stays in the poni until it expires/is dismissed; the old timer
    // handed the poni back after the preview and displaced it.
    /** Ringing call the user (or the peek timeout) shrank to compact: refresh must not force it back open. */
    private var callShrunkId: String? = null
    /** Notification the user opened themselves: no preview timer while it stays expanded. */
    private var userExpandedNotificationId: String? = null
    /** Notification currently under the user's finger (touch / hold / drag). */
    private var touchHeldNotificationId: String? = null
    private var collapseDeadlineUptime = 0L
    private var preferredId: String? = null
    private var shownPrimaryId: String? = null
    private var shownSideId: String? = null
    /** Weather + agenda cards for the one-page panel, loaded off the main thread. */
    @Volatile private var panelInfo: List<ContentBinder.InfoCard> = emptyList()
    @Volatile private var panelInfoAt = 0L
    @Volatile private var panelInfoLoading = false
    // 1.3.2 panel cache: the tools view is built once (prewarmed after
    // attach / info load) and reused, so opening the panel starts the
    // morph on the first frame instead of removeAllViews+rebuild sync.
    private var cachedToolsView: View? = null
    private var cachedToolsKey = ""
    private var cachedToolsHeight = 0
    private var panelVolume: VolumeController? = null
    private var panelCallVolume: VolumeController? = null
    private var panelVolumeBox: LinearLayout? = null
    private var horizontalVolume: VolumeController? = null
    private var horizontalCallVolume: VolumeController? = null
    private var horizontalVolumeBox: LinearLayout? = null
    private var sideVolume: VolumeController? = null
    private var sideCallVolume: VolumeController? = null
    private var sideVolumeBox: LinearLayout? = null
    @Volatile private var inboxCache: List<InboxEntry> = emptyList()
    @Volatile private var inboxUnread = 0
    private val suppressedPeekIds = mutableSetOf<String>()
    private var foregroundPkg: String? = null
    private var statusBarHidden = false
    private var seenStatusBar = false
    private var input: ContentBinder.InputState? = null
    private var inputFor: String? = null
    private var primary: IslandActivity? = null
    private var secondary: IslandActivity? = null
    private var queueNext: IslandActivity? = null
    private var queuePrev: IslandActivity? = null
    private var sideQueueNext: IslandActivity? = null
    private var sideBubbleBelow = true
    private var sideBubbleAttached = false
    private var sideBubbleTouchAttached = false
    // Queue circles: scale + host width on one spring, so the pill recentres
    // gradually instead of jumping when a circle appears/disappears.
    private val bubbleSpring = SpringMotion(2, settlePos = 0.004f, settleVel = 0.05f) { v -> applyBubble(bubble, v) }
    private val leftBubbleSpring = SpringMotion(2, settlePos = 0.004f, settleVel = 0.05f) { v -> applyBubble(leftBubble, v) }
    private val sideBubbleSpring = SpringMotion(1, settlePos = 0.004f, settleVel = 0.05f) { v ->
        sideBubble.scaleX = v[0]; sideBubble.scaleY = v[0]
        sideBubble.alpha = ((v[0] - 0.55f) / 0.45f).coerceIn(0f, 1f)
        sideBubbleShadow.setStrength(sideBubble.alpha)
    }
    private var sideMorphOverride: Float? = null
    private var sideRetracting = false
    private var lastSideShownId: String? = null
    private val sideContentSpring = SpringMotion(1, settlePos = 2f, settleVel = 30f) { v ->
        sideMorphOverride = (v[0] / 1000f).coerceIn(0f, 1f); applySideProgress()
    }
    /** Landscape ongoing activity shown at the side camera (music, timer, call…). */
    private var sidePrimary: IslandActivity? = null
    private var sidePreferredId: String? = null
    private var sideStack: com.mahdiwafy.capsule.core.IslandStack<IslandActivity> = com.mahdiwafy.capsule.core.IslandStack(null, null, 0, emptyList())
    // ---- 1.4.5 customization preview in the real overlay ----
    private var previewMode: CustomizePreview.Mode? = null
    private var previewFocus: String? = null
    /** 1.4.8: Panel preview must never lock the settings UI (Wafy:
     *  choosing Panel left the panel up forever, menus unreachable).
     *  It shows briefly, then falls back to the compact sample;
     *  choosing Panel again (or re-entering Behaviour) shows it
     *  again, swipe-up/tap-outside dismisses it at once. */
    private var previewPanelShownAt = 0L
    private var previewPanelDismissed = false
    private val previewPanelTimeout = Runnable {
        if (previewMode == CustomizePreview.Mode.BEHAVIOUR) {
            previewPanelDismissed = true; lastSig = ""; refresh(force = true)
        }
    }
    private var previewSwapped = false
    private var previewPlainIdle = false
    /** Real peek currently owning the island over the preview. */
    private var previewSuspendedFor: String? = null
    /** Messages held so they cannot expire unseen behind the preview. */
    private val previewHeldIds = mutableSetOf<String>()
    private var previewSaved = false
    private var savedExpandedId: String? = null
    private var savedPreferredId: String? = null
    private var savedSidePreferredId: String? = null
    private val previewListener = { onCustomizePreviewChanged() }
    private val previewMain: IslandActivity by lazy {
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
    private val previewQueue: IslandActivity by lazy {
        IslandActivity(
            id = PREVIEW_QUEUE_ID, kind = Kind.MEDIA, packageName = ctx.packageName,
            title = "Song", text = "Artist",
            icon = ContextCompat.getDrawable(ctx, R.drawable.ic_play), tintIcon = true,
            accent = Colors.BLUE, compactText = "Song", isPlaying = true,
            contentHash = 146,
        )
    }
    private val previewSideQueue: IslandActivity by lazy {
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
    private val previewNotchQueue: IslandActivity by lazy {
        IslandActivity(
            id = PREVIEW_NOTCH_QUEUE_ID, kind = Kind.MESSAGE, packageName = ctx.packageName,
            title = "Discord", text = "Wafy: notch",
            accent = Colors.BLUE, compactText = "Discord", appLabel = "Discord",
            contentHash = 148,
        )
    }
    private fun isPreviewId(id: String?) = id == PREVIEW_ID || id == PREVIEW_QUEUE_ID ||
        id == PREVIEW_SIDE_QUEUE_ID || id == PREVIEW_NOTCH_QUEUE_ID
    private val previewActive get() = previewMode != null

    private fun onCustomizePreviewChanged() {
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
        if (newFocus != null && expandedId == PREVIEW_ID &&
            newMode != CustomizePreview.Mode.POPUP) expandedId = null
        val enteringBehaviour = newMode == CustomizePreview.Mode.BEHAVIOUR &&
            (modeChanged || newFocus == Prefs.VOLUME_SLIDER_STYLE)
        if (enteringBehaviour) {
            previewPanelDismissed = false
            previewPanelShownAt = System.currentTimeMillis()
            handler.removeCallbacks(previewPanelTimeout)
            handler.postDelayed(previewPanelTimeout, PREVIEW_PANEL_MS)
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
                    isPanel(it) || IslandRepository.get(it) != null }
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

    private var sideAttached = false
    private var sideTouchAttached = false
    private var sideCurH = 0
    private var sideCurW = 0
    private var sideAnimator: ValueAnimator? = null // reduced-motion path only
    private val sideSpring = SpringMotion(2) { v ->
        sideCurW = v[0].roundToInt().coerceAtLeast(1)
        sideCurH = v[1].roundToInt().coerceAtLeast(1)
        applySidePill(sideCurW, sideCurH)
        applySideProgress()
    }
    private var sideSig = ""
    private var sideTargetW = 0
    private var sideTargetH = 0
    private var sideOnEnd: (() -> Unit)? = null
    private val sideApplied = IntArray(4) { Int.MIN_VALUE }
    private val sideTouchApplied = IntArray(5) { Int.MIN_VALUE }
    private val sideBubbleApplied = IntArray(3) { Int.MIN_VALUE }
    private fun isNotification(a: IslandActivity) =
        a.kind == Kind.MESSAGE || a.kind == Kind.GENERIC || a.kind == Kind.SYSTEM
    /** All visible activities, how many are behind the badge, and what was running last refresh. */
    private var stack: com.mahdiwafy.capsule.core.IslandStack<IslandActivity> = com.mahdiwafy.capsule.core.IslandStack(null, null, 0, emptyList())
    private var previousIds: Set<String> = emptySet()
    private val tickers = mutableListOf<() -> Unit>()
    /** Side-island tickers (chrono text) live apart from the main
     *  surface's: render() clearing the main list must not kill the
     *  side chrono, and renderSide() no longer needs to rebind the
     *  whole side pill every refresh just to keep its clock alive
     *  (that rebind was a jiggle source, 1.4.7). */
    private val sideTickers = mutableListOf<() -> Unit>()
    private var bindingSide = false

    private val collapseRunnable = Runnable {
        collapseDeadlineUptime = 0L
        // Never auto-collapse a notification the user is touching or opened.
        if (input == null && touchHeldNotificationId == null &&
            !(expandedId != null && expandedId == userExpandedNotificationId)) collapse()
    }
    private val tickRunnable = object : Runnable {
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
                if (mode == Mode.EXPANDED && input == null) collapse()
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
                if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE && mode == Mode.EXPANDED && input == null) collapse()
                false
            }
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        // Landscape ongoing pill windows (kept 1x1/invisible in portrait).
        sideCol.addView(sideTop, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        sideCol.addView(sideGap, LinearLayout.LayoutParams(1, geo.camGap))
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
                sidePill.dispatchTouchEvent(copy); copy.recycle(); true
            } else { sideDetector.onTouchEvent(e); true }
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
        if (!attached) return
        geo = computeGeo(previewMode == CustomizePreview.Mode.LANDSCAPE)
        (compactGap.layoutParams as LinearLayout.LayoutParams).width = geo.camGap
        compactGap.requestLayout()
        (sideGap.layoutParams as LinearLayout.LayoutParams).height = geo.camGap
        sideGap.requestLayout()
        lastKey = ""; lastSig = ""; sideSig = ""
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
    private fun foregroundSuppressionApplies(a: IslandActivity): Boolean {
        if (!prefs.hideForegroundApp || a.kind == Kind.CALL || a.kind == Kind.SYSTEM) return false
        if (a.packageName == ctx.packageName || a.packageName != foregroundPkg) return false
        val pm = ctx.getSystemService(android.os.PowerManager::class.java)
        if (pm?.isInteractive == false) return false
        val km = ctx.getSystemService(android.app.KeyguardManager::class.java)
        if (km?.isKeyguardLocked == true) return false
        return true
    }

    // ------------------------------------------------------------------ geometry

    private fun statusBarHeight(): Int {
        val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        val h = if (id > 0) ctx.resources.getDimensionPixelSize(id) else 0
        return if (h in dp(16)..dp(64)) h else dp(28)
    }

    /**
     * Size everything from what the system reports, so the island adapts to the phone, its
     * camera hole and the "Display size" setting. OEM cutout rects are sanity-checked: HyperOS
     * often pads the cutout to the full status-bar height, which made the old pill a big block.
     */
    /** [forceLandscape]: 1.4.5 Landscape customization preview while
     *  the phone is portrait — real poni/side-pill geometry (flush top
     *  poni, side pill at the edge) on the portrait screen, so poni
     *  width/length can be judged without rotating the phone. */
    private fun computeGeo(forceLandscape: Boolean = false): Geo {
        val bounds = wm.maximumWindowMetrics.bounds
        val sw = bounds.width(); val sh = bounds.height()
        val sbH = statusBarHeight()
        val display = ctx.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        val cut = try {
            display?.cutout?.boundingRects
                ?.filter { it.top < sbH && it.width() in 1 until sw / 4 && it.height() in 1..sbH * 2 }
                ?.minByOrNull { abs(it.centerX() - sw / 2) }
        } catch (e: Exception) { null }

        // A punch hole is round: its real diameter is the smaller side of the (possibly padded) rect.
        val maxCam = (sbH * 0.6f).roundToInt()
        val camD = (cut?.let { minOf(it.width(), it.height()) }?.takeIf { it >= dp(5) } ?: (sbH * 0.5f).roundToInt())
            .coerceAtMost(maxCam)
        // Orientation from the actual window bounds, not the service context configuration:
        // the latter can lag/stay stale after rotation, which leaked the landscape
        // no-auto-expand rule into portrait (poni14/15 regression).
        val actualLandscape = if (sw != sh) sw > sh else ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val landscape = forceLandscape || actualLandscape
        // Landscape poni: centred on the top edge, ignoring the side camera entirely.
        val cx = if (landscape) sw / 2 else cut?.centerX() ?: (sw / 2)
        val camCy = if (cut != null && cut.height() <= cut.width() * 1.3f) cut.centerY() else (cut?.let { it.top + camD / 2 } ?: (sbH / 2))

        // Resting island = exactly the camera hole (black on black → invisible). Fine-tune with holeAdjust.
        val idle = (camD + prefs.holeAdjust).coerceAtLeast(dp(4))
        val baseH = (camD + dp(10)).coerceIn(dp(20), (sbH * 0.95f).roundToInt().coerceAtLeast(dp(20)))
        // The compact pill always goes around the camera hole: at least 1 dp of black on each side (issue #3).
        val compactH = (baseH * prefs.heightScale).roundToInt().coerceAtLeast(idle + dp(2))
        val compactW = (compactH * 2.6f).roundToInt().coerceAtLeast(camD + dp(14)) // 1.4.6: no Width % setting
        // The window's top is the compact pill's top; smaller shapes are centred on the camera inside it.
        val top = if (landscape) 0 else max(0, camCy - compactH / 2)
        IslandDebug.geometry = "statusBar=${sbH}px cutout=${cut?.toShortString() ?: "none"} cam=${camD}px idle=${idle}px compact=${compactW}x${compactH}px landscape=$landscape"
        // Pop-up width (Settings → Look → Pop-ups): narrow, standard (today's) or wide.
        // In landscape the poni card keeps a portrait-like width instead of spanning the long edge.
        // Landscape poni: wider and shorter beats tall — the long edge has room sideways,
        // while height is what covers the video/game underneath.
        // Margin formula: margin = top-edge distance to the expanded card's
        // top (compact top + user offset Y, clamped 8..28dp; pop-up width
        // setting scales the margin), expanded width = screenW - 2*margin,
        // so left = right = top margin. Landscape keeps its width cap (a
        // full-width card would be absurd there) with a 16dp top margin.
        val expandedMargin = if (landscape) dp(12)
            else MorphLogic.expandedMarginPx(top, dp(prefs.offsetY), prefs.popupWidth, dp(8), dp(28))
        val expandedW = if (landscape) when (prefs.popupWidth) { 0 -> dp(340); 2 -> dp(420); else -> dp(380) } // 1.3.6: was 470/560/640, mostly empty right side
            .coerceAtMost(sw - 2 * expandedMargin)
        else sw - 2 * expandedMargin
        binder.expandedScale = when {
            landscape && prefs.popupLargeText -> 1.02f
            landscape -> 0.92f // 1.3.6: narrower card, text back near portrait size
            prefs.popupLargeText -> 1.18f
            else -> 1f
        }
        // In landscape the punch-hole sits on a side edge: find its rect there so ongoing
        // activities can stay at the camera, exactly where portrait puts them.
        val sideCut = if (actualLandscape) try {
            display?.cutout?.boundingRects
                ?.filter { it.width() in 1 until sw / 4 && it.height() in 1 until sh / 2 }
                ?.minByOrNull { minOf(it.left, sw - it.right) }
        } catch (e: Exception) { null } else null
        val camSideLeft = sideCut?.let { it.centerX() < sw / 2 }
            ?: if (forceLandscape && !actualLandscape) true
            else (display?.rotation == android.view.Surface.ROTATION_270)
        // 1.4.0: geo always carries the real cutout centre + diameter
        // (portrait: top punch-hole; landscape: side punch-hole), so
        // the privacy dot and camera gap derive from the cutout bounds
        // automatically on every phone — no per-device dp offsets.
        val camCenterY = if (landscape) sideCut?.centerY() ?: (sh / 2) else camCy
        // Forced-landscape preview: the side camera sits mid-left edge;
        // the anchored dot then lands above the side pill's hole.
        val camCenterX = if (landscape) sideCut?.centerX() ?: if (camSideLeft) sbH / 2 else sw - sbH / 2 else cx
        val sideCamD = if (landscape)
            (sideCut?.let { minOf(it.width(), it.height()) }?.takeIf { it >= dp(5) } ?: camD)
                .coerceAtMost(maxCam)
        else camD
        return Geo(sw, sh, cx, top, idle, idle, camD + dp(10), expandedW, compactH, compactW, landscape,
            camSideLeft, camCenterY, sideCamD, camCenterX, expandedMargin)
    }

    // ------------------------------------------------------------------ state machine

    private fun isVisible(a: IslandActivity): Boolean {
        if (!prefs.kindEnabled(a.kind)) return false
        // A ringing call always shows, even if an earlier call from the same person was
        // dismissed (same id + hash would otherwise suppress it forever).
        if (IslandRepository.isDismissed(a) && !(a.kind == Kind.CALL && a.incoming)) return false
        if (foregroundSuppressionApplies(a)) return false
        return true
    }

    private fun hiddenByEnvironment(): Boolean {
        // Calls are never hidden by the environment rules: with heads-up banners off,
        // the island is the only place a ringing/ongoing call can be seen or answered.
        if (IslandRepository.activities.value.values.any { it.kind == Kind.CALL && isVisible(it) }) {
            IslandDebug.hiddenReason = "-"; return false
        }
        val landscape = geo.landscape
        if (landscape && prefs.hideLandscape) { IslandDebug.hiddenReason = "landscape"; return true }
        if (statusBarHidden && prefs.hideFullscreen && expandedId == null) {
            // Still show calls even in full screen.
            val hide = IslandRepository.activities.value.values.none { it.kind == Kind.CALL && isVisible(it) }
            IslandDebug.hiddenReason = if (hide) "full-screen app" else "-"
            return hide
        }
        IslandDebug.hiddenReason = "-"
        return false
    }

    /** Recompute geometry if the display rotated since geo was cached. geo is only
     *  recomputed on attach/settings/config-change, and a missed or lagging config
     *  change left geo.landscape=true in portrait, suppressing portrait auto-expand. */
    private fun syncOrientation(): Boolean {
        val b = wm.maximumWindowMetrics.bounds
        // 1.4.5: Landscape preview forces landscape geometry on a
        // portrait screen; only a real size change recomputes it.
        val forceLandscape = previewMode == CustomizePreview.Mode.LANDSCAPE
        if (!com.mahdiwafy.capsule.core.OrientationResyncLogic.needsRecompute(
                geo.screenW, geo.screenH, geo.landscape,
                b.width(), b.height(), forceLandscape)) return false
        geo = computeGeo(forceLandscape)
        (compactGap.layoutParams as? LinearLayout.LayoutParams)?.width = geo.camGap
        compactGap.requestLayout()
        (sideGap.layoutParams as? LinearLayout.LayoutParams)?.height = geo.camGap
        sideGap.requestLayout()
        lastKey = ""; lastSig = ""; sideSig = ""
        return true
    }

    /** 1.4.12: leaving the Landscape customization page stuck
     *  landscape geometry in portrait (side island left, notch in
     *  the corner, dot alone). The exit stops the preview and
     *  requests portrait while the display is still landscape, and
     *  the config-change recompute can read lagging landscape
     *  bounds; after that no refresh arrives (a call timer ticks
     *  by itself), so stale geometry stayed until app restart.
     *  Re-check on a short delayed schedule; each check recomputes
     *  and re-renders only if the bounds actually moved. */
    private val orientationResyncs = mutableListOf<Runnable>()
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

    fun refresh(force: Boolean = false) {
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
            val takeover = visible.any { it.id !in previousIds && it.id != shownPrimaryId &&
                ((it.kind == Kind.CALL && it.incoming) || (it.peek && it.kind == Kind.MESSAGE) ||
                    (shown != null && com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(it.kind, it.incoming, it.priority) > com.mahdiwafy.capsule.core.CallPeekLogic.effectivePriority(shown.kind, shown.incoming, shown.priority))) }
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
            } else if (preferredId == null || visible.none { it.id == preferredId }) {
                // Active call is the resting primary; a peek or a user swap
                // to a notification is not forced back on every refresh.
                preferredId = call.id
            }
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
        if (expandedId == STACK_ID && stack.count < 2) expandedId = null
        if (expandedId == SIDE_STACK_ID && sideStack.count < 2) expandedId = null

        // A sticky peek (incoming call) closes as soon as it is no longer a peek (answered / ended).
        stickyPeekId?.let { id ->
            val a = visible.firstOrNull { it.id == id }
            if (a == null || !a.incoming) {
                stickyPeekId = null; callShrunkId = null
                if (expandedId == id) expandedId = null
            }
        }
        val exp = expandedId
        val expActivity = if (exp != null && !isPanel(exp)) visible.firstOrNull { it.id == exp } else null
        if (exp != null && !isPanel(exp) && expActivity == null && exp != PREVIEW_ID) expandedId = null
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
                return
            }
        }

        // Landscape poni: a peek expands from the top edge, then shrinks back to a small
        // compact notch that stays while the notification/activity is still active, so it
        // can be tapped open again. Only the idle pill stays hidden in landscape.
        val target = when {
            hiddenByEnvironment() -> Mode.HIDDEN
            geo.landscape && expandedId == VOLUME_ID -> Mode.HIDDEN
            isPanel(expandedId) -> Mode.EXPANDED
            expActivity != null -> Mode.EXPANDED
            primary != null -> Mode.COMPACT
            geo.landscape -> Mode.HIDDEN
            prefs.showIdle || prefs.calibrate -> Mode.IDLE
            else -> Mode.HIDDEN
        }
        render(target, if (target == Mode.EXPANDED) expActivity else primary)
        renderSide()
    }

    /** Point the island at the preview sample; returns render target. */
    private fun applyPreviewState(pm: CustomizePreview.Mode): Pair<Mode, IslandActivity?> {
        val rawForm = CustomizePreviewLogic.form(
            pm, previewFocus, prefs.volumeSliderStyle)
        // Panel preview is transient (1.4.8): after its brief show,
        // or once dismissed, the sample rests compact so the
        // settings controls above stay reachable.
        val form = if (rawForm == CustomizePreviewLogic.Form.PANEL &&
            (previewPanelDismissed ||
                System.currentTimeMillis() - previewPanelShownAt > PREVIEW_PANEL_MS))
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
                Mode.IDLE to null
            }
            CustomizePreviewLogic.Form.EXPANDED -> {
                expandedId = PREVIEW_ID
                primary = main; secondary = queue
                stack = com.mahdiwafy.capsule.core.IslandStack(
                    main, queue, 0, listOf(main, queue))
                shownPrimaryId = main.id
                Mode.EXPANDED to main
            }
            CustomizePreviewLogic.Form.VOLUME -> {
                expandedId = VOLUME_ID
                primary = main; secondary = queue
                stack = com.mahdiwafy.capsule.core.IslandStack(
                    main, queue, 0, listOf(main, queue))
                shownPrimaryId = main.id
                // Real landscape volume lives in the side pill; the
                // poni stays hidden (renderSide draws the sliders).
                if (geo.landscape) Mode.HIDDEN to null else Mode.EXPANDED to main
            }
            CustomizePreviewLogic.Form.PANEL -> {
                expandedId = TOOLS_ID
                primary = main; secondary = queue
                stack = com.mahdiwafy.capsule.core.IslandStack(
                    main, queue, 0, listOf(main, queue))
                shownPrimaryId = main.id
                Mode.EXPANDED to main
            }
            CustomizePreviewLogic.Form.COMPACT -> {
                // User tapped the sample open: stay expanded until the
                // collapse timer / a slider drag returns it to compact.
                val userExpanded = expandedId == PREVIEW_ID
                if (!userExpanded && isPanel(expandedId)) expandedId = null
                primary = main; secondary = queue
                stack = com.mahdiwafy.capsule.core.IslandStack(
                    main, queue, 0, listOf(main, queue))
                shownPrimaryId = main.id
                if (userExpanded) Mode.EXPANDED to main else Mode.COMPACT to main
            }
        }
    }

    private fun bubbleShownValues(): FloatArray {
        bubbleShown[1] = bubbleW.toFloat(); return bubbleShown
    }
    private val bubbleShown = floatArrayOf(1f, 0f)

    private fun applyBubble(host: FrameLayout, v: FloatArray) {
        host.scaleX = v[0]; host.scaleY = v[0]
        host.alpha = if (mode == Mode.EXPANDED) 0f
            else ((v[0] - 0.55f) / 0.45f).coerceIn(0f, 1f) // 1.4.2 behind expanded pill
        (if (host === bubble) bubbleShadow else leftBubbleShadow).setStrength(host.alpha)
        // 1.4.0: NO pill compensation translation. The pill is centred
        // in the root FrameLayout by gravity and circles are placed by
        // translation beside it (applyBubblePositions); the old
        // compensation (for a LinearLayout group that already reserved
        // both hosts symmetrically) double-counted and left the pill
        // shifted ~bubbleW/2 right whenever one side had no circle —
        // the expanded card menceng kanan, compact text sliding behind
        // the camera. pillWrap.translationX stays 0 forever.
        if (pillWrap.translationX != 0f) pillWrap.translationX = 0f
        applyBubblePositions()
    }

    /**
     * Place both queue-circle hosts beside the pill's CURRENT visual
     * width, clamped on screen. Translation only — called from the
     * bubble springs and from applyPill (morph frames), never layout.
     * The island centre never moves: circles follow the pill, not the
     * other way round.
     */
    private fun applyBubblePositions() {
        if (!::geo.isInitialized || bubbleW <= 0) return
        val size = (bubbleW - dp(6)).coerceAtLeast(1)
        val centre = geo.cx + if (geo.landscape) 0 else dp(prefs.offsetX)
        val maxOffset = minOf(centre, geo.screenW - centre) - dp(4) - size / 2
        // 1.4.2: expanded -> circles stack BEHIND the pill (fully
        // inside its width, invisible), never shifted out to the corner.
        val offset = if (mode == Mode.EXPANDED)
            MorphLogic.expandedCircleOffsetPx(curW.coerceAtLeast(1), size)
        else MorphLogic.circleCenterOffsetPx(curW.coerceAtLeast(1), size, dp(6), maxOffset)
        // Host is bubbleW wide (circle + 6dp gap on the pill side);
        // host centre sits bubbleW/2 - size/2 = 3dp beyond the circle
        // centre toward the pill... circle is flush with the host's
        // inner edge, so host centre = circle centre ∓ 3dp.
        val hostOffset = offset + dp(3)
        leftBubble.translationX = -hostOffset.toFloat()
        bubble.translationX = hostOffset.toFloat()
        // Call-circle touch target follows the left circle exactly.
        callCircleLeftPx = centre - offset - size / 2
        if (callLeftActive) updateCallLeftTouch()
    }

    /** The small vertical pill at the landscape side camera, for the ongoing activity. */
    private fun renderSide() {
        if (!sideAttached) return
        // 1.3.8: landscape Dynamic Island volume lives IN the side pill
        // at the camera (vertical sliders), not a poni card over it.
        if (geo.landscape && expandedId == VOLUME_ID) {
            val call = callActive()
            val sig = "volume|$call|${geo.camSideLeft}"
            if (sig == sideSig) return
            sideSig = sig
            sideWrap.visibility = View.VISIBLE
            sideCol.isVisible = false; sideGhost.isVisible = false; sideBadge.isVisible = false
            sideQueueNext = null; bindSideBubble()
            val box = sideVolumeBox(call)
            if (box.parent !== sidePill) {
                box.detachFromParent()
                sidePill.addView(box, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
            }
            box.isVisible = true
            sideVolumeController().let { it.refreshFromSystem() }
            if (call) sideCallVolumeController().refreshFromSystem()
            // Fill follows hardware buttons by redraw only — never a
            // re-render/morph of the side pill (1.4.8 jiggle).
            sideTickers.clear()
            sideTickers += { sideVolumeController().syncFromSystem() }
            if (call) sideTickers += { sideCallVolumeController().syncFromSystem() }
            startTicking()
            sideBg.setColor(Color.BLACK)
            sideBg.setStroke(if (prefs.hairlineOutline) dp(1f) else 0,
                if (prefs.hairlineOutline) 0x33FFFFFF else Color.TRANSPARENT)
            val w = if (call) dp(102) else dp(54)
            val h = minOf(dp(196), geo.screenH - dp(16))
            lockSide(w, h); animateSide(w, h)
            return
        }
        sideVolumeBox?.isVisible = false
        sideCol.isVisible = true
        // 1.4.8 island group: while the island primary is expanded
        // in the notch, the next ongoing item takes the island spot
        // (its own group keeps working); it returns on collapse.
        val a = sidePrimary?.takeIf { expandedId != it.id }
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
            "|" + privacySide + "|" + IslandRepository.cameraInUse.value else "hidden"
        // 1.4.7 jiggle fix: an unchanged signature returns here even
        // for chrono activities. Before, chronoBase != 0 bypassed
        // this check, so EVERY refresh (media/progress/reconcile
        // re-posts) rebound the side pill and re-ran animateSide,
        // resizing its window/box and resetting its morph progress
        // — the island visibly adjusted/shifted over and over. The
        // chrono text itself stays current via sideTickers.
        if (sig == sideSig) return
        sideSig = sig
        if (!show || a == null) {
            sideTickers.clear()
            sidePrivacyDot.isVisible = false
            sideQueueNext = null; bindSideBubble()
            lastSideShownId = null
            if (!reducedMotion() && sideWrap.visibility == View.VISIBLE && sideCurH > geo.camD + dp(16)) {
                // Shrink back into the camera hole with the content fading on
                // the same spring, instead of vanishing mid-size.
                sideRetracting = true
                sideContentSpring.cancel(); sideMorphOverride = null
                animateSide(sideCurW, geo.camD + dp(8)) {
                    if (sidePrimary == null || !geo.landscape || expandedId == sidePrimary?.id) {
                        sideWrap.visibility = View.INVISIBLE
                        sideCurH = 0; sideCurW = 0; setSideWindow(1, 1)
                    }
                    sideRetracting = false; finishSideFade()
                }
                applySideProgress()
            } else {
                sideAnimator?.cancel(); sideSpring.cancel(zeroVelocity = true)
                sideRetracting = false; finishSideFade()
                sideWrap.visibility = View.INVISIBLE
                sideCurH = 0; sideCurW = 0
                setSideWindow(1, 1)
            }
            return
        }
        sideRetracting = false
        // Same-size swap (queue switch): snapshot before rebinding in place.
        if (lastSideShownId != null && lastSideShownId != a.id &&
            sideWrap.visibility == View.VISIBLE && sideCol.width > 0) captureSideGhost()
        lastSideShownId = a.id
        sideWrap.visibility = View.VISIBLE
        sidePill.contentDescription = "${a.title}. ${a.text ?: ""}" +
            if (sideQueueNext != null) ". Swipe toward the small circle to switch" else ""
        sideBadge.isVisible = false // queue circle replaces the +N badge
        // Single privacy dot, at the camera: side pill wins over poni.
        sidePrivacyDot.background = circle(com.mahdiwafy.capsule.core.PrivacyDotLogic.color(IslandRepository.cameraInUse.value))
        sidePrivacyDot.translationY = com.mahdiwafy.capsule.core.PrivacyDotLogic.sideOffsetYPx(
            geo.camD, dp(prefs.privacyDotSizeDp),
            dp(com.mahdiwafy.capsule.core.PrivacyDotLogic.GAP_DP))
        sidePrivacyDot.alpha = 1f
        sidePrivacyDot.isVisible = false // 1.3.8 anchored dot window
        // Second ongoing activity: small circle beyond one end of the pill.
        // During a call nothing queues beside it (call is priority number one).
        sideQueueNext = sideStack.all.firstOrNull {
            it.id != a.id && it.id != expandedId &&
            com.mahdiwafy.capsule.core.CallPeekLogic.inIslandQueue(it.kind, it.incoming) }
        bindSideBubble()
        (sideGap.layoutParams as LinearLayout.LayoutParams).height = geo.camD + dp(6)
        sideTickers.clear()
        bindingSide = true
        try {
            binder.bindCompact(a, sideTop, sideBottom, (geo.compactH * 0.70f).roundToInt())
        } finally { bindingSide = false }
        // Centre both ends in the narrow pill; rotate text/equaliser to read along it.
        for (host in listOf(sideTop, sideBottom)) {
            val child = host.getChildAt(0) ?: continue
            (child.layoutParams as? FrameLayout.LayoutParams)?.gravity = Gravity.CENTER
            if (host === sideBottom) child.rotation = if (geo.camSideLeft) -90f else 90f
        }
        sideBg.setColor(Color.BLACK)
        sideBg.setStroke(if (prefs.hairlineOutline) dp(1f) else 0,
            if (prefs.hairlineOutline) 0x33FFFFFF else Color.TRANSPARENT)
        val w = dp(prefs.sidePillDp) // 1.4.7 absolute dp, not percent
        // A real Capsule pill, rotated: fully rounded on every corner and
        // floating around the camera hole — not a notch flush with the side edge.
        // (The top-edge poni stays flush; that one is only for notifications.)
        // 1.3.4: length is only what the camera + content need. The hole
        // sits in the middle (gap = camD + 6dp), icon in the slot above
        // it, timer/text in the slot below; the old fixed 140/180/160dp
        // (poni21) left long empty ends around a small icon and timer.
        val contentEach = (when (a.kind) {
            Kind.MEDIA, Kind.PROGRESS -> dp(24) // icon + equaliser/ring
            Kind.TIMER, Kind.CALL -> dp(38) // rotated chrono text
            Kind.NAVIGATION, Kind.LIVE -> dp(42) // rotated short text
            else -> dp(30)
        } * prefs.sidePillDp / Prefs.SIDE_PILL_DEFAULT_DP.toFloat()).roundToInt()
        val h = MorphLogic.sidePillHeightPx(geo.camD, dp(6), contentEach)
            .coerceAtMost(geo.screenH - dp(16))
        lockSide(w, h)
        animateSide(w, h)
        if (tickers.isNotEmpty() || sideTickers.isNotEmpty()) startTicking() else stopTicking()
    }

    private fun lockSide(w: Int, h: Int) {
        val lp = sideCol.layoutParams as FrameLayout.LayoutParams
        if (lp.width != w || lp.height != h) { lp.width = w; lp.height = h; sideCol.layoutParams = lp }
        sideCol.pivotX = w / 2f; sideCol.pivotY = h / 2f
    }

    private fun animateSide(w: Int, h: Int, onEnd: (() -> Unit)? = null) {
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
        sideTargetW = w; sideTargetH = h; sideOnEnd = onEnd
        if (sideCurH <= 0) lastSideT = 0f
        sideFromH = if (sideCurH > 0) sideCurH else geo.camD + dp(8); sideToH = h
        if (reducedMotion()) {
            sideSpring.cancel(zeroVelocity = true)
            sideAnimator?.cancel()
            val from = if (sideCurH > 0) sideCurH else geo.camD + dp(8)
            if (from == h) { sideCurH = h; sideCurW = w; setSideWindow(w, h); if (!sideRetracting) finishSideFade(); sideOnEnd?.invoke(); sideOnEnd = null; return }
            setSideWindow(w + dp(24), max(from, h) + dp(24))
            sideAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = (300 / prefs.animSpeed).roundToInt().toLong()
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener {
                    val t = it.animatedValue as Float
                    sideCurH = (from + (h - from) * t).roundToInt().coerceAtLeast(1)
                    sideCurW = w
                    applySidePill(w, sideCurH)
                    applySideProgress()
                }
                doOnEnd { sideCurH = h; setSideWindow(w, h); sideOnEnd?.invoke(); sideOnEnd = null }
                start()
            }
            return
        }
        sideAnimator?.cancel()
        if (!sideSpring.running && sideCurH <= 0) {
            // Grow out of the camera hole, like the portrait island.
            sideCurW = w; sideCurH = geo.camD + dp(8)
            sideSpring.snap(sideCurW.toFloat(), sideCurH.toFloat())
        }
        if (!sideSpring.running && sideCurW == w && sideCurH == h) {
            setSideWindow(w, h)
            if (sideGhost.isVisible && !sideRetracting) {
                // Same-size swap: crossfade on a spring with the morph's physics.
                if (!sideContentSpring.running) sideContentSpring.snap(0f)
                else if (sideContentSpring.values[0] > 350f) sideContentSpring.snap(350f)
                sideMorphOverride = sideContentSpring.values[0] / 1000f
                applySideProgress()
                sideContentSpring.animateTo(1000f, response = 0.42f, dampingRatio = 0.82f,
                    speed = prefs.animSpeed) { finishSideFade(); sideOnEnd?.invoke(); sideOnEnd = null }
            } else {
                sideCol.alpha = 1f; sideCol.scaleX = 1f; sideCol.scaleY = 1f
                sideOnEnd?.invoke(); sideOnEnd = null
            }
            return
        }
        val expanding = h >= sideCurH
        sideContentSpring.cancel(); sideMorphOverride = null
        setSideWindow(max(sideCurW, w) + dp(24), max(sideCurH, h) + dp(36))
        sideSpring.animateTo(
            w.toFloat(), h.toFloat(),
            response = if (expanding) 0.40f else 0.36f,
            dampingRatio = if (expanding) 0.82f else 0.88f,
            speed = prefs.animSpeed,
        ) {
            setSideWindow(w, h)
            if (!sideRetracting) finishSideFade(); sideOnEnd?.invoke(); sideOnEnd = null
        }
    }

    /** Per-frame side-pill morph step: clip + background rect only. */
    private fun applySidePill(w: Int, h: Int) {
        if (sideBoxW <= 0) { sideBoxW = w; sideBoxH = h }
        val left = (sideBoxW - w) / 2
        val top = (sideBoxH - h) / 2
        sideMorphRect.set(left, top, left + w, top + h)
        sidePill.clipBounds = sideMorphRect
        sideBg.setMorph(sideMorphRect, w / 2f, squareTop = false)
        sidePill.invalidateOutline()
        sidePill.invalidate()
    }

    /** Lay out + size the side windows ONCE per morph (box = target +
     *  slack, centred on the camera); frames only clip via applySidePill.
     *  At settle animateSide calls this again with the exact target. */
    private fun setSideWindow(w: Int, h: Int) {
        if (!sideAttached) return
        sideBoxW = w; sideBoxH = h
        val x = if (geo.camSideLeft) max(dp(6), geo.camCenterX - w / 2)
            else minOf(geo.screenW - w - dp(6), geo.camCenterX - w / 2).coerceAtLeast(0)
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
        applySidePill(sideCurW.coerceAtLeast(1), sideCurH.coerceAtLeast(1))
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

    private fun bindSideBubble() {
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
        val size = dp(prefs.sidePillDp) // circle follows side pill (1.4.6)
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

    private fun positionSideBubble() {
        if (!sideBubbleAttached || sideQueueNext == null) return
        val size = dp(prefs.sidePillDp) // circle follows side pill (1.4.6)
        sideBubbleBelow = geo.camCenterY < geo.screenH / 2
        val bx = (geo.camCenterX - size / 2).coerceIn(0, max(0, geo.screenW - size))
        val morphBottom = geo.camCenterY + sideCurH / 2
        val morphTop = geo.camCenterY - sideCurH / 2
        val by = if (sideBubbleBelow) morphBottom + dp(8) else morphTop - size - dp(8)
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

    /** Swap the side pill with its queue circle (tap circle / swipe toward it). */
    private fun swapSideTo(a: IslandActivity) {
        if (isPreviewId(a.id)) { haptic(Haptics.Moment.SWAP); return }
        sidePreferredId = a.id; haptic(Haptics.Moment.SWAP); refresh() // island queue only; notch choice untouched
    }

    private val sideGestures = object : GestureDetector.SimpleOnGestureListener() {
        private var sideSwipeFired = false
        override fun onDown(e: MotionEvent): Boolean { sideSwipeFired = false; thresholdHaptics.reset(); return true }
        // Distance-based, like the poni: a slow outward swipe must dismiss the pill too
        // (fling-only made an ongoing call feel impossible to get rid of by hand).
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (sideSwipeFired || e1 == null) return true
            val a = sidePrimary ?: return true
            val dx = e2.x - e1.x; val dy = e2.y - e1.y
            thresholdHaptic("side", maxOf(abs(dx) / dp(36), abs(dy) / dp(40)) * dp(36), dp(36) * 0.72f)
            when {
                abs(dy) > dp(40) && abs(dy) > abs(dx) * 1.2f && sideQueueNext != null -> {
                    // Swipe along the pill toward the small circle: the two swap places.
                    sideSwipeFired = true; swapSideTo(sideQueueNext!!)
                }
                abs(dx) > dp(36) && abs(dx) > abs(dy) -> {
                    sideSwipeFired = true
                    val inward = if (geo.camSideLeft) dx > 0 else dx < 0
                    if (inward) expand(a.id) else if (a.kind != Kind.CALL) { IslandRepository.dismiss(a.id, a.contentHash); haptic(Haptics.Moment.DISMISS); refresh() }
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
            // Swipe inwards from the camera edge expands; outwards dismisses.
            val inward = if (geo.camSideLeft) velocityX > 600 else velocityX < -600
            if (inward) expand(a.id)
            else if (a.kind != Kind.CALL) { IslandRepository.dismiss(a.id, a.contentHash); haptic(Haptics.Moment.DISMISS); refresh() }
            return true
        }
    }


    /** Measure compact label text at the binder's size/weight (13sp
     *  bold; chrono 14sp) so pill width follows real text, not length
     *  guesses — the automatic-geometry rule (1.4.0). */
    private val compactPaint = android.graphics.Paint().apply {
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        isAntiAlias = true
    }
    private fun measureCompactText(text: CharSequence, sp: Float): Int {
        compactPaint.textSize = android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_SP, sp, ctx.resources.displayMetrics)
        return kotlin.math.ceil(compactPaint.measureText(text.toString())).toInt()
    }

    private fun render(target: Mode, a: IslandActivity?) {
        val privacyNow = previewActive ||
            (prefs.fPrivacyDots && (IslandRepository.cameraInUse.value || IslandRepository.micInUse.value))
        // Queue circles around the displayed activity: next on the right, previous on
        // the left. A ringing call never has a queue beside it; an active
        // call does (1.3.4) so waiting notifications stay visible/tappable,
        // and the call itself circles beside a notification shown over it.
        val queue = when {
            a == null || isPanel(expandedId) -> emptyList()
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
        val callLeft = a != null && !isPanel(expandedId) &&
            com.mahdiwafy.capsule.core.CallPeekLogic.callSlidesLeft(
                a.kind, activeCall != null, geo.landscape) &&
            a.id != activeCall?.id
        if (callLeft) {
            queuePrev = activeCall
            queueNext = queue.firstOrNull { it.id != a!!.id && it.id != activeCall!!.id }
        }
        val sig = listOf(target, geo.landscape, expandedId, inputFor, sigOf(a), sigOf(queueNext), sigOf(queuePrev), privacyNow, IslandRepository.cameraInUse.value,
            previewMode, previewFocus, previewSwapped,
            if (target == Mode.EXPANDED && expandedId == TOOLS_ID)
                panelInfoAt else 0).joinToString("|")
        if (sig == lastSig && target != Mode.HIDDEN) return
        lastSig = sig
        val key = "$target:${a?.id}:$expandedId:$inputFor"
        val swap = key != lastKey
        lastKey = key
        val prevMode = mode
        mode = target
        // Halo only while an activity (or the info pill) is showing; the
        // plain idle camera dot and hidden get none.
        shadowTo = when (target) {
            Mode.COMPACT, Mode.EXPANDED -> 1f
            Mode.IDLE -> if (!previewPlainIdle && prefs.idleStyle == com.mahdiwafy.capsule.core.IdleInfo.Style.INFO && !prefs.calibrate) 1f else 0f
            Mode.HIDDEN -> 0f
        }
        IslandDebug.mode = "$target ${a?.kind ?: ""} ${a?.title ?: ""}".trim()
        tickers.clear()
        val g = geo
        val privacyAll = previewActive || com.mahdiwafy.capsule.core.PrivacyDotLogic.visible(
            prefs.fPrivacyDots, IslandRepository.cameraInUse.value, IslandRepository.micInUse.value)
        // Single dot (1.3.7): in landscape it lives on the side pill at
        // the camera while that shows; the poni dot is only for when no
        // side pill is up. Portrait: always left of the punch-hole,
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
            target == Mode.EXPANDED ->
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
            Mode.EXPANDED -> expandedHost
            Mode.COMPACT, Mode.IDLE -> compactRow
            Mode.HIDDEN -> null
        }
        // Same-mode swap (queue switch, peek takeover, plugin card
        // replacing another): the host is rebound in place, so snapshot what is
        // showing NOW, before the when() below replaces it, and crossfade that.
        val incomingHost = if (target == Mode.EXPANDED) expandedHost else compactRow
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
            swap && prevMode == target && target == Mode.COMPACT -> captureGhost(compactRow)
            swap && prevMode == target && target == Mode.EXPANDED -> captureGhost(expandedHost)
            else -> null
        }
        if (target == Mode.HIDDEN) {
            // Hidden renders repeat on every refresh; don't let one kill a
            // retract that is still shrinking/fading out.
            if (prevMode == Mode.HIDDEN && retracting && root.visibility == View.VISIBLE) return
            setBubbles(null, null)
            setTouchable(false)
            stopTicking()
            val out = when (prevMode) {
                Mode.EXPANDED -> expandedHost
                Mode.COMPACT, Mode.IDLE -> compactRow
                Mode.HIDDEN -> null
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
                    if (mode == Mode.HIDDEN) {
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
            Mode.IDLE -> if (!previewPlainIdle && prefs.idleStyle == com.mahdiwafy.capsule.core.IdleInfo.Style.INFO && !prefs.calibrate) {
                // Info pill (2.4): one item left and one right of the camera, kept current every second.
                expandedHost.isVisible = morphOutHost === expandedHost || (!swap && morphOut === expandedHost)
                compactRow.isVisible = true
                privacyDot.isVisible = false // 1.3.8 anchored dot window
                setBubbles(null, null)
                compactLeft.setPadding((g.compactH * 0.32f).roundToInt(), 0, 0, 0)
                compactRight.setPadding(0, 0, (g.compactH * 0.32f).roundToInt(), 0)
                idleKey = ""
                bindInfoPill()
                tickers += { bindInfoPill() }
                applyLook(null)
                val extra = (g.compactH * 3.4f).roundToInt()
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
            Mode.COMPACT -> {
                val act = a!!
                expandedHost.isVisible = morphOutHost === expandedHost || (!swap && morphOut === expandedHost)
                compactRow.isVisible = true
                privacyDot.isVisible = false // 1.3.8 anchored dot window
                // Symmetric end padding: the Answer pill on the right sits as
                // close to its edge as the avatar does on the left.
                val sidePad = if (g.landscape) dp(14) else (g.compactH * 0.18f).roundToInt()
                compactLeft.setPadding(sidePad, 0, 0, 0)
                compactRight.setPadding(0, 0, sidePad, 0)
                binder.bindCompact(act, compactLeft, compactRight, (g.compactH * if (g.landscape) 0.62f else 0.74f).roundToInt())
                applyLook(act)
                // Queue circles beside the poni/pill: swipe or tap one to swap.
                setBubbles(queueNext, queuePrev)
                // 1.4.0: measure the actual trailing/leading content so
                // the portrait pill can grow SYMMETRICALLY around the
                // camera until the text fits its slot (or ellipsizes at
                // the camera-gap edge) — never behind the punch-hole.
                val avatarPx = (g.compactH * 0.74f).roundToInt()
                val hidden = hideContent(act)
                val leftNeed: Int; val rightNeed: Int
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
                } else {
                    leftNeed = sidePad + avatarPx
                    val trailingW = when {
                        act.kind == Kind.MEDIA -> (avatarPx * 0.85f).roundToInt()
                        act.kind == Kind.PROGRESS -> (avatarPx * 0.8f).roundToInt()
                        act.chronoBase > 0 -> measureCompactText(
                            com.mahdiwafy.capsule.core.chronoText(act), 14f)
                        else -> minOf(measureCompactText(
                            if (hidden) (act.appLabel ?: "Message")
                            else (act.compactText ?: act.title), 13f), dp(120))
                    }
                    rightNeed = sidePad + trailingW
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
                    val cap = if (act.kind == Kind.CALL && act.incoming) dp(340) else dp(300)
                    // Notch stays centred; circles clamp beside it, and
                    // the width cap leaves room for them when present.
                    // 1.4.6: the notch has its own width/length settings
                    // and design floor/cap — pill min/max (now at most
                    // 200dp) no longer squeeze it, so a ringing call's
                    // Answer pill and notification text keep their room.
                    // Only the Size-page preview in landscape shows the
                    // exact pill minimum/maximum on the notch sample.
                    val notchCap = minOf(cap,
                        g.screenW - dp(24) - bubbleW * 2).coerceAtLeast(dp(160))
                    val exactNotchW = if (isPreviewId(act.id))
                        CustomizePreviewLogic.exactWidthPx(previewFocus,
                            dp(prefs.pillMinWidthDp), dp(prefs.pillMaxWidthDp))
                    else null
                    // 1.4.7: absolute dp width — fixed while showing,
                    // so periodic content updates cannot resize (and
                    // jiggle) the notch; text ellipsizes inside it.
                    val w = exactNotchW ?: MorphLogic.notchWidthPx(
                        dp(prefs.notchWidthDp), leftNeed + rightNeed + dp(16),
                        notchCap, act.kind == Kind.CALL && act.incoming)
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
                    val w = exactW ?: MorphLogic.clampPillWidthPx(
                        MorphLogic.quantizePx(MorphLogic.compactWidthPx(
                            leftNeed, rightNeed, g.camGap, minOf(minW, maxW), maxW), dp(4)),
                        minOf(minW, maxW), maxW)
                    lockHost(compactRow, w, g.compactH)
                    animateTo(w, g.compactH, pillRadius(g.compactH))
                }
                if (swap) fadeIn(compactRow, morphOutHost)
            }
            Mode.EXPANDED -> {
                compactRow.isVisible = morphOutHost === compactRow || (!swap && morphOut === compactRow)
                privacyDot.isVisible = false // 1.3.8 anchored dot window
                setBubbles(null, if (callLeft) queuePrev else null)
                expandedHost.isVisible = true
                val topPad = if (g.landscape) dp(12) else g.compactH - dp(4)
                if (expandedId == VOLUME_ID) {
                    // Volume card (1.3.5): the island morphs DOWN into a
                    // slim rounded-rect card below the punch-hole camera
                    // (see expandedTopOffset) — expanding around the hole
                    // let the camera slice through the fill. Thin slider
                    // rows (icon + 6dp track + percent), not stacked
                    // capsule pills: one row 264x44dp, two rows in a call
                    // 264x76dp (was a 260x104dp oval, radius = half the
                    // height). No separate overlay window.
                    // Dynamic Island style follows the island's
                    // orientation (1.3.4): portrait horizontal pill
                    // below the camera; landscape vertical pill(s)
                    // hanging from the poni, matching the vertical
                    // side island. Two sliders in a call: media
                    // (speaker) + in-call (phone), relative-sliding.
                    val callActive = callActive()
                    val box: View
                    val ew: Int
                    val eh: Int
                    if (g.landscape) {
                        // 1.3.6: the poni itself grows into the volume
                        // island — one flush-top shape hanging from the
                        // top edge, horizontal thin rows inside it. The
                        // old 48x176dp vertical card floating top-centre
                        // was a separate card, not the island.
                        box = horizontalVolumeBox(callActive, topPadPx = dp(6))
                        horizontalVolumeController().let { c ->
                            c.refreshFromSystem(); addTicker { c.syncFromSystem() } }
                        if (callActive) horizontalCallVolumeController().let { c ->
                            c.refreshFromSystem(); addTicker { c.syncFromSystem() } }
                        ew = minOf(dp(320), g.screenW - dp(24))
                        eh = if (callActive) dp(76) else dp(44)
                    } else {
                        // 1.3.6: the island grows downward around the
                        // camera — camera strip on top, slider row(s)
                        // below it, one continuous black shape. No drop
                        // below the hole leaving a detached card.
                        val camStrip = g.compactH - dp(4)
                        box = horizontalVolumeBox(callActive, topPadPx = camStrip)
                        horizontalVolumeController().let { c ->
                            c.refreshFromSystem(); addTicker { c.syncFromSystem() } }
                        if (callActive) horizontalCallVolumeController().let { c ->
                            c.refreshFromSystem(); addTicker { c.syncFromSystem() } }
                        ew = minOf(dp(264), g.screenW - dp(24))
                        eh = camStrip + if (callActive) dp(70) else dp(38)
                    }
                    if (expandedHost.getChildAt(0) !== box) {
                        expandedHost.removeAllViews()
                        box.detachFromParent()
                        expandedHost.addView(box,
                            FrameLayout.LayoutParams(ew, eh, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
                    }
                    applyLook(a)
                    lockHost(expandedHost, ew, eh)
                    if (compactRow.layoutParams.width <= 0) lockHost(compactRow, g.compactW, g.compactH)
                    // Rounded-rect card radius, never eh/2 (that made
                    // the dual-slider card a fat oval in 1.3.4).
                    animateTo(ew, eh, dp(if (g.landscape) 22 else 30).toFloat())
                    if (swap) fadeIn(expandedHost, morphOutHost)
                } else if (expandedId == TOOLS_ID && input == null) {
                    // Cached panel view: morph starts this frame, no rebuild.
                    if (System.currentTimeMillis() - panelInfoAt > 30_000) loadPanelInfo()
                    val content = cachedTools(topPad)
                    panelVolume?.let { c -> c.refreshFromSystem(); addTicker { c.syncFromSystem() } }
                    if (callActive()) panelCallVolume?.let { c ->
                        c.refreshFromSystem(); addTicker { c.syncFromSystem() } }
                    if (expandedHost.getChildAt(0) !== content) {
                        expandedHost.removeAllViews()
                        content.detachFromParent()
                        expandedHost.addView(content)
                    }
                    applyLook(a)
                    val eh = max(cachedToolsHeight, (g.compactH * if (g.landscape) 1.5f else 2f).roundToInt())
                    lockHost(expandedHost, g.expandedW, eh)
                    if (compactRow.layoutParams.width <= 0) lockHost(compactRow, g.compactW, g.compactH)
                    animateTo(g.expandedW, eh, dp(8) + dp(26) * prefs.roundness)
                    if (swap) fadeIn(expandedHost, morphOutHost)
                } else {
                    expandedHost.removeAllViews()
                    val content = if (expandedId == TOOLS_ID) {
                        if (System.currentTimeMillis() - panelInfoAt > 30_000) loadPanelInfo()
                        val info = panelInfo.ifEmpty { panelInfoPlaceholders() }
                        binder.expanded { buildTools(topPad, info, prefs.tools.mapNotNull { toolCell(it) }, g.landscape, input, null) }
                    } else if (expandedId == INBOX_ID) {
                        binder.expanded { buildInbox(topPad, inboxCache, inboxUnread, isLocked()) }
                    } else if (expandedId == STACK_ID) {
                        binder.expanded { buildStack(topPad, stack.all.take(com.mahdiwafy.capsule.core.IslandStack.LIST_MAX), stack.primary?.id, stack.count) }
                    } else if (expandedId == SIDE_STACK_ID) {
                        binder.expanded { buildStack(topPad, sideStack.all.take(com.mahdiwafy.capsule.core.IslandStack.LIST_MAX), sideStack.primary?.id, sideStack.count) }
                    } else {
                        binder.expanded { buildExpanded(a!!, topPad, if (inputFor == a.id) input else null) }
                    }
                    expandedHost.addView(content)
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
            Mode.HIDDEN -> Unit
        }
        // Re-post/refresh of the same activity (swap=false) with no morph
        // running must not leave a stale compact/ghost layer over the card.
        if (!swap && !spring.running && !contentSpring.running && animator?.isRunning != true) finishContentFade()
        if (tickers.isNotEmpty() || sideTickers.isNotEmpty()) startTicking() else stopTicking()
    }

    /** Queue circles left/right of the pill or poni. Containers are symmetric so the pill stays centred. */
    private fun setBubbles(next: IslandActivity?, prev: IslandActivity?) {
        // 1.3.7 call-left: prev is the active call beside a displayed
        // notification. Circle capped at 34dp so it covers the green
        // chip without swallowing the expanded card's header/avatar.
        val callLeft = prev != null && prev.kind == Kind.CALL && !prev.incoming &&
            prev.id == activeCall?.id && mode != Mode.HIDDEN && mode != Mode.IDLE &&
            !isPanel(expandedId)
        if (callLeft != callLeftActive) {
            callLeftActive = callLeft
            if (reducedMotion()) {
                callLeftSpring.cancel(zeroVelocity = true)
                callLeftProg = if (callLeft) 1f else 0f
            } else {
                // Apple front-loaded spring (~240ms feel): slide left
                // as the notification morphs in, slide back on return.
                callLeftSpring.animateTo(if (callLeft) 1f else 0f,
                    response = 0.34f, dampingRatio = 0.86f, speed = prefs.animSpeed)
            }
        }
        // 1.4.6: circles follow the surface they sit beside — notch
        // length in landscape, pill height in portrait (call-left
        // keeps its 34dp cap over the green chip). No size setting.
        val size = when {
            // 1.4.8: floating notch circle, proportional to the
            // notch (length - 2dp) with a visible top gap (below).
            geo.landscape -> MorphLogic.notchCirclePx(
                dp(prefs.notchLengthDp), dp(2), dp(6)).first
            callLeft -> minOf(geo.compactH, dp(34))
            else -> geo.compactH
        }
        callLeftSize = size
        // Keep the reserved width while a circle is shrinking out, so the pill
        // recentres on the spring instead of jumping when the queue empties.
        if (next != null || prev != null) bubbleW = size + dp(6)
        else if (!bubble.isVisible && !leftBubble.isVisible) bubbleW = 0
        // Host widths set once per render; position is translation
        // (applyBubblePositions) and never shifts the pill (1.4.0).
        for (host in listOf(bubble, leftBubble)) {
            val lp = host.layoutParams as? FrameLayout.LayoutParams ?: continue
            if (lp.width != bubbleW) { lp.width = bubbleW; host.layoutParams = lp }
        }
        applyBubblePositions()
        // Hosts are size+6dp wide; the 6dp is the gap beside the pill on
        // both sides, so circles sit mirror-symmetric around the pill.
        bindBubble(bubble, bubbleCircle, next, size, Gravity.END, bubbleSpring)
        bindBubble(leftBubble, leftBubbleCircle, prev, size, Gravity.START, leftBubbleSpring)
        bubbleBadge.isVisible = false // queue circles replace the +N badge
        leftBubble.translationZ = if (callLeftActive) dp(2).toFloat() else 0f
        applyCallLeft()
    }

    /** Tap a queue circle: landscape call-left expands the call card in
     *  the poni (the call has no compact poni form); otherwise swap. */
    private fun onQueueCircleTap(a: IslandActivity) {
        // 1.4.8: notch circles are notifications only; if an ongoing
        // item ever reaches here in landscape it goes to the island
        // group, never expands out of a notch circle.
        if (geo.landscape && !isNotification(a)) {
            sidePreferredId = a.id; haptic(Haptics.Moment.SWAP); refresh()
        } else swapTo(a)
    }

    /**
     * Call circle position (1.3.9): Wafy relaxed the rigid far-left
     * placement — the persistent call simply stays as the adjacent
     * queue circle beside the notification (left host, reserved width,
     * pill centred on camera). What matters is the fresh message keeps
     * the main spot for its full preview+pill duration and is never
     * displaced by the call. No translation slide.
     */
    private fun applyCallLeft() {
        if (!::geo.isInitialized) return
        // 1.4.0: the call circle is the adjacent left queue circle,
        // placed by applyBubblePositions beside the camera-centred
        // pill (clamped on screen over a wide expanded card). No slide
        // translation of its own, and it never moves the pill.
        applyBubblePositions()
        updateCallLeftTouch()
    }

    private fun updateCallLeftTouch() {
        if (!callLeftTouchAttached || !::geo.isInitialized) return
        val show = callLeftActive && leftBubble.isVisible && callLeftSize > 0
        val size = if (show) max(callLeftSize, dp(40)) else 1
        val x = if (show) callCircleLeftPx - (size - callLeftSize) / 2 else 0
        val top = geo.top + if (geo.landscape) 0 else dp(prefs.offsetY)
        val y = if (show) top + max(0, (geo.compactH - callLeftSize) / 2) - (size - callLeftSize) / 2 else 0
        if (callLeftApplied[0] == x && callLeftApplied[1] == y &&
            callLeftApplied[2] == size && callLeftApplied[3] == if (show) 1 else 0) return
        callLeftApplied[0] = x; callLeftApplied[1] = y
        callLeftApplied[2] = size; callLeftApplied[3] = if (show) 1 else 0
        callLeftTouchParams.width = size; callLeftTouchParams.height = size
        callLeftTouchParams.x = x; callLeftTouchParams.y = y
        callLeftTouchParams.flags = if (show)
            callLeftTouchParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else callLeftTouchParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        try { wm.updateViewLayout(callLeftTouchView, callLeftTouchParams) } catch (_: Exception) {}
    }

    private fun bindBubble(
        host: FrameLayout, circleView: FrameLayout, a: IslandActivity?, size: Int,
        gravity: Int, spring: SpringMotion,
    ) {
        (host.layoutParams as FrameLayout.LayoutParams).apply {
            width = bubbleW
            height = if (geo.landscape) size else geo.compactH
            // Circle centre on the camera row (portrait) / poni row
            // (landscape), independent of expanded card height.
            // 1.4.8: landscape circle floats below the top edge
            // (explicit 6dp gap), roughly centred on the notch row
            // but never glued to the screen edge.
            topMargin = if (geo.landscape) MorphLogic.notchCirclePx(
                dp(prefs.notchLengthDp), dp(2), dp(6)).second
                        else max(0, (geo.compactH - size) / 2)
            this.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        }
        if (a == null) {
            host.tag = null
            if (!host.isVisible) { applyBubble(host, BUBBLE_HIDDEN); return }
            if (reducedMotion()) {
                spring.cancel(zeroVelocity = true); host.isVisible = false
                applyBubble(host, BUBBLE_HIDDEN); bubbleOutDone(); return
            }
            // Shrink/fade out on the same spring; width follows, pill recentres.
            spring.animateTo(floatArrayOf(0.55f, 0f), response = 0.36f, dampingRatio = 0.88f,
                speed = prefs.animSpeed) {
                if (host.tag == null) { host.isVisible = false; bubbleOutDone() }
            }
            return
        }
        val changed = host.tag != a.id
        host.tag = a.id
        if (changed) {
            circleView.removeAllViews()
            val inner = size - dp(10)
            circleView.addView(binder.bubbleIcon(a, inner), FrameLayout.LayoutParams(inner, inner, Gravity.CENTER))
        }
        (circleView.layoutParams as FrameLayout.LayoutParams).apply {
            width = size; height = size
            // Flush with the host's inner (pill-side) edge; the 6dp
            // remainder of the host is the gap beside the pill.
            this.gravity = (if (host === bubble) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
        }
        val shadow = if (host === bubble) bubbleShadow else leftBubbleShadow
        (shadow.layoutParams as FrameLayout.LayoutParams).apply {
            width = size + shadow.pad * 2; height = size + shadow.pad * 2
            this.gravity = gravity or Gravity.CENTER_VERTICAL
            // Centre the shadow on the circle: it extends pad past the host
            // edge the circle is flush with (clipChildren is off).
            if (host === bubble) marginStart = -shadow.pad else marginEnd = -shadow.pad
        }
        shadow.shape(size, size, size / 2f)
        host.contentDescription = "Switch to ${a.title}"
        val wasVisible = host.isVisible
        host.isVisible = true
        host.requestLayout()
        if (reducedMotion()) {
            spring.cancel(zeroVelocity = true)
            spring.snap(1f, bubbleW.toFloat()); applyBubble(host, bubbleShownValues())
        } else if (!wasVisible) {
            spring.snap(0.55f, 0f); applyBubble(host, BUBBLE_HIDDEN)
            spring.animateTo(floatArrayOf(1f, bubbleW.toFloat()), response = 0.42f, dampingRatio = 0.72f, speed = prefs.animSpeed)
        } else {
            // Icon swap / width change mid-flight: retarget, keep velocity.
            spring.animateTo(floatArrayOf(1f, bubbleW.toFloat()), response = 0.42f, dampingRatio = 0.72f, speed = prefs.animSpeed)
        }
    }

    private fun bubbleOutDone() {
        if (!bubble.isVisible && !leftBubble.isVisible && bubbleW != 0) {
            bubbleW = 0
            pillWrap.translationX = 0f
            if (!callLeftActive) { callLeftProg = 0f; leftBubble.translationX = 0f; updateCallLeftTouch() }
            for (host in listOf(bubble, leftBubble)) {
                (host.layoutParams as? FrameLayout.LayoutParams)?.let {
                    if (it.width != 0) { it.width = 0; host.layoutParams = it }
                }
            }
            setWindow(curW, curH)
        }
    }

    /** Swap the displayed activity with a queue circle (tap circle / swipe sideways). */
    private fun swapTo(a: IslandActivity) {
        if (isPreviewId(a.id)) {
            previewSwapped = !previewSwapped
            haptic(Haptics.Moment.SWAP); lastSig = ""; refresh(force = true); return
        }
        if (stickyPeekId != null) return // ringing call owns the island
        // 1.4.8: an ongoing item never swaps into the notch compact
        // spot; it takes the island spot (expand only via island tap).
        if (geo.landscape && !isNotification(a)) {
            sidePreferredId = a.id; haptic(Haptics.Moment.SWAP); refresh(); return
        }
        preferredId = a.id
        if (!isNotification(a)) sidePreferredId = a.id
        haptic(Haptics.Moment.SWAP)
        if (mode == Mode.EXPANDED) expand(a.id) else refresh()
    }

    private fun switchQueue(dir: Int) {
        val target = (if (dir > 0) queueNext else queuePrev) ?: queueNext ?: queuePrev ?: return
        swapTo(target)
    }

    /** Swipe up: remove only what is shown; the next queued activity rises in its place. */
    private fun dismissAndAdvance(a: IslandActivity) {
        // 1.3.7: no next notification => the far-left call returns.
        val next = queueNext ?: queuePrev?.takeIf {
            !geo.landscape && it.kind == Kind.CALL && !it.incoming }
        val wasExpanded = mode == Mode.EXPANDED
        val wasTouchHeld = touchHeldNotificationId == a.id
        dismissIsland(a)
        if (next != null && next.id != a.id) {
            preferredId = next.id
            // Landscape never auto-expands: the next notification rises compact
            // in the poni and only opens when the user taps it.
            if (wasExpanded && !geo.landscape && next.kind != Kind.CALL) {
                // Shrink halus dulu, baru next expand — no snatch.
                refresh()
                handler.postDelayed({ if (expandedId == null) expand(next.id, userInitiated = false) }, 420)
            } else refresh()
            if (wasTouchHeld && isNotification(next)) {
                // Finger is still down on the risen notification: keep its
                // preview paused until release, then endNotificationTouch
                // starts a fresh full countdown.
                touchHeldNotificationId = next.id
                IslandRepository.hold(next.id)
                handler.removeCallbacks(collapseRunnable)
                collapseDeadlineUptime = 0L
            }
        }
    }

    /** Everything about an activity that changes how it looks (not its Drawable objects, which are new on every post). */
    private fun sigOf(a: IslandActivity?): String = if (a == null) "-" else listOf(
        a.id, a.kind, a.title, a.text, a.lines.joinToString("\n"), a.compactText, a.progress, a.indeterminate, a.chronoBase, a.countDown, a.incoming, a.isPlaying,
        a.accent, a.image?.let { imageSig(it) }, a.actions.joinToString(",") { it.title }, hideContent(a),
    ).joinToString("¦")

    /**
     * Apps send a new copy of the same picture with every update, and each copy has a new generationId, so
     * the island used to rebuild every second for a recorder or a download (issue #3). Compare a few pixels
     * instead; hardware bitmaps can't be read, so those fall back to the old id.
     */
    private fun imageSig(b: android.graphics.Bitmap): String = try {
        var h = 17
        for (i in 0 until 4) for (j in 0 until 4) {
            h = h * 31 + b.getPixel((b.width - 1) * (2 * i + 1) / 8, (b.height - 1) * (2 * j + 1) / 8)
        }
        "${b.width}x${b.height}:$h"
    } catch (e: Exception) {
        "${b.width}x${b.height}:${b.generationId}"
    }

    // ------------------------------------------------------------------ info pill (2.4)

    private var idleKey = ""

    /** Rebuild the two items only when what they say changes (the ticker runs once a second). */
    private fun bindInfoPill() {
        if (unreadAt == 0L &&
            (prefs.idleLeft == com.mahdiwafy.capsule.core.IdleInfo.Item.UNREAD ||
                prefs.idleRight == com.mahdiwafy.capsule.core.IdleInfo.Item.UNREAD)) refreshUnread(force = true)
        val now = idleNow()
        val l = com.mahdiwafy.capsule.core.IdleInfo.cell(prefs.idleLeft, now)
        val r = com.mahdiwafy.capsule.core.IdleInfo.cell(prefs.idleRight, now)
        val key = "$l|$r"
        if (key == idleKey) return
        idleKey = key
        binder.bindIdle(l, r, compactLeft, compactRight, (geo.compactH * 0.74f).roundToInt())
        pill.contentDescription = com.mahdiwafy.capsule.core.IdleInfo.spoken(l, r)
    }

    private fun idleNow(): com.mahdiwafy.capsule.core.IdleInfo.Now {
        val c = java.util.Calendar.getInstance()
        val bm = ctx.getSystemService(android.os.BatteryManager::class.java)
        val level = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val alarm = try {
            ctx.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock?.triggerTime
                ?.takeIf { it - System.currentTimeMillis() in 0..24 * 3600_000L }
                ?.let { t -> java.util.Calendar.getInstance().apply { timeInMillis = t }.let { it.get(java.util.Calendar.HOUR_OF_DAY) to it.get(java.util.Calendar.MINUTE) } }
        } catch (e: Exception) { null }
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = try { cm?.getNetworkCapabilities(cm.activeNetwork) } catch (e: Exception) { null }
        val net = when {
            caps == null -> com.mahdiwafy.capsule.core.IdleInfo.Net.OFFLINE
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> com.mahdiwafy.capsule.core.IdleInfo.Net.WIFI
            else -> com.mahdiwafy.capsule.core.IdleInfo.Net.MOBILE
        }
        return com.mahdiwafy.capsule.core.IdleInfo.Now(
            c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(ctx),
            java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(c.time), c.get(java.util.Calendar.DAY_OF_MONTH),
            level, bm?.isCharging == true, alarm, inboxUnread, net,
        )
    }

    private var unreadAt = 0L
    /**
     * The unread count lives in the encrypted inbox: read it off the main
     * thread. Event-driven (poni34): InboxStore.version changes call this
     * via onInboxChanged; the 20 s floor only coalesces bursts.
     */
    private fun refreshUnread(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - unreadAt < 20_000) return
        unreadAt = now
        Thread { val n = InboxStore.unreadCount(ctx); handler.post { inboxUnread = n } }.start()
    }

    // ------------------------------------------------------------------ animation & window

    private fun pillRadius(h: Int) = h / 2f * prefs.roundness

    /** Colour, transparency and optional accent outline chosen in settings. */
    override val palette get() = Themes.byId(prefs.theme)

    private fun applyLook(a: IslandActivity?, idle: Boolean = false) {
        if (idle) {
            // Must match the camera hole exactly: pure opaque black (or red while calibrating).
            pillBg.setColor(if (prefs.calibrate) 0xCCFF3B30.toInt() else Color.BLACK)
            pillBg.setStroke(0, Color.TRANSPARENT)
            return
        }
        if (geo.landscape) {
            // Poni is solid black like the portrait island, whatever the theme/opacity.
            pillBg.setColor(Color.BLACK)
            if (prefs.hairlineOutline) pillBg.setStroke(dp(1f), 0x33FFFFFF)
            else pillBg.setStroke(0, Color.TRANSPARENT)
            for (c in listOf(bubbleCircle, leftBubbleCircle, sideBubbleCircle)) {
                (c.background as? GradientDrawable)?.apply { setColor(Color.BLACK); applyHairline(this) }
            }
            return
        }
        val p = palette
        val alpha = (255 * prefs.opacity * p.bgAlpha).roundToInt().coerceIn(40, 255)
        val col = (alpha shl 24) or (p.bg and 0x00FFFFFF)
        pillBg.setColor(col)
        when {
            prefs.outline -> pillBg.setStroke(dp(1.5f), ((a?.accent ?: p.fg) and 0x00FFFFFF) or (0x99 shl 24))
            !prefs.hairlineOutline -> pillBg.setStroke(0, Color.TRANSPARENT)
            p.stroke != 0 -> pillBg.setStroke(dp(1f), p.stroke)
            else -> pillBg.setStroke(dp(1f), 0x33FFFFFF)
        }
        for (c in listOf(bubbleCircle, leftBubbleCircle, sideBubbleCircle)) {
            (c.background as? GradientDrawable)?.apply { setColor(col); applyHairline(this) }
        }
    }

    /** Hairline edge highlight (Settings → Look → Outline, default on). */
    private fun applyHairline(d: GradientDrawable) {
        if (prefs.hairlineOutline) d.setStroke(dp(1f), 0x33FFFFFF)
        else d.setStroke(0, Color.TRANSPARENT)
    }

    /** Panel was opened by the flick: it auto-shrinks sooner (see showVolume). */
    private var panelViaShake = false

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
    fun showVolume(): Boolean {
        if (!attached || input != null || !prefs.islandOn) return false
        if (stickyPeekId != null) return false
        val style = prefs.volumeSliderStyle
        // 1.4.8: flick while already open extends, never toggles
        // closed (shake tail retriggering made the landscape volume
        // pill morph in/out — the remaining jiggle).
        when (com.mahdiwafy.capsule.core.VolumeLogic.flickAction(
            style, expandedId == VOLUME_ID, expandedId == TOOLS_ID)) {
            com.mahdiwafy.capsule.core.VolumeLogic.FlickAction.SYSTEM -> return false
            com.mahdiwafy.capsule.core.VolumeLogic.FlickAction.EXTEND -> {
                scheduleCollapse(
                    if (style == com.mahdiwafy.capsule.core.VolumeLogic.Style.PANEL)
                        PANEL_SHAKE_MS else VOLUME_PILL_MS)
                return true
            }
            com.mahdiwafy.capsule.core.VolumeLogic.FlickAction.OPEN -> Unit
        }
        haptic(Haptics.Moment.EXPAND_SNAP)
        if (style == com.mahdiwafy.capsule.core.VolumeLogic.Style.DYNAMIC_ISLAND) {
            panelViaShake = false
            expand(VOLUME_ID)
            if (expandedId != VOLUME_ID) return false
            scheduleCollapse(VOLUME_PILL_MS)
            return true
        }
        panelViaShake = true
        expand(TOOLS_ID)
        if (expandedId != TOOLS_ID) { panelViaShake = false; return false }
        scheduleCollapse(PANEL_SHAKE_MS)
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
    private inner class VolumeController(
        vertical: Boolean,
        touchPadDp: Int,
        private val activeId: String,
        private val stream: Int,
        private val label: String,
        iconRes: Int,
        private val holdMs: () -> Long,
    ) {
        val pill = VolumePillView(ctx, vertical, prefs.hairlineOutline, touchPadDp, iconRes)
        private val am = ctx.getSystemService(android.media.AudioManager::class.java)
        private var max = 15
        private var level = 0
        private var dragging = false
        private var startX = 0f
        private var startY = 0f
        private var startLevel = 0
        private var describedPercent = -1

        init {
            pill.onStep = { delta ->
                applyLevel(level + delta, fromUser = true, animateFill = true)
                scheduleCollapse(holdMs())
            }
            pill.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dragging = true
                        startX = e.x; startY = e.y; startLevel = level
                        handler.removeCallbacks(collapseRunnable)
                        collapseDeadlineUptime = 0L
                        true // tap alone changes nothing (relative sliding)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!dragging) { dragging = true; startX = e.x; startY = e.y; startLevel = level }
                        val span = pill.dragSpanPx()
                        applyLevel(
                            com.mahdiwafy.capsule.core.VolumeLogic.relativeLevel(
                                startLevel, max, pill.vertical,
                                dx = e.x - startX, dy = e.y - startY,
                                width = span,
                                height = span,
                            ),
                            fromUser = true, animateFill = false,
                        )
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        dragging = false
                        scheduleCollapse(holdMs())
                        true
                    }
                    else -> false
                }
            }
        }

        fun refreshFromSystem() {
            max = (am?.getStreamMaxVolume(stream) ?: 15).coerceAtLeast(1)
            level = com.mahdiwafy.capsule.core.VolumeLogic.clampLevel(
                am?.getStreamVolume(stream) ?: 0, max)
            pill.setLevel(level, max, animate = false)
            describe()
        }

        fun syncFromSystem() {
            if (dragging || expandedId != activeId) return
            val now = com.mahdiwafy.capsule.core.VolumeLogic.clampLevel(
                am?.getStreamVolume(stream) ?: level, max)
            if (now != level) applyLevel(now, fromUser = false, animateFill = true)
        }

        private fun describe() {
            val p = com.mahdiwafy.capsule.core.VolumeLogic.percent(level, max)
            if (p == describedPercent) return
            describedPercent = p
            pill.contentDescription = label + " " + p + " percent"
        }

        private fun applyLevel(newLevel: Int, fromUser: Boolean, animateFill: Boolean) {
            val clamped = com.mahdiwafy.capsule.core.VolumeLogic.clampLevel(newLevel, max)
            if (clamped == level && !animateFill) return
            if (clamped != level) {
                level = clamped
                if (fromUser) {
                    try { am?.setStreamVolume(stream, level, 0) } catch (_: Exception) {}
                    haptic(Haptics.Moment.THRESHOLD) // one tick per step
                }
            }
            pill.setLevel(level, max, animateFill)
            describe()
        }
    }

    /** A call is active (not ringing): in-call slider + peeks apply. */
    private fun callActive(): Boolean =
        IslandRepository.activities.value.values.any {
            it.kind == Kind.CALL && !it.incoming && isVisible(it)
        } || ctx.getSystemService(android.media.AudioManager::class.java)?.mode in
            setOf(android.media.AudioManager.MODE_IN_CALL,
                android.media.AudioManager.MODE_IN_COMMUNICATION)

    private fun panelVolumeController(): VolumeController =
        panelVolume ?: VolumeController(
            vertical = true, touchPadDp = 8, activeId = TOOLS_ID,
            stream = android.media.AudioManager.STREAM_MUSIC,
            label = "Media volume", iconRes = R.drawable.ic_volume,
            holdMs = { if (panelViaShake) PANEL_SHAKE_MS else PANEL_IDLE_MS },
        ).also { panelVolume = it }

    private fun panelCallVolumeController(): VolumeController =
        panelCallVolume ?: VolumeController(
            vertical = true, touchPadDp = 8, activeId = TOOLS_ID,
            stream = android.media.AudioManager.STREAM_VOICE_CALL,
            label = "Call volume", iconRes = R.drawable.ic_phone,
            holdMs = { if (panelViaShake) PANEL_SHAKE_MS else PANEL_IDLE_MS },
        ).also { panelCallVolume = it }


    /** Panel sliders side by side: media always, in-call only in a call. */
    private fun panelVolumeBox(): LinearLayout {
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

    private fun horizontalVolumeController(): VolumeController =
        horizontalVolume ?: VolumeController(
            vertical = false, touchPadDp = 4, activeId = VOLUME_ID,
            stream = android.media.AudioManager.STREAM_MUSIC,
            label = "Media volume", iconRes = R.drawable.ic_volume,
            holdMs = { VOLUME_PILL_MS },
        ).also { horizontalVolume = it }

    private fun horizontalCallVolumeController(): VolumeController =
        horizontalCallVolume ?: VolumeController(
            vertical = false, touchPadDp = 4, activeId = VOLUME_ID,
            stream = android.media.AudioManager.STREAM_VOICE_CALL,
            label = "Call volume", iconRes = R.drawable.ic_phone,
            holdMs = { VOLUME_PILL_MS },
        ).also { horizontalCallVolume = it }


    /** Island volume rows (1.3.6): camera strip padding on top in
     *  portrait, thin rows below; flush poni rows in landscape. */
    private fun horizontalVolumeBox(callActive: Boolean, topPadPx: Int = 0): LinearLayout {
        val box = horizontalVolumeBox ?: LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(horizontalVolumeController().pill,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(32)))
            addView(horizontalCallVolumeController().pill,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(32)))
        }.also { horizontalVolumeBox = it }
        horizontalCallVolumeController().pill.isVisible = callActive
        box.setPadding(0, topPadPx, 0, dp(6))
        return box
    }

    private fun sideVolumeController(): VolumeController =
        sideVolume ?: VolumeController(
            vertical = true, touchPadDp = 8, activeId = VOLUME_ID,
            stream = android.media.AudioManager.STREAM_MUSIC,
            label = "Media volume", iconRes = R.drawable.ic_volume,
            holdMs = { VOLUME_PILL_MS },
        ).also { sideVolume = it }
    private fun sideCallVolumeController(): VolumeController =
        sideCallVolume ?: VolumeController(
            vertical = true, touchPadDp = 8, activeId = VOLUME_ID,
            stream = android.media.AudioManager.STREAM_VOICE_CALL,
            label = "Call volume", iconRes = R.drawable.ic_phone,
            holdMs = { VOLUME_PILL_MS },
        ).also { sideCallVolume = it }
    private fun sideVolumeBox(callActive: Boolean): LinearLayout {
        val box = sideVolumeBox ?: LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(3), dp(10), dp(3), dp(10))
            addView(sideVolumeController().pill,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            addView(sideCallVolumeController().pill,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                    .apply { marginStart = dp(6) })
        }.also { sideVolumeBox = it }
        sideCallVolumeController().pill.isVisible = callActive
        return box
    }

    /** Reused views (cached panel, volume pills) must leave their old
     *  parent before joining a new one, or addView throws and takes the
     *  whole accessibility service down with it. */
    private fun View.detachFromParent() {
        (parent as? ViewGroup)?.removeView(this)
    }

    /** Cached tools-panel view (built once, reused across opens). */
    private fun cachedTools(topPad: Int): View {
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
    private fun prewarmToolsPanel() {
        if (!attached || input != null || expandedId == TOOLS_ID) return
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
    private fun expandedTopOffset(): Int {
        // Portrait (poni31): the expanded card's top edge stays exactly
        // where the compact pill's top edge was — no downward shift while
        // expanding. Poni28 grew in an offset so top margin == side
        // margins, but with the compact top only a few dp from the screen
        // edge the 8dp minimum margin visibly pushed the card down
        // mid-morph. Side margins still come from the poni28 formula.
        // Landscape poni keeps its float: notch at the edge, card 16dp
        // below it.
        // 1.4.6: expanded landscape opens IN the notch, flush with
        // the top edge (square top corners), not as a floating card
        // below it. Volume never reaches here in landscape (it stays
        // in the side island).
        if (geo.landscape) return 0
        // Horizontal volume pill (1.3.4): drop below the punch-hole so
        // the camera never cuts through the pill; the drop eases in with
        // The tools panel
        // needs no drop: its content already starts below the camera
        // (topPad = compactH + 6dp), so the vertical pill is clear.
        // 1.3.6: volume is the island growing around the camera, so it
        // never drops away from it (the 1.3.4 drop read as a detached
        // card under a separate camera dot).
        return 0
    }

    private fun currentTopOffset(h: Int): Int =
        // The slim volume pill is only ~12dp taller than compact, so its
        // drop must complete within that growth or it would settle still
        // overlapping the camera; cards ease over a longer range.
        MorphLogic.topOffsetPx(h, geo.compactH, expandedTopOffset(),
            if (expandedId == VOLUME_ID) dp(8) else dp(48))

    /** Top margin the morphing pill wants at height [h] (camera-centred
     *  when shorter than compact, expanded offset when taller). */
    private fun pillTopFor(h: Int): Int =
        (if (geo.landscape) 0 else max(0, (geo.compactH - h) / 2)) + currentTopOffset(h)

    /** Lay out pill/pillWrap ONCE at the morph bounding box. Called from
     *  animateTo (target + slack) and again at morph end (exact target),
     *  never per frame. */
    private fun layoutPillBox(boxW: Int, boxH: Int, topMargin: Int) {
        if (boxW == pillBoxW && boxH == pillBoxH && topMargin == pillBoxTop) return
        pillBoxW = boxW; pillBoxH = boxH; pillBoxTop = topMargin
        (pillWrap.layoutParams as? FrameLayout.LayoutParams)?.apply {
            width = boxW; height = boxH; this.topMargin = topMargin
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        }
        (pill.layoutParams as? FrameLayout.LayoutParams)?.apply { width = boxW; height = boxH }
        (pillShadow.layoutParams as? FrameLayout.LayoutParams)?.apply {
            width = boxW; height = boxH; this.topMargin = 0
        }
        pillWrap.requestLayout()
        appliedPillW = -1 // force clip/translation re-apply at the new box
    }

    /** Per-frame morph step (1.3.2): clip + outline + translation only.
     *  No layoutParams mutation, no requestLayout, no window update, no
     *  allocation — the box was laid out once in animateTo. */
    private fun applyPill(w: Int, h: Int, r: Float) {
        if (pillBoxW <= 0) layoutPillBox(w, h, pillTopFor(h))
        if (w == appliedPillW && h == appliedPillH && r == appliedPillR) return
        appliedPillW = w; appliedPillH = h; appliedPillR = r
        val topOffset = currentTopOffset(h)
        pill.translationY = (pillTopFor(h) - pillBoxTop).toFloat()
        val left = (pillBoxW - w) / 2
        morphRect.set(left, 0, left + w, h)
        pill.clipBounds = morphRect
        // Landscape main surface is always the notch: flush top,
        // square top corners, rounded bottom — compact, expanded
        // and preview alike (1.4.6).
        pillBg.setMorph(morphRect, MorphLogic.clampRadius(r, w, h),
            squareTop = geo.landscape)
        // clipToOutline caches the background outline; without this the clip
        // shape lags the spring radius and can slice the card's corners.
        pill.invalidateOutline()
        pill.invalidate()
        // Privacy dot sits at the morph edge, not the box edge.
        privacyDot.translationX = -(pillBoxW - w) / 2f + privacyOffsetX
        // Queue circles ride beside the morphing pill edge (1.4.0);
        // the pill centre itself is fixed on the camera.
        if (bubbleW > 0) applyBubblePositions()
        if (callLeftActive || callLeftProg > 0f) applyCallLeft()
        pill.pivotX = pillBoxW / 2f
        pill.pivotY = h / 2f
    }

    /**
     * Morph the pill to a new size. Normally a real spring (mass-stiffness-damping,
     * integrated per frame): expand is fast and front-loaded with only a
     * whisper of overshoot (ζ≈0.86, response≈0.34s since 1.3.1 — 0.42s
     * felt sluggish), collapse a touch more damped (ζ≈0.92, ≈0.28s).
     * Retargeting mid-flight keeps position and velocity, so reversing
     * feels fluid. Reduced motion falls back to a short decelerate resize.
     */
    private var morphOnEnd: (() -> Unit)? = null
    private fun animateTo(w: Int, h: Int, r: Float, onEnd: (() -> Unit)? = null) {
        // 1.4.7 jiggle fix, same as animateSide: a retarget to the
        // size already being morphed to (periodic progress/chrono
        // re-posts re-render with the same target) must not resize
        // the layout box/window again or restart the spring — that
        // repeated box resize is what made the island shift around
        // before settling. Swap in the end callback only.
        if (MorphLogic.isSameMorphTarget(spring.running || animator?.isRunning == true,
                springTargetW, springTargetH, w, h)) {
            if (onEnd != null) morphOnEnd = onEnd
            return
        }
        springTargetW = w; springTargetH = h; morphOnEnd = onEnd
        if (reducedMotion()) {
            spring.cancel(zeroVelocity = true)
            animator?.cancel()
            val fw = curW; val fh = curH; val fr = curR
            if (fw == w && fh == h) {
                layoutPillBox(w, h, pillTopFor(h))
                applyPill(w, h, r); curR = r; setWindow(w, h)
                if (!pendingGhost) finishContentFade()
                morphOnEnd?.invoke(); morphOnEnd = null; return
            }
            val gen = ++morphGen
            // Window + layout box once (target + slack); frames only clip.
            layoutPillBox(max(fw, w) + dp(24), max(fh, h) + dp(24),
                minOf(pillTopFor(fh), pillTopFor(h)))
            setWindow(max(fw, w) + dp(24), max(fh, h) + dp(24))
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = (320 / prefs.animSpeed).roundToInt().toLong()
                interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener {
                    val t = it.animatedValue as Float
                    curW = (fw + (w - fw) * t).roundToInt().coerceAtLeast(1)
                    curH = (fh + (h - fh) * t).roundToInt().coerceAtLeast(1)
                    curR = fr + (r - fr) * t
                    applyPill(curW, curH, curR)
                    applyContentProgress()
                }
                doOnEnd {
                    if (gen != morphGen) return@doOnEnd
                    curW = w; curH = h; curR = r
                    layoutPillBox(w, h, pillTopFor(h))
                    applyPill(w, h, r); setWindow(w, h); morphOnEnd?.invoke(); morphOnEnd = null
                }
                start()
            }
            return
        }
        animator?.cancel()
        if (!spring.running && curW == w && curH == h) {
            curR = r; spring.snap(w.toFloat(), h.toFloat(), r)
            layoutPillBox(w, h, pillTopFor(h))
            applyPill(w, h, r); setWindow(w, h)
            if (!pendingGhost) finishContentFade()
            morphOnEnd?.invoke(); morphOnEnd = null; return
        }
        // 1.3.2: window + layout box set ONCE here (target + overshoot
        // slack); the spring frames only move clip/outline/translation.
        // At settle both shrink back to the exact target, once.
        layoutPillBox(max(curW, w) + dp(36), max(curH, h) + dp(36),
            minOf(pillTopFor(curH), pillTopFor(h)))
        setWindow(max(curW, w) + dp(36), max(curH, h) + dp(36))
        val expanding = w.toLong() * h >= curW.toLong() * curH
        springTargetW = w; springTargetH = h
        springStartDist = max(1f, kotlin.math.hypot((w - curW).toFloat(), (h - curH).toFloat()))
        spring.animateTo(
            w.toFloat(), h.toFloat(), r,
            response = if (expanding) 0.34f else 0.28f,
            dampingRatio = if (expanding) 0.86f else 0.92f,
            speed = prefs.animSpeed,
        ) {
            layoutPillBox(w, h, pillTopFor(h))
            applyPill(w, h, r)
            setWindow(w, h)
            if (!contentSpring.running) finishContentFade()
            morphOnEnd?.invoke(); morphOnEnd = null
        }
    }

    /** Lock a content host to its FINAL size so text never reflows mid-morph;
     *  the pill (clipToOutline) reveals it as the spring grows/shrinks. */
    private fun lockHost(host: View, w: Int, h: Int) {
        val lp = host.layoutParams as FrameLayout.LayoutParams
        if (lp.width != w || lp.height != h) { lp.width = w; lp.height = h; host.layoutParams = lp }
    }

    private fun smooth(a: Float, b: Float, t: Float): Float {
        val x = ((t - a) / (b - a)).coerceIn(0f, 1f); return x * x * (3f - 2f * x)
    }

    /**
     * poni25: incoming AND outgoing content ride the pill spring's own progress
     * (geometric projection of spring position from->to, so overshoot and
     * mid-flight reversal move content exactly with size/radius). Overlapping
     * alpha curves: never an empty black frame. Shared elements (avatar,
     * title/name, Answer pill) FLIP from their outgoing rect to the incoming
     * rect on the same progress, so nothing teleports.
     */
    private fun applyContentProgress() {
        val v = fadeView ?: return
        val dw = (morphToW - morphFromW).toFloat(); val dh = (morphToH - morphFromH).toFloat()
        val denom = dw * dw + dh * dh
        val t = morphOverride
            ?: if (denom < 1f) 1f else (((curW - morphFromW) * dw + (curH - morphFromH) * dh) / denom)
        val tc = max(t.coerceIn(0f, 1f), lastMorphT).also { lastMorphT = it }
        // Halo rides the same morph progress: in as the activity appears,
        // out as it retracts to the idle dot / hidden.
        pillShadow.setStrength(shadowFrom + (shadowTo - shadowFrom) * smooth(0f, 0.85f, tc))
        if (retracting || fadeOutOnly) {
            // Gone well before the pill is small enough to clip it into
            // partial letters at the edge.
            v.alpha = 1f - smooth(0.05f, 0.55f, tc)
            val s = 1f - 0.04f * tc; v.scaleX = s; v.scaleY = s
            v.translationY = -tc * dp(6).toFloat()
            // 1.3.7: privacy dot alpha never rides the morph (blink).
            if (privacyDot.isVisible) privacyDot.alpha = 1f
            return
        }
        val expanding = morphToH >= morphFromH
        // Overlapping curves with a floor: at no point are both layers near
        // transparent, so there is never a blank black frame.
        // 1.3.6: incoming content fades in late (its final-size text
        // was clipped by the still-small pill and read as cut-off
        // letters); the outgoing layer holds until then, so there is
        // never an empty black frame either.
        v.alpha = if (morphOut == null) 0.35f + 0.65f * smooth(0.25f, 0.85f, tc)
                  else smooth(0.38f, 0.88f, tc)
        val scale = (if (expanding) 0.94f else 0.97f) + (if (expanding) 0.06f else 0.03f) * tc
        v.scaleX = scale; v.scaleY = scale
        v.translationY = (1f - tc) * dp(if (expanding) 7 else -4).toFloat()
        morphOut?.let { o ->
            // Answer pill lives in outgoing compact: hold it a little longer so
            // the green pill reads as morphing into the big button, not vanishing.
            o.alpha = 1f - smooth(0.30f, 0.80f, tc)
            val os = 1f - 0.035f * tc; o.scaleX = os; o.scaleY = os
            o.translationY = MorphLogic.outgoingDy(expanding, tc, dp(5).toFloat())
        }
        for (f in flips) {
            val k = 1f - tc
            f.view.translationX = f.dx * k; f.view.translationY = f.dy * k
            f.view.scaleX = 1f + (f.sx - 1f) * k; f.view.scaleY = 1f + (f.sy - 1f) * k
        }
        declineView?.let { d ->
            d.alpha = smooth(0.32f, 0.88f, tc)
            d.translationX = (1f - tc) * dp(22).toFloat()
        }
        if (privacyDot.isVisible) privacyDot.alpha = 1f
    }

    private fun resetMorphView(v: View?) {
        v ?: return
        v.animate().cancel(); v.alpha = 1f; v.scaleX = 1f; v.scaleY = 1f
        v.translationX = 0f; v.translationY = 0f
    }

    private fun finishContentFade() {
        contentSpring.cancel(); morphOverride = null; retracting = false
        val wasFadeOutOnly = fadeOutOnly; fadeOutOnly = false
        pillShadow.setStrength(shadowTo)
        pendingGhost = false; lastMorphT = 0f
        resetMorphView(fadeView)
        morphOut?.takeIf { it !== fadeView }?.let { resetMorphView(it); it.isVisible = false }
        // Single-representation invariant: exactly one host may stay visible
        // (the incoming one), whatever path the morph took — interrupt,
        // retarget, re-post while expanded, retract. poni27 only hid
        // morphOut, so a snapshotted live compact host stayed on screen.
        // Plain idle keeps NOTHING: compactRow still holds the last
        // activity's views, and resurrecting it here leaked clipped
        // content ("●nc") inside the idle pill. Only the info pill
        // (which rebinds compactRow itself) keeps it.
        val keep = if (wasFadeOutOnly) null else fadeView ?: when (mode) {
            Mode.EXPANDED -> expandedHost
            Mode.COMPACT -> compactRow
            Mode.IDLE -> if (prefs.idleStyle == com.mahdiwafy.capsule.core.IdleInfo.Style.INFO && !prefs.calibrate) compactRow else null
            Mode.HIDDEN -> null
        }
        for (host in listOf(compactRow, expandedHost)) {
            if (host !== keep || (mode == Mode.EXPANDED && host === compactRow) ||
                (mode == Mode.COMPACT && host === expandedHost)) {
                resetMorphView(host); host.isVisible = false
            }
        }
        keep?.let { if (mode != Mode.HIDDEN) it.isVisible = true }
        if (ghost.isVisible) { ghost.isVisible = false; resetMorphView(ghost) }
        ghost.setImageBitmap(null); ghostBitmap?.recycle(); ghostBitmap = null
        for (f in flips) resetMorphView(f.view)
        declineView?.let { resetMorphView(it) }
        privacyDot.alpha = 1f
        fadeView = null; morphOut = null; flips = emptyList(); declineView = null
    }

    /** Snapshot the currently shown content (host + any outgoing layer still
     *  crossfading) into the ghost, sized like the host, top-centre aligned. */
    private fun captureGhost(host: View): View? {
        if (!host.isVisible || host.width <= 0 || host.height <= 0) return null
        val layers = listOfNotNull(
            morphOut?.takeIf { it.isVisible && it !== host && it !== ghost && it.width > 0 },
            ghost.takeIf { it.isVisible && ghostBitmap != null },
            host,
        )
        val w = layers.maxOf { it.width }; val h = layers.maxOf { it.height }
        if (w <= 0 || h <= 0) return null
        // A host rebound moments ago may not be laid out yet; drawing it then
        // yields a transparent bitmap and a blank crossfade. Lay it out at its
        // locked size first (same bounds it already occupies in the pill).
        if (host.width > 0 && host.height > 0) {
            host.measure(View.MeasureSpec.makeMeasureSpec(host.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(host.height, View.MeasureSpec.EXACTLY))
            host.layout(host.left, host.top, host.left + host.width, host.top + host.height)
        }
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        for (layer in layers) {
            val dx = (w - layer.width) / 2f
            val save = canvas.saveLayerAlpha(dx, 0f, dx + layer.width, layer.height.toFloat(),
                (layer.alpha * 255).roundToInt().coerceIn(0, 255))
            canvas.translate(dx, 0f)
            if (layer === ghost) ghostBitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }
            else layer.draw(canvas)
            canvas.restoreToCount(save)
        }
        // Never crossfade from a blank snapshot.
        var anyInk = false
        var sy = 0
        while (sy < h && !anyInk) {
            var sx = 0
            while (sx < w) { if (android.graphics.Color.alpha(bmp.getPixel(sx, sy)) > 8) { anyInk = true; break }; sx += 7 }
            sy += 7
        }
        if (!anyInk) { bmp.recycle(); return null }
        pendingGhost = true
        ghost.setImageBitmap(bmp)
        ghostBitmap?.takeIf { it !== bmp }?.recycle()
        ghostBitmap = bmp
        ghost.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        ghost.alpha = 1f; ghost.scaleX = 1f; ghost.scaleY = 1f
        ghost.translationX = 0f; ghost.translationY = 0f
        ghost.isVisible = true
        return ghost
    }

    private fun tagged(root: View, out: MutableMap<String, View>) {
        (root.tag as? String)?.takeIf { it.startsWith("morph-") }?.let { if (it !in out) out[it] = root }
        if (root is ViewGroup) for (i in 0 until root.childCount) tagged(root.getChildAt(i), out)
    }

    private fun rectOnScreen(v: View): FloatArray {
        val loc = IntArray(2); v.getLocationOnScreen(loc)
        return floatArrayOf(loc[0].toFloat(), loc[1].toFloat(), v.width.toFloat(), v.height.toFloat())
    }

    /** Side (landscape camera) pill content fades/scales with its spring too. */
    private fun applySideProgress() {
        val d = sideToH - sideFromH
        val rawT = sideMorphOverride
            ?: if (d == 0) 1f else ((sideCurH - sideFromH).toFloat() / d).coerceIn(0f, 1f)
        val t = max(rawT, lastSideT).also { lastSideT = it }
        if (sideRetracting) {
            sideCol.alpha = 1f - smooth(0f, 0.72f, t)
            val sc = 1f - 0.04f * t; sideCol.scaleX = sc; sideCol.scaleY = sc
            return
        }
        sideCol.alpha = if (sideGhost.isVisible) 0.18f + 0.82f * smooth(0f, 0.62f, t)
                        else 0.55f + 0.45f * smooth(0f, 0.7f, t)
        val sc = 0.96f + 0.04f * t; sideCol.scaleX = sc; sideCol.scaleY = sc
        if (sideGhost.isVisible) {
            sideGhost.alpha = 1f - smooth(0.25f, 0.85f, t)
            val gs = 1f - 0.035f * t; sideGhost.scaleX = gs; sideGhost.scaleY = gs
        }
    }

    private fun captureSideGhost() {
        if (sideCol.width <= 0 || sideCol.height <= 0) return
        lastSideT = 0f
        sideCol.measure(View.MeasureSpec.makeMeasureSpec(sideCol.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(sideCol.height, View.MeasureSpec.EXACTLY))
        sideCol.layout(sideCol.left, sideCol.top, sideCol.left + sideCol.width, sideCol.top + sideCol.height)
        val bmp = android.graphics.Bitmap.createBitmap(sideCol.width, sideCol.height,
            android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val save = canvas.saveLayerAlpha(0f, 0f, sideCol.width.toFloat(), sideCol.height.toFloat(),
            (sideCol.alpha * 255).roundToInt().coerceIn(0, 255))
        sideCol.draw(canvas); canvas.restoreToCount(save)
        sideGhost.setImageBitmap(bmp)
        sideGhostBitmap?.takeIf { it !== bmp }?.recycle()
        sideGhostBitmap = bmp
        sideGhost.layoutParams = FrameLayout.LayoutParams(sideCol.width, sideCol.height, Gravity.CENTER)
        sideGhost.alpha = 1f; sideGhost.scaleX = 1f; sideGhost.scaleY = 1f
        sideGhost.isVisible = true
    }

    private fun finishSideFade() {
        sideContentSpring.cancel(); sideMorphOverride = null; lastSideT = 0f
        sideCol.alpha = 1f; sideCol.scaleX = 1f; sideCol.scaleY = 1f
        sideGhost.isVisible = false; sideGhost.alpha = 1f
        sideGhost.setImageBitmap(null); sideGhostBitmap?.recycle(); sideGhostBitmap = null
    }

    private fun setWindow(pillWIn: Int, pillHIn: Int) {
        if (!attached) return
        // The window must always cover the pill at its current spring size and
        // where it is heading (+ overshoot slack); a mid-morph setWindow(cur)
        // used to shrink it and clip the expanding card half-way.
        val morphing = (spring.running || animator?.isRunning == true) && mode != Mode.HIDDEN
        val pillW = if (morphing) max(max(pillWIn, curW), springTargetW) + dp(36) else pillWIn
        val pillH = if (morphing) max(max(pillHIn, curH), springTargetH) + dp(36) else pillHIn
        val c = geo.cx + if (geo.landscape) 0 else dp(prefs.offsetX)
        val h = max(pillH, geo.compactH)
        val y = geo.top + if (geo.landscape) 0 else dp(prefs.offsetY)
        // Drawing window: centred on the camera and at least as wide as the screen (so nothing on screen is
        // cut off), with a width that never changes: it never moves sideways; only its height changes, from
        // the top. With the camera in the middle it is exactly the screen (x = 0).
        val w = pillW + bubbleW * 2
        val half = max(c, geo.screenW - c).coerceAtLeast(1)
        // (If the touch window couldn't be added, the drawing window takes touches, so keep it island-sized.)
        params.width = if (touchAttached) half * 2 else w
        params.x = if (touchAttached) c - half else c - w / 2
        // +dp(24) top slack, compensated by root's top padding (see attach):
        // window always contains the pill, its soft shadow (18dp pad) and
        // morph overshoot above it too. Bottom slack likewise for the shadow.
        params.height = h + dp(24) + dp(24) + max(0, expandedTopOffset())
        params.y = y - dp(24)
        applyWindow(root, params, touch = false)
        // Touch window: exactly what the island shows, like the single window before 2.4.2.
        // Landscape poni gets extra grab room: the compact notch is short, and a swipe
        // that starts a few dp below it should still dismiss it.
        // 1.4.7: notch touch area is a user setting (dp, default 28 =
        // the old fixed grab room: 28dp each side, compact touch
        // height notch + 2x28 ~= the old 96dp zone).
        val touchPadX = if (geo.landscape) dp(prefs.notchTouchAreaDp) else 0
        touchParams.width = w + touchPadX * 2
        // Compact notch: taller grab zone so a finger landing below
        // the short notch still grabs it. Expanded needs no extra
        // height: the card itself is the target, and extra height
        // would only steal touches from the app underneath.
        touchParams.height = if (geo.landscape && mode == Mode.COMPACT)
            max(h, dp(prefs.notchLengthDp) + touchPadX * 2) else h
        touchParams.x = c - w / 2 - touchPadX
        touchParams.y = y + currentTopOffset(curH)
        if (touchAttached) applyWindow(touchView, touchParams, touch = true)
        if (callLeftActive || callLeftProg > 0f) applyCallLeft()
    }

    /** The touch window takes touches only while the island shows (the drawing window never does, unless it's alone). */
    private fun setTouchable(on: Boolean) {
        val lp = if (touchAttached) touchParams else params
        lp.flags = if (on) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    }

    private fun applyWindow(v: View, p: WindowManager.LayoutParams, touch: Boolean) {
        val a = if (touch) touchApplied else drawApplied
        if (a[0] == p.x && a[1] == p.y && a[2] == p.width && a[3] == p.height &&
            a[4] == p.flags && a[5] == p.softInputMode) return
        try {
            wm.updateViewLayout(v, p)
            a[0] = p.x; a[1] = p.y; a[2] = p.width; a[3] = p.height
            a[4] = p.flags; a[5] = p.softInputMode
        } catch (_: Exception) {}
    }

    /**
     * Hands a touch (or TalkBack hover) from the touch window to the island's views. rawX - x is where Android
     * had the touch window for this very event, so the island gets the right spot even while the touch window
     * is being resized mid-gesture.
     */
    // Compact ringing call swipe-up-to-decline, tracked here at the touch entry
    // point so it works starting anywhere on the compact (name, avatar, even the
    // Answer pill, whose click would otherwise swallow the gesture). A plain tap
    // moves far less than the threshold, so answering/expanding stay safe.
    private var callSwipeStartX = 0f
    private var callSwipeStartY = 0f
    private var callSwipeFired = false
    // Landscape poni swipe-up, also tracked at the touch entry point. The poni
    // is flush with the top edge and its expanded card is filled with buttons
    // that consume touches, so the pill's GestureDetector never saw the swipe
    // (compact: the finger leaves the short notch before the 36dp scroll
    // threshold; expanded: child views swallow the gesture). Tracking raw
    // movement here, before dispatch, makes swipe-up work from anywhere on
    // the poni, compact or expanded, like the compact-call decline above.
    private var poniSwipeStartX = 0f
    private var poniSwipeStartY = 0f
    private var poniSwipeFired = false
    private var poniTouchOutsideVisual = false
    private var poniVelocity: VelocityTracker? = null

    private fun forward(e: MotionEvent, hover: Boolean): Boolean {
        if (!attached) return false
        if (!hover && (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_MOVE)) {
            // Pause preview/expiry before dispatch: buttons inside the expanded
            // card consume touches, so the pill listener alone would miss them.
            if (shownNotification() != null) beginNotificationTouch()
        }
        if (!hover && geo.landscape) {
            val poni = poniActivity()
            val expCall = if (mode == Mode.EXPANDED)
                expandedId?.let { IslandRepository.get(it) }?.takeIf { it.kind == Kind.CALL } else null
            if (poni != null || expCall != null) {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        poniSwipeStartX = e.rawX; poniSwipeStartY = e.rawY; poniSwipeFired = false; thresholdHaptics.reset()
                        // Started in the invisible grab margin (below/beside the
                        // visual poni)? The pill's GestureDetector never sees
                        // those touches, so tap/sideways are handled here.
                        poniTouchOutsideVisual = e.rawY > geo.top + curH + dp(2) ||
                            abs(e.rawX - geo.cx) > (curW + bubbleW * 2) / 2 + dp(2)
                        poniVelocity?.clear() ?: run { poniVelocity = VelocityTracker.obtain() }
                        poniVelocity?.addMovement(e)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (poniSwipeFired) return true
                        poniVelocity?.addMovement(e)
                        val dx = e.rawX - poniSwipeStartX
                        val dy = e.rawY - poniSwipeStartY
                        thresholdHaptic("poni", maxOf(abs(dx) / dp(32), -dy / dp(14)) * dp(32), dp(32) * 0.72f)
                        // Sideways on the compact poni: switch queue (32dp,
                        // looser than portrait's 44dp; the grab margin makes
                        // starting the swipe easy, so travel can be short).
                        if (mode == Mode.COMPACT && poni != null &&
                            (queueNext != null || queuePrev != null) &&
                            abs(dx) > dp(32) && abs(dx) > abs(dy) * 1.2f) {
                            poniSwipeFired = true
                            switchQueue(if (dx > 0) 1 else -1)
                            return true
                        }
                        // 14dp travel (was 24dp), or a moderate upward fling
                        // (>=350dp/s) with at least 10dp of travel — the same
                        // feel as the compact-call decline. A tap moves far
                        // less than 10dp, so taps/jitter never dismiss.
                        poniVelocity?.computeCurrentVelocity(1000)
                        val velYdp = (poniVelocity?.yVelocity ?: 0f) / dp(1)
                        if (abs(dy) > abs(dx) * 0.8f &&
                            (dy < -dp(14) || (dy < -dp(10) && velYdp < -350f))) {
                            poniSwipeFired = true
                            if (poni != null) dismissAndAdvance(poni) else collapse()
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        poniVelocity?.recycle(); poniVelocity = null
                        // Swallow the release so buttons under the finger cannot fire.
                        if (poniSwipeFired) {
                            poniSwipeFired = false
                            endNotificationTouch()
                            return true
                        }
                        // Tap that landed in the grab margin of the compact
                        // poni: expand, same as tapping the poni itself.
                        if (e.actionMasked == MotionEvent.ACTION_UP && mode == Mode.COMPACT &&
                            poni != null && poniTouchOutsideVisual &&
                            e.eventTime - e.downTime < 500 &&
                            abs(e.rawX - poniSwipeStartX) < dp(12) &&
                            abs(e.rawY - poniSwipeStartY) < dp(12)) {
                            haptic(Haptics.Moment.TAP); expand(poni.id)
                            endNotificationTouch()
                            return true
                        }
                    }
                }
            }
        }
        if (!hover) {
            val compactCall = primary?.takeIf { mode == Mode.COMPACT && it.kind == Kind.CALL && it.incoming }
            if (compactCall != null) {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        callSwipeStartX = e.rawX; callSwipeStartY = e.rawY; callSwipeFired = false; thresholdHaptics.reset()
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (callSwipeFired) return true
                        val dx = e.rawX - callSwipeStartX
                        val dy = e.rawY - callSwipeStartY
                        thresholdHaptic("call", -dy, dp(18) * 0.72f)
                        if (dy < -dp(18) && abs(dy) > abs(dx) * 0.8f) {
                            callSwipeFired = true
                            declineCompactCall(compactCall)
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        // Swallow the release so the Answer pill cannot also fire.
                        if (callSwipeFired) { callSwipeFired = false; return true }
                    }
                }
            }
        }
        root.getLocationOnScreen(rootLoc)
        val ev = MotionEvent.obtain(e)
        ev.offsetLocation(e.rawX - e.x - rootLoc[0], e.rawY - e.y - rootLoc[1])
        val handled = try {
            if (hover) root.dispatchGenericMotionEvent(ev) else root.dispatchTouchEvent(ev)
        } finally {
            ev.recycle()
        }
        if (!hover && (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL)) {
            endNotificationTouch()
        }
        return handled
    }

    private fun fadeIn(v: View, outIn: View? = null) {
        fadeOutOnly = false
        shadowFrom = pillShadow.strength
        // A view never crossfades against itself, and a recycled/blank ghost
        // is no outgoing layer at all (both left a blank black pill).
        val out = outIn?.takeIf { it !== v && !(it === ghost && ghostBitmap == null) }
        pendingGhost = false
        val gen = ++morphGen; lastMorphT = 0f
        v.animate().cancel(); out?.animate()?.cancel()
        // Capture outgoing shared-element rects BEFORE the next layout pass.
        val outTags = mutableMapOf<String, View>()
        val outRects = mutableMapOf<String, FloatArray>()
        if (out != null && out.isVisible) {
            tagged(out, outTags)
            for ((tag, view) in outTags) if (view.width > 0) outRects[tag] = rectOnScreen(view)
        }
        // Clear any previous morph cleanly (interrupt: roles swap, velocity kept by spring).
        if (fadeView !== v && fadeView !== out) fadeView?.let { resetMorphView(it); it.isVisible = false }
        if (morphOut !== out && morphOut !== v) morphOut?.let { resetMorphView(it); it.isVisible = false }
        if (out !== ghost && ghost.isVisible) {
            ghost.isVisible = false; resetMorphView(ghost)
            ghost.setImageBitmap(null); ghostBitmap?.recycle(); ghostBitmap = null
        }
        for (host in listOf(compactRow, expandedHost)) {
            if (host !== v && host !== out) { resetMorphView(host); host.isVisible = false }
        }
        for (f in flips) if (f.view.parent != null) resetMorphView(f.view)
        flips = emptyList(); declineView = null
        fadeView = v; morphOut = out
        morphFromW = curW; morphFromH = curH
        morphToW = springTargetW; morphToH = springTargetH
        if (morphToW == 0) { morphToW = curW; morphToH = curH }
        v.isVisible = true; out?.isVisible = true
        v.pivotY = 0f; v.pivotX = (v.layoutParams.width.takeIf { it > 0 } ?: v.width) / 2f
        out?.let { it.pivotY = 0f; it.pivotX = (it.layoutParams.width.takeIf { w -> w > 0 } ?: it.width) / 2f }
        val dw = (morphToW - morphFromW).toFloat(); val dh = (morphToH - morphFromH).toFloat()
        val smallMorph = dw * dw + dh * dh < dp(36).toFloat() * dp(36)
        if (reducedMotion()) {
            contentSpring.cancel(); morphOverride = null
            v.alpha = if (out == null) 0.55f else 0.18f
            v.animate().alpha(1f).setDuration(140)
                .withEndAction { if (gen == morphGen) finishContentFade() }.start()
            out?.animate()?.alpha(0f)?.setDuration(140)?.start()
            pillShadow.animate().alpha(shadowTo).setDuration(140).start()
            return
        }
        if (smallMorph || (!spring.running && animator?.isRunning != true)) {
            // No (or barely any) size morph to ride: drive the same alpha/scale
            // curves from a spring with the morph's own response/damping, so a
            // same-size swap feels like the same physics, not a timed fade.
            // Interrupt keeps some velocity instead of restarting from zero.
            if (!contentSpring.running) contentSpring.snap(0f)
            else if (contentSpring.values[0] > 350f) contentSpring.snap(350f)
            morphOverride = contentSpring.values[0] / 1000f
            applyContentProgress()
            contentSpring.animateTo(1000f, response = 0.42f, dampingRatio = 0.82f,
                speed = prefs.animSpeed) { if (gen == morphGen) finishContentFade() }
            return
        }
        contentSpring.cancel(); morphOverride = null
        applyContentProgress()
        // After layout, FLIP shared elements from outgoing to incoming rects.
        pill.post {
            if (fadeView !== v) return@post
            val inTags = mutableMapOf<String, View>(); tagged(v, inTags)
            declineView = inTags["morph-decline"]
            val list = mutableListOf<Flip>()
            val pillLoc = IntArray(2); pill.getLocationOnScreen(pillLoc)
            for ((tag, view) in inTags) {
                if (tag == "morph-decline") continue
                val from = outRects[tag] ?: continue
                if (view.width <= 0 || view.height <= 0) continue
                val to = rectOnScreen(view)
                view.pivotX = 0f; view.pivotY = 0f
                list += Flip(view, from[0] - to[0], MorphLogic.flipDy(from[1], to[1], pillLoc[1].toFloat()),
                    (from[2] / to[2]).coerceIn(0.45f, 1.6f), (from[3] / to[3]).coerceIn(0.45f, 1.6f))
            }
            flips = list
            applyContentProgress()
        }
    }

    /** Fade the outgoing host out with nothing incoming (shrink to plain
     *  idle). Rides the pill spring like fadeIn; applyContentProgress'
     *  fadeOutOnly branch drives alpha to 0 early, and finishContentFade
     *  hides the host instead of resurrecting it. */
    private fun fadeOut(out: View) {
        val gen = ++morphGen; lastMorphT = 0f
        fadeOutOnly = true
        shadowFrom = pillShadow.strength
        out.animate().cancel()
        if (fadeView !== out) fadeView?.let { resetMorphView(it); it.isVisible = false }
        if (morphOut !== out) morphOut?.let { resetMorphView(it); it.isVisible = false }
        if (out !== ghost && ghost.isVisible) {
            ghost.isVisible = false; resetMorphView(ghost)
            ghost.setImageBitmap(null); ghostBitmap?.recycle(); ghostBitmap = null
        }
        for (host in listOf(compactRow, expandedHost)) {
            if (host !== out) { resetMorphView(host); host.isVisible = false }
        }
        flips = emptyList(); declineView = null
        fadeView = out; morphOut = null
        morphFromW = curW; morphFromH = curH
        morphToW = springTargetW; morphToH = springTargetH
        if (morphToW == 0) { morphToW = curW; morphToH = curH }
        out.isVisible = true
        out.pivotY = 0f; out.pivotX = (out.layoutParams.width.takeIf { it > 0 } ?: out.width) / 2f
        if (reducedMotion()) {
            contentSpring.cancel(); morphOverride = null
            out.animate().alpha(0f).setDuration(140)
                .withEndAction { if (gen == morphGen) finishContentFade() }.start()
            pillShadow.animate().alpha(shadowTo).setDuration(140).start()
            return
        }
        val dw = (morphToW - morphFromW).toFloat(); val dh = (morphToH - morphFromH).toFloat()
        if (dw * dw + dh * dh < dp(36).toFloat() * dp(36) || (!spring.running && animator?.isRunning != true)) {
            if (!contentSpring.running) contentSpring.snap(0f)
            morphOverride = contentSpring.values[0] / 1000f
            applyContentProgress()
            contentSpring.animateTo(1000f, response = 0.38f, dampingRatio = 0.88f,
                speed = prefs.animSpeed) { if (gen == morphGen) finishContentFade() }
            return
        }
        contentSpring.cancel(); morphOverride = null
        applyContentProgress()
    }

    private fun startTicking() {
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
    }

    private fun stopTicking() = handler.removeCallbacks(tickRunnable)

    // ------------------------------------------------------------------ gestures

    /** Hide a notification island now (shade notification untouched, like portrait dismiss). */
    private fun dismissIsland(a: IslandActivity) {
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
    private fun poniActivity(): IslandActivity? {
        if (!geo.landscape || input != null) return null
        return when (mode) {
            Mode.COMPACT -> primary?.takeIf { isNotification(it) && !isPreviewId(it.id) }
            Mode.EXPANDED -> expandedId?.let { IslandRepository.get(it) }?.takeIf { isNotification(it) }
            else -> null
        }
    }

    /**
     * Swipe up on the COMPACT ringing call declines it (the compact call only has
     * an answer button; expanded swipe up still just shrinks). If the calling app
     * gave no decline action, expand instead of silently hiding a live call.
     */
    private fun declineCompactCall(a: IslandActivity) {
        val decline = a.actions.firstOrNull { it.style == ActionStyle.NEGATIVE }
        if (decline == null) { haptic(Haptics.Moment.EXPAND_SNAP); expand(a.id); return }
        perform(a, decline)
    }

    private val gestures = object : GestureDetector.SimpleOnGestureListener() {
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
            // Swipe up on an expanded call shrinks it to compact (never dismisses it).
            val expCall = expandedId?.let { IslandRepository.get(it) }?.takeIf { it.kind == Kind.CALL }
            if (mode == Mode.EXPANDED && expCall != null) {
                if (dy < -dp(36) && abs(dy) > abs(dx)) { swipeFired = true; haptic(Haptics.Moment.COLLAPSE); collapse() }
                return true
            }
            // Compact ringing call: swipe up declines (expanded swipe up above
            // only shrinks). Sideways does nothing; call stays priority one.
            val compactCall = primary?.takeIf { mode == Mode.COMPACT && it.kind == Kind.CALL && it.incoming }
            if (compactCall != null) {
                // Short threshold: the compact is only ~46dp tall, so 36dp of
                // travel felt like hard work. 18dp still clears tap jitter.
                if (dy < -dp(18) && abs(dy) > abs(dx) * 0.8f) { swipeFired = true; declineCompactCall(compactCall) }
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
                up -> { swipeFired = true; dismissAndAdvance(a) }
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
                    if (a != null && input == null) open(a) else if (input == null) { haptic(Haptics.Moment.COLLAPSE); collapse() }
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
                    when (mode) {
                        Mode.COMPACT -> primary?.let { haptic(Haptics.Moment.EXPAND_SNAP); expand(it.id) }
                        Mode.IDLE -> if (prefs.inboxEnabled) { haptic(Haptics.Moment.EXPAND_SNAP); openInboxPanel() } else { haptic(Haptics.Moment.LONG_PRESS_TOOLS); expand(TOOLS_ID) }
                        else -> Unit
                    }
                } else { // swipe up = collapse / dismiss
                    val poni = poniActivity()
                    // Moderate fling counts, but only with real upward travel
                    // (>=10dp), so a tap with jitter never dismisses.
                    if (poni != null) { if (e1 != null && e2.y - e1.y < -dp(10)) dismissAndAdvance(poni) }
                    else when (mode) {
                        Mode.EXPANDED -> if (input == null) {
                            // Swipe up on an expanded call shrinks to compact; the call
                            // itself (ringing or ongoing) is never dismissed by hand.
                            haptic(Haptics.Moment.COLLAPSE); collapse()
                        }
                        Mode.COMPACT -> primary?.let {
                            if (it.kind == Kind.CALL && it.incoming) {
                                // Moderate fling counts, but only with real upward
                                // travel, so a tap with jitter never declines.
                                val dy = if (e1 != null) e2.y - e1.y else 0f
                                if (dy < -dp(10)) declineCompactCall(it)
                            }
                            else if (it.kind != Kind.CALL) dismissAndAdvance(it)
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
                    Mode.EXPANDED -> if (expandedId != TOOLS_ID && input == null && (queueNext != null || queuePrev != null)) {
                        switchQueue(if (velocityX > 0) 1 else -1)
                    } else if (input == null) { haptic(Haptics.Moment.COLLAPSE); collapse() }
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

    private val bounceSpring = SpringMotion(1, settlePos = 0.002f, settleVel = 0.02f) { v ->
        pill.scaleX = v[0]; pill.scaleY = v[0]
    }

    private fun bounce() {
        if (reducedMotion()) return
        // Kick the spring out and let it settle back: same physics as the morph.
        if (!bounceSpring.running) bounceSpring.snap(1f)
        bounceSpring.animateTo(1.08f, response = 0.18f, dampingRatio = 0.9f, speed = prefs.animSpeed) {
            bounceSpring.animateTo(1f, response = 0.42f, dampingRatio = 0.62f, speed = prefs.animSpeed)
        }
    }

    /** Notification currently shown in the main island/poni, compact or expanded. */
    private fun shownNotification(): IslandActivity? = when (mode) {
        Mode.EXPANDED -> expandedId?.let { IslandRepository.get(it) }?.takeIf { isNotification(it) }
        Mode.COMPACT -> primary?.takeIf { isNotification(it) && !isPreviewId(it.id) }
        else -> null
    }

    private fun previewMsFor(a: IslandActivity): Long =
        if (a.peekMs > 0) a.peekMs else prefs.peekSeconds * 1000L

    /** Push expiry out while held, then release so expiry re-arms from the new deadline. */
    private fun releaseNotificationHold(id: String, extendMs: Long = 0L) {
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
    private fun clearUserExpandedNotification(extend: Boolean = true) {
        val id = userExpandedNotificationId ?: return
        userExpandedNotificationId = null
        if (touchHeldNotificationId == id) return // finger still down; endNotificationTouch releases
        val a = IslandRepository.get(id)
        releaseNotificationHold(id, if (extend && a != null) previewMsFor(a) + prefs.pillSeconds * 1000L else 0L)
    }

    /** Finger down / dragging on a notification: preview timer and expiry pause. */
    private fun beginNotificationTouch() {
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
    private fun endNotificationTouch() {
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
            primary?.id == id && mode == Mode.COMPACT && isNotification(a) ->
                releaseNotificationHold(id, previewMsFor(a) + prefs.pillSeconds * 1000L)
            else -> releaseNotificationHold(id, previewMsFor(a) + prefs.pillSeconds * 1000L)
        }
    }

    private fun expand(id: String, userInitiated: Boolean = true) {
        // A ringing call owns the island until it is answered/rejected/ended.
        if (stickyPeekId != null && id != stickyPeekId) return
        if (id == TOOLS_ID) loadPanelInfo()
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

    private fun scheduleCollapse(ms: Long) {
        handler.removeCallbacks(collapseRunnable)
        val timeout = a11yTimeout(ms)
        collapseDeadlineUptime = SystemClock.uptimeMillis() + timeout
        handler.postDelayed(collapseRunnable, timeout)
    }

    private fun rescheduleCollapse(ms: Long = 10_000) {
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
    private fun a11yTimeout(ms: Long): Long = try {
        ctx.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
            ?.getRecommendedTimeoutMillis(ms.toInt(), android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT or
                android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS)?.toLong()?.coerceAtLeast(ms) ?: ms
    } catch (e: Exception) { ms }

    /** "Remove animations" (or a 0 animator scale) is on. */
    private fun reducedMotion(): Boolean =
        !android.animation.ValueAnimator.areAnimatorsEnabled() ||
            android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    /** How long a ringing call stays expanded before shrinking to compact call. */
    private fun callPeekMs(): Long = maxOf(prefs.peekSeconds * 1000L, 8_000L)

    fun collapse() {
        // 1.4.8: swipe-up/tap-outside on the Panel preview dismisses
        // the preview panel itself; it must not reopen on refresh.
        if (previewMode == CustomizePreview.Mode.BEHAVIOUR &&
            expandedId == TOOLS_ID) {
            previewPanelDismissed = true
            handler.removeCallbacks(previewPanelTimeout)
            expandedId = null; lastSig = ""; refresh(force = true); return
        }
        panelViaShake = false
        handler.removeCallbacks(collapseRunnable)
        collapseDeadlineUptime = 0L
        val wasInput = input != null
        // Shrinking a ringing call lands on the compact call (answer button +
        // swipe-up decline stay reachable); it does not dismiss it and refresh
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

    fun onPeek(id: String) {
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
            if (isPreviewId(expandedId) || isPanel(expandedId)) expandedId = null
        }
        IslandDebug.lastPeek = "$id ${a.kind}"
        // Landscape: ongoing activities peek at the side camera only; the poni is for
        // app notifications (and incoming calls, which need their buttons).
        if (geo.landscape && !isNotification(a) && a.kind != Kind.CALL) { refresh(); return }
        // Don't steal the island from something the user opened themselves (except calls).
        // Over an active call, a fresh important peek may replace the
        // previous auto-peek (Discord firing repeatedly) and may cover the
        // expanded call card; it returns to the call after the preview.
        val replacingCallPeek = activeCall != null && expandedId != null && expandedId != id &&
            userExpandedNotificationId == null && touchHeldNotificationId == null &&
            (expandedId == activeCall.id || isPanel(expandedId) ||
                IslandRepository.get(expandedId!!)?.let { isNotification(it) } == true)
        if (expandedId != null && expandedId != id && stickyPeekId == null &&
            a.kind != Kind.CALL && !replacingCallPeek && !landscapePoni) return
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
            if (expandedId == id || isPanel(expandedId)) expandedId = null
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

    private fun haptic(moment: Haptics.Moment = Haptics.Moment.TAP) {
        Haptics.play(ctx, moment, prefs.hapticIntensity)
    }

    private val thresholdHaptics = ThresholdHapticTracker()
    private fun thresholdHaptic(key: String, value: Float, threshold: Float) {
        if (thresholdHaptics.update(key, value, threshold)) haptic(Haptics.Moment.THRESHOLD)
    }

    // ------------------------------------------------------------------ ContentBinder.Host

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

    /** Resolve a saved tool id into what the tools grid shows. */
    private fun toolCell(id: String): ContentBinder.ToolCell? {
        if (ToolCatalog.isApp(id)) {
            val pkg = ToolCatalog.appPackage(id)
            val icon = NotificationParser.appIcon(ctx, pkg) ?: return null
            return ContentBinder.ToolCell(id, NotificationParser.appLabel(ctx, pkg), icon, tint = false, active = false)
        }
        val d = ToolCatalog.def(id) ?: return null
        return ContentBinder.ToolCell(id, d.label, ContextCompat.getDrawable(ctx, d.icon), tint = true, active = false)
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

    private fun copyLatestOtp() {
        Thread {
            val otp = InboxStore.latestOtp(ctx)
            handler.post {
                collapse()
                if (otp != null) {
                    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("OTP", otp))
                    flash("OTP $otp copied", "Paste it where you need it")
                } else flash("No recent OTP", "Nothing in the last 15 minutes")
            }
        }.start()
    }

    /** A short system-style glimpse in the island. */
    private fun flash(title: String, text: String) {
        val now = System.currentTimeMillis()
        IslandRepository.upsert(
            IslandActivity(
                id = "sys", kind = Kind.SYSTEM, packageName = ctx.packageName, title = title, text = text,
                icon = ContextCompat.getDrawable(ctx, R.drawable.ic_key), tintIcon = true, accent = Colors.GREEN,
                compactText = title, expiresAt = now + 2600, contentHash = now.toInt(),
            )
        )
    }

    // ------------------------------------------------------------------ one-page panel info

    private fun panelInfoPlaceholders(): List<ContentBinder.InfoCard> = listOf(
        ContentBinder.InfoCard(R.drawable.ic_partly, "Weather", "Loading…", Colors.BLUE) { openWeather() },
        ContentBinder.InfoCard(R.drawable.ic_event, "Agenda", "Loading…", Colors.BLUE) { openCalendarApp() },
    )

    private fun openWeather() {
        collapse()
        launchIntent(Intent(ctx, WeatherActivity::class.java))
    }

    private fun openPluginPage(id: String) {
        collapse()
        launchIntent(Intent(ctx, com.mahdiwafy.capsule.PluginActivity::class.java)
            .putExtra(com.mahdiwafy.capsule.PluginActivity.EXTRA_PLUGIN, id))
    }

    private fun openCalendarApp() {
        collapse()
        val uri = Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
        launchIntent(Intent(Intent.ACTION_VIEW).setData(uri))
    }

    /**
     * Weather (cached Open-Meteo snapshot from the weather plugin) and the next
     * agenda item (Calendar Provider, the calendar plugin's source) for the
     * one-page panel. Loaded off the main thread; a stale weather snapshot
     * triggers the plugin's normal refresh and reloads the card when it lands.
     */
    private fun loadPanelInfo() {
        if (panelInfoLoading) return
        panelInfoLoading = true
        Thread {
            val cards = try { listOf(weatherCard(), agendaCard()) } catch (_: Exception) { panelInfo }
            handler.post {
                panelInfoLoading = false
                panelInfo = cards
                panelInfoAt = System.currentTimeMillis()
                if (expandedId == TOOLS_ID && input == null) { lastKey = ""; lastSig = ""; refresh(force = true) }
                else handler.post { prewarmToolsPanel() }
            }
        }.start()
        if (ModuleRegistry.isEnabled("weather") && WPrefs.hasPlace(ctx) && Weather.ageMs(ctx) > 15 * 60_000L) {
            Weather.refresh(ctx) { ok -> if (ok && expandedId == TOOLS_ID) { panelInfoAt = 0; loadPanelInfo() } }
        }
    }

    private fun weatherCard(): ContentBinder.InfoCard {
        if (!ModuleRegistry.isEnabled("weather"))
            return ContentBinder.InfoCard(R.drawable.ic_partly, "Weather off", "Tap to turn the plugin on", Colors.GRAY) { openPluginPage("weather") }
        if (!WPrefs.hasPlace(ctx))
            return ContentBinder.InfoCard(R.drawable.ic_partly, "Weather", "Choose a place to see it here", Colors.BLUE) { openWeather() }
        val s = Weather.snapshot(ctx)
            ?: return ContentBinder.InfoCard(R.drawable.ic_partly, "Weather", "${WPrefs.placeName(ctx)} · updating…", Colors.BLUE) { openWeather() }
        val sub = listOfNotNull(
            WPrefs.placeName(ctx),
            "H ${Weather.temp(ctx, s.maxC)} L ${Weather.temp(ctx, s.minC)}",
            s.aqi?.let { "AQI ${it.aqi}" },
            Weather.rainText(s.rainInMin),
        ).joinToString(" · ")
        return ContentBinder.InfoCard(
            Weather.skyIcon(s.condition.sky, s.isDay),
            "${Weather.temp(ctx, s.tempC)} · ${s.condition.text}",
            sub,
            s.aqi?.category?.color ?: Weather.skyColor(s.condition.sky, s.isDay),
        ) { openWeather() }
    }

    private fun agendaCard(): ContentBinder.InfoCard {
        if (!ModuleRegistry.isEnabled("calendar"))
            return ContentBinder.InfoCard(R.drawable.ic_event, "Agenda off", "Tap to turn the plugin on", Colors.GRAY) { openPluginPage("calendar") }
        if (!Calendars.hasPermission(ctx))
            return ContentBinder.InfoCard(R.drawable.ic_event, "Agenda", "Allow calendar access to see it here", Colors.ORANGE) { openPluginPage("calendar") }
        val sp = ctx.getSharedPreferences("plugin_calendar", Context.MODE_PRIVATE)
        val only = sp.getStringSet("calendars", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet()
        val next = Calendars.upcoming(ctx, windowMs = 7 * 24 * 3600_000L, onlyCalendars = only).firstOrNull()
            ?: return ContentBinder.InfoCard(R.drawable.ic_event, "No agenda", "Nothing in the next 7 days", Colors.GREEN) { openCalendarApp() }
        val locked = isLocked() || (sp.getBoolean("hide_title_locked", false) &&
            ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true)
        val title = if (locked) "Agenda hidden" else next.title
        val tf = DateFormat.getTimeFormat(ctx)
        val now = System.currentTimeMillis()
        val whenText = when {
            now >= next.begin -> "Now · ends ${tf.format(Date(next.end))}"
            next.begin - now < 60 * 60_000L -> "in ${((next.begin - now) / 60_000L).coerceAtLeast(1)} min · ${tf.format(Date(next.begin))}"
            else -> "${dayLabel(next.begin)} ${tf.format(Date(next.begin))}–${tf.format(Date(next.end))}"
        }
        val where = if (locked) null else next.provider ?: next.location?.takeIf { it.isNotBlank() }
        val sub = if (locked) "Unlock to view" else listOfNotNull(whenText, where).joinToString(" · ")
        return ContentBinder.InfoCard(R.drawable.ic_event, title, sub, Colors.BLUE) {
            collapse()
            val join = next.joinUrl
            // Joinable and about to start (or running): one tap joins. Otherwise open the event.
            if (!locked && join != null && next.begin - System.currentTimeMillis() < 15 * 60_000L)
                launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(join)))
            else launchIntent(Intent(Intent.ACTION_VIEW, Uri.parse(next.eventUri)))
        }
    }

    private fun dayLabel(t: Long): String {
        val cal = Calendar.getInstance()
        val today = cal.get(Calendar.DAY_OF_YEAR) to cal.get(Calendar.YEAR)
        cal.timeInMillis = t
        val that = cal.get(Calendar.DAY_OF_YEAR) to cal.get(Calendar.YEAR)
        return when {
            that == today -> "Today"
            that.first == today.first + 1 && that.second == today.second -> "Tomorrow"
            else -> android.text.format.DateUtils.formatDateTime(ctx, t,
                android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_ABBREV_WEEKDAY or
                    android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_ABBREV_MONTH)
        }
    }

    // ------------------------------------------------------------------ inbox panel

    private fun openInboxPanel() {
        loadInbox()
        expand(INBOX_ID)
    }

    private fun loadInbox() {
        Thread {
            val list = InboxStore.query(ctx, limit = 60).distinctBy { it.pkg + "|" + it.title }.take(5)
            val unread = InboxStore.unreadCount(ctx)
            handler.post {
                inboxCache = list; inboxUnread = unread
                if (expandedId == INBOX_ID) { lastKey = ""; lastSig = ""; refresh() }
            }
        }.start()
    }

    /** Called when the inbox changes (new notification, cleared…). */
    fun onInboxChanged() {
        if (expandedId == INBOX_ID && input == null) loadInbox()
        refreshUnread(force = true)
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

    private fun isLocked() = prefs.privacyLock && ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    /** Start an activity from the overlay (works with Android 14+ background-start rules). */
    private fun launchIntent(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(ctx, intent.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (!sendPending(pi)) try { ctx.startActivity(intent) } catch (_: Exception) {}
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

    private fun startInput(forId: String, hint: String, replyTo: Pair<String, String>? = null, onSend: (String) -> Unit) {
        handler.removeCallbacks(collapseRunnable)
        collapseDeadlineUptime = 0L
        IslandRepository.get(forId)?.takeIf { isNotification(it) }?.let { IslandRepository.hold(it.id) }
        input = ContentBinder.InputState(hint, onSend, replyTo)
        inputFor = forId
        expandedId = forId
        stickyPeekId = null
        // Make the window focusable so the keyboard can type into it.
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        refresh(force = true)
        val et = input?.editText ?: return
        handler.postDelayed({
            et.requestFocus()
            ctx.getSystemService(InputMethodManager::class.java)?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
        }, 200)
    }

    // ---- "Catch me up" in the island (Smart Inbox, on-device AI Engine) ----

    private fun digestCard(title: String, text: String, actions: List<IslandAction>, done: Boolean, progress: Float? = null) = IslandActivity(
        id = DIGEST_ID, kind = Kind.LIVE, packageName = ctx.packageName, title = title, text = text,
        icon = ContextCompat.getDrawable(ctx, R.drawable.ic_spark), tintIcon = true, accent = com.mahdiwafy.capsule.core.Colors.PURPLE,
        compactText = if (done) "Catch-up" else "…", indeterminate = !done && progress == null, actions = actions,
        expiresAt = System.currentTimeMillis() + if (done) 120_000 else 600_000, contentHash = 7,
        onTap = { IslandRepository.remove(DIGEST_ID); launchIntent(Intent(ctx, com.mahdiwafy.capsule.InboxActivity::class.java)) },
    )

    /** Draws Catch Me Up's state as an island card while the island is the one showing it. */
    private var digestShown = false
    private val digestListener = com.mahdiwafy.capsule.core.ai.CatchUp.Listener { st -> if (digestShown) renderDigest(st) }

    private fun renderDigest(st: com.mahdiwafy.capsule.core.ai.CatchUp.State) {
        val cu = com.mahdiwafy.capsule.core.ai.CatchUp
        val openInbox = IslandAction("Open Inbox", onClick = { closeDigest(); launchIntent(Intent(ctx, com.mahdiwafy.capsule.InboxActivity::class.java)) })
        val card = when (st) {
            is com.mahdiwafy.capsule.core.ai.CatchUp.State.Working -> digestCard(
                "Catching Up · ${cu.elapsed(st)} s",
                st.text?.takeIf { it.isNotBlank() }?.let { com.mahdiwafy.capsule.core.ai.SmartInbox.forIsland(it) } ?: cu.stepText(st),
                listOf(IslandAction("Cancel", onClick = { cu.cancel() })), false)
            is com.mahdiwafy.capsule.core.ai.CatchUp.State.Done -> digestCard(
                if (st.unchanged) "Catch-Up · nothing new" else "Catch-Up · ${st.count} notifications",
                com.mahdiwafy.capsule.core.ai.SmartInbox.forIsland(st.text),
                listOf(openInbox, IslandAction("Mark Read", onClick = { InboxStore.markAllRead(ctx); closeDigest() })), true)
            com.mahdiwafy.capsule.core.ai.CatchUp.State.Empty -> digestCard("All Caught Up", "Nothing new in the last day.", listOf(openInbox), true)
            is com.mahdiwafy.capsule.core.ai.CatchUp.State.Failed -> digestCard(st.title, st.message, when (st.reason) {
                com.mahdiwafy.capsule.core.ai.CatchUp.Reason.BUSY, com.mahdiwafy.capsule.core.ai.CatchUp.Reason.ERROR ->
                    listOf(IslandAction("Try Again", onClick = { cu.dismiss(); catchUp() }))
                com.mahdiwafy.capsule.core.ai.CatchUp.Reason.OFF -> listOf(IslandAction("Settings", onClick = { closeDigest(); launchIntent(Intent(ctx, com.mahdiwafy.capsule.MainActivity::class.java).putExtra(com.mahdiwafy.capsule.MainActivity.EXTRA_TAB, com.mahdiwafy.capsule.MainActivity.TAB_SETTINGS)) }))
                else -> listOf(IslandAction("Settings", onClick = { closeDigest(); launchIntent(Intent(ctx, com.mahdiwafy.capsule.MainActivity::class.java).putExtra(com.mahdiwafy.capsule.MainActivity.EXTRA_TAB, com.mahdiwafy.capsule.MainActivity.TAB_SETTINGS)) }))
            }, true)
            com.mahdiwafy.capsule.core.ai.CatchUp.State.Idle -> { closeDigest(); return }
        }
        IslandRepository.upsert(card)
    }

    private fun closeDigest() {
        digestShown = false
        com.mahdiwafy.capsule.core.ai.CatchUp.removeListener(digestListener)
        IslandRepository.remove(DIGEST_ID)
        com.mahdiwafy.capsule.core.ai.CatchUp.dismiss()
    }

    private fun catchUp() {
        val cu = com.mahdiwafy.capsule.core.ai.CatchUp
        if (isLocked()) {
            IslandRepository.upsert(digestCard("Unlock to Catch Up", "Your catch-up includes message text, so it's hidden on the lock screen.", emptyList(), true))
            expand(DIGEST_ID); return
        }
        // Tapping again while it runs shows the running one; it never starts a second request.
        if (!cu.running) cu.start(ctx)
        if (!digestShown) { digestShown = true; cu.addListener(digestListener) } else renderDigest(cu.state)
        expand(DIGEST_ID)
    }

    // ---- Smart replies (needs an internal AI plugin; not in this build) ----

    // Smart replies need an on-device AI plugin, not in this build (external modules retired).
    override val smartReplies: Boolean get() = false

    override fun suggestReplies(input: ContentBinder.InputState) {
        // No AI engine in this build (smartReplies is false); nothing to suggest.
        input.loading = false; input.suggestions = emptyList()
    }

    private fun endInput() {
        input?.let { i -> if (i.loading) { i.loading = false; com.mahdiwafy.capsule.core.ai.AiGate.release(REPLY_LABEL) } }
        input?.editText?.let { et ->
            ctx.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(et.windowToken, 0)
        }
        input = null
        inputFor = null
        params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        if (attached) applyWindow(root, params, touch = false)
    }

    // ------------------------------------------------------------------ launching

    private fun bgStartOptions() = ActivityOptions.makeBasic().apply {
        if (Build.VERSION.SDK_INT >= 34) {
            @Suppress("DEPRECATION")
            setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        }
    }.toBundle()

    private fun sendPending(pi: PendingIntent): Boolean = try {
        pi.send(ctx, 0, null, null, null, null, bgStartOptions())
        true
    } catch (e: Exception) {
        false
    }

    private fun launch(pi: PendingIntent?, pkg: String) {
        if (pi != null && sendPending(pi)) return
        try {
            ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(it)
            }
        } catch (_: Exception) {
        }
    }
}
