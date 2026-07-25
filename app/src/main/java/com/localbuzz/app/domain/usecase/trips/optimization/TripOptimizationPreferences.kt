package com.localbuzz.app.domain.usecase.trips.optimization

import com.localbuzz.app.domain.model.TransportMode
import com.localbuzz.app.domain.model.TripPace

enum class DayEdgePreference(val value: String) {
    EARLY_START("early_start"), STANDARD("standard"), LATE_START("late_start");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: STANDARD }
}

enum class MealSpacingPreference(val value: String) {
    FREQUENT_BREAKS("frequent_breaks"), STANDARD("standard"), MINIMAL_BREAKS("minimal_breaks");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: STANDARD }
}

enum class BudgetSensitivity(val value: String) {
    NOT_SENSITIVE("not_sensitive"), BUDGET_CONSCIOUS("budget_conscious"), SPLURGE_OK("splurge_ok");
    companion object { fun fromValue(value: String?) = entries.firstOrNull { it.value == value } }
}

/**
 * Every preference the brief's Preferences UI asks for. [additionalSafeConstraints]
 * is free text but capped at 500 chars server-side and only ever appended to
 * the model prompt as a hint — never used to bypass validation
 * (`optimizeTrip.ts`'s `.strict()` schemas make that structurally
 * impossible regardless of what this string says). No private information
 * beyond what's already needed for optimization is ever collected here
 * (brief: "Do not ask for unnecessary private information").
 *
 * [preserveFixedItems] is intentionally not a real toggle — fixed items are
 * *always* preserved, both by the backend validator (rejects any response
 * that moves one) and by [ApplyGeminiOptimizationProposalUseCase] (which
 * only ever applies non-fixed-item changes). It's kept here, always `true`,
 * so the Preferences screen can still show the row the brief asks for
 * without implying it's ever meaningfully off.
 */
data class TripOptimizationPreferences(
    val pace: TripPace,
    val transportMode: TransportMode,
    val maximumActivitiesPerDay: Int? = null,
    val minimizeTravel: Boolean = true,
    val prioritizeInterests: List<String> = emptyList(),
    val budgetSensitivity: BudgetSensitivity? = null,
    val startDayPreference: DayEdgePreference = DayEdgePreference.STANDARD,
    val endDayPreference: DayEdgePreference = DayEdgePreference.STANDARD,
    val mealSpacingPreference: MealSpacingPreference = MealSpacingPreference.STANDARD,
    val preserveFixedItems: Boolean = true,
    val additionalSafeConstraints: String? = null,
) {
    companion object {
        const val MAX_ADDITIONAL_CONSTRAINTS_LENGTH = 500
        const val MIN_ACTIVITIES_PER_DAY = 1
        const val MAX_ACTIVITIES_PER_DAY = 20
    }
}
