package com.mahdiwafy.capsule.ui

import com.mahdiwafy.capsule.core.inbox.InboxStore
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import com.mahdiwafy.capsule.core.IslandActivity
import android.text.format.DateFormat
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * Idle info pill + look (color/opacity/outline/hairline) application. Extension functions on IslandOverlay, extracted mechanically — same code, no behavior change.
 */
/** Rebuild the two items only when what they say changes (the ticker runs once a second). */
internal fun IslandOverlay.bindInfoPill() {
    if (unreadAt == 0L &&
        (prefs.idleLeft == com.mahdiwafy.capsule.core.IdleInfo.Item.UNREAD ||
            prefs.idleRight == com.mahdiwafy.capsule.core.IdleInfo.Item.UNREAD)) refreshUnread(force = true)
    val now = idleNow()
    val l = com.mahdiwafy.capsule.core.IdleInfo.cell(prefs.idleLeft, now)
    val r = com.mahdiwafy.capsule.core.IdleInfo.cell(prefs.idleRight, now)
    val key = "$l|$r"
    if (key == idleKey) return
    idleKey = key
    binder.bindIdle(l, r, compactLeft, compactRight, (geo.compactH * 0.74f).roundToInt())
    // One end margin, ink-compensated per cell (1.4.25), re-applied
    // whenever the cells change (minute tick) so a new digit's
    // bearing cannot drift the trailing margin.
    val endPx = dp(prefs.endMarginDp)
    compactLeft.setPadding(
        com.mahdiwafy.capsule.core.PillGeometryLogic.inkCompensatedInsetPx(
            endPx, InkBounds.inkInsetPx(compactLeft.getChildAt(0), InkBounds.Edge.LEFT)),
        0, 0, 0)
    compactRight.setPadding(0, 0,
        com.mahdiwafy.capsule.core.PillGeometryLogic.inkCompensatedInsetPx(
            endPx, InkBounds.inkInsetPx(compactRight.getChildAt(0), InkBounds.Edge.RIGHT)),
        0)
    pill.contentDescription = com.mahdiwafy.capsule.core.IdleInfo.spoken(l, r)
}

internal fun IslandOverlay.idleNow(): com.mahdiwafy.capsule.core.IdleInfo.Now {
    val c = java.util.Calendar.getInstance()
    val bm = ctx.getSystemService(android.os.BatteryManager::class.java)
    val level = bm?.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    val alarm = try {
        ctx.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock?.triggerTime
            ?.takeIf { it - System.currentTimeMillis() in 0..24 * 3600_000L }
            ?.let { t -> java.util.Calendar.getInstance().apply { timeInMillis = t }.let { it.get(java.util.Calendar.HOUR_OF_DAY) to it.get(java.util.Calendar.MINUTE) } }
    } catch (e: Exception) { null }
    val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
    val caps = try { cm?.getNetworkCapabilities(cm.activeNetwork) } catch (e: Exception) { null }
    val net = when {
        caps == null -> com.mahdiwafy.capsule.core.IdleInfo.Net.OFFLINE
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> com.mahdiwafy.capsule.core.IdleInfo.Net.WIFI
        else -> com.mahdiwafy.capsule.core.IdleInfo.Net.MOBILE
    }
    return com.mahdiwafy.capsule.core.IdleInfo.Now(
        c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(ctx),
        java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(c.time), c.get(java.util.Calendar.DAY_OF_MONTH),
        level, bm?.isCharging == true, alarm, inboxUnread, net,
    )
}

internal fun IslandOverlay.refreshUnread(force: Boolean = false) {
    val now = System.currentTimeMillis()
    if (!force && now - unreadAt < 20_000) return
    unreadAt = now
    Thread { val n = InboxStore.unreadCount(ctx); handler.post { inboxUnread = n } }.start()
}

// ------------------------------------------------------------------ animation & window

internal fun IslandOverlay.pillRadius(h: Int) = h / 2f * prefs.roundness

internal fun IslandOverlay.applyLook(a: IslandActivity?, idle: Boolean = false) {
    if (idle) {
        // Must match the camera hole exactly: pure opaque black (or red while calibrating).
        pillBg.setColor(if (prefs.calibrate) 0xCCFF3B30.toInt() else Color.BLACK)
        pillBg.setStroke(0, Color.TRANSPARENT)
        return
    }
    if (geo.landscape) {
        // Poni is solid black like the portrait island, whatever the theme/opacity.
        pillBg.setColor(Color.BLACK)
        if (prefs.hairlineOutline) pillBg.setStroke(dp(1f), 0x33FFFFFF)
        else pillBg.setStroke(0, Color.TRANSPARENT)
        for (c in listOf(bubbleCircle, leftBubbleCircle, sideBubbleCircle)) {
            (c.background as? GradientDrawable)?.apply { setColor(Color.BLACK); applyHairline(this) }
        }
        return
    }
    val p = palette
    val alpha = (255 * prefs.opacity * p.bgAlpha).roundToInt().coerceIn(40, 255)
    val col = (alpha shl 24) or (p.bg and 0x00FFFFFF)
    pillBg.setColor(col)
    when {
        prefs.outline -> pillBg.setStroke(dp(1.5f), ((a?.accent ?: p.fg) and 0x00FFFFFF) or (0x99 shl 24))
        !prefs.hairlineOutline -> pillBg.setStroke(0, Color.TRANSPARENT)
        p.stroke != 0 -> pillBg.setStroke(dp(1f), p.stroke)
        else -> pillBg.setStroke(dp(1f), 0x33FFFFFF)
    }
    for (c in listOf(bubbleCircle, leftBubbleCircle, sideBubbleCircle)) {
        (c.background as? GradientDrawable)?.apply { setColor(col); applyHairline(this) }
    }
}

/** Hairline edge highlight (Settings → Look → Outline, default on). */
internal fun IslandOverlay.applyHairline(d: GradientDrawable) {
    if (prefs.hairlineOutline) d.setStroke(dp(1f), 0x33FFFFFF)
    else d.setStroke(0, Color.TRANSPARENT)
}

