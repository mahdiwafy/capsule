package com.mahdiwafy.capsule

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.mahdiwafy.capsule.core.CustomizePreview
import com.mahdiwafy.capsule.core.CustomizePreviewLogic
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

    /** 1.4.5: every customization page previews in the REAL island
     *  overlay at the phone's punch hole (no in-page drawing — it
     *  differed from the real phone). Null = not a customization page. */
    private fun previewMode(key: String): CustomizePreview.Mode? = when (key) {
        SettingsPages.PAGE_LOOK, SettingsPages.PAGE_LOOK_THEME, SettingsPages.PAGE_LOOK_SIZE ->
            CustomizePreview.Mode.PORTRAIT
        SettingsPages.PAGE_LOOK_IDLE -> CustomizePreview.Mode.IDLE
        SettingsPages.PAGE_LOOK_LANDSCAPE -> CustomizePreview.Mode.LANDSCAPE
        SettingsPages.PAGE_LOOK_POPUPS -> CustomizePreview.Mode.POPUP
        SettingsPages.PAGE_LOOK_FIT -> CustomizePreview.Mode.FIT
        SettingsPages.PAGE_BEHAVIOUR -> CustomizePreview.Mode.BEHAVIOUR
        else -> null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        key = intent.getStringExtra(EXTRA_KEY) ?: SettingsPages.PAGE_LOOK
        // 1.4.9 EMERGENCY: auto-rotate on the Landscape page is
        // DISABLED. 1.4.7 added sensorLandscape and the page crashed /
        // was inaccessible on Wafy's real phone; 1.4.8's configChanges
        // fix did not cure it (still crashing 2026-12-24). Settings
        // access beats a real-landscape preview: the page opens in the
        // phone's current orientation and the preview uses forced
        // landscape geometry exactly as 1.4.5/1.4.6 did (no crash).
        // Do not re-enable without proof on a real One UI phone.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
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
        root.addView(page.root, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        pages = SettingsPages(this, hig, LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { page.column.addView(it, hig.mp()) }) { focus ->
            CustomizePreview.update(focus)
        }
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, i -> val b = i.getInsets(WindowInsetsCompat.Type.systemBars()); v.setPadding(0, b.top, 0, b.bottom); i }
        safeBuild()
        hig.settle(page.root, fromY = 8)
    }

    /** Opening a customization page must never crash the app
     *  (1.4.9): a page-build or preview failure leaves the page
     *  shell standing instead of taking Settings down. */
    private fun safeBuild() {
        if (!::pages.isInitialized) return
        try { pages.build(key) } catch (t: Throwable) { /* fail-soft */ }
    }

    private fun safePreviewStart() {
        try { previewMode(key)?.let { CustomizePreview.start(it) } }
        catch (t: Throwable) { /* fail-soft: no preview, page still works */ }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Manual rotation handled in place (configChanges): rebuild
        // rows for the new bounds and re-assert the preview.
        safeBuild()
        safePreviewStart()
    }

    override fun onResume() {
        super.onResume()
        // 1.4.9: never force an orientation (see onCreate). The
        // Landscape preview uses forced landscape geometry in the
        // overlay, as 1.4.5/1.4.6 did.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (key == SettingsPages.PAGE_TOOLS || key == SettingsPages.PAGE_DIAGNOSTICS || key == SettingsPages.PAGE_SMART ||
            key == SettingsPages.PAGE_LOOK) safeBuild()
        // Preview in the real overlay while this page is in front.
        safePreviewStart()
    }

    override fun onPause() {
        // Leaving the page / app background: preview disappears and
        // the real island state is restored by the overlay. No
        // orientation is ever forced (1.4.9), so nothing to reset.
        try { if (previewMode(key) != null) CustomizePreview.stop() }
        catch (t: Throwable) { /* fail-soft */ }
        super.onPause()
    }
}
