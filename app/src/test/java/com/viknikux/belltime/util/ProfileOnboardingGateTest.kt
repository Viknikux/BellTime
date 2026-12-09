package com.viknikux.belltime.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileOnboardingGateTest {
    @Test
    fun promptsForNewEmptyProfile() {
        assertTrue(shouldShowProfileOnboarding(hasConfiguredTimetable = false, onboardingCompleted = false))
    }

    @Test
    fun configuredTimetableDoesNotPromptAgain() {
        assertFalse(shouldShowProfileOnboarding(hasConfiguredTimetable = true, onboardingCompleted = false))
    }

    @Test
    fun skippedOrCompletedProfileDoesNotPromptAgainWithoutSchedule() {
        assertFalse(shouldShowProfileOnboarding(hasConfiguredTimetable = false, onboardingCompleted = true))
    }
}
