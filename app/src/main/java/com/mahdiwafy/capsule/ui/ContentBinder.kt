package com.mahdiwafy.capsule.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.media.session.PlaybackState
import android.os.SystemClock
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.ActionStyle
import com.mahdiwafy.capsule.core.Colors
import com.mahdiwafy.capsule.core.IslandAction
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.Kind
import com.mahdiwafy.capsule.core.chronoReserveTemplate
import com.mahdiwafy.capsule.core.chronoText
import com.mahdiwafy.capsule.core.clockReserveTemplate
import com.mahdiwafy.capsule.core.compactReserveTemplate
import com.mahdiwafy.capsule.core.formatClock

/** Builds the compact (pill) and expanded (card) content for an activity. */
class ContentBinder(private val ctx: Context, private val host: Host) {

    interface Host {
        val palette: Palette
        fun hideContent(a: IslandActivity): Boolean
        fun open(a: IslandActivity)
        fun perform(a: IslandActivity, act: IslandAction)
        fun media(a: IslandActivity, cmd: MediaCmd)
        fun tool(id: String)
        fun openInbox(e: com.mahdiwafy.capsule.core.inbox.InboxEntry)
        fun inboxAction(action: String)
        fun addTicker(t: () -> Unit)
        fun submitInput(text: String)
        fun cancelInput()
        /** Smart replies are on and the AI Engine is available. */
        val smartReplies: Boolean
        fun suggestReplies(input: InputState)
        /** Long-press on a tool (plugin tools show that plugin's shortcuts and options). */
        fun toolLongPress(id: String) {}
        /** A row in the "all activities" list was tapped. */
        fun stackPick(id: String) {}
        /** Full-format width template for this chrono (1.4.68
         *  digit-count reserve). The overlay peak-holds it per
         *  activity id so a countdown crossing an hour/minute
         *  magnitude never shrinks the pill. */
        fun chronoReserve(a: IslandActivity): String = chronoReserveTemplate(a)
    }

    enum class MediaCmd { PREV, TOGGLE, NEXT }

    /** [replyTo] = (sender, message) when this is a reply, used for AI suggestions. */
    class InputState(val hint: String, val onSend: (String) -> Unit, val replyTo: Pair<String, String>? = null) {
        var editText: EditText? = null
        var chipRow: LinearLayout? = null
        var suggestions: List<String>? = null
        var loading = false
        var requestId: String? = null
    }

    /** Privacy dot showing left of the camera (1.3.7): compact ringing
     *  caller name reserves room so the dot never sits on the text. */
    var privacyDotVisible = false

    /** Shifts the trailing chrono label toward its pill end by a
     *  px delta (1.4.25): the last digit's right side bearing
     *  changes every second ('1' ink sits far inside its advance,
     *  '8' nearly touches it), so the ticker re-compensates or
     *  the trailing ink margin would breathe by ~1-2dp. The
     *  overlay sets this before bindCompact (portrait: +x;
     *  sidepill: ±y toward the outer end); captured at bind time
     *  so a later notch/sidepill bind cannot steal the ticker. */
    var trailingChronoInkAdjust: ((TextView, Int) -> Unit)? = null

    private fun dp(v: Int) = ctx.dp(v)
    private val pal get() = host.palette

    // ------------------------------------------------------------------ compact

    /** End-aligned compact content (1.4.22, Wafy Word analogy:
     *  rata ujung, not rata tengah): leading aligns to the
     *  leading end, trailing to the trailing end, on island,
     *  sidepill (hosts rotated) and notch alike. The camera
     *  margin is only the minimum distance from the hole,
     *  enforced by the pill length/gap, never the start offset. */
    fun bindCompact(a: IslandActivity, left: FrameLayout, right: FrameLayout, size: Int,
                    notch: Boolean = false) {
        left.removeAllViews(); right.removeAllViews()
        val hidden = host.hideContent(a)
        if (a.kind == Kind.CALL && a.incoming) { bindCompactCall(a, left, right, size, hidden); return }
        // 1.4.58: the landscape notch has no punch-hole in its
        // middle, so its compact row is NOT the portrait split:
        // logo left, title immediately right of it flowing freely
        // across the centre, trailing right-aligned. Portrait and
        // sidepill keep the camera-gap split below, unchanged.
        if (notch) { bindCompactNotch(a, left, right, size, hidden); return }
        left.addView(leading(a, size), FrameLayout.LayoutParams(size, size,
            Gravity.START or Gravity.CENTER_VERTICAL))

        val trailing: View = when {
            a.kind == Kind.MEDIA -> EqualizerView(ctx).apply { color = a.accent; playing = a.isPlaying }
                .also { right.addView(it, FrameLayout.LayoutParams((size * 0.85f).toInt(), (size * 0.7f).toInt(),
                Gravity.END or Gravity.CENTER_VERTICAL)) }
            a.kind == Kind.PROGRESS -> {
                val ring = ProgressRing(ctx).apply { color = a.accent; progress = a.progress; indeterminate = a.indeterminate || a.progress < 0 }
                right.addView(ring, FrameLayout.LayoutParams((size * 0.8f).toInt(), (size * 0.8f).toInt(),
                    Gravity.END or Gravity.CENTER_VERTICAL))
                ring
            }
            a.chronoBase > 0 -> {
                val tv = label(chronoText(a), a.accent, 14f, bold = true).apply {
                    tag = "morph-title"
                    // 1.4.68: reserve the full format (call/stopwatch
                    // 8:88:88, timer 88:88+) end-aligned, so digit
                    // count changes never resize the pill.
                    reserveWidth(host.chronoReserve(a))
                }
                val adjust = trailingChronoInkAdjust
                val initialBearing = InkBounds.textRightBearingPx(tv)
                host.addTicker {
                    tv.text = chronoText(a)
                    adjust?.invoke(tv,
                        InkBounds.textRightBearingPx(tv) - initialBearing)
                }
                right.addView(tv, trailingParams()); tv
            }
            else -> {
                val txt = if (hidden) (a.appLabel ?: "Message") else (a.compactText ?: a.title)
                val color = when (a.kind) {
                    Kind.MESSAGE, Kind.NOTE, Kind.GENERIC, Kind.NAVIGATION, Kind.LIVE -> pal.fg
                    else -> a.accent
                }
                label(txt, color, 13f, bold = true).apply {
                    tag = "morph-title"; gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    // Charging/battery percent etc: reserve 888%.
                    compactReserveTemplate(txt)?.let { reserveWidth(it) }
                }.also { right.addView(it, trailingParams()) }
            }
        }
        trailing.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }


    /**
     * Compact notch (1.4.58, Wafy 2026-12-30): no camera gap in
     * the middle of the top edge, so nothing is split or mirrored
     * — identical in ROTATION_90 and ROTATION_270, like the
     * expanded notch. [left] is one row: logo, then the title
     * directly beside it (weight 1, ellipsizes only at its right
     * end). [right] holds only the trailing element (Answer,
     * chrono, equalizer, progress ring, amount), right-aligned
     * by the overlay's host layout; empty when the title itself
     * is the trailing label of the portrait split.
     */
    private fun bindCompactNotch(a: IslandActivity, left: FrameLayout, right: FrameLayout,
                                 size: Int, hidden: Boolean) {
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(leading(a, size), LinearLayout.LayoutParams(size, size))
        val titleColor = when {
            notchTrailingText(a, hidden) != null || a.kind == Kind.MEDIA ||
                a.kind == Kind.PROGRESS || a.chronoBase > 0 -> pal.fg
            a.kind == Kind.MESSAGE || a.kind == Kind.NOTE || a.kind == Kind.GENERIC ||
                a.kind == Kind.NAVIGATION || a.kind == Kind.LIVE -> pal.fg
            else -> a.accent
        }
        row.addView(label(notchTitleText(a, hidden), titleColor, 13f, bold = true).apply {
            tag = "morph-title"; gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(8)
        })
        left.addView(row, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
            Gravity.CENTER_VERTICAL))

        val trailing: View? = when {
            a.kind == Kind.MEDIA -> EqualizerView(ctx).apply { color = a.accent; playing = a.isPlaying }
                .also { right.addView(it, FrameLayout.LayoutParams((size * 0.85f).toInt(), (size * 0.7f).toInt(),
                    Gravity.END or Gravity.CENTER_VERTICAL)) }
            a.kind == Kind.PROGRESS -> {
                val ring = ProgressRing(ctx).apply { color = a.accent; progress = a.progress; indeterminate = a.indeterminate || a.progress < 0 }
                right.addView(ring, FrameLayout.LayoutParams((size * 0.8f).toInt(), (size * 0.8f).toInt(),
                    Gravity.END or Gravity.CENTER_VERTICAL))
                ring
            }
            a.chronoBase > 0 -> {
                val tv = label(chronoText(a), a.accent, 14f, bold = true).apply {
                    tag = "morph-title"; reserveWidth(host.chronoReserve(a))
                }
                val adjust = trailingChronoInkAdjust
                val initialBearing = InkBounds.textRightBearingPx(tv)
                host.addTicker {
                    tv.text = chronoText(a)
                    adjust?.invoke(tv,
                        InkBounds.textRightBearingPx(tv) - initialBearing)
                }
                right.addView(tv, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.END or Gravity.CENTER_VERTICAL)); tv
            }
            else -> notchTrailingText(a, hidden)?.let { txt ->
                label(txt, a.accent, 13f, bold = true).apply {
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    compactReserveTemplate(txt)?.let { reserveWidth(it) }
                }.also { right.addView(it, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.END or Gravity.CENTER_VERTICAL)) }
            }
        }
        trailing?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    companion object {
        /**
         * The text that flows beside the logo in the compact
         * notch (1.4.58). When a distinct trailing element exists
         * (media/progress/chrono glyph, or a system/live amount
         * in [IslandActivity.compactText]) the title itself
         * flows; otherwise the compact label the portrait split
         * put on the right is the title.
         */
        fun notchTitleText(a: IslandActivity, hidden: Boolean): CharSequence = when {
            a.kind == Kind.CALL && a.incoming ->
                if (hidden) (a.appLabel ?: "Call") else a.title
            hidden -> a.appLabel ?: "Message"
            a.kind == Kind.MEDIA || a.kind == Kind.PROGRESS || a.chronoBase > 0 -> a.title
            notchTrailingText(a, hidden) != null -> a.title
            else -> a.compactText ?: a.title
        }

        /**
         * A text trailing element for the compact notch: the
         * compact label only when it says something the title
         * does not (payment amount, live score) — never a repeat
         * of the title, never while content is hidden.
         */
        fun notchTrailingText(a: IslandActivity, hidden: Boolean): CharSequence? {
            if (hidden || a.kind == Kind.MEDIA || a.kind == Kind.PROGRESS || a.chronoBase > 0) return null
            if (a.kind != Kind.SYSTEM && a.kind != Kind.LIVE) return null
            val txt = a.compactText?.takeIf { it.isNotBlank() } ?: return null
            return if (txt.toString() == a.title.toString()) null else txt
        }

        /** True when the compact notch has a right-aligned trailing element. */
        fun notchHasTrailing(a: IslandActivity, hidden: Boolean): Boolean =
            (a.kind == Kind.CALL && a.incoming) || a.kind == Kind.MEDIA ||
                a.kind == Kind.PROGRESS || a.chronoBase > 0 ||
                notchTrailingText(a, hidden) != null
    }

    /**
     * Compact ringing call: avatar + caller name on the left of the camera gap and
     * ONE green answer pill on the right, labelled like the expanded button
     * (a bare checkmark was not clear enough; two buttons felt cramped).
     * Swipe up on the compact call SILENCES it (1.4.63, overlay
     * gesture); declining is the expanded card's own button.
     * Tapping the body expands, where the
     * full answer + decline buttons live.
     */
    private fun bindCompactCall(a: IslandActivity, left: FrameLayout, right: FrameLayout, size: Int, hidden: Boolean) {
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(leading(a, size), LinearLayout.LayoutParams(size, size))
        val name = if (hidden) (a.appLabel ?: "Call") else a.title
        if (a.silenced) {
            // 1.4.63: clearly silent, still ringing — bell-off +
            // "Silenced" beside the (dimmed) caller, Answer stays.
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            col.addView(label(name, pal.fg2, 13f, bold = true).apply { tag = "morph-title" })
            val sil = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            }
            sil.addView(ImageView(ctx).apply {
                setImageResource(R.drawable.ic_bell_off); setColorFilter(Colors.RED)
            }, LinearLayout.LayoutParams(dp(12), dp(12)))
            sil.addView(label("Silenced", Colors.RED, 11f, bold = true).apply {
                setPadding(dp(3), 0, 0, 0)
            })
            col.addView(sil)
            row.addView(col,
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(8); if (privacyDotVisible) marginEnd = dp(14)
                })
        } else {
            row.addView(label(name, pal.fg, 13f, bold = true).apply { tag = "morph-title" },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(8); if (privacyDotVisible) marginEnd = dp(14)
                })
        }
        left.addView(row, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER_VERTICAL))

        val answer = a.actions.firstOrNull { it.style == ActionStyle.POSITIVE }
        val btns = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        if (answer != null) {
            // Green pill with the action's own label ("Jawab"/"Answer"), like the
            // expanded button. Never truncated: the caller name ellipsizes instead.
            val b = TextView(ctx).tabularNums().apply {
                text = answer.title?.toString()?.takeIf { it.isNotBlank() } ?: "Answer"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                // Width follows the label plus comfortable padding; a large
                // fixed minimum forced the text itself to clip ("Answe").
                minWidth = dp(88)
                setPadding(dp(20), 0, dp(20), 0)
                // Capsule: radius exactly half the height (1.4.46).
                background = rounded(Colors.GREEN, size / 2f)
                // No ripple foreground: its mask covered the label in renders.
                contentDescription = text
                tag = "morph-answer"
                setOnClickListener { host.perform(a, answer) }
            }
            btns.addView(b, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, size))
        }
        if (answer == null) {
            btns.addView(label("Call", a.accent, 13f, bold = true))
        }
        right.addView(btns, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.END or Gravity.CENTER_VERTICAL))
    }

    /**
     * Trailing compact content is hard-bounded to the right slot
     * (1.4.0): MATCH_PARENT width with end gravity inside the label, so
     * a long title ellipsizes at the slot's left edge — which is the
     * camera-gap edge — and can never run behind the punch-hole. The
     * old WRAP_CONTENT label measured past its slot on long titles
     * ("GDGOC UNES..." disappearing behind the camera).
     */
    /**
     * Ellipsize trailing text character-wise to fill [slotWidthPx]
     * and anchor it at the slot START (camera side), 1.4.28:
     * Android's own ellipsize can leave slack (word-boundary
     * break, or the capped 120dp extent narrower than the slot)
     * and end-aligned text puts all slack on the camera side —
     * Wafy's long Telegram notification first word shifted away
     * from the hole while WhatsApp/hotspot sat right. Truncated
     * text now starts exactly at the camera margin and its
     * ellipsis ends at the end margin. Returns false (text and
     * end alignment untouched) when the text already fits.
     */
    fun ellipsizeTrailingToSlot(tv: TextView, slotWidthPx: Int): Boolean {
        val text = tv.text?.toString().orEmpty()
        if (text.isEmpty() || slotWidthPx <= 0) return false
        if (tv.paint.fixedDigitsWidthPx(text) <= slotWidthPx) return false
        val ellipsis = "\u2026"
        var lo = 0; var hi = text.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (tv.paint.fixedDigitsWidthPx(text.substring(0, mid) + ellipsis) <= slotWidthPx) lo = mid
            else hi = mid - 1
        }
        var cut = lo
        while (cut > 0 && Character.isHighSurrogate(text[cut - 1])) cut--
        tv.text = text.substring(0, cut).trimEnd() + ellipsis
        tv.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        return true
    }

    private fun trailingParams() = FrameLayout.LayoutParams(
        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL
    )

    /** Round image (album art / avatar) or icon for the left side of the pill. */
    private fun leading(a: IslandActivity, size: Int): View {
        val iv = ImageView(ctx).apply { tag = "morph-leading" }
        when {
            // A recycled artwork bitmap draws blank forever (and the
            // render sig does not change); fall back to icon/letter.
            a.image != null && !a.image.isRecycled && !host.hideContent(a) -> {
                iv.setImageBitmap(a.image)
                iv.scaleType = ImageView.ScaleType.CENTER_CROP
                iv.clipRound(if (a.kind == Kind.MEDIA) size * com.mahdiwafy.capsule.core.CornerRadius.artwork(1f) else -1f)
            }
            a.icon != null && a.tintIcon -> {
                iv.setImageDrawable(a.icon.copy())
                iv.setColorFilter(a.accent)
                iv.setPadding(size / 10, size / 10, size / 10, size / 10)
            }
            a.icon != null -> {
                iv.setImageDrawable(a.icon.copy())
                iv.clipRound(-1f)
            }
            else -> {
                iv.setImageBitmap(letterAvatar(a.title, a.accent, size))
            }
        }
        return iv
    }

    // ------------------------------------------------------------------ expanded

    fun buildExpanded(a: IslandActivity, topPad: Int, input: InputState?): View {
        val hidden = host.hideContent(a)
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), topPad, dp(14), dp(14))
            // 1.4.62: the expanded root MUST claim the host's full
            // width itself. The overlay adds it to the locked-width
            // expandedHost with no LayoutParams, so it used to get
            // WRAP_CONTENT: the header's weight-1 text column then
            // measured against an at-most/wrap parent and collapsed
            // to one character ("ppppp" stacked vertically, title
            // and icon squeezed out, only the full-width Open row
            // survived — Wafy screenshot 15:21). MATCH_PARENT here
            // makes the header row exact-width in every host.
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT)
        }

        // Header: artwork | title + text | accessory
        val header = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val big = dp(44)
        header.addView(leading(a, big), LinearLayout.LayoutParams(big, big))
        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val title = if (hidden) (a.appLabel ?: "New message") else a.title
        val body = if (hidden) "Unlock to view" else a.text
        texts.addView(label(title, pal.fg, 16f, bold = true).apply { tag = "morph-title" },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        if (!hidden && a.lines.size > 1) {
            // Chat thread: last few messages stacked, newest brightest.
            a.lines.forEachIndexed { i, line ->
                val newest = i == a.lines.lastIndex
                texts.addView(
                    label(line, if (newest) pal.fg else pal.fg2, 14f, maxLines = 2),
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                        .apply { if (i > 0) topMargin = dp(3) },
                )
            }
        } else if (!body.isNullOrBlank()) {
            texts.addView(label(body, pal.fg2, 14f, maxLines = when (a.kind) { Kind.MESSAGE, Kind.GENERIC, Kind.NOTE -> 8; else -> 3 }),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        if (a.kind == Kind.CALL && a.incoming && a.silenced) {
            // 1.4.63: expanded ringing card states the silence
            // plainly; Answer/Decline actions below stay live.
            val sil = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            }
            sil.addView(ImageView(ctx).apply {
                setImageResource(R.drawable.ic_bell_off); setColorFilter(Colors.RED)
            }, LinearLayout.LayoutParams(dp(14), dp(14)))
            sil.addView(label("Silenced — still ringing", Colors.RED, 13f, bold = true).apply {
                setPadding(dp(4), 0, 0, 0)
            })
            texts.addView(sil, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(2) })
        }
        header.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10); marginEnd = dp(6) })

        when {
            a.kind == Kind.MEDIA -> header.addView(
                EqualizerView(ctx).apply { color = a.accent; playing = a.isPlaying },
                LinearLayout.LayoutParams(dp(22), dp(18))
            )
            a.chronoBase > 0 -> {
                val tv = label(chronoText(a), a.accent, 24f, bold = true)
                    .reserveWidth(host.chronoReserve(a))
                host.addTicker { tv.text = chronoText(a) }
                header.addView(tv)
            }
            a.kind == Kind.PROGRESS && a.progress >= 0 -> header.addView(
                label("${(a.progress * 100).toInt()}%", a.accent, 20f, bold = true)
                    .reserveWidth(com.mahdiwafy.capsule.core.PERCENT_RESERVE))
            a.image != null && !a.image.isRecycled && a.icon != null && !a.tintIcon -> header.addView(
                ImageView(ctx).apply { setImageDrawable(a.icon.copy()) }, LinearLayout.LayoutParams(dp(20), dp(20))
            )
        }
        col.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Media controls
        if (a.kind == Kind.MEDIA && a.media != null) {
            col.addView(mediaSection(a), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        } else if (a.progress >= 0) {
            col.addView(LineProgress(ctx).apply { color = a.accent; progress = a.progress },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(5)).apply { topMargin = dp(12) })
        }

        // Inline input (quick reply / note) or action buttons
        if (input != null) {
            if (input.replyTo != null && host.smartReplies) {
                val chips = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                input.chipRow = chips
                fillReplyChips(input, a.accent)
                col.addView(android.widget.HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false; addView(chips) },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36)).apply { topMargin = dp(10) })
            }
            col.addView(inputRow(input, a.accent), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(12) })
        } else {
            val canOpen = a.contentIntent != null || a.packageName != ctx.packageName
            val base = if (hidden) emptyList() else a.actions
            // 1.4.58: a call shows its original notification
            // actions as-is (Discord Hang Up/Unmute/Deafen), no
            // generic "Open" appended or third action truncated;
            // WhatsApp shows Reply only. Everything else keeps
            // the explicit "Open" so tapping the island can be
            // used just to preview (ExpandedActionLogic).
            val acts = com.mahdiwafy.capsule.core.ExpandedActionLogic.select(
                a.kind, a.packageName, base, canOpen && a.onTap == null,
                IslandAction("Open", onClick = { host.open(a) }))
            if (acts.isNotEmpty() && a.kind != Kind.MEDIA) {
                val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                acts.forEach { act ->
                    row.addView(actionButton(act, a), LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
                }
                col.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
            }
        }
        return col
    }

    private fun mediaSection(a: IslandActivity): View {
        val c = a.media!!
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val bar = LineProgress(ctx).apply { color = pal.fg }
        box.addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)))
        val times = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val elapsed = label("0:00", pal.fg3, 11f)
        val remain = label("", pal.fg3, 11f)
        times.addView(elapsed, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        times.addView(remain)
        box.addView(times, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })

        val tick = {
            val st = c.playbackState
            val dur = c.metadata?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            if (st != null && dur > 0) {
                var pos = st.position
                if (st.state == PlaybackState.STATE_PLAYING) {
                    pos += ((SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
                }
                pos = pos.coerceIn(0, dur)
                bar.progress = pos.toFloat() / dur
                // Reserve the track's full magnitude (88:88 min,
                // 8:88:88 for hour-long) so 9:59 -> 10:00 and the
                // remaining countdown never shift the row.
                val tpl = clockReserveTemplate(dur)
                elapsed.reserveWidth(tpl, Gravity.START)
                remain.reserveWidth("-$tpl")
                elapsed.text = formatClock(pos)
                remain.text = "-" + formatClock(dur - pos)
            }
        }
        tick(); host.addTicker(tick)

        val controls = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun btn(res: Int, cmd: MediaCmd, sz: Int) = ImageView(ctx).apply {
            setImageResource(res); setColorFilter(pal.fg)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = rippleContinuous(sz / 2f)
            clipRound(-1f) // exact circle: media transport buttons
            contentDescription = cmd.name
            setOnClickListener { host.media(a, cmd) }
        }.also { controls.addView(it, LinearLayout.LayoutParams(sz, sz).apply { marginStart = dp(14); marginEnd = dp(14) }) }
        btn(R.drawable.ic_prev, MediaCmd.PREV, dp(44))
        btn(if (a.isPlaying) R.drawable.ic_pause else R.drawable.ic_play, MediaCmd.TOGGLE, dp(52))
        btn(R.drawable.ic_next, MediaCmd.NEXT, dp(44))
        box.addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        return box
    }

    private fun actionButton(act: IslandAction, a: IslandActivity?, heightDp: Int = 36): View = TextView(ctx).tabularNums().apply {
        text = act.title
        setTextColor(if (act.style == ActionStyle.NORMAL) pal.fg else Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        val bg = when (act.style) {
            ActionStyle.POSITIVE -> Colors.GREEN
            ActionStyle.NEGATIVE -> Colors.RED
            ActionStyle.NORMAL -> pal.surface
        }
        // Bottom row of the expanded card: continuous
        // concentric 34-14=20dp nominal (1.4.48; extent caps
        // at half height, no pill cap, no flat chop).
        background = rounded(bg, dp(com.mahdiwafy.capsule.core.CornerRadius.nested(34f, 14f).toInt()).toFloat())
        clipToOutline = true
        tag = when (act.style) {
            ActionStyle.POSITIVE -> "morph-answer"
            ActionStyle.NEGATIVE -> "morph-decline"
            ActionStyle.NORMAL -> null
        }
        foreground = rippleContinuous(dp(20).toFloat())
        setOnClickListener { if (a != null) host.perform(a, act) else act.onClick?.invoke() }
    }

    /** "✨ Suggest" chip, then the suggested replies (tap one to put it in the text field). */
    fun fillReplyChips(input: InputState, accent: Int) {
        val row = input.chipRow ?: return
        row.removeAllViews()
        fun chip(t: String, highlight: Boolean, onClick: (() -> Unit)?) = TextView(ctx).tabularNums().apply {
            text = t; setTextColor(if (highlight) Color.WHITE else pal.fg); setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END; maxWidth = dp(220)
            gravity = Gravity.CENTER; setPadding(dp(12), 0, dp(12), 0)
            background = rounded(if (highlight) accent else pal.surface, dp(16).toFloat()) // pill: 32dp chip / 2
            onClick?.let { c -> setOnClickListener { c() } }
        }.also { row.addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)).apply { marginEnd = dp(6) }) }
        val list = input.suggestions
        when {
            input.loading -> chip("✨ Thinking…", false, null)
            list == null -> chip("✨ Suggest replies", true) { host.suggestReplies(input) }
            list.isEmpty() -> chip("✨ No ideas, try again", false) { host.suggestReplies(input) }
            else -> list.forEach { s -> chip(s, false) { input.editText?.let { et -> et.setText(s); et.setSelection(et.text.length) } } }
        }
    }

    private fun inputRow(input: InputState, accent: Int): View {
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val et = EditText(ctx).tabularNums().apply {
            hint = input.hint
            setHintTextColor(pal.fg3)
            setTextColor(pal.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            background = rounded(pal.surface, dp(22).toFloat()) // pill: 44dp row / 2
            clipToOutline = true
            setPadding(dp(16), 0, dp(16), 0)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            isSingleLine = true
            setOnEditorActionListener { v, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) { host.submitInput(v.text.toString()); true } else false
            }
        }
        input.editText = et
        row.addView(et, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        val send = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_send); setColorFilter(Color.WHITE)
            background = circle(accent); setPadding(dp(10), dp(10), dp(10), dp(10))
            contentDescription = "Send"
            setOnClickListener { host.submitInput(et.text.toString()) }
        }
        row.addView(send, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(8) })
        val close = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_close); setColorFilter(pal.fg3)
            setPadding(dp(10), dp(10), dp(10), dp(10)); contentDescription = "Cancel"
            setOnClickListener { host.cancelInput() }
        }
        row.addView(close, LinearLayout.LayoutParams(dp(40), dp(44)))
        return row
    }

    // ------------------------------------------------------------------ tools panel

    /** A tool cell as the overlay resolved it (built-in or app shortcut). */
    class ToolCell(val id: String, val label: String, val icon: Drawable?, val tint: Boolean, val active: Boolean)

    /** One information card on the one-page panel (weather, next agenda). */
    class InfoCard(val iconRes: Int, val title: String, val subtitle: String, val accent: Int, val onClick: () -> Unit)

    /**
     * One-page panel (poni34; rearranged 1.3.1 for a phone whose left
     * screen edge is damaged): information that never needs a tap —
     * weather and next agenda, stacked — lives on the LEFT, and
     * everything you slide or tap lives on the RIGHT: the vertical
     * volume pill beside the info cards, and the tool grid below it
     * shifted into the right portion of the card. Shake opens this
     * panel by default (Settings -> Behaviour -> Shake -> Volume
     * slider style); long-press opens the same panel. Landscape poni:
     * shorter info/slider row, tool grid full width (the panel floats
     * centre-screen there, away from the damaged edge).
     */
    fun buildTools(topPad: Int, info: List<InfoCard>, cells: List<ToolCell>, landscape: Boolean, input: InputState?, volume: View? = null): View {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), topPad, dp(12), dp(12))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT)
        }
        if (input != null) {
            col.addView(label("Capsule tools", pal.fg3, 12f).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            col.addView(inputRow(input, Colors.YELLOW), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)).apply { topMargin = dp(12) })
            return col
        }
        // Info left, volume pill right, one row.
        val mainRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val infoCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        info.forEachIndexed { i, card ->
            infoCol.addView(infoCard(card, fillHeight = true),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    if (i > 0) topMargin = dp(8)
                })
        }
        mainRow.addView(infoCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        if (volume != null) {
            // The volume pill is one reused view: when the cached panel is
            // rebuilt (new weather/agenda, tools, theme) it is still a child
            // of the previous panel. Re-adding it without detaching first
            // crashed the accessibility service on every rebuild (1.3.2,
            // Galaxy A51: prewarm -> panel info load -> rebuild -> FATAL
            // "child already has a parent", service marked crashed).
            (volume.parent as? ViewGroup)?.removeView(volume)
            // Thin slider columns 48dp wide (1.3.5); container wraps
            // one, or two (media + in-call) during a call.
            mainRow.addView(volume, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
                .apply { marginStart = dp(8) })
        }
        // 1.3.2: info+slider row 252dp -> 196dp portrait (168 -> 140 landscape).
        col.addView(mainRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(if (landscape) 140 else 196)))
        // Tools: right portion in portrait, full width in landscape.
        val grid = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        if (cells.isEmpty()) {
            grid.addView(label("No tools yet — add some in the app under Capsule tools", pal.fg2, 13f, maxLines = 2).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
        } else {
            val cols = if (landscape) 8 else 3
            cells.chunked(cols).forEach { chunk ->
                val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
                chunk.forEach { c -> row.addView(toolButton(c) { host.tool(c.id) }.apply { setOnLongClickListener { host.toolLongPress(c.id); true } },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)) }
                repeat(cols - chunk.size) { row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f)) }
                grid.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
            }
        }
        if (landscape) {
            col.addView(grid, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        } else {
            val toolsRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            // Left spacer mirrors the info column: tappable tools stay
            // clear of the damaged left edge, under the slider side.
            toolsRow.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
            toolsRow.addView(grid, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f)
                .apply { marginStart = dp(8) })
            col.addView(toolsRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        return col
    }

    private fun infoCard(card: InfoCard, fillHeight: Boolean = false): View {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            if (fillHeight) gravity = Gravity.CENTER_VERTICAL
            // Continuous concentric with the panel card:
            // 34dp outer - 12dp panel padding = 22dp (1.4.48).
            background = rounded(pal.surface, dp(com.mahdiwafy.capsule.core.CornerRadius.panelInfoCard().toInt()).toFloat())
            clipToOutline = true
            foreground = rippleContinuous(dp(22).toFloat())
            setPadding(dp(12), dp(10), dp(12), dp(10))
            minimumHeight = dp(64)
            isClickable = true
            contentDescription = "${card.title}. ${card.subtitle}"
            setOnClickListener { card.onClick() }
        }
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(ImageView(ctx).apply {
            setImageResource(card.iconRes); setColorFilter(card.accent)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(20), dp(20)))
        head.addView(label(card.title, pal.fg, 15f, bold = true, maxLines = 2),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
        box.addView(head)
        if (card.subtitle.isNotBlank()) box.addView(label(card.subtitle, pal.fg2, 12f, maxLines = 2),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        return box
    }

    /** Mini inbox in the expanded island: latest conversations, then "Clear all" / "See all". */
    fun buildInbox(topPad: Int, entries: List<com.mahdiwafy.capsule.core.inbox.InboxEntry>, unread: Int, locked: Boolean): View {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), topPad, dp(18), dp(18))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT)
        }
        col.addView(label(if (unread > 0) "Inbox · $unread unread" else "Inbox", pal.fg3, 12f).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        when {
            locked -> col.addView(label("Unlock to see your notifications", pal.fg2, 14f).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
            entries.isEmpty() -> col.addView(label("You're all caught up", pal.fg2, 14f).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
            else -> entries.forEach { e ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(7), 0, dp(7))
                    setOnClickListener { host.openInbox(e) }
                }
                val iv = ImageView(ctx).apply { setImageDrawable(com.mahdiwafy.capsule.core.NotificationParser.appIcon(ctx, e.pkg)); clipRound(-1f) }
                row.addView(iv, LinearLayout.LayoutParams(dp(30), dp(30)))
                val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                texts.addView(label(e.title.ifBlank { e.app }, pal.fg, 14.5f, bold = !e.read))
                texts.addView(label(e.otp?.let { "OTP $it · ${e.text}" } ?: e.text, pal.fg2, 13f))
                row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(8) })
                row.addView(label(android.text.format.DateUtils.getRelativeTimeSpanString(e.posted, System.currentTimeMillis(),
                    android.text.format.DateUtils.MINUTE_IN_MILLIS, android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE), pal.fg3, 11.5f))
                col.addView(row)
            }
        }
        val acts = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        if (!locked && entries.isNotEmpty()) {
            acts.addView(actionButton(IslandAction("Clear all", style = ActionStyle.NORMAL, onClick = { host.inboxAction("clear") }), null, heightDp = 40),
                LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(8) })
        }
        acts.addView(actionButton(IslandAction("See all", onClick = { host.inboxAction("all") }), null, heightDp = 40), LinearLayout.LayoutParams(0, dp(40), 1f))
        col.addView(acts, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        return col
    }

    /**
     * Touch and hold the circle: every running activity (up to [rows]), the one in the island
     * marked, "and N more" when the list is cut. Tap a row to switch to it and see its card.
     */
    fun buildStack(topPad: Int, rows: List<IslandActivity>, currentId: String?, total: Int): View {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), topPad, dp(18), dp(18))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT)
        }
        col.addView(label("$total Activities", pal.fg3, 12f).apply {
            gravity = Gravity.CENTER
            isAccessibilityHeading = true
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        rows.forEach { a ->
            val hidden = host.hideContent(a)
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(48)
                setPadding(0, dp(6), 0, dp(6))
                setOnClickListener { host.stackPick(a.id) }
                contentDescription = buildString {
                    append(a.title)
                    if (!hidden && !a.text.isNullOrBlank()) append(". ").append(a.text)
                    if (a.id == currentId) append(". In the island")
                }
            }
            row.addView(leading(a, dp(30)), LinearLayout.LayoutParams(dp(30), dp(30)))
            val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(label(a.title, pal.fg, 14.5f, bold = true))
            val sub = if (hidden) "Unlock to see" else (a.text ?: a.compactText ?: "")
            if (sub.isNotBlank()) texts.addView(label(sub, pal.fg2, 13f))
            row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(8) })
            if (a.id == currentId) row.addView(View(ctx).apply { background = circle(a.accent) }, LinearLayout.LayoutParams(dp(8), dp(8)))
            col.addView(row)
        }
        if (total > rows.size) col.addView(label("and ${total - rows.size} more", pal.fg3, 12f).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        return col
    }

    private fun toolButton(c: ToolCell, onClick: () -> Unit): View {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setOnClickListener { onClick() }
            contentDescription = c.label
        }
        val iv = ImageView(ctx).apply {
            setImageDrawable(c.icon)
            if (c.tint) setColorFilter(if (c.active) Color.BLACK else pal.fg)
            background = circle(if (c.active) Colors.YELLOW else pal.surface)
            val pad = if (c.tint) dp(11) else dp(7)
            setPadding(pad, pad, pad, pad)
        }
        // 1.3.2: tool icon 48dp -> 42dp.
        box.addView(iv, LinearLayout.LayoutParams(dp(42), dp(42)))
        box.addView(label(c.label, pal.fg2, 11f), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        return box
    }

    // ------------------------------------------------------------------ helpers

    fun bubbleIcon(a: IslandActivity, size: Int): View = leading(a, size)

    /** Larger text in pop-ups (Settings → Look → Pop-ups, 2.4). Applies while [expanded] builds a card. */
    var expandedScale = 1f
    private var scale = 1f

    /** Build a pop-up's content with the pop-up text size. */
    fun expanded(build: ContentBinder.() -> View): View { scale = expandedScale; try { return build() } finally { scale = 1f } }

    // ------------------------------------------------------------------ info pill (2.4)

    /** One item each side of the camera when nothing is running (time, battery…). */
    fun bindIdle(l: com.mahdiwafy.capsule.core.IdleInfo.Cell?, r: com.mahdiwafy.capsule.core.IdleInfo.Cell?, left: FrameLayout, right: FrameLayout, size: Int) {
        left.removeAllViews(); right.removeAllViews()
        l?.let { left.addView(idleCell(it, size), FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL)) }
        r?.let { right.addView(idleCell(it, size, alignEnd = true), trailingParams()) }
    }

    private fun idleCell(c: com.mahdiwafy.capsule.core.IdleInfo.Cell, size: Int, alignEnd: Boolean = false): View {
        val color = when { c.warn -> Colors.RED; c.good -> Colors.GREEN; else -> pal.fg }
        // 1.4.23: the trailing idle cell sits in a MATCH_PARENT
        // host (trailingParams), so the row itself must end-align
        // its children — before, they left-aligned inside the
        // full-width row and the trailing end margin was the
        // whole leftover slot, not the end pad like leading.
        val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = (if (alignEnd) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        c.icon?.let { ic ->
            val res = when (ic) {
                com.mahdiwafy.capsule.core.IdleInfo.Icon.BATTERY -> R.drawable.ic_battery
                com.mahdiwafy.capsule.core.IdleInfo.Icon.BOLT -> R.drawable.ic_bolt
                com.mahdiwafy.capsule.core.IdleInfo.Icon.ALARM -> R.drawable.ic_alarm
                com.mahdiwafy.capsule.core.IdleInfo.Icon.BELL -> R.drawable.ic_bell
                com.mahdiwafy.capsule.core.IdleInfo.Icon.WIFI -> R.drawable.ic_wifi
                com.mahdiwafy.capsule.core.IdleInfo.Icon.MOBILE -> R.drawable.ic_signal
                com.mahdiwafy.capsule.core.IdleInfo.Icon.OFFLINE -> R.drawable.ic_wifi_off
            }
            val s = (size * 0.62f).toInt()
            row.addView(ImageView(ctx).apply { setImageDrawable(ContextCompat.getDrawable(ctx, res)); setColorFilter(color) }, LinearLayout.LayoutParams(s, s))
        }
        if (c.text.isNotEmpty()) row.addView(label(c.text, color, 13f, bold = true).apply {
            if (c.icon != null) setPadding(dp(3), 0, 0, 0)
            // Full-format slot (88:88 / 888% / 88+), end-aligned on
            // the trailing side, start-aligned leading.
            c.reserve?.let { reserveWidth(it, if (alignEnd) Gravity.END else Gravity.START) }
        })
        return row
    }

    private fun label(text: CharSequence, color: Int, sp: Float, bold: Boolean = false, maxLines: Int = 1) =
        TextView(ctx).tabularNums().apply {
            this.text = text
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * scale)
            if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
            this.maxLines = maxLines
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            setLineSpacing(0f, 1.1f)
        }

    private fun Drawable.copy(): Drawable = constantState?.newDrawable()?.mutate() ?: this
}
