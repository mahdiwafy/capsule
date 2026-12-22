package com.ajit.dynamicisland.core.ai

/**
 * Progress/error keys for CatchUp's runner. The external AI Engine module is retired in this
 * build (poni26: one app, internal plugins only), so no engine is available until an internal
 * AI plugin exists; the keys stay so CatchUp's state machine and tests keep working.
 */
object AiContract {
    const val P_STAGE = "stage"
    const val P_AHEAD = "ahead"
    const val P_MODEL = "model"
    const val P_BUSY_WITH = "busyWith"
    const val STAGE_QUEUED = "queued"
    const val STAGE_LOADING = "loading"
    const val STAGE_READING = "reading"
    const val STAGE_WRITING = "writing"

    const val E_NO_MODEL = 1
    const val E_CANCELLED = 5
    const val E_UNAVAILABLE = 6
    const val E_BUSY = 7
}
