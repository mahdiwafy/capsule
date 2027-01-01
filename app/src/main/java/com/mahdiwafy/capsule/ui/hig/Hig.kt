package com.mahdiwafy.capsule.ui.hig

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import com.mahdiwafy.capsule.ui.ContinuousDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.R
import com.google.android.material.materialswitch.MaterialSwitch
import com.mahdiwafy.capsule.ui.reserveWidth
import com.mahdiwafy.capsule.ui.tabularNums
import com.google.android.material.slider.Slider

/**
 * Capsule design system (1.1.0): one set of tokens for every screen.
 *
 * Visual language follows Apple's Human Interface Guidelines as a design
 * approach — inset grouped lists, clear type hierarchy, system colours,
 * familiar controls, generous whitespace — implemented natively for Android
 * with Android controls and no Apple assets. Dark/light follow the system
 * through values/ + values-night/; the accent is the same blue everywhere.
 *
 * Tokens: page inset 20dp · section radius 16dp (tile 8dp semantic,
 * row padding 16/11dp is not uniform so exact concentricity on both
 * axes is impossible - see CornerRadius, 1.4.46) · row min-height 52dp ·
 * row padding 16/11dp · icon tile 30dp radius 8dp · section gap 26dp.
 * Copy rule: short labels; a footer/subtitle is at most one short line.
 */
class Hig(val ctx: Context) {

    /**
     * One motion language for the whole settings UI: a single short
     * duration and a front-loaded Apple-style ease-out curve,
     * cubic-bezier(0.22, 1, 0.36, 1) — most of the travel happens in the
     * first third, then a long gentle landing, never any overshoot.
     * Touch response is immediate: the first frame already moves most
     * of the way. Everything (page switch, tab pill, segmented thumb,
     * sheet, tile refresh) uses this; the XML window animations mirror
     * it via @interpolator/capsule_smooth. 240 ms since 1.3.1 — the
     * 1.2.0 pairing (380 ms, cubic-bezier(0.32, 0.72, 0, 1)) felt
     * sluggish and ease-in-out-like by comparison.
     */
    object Motion {
        const val DURATION = 240L
        // Cached: allocating a PathInterpolator per animation (tab pill,
        // every segmented label, every colour fade) was pure churn on
        // the touch path.
        private val curve = PathInterpolator(0.22f, 1f, 0.36f, 1f)
        fun interpolator(): PathInterpolator = curve
    }

    private val argb = ArgbEvaluator()
    private val mediumTypeface: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    /** Cross-fade a colour with the shared curve (selected-state changes). */
    fun animateColor(from: Int, to: Int, apply: (Int) -> Unit) {
        if (from == to) { apply(to); return }
        ValueAnimator.ofObject(argb, from, to).apply {
            duration = Motion.DURATION; interpolator = Motion.interpolator()
            addUpdateListener { apply(it.animatedValue as Int) }
            start()
        }
    }

    object Token {
        const val PAGE_INSET = 20
        const val SECTION_RADIUS = 16
        const val ROW_MIN_HEIGHT = 52
        const val ROW_PAD_H = 16
        const val ROW_PAD_V = 11
        const val TILE = 30
        const val TILE_RADIUS = 8
        const val SECTION_GAP = 26
        /** Bottom padding that clears the floating pill navbar. */
        const val NAV_CLEARANCE = 116
    }

    // ---- palette (values / values-night, follows system dark/light) ----
    fun color(res: Int) = ContextCompat.getColor(ctx, res)
    val bg get() = color(R.color.hig_bg)
    val card get() = color(R.color.hig_card)
    val label get() = color(R.color.hig_label)
    val secondary get() = color(R.color.hig_secondary)
    val separator get() = color(R.color.hig_separator)
    val fill get() = color(R.color.hig_fill)
    val blue get() = color(R.color.hig_blue)
    val blueFill get() = color(R.color.hig_blue_fill)
    val green get() = color(R.color.hig_green)
    val greenFill get() = color(R.color.hig_green_fill)
    val red get() = color(R.color.hig_red)
    val orange get() = color(R.color.hig_orange)

    /** System fill colours for icon tiles (always with white glyphs). */
    object Tile {
        const val BLUE = 0xFF007AFF.toInt(); const val GREEN = 0xFF34C759.toInt(); const val ORANGE = 0xFFFF9500.toInt()
        const val RED = 0xFFFF3B30.toInt(); const val PURPLE = 0xFFAF52DE.toInt(); const val PINK = 0xFFFF2D55.toInt()
        const val INDIGO = 0xFF5856D6.toInt(); const val TEAL = 0xFF30B0C7.toInt(); const val GRAY = 0xFF8E8E93.toInt()
        const val YELLOW = 0xFFFFCC00.toInt(); const val BLACK = 0xFF1C1C1E.toInt()
    }

    fun dp(v: Int) = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()
    fun dp(v: Float) = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    // ---- type scale (sp, follows system font size) ----
    enum class Style(val sp: Float, val weight: Int) {
        LARGE_TITLE(34f, 700), TITLE2(22f, 700), TITLE3(20f, 600), HEADLINE(17f, 600), BODY(17f, 400),
        CALLOUT(16f, 400), SUBHEAD(15f, 400), FOOTNOTE(13f, 400), FOOTNOTE_BOLD(13f, 600),
        CAPTION(12f, 400), CAPTION_BOLD(12f, 600)
    }

    fun text(t: CharSequence?, style: Style = Style.BODY, color: Int = label, lines: Int = Int.MAX_VALUE) = TextView(ctx).tabularNums().apply {
        text = t; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, style.sp)
        typeface = when {
            style.weight >= 700 -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            style.weight >= 600 -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            else -> Typeface.DEFAULT
        }
        if (style == Style.LARGE_TITLE) letterSpacing = -0.02f
        maxLines = lines; if (lines != Int.MAX_VALUE) ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = true
    }

    /** Continuous corners (1.4.48) - the one settings shape. */
    fun rounded(color: Int, radiusDp: Int) = ContinuousDrawable(color, dp(radiusDp).toFloat())

    fun roundedStroke(color: Int, radiusDp: Int, strokeColor: Int, strokeDp: Float = 0.5f) =
        ContinuousDrawable(color, dp(radiusDp).toFloat()).apply {
            setStroke(maxOf(1, dp(strokeDp)), strokeColor)
        }

    private fun ripple(content: Drawable?, radiusDp: Int = 0): Drawable {
        val mask = ContinuousDrawable(0xFFFFFFFF.toInt(), dp(radiusDp).toFloat())
        return RippleDrawable(ColorStateList.valueOf(0x1F808080), content, mask)
    }

    fun mp() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    /** Soft settle for content appearing (tab switch, page switch).
     *  Starts partly visible: alpha 0 read as a dead first frame. */
    fun settle(v: View, fromY: Int = 8) {
        v.animate().cancel()
        v.alpha = 0.35f; v.translationY = dp(fromY).toFloat()
        v.animate().alpha(1f).translationY(0f).setDuration(Motion.DURATION)
            .setInterpolator(Motion.interpolator()).start()
    }

    // ---- page ----

    class Page(val root: View, val column: LinearLayout, val scroll: ScrollView)

    fun page(title: String?, subtitle: String? = null, topPad: Int = 8, bottomPad: Int = Token.NAV_CLEARANCE): Page {
        val scroll = ScrollView(ctx).apply {
            setBackgroundColor(bg); isFillViewport = true; clipToPadding = false
            isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        }
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(Token.PAGE_INSET), dp(topPad), dp(Token.PAGE_INSET), dp(bottomPad))
        }
        scroll.addView(col)
        if (title != null) {
            col.addView(text(title, Style.LARGE_TITLE, lines = 1).apply {
                setPadding(dp(2), dp(10), 0, dp(if (subtitle == null) 4 else 2))
                isAccessibilityHeading = true
            })
            subtitle?.let {
                col.addView(text(it, Style.SUBHEAD, secondary, lines = 1).apply { setPadding(dp(2), 0, dp(2), dp(4)) })
            }
        }
        return Page(scroll, col, scroll)
    }

    // ---- inset grouped section ----

    inner class Section(val container: LinearLayout, val body: LinearLayout) {
        private var rows = 0
        fun add(v: View): View {
            if (rows++ > 0) body.addView(View(ctx).apply { setBackgroundColor(separator) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, dp(0.5f)))
                    .apply { marginStart = dp(if (v.getTag(R.id.hig_indent) == true) 60 else Token.ROW_PAD_H) })
            body.addView(v, mp()); return v
        }
        fun clear() { body.removeAllViews(); rows = 0 }
    }

    fun section(parent: LinearLayout, header: String? = null, footer: CharSequence? = null, action: Pair<String, () -> Unit>? = null): Section {
        val wrap = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(Token.SECTION_GAP), 0, 0) }
        if (header != null || action != null) {
            val h = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM
                setPadding(dp(Token.ROW_PAD_H), 0, dp(8), dp(7))
            }
            h.addView(text(header?.uppercase(), Style.FOOTNOTE_BOLD, secondary, lines = 1).apply {
                letterSpacing = 0.04f; isAccessibilityHeading = true
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            action?.let { (t, f) -> h.addView(link(t, Style.FOOTNOTE) { f() }) }
            wrap.addView(h)
        }
        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(card, Token.SECTION_RADIUS); clipToOutline = true
        }
        wrap.addView(body, mp())
        footer?.let {
            wrap.addView(text(it, Style.FOOTNOTE, secondary, lines = 2).apply {
                setPadding(dp(Token.ROW_PAD_H), dp(7), dp(Token.ROW_PAD_H), 0)
            })
        }
        parent.addView(wrap, mp())
        return Section(wrap, body)
    }

    fun note(parent: LinearLayout, t: CharSequence) =
        parent.addView(text(t, Style.FOOTNOTE, secondary, lines = 2).apply {
            setPadding(dp(Token.ROW_PAD_H), dp(12), dp(Token.ROW_PAD_H), 0)
        })

    // ---- rows ----

    fun tile(iconRes: Int, tileColor: Int, sizeDp: Int = Token.TILE): View = FrameLayout(ctx).apply {
        background = rounded(tileColor, Token.TILE_RADIUS)
        addView(ImageView(ctx).apply {
            setImageResource(iconRes); setColorFilter(0xFFFFFFFF.toInt())
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(dp(sizeDp * 0.62f), dp(sizeDp * 0.62f), Gravity.CENTER))
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    fun iconView(d: Drawable?, sizeDp: Int = Token.TILE): View = ImageView(ctx).apply {
        setImageDrawable(d); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    /** The one row shape: leading icon, title (+ one-line subtitle), value/trailing, chevron. */
    fun row(
        title: CharSequence, subtitle: CharSequence? = null, leading: View? = null, value: CharSequence? = null,
        valueColor: Int = secondary, trailing: View? = null, chevron: Boolean = false, titleColor: Int = label,
        onClick: (() -> Unit)? = null, onLongClick: (() -> Unit)? = null,
    ): LinearLayout {
        val r = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(Token.ROW_MIN_HEIGHT)
            setPadding(dp(Token.ROW_PAD_H), dp(Token.ROW_PAD_V), dp(14), dp(Token.ROW_PAD_V))
            if (onClick != null) { background = ripple(null); setOnClickListener { onClick() }; isClickable = true }
            onLongClick?.let { l -> setOnLongClickListener { l(); true } }
        }
        leading?.let {
            r.addView(it)
            (it.layoutParams as? LinearLayout.LayoutParams)?.marginEnd = dp(14)
            r.setTag(R.id.hig_indent, true)
        }
        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(title, Style.BODY, titleColor, lines = 2))
        subtitle?.let { texts.addView(text(it, Style.FOOTNOTE, secondary, lines = 1).apply { setPadding(0, dp(1), 0, 0) }) }
        r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        value?.let {
            r.addView(text(it, Style.BODY, valueColor, lines = 1).apply {
                setPadding(dp(8), 0, 0, 0); maxWidth = dp(160); gravity = Gravity.END
            })
        }
        trailing?.let { r.addView(it) }
        if (chevron) r.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_chevron); setColorFilter(color(R.color.hig_chevron))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(13), dp(13)).apply { marginStart = dp(6) })
        r.contentDescription = listOfNotNull(title, subtitle, value).joinToString(", ")
        return r
    }

    fun nav(title: CharSequence, iconRes: Int? = null, tileColor: Int = Tile.BLUE, value: CharSequence? = null, subtitle: CharSequence? = null, onClick: () -> Unit) =
        row(title, subtitle, iconRes?.let { tile(it, tileColor) }, value, chevron = true, onClick = onClick)

    /** The one switch: green when on, grey when off, no thumb icon. */
    fun switch(checked: Boolean, description: CharSequence, onChange: (Boolean) -> Unit) = MaterialSwitch(ctx).apply {
        isChecked = checked; contentDescription = description
        thumbIconDrawable = null
        trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(greenFill, color(R.color.hig_switch_off)))
        thumbTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
        trackDecorationTintList = ColorStateList.valueOf(0x00000000)
        setOnCheckedChangeListener { _, c -> onChange(c) }
    }

    fun toggle(title: CharSequence, checked: Boolean, subtitle: CharSequence? = null, iconRes: Int? = null, tileColor: Int = Tile.GREEN, onChange: (Boolean) -> Unit): LinearLayout {
        val sw = switch(checked, title, onChange)
        return row(title, subtitle, iconRes?.let { tile(it, tileColor) }, trailing = sw, onClick = { sw.toggle() }).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    fun action(title: CharSequence, destructive: Boolean = false, onClick: () -> Unit) =
        row(title, titleColor = if (destructive) red else blue, onClick = onClick)

    /** The one slider: accent track, value at the trailing edge. */
    fun slider(title: String, from: Float, to: Float, value: Float, step: Float = 1f, format: (Float) -> String = { it.toInt().toString() }, onChange: (Float) -> Unit): LinearLayout {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(Token.ROW_PAD_H), dp(12), dp(Token.ROW_PAD_H), dp(2))
        }
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(text(title, Style.BODY, lines = 1), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val snapped = SliderLogic.snap(value, from, to, step)
        // Reserve the widest value the range can show (1.4.68):
        // dragging 9 -> 10 -> 100 must not nudge the title.
        val tpl = listOf(format(from), format(to))
            .maxByOrNull { it.length }!!.map { if (it.isDigit()) '8' else it }.joinToString("")
        val v = text(format(snapped), Style.BODY, secondary, lines = 1).reserveWidth(tpl)
        head.addView(v)
        box.addView(head)
        box.addView(Slider(ctx).apply {
            valueFrom = from; valueTo = to; stepSize = step; this.value = snapped
            contentDescription = title; isTickVisible = false; trackStopIndicatorSize = 0
            trackHeight = dp(4)
            trackActiveTintList = ColorStateList.valueOf(blueFill)
            trackInactiveTintList = ColorStateList.valueOf(fill)
            thumbTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
            thumbRadius = dp(13); thumbStrokeColor = ColorStateList.valueOf(0x1A000000); thumbStrokeWidth = dp(0.5f).toFloat()
            haloTintList = ColorStateList.valueOf(0x1F007AFF)
            addOnChangeListener { _, x, _ -> v.text = format(x); onChange(x) }
        }, mp())
        return box
    }

    /**
     * Segmented picker (2–4 short choices): grey track, raised thumb on the
     * selection, thumb glides between segments and the labels cross-fade.
     * Self-updating: tapping moves the thumb in place — callers must NOT
     * rebuild the page on pick, or the glide never runs.
     *
     * Z-order (1.2.0 fix): the thumb carries elevation for its soft shadow,
     * and elevation outranks child order, so at 1.1.0 the opaque thumb drew
     * OVER the selected label and hid its text. The label row now sits at a
     * higher elevation than the thumb, keeping the shadow but never the text
     * underneath it. The thumb colour is its own token: white in light,
     * mid-grey in dark (the card colour was darker than the dark track).
     */
    fun segmented(title: String?, labels: List<String>, selected: Int, onPick: (Int) -> Unit): LinearLayout {
        var current = selected.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(Token.ROW_PAD_H), dp(12), dp(Token.ROW_PAD_H), dp(14))
        }
        title?.let { box.addView(text(it, Style.BODY, lines = 1).apply { setPadding(0, 0, 0, dp(10)) }) }
        val track = FrameLayout(ctx).apply {
            background = rounded(fill, 10) // concentric: thumb 8 + 2dp padding
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
        val thumb = View(ctx).apply {
            background = roundedStroke(color(R.color.hig_segmented_thumb), 8, separator)
            elevation = dp(1).toFloat()
        }
        // Explicit small initial size: a match-parent thumb would stretch
        // the whole track to whatever height the parent offers.
        track.addView(thumb, FrameLayout.LayoutParams(0, dp(32)).apply {
            leftMargin = dp(2); topMargin = dp(2)
        })
        val cells = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            elevation = dp(2).toFloat() // above the thumb: labels are never covered
        }
        fun segWidth() = if (track.width > 0) (track.width - dp(4)) / labels.size.coerceAtLeast(1) else 0
        fun thumbTarget() = (current * segWidth()).toFloat()
        lateinit var texts: List<TextView>
        var previous = current
        fun render(animate: Boolean) {
            texts.forEachIndexed { i, tv ->
                val target = if (i == current) label else secondary
                // Only the two labels that change cross-fade; animating
                // every label allocated an animator per segment per tap.
                if (animate && (i == current || i == previous))
                    animateColor(tv.currentTextColor, target) { tv.setTextColor(it) }
                else tv.setTextColor(target)
                tv.typeface = if (i == current) mediumTypeface else Typeface.DEFAULT
                tv.contentDescription = (title?.plus(": ") ?: "") + labels[i] +
                    if (i == current) ", selected" else ""
            }
            previous = current
            box.contentDescription = listOfNotNull(title, labels.getOrNull(current)).joinToString(", ")
            if (segWidth() > 0) {
                if (animate) thumb.animate().translationX(thumbTarget())
                    .setDuration(Motion.DURATION).setInterpolator(Motion.interpolator()).start()
                else { thumb.animate().cancel(); thumb.translationX = thumbTarget() }
            }
        }
        texts = labels.mapIndexed { i, label ->
            val tv = text(label, Style.SUBHEAD, if (i == current) this.label else secondary, lines = 1).apply {
                gravity = Gravity.CENTER; minimumHeight = dp(32)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                isClickable = true
                setOnClickListener {
                    if (i != current) { current = i; render(animate = true) }
                    onPick(i)
                }
            }
            cells.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            tv
        }
        track.addView(cells, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Size/place the thumb once laid out (and on resize); taps animate it.
        track.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
            val w = (r - l - dp(4)) / labels.size.coerceAtLeast(1)
            val h = cells.height.coerceAtLeast(dp(32))
            if (w > 0 && (thumb.width != w || thumb.height != h)) {
                thumb.layoutParams = FrameLayout.LayoutParams(w, h).apply {
                    leftMargin = dp(2); topMargin = dp(2)
                }
                thumb.translationX = thumbTarget()
            }
        }
        box.addView(track, mp())
        render(animate = false)
        return box
    }

    /** Checkmark trailing view for single-choice rows. */
    fun check() = text("✓", Style.HEADLINE, blue)

    // ---- buttons ----

    fun primary(t: String, onClick: () -> Unit) = TextView(ctx).tabularNums().apply {
        text = t; setTextColor(0xFFFFFFFF.toInt()); setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); gravity = Gravity.CENTER
        minHeight = dp(52); setPadding(dp(16), dp(13), dp(16), dp(13))
        background = ripple(rounded(blueFill, 14), 14)
        setOnClickListener { onClick() }; isClickable = true
    }

    fun link(t: String, style: Style = Style.BODY, onClick: () -> Unit) = TextView(ctx).tabularNums().apply {
        text = t; setTextColor(blue); setTextSize(TypedValue.COMPLEX_UNIT_SP, style.sp)
        gravity = Gravity.CENTER; minHeight = dp(32); minWidth = dp(48); setPadding(dp(8), 0, dp(8), 0)
        background = ripple(null, 8); setOnClickListener { onClick() }; isClickable = true
    }

    fun pill(t: String, iconRes: Int? = null, filled: Boolean = false, onClick: () -> Unit): View {
        val bgCol = if (filled) blueFill else fill
        val fg = if (filled) 0xFFFFFFFF.toInt() else blue
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(38); setPadding(dp(14), 0, dp(14), 0)
            background = ripple(rounded(bgCol, 19), 19)
            iconRes?.let {
                addView(ImageView(ctx).apply {
                    setImageResource(it); setColorFilter(fg)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) })
            }
            addView(text(t, Style.SUBHEAD, fg, lines = 1).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            })
            setOnClickListener { onClick() }; isClickable = true; contentDescription = t
        }
    }

    fun pills(views: List<View>): View = HorizontalScrollView(ctx).apply {
        isHorizontalScrollBarEnabled = false; clipToPadding = false
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(Token.ROW_PAD_H), dp(10), dp(Token.ROW_PAD_H), dp(10))
        }
        views.forEach {
            row.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { marginEnd = dp(8) })
        }
        addView(row)
    }

    fun flow(views: List<View>): View = com.google.android.material.chip.ChipGroup(ctx).apply {
        setPadding(dp(Token.ROW_PAD_H), dp(12), dp(Token.ROW_PAD_H), dp(12))
        chipSpacingHorizontal = dp(8); chipSpacingVertical = dp(8)
        views.forEach { addView(it) }
    }

    fun status(ok: Boolean, okText: String = "On", badText: String = "Set up"): TextView =
        text(if (ok) "✓ $okText" else "$badText ›", Style.BODY, if (ok) green else orange, lines = 1)
}
