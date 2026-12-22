package com.mahdiwafy.capsule.ui.hig

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * Slide-up sheet cards (1.1.0): every choice, picker and confirmation in
 * Capsule rises from the bottom as a card — drag handle, swipe down to
 * dismiss, spring settle — instead of a centre popup dialog. One shape for
 * confirmations, single/multi choice, text entry and progress.
 */
object Sheet {

    enum class Kind { PLAIN, PRIMARY, DESTRUCTIVE }
    data class Action(val label: String, val kind: Kind = Kind.PLAIN, val onClick: () -> Unit = {})

    class Handle(val dialog: BottomSheetDialog, private val messageView: android.widget.TextView?) {
        fun setMessage(t: String) { messageView?.text = t }
        fun dismiss() = dialog.dismiss()
    }

    fun show(
        a: Activity,
        title: String,
        message: String? = null,
        content: View? = null,
        actions: List<Action> = emptyList(),
        cancelLabel: String? = "Cancel",
        cancelable: Boolean = true,
    ): Handle {
        val hig = Hig(a)
        val column = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(hig.dp(20), hig.dp(10), hig.dp(20), hig.dp(20))
        }
        // Drag handle
        column.addView(View(a).apply {
            background = hig.rounded(hig.separator, 3)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(hig.dp(40), hig.dp(5)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = hig.dp(16)
        })
        column.addView(hig.text(title, Hig.Style.HEADLINE, lines = 2).apply {
            gravity = Gravity.CENTER; isAccessibilityHeading = true
        }, hig.mp())
        var messageView: android.widget.TextView? = null
        if (message != null) {
            messageView = hig.text(message, Hig.Style.FOOTNOTE, hig.secondary).apply {
                gravity = Gravity.CENTER; setPadding(hig.dp(8), hig.dp(6), hig.dp(8), 0)
            }
            column.addView(messageView, hig.mp())
        }
        val dialog = BottomSheetDialog(a)
        content?.let { c ->
            val maxH = (a.resources.displayMetrics.heightPixels * 0.55f).toInt()
            val scroll = ScrollView(a).apply {
                isVerticalScrollBarEnabled = false; clipToPadding = false
                addView(c)
            }
            column.addView(scroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = hig.dp(14)
            })
            scroll.post { if (scroll.height > maxH) scroll.layoutParams =
                (scroll.layoutParams as LinearLayout.LayoutParams).apply { height = maxH } }
        }
        // Actions: primary = filled button; plain/destructive = grouped rows.
        val plain = actions.filter { it.kind != Kind.PRIMARY }
        if (plain.isNotEmpty()) {
            val s = hig.section(column)
            plain.forEach { act ->
                s.add(hig.row(act.label, titleColor = if (act.kind == Kind.DESTRUCTIVE) hig.red else hig.blue,
                    onClick = { dialog.dismiss(); act.onClick() }).apply {
                    (getChildAt(0) as? android.widget.TextView)?.gravity = Gravity.CENTER
                })
            }
        }
        actions.firstOrNull { it.kind == Kind.PRIMARY }?.let { act ->
            column.addView(hig.primary(act.label) { dialog.dismiss(); act.onClick() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = hig.dp(14) })
        }
        if (cancelLabel != null) {
            val s = hig.section(column)
            s.add(hig.row(cancelLabel, onClick = { dialog.dismiss() }).apply {
                (getChildAt(0) as? android.widget.TextView)?.apply {
                    gravity = Gravity.CENTER
                    typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
                }
            })
        }
        // Sheet card: grouped-background fill, rounded top corners.
        val cardBg = GradientDrawable().apply {
            setColor(hig.bg)
            cornerRadii = floatArrayOf(
                hig.dp(24).toFloat(), hig.dp(24).toFloat(), hig.dp(24).toFloat(), hig.dp(24).toFloat(),
                0f, 0f, 0f, 0f)
        }
        val root = FrameLayout(a).apply { background = cardBg; addView(column) }
        dialog.setContentView(root)
        dialog.setCancelable(cancelable)
        dialog.setCanceledOnTouchOutside(cancelable)
        dialog.window?.setWindowAnimations(com.mahdiwafy.capsule.R.style.Anim_Capsule_Sheet)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.let {
                it.background = null
                BottomSheetBehavior.from(it).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                    isDraggable = cancelable
                    isHideable = cancelable
                }
                // Spring settle on entry (light overshoot, no bounce loop).
                it.translationY = hig.dp(24).toFloat()
                it.animate().translationY(0f).setDuration(320)
                    .setInterpolator(android.view.animation.OvershootInterpolator(0.7f)).start()
            }
        }
        dialog.show()
        return Handle(dialog, messageView)
    }

    /** Single choice: tap a row to pick and dismiss. */
    fun choices(a: Activity, title: String, items: List<String>, selected: Int = -1, onPick: (Int) -> Unit) {
        val hig = Hig(a)
        val column = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val s = hig.section(column)
        // Rows need the dialog to dismiss; wire through a holder.
        var handle: Handle? = null
        items.forEachIndexed { i, label ->
            s.add(hig.row(label, trailing = if (i == selected) hig.check() else null,
                onClick = { handle?.dismiss(); onPick(i) }).apply {
                contentDescription = label + if (i == selected) ", selected" else ""
            })
        }
        handle = show(a, title, content = column)
    }

    /** Multi choice: toggle rows, confirm with Done. [extra] = e.g. "All". */
    fun multiChoices(
        a: Activity, title: String, items: List<String>, checked: BooleanArray,
        extra: Action? = null, doneLabel: String = "Done", onDone: (BooleanArray) -> Unit,
    ) {
        val hig = Hig(a)
        val state = checked.copyOf()
        val column = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val s = hig.section(column)
        items.forEachIndexed { i, label ->
            val mark = hig.text(if (state[i]) "✓" else "", Hig.Style.HEADLINE, hig.blue)
            s.add(hig.row(label, trailing = mark, onClick = {
                state[i] = !state[i]; mark.text = if (state[i]) "✓" else ""
            }).apply { contentDescription = label })
        }
        show(a, title, content = column, actions = listOfNotNull(
            extra,
            Action(doneLabel, Kind.PRIMARY) { onDone(state) },
        ))
    }
}
