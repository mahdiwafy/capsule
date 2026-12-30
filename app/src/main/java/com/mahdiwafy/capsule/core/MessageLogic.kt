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
}
