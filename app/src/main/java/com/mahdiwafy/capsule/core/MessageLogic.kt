package com.mahdiwafy.capsule.core

/**
 * Pure message classification (1.4.60, Wafy: many message notifications
 * were missed). Roots found in NotificationParser:
 *  - group summaries were dropped unconditionally: apps that only post
 *    the summary (children grouped/suppressed by the skin) never showed;
 *  - CATEGORY_EMAIL was not a message, so mail fell to opt-in GENERIC;
 *  - the message branch required !ongoing, so chat notifications flagged
 *    ongoing by their app fell through to GENERIC/null.
 * Social stays GENERIC on purpose (Wafy: non-message social must not
 * trigger pop-up view, which is MESSAGE-only).
 */
object MessageLogic {
    fun isMessageCategory(category: String?): Boolean =
        category == "msg" || category == "email"

    fun isMessage(category: String?, hasMessagingStyle: Boolean): Boolean =
        isMessageCategory(category) || hasMessagingStyle

    /** A group summary is only dropped when it is not itself a message. */
    fun dropGroupSummary(category: String?, hasMessagingStyle: Boolean): Boolean =
        !isMessage(category, hasMessagingStyle)

    /**
     * Group summary vs child (1.4.66, Wafy: WhatsApp showed TWICE —
     * the real chat plus the combined summary "N messages from M
     * chats"; peek dedupe could not catch it, title/text/hash all
     * differ). Rule: when a real child of the same group exists the
     * summary never shows; a child arriving removes a summary that
     * is already showing; a summary with NO child still shows
     * (1.4.60: some apps/skins deliver only the summary). A summary
     * update after the child is dropped the same way; if the child
     * later goes away and the summary is re-posted, it shows again.
     * Missing groupKey on either side falls back to same-package
     * (a summary aggregates that app's chats by definition).
     */
    data class GroupEntry(
        val id: String, val packageName: String, val groupKey: String?,
        val isSummary: Boolean, val isMessage: Boolean,
    )
    data class GroupDecision(val accept: Boolean, val removeIds: Set<String>)

    private fun sameGroup(a: GroupEntry, b: GroupEntry): Boolean =
        a.packageName == b.packageName &&
            (a.groupKey == null || b.groupKey == null || a.groupKey == b.groupKey)

    fun groupDecision(existing: Collection<GroupEntry>, incoming: GroupEntry): GroupDecision {
        if (!incoming.isMessage) return GroupDecision(true, emptySet())
        val peers = existing.filter { it.id != incoming.id && it.isMessage && sameGroup(it, incoming) }
        return if (incoming.isSummary) {
            // Child present -> combined summary is redundant.
            GroupDecision(peers.none { !it.isSummary }, emptySet())
        } else {
            // Real child wins: evict any showing summary of its group.
            GroupDecision(true, peers.filter { it.isSummary }.mapTo(HashSet()) { it.id })
        }
    }
}
