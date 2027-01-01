package com.mahdiwafy.capsule

import android.app.ActivityOptions
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mahdiwafy.capsule.core.NotificationParser
import com.mahdiwafy.capsule.core.inbox.InboxEntry
import com.mahdiwafy.capsule.core.inbox.InboxFilter
import com.mahdiwafy.capsule.core.inbox.InboxStore
import com.mahdiwafy.capsule.ui.dp
import com.mahdiwafy.capsule.ui.tabularNums
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.mahdiwafy.capsule.ui.hig.Sheet
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/** Every notification you received, until you clear it. Search, filter, swipe to clear, tap to open. */
class InboxActivity : AppCompatActivity() {
    companion object { const val EXTRA_CATCH_UP = "catchUp" }

    private var filter = InboxFilter.ALL
    private var search = ""
    private val adapter = Adapter()
    private lateinit var empty: TextView
    private lateinit var count: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(getColor(R.color.hig_bg)); setPadding(dp(20), dp(12), dp(20), 0) }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(dp(20), bars.top + dp(12), dp(20), bars.bottom); insets
        }
        root.addView(TextView(this).tabularNums().apply { text = "Inbox"; setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f); setTypeface(typeface, android.graphics.Typeface.BOLD); letterSpacing = -0.02f; isAccessibilityHeading = true })
        count = TextView(this).tabularNums().apply { alpha = 0.7f; setPadding(0, dp(2), 0, dp(10)) }
        root.addView(count)

        val til = TextInputLayout(this, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply { hint = "Search"; shapeAppearanceModel = com.mahdiwafy.capsule.ui.continuousShape(dp(12).toFloat()) }
        val et = TextInputEditText(til.context).tabularNums()
        til.addView(et); root.addView(til)
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { search = s?.toString().orEmpty(); reload() }
        })

        val chips = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        InboxFilter.entries.forEach { f ->
            chips.addView(Chip(this).tabularNums().apply {
                text = f.label; isCheckable = true; isChecked = f == filter
                // Explicit selected state (1.2.0 audit): filled blue + white
                // text when checked, system fill + label when not — readable
                // in light and dark instead of Material's default container.
                val checked = intArrayOf(android.R.attr.state_checked)
                chipBackgroundColor = android.content.res.ColorStateList(
                    arrayOf(checked, intArrayOf()),
                    intArrayOf(getColor(R.color.hig_blue_fill), getColor(R.color.hig_fill)))
                setTextColor(android.content.res.ColorStateList(
                    arrayOf(checked, intArrayOf()),
                    intArrayOf(0xFFFFFFFF.toInt(), getColor(R.color.hig_label))))
                chipStrokeWidth = 0f; isCheckedIconVisible = false
                shapeAppearanceModel = com.mahdiwafy.capsule.ui.continuousShape(dp(16).toFloat())
                setOnClickListener { filter = f; reload() }
            })
        }
        root.addView(chips)

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).tabularNums().apply {
            text = "Mark Read"; shapeAppearanceModel = com.mahdiwafy.capsule.ui.continuousShape(dp(19).toFloat()); setOnClickListener { InboxStore.markAllRead(this@InboxActivity) }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        actions.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).tabularNums().apply {
            text = "Clear"; shapeAppearanceModel = com.mahdiwafy.capsule.ui.continuousShape(dp(19).toFloat())
            setOnClickListener {
                Sheet.show(this@InboxActivity, "Clear Inbox?", "Saved notifications will be deleted.",
                    actions = listOf(Sheet.Action("Clear", Sheet.Kind.DESTRUCTIVE) {
                        InboxStore.clearAll(this@InboxActivity)
                    }))
            }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(actions)
        val prefs = com.mahdiwafy.capsule.core.Prefs(this)
        if (false) {
            root.addView(MaterialButton(this).tabularNums().apply {
                text = "✨ Catch Me Up"; setOnClickListener { catchUp() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        empty = TextView(this).tabularNums().apply {
            text = "Nothing here yet."
            gravity = Gravity.CENTER; alpha = 0.6f; setPadding(0, dp(60), 0, 0); visibility = View.GONE
        }
        root.addView(empty)

        val list = RecyclerView(this).apply { layoutManager = LinearLayoutManager(this@InboxActivity); adapter = this@InboxActivity.adapter; clipToPadding = false }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun getSwipeDirs(rv: RecyclerView, vh: RecyclerView.ViewHolder) =
                if (adapter.rows.getOrNull(vh.bindingAdapterPosition) is Row.Item) super.getSwipeDirs(rv, vh) else 0
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, t: RecyclerView.ViewHolder) = false
            override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {
                (adapter.rows.getOrNull(vh.bindingAdapterPosition) as? Row.Item)?.let { InboxStore.delete(this@InboxActivity, it.e.id) }
            }
        }).attachToRecyclerView(list)

        setContentView(root)
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_CATCH_UP, false) &&
            false) root.post { catchUp() }
        lifecycleScope.launch { InboxStore.version.collect { reload() } }
    }

    private var sheet: com.google.android.material.bottomsheet.BottomSheetDialog? = null
    private var sheetListener: com.mahdiwafy.capsule.core.ai.CatchUp.Listener? = null

    /**
     * Catch Me Up as a sheet. Starting it while one is already running shows the running one; the
     * sheet can be closed while it works (the island keeps nothing running for it), and Cancel stops it.
     */
    private fun catchUp() {
        val cu = com.mahdiwafy.capsule.core.ai.CatchUp
        if (sheet?.isShowing == true) return
        val hig = com.mahdiwafy.capsule.ui.hig.Hig(this)
        val view = com.mahdiwafy.capsule.screens.CatchUpSheet(this, hig,
            onCancel = { cu.cancel(); sheet?.dismiss() },
            onDone = { sheet?.dismiss() },
            onRetry = { cu.dismiss(); cu.start(this) },
            onMarkRead = { InboxStore.markAllRead(this); Toast.makeText(this, "Marked all as read", Toast.LENGTH_SHORT).show(); sheet?.dismiss() },
            onOpenEngine = { sheet?.dismiss() },
            onOpenSettings = { sheet?.dismiss(); startActivity(Intent(this, PageActivity::class.java).putExtra(PageActivity.EXTRA_KEY, PageActivity.SMART)) },
        )
        val d = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        d.setContentView(view.root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.85f).toInt()))
        d.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        d.behavior.skipCollapsed = true
        // The sheet draws its own rounded background.
        (view.root.parent as? View)?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        val l = com.mahdiwafy.capsule.core.ai.CatchUp.Listener { view.render(it) }
        d.setOnDismissListener {
            cu.removeListener(l); sheetListener = null; sheet = null
            // A finished result is kept for next time only through CatchUp's cache; clear the screen state.
            if (!cu.running) cu.dismiss()
        }
        sheet = d; sheetListener = l
        if (!cu.running) cu.start(this)
        cu.addListener(l)
        d.show()
    }


    override fun onDestroy() { sheetListener?.let { com.mahdiwafy.capsule.core.ai.CatchUp.removeListener(it) }; sheet?.dismiss(); super.onDestroy() }

    private fun reload() {
        lifecycleScope.launch {
            val items = withContext(Dispatchers.IO) { InboxStore.query(this@InboxActivity, filter, search) }
            val unread = items.count { !it.read }
            count.text = "${items.size} notification${if (items.size == 1) "" else "s"} · $unread unread · kept for ${com.mahdiwafy.capsule.core.Prefs(this@InboxActivity).inboxDays} days"
            adapter.submit(items)
            empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun open(e: InboxEntry) {
        InboxStore.markRead(this, e.id)
        val pi = InboxStore.liveIntents[e.key]
        if (pi != null) {
            try {
                val opts = ActivityOptions.makeBasic().apply {
                    if (Build.VERSION.SDK_INT >= 34) {
                        @Suppress("DEPRECATION")
                        setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    }
                }.toBundle()
                pi.send(this, 0, null, null, null, null, opts); return
            } catch (_: Exception) {}
        }
        packageManager.getLaunchIntentForPackage(e.pkg)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            ?: Toast.makeText(this, "Can't open ${e.app}", Toast.LENGTH_SHORT).show()
    }

    private fun copy(e: InboxEntry) {
        val txt = e.otp ?: "${e.title}\n${e.text}"
        getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("notification", txt))
        Toast.makeText(this, if (e.otp != null) "OTP copied" else "Copied", Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------------ list

    private sealed class Row {
        data class Header(val label: String) : Row()
        data class Item(val e: InboxEntry) : Row()
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var rows: List<Row> = emptyList()

        fun submit(items: List<InboxEntry>) {
            val out = ArrayList<Row>(); var lastDay = ""
            items.forEach { e ->
                val day = dayLabel(e.posted)
                if (day != lastDay) { out += Row.Header(day); lastDay = day }
                out += Row.Item(e)
            }
            rows = out
            @Suppress("NotifyDataSetChanged") notifyDataSetChanged()
        }

        override fun getItemCount() = rows.size
        override fun getItemViewType(position: Int) = if (rows[position] is Row.Header) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val v = if (viewType == 0) TextView(parent.context).tabularNums().apply {
                setPadding(dp(4), dp(18), 0, dp(6)); alpha = 0.6f; setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            } else ItemView(parent)
            v.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            return object : RecyclerView.ViewHolder(v) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val r = rows[position]) {
                is Row.Header -> (holder.itemView as TextView).text = r.label.uppercase()
                is Row.Item -> (holder.itemView as ItemView).bind(r.e)
            }
        }
    }

    private inner class ItemView(parent: ViewGroup) : LinearLayout(parent.context) {
        private val icon = ImageView(context)
        private val title = TextView(context).tabularNums().apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f); setTypeface(typeface, android.graphics.Typeface.BOLD); maxLines = 1 }
        private val body = TextView(context).tabularNums().apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f); alpha = 0.8f; maxLines = 3 }
        private val meta = TextView(context).tabularNums().apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f); alpha = 0.55f }
        private val dot = View(context).apply { background = com.mahdiwafy.capsule.ui.circle(0xFF0A84FF.toInt()) }

        init {
            orientation = HORIZONTAL; gravity = Gravity.TOP
            setPadding(dp(4), dp(10), dp(4), dp(10))
            val tv = TypedValue(); context.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true); setBackgroundResource(tv.resourceId)
            addView(icon, LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(12); topMargin = dp(2) })
            val col = LinearLayout(context).apply { orientation = VERTICAL }
            col.addView(meta); col.addView(title); col.addView(body)
            addView(col, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            addView(dot, LayoutParams(dp(8), dp(8)).apply { marginStart = dp(8); topMargin = dp(8) })
        }

        fun bind(e: InboxEntry) {
            icon.setImageDrawable(NotificationParser.appIcon(context, e.pkg))
            meta.text = "${e.app} · ${DateUtils.getRelativeTimeSpanString(e.posted, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)}" +
                (e.otp?.let { " · OTP $it" } ?: "")
            title.text = e.title.ifBlank { e.app }
            body.text = e.text
            body.visibility = if (e.text.isBlank()) View.GONE else View.VISIBLE
            dot.visibility = if (e.read) View.INVISIBLE else View.VISIBLE
            setOnClickListener { open(e) }
            setOnLongClickListener { copy(e); true }
        }
    }

    private fun dayLabel(t: Long): String {
        val now = Calendar.getInstance(); val c = Calendar.getInstance().apply { timeInMillis = t }
        val sameYear = now.get(Calendar.YEAR) == c.get(Calendar.YEAR)
        return when {
            sameYear && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR) -> "Today"
            sameYear && now.get(Calendar.DAY_OF_YEAR) - c.get(Calendar.DAY_OF_YEAR) == 1 -> "Yesterday"
            else -> DateUtils.formatDateTime(this, t, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY)
        }
    }
}
