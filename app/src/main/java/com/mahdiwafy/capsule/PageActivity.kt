package com.mahdiwafy.capsule

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.mahdiwafy.capsule.screens.IslandPreview
import com.mahdiwafy.capsule.screens.SettingsPages
import com.mahdiwafy.capsule.ui.hig.Hig

/** A Settings sub-page: back button, large title, grouped rows. */
class PageActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_KEY = "key"
        const val LOOK = SettingsPages.PAGE_LOOK; const val SHOWS = SettingsPages.PAGE_SHOWS; const val BEHAVIOUR = SettingsPages.PAGE_BEHAVIOUR
        const val APPS = SettingsPages.PAGE_APPS; const val TOOLS = SettingsPages.PAGE_TOOLS; const val INBOX = SettingsPages.PAGE_INBOX
        const val SMART = SettingsPages.PAGE_SMART; const val POPUPS = SettingsPages.PAGE_POPUPS; const val GESTURES = SettingsPages.PAGE_GESTURES
        const val DIAGNOSTICS = SettingsPages.PAGE_DIAGNOSTICS
        fun open(ctx: Context, key: String) = ctx.startActivity(Intent(ctx, PageActivity::class.java).putExtra(EXTRA_KEY, key))
    }

    private lateinit var pages: SettingsPages
    private lateinit var key: String
    private var preview: IslandPreview? = null

    /** 1.4.4: every customization page pins a decoy island preview above
     *  the scrolling settings, so it stays visible and follows the slider
     *  being dragged live. Null = not a customization page. */
    private fun previewMode(key: String): IslandPreview.Mode? = when (key) {
        SettingsPages.PAGE_LOOK, SettingsPages.PAGE_LOOK_THEME, SettingsPages.PAGE_LOOK_SIZE ->
            IslandPreview.Mode.PORTRAIT
        SettingsPages.PAGE_LOOK_IDLE -> IslandPreview.Mode.IDLE
        SettingsPages.PAGE_LOOK_LANDSCAPE -> IslandPreview.Mode.LANDSCAPE
        SettingsPages.PAGE_LOOK_POPUPS -> IslandPreview.Mode.POPUP
        SettingsPages.PAGE_LOOK_FIT -> IslandPreview.Mode.FIT
        SettingsPages.PAGE_BEHAVIOUR -> IslandPreview.Mode.BEHAVIOUR
        else -> null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        key = intent.getStringExtra(EXTRA_KEY) ?: SettingsPages.PAGE_LOOK
        val hig = Hig(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(hig.bg) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = hig.dp(52); setPadding(hig.dp(16), hig.dp(6), hig.dp(16), 0) }
        val back = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; minimumHeight = hig.dp(40)
            setPadding(hig.dp(10), 0, hig.dp(14), 0); background = hig.rounded(hig.fill, 20)
            addView(ImageView(this@PageActivity).apply { setImageResource(R.drawable.ic_back); setColorFilter(hig.blue) }, LinearLayout.LayoutParams(hig.dp(22), hig.dp(22)))
            addView(hig.text(if (key.startsWith("look_")) "Look" else "Settings", Hig.Style.BODY, hig.blue))
            isClickable = true; contentDescription = "Back"; setOnClickListener { finish() }
        }
        bar.addView(back)
        root.addView(bar, hig.mp())
        val page = hig.page(SettingsPages.TITLES[key] ?: "Settings", topPad = 0, bottomPad = 40)
        previewMode(key)?.let { mode ->
            val pv = IslandPreview(this, mode = mode)
            preview = pv
            val h = when (mode) {
                IslandPreview.Mode.LANDSCAPE -> 168
                IslandPreview.Mode.POPUP -> 148
                IslandPreview.Mode.BEHAVIOUR -> 168
                else -> 120
            }
            root.addView(pv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, hig.dp(h)).apply {
                leftMargin = hig.dp(16); rightMargin = hig.dp(16); topMargin = hig.dp(6)
            })
        }
        root.addView(page.root, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        pages = SettingsPages(this, hig, LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { page.column.addView(it, hig.mp()) }) { focus ->
            preview?.render(focus)
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, i -> val b = i.getInsets(WindowInsetsCompat.Type.systemBars()); v.setPadding(0, b.top, 0, b.bottom); i }
        pages.build(key)
        hig.settle(page.root, fromY = 8)
    }

    override fun onResume() {
        super.onResume()
        if (key == SettingsPages.PAGE_TOOLS || key == SettingsPages.PAGE_DIAGNOSTICS || key == SettingsPages.PAGE_SMART ||
            key == SettingsPages.PAGE_LOOK) pages.build(key)
        preview?.render()
    }
}
