package com.viknikux.belltime.util

/** Onboarding is profile-local: a saved timetable or an explicit dismissal ends the gate. */
internal fun shouldShowProfileOnboarding(
    hasConfiguredTimetable: Boolean,
    onboardingCompleted: Boolean
): Boolean = !hasConfiguredTimetable && !onboardingCompleted
