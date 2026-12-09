package com.viknikux.belltime.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BellTimeNavigationDirectionTest {

    @Test
    fun quickShiftToStudyMovesForwardAndBackMovesInReverse() {
        assertTrue(routeMovesForward(QuickShiftRoute, StudyRoute()))
        assertFalse(routeMovesForward(StudyRoute(), QuickShiftRoute))
    }

    @Test
    fun quickShiftToFocusTimerMovesForwardAndBackMovesInReverse() {
        assertTrue(routeMovesForward(QuickShiftRoute, FocusTimerRoute()))
        assertFalse(routeMovesForward(FocusTimerRoute(), QuickShiftRoute))
    }

    @Test
    fun routeOrderIsStrictlyLogicalTabAndFlowOrder() {
        assertTrue(routeMovesForward(DashboardRoute, TimetableRoute))
        assertTrue(routeMovesForward(TimetableRoute, QuickShiftRoute))
        assertTrue(routeMovesForward(QuickShiftRoute, ShiftRotationRoute))
        assertTrue(routeMovesForward(ShiftRotationRoute, SettingsRoute))
        assertTrue(routeMovesForward(SettingsRoute, StudyRoute()))
        assertTrue(routeMovesForward(SettingsRoute, FocusTimerRoute()))

        assertFalse(routeMovesForward(StudyRoute(), SettingsRoute))
        assertFalse(routeMovesForward(SettingsRoute, QuickShiftRoute))
        assertFalse(routeMovesForward(QuickShiftRoute, DashboardRoute))
    }
}
