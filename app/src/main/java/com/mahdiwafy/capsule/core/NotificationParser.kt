package com.mahdiwafy.capsule.core

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap
import java.util.Objects

/** Turns a posted notification into an island activity (or null when it shouldn't show). */
object NotificationParser {

    // Payment detection lives in PaymentLogic (Indonesian wallets/banks + UPI).
    private val RECORDER = Regex("(?i)(screenrecorder|soundrecorder|voicerecorder|recorder)")
    private val LIVE_APPS = setOf(
        "com.cricbuzz.android", "com.july.cricinfo", "com.espn.score_center", "com.onefootball.android.onefootball",
        "com.google.android.googlequicksearchbox", // Google app live sports
        "com.ubercab", "com.olacabs.customer", "com.application.zomato", "in.swiggy.android", "com.grofers.customerapp",
        "com.zeptoconsumerapp", "com.rapido.passenger",
    )

    private val iconCache = HashMap<String, Drawable>()
    private val labelCache = HashMap<String, String>()

    fun appIcon(ctx: Context, pkg: String): Drawable? {
        iconCache[pkg]?.let { return it }
        // 1.4.13 perf/RAM: bound the caches (drawables can hold bitmaps);
        // a full clear at 96 apps is cheaper than an LRU on this path.
        if (iconCache.size >= 96) { iconCache.clear(); labelCache.clear() }
        return try {
            ctx.packageManager.getApplicationIcon(pkg).also { iconCache[pkg] = it }
        } catch (e: Exception) {
            null
        }
    }

    fun appLabel(ctx: Context, pkg: String): String = labelCache.getOrPut(pkg) {
        try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    fun parse(ctx: Context, sbn: StatusBarNotification, prefs: Prefs): IslandActivity? {
        val n = sbn.notification ?: return null
        val pkg = sbn.packageName
        if (pkg == ctx.packageName || pkg == "android" || pkg == "com.android.systemui") return null
        if (prefs.isBlocked(pkg)) return null
        val ex: Bundle = n.extras ?: Bundle()
        val cat = n.category
        val callType = ex.getInt("android.callType", 0) // Notification.CallStyle (1 incoming, 2 ongoing, 3 screening)
        // Calls must never be filtered out by the generic rules below: WhatsApp/Discord call
        // notifications can be group summaries and/or carry a media session, and with heads-up
        // banners disabled the island is the only incoming-call pop-up left.
        val looksLikeCall = cat == Notification.CATEGORY_CALL || callType != 0 || n.fullScreenIntent != null
        // 1.4.60: a message group summary must not be dropped here —
        // some apps/skins only deliver the summary, children grouped
        // away, and the message never showed. 1.4.66: summary+child
        // double-show (WhatsApp) is deduped in IslandRepository via
        // MessageLogic.groupDecision, not by dropping summaries here.
        val earlyStyle = try {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        } catch (e: Exception) { null }
        if (!looksLikeCall && (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0 &&
            MessageLogic.dropGroupSummary(cat, earlyStyle != null)) return null
        // Music is handled through MediaSessions (richer + controllable).
        if (!looksLikeCall && ex.containsKey(Notification.EXTRA_MEDIA_SESSION)) return null

        val ongoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (n.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
        val title = ex.getCharSequence(Notification.EXTRA_TITLE_BIG)
            ?: ex.getCharSequence(Notification.EXTRA_TITLE)
        val text = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: ex.getCharSequence(Notification.EXTRA_TEXT)
        val label = appLabel(ctx, pkg)
        val icon = appIcon(ctx, pkg) ?: try { n.smallIcon?.loadDrawable(ctx) } catch (e: Exception) { null }
        val large = largeIcon(ctx, n)
        val accent = if (n.color != Notification.COLOR_DEFAULT && n.color != 0) n.color or 0xFF000000.toInt() else Colors.BLUE
        val pMax = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val p = ex.getInt(Notification.EXTRA_PROGRESS, 0)
        val indeterminate = ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val chrono = ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val countDown = ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)
        val actions = n.actions?.map { toAction(ctx, it) } ?: emptyList()
        val id = "n:" + sbn.key
        val now = System.currentTimeMillis()

        // ---- Calls -------------------------------------------------------------------------
        if (looksLikeCall) {
            if (!prefs.fCalls) return null
            // WhatsApp often posts a plain category-call notification without CallStyle extras,
            // and its Answer action is localised ("Jawab"), so detect ringing several ways:
            // CallStyle type, a full-screen intent, an answer-like action, or ringing wording.
            val ringingText = "${title ?: ""} ${text ?: ""}".lowercase()
            val incoming = callType == 1 || (callType != 2 && (
                n.fullScreenIntent != null ||
                actions.any { it.style == ActionStyle.POSITIVE } ||
                listOf("incoming", "panggilan masuk", "memanggil", "is calling", "calling you")
                    .any { it in ringingText }))
            val callActions = callActions(ex, actions)
            val caller = personName(ex) ?: title ?: label
            return IslandActivity(
                id = id, kind = Kind.CALL, packageName = pkg, title = caller,
                text = if (incoming) "Incoming $label call" else (text ?: label),
                icon = icon, image = large, accent = Colors.GREEN,
                compactText = if (incoming) "Call" else null,
                chronoBase = if (!incoming && n.`when` > 0 && n.`when` <= now) n.`when` else 0L,
                incoming = incoming, contentIntent = n.contentIntent, actions = callActions,
                appLabel = label, peek = incoming, peekMs = 0L,
                // Action labels in the hash: Mute -> Unmute must
                // rebind the expanded card, not just re-post.
                contentHash = Objects.hash(caller.toString(), incoming,
                    callActions.joinToString(",") { it.title }),
            )
        }

        // ---- Payments (GoPay/DANA/OVO/ShopeePay/banks, Google Wallet, UPI) – Apple Pay style -------
        if (!ongoing && prefs.fPayments) {
            val payment = PaymentLogic.detect(pkg, label, title, text)
            if (payment != null) {
                return IslandActivity(
                    id = id, kind = Kind.SYSTEM, packageName = pkg, title = title ?: "Payment", text = text,
                    icon = ctx.getDrawable(com.mahdiwafy.capsule.R.drawable.ic_check), tintIcon = true,
                    accent = Colors.GREEN, compactText = payment.amount ?: "Berhasil",
                    contentIntent = n.contentIntent, appLabel = label,
                    peek = true, peekMs = 3500, expiresAt = now + 5000,
                    contentHash = Objects.hash(title?.toString(), text?.toString()),
                )
            }
        }

        // ---- Screen recording / voice recorder (red, like iOS) ---------------------------------
        if (ongoing && prefs.fRecording && RECORDER.containsMatchIn(pkg)) {
            val screen = pkg.contains("screen", ignoreCase = true)
            // Count only while the recorder shows a running clock. A "saved" or "processing" notification also
            // carries a time, and treating that as a timer kept REC counting after the recording ended (issue #2).
            val hasChrono = chrono && !countDown && n.`when` in 1..now
            return IslandActivity(
                id = id, kind = Kind.TIMER, packageName = pkg,
                title = if (screen) "Screen recording" else (title ?: "Recording"), text = text ?: label,
                icon = ctx.getDrawable(com.mahdiwafy.capsule.R.drawable.ic_record), tintIcon = true,
                accent = Colors.RED, compactText = "REC",
                chronoBase = if (hasChrono) n.`when` else 0L,
                contentIntent = n.contentIntent, actions = actions.take(2), appLabel = label,
                contentHash = Objects.hash(title?.toString(), n.`when`),
            )
        }

        // ---- Persistent system status (hotspot/tethering, VPN) --------------------------------
        // These sit in the shade for as long as the feature is on. They are the lowest
        // priority in the island: any message peek or active ongoing activity takes the
        // main pill and this drops to the queue circle, then returns when that finishes.
        val persistentHint = "${n.channelId ?: ""} $pkg ${title ?: ""}".lowercase()
        if (ongoing && listOf("tethering", "hotspot", "vpn").any { it in persistentHint }) {
            return IslandActivity(
                id = id, kind = Kind.PERSISTENT, packageName = pkg, title = title ?: label, text = text,
                icon = icon, image = large, accent = accent, compactText = title ?: label,
                contentIntent = n.contentIntent, actions = actions.take(2), appLabel = label,
                expiresAt = 0L,
                contentHash = Objects.hash(title?.toString(), text?.toString()),
            )
        }

        // ---- Live scores & Android 16 Live Updates ---------------------------------------------
        val promoted = ex.getBoolean("android.requestPromotedOngoing", false)
        // Gojek/GoFood (and apps like it) post their order/driver live activity on a
        // channel literally named "Live Activity Notification" with a custom view,
        // but WITHOUT FLAG_ONGOING_EVENT, promoted-ongoing extras or progress.
        // The channel name is the only live signal they give us.
        val liveChannel = n.channelId?.contains("live", ignoreCase = true) == true
        if ((ongoing || liveChannel) && (promoted || liveChannel || pkg in LIVE_APPS) &&
            prefs.fLive && (title != null || text != null)) {
            val sub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)
            val info = ex.getCharSequence(Notification.EXTRA_INFO_TEXT)
            return IslandActivity(
                id = id, kind = Kind.LIVE, packageName = pkg, title = title ?: label,
                text = text ?: sub ?: info,
                icon = icon, image = large, accent = accent,
                compactText = ex.getCharSequence("android.shortCriticalText") ?: sub ?: title,
                progress = if (pMax > 0) p.toFloat() / pMax else -1f,
                contentIntent = n.contentIntent, actions = actions.take(2), appLabel = label,
                // No expiry: it lives until the app removes/updates the notification
                // (listener removal + reconcile handle that).
                expiresAt = 0L,
                contentHash = Objects.hash(title?.toString(), text?.toString(), sub?.toString(), info?.toString(), p),
            )
        }

        // ---- Navigation ----------------------------------------------------------------------
        if (cat == Notification.CATEGORY_NAVIGATION && ongoing) {
            if (!prefs.fNav) return null
            return IslandActivity(
                id = id, kind = Kind.NAVIGATION, packageName = pkg, title = title ?: label, text = text,
                icon = icon, image = large, accent = Colors.BLUE, compactText = title,
                contentIntent = n.contentIntent, actions = actions.take(2), appLabel = label,
                contentHash = Objects.hash(title?.toString(), text?.toString()),
            )
        }

        // ---- Timers / stopwatches / anything with a live chronometer ------------------------
        if ((cat == Notification.CATEGORY_STOPWATCH || chrono) && ongoing && n.`when` > 0) {
            if (!prefs.fTimers) return null
            return IslandActivity(
                id = id, kind = Kind.TIMER, packageName = pkg, title = title ?: label, text = text,
                icon = icon, image = large, accent = Colors.ORANGE, chronoBase = n.`when`, countDown = countDown,
                contentIntent = n.contentIntent, actions = actions.take(3), appLabel = label,
                contentHash = Objects.hash(title?.toString(), n.`when`, countDown),
            )
        }

        // ---- Progress (downloads, uploads, deliveries, cab ETA) -----------------------------
        if ((pMax > 0 || indeterminate) && (ongoing || cat == Notification.CATEGORY_PROGRESS)) {
            if (!prefs.fProgress) return null
            val frac = if (pMax > 0) p.toFloat() / pMax else -1f
            return IslandActivity(
                id = id, kind = Kind.PROGRESS, packageName = pkg, title = title ?: label, text = text,
                icon = icon, image = large, accent = accent, progress = frac, indeterminate = indeterminate,
                contentIntent = n.contentIntent, actions = actions.take(3), appLabel = label,
                contentHash = Objects.hash(title?.toString(), (frac * 100).toInt()),
            )
        }

        // ---- Messages -------------------------------------------------------------------------
        val style = earlyStyle
        // 1.4.60: email counts as message; ongoing-flagged chat still counts.
        if (MessageLogic.isMessage(cat, style != null)) {
            if (!prefs.fMessages) return null
            var t: CharSequence? = title
            var body: CharSequence? = text
            var avatar: Bitmap? = large
            var lines: List<CharSequence> = emptyList()
            val last = style?.messages?.lastOrNull()
            if (style != null && last != null) {
                val sender = last.person?.name
                body = last.text
                t = style.conversationTitle ?: sender ?: title
                if (style.isGroupConversation && sender != null) body = "$sender: ${last.text}"
                // Keep the last few chat messages so the expanded card shows the thread,
                // not just the newest line (WhatsApp stacks them in MessagingStyle).
                lines = style.messages.takeLast(5).mapNotNull { m ->
                    val txt = m.text?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val who = m.person?.name
                    if (style.isGroupConversation && who != null) "$who: $txt" else txt
                }
                try {
                    last.person?.icon?.loadDrawable(ctx)?.let { avatar = it.toBitmap(128, 128) }
                } catch (_: Exception) {
                }
            }
            if (lines.size < 2) {
                // InboxStyle / EXTRA_TEXT_LINES fallback (some apps stack lines there instead).
                val arr = try { ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES) } catch (_: Exception) { null }
                val fromLines = arr?.filter { !it.isNullOrBlank() }?.takeLast(5) ?: emptyList()
                if (fromLines.size > 1) lines = fromLines
            }
            if (t == null && body == null) return null
            // A follow-up message in the same chat updates the SAME notification.
            // Its visible title/text can look unchanged to us (WhatsApp keeps a
            // summary text, repeats short replies like "ok", or caps the stacked
            // lines), so identity must also carry the newest message's timestamp
            // and the message count: a genuinely new message changes those, an
            // identical system re-post does not.
            val msgStamp = last?.timestamp?.takeIf { it > 0 } ?: n.`when`
            val msgCount = style?.messages?.size ?: 0
            val msgNumber = n.number
            val msgSub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
            val peekMs = prefs.peekSeconds * 1000L
            // An old notification being re-posted/updated by its app is not a
            // new message: only peek when the message itself is recent.
            val fresh = msgStamp <= 0 || now - msgStamp < 5 * 60_000L || now - sbn.postTime < 60_000L
            return IslandActivity(
                id = id, kind = Kind.MESSAGE, packageName = pkg, title = t ?: label, text = body,
                lines = if (lines.size > 1) lines else emptyList(),
                icon = icon, image = avatar, accent = accent, compactText = t ?: label,
                contentIntent = n.contentIntent, actions = actions.take(3), appLabel = label,
                peek = fresh, peekMs = peekMs, expiresAt = now + peekMs + prefs.pillSeconds * 1000L,
                contentHash = Objects.hash(t?.toString(), body?.toString(), lines.joinToString("\n"), msgCount, msgStamp, msgNumber, msgSub),
                groupKey = sbn.groupKey ?: n.group,
                isGroupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            )
        }

        // ---- Everything else (opt-in) ----------------------------------------------------------
        if (prefs.fAll && !ongoing && (title != null || text != null)) {
            val peekMs = prefs.peekSeconds * 1000L
            val genLines = (try { ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES) } catch (_: Exception) { null })
                ?.filter { !it.isNullOrBlank() }?.takeLast(5) ?: emptyList()
            return IslandActivity(
                id = id, kind = Kind.GENERIC, packageName = pkg, title = title ?: label, text = text,
                lines = if (genLines.size > 1) genLines else emptyList(),
                icon = icon, image = large, accent = accent, compactText = label,
                contentIntent = n.contentIntent, actions = actions.take(3), appLabel = label,
                peek = true, peekMs = peekMs, expiresAt = now + peekMs + prefs.pillSeconds * 1000L,
                contentHash = Objects.hash(title?.toString(), text?.toString(), genLines.joinToString("\n")),
            )
        }
        return null
    }

    private fun largeIcon(ctx: Context, n: Notification): Bitmap? = try {
        n.getLargeIcon()?.loadDrawable(ctx)?.toBitmap(128, 128)
    } catch (e: Exception) {
        null
    }

    @Suppress("DEPRECATION")
    private fun personName(ex: Bundle): CharSequence? = try {
        (ex.getParcelable("android.callPerson") as? android.app.Person)?.name
    } catch (e: Exception) {
        null
    }

    private fun styleFor(title: String): ActionStyle {
        val t = title.lowercase()
        return when {
            listOf("answer", "accept", "pick up", "jawab", "terima", "angkat").any { it in t } -> ActionStyle.POSITIVE
            listOf("decline", "reject", "hang up", "end", "dismiss", "tolak", "akhiri", "tutup", "putuskan").any { it in t } -> ActionStyle.NEGATIVE
            else -> ActionStyle.NORMAL
        }
    }

    private fun toAction(ctx: Context, a: Notification.Action): IslandAction {
        val title = a.title?.toString() ?: ""
        val inputs = a.remoteInputs?.filter { it.allowFreeFormInput }
        return if (!inputs.isNullOrEmpty()) {
            val all = a.remoteInputs
            IslandAction(
                title = title, intent = a.actionIntent,
                inputHint = inputs.first().label?.toString() ?: "Reply…",
                onInput = { txt -> sendRemoteInput(ctx.applicationContext, a.actionIntent, all, txt) },
            )
        } else {
            IslandAction(title = title, intent = a.actionIntent, style = styleFor(title))
        }
    }

    private fun sendRemoteInput(ctx: Context, pi: PendingIntent?, inputs: Array<RemoteInput>, text: String) {
        pi ?: return
        val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        val results = Bundle()
        inputs.filter { it.allowFreeFormInput }.forEach { results.putCharSequence(it.resultKey, text) }
        RemoteInput.addResultsToIntent(inputs, intent, results)
        try {
            pi.send(ctx, 0, intent)
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun callActions(ex: Bundle, fallback: List<IslandAction>): List<IslandAction> {
        fun pi(key: String) = try { ex.getParcelable(key) as? PendingIntent } catch (e: Exception) { null }
        val decline = pi("android.declineIntent")
        val hangUp = pi("android.hangUpIntent")
        val answer = pi("android.answerIntent")
        val generic = mutableListOf<IslandAction>()
        if (decline != null) generic += IslandAction("Decline", decline, ActionStyle.NEGATIVE)
        if (hangUp != null) generic += IslandAction("End", hangUp, ActionStyle.NEGATIVE)
        if (answer != null) generic += IslandAction("Answer", answer, ActionStyle.POSITIVE)
        // 1.4.58: the notification's own actions (label +
        // PendingIntent, e.g. Discord Hang Up/Unmute/Deafen) win
        // over the generic CallStyle buttons; generic only when
        // the notification carries no actions (CallActionLogic).
        return CallActionLogic.select(fallback, generic)
    }
}
