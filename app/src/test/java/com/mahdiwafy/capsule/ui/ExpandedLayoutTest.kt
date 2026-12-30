package com.mahdiwafy.capsule.ui

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mahdiwafy.capsule.R
import com.mahdiwafy.capsule.core.IslandActivity
import com.mahdiwafy.capsule.core.Kind
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.4.62 regression (Wafy screenshot 2026-12-30 15:21): the
 * auto-expanded card was blank black with the body text stacked one
 * character per line ("ppppp" vertical) and only the Open button
 * full width. The overlay adds the expanded content to the
 * locked-width host with NO LayoutParams; the root used to default
 * to WRAP_CONTENT, so the header's weight-1 text column measured
 * against a wrap parent and collapsed to one character. The root
 * now claims MATCH_PARENT itself — this test adds it exactly like
 * the overlay does (no params) and asserts real text width.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class ExpandedLayoutTest {
    private class FakeHost(override val palette: Palette) : ContentBinder.Host {
        override fun hideContent(a: IslandActivity) = false
        override fun open(a: IslandActivity) {}
        override fun perform(a: IslandActivity, act: com.mahdiwafy.capsule.core.IslandAction) {}
        override fun media(a: IslandActivity, cmd: ContentBinder.MediaCmd) {}
        override fun tool(id: String) {}
        override fun openInbox(e: com.mahdiwafy.capsule.core.inbox.InboxEntry) {}
        override fun inboxAction(action: String) {}
        override fun addTicker(t: () -> Unit) {}
        override fun submitInput(text: String) {}
        override fun cancelInput() {}
        override val smartReplies = false
        override fun suggestReplies(input: ContentBinder.InputState) {}
    }

    private fun textsIn(v: View, out: MutableList<TextView> = mutableListOf()): List<TextView> {
        if (v is TextView) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) textsIn(v.getChildAt(i), out)
        return out
    }

    @Test fun expandedMessageTextColumnFillsHostWidth() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val themed = ContextThemeWrapper(ctx, R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        val a = IslandActivity(
            id = "msg:1", kind = Kind.MESSAGE, packageName = "com.whatsapp",
            title = "Wawa PTI 26", text = "ppppp halo ini pesan panjang untuk uji lebar teks",
            appLabel = "WhatsApp", peek = true,
        )
        val hostW = (393 * 2) - 32 // ~expanded width at xhdpi minus margins
        val host = FrameLayout(themed)
        val content = binder.buildExpanded(a, 64, null)
        host.addView(content) // exactly like the overlay: no LayoutParams
        host.measure(
            View.MeasureSpec.makeMeasureSpec(hostW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST))
        host.layout(0, 0, host.measuredWidth, host.measuredHeight)

        assertTrue("content width ${content.width} vs host $hostW",
            content.width >= hostW * 9 / 10)
        val title = textsIn(content).first { it.text.toString() == "Wawa PTI 26" }
        val body = textsIn(content).first { it.text.toString().startsWith("ppppp") }
        assertTrue("title width ${title.width}", title.width > hostW / 2)
        assertTrue("body width ${body.width}", body.width > hostW / 2)
        // Body must not stack one character per line.
        assertTrue("body lines ${body.lineCount}", body.lineCount <= 3)
        // Leading icon laid out inside the card, not squeezed out.
        val leading = content.findViewWithTag<View>("morph-leading")
        assertTrue("leading width ${leading.width}", leading.width > 40)
        assertTrue("leading left ${leading.left}", leading.left >= 0)
    }

    @Test fun expandedCallTextColumnFillsHostWidth() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val themed = ContextThemeWrapper(ctx, R.style.Theme_Island_Overlay)
        val binder = ContentBinder(themed, FakeHost(Themes.byId("black")))
        val a = IslandActivity(
            id = "call:1", kind = Kind.CALL, packageName = "com.whatsapp",
            title = "Chen", text = "WhatsApp voice call",
            chronoBase = System.currentTimeMillis() - 65_000, incoming = false,
        )
        val hostW = (393 * 2) - 32
        val host = FrameLayout(themed)
        val content = binder.buildExpanded(a, 64, null)
        host.addView(content)
        host.measure(
            View.MeasureSpec.makeMeasureSpec(hostW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.AT_MOST))
        host.layout(0, 0, host.measuredWidth, host.measuredHeight)
        val title = textsIn(content).first { it.text.toString() == "Chen" }
        assertTrue("call title width ${title.width}", title.width > hostW / 3)
        assertTrue("content width ${content.width}", content.width >= hostW * 9 / 10)
    }
}
