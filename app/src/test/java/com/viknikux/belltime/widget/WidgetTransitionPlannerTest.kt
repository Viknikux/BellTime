package com.viknikux.belltime.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetTransitionPlannerTest {
    @Test
    fun schedulesPrefetchFiveSecondsBeforeEndAndEndTransition() {
        val plan = WidgetTransitionPlanner.plan(endAtMillis = 20_000L, nowMillis = 10_000L)

        assertEquals(15_000L, plan.prefetchAtMillis)
        assertEquals(20_000L, plan.transitionAtMillis)
    }

    @Test
    fun skipsPrefetchWhenTransitionIsAlreadyWithinFiveSeconds() {
        val plan = WidgetTransitionPlanner.plan(endAtMillis = 14_999L, nowMillis = 10_000L)

        assertEquals(null, plan.prefetchAtMillis)
        assertEquals(14_999L, plan.transitionAtMillis)
    }

    @Test
    fun clearsAlarmsWhenThereIsNoFutureTransition() {
        assertEquals(
            WidgetTransitionPlan(prefetchAtMillis = null, transitionAtMillis = null),
            WidgetTransitionPlanner.plan(endAtMillis = 9_999L, nowMillis = 10_000L)
        )
        assertEquals(
            WidgetTransitionPlan(prefetchAtMillis = null, transitionAtMillis = null),
            WidgetTransitionPlanner.plan(endAtMillis = null, nowMillis = 10_000L)
        )
    }
}
