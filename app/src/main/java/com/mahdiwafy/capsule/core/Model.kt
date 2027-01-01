package com.mahdiwafy.capsule.core

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.media.session.MediaController

/**
 * What kind of live activity is shown in the island. The base priority decides which
 * activity wins the main pill when several are running (the runner-up goes to the bubble).
 */
enum class Kind(val basePriority: Int) {
    // Ladder: PriorityLogic (Wafy 2026-12-30). Ringing CALL 100 >
    // MESSAGE 95 > SYSTEM 90 > NAVIGATION 80 > charging 75 (a SYSTEM
    // activity with an explicit priority, see SystemEventMonitor) >
    // TIMER 70 > MEDIA 60 > LIVE 55 > PROGRESS 50 > volume 48 (a
    // transient panel, not a Kind) > active call effective 45 >
    // TOOL 25 > NOTE 20 > GENERIC 10 > PERSISTENT 5.
    CALL(PriorityLogic.RINGING),        // ringing; answered drops to ACTIVE_CALL
    MESSAGE(PriorityLogic.MESSAGE),     // incoming chat/SMS/email previews (expires seconds later)
    SYSTEM(PriorityLogic.SYSTEM_IMPORTANT), // important system: payment, timer done — NOT charging
    NAVIGATION(PriorityLogic.NAVIGATION),   // turn-by-turn directions
    TIMER(PriorityLogic.TIMER),        // timers, stopwatches, anything with a running chronometer
    MEDIA(PriorityLogic.MEDIA),        // now playing (any app with a MediaSession)
    LIVE(PriorityLogic.LIVE),         // live scores & Android 16 "Live Updates" (promoted ongoing)
    PROGRESS(PriorityLogic.PROGRESS),     // downloads, uploads, food delivery, cab ETA
    TOOL(PriorityLogic.TOOL),         // island tools (flashlight overrides to 88: a system state)
    NOTE(PriorityLogic.NOTE),         // a note the user pinned to the island
    GENERIC(PriorityLogic.GENERIC),      // any other notification (opt-in)
    PERSISTENT(PriorityLogic.PERSISTENT),    // always-on status (hotspot/VPN): lowest, yields to everything
}

enum class ActionStyle { NORMAL, POSITIVE, NEGATIVE }

/** A button shown in the expanded island. */
class IslandAction(
    val title: String,
    val intent: PendingIntent? = null,
    val style: ActionStyle = ActionStyle.NORMAL,
    val onClick: (() -> Unit)? = null,
    /** When set, the action opens an inline text field (quick reply, note) and receives the text. */
    val onInput: ((String) -> Unit)? = null,
    val inputHint: String? = null,
)

data class IslandActivity(
    val id: String,
    val kind: Kind,
    val packageName: String,
    val title: CharSequence,
    val text: CharSequence? = null,
    /** Several message lines (MessagingStyle / inbox), oldest first; expanded card only. */
    val lines: List<CharSequence> = emptyList(),
    val icon: Drawable? = null,
    val image: Bitmap? = null,
    val accent: Int = Colors.BLUE,
    /** Tint [icon] with [accent] (for our own monochrome vector icons). */
    val tintIcon: Boolean = false,
    val compactText: CharSequence? = null,
    /** 0..1, or -1 when there is no progress. */
    val progress: Float = -1f,
    val indeterminate: Boolean = false,
    /** Wall-clock millis. Count-up: start time. Count-down: end time. 0 = none. */
    val chronoBase: Long = 0L,
    val countDown: Boolean = false,
    val incoming: Boolean = false,
    /** Ringing call silenced by swipe-up (1.4.63): still ringing in
     *  the system, ringtone/vibration off, never rejected. */
    val silenced: Boolean = false,
    val isPlaying: Boolean = false,
    val media: MediaController? = null,
    val contentIntent: PendingIntent? = null,
    val onTap: (() -> Unit)? = null,
    val actions: List<IslandAction> = emptyList(),
    val appLabel: String? = null,
    /** Pop the island open automatically when this activity appears / changes. */
    val peek: Boolean = false,
    /** How long a peek stays open. 0 = until the activity changes (incoming calls). */
    val peekMs: Long = 4000L,
    /** Wall-clock millis at which the activity removes itself. 0 = never. */
    val expiresAt: Long = 0L,
    val priority: Int = kind.basePriority,
    val updatedAt: Long = System.currentTimeMillis(),
    /** Changes whenever the visible content changes; used to de-duplicate peeks. */
    val contentHash: Int = 0,
    /** Notification group identity (1.4.66): sbn.groupKey + summary
     *  flag, so a WhatsApp group summary never shows beside its child. */
    val groupKey: String? = null,
    val isGroupSummary: Boolean = false,
)

object Colors {
    const val GREEN = 0xFF34C759.toInt()
    const val BLUE = 0xFF0A84FF.toInt()
    const val ORANGE = 0xFFFF9F0A.toInt()
    const val RED = 0xFFFF453A.toInt()
    const val YELLOW = 0xFFFFD60A.toInt()
    const val PURPLE = 0xFFBF5AF2.toInt()
    const val PINK = 0xFFFF375F.toInt()
    const val GRAY = 0xFF8E8E93.toInt()
    const val SURFACE = 0xFF2C2C2E.toInt()
    const val TEXT_SECONDARY = 0xFFAEAEB2.toInt()

    /** A bright colour picked from artwork, readable on a black island. */
    fun vivid(bitmap: Bitmap?): Int? {
        if (bitmap == null) return null
        return try {
            val src = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
            val px = Bitmap.createScaledBitmap(src, 1, 1, true).getPixel(0, 0)
            val hsv = FloatArray(3)
            Color.colorToHSV(px, hsv)
            hsv[1] = hsv[1].coerceAtLeast(0.45f)
            hsv[2] = hsv[2].coerceAtLeast(0.85f)
            Color.HSVToColor(hsv)
        } catch (e: Exception) {
            null
        }
    }
}

fun formatClock(ms: Long): String {
    val total = (ms.coerceAtLeast(0) + 500) / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun chronoText(a: IslandActivity): String {
    val now = System.currentTimeMillis()
    return formatClock(if (a.countDown) a.chronoBase - now else now - a.chronoBase)
}

/**
 * Digit-count reserve (1.4.68, Wafy 2027-01-01 21:19 "kok masih
 * sama aja? kamu antisipasi sampai berapa digit?"): tnum only
 * equalises the advance PER digit — on Wafy's phones Roboto's
 * digits are already tabular (1151/2048 em regular, 1175 bold,
 * measured from the pulled S22+/A51 fonts), so 1.4.67 changed
 * nothing visible. The pill still resized when the digit COUNT
 * changed (9:59 -> 10:00, 9% -> 100%). So every changing number
 * now reserves the width of its full format up front, end-aligned
 * inside the slot; these are the templates (8 = widest-digit
 * placeholder, re-measured with the real widest digit at runtime
 * in case a font ignores tnum):
 *  - count-up chrono (active call, stopwatch, recording): the
 *    full h:mm:ss format "8:88:88" from the first second (5
 *    digits; a 10th hour grows it once to "88:88:88", 6 digits).
 *  - countdown (timer): remaining only shrinks, so reserve its
 *    current magnitude, minimum "88:88" (4 digits, covers
 *    10:00 -> 9:59), "8:88:88" from 1h, "88:88:88" from 10h.
 *    The overlay peak-holds the template per activity id so
 *    crossing 1:00:00 -> 59:59 never shrinks the pill either.
 *  - percent (charging/battery/progress): "888%" (3 digits).
 *  - media elapsed/remaining: the track duration's magnitude,
 *    minimum "88:88".
 */
fun clockReserveTemplate(ms: Long): String {
    val total = (ms.coerceAtLeast(0) + 500) / 1000
    return when {
        total >= 360_000 -> "88:88:88" // >= 100h: formatClock grows too
        total >= 36_000 -> "88:88:88"
        total >= 3_600 -> "8:88:88"
        else -> "88:88"
    }
}

fun chronoReserveTemplate(a: IslandActivity, now: Long = System.currentTimeMillis()): String =
    if (a.countDown) clockReserveTemplate(a.chronoBase - now)
    else if (now - a.chronoBase >= 36_000_000L) "88:88:88" else "8:88:88"

const val PERCENT_RESERVE = "888%"

/**
 * Reserve template for a compact trailing label whose format we
 * know (charging/battery percent, a clock, a bare count), or
 * null for free text (names, amounts, ETA from other apps —
 * unbounded, ellipsizes in its slot as before).
 */
fun compactReserveTemplate(text: CharSequence?): String? {
    val t = text?.toString()?.trim() ?: return null
    return when {
        t.matches(Regex("""\d{1,3}%""")) -> PERCENT_RESERVE
        t.matches(Regex("""\d+:\d{2}""")) -> "88:88"
        t.matches(Regex("""\d+:\d{2}:\d{2}""")) ->
            if (t.substringBefore(':').length >= 2) "88:88:88" else "8:88:88"
        t.matches(Regex("""\+?\d{1,2}""")) -> if (t.startsWith("+")) "+88" else "88"
        else -> null
    }
}
