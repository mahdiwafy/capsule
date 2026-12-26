package com.mahdiwafy.capsule.ui.hig

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mahdiwafy.capsule.R

/**
 * Floating pill navbar (1.1.0): a detached capsule above the bottom edge,
 * translucent card fill with a hairline stroke and soft shadow. The selected
 * tab gets a raised pill that springs between tabs. Icon + one-word label,
 * badge only for things that need attention. Host places it with side/bottom
 * margins; page content keeps [Hig.Token.NAV_CLEARANCE] so nothing hides
 * behind it.
 */
class TabBar(private val hig: Hig, private val items: List<Pair<String, Int>>, private val onSelect: (Int) -> Unit) : FrameLayout(hig.ctx) {
    private val icons = mutableListOf<ImageView>()
    private val labels = mutableListOf<TextView>()
    private val badges = mutableListOf<TextView>()
    private val cells = mutableListOf<FrameLayout>()
    private val indicator = View(hig.ctx)
    var selected = -1
        private set

    init {
        // Concentric (1.4.46): indicator pill 54dp/2=27 + 5dp padding
        // = 32dp outer (was 34 outer / 28 inner, gap pinched 1dp).
        background = hig.roundedStroke(hig.color(R.color.hig_bar), 32, hig.separator)
        elevation = hig.dp(10).toFloat()
        clipToOutline = true
        outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        minimumHeight = hig.dp(66)
        setPadding(hig.dp(5), hig.dp(5), hig.dp(5), hig.dp(5))

        indicator.background = hig.rounded(hig.fill, 27)
        addView(indicator, LayoutParams(0, hig.dp(54), Gravity.CENTER_VERTICAL))

        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        items.forEachIndexed { i, (label, icon) ->
            val cell = FrameLayout(context).apply {
                minimumHeight = hig.dp(54)
                background = android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x1F808080), null,
                    hig.rounded(0xFFFFFFFF.toInt(), 27))
                setOnClickListener { if (selected != i) { select(i); onSelect(i) } }
                isClickable = true; contentDescription = label
            }
            val col = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val iv = ImageView(context).apply { setImageResource(icon) }
            col.addView(iv, LinearLayout.LayoutParams(hig.dp(24), hig.dp(24)))
            val tv = hig.text(label, Hig.Style.CAPTION_BOLD, hig.secondary, lines = 1).apply {
                setPadding(0, hig.dp(1), 0, 0); gravity = Gravity.CENTER
            }
            col.addView(tv)
            cell.addView(col, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
            val badge = hig.text("", Hig.Style.CAPTION_BOLD, 0xFFFFFFFF.toInt(), lines = 1).apply {
                gravity = Gravity.CENTER; minWidth = hig.dp(18); setPadding(hig.dp(5), 0, hig.dp(5), 0)
                background = hig.rounded(0xFFFF3B30.toInt(), 9); visibility = View.GONE
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            cell.addView(badge, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, hig.dp(18), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = hig.dp(3); leftMargin = hig.dp(24)
            })
            row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            cells += cell; icons += iv; labels += tv; badges += badge
        }
        addView(row, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        // Only a real width change re-places the indicator; snapping on
        // every layout pass (badge, insets) killed the glide mid-flight.
        var lastWidth = 0
        addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
            if (r - l != lastWidth) { lastWidth = r - l; placeIndicator(animate = false) }
        }
    }

    private fun placeIndicator(animate: Boolean) {
        if (selected < 0 || width == 0) return
        val cellW = (width - paddingLeft - paddingRight) / items.size.coerceAtLeast(1)
        val target = (paddingLeft + selected * cellW).toFloat()
        if (indicator.width != cellW) {
            indicator.layoutParams = LayoutParams(cellW, hig.dp(54), Gravity.CENTER_VERTICAL)
            indicator.translationX = target
        } else if (animate && indicator.translationX != target) {
            indicator.animate().translationX(target).setDuration(Hig.Motion.DURATION)
                .setInterpolator(Hig.Motion.interpolator()).start()
        } else if (!animate) {
            indicator.translationX = target
        }
    }

    fun select(i: Int) {
        val first = selected < 0
        selected = i
        icons.forEachIndexed { k, v ->
            val target = if (k == i) hig.blueFill else hig.color(R.color.hig_gray_fill)
            if (first) v.setColorFilter(target)
            else hig.animateColor(if (k == i) hig.color(R.color.hig_gray_fill) else hig.blueFill, target) {
                v.setColorFilter(it)
            }
            if (k == i && !first) {
                v.animate().cancel()
                v.scaleX = 0.88f; v.scaleY = 0.88f
                v.animate().scaleX(1f).scaleY(1f).setDuration(Hig.Motion.DURATION)
                    .setInterpolator(Hig.Motion.interpolator()).start()
            }
        }
        labels.forEachIndexed { k, v ->
            val target = if (k == i) hig.blue else hig.secondary
            if (first) v.setTextColor(target)
            else hig.animateColor(v.currentTextColor, target) { v.setTextColor(it) }
        }
        cells.forEachIndexed { k, c -> c.isSelected = k == i }
        placeIndicator(animate = !first)
    }

    /** "!" for setup problems, a number for unread items, null to hide. */
    fun badge(i: Int, text: String?) {
        val b = badges[i]
        b.text = text.orEmpty(); b.visibility = if (text == null) View.GONE else View.VISIBLE
        cells[i].contentDescription = items[i].first +
            (text?.let { if (it == "!") ", needs attention" else ", $it new" } ?: "")
    }
}
