package com.mahdiwafy.capsule.screens

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mahdiwafy.capsule.core.IdleInfo
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.core.VolumeLogic
import com.mahdiwafy.capsule.ui.Themes
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The top of a phone with the island on it.
 *
 * LIVE (homepage) mirrors what the real island shows right now; DEMO is the
 * onboarding sample. The customize modes are a decoy pill pinned at the top
 * of every customization page (1.4.4): it is always visible while a slider
 * is dragged and follows the control being customized — dragging Minimum
 * width makes the decoy exactly that minimum, Maximum width exactly that
 * maximum, poni width/length resize the landscape poni, dot sliders move
 * and resize the privacy dot, and so on. [render] takes the prefs key of
 * the control that just changed so the decoy can show that dimension.
 */
class IslandPreview(
    ctx: Context,
    private val demo: Boolean = false,
    private val mode: Mode = if (demo) Mode.DEMO else Mode.LIVE,
) : FrameLayout(ctx) {

    enum class Mode { LIVE, DEMO, PORTRAIT, LANDSCAPE, POPUP, FIT, IDLE, BEHAVIOUR }

    private val prefs = Prefs(ctx)
    private var focusKey: String? = null
    private val pill = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun dpF(v: Float) = (v * resources.displayMetrics.density).roundToInt()

    init {
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF3A2F7A.toInt(), 0xFF1B4A8C.toInt(), 0xFF0F7C8C.toInt()),
        ).apply {
            cornerRadii = floatArrayOf(
                dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(), dp(28).toFloat(),
                dp(12).toFloat(), dp(12).toFloat(), dp(12).toFloat(), dp(12).toFloat(),
            )
        }
        clipToOutline = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        render()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (mode != Mode.LIVE && mode != Mode.DEMO && w > 0) render()
    }

    private fun label(t: CharSequence?, sp: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        text = t; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    /** Re-render; [focus] is the prefs key just changed (decoy follows it). */
    fun render(focus: String? = null) {
        if (focus != null) focusKey = focus
        removeAllViews()
        when (mode) {
            Mode.LIVE, Mode.DEMO -> renderLiveOrDemo()
            Mode.LANDSCAPE -> renderLandscape()
            Mode.POPUP -> renderPopup()
            Mode.BEHAVIOUR -> renderBehaviour()
            Mode.PORTRAIT, Mode.FIT, Mode.IDLE -> renderPortrait()
        }
    }

    // ---- shared decoy geometry (nominal dp, mirrors IslandOverlay) ----
    private val compactHDp get() = 30f * prefs.heightScale
    private val compactWDp get() = compactHDp * 2.6f * prefs.widthScale
    private val minBoundDp get() = if (prefs.pillMinWidthDp > 0) prefs.pillMinWidthDp.toFloat() else compactWDp
    private val maxBoundDp get() = prefs.pillMaxWidthDp.toFloat()

    /** Decoy pill width: exact min/max while those sliders move, else the
     *  sample message width clamped into the user bounds (as on the phone). */
    private fun decoyPillWDp(): Float = when (focusKey) {
        Prefs.PILL_MIN_WIDTH -> max(minBoundDp, 28f)
        Prefs.PILL_MAX_WIDTH -> maxBoundDp
        else -> (250f * prefs.widthScale).coerceIn(min(minBoundDp, maxBoundDp), maxBoundDp)
    }

    private fun islandBg(radiusPx: Float, landscape: Boolean = false): GradientDrawable {
        val p = Themes.byId(prefs.theme)
        val d = GradientDrawable()
        when {
            prefs.calibrate && mode == Mode.FIT -> d.setColor(0xCCFF3B30.toInt())
            landscape -> d.setColor(Color.BLACK)
            else -> {
                val alpha = (255 * prefs.opacity * p.bgAlpha).roundToInt().coerceIn(40, 255)
                d.setColor((alpha shl 24) or (p.bg and 0x00FFFFFF))
            }
        }
        d.cornerRadius = radiusPx
        when {
            prefs.outline && !landscape -> d.setStroke(dp(2), 0x99FFFFFF.toInt())
            prefs.hairlineOutline -> d.setStroke(max(1, dpF(1f)), 0x33FFFFFF)
            else -> d.setStroke(0, Color.TRANSPARENT)
        }
        return d
    }

    private fun fg() = Themes.byId(prefs.theme).fg

    private fun place(v: View, wPx: Int, hPx: Int, cxPx: Float, cyPx: Float) {
        addView(v, LayoutParams(max(1, wPx), max(1, hPx), Gravity.TOP or Gravity.START).apply {
            leftMargin = (cxPx - wPx / 2f).roundToInt(); topMargin = (cyPx - hPx / 2f).roundToInt()
        })
    }

    private fun circleView(sizePx: Int, color: Int, text: String? = null, textColor: Int = Color.WHITE): View =
        if (text == null) View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
        } else label(text, max(9f, sizePx / resources.displayMetrics.density * 0.42f), textColor, true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
        }

    // ---- portrait decoy (Size / Theme / Fit / Idle) ----
    private fun renderPortrait() {
        if (width == 0) { post { render() }; return }
        val widthDp = width / resources.displayMetrics.density
        val s = (widthDp / 450f).coerceIn(0.6f, 0.95f) // max-width decoy (420dp) still fits
        val cx = width / 2f + dpF(prefs.offsetX * s)
        val holeDp = 16f + prefs.holeAdjust / 3f
        contentDescription = "Preview of the island with your current size settings"

        if (mode == Mode.IDLE && prefs.idleStyle != IdleInfo.Style.INFO) {
            // Hidden / camera-only idle: just the hole (calibrate shows it red).
            val d = dpF(max(holeDp, 6f) * s)
            place(circleView(d, if (prefs.calibrate) 0xCCFF3B30.toInt() else Color.BLACK),
                d, d, width / 2f, dpF(34f).toFloat())
            return
        }

        val hDp = compactHDp
        val wDp = if (mode == Mode.IDLE)
            (compactWDp + compactHDp * 3.4f * prefs.widthScale)
                .coerceIn(min(minBoundDp, maxBoundDp), maxBoundDp)
        else decoyPillWDp()
        val wPx = dpF(wDp * s); val hPx = dpF(hDp * s)
        val cy = dpF(20f) + hPx / 2f + dpF(prefs.offsetY * s)

        val decoy = FrameLayout(context).apply {
            background = islandBg(hPx / 2f * prefs.roundness)
            clipToOutline = true
        }
        // Avatar left of the camera, text right of it (ellipsizes in-slot).
        val avatar = dpF(hDp * 0.74f * s)
        decoy.addView(circleView(avatar, 0xFF25D366.toInt(), "P"),
            LayoutParams(avatar, avatar, Gravity.START or Gravity.CENTER_VERTICAL).apply {
                leftMargin = dpF(hDp * 0.18f * s)
            })
        val text = if (mode == Mode.IDLE) "12:30        82%" else "WhatsApp"
        decoy.addView(label(text, 13f * s + 2f, fg(), true).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL },
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                leftMargin = wPx / 2 + dpF(14f * s); rightMargin = dpF(hDp * 0.35f * s)
            })
        place(decoy, wPx, hPx, cx, cy)

        // Camera hole, centred in the pill; size follows Camera hole size.
        val holePx = dpF(max(holeDp, 6f) * s)
        place(View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(0xFF101014.toInt())
                setStroke(max(1, dpF(1f)), 0x66FFFFFF)
            }
        }, holePx, holePx, cx, cy)

        // Privacy dot decoy: snug left of the hole + user offset/size, always shown here.
        val dotPx = dpF(prefs.privacyDotSizeDp * s)
        place(circleView(dotPx, 0xFF30D158.toInt()), dotPx, dotPx,
            cx - holePx / 2f - dpF(2f * s) - dotPx / 2f + dpF(prefs.privacyDotOffsetXDp * s),
            cy + dpF(prefs.privacyDotOffsetYDp * s))

        // Queue circle beside the pill, following Circle size.
        val circlePx = dpF(hDp * prefs.circleSizeScale * s)
        val circleCx = min(cx + wPx / 2f + dpF(6f * s) + circlePx / 2f, width - circlePx / 2f - dpF(4f))
        place(FrameLayout(context).apply { background = islandBg(circlePx / 2f) }.also {
            val inner = dpF(hDp * 0.5f * prefs.circleSizeScale * s)
            it.addView(circleView(inner, 0xFF0A84FF.toInt(), "♪"),
                LayoutParams(inner, inner, Gravity.CENTER))
        }, circlePx, circlePx, circleCx, cy)
    }

    // ---- landscape decoy (poni + side pill + circles) ----
    private fun renderLandscape() {
        if (width == 0) { post { render() }; return }
        val widthDp = width / resources.displayMetrics.density
        val s = (widthDp / 480f).coerceIn(0.65f, 1f)
        contentDescription = "Preview of the landscape poni with your current size settings"

        val poniHDp = compactHDp * 0.82f * prefs.poniLengthScale
        val floor = max(150f, if (prefs.pillMinWidthDp > 0) prefs.pillMinWidthDp.toFloat() else 0f)
        val cap = min(300f, maxBoundDp)
        val poniWDp = when (focusKey) {
            Prefs.PILL_MIN_WIDTH -> max(floor, 28f)
            Prefs.PILL_MAX_WIDTH -> cap
            else -> (200f * prefs.poniWidthScale).coerceIn(min(floor, cap), cap)
        }
        val wPx = dpF(poniWDp * s); val hPx = dpF(poniHDp * s)
        val cx = width / 2f
        val poni = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                val r = hPx / 2f
                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
                if (prefs.hairlineOutline) setStroke(max(1, dpF(1f)), 0x33FFFFFF)
            }
            clipToOutline = true
        }
        val avatar = dpF(poniHDp * 0.74f * s)
        poni.addView(circleView(avatar, 0xFF25D366.toInt(), "P"),
            LayoutParams(avatar, avatar, Gravity.START or Gravity.CENTER_VERTICAL).apply { leftMargin = dpF(12f * s) })
        poni.addView(label("WhatsApp", 13f * s + 2f, Color.WHITE, true).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL },
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                leftMargin = avatar + dpF(20f * s); rightMargin = dpF(14f * s)
            })
        // Flush with the top edge, like the real poni.
        addView(poni, LayoutParams(wPx, hPx, Gravity.TOP or Gravity.START).apply {
            leftMargin = (cx - wPx / 2f).roundToInt(); topMargin = 0
        })

        // Queue circles aligned with the poni, following poni length + circle size.
        val circlePx = dpF(poniHDp * prefs.circleSizeScale * s)
        for (side in listOf(-1, 1)) {
            val ccx = (cx + side * (wPx / 2f + dpF(6f * s) + circlePx / 2f))
                .coerceIn(circlePx / 2f + dpF(4f), width - circlePx / 2f - dpF(4f))
            place(FrameLayout(context).apply { background = islandBg(circlePx / 2f, landscape = true) }.also {
                val inner = dpF(poniHDp * 0.5f * prefs.circleSizeScale * s)
                it.addView(circleView(inner, 0xFF0A84FF.toInt(), "♪"), LayoutParams(inner, inner, Gravity.CENTER))
            }, circlePx, circlePx, ccx, hPx / 2f)
        }

        // Side pill at the camera edge, following Side pill size; dot above its hole.
        val sideWDp = (compactHDp * 0.82f + 4f) * prefs.sidePillScale
        val sideHDp = 104f * prefs.sidePillScale
        val sideWPx = dpF(sideWDp * s); val sideHPx = dpF(sideHDp * s)
        val sideCx = dpF(10f) + sideWPx / 2f
        val sideCy = height / 2f + dpF(16f)
        place(FrameLayout(context).apply { background = islandBg(sideWPx / 2f, landscape = true) },
            sideWPx, sideHPx, sideCx, sideCy)
        val holePx = dpF(16f * s)
        place(circleView(holePx, 0xFF101014.toInt()), holePx, holePx, sideCx, sideCy)
        val dotPx = dpF(prefs.privacyDotSizeDp * s)
        place(circleView(dotPx, 0xFF30D158.toInt()), dotPx, dotPx,
            sideCx + dpF(prefs.privacyDotOffsetXDp * s),
            sideCy - holePx / 2f - dpF(2f * s) - dotPx / 2f + dpF(prefs.privacyDotOffsetYDp * s))
    }

    // ---- pop-up decoy (expanded card) ----
    private fun renderPopup() {
        if (width == 0) { post { render() }; return }
        val widthDp = width / resources.displayMetrics.density
        val s = (widthDp / 400f).coerceIn(0.7f, 1f)
        contentDescription = "Preview of the pop-up card with your current settings"
        val marginDp = when (prefs.popupWidth) { 0 -> 40f; 2 -> 10f; else -> 20f }
        val wPx = width - dpF(marginDp * 2 * s)
        val hPx = dpF(104f * s)
        val card = FrameLayout(context).apply {
            background = islandBg(dpF(26f * s) * prefs.roundness.coerceAtLeast(0.3f))
            clipToOutline = true
        }
        val big = if (prefs.popupLargeText) 1.18f else 1f
        val avatar = dpF(38f * s)
        card.addView(circleView(avatar, 0xFF25D366.toInt(), "P"),
            LayoutParams(avatar, avatar, Gravity.START or Gravity.TOP).apply {
                leftMargin = dpF(14f * s); topMargin = dpF(14f * s)
            })
        card.addView(label("Priya", 15f * big, fg(), true),
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.TOP).apply {
                leftMargin = dpF(62f * s); topMargin = dpF(14f * s)
            })
        card.addView(label("Dinner at 7? I booked the table", 13f * big, Themes.byId(prefs.theme).fg2),
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.TOP).apply {
                leftMargin = dpF(62f * s); rightMargin = dpF(14f * s); topMargin = dpF(38f * s)
            })
        place(card, wPx, hPx, width / 2f, dpF(14f) + hPx / 2f)
    }

    // ---- behaviour decoy (volume style) ----
    private fun renderBehaviour() {
        if (width == 0) { post { render() }; return }
        val widthDp = width / resources.displayMetrics.density
        val s = (widthDp / 420f).coerceIn(0.65f, 0.95f)
        contentDescription = "Preview of the volume slider style"
        val hPx = dpF(compactHDp * s); val wPx = dpF(decoyPillWDp() * s)
        place(FrameLayout(context).apply { background = islandBg(hPx / 2f * prefs.roundness) },
            wPx, hPx, width / 2f, dpF(16f) + hPx / 2f)
        val holePx = dpF(16f * s)
        place(circleView(holePx, 0xFF101014.toInt()), holePx, holePx, width / 2f, dpF(16f) + hPx / 2f)

        val trackY = height - dpF(34f)
        when (prefs.volumeSliderStyle) {
            VolumeLogic.Style.SYSTEM -> {
                val w = dpF(240f * s)
                place(View(context).apply {
                    background = GradientDrawable().apply { setColor(0x55FFFFFF); cornerRadius = dpF(3f).toFloat() }
                }, w, dpF(6f), width / 2f, trackY.toFloat())
                place(circleView(dpF(20f), Color.WHITE), dpF(20f), dpF(20f), width / 2f + dpF(30f * s), trackY.toFloat())
            }
            VolumeLogic.Style.DYNAMIC_ISLAND -> {
                val w = dpF(264f * s); val h = dpF(44f * s)
                val box = FrameLayout(context).apply { background = islandBg(h / 2f) }
                box.addView(View(context).apply {
                    background = GradientDrawable().apply { setColor(0xFF0A84FF.toInt()); cornerRadius = dpF(3f).toFloat() }
                }, LayoutParams(dpF(140f * s), dpF(6f), Gravity.START or Gravity.CENTER_VERTICAL).apply { leftMargin = dpF(44f * s) })
                place(box, w, h, width / 2f, trackY.toFloat())
            }
            VolumeLogic.Style.PANEL -> {
                val w = dpF(280f * s); val h = dpF(76f * s)
                val box = FrameLayout(context).apply { background = islandBg(dpF(24f * s).toFloat()) }
                val vw = dpF(36f * s); val vh = dpF(60f * s)
                box.addView(FrameLayout(context).apply { background = islandBg(vw / 2f) },
                    LayoutParams(vw, vh, Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dpF(10f * s) })
                place(box, w, h, width / 2f, trackY.toFloat())
            }
        }
    }

    // ---- homepage live / onboarding demo (pre-1.4.4 behaviour) ----
    private fun renderLiveOrDemo() {
        pill.removeAllViews()
        addView(pill, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = dp(10) })
        val a: IslandActivity? = if (demo) null else IslandRepository.activities.value.values.maxByOrNull { it.priority }
        when {
            demo -> {
                pill.orientation = LinearLayout.VERTICAL
                pill.setPadding(dp(16), dp(14), dp(16), dp(14))
                pill.background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(26).toFloat() }
                val head = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                head.addView(label("P", 15f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF25D366.toInt()) }
                }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(10) })
                val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                col.addView(label("Priya", 15f, Color.WHITE, true))
                col.addView(label("Dinner at 7? I booked the table", 13f, 0xFFAEAEB2.toInt()))
                head.addView(col)
                pill.addView(head)
                val acts = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
                listOf("Reply", "Mark read", "Open").forEach { t ->
                    acts.addView(label(t, 13f, Color.WHITE).apply {
                        gravity = Gravity.CENTER; setPadding(dp(14), dp(6), dp(14), dp(6))
                        background = GradientDrawable().apply { setColor(0xFF2C2C2E.toInt()); cornerRadius = dp(16).toFloat() }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) })
                }
                pill.addView(acts)
                contentDescription = "Example: the island showing a message from Priya with Reply, Mark read and Open"
            }
            a != null -> {
                pill.orientation = LinearLayout.HORIZONTAL
                pill.setPadding(dp(10), dp(6), dp(14), dp(6))
                pill.minimumHeight = dpF(compactHDp * 0.9f)
                pill.background = islandBg(dpF(compactHDp) / 2f * prefs.roundness)
                a.icon?.let { d ->
                    pill.addView(ImageView(context).apply {
                        setImageDrawable(d.constantState?.newDrawable()?.mutate() ?: d)
                        if (a.tintIcon) setColorFilter(a.accent)
                    }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) })
                }
                pill.addView(label(a.compactText ?: a.title, 13f, fg(), true).apply {
                    maxWidth = dp(min(prefs.pillMaxWidthDp, 260))
                })
                contentDescription = "The island now shows: ${a.title}"
            }
            else -> {
                pill.orientation = LinearLayout.HORIZONTAL
                pill.setPadding(0, 0, 0, 0)
                pill.minimumHeight = 0
                pill.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.BLACK) }
                pill.addView(FrameLayout(context), LinearLayout.LayoutParams(dp(14), dp(14)))
                contentDescription = "Nothing is running, so the island is hidden in the camera hole"
            }
        }
    }
}
