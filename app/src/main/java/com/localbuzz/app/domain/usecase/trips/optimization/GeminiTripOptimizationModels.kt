package com.localbuzz.app.domain.usecase.trips.optimization

import java.time.LocalDate

/**
 * Kotlin-side mirror of `functions/src/contracts/itineraryOptimization/itineraryOptimizationContracts.ts`
 * (the `optimizeTrip` callable's response shape) — deliberately kept
 * separate from Trips Core's `TripGeminiContracts.kt` (out of this chunk's
 * file-ownership) so this chunk never needs write access to that file.
 * `TripOptimizationProposal`/`TripOptimizationChange` there remain the
 * stable shape a future Gemini optimizer was expected to produce; these
 * types are that "future" now arriving, scoped to this chunk's own package.
 *
 * **Why the UI can trust this never carries a factual-field edit**: none of
 * these types have a field for title, address, coordinates, price, venue,
 * source URL, or verification status — the backend's `.strict()` Zod schema
 * makes it structurally impossible for the model's response to smuggle one
 * in (see that file's doc comment). Only `date`/`sortOrder` ever move.
 */

enum class GeminiChangeType(val value: String) {
    MOVE("move"),
    REORDER("reorder"),
    KEEP("keep"),
    SUGGEST_REMOVAL("suggest_removal"),
    SUGGEST_ALTERNATIVE("suggest_alternative"),
    ADD_OPTIONAL_BREAK("add_optional_break"),
    UNKNOWN("unknown");

    companion object {
        fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN
    }
}

enum class GeminiWarningType(val value: String) {
    CONFLICT_REMAINING("conflict_remaining"),
    CONFLICT_RESOLVED("conflict_resolved"),
    DISTANCE("distance"),
    TIME("time"),
    LOW_CONFIDENCE("low_confidence"),
    UNKNOWN("unknown");

    companion object {
        fun fromValue(value: String?) = entries.firstOrNull { it.value == value } ?: UNKNOWN
    }
}

/** Only ever proposed for a non-fixed item — the backend validator rejects (and falls back to Basic Optimization on) any response that moves/reorders a fixed item. */
data class GeminiTripOptimizationChange(
    val itemId: String,
    val type: GeminiChangeType,
    val previousDay: LocalDate?,
    val proposedDay: LocalDate?,
    val previousOrder: Int?,
    val proposedOrder: Int?,
    val rationale: String,
) {
    /** Only [GeminiChangeType.MOVE]/[GeminiChangeType.REORDER] carry a writable `date`/`sortOrder` change — every other type is informational-only, never applied (`GEMINI_ITINERARY_OPTIMIZATION.md`: "never introduce a factual event... not automatically saved"). */
    val isApplicable: Boolean get() = (type == GeminiChangeType.MOVE || type == GeminiChangeType.REORDER) && proposedOrder != null
    val movesDay: Boolean get() = proposedDay != previousDay
}

data class GeminiTripOptimizationDayPlan(val date: LocalDate, val itemIdsInOrder: List<String>)

data class GeminiTripOptimizationWarning(val type: GeminiWarningType, val itemIds: List<String>, val message: String)

/** [isUnverifiedSuggestion] is always `true`, server-stamped — never settable by the model itself. */
data class GeminiTripOptimizationAlternative(
    val forItemId: String?,
    val title: String,
    val description: String,
    val isUnverifiedSuggestion: Boolean = true,
)

data class GeminiOptimizationQuota(val used: Int, val limit: Int) {
    val remaining: Int get() = (limit - used).coerceAtLeast(0)
}

/**
 * A full proposed re-plan of a trip's itinerary from the Gemini-optimization
 * backend (or its automatic Basic Optimization fallback — see [usedFallback]/
 * [model]). Never applied automatically — the UI always renders this as a
 * diff-style preview and requires an explicit user Accept/Select before any
 * write reaches Firestore (`ApplyGeminiOptimizationProposalUseCase`).
 */
data class GeminiTripOptimizationProposal(
    val proposalId: String,
    val tripId: String,
    val generatedAt: String,
    /** e.g. `"gemini-2.0-flash"`, `"basic"`, or `"fake-gemini"` (emulator) — the UI must never present a `"basic"` proposal as AI-generated (`GEMINI_ITINERARY_OPTIMIZATION.md`: "do not imply Gemini ran when it did not"). */
    val model: String,
    /** `true` when the backend automatically substituted Basic Optimization because Gemini was unavailable/invalid — distinct from the user explicitly tapping "Use Basic Optimization." */
    val usedFallback: Boolean,
    /** Fingerprint of the canonical items this proposal was generated against — re-sent as `clientItemsVersion` on the next request, and re-checked against a fresh read before applying (see [ApplyGeminiOptimizationProposalUseCase]). */
    val itemsVersion: String,
    val dayPlans: List<GeminiTripOptimizationDayPlan>,
    val changes: List<GeminiTripOptimizationChange>,
    val warnings: List<GeminiTripOptimizationWarning>,
    val alternatives: List<GeminiTripOptimizationAlternative>,
    val summary: String,
    val limitations: List<String>,
    val quota: GeminiOptimizationQuota,
) {
    val applicableChanges: List<GeminiTripOptimizationChange> get() = changes.filter { it.isApplicable }
    val isEmpty: Boolean get() = applicableChanges.isEmpty()
}

/** What was actually written to Firestore by [ApplyGeminiOptimizationProposalUseCase.apply] — carries enough of each applied change to reverse it exactly on undo. */
data class AppliedGeminiOptimization(val appliedChanges: List<GeminiTripOptimizationChange>) {
    val isEmpty: Boolean get() = appliedChanges.isEmpty()
}
