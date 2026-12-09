package com.viknikux.belltime.widget

/** Plans the one early refresh and the actual boundary refresh for a live widget countdown. */
internal data class WidgetTransitionPlan(
    val prefetchAtMillis: Long?,
    val transitionAtMillis: Long?
)

internal object WidgetTransitionPlanner {
    const val PREFETCH_LEAD_MILLIS = 5_000L

    fun plan(endAtMillis: Long?, nowMillis: Long): WidgetTransitionPlan {
        val end = endAtMillis?.takeIf { it > nowMillis }
            ?: return WidgetTransitionPlan(prefetchAtMillis = null, transitionAtMillis = null)
        val prefetch = (end - PREFETCH_LEAD_MILLIS).takeIf { it > nowMillis }
        return WidgetTransitionPlan(prefetchAtMillis = prefetch, transitionAtMillis = end)
    }
}
