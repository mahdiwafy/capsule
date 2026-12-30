package com.mahdiwafy.capsule.core

/**
 * Which actions a call activity carries (1.4.58, Wafy 2026-12-30):
 * the notification's OWN actions win — label and PendingIntent
 * exactly as the shade shows them (Discord voice: Hang Up /
 * Unmute / Deafen). The generic CallStyle buttons (Decline / End /
 * Answer built from the android.*Intent extras) are only a
 * fallback for a notification with no actions of its own, plus a
 * supplement when the originals lack an essential answer/decline
 * the extras do provide (compact ringing must never lose its
 * Answer pill). Before this, any CallStyle extra discarded the
 * originals entirely, so Discord voice showed a generic "End".
 */
object CallActionLogic {
    fun select(original: List<IslandAction>, generic: List<IslandAction>): List<IslandAction> {
        if (original.isEmpty()) return generic.take(3)
        val result = original.take(3).toMutableList()
        for (g in generic) {
            if (result.size >= 3) break
            if (g.style != ActionStyle.NORMAL && result.none { it.style == g.style }) result += g
        }
        return result
    }
}

/**
 * Which buttons the expanded card shows (1.4.58, Wafy 2026-12-30):
 * a call shows its (original) actions as-is, up to three, with no
 * generic "Open" appended and none truncated away — Discord voice
 * is Hang Up / Unmute / Deafen, exactly the notification.
 * WhatsApp is the one exception: Reply only, never Mark as read /
 * Mute / Open. Everything else keeps the long-standing row
 * (first two actions + Open, so a tap can just preview).
 * [open] is the generic Open button, used only as the fallback
 * when there is nothing else to show.
 */
object ExpandedActionLogic {
    private val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

    fun isWhatsApp(packageName: String): Boolean = packageName in WHATSAPP_PACKAGES

    /** The reply action: a free-form remote input, or a Reply/Balas label. */
    fun replyAction(actions: List<IslandAction>): IslandAction? =
        actions.firstOrNull { it.inputHint != null } ?: actions.firstOrNull {
            val t = it.title.lowercase()
            t == "reply" || t == "balas" || t.startsWith("reply ") || t.startsWith("balas ")
        }

    fun select(
        kind: Kind,
        packageName: String,
        actions: List<IslandAction>,
        canOpen: Boolean,
        open: IslandAction,
    ): List<IslandAction> = when {
        kind == Kind.CALL ->
            actions.take(3).ifEmpty { if (canOpen) listOf(open) else emptyList() }
        isWhatsApp(packageName) ->
            replyAction(actions)?.let { listOf(it) }
                ?: if (canOpen) listOf(open) else emptyList()
        canOpen -> actions.take(2) + open
        else -> actions.take(3)
    }
}
