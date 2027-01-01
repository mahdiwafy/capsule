package com.mahdiwafy.capsule.screens

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.IslandRepository
import com.mahdiwafy.capsule.core.Prefs
import com.mahdiwafy.capsule.ui.Themes
import com.mahdiwafy.capsule.ui.tabularNums
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Homepage live mirror + onboarding demo sample only.
 *
 * 1.4.5: customization pages no longer draw a decoy preview in the
 * page — Wafy found it differed from the real phone. Those pages
 * preview in the real island overlay at the punch hole instead
 * (see CustomizePreview).
 */
class IslandPreview(
    ctx: Context,
    private val demo: Boolean = false,
) : FrameLayout(ctx) {

    private val prefs = Prefs(ctx)
    private val pill = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun dpF(v: Float) = (v * resources.displayMetrics.density).roundToInt()
    private val compactHDp get() = 30f * prefs.heightScale

    init {
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF3A2F7A.toInt(), 0xFF1B4A8C.toInt(), 0xFF0F7C8C.toInt()),
        )
        // Capsule corners clip the gradient (1.4.50): 28 top / 12 bottom.
        outlineProvider = object : android.view.ViewOutlineProvider() {
            private val path = android.graphics.Path()
            private val rect = android.graphics.RectF()
            override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
                rect.set(0f, 0f, view.width.toFloat(), view.height.toFloat())
                com.mahdiwafy.capsule.ui.ContinuousPath.build(
                    path, rect, dp(28).toFloat(),
                    topLeft = dp(28).toFloat(), topRight = dp(28).toFloat(),
                    bottomRight = dp(12).toFloat(), bottomLeft = dp(12).toFloat())
                outline.setPath(path)
            }
        }
        clipToOutline = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        render()
    }

    private fun label(t: CharSequence?, sp: Float, color: Int, bold: Boolean = false) = TextView(context).tabularNums().apply {
        text = t; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun islandBg(radiusPx: Float): com.mahdiwafy.capsule.ui.ContinuousDrawable {
        val p = Themes.byId(prefs.theme)
        val alpha = (255 * prefs.opacity * p.bgAlpha).roundToInt().coerceIn(40, 255)
        val d = com.mahdiwafy.capsule.ui.ContinuousDrawable(
            (alpha shl 24) or (p.bg and 0x00FFFFFF), radiusPx)
        when {
            prefs.outline -> d.setStroke(dp(2), 0x99FFFFFF.toInt())
            prefs.hairlineOutline -> d.setStroke(max(1, dpF(1f)), 0x33FFFFFF)
            else -> d.setStroke(0, Color.TRANSPARENT)
        }
        return d
    }

    private fun fg() = Themes.byId(prefs.theme).fg

    fun render() {
        removeAllViews()
        renderLiveOrDemo()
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
                pill.background = com.mahdiwafy.capsule.ui.ContinuousDrawable(Color.BLACK, dp(26).toFloat())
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
                        background = com.mahdiwafy.capsule.ui.ContinuousDrawable(0xFF2C2C2E.toInt(), dp(14).toFloat()) // capsule pill: exact circular (1.4.50)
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
