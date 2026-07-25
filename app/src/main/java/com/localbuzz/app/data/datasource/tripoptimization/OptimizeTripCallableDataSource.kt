package com.localbuzz.app.data.datasource.tripoptimization

import com.google.firebase.functions.FirebaseFunctions
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiChangeType
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiOptimizationQuota
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationAlternative
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationChange
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationDayPlan
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationProposal
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiTripOptimizationWarning
import com.localbuzz.app.domain.usecase.trips.optimization.GeminiWarningType
import com.localbuzz.app.domain.usecase.trips.optimization.TripOptimizationPreferences
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import javax.inject.Inject

/**
 * Raw `optimizeTrip` callable invocation + request/response mapping —
 * separate from `TripOptimizationRepositoryImpl` so the
 * `FirebaseAvailability`/`DomainResult` guard (`functionsCall`, matching
 * `EngagementRepositoryImpl`'s existing pattern) stays in the repository
 * layer and this class only ever deals in plain callable payloads.
 */
class OptimizeTripCallableDataSource @Inject constructor(
    private val functionsLazy: Lazy<FirebaseFunctions>,
) {
    suspend fun optimizeTrip(
        tripId: String,
        preferences: TripOptimizationPreferences,
        clientItemsVersion: String?,
    ): GeminiTripOptimizationProposal {
        val payload = buildPayload(tripId, preferences, clientItemsVersion)
        val result = functionsLazy.get().getHttpsCallable("optimizeTrip").call(payload).await()
        @Suppress("UNCHECKED_CAST")
        val data = result.data as? Map<String, Any?> ?: error("optimizeTrip: unexpected response shape")
        return parseProposal(data)
    }

    private fun buildPayload(
        tripId: String,
        prefs: TripOptimizationPreferences,
        clientItemsVersion: String?,
    ): Map<String, Any> = buildMap {
        put("tripId", tripId)
        put("pace", prefs.pace.value)
        put("transportMode", prefs.transportMode.value)
        prefs.maximumActivitiesPerDay?.let { put("maximumActivitiesPerDay", it) }
        put("minimizeTravel", prefs.minimizeTravel)
        if (prefs.prioritizeInterests.isNotEmpty()) put("prioritizeInterests", prefs.prioritizeInterests)
        prefs.budgetSensitivity?.let { put("budgetSensitivity", it.value) }
        put("startDayPreference", prefs.startDayPreference.value)
        put("endDayPreference", prefs.endDayPreference.value)
        put("mealSpacingPreference", prefs.mealSpacingPreference.value)
        prefs.additionalSafeConstraints
            ?.take(TripOptimizationPreferences.MAX_ADDITIONAL_CONSTRAINTS_LENGTH)
            ?.takeIf { it.isNotBlank() }
            ?.let { put("additionalSafeConstraints", it) }
        clientItemsVersion?.let { put("clientItemsVersion", it) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseProposal(data: Map<String, Any?>): GeminiTripOptimizationProposal {
        val quotaMap = data["quota"] as? Map<String, Any?> ?: emptyMap()
        return GeminiTripOptimizationProposal(
            proposalId = data["proposalId"] as? String ?: "",
            tripId = data["tripId"] as? String ?: "",
            generatedAt = data["generatedAt"] as? String ?: "",
            model = data["model"] as? String ?: "unknown",
            usedFallback = data["usedFallback"] as? Boolean ?: false,
            itemsVersion = data["itemsVersion"] as? String ?: "",
            dayPlans = (data["dayPlans"] as? List<Map<String, Any?>>).orEmpty().mapNotNull(::parseDayPlan),
            changes = (data["changes"] as? List<Map<String, Any?>>).orEmpty().map(::parseChange),
            warnings = (data["warnings"] as? List<Map<String, Any?>>).orEmpty().map(::parseWarning),
            alternatives = (data["alternatives"] as? List<Map<String, Any?>>).orEmpty().map(::parseAlternative),
            summary = data["summary"] as? String ?: "",
            limitations = (data["limitations"] as? List<String>).orEmpty(),
            quota = GeminiOptimizationQuota(
                used = (quotaMap["used"] as? Number)?.toInt() ?: 0,
                limit = (quotaMap["limit"] as? Number)?.toInt() ?: 0,
            ),
        )
    }

    private fun parseDayPlan(map: Map<String, Any?>): GeminiTripOptimizationDayPlan? {
        val date = parseDate(map["date"] as? String) ?: return null
        @Suppress("UNCHECKED_CAST")
        val itemIds = (map["itemIds"] as? List<String>).orEmpty()
        return GeminiTripOptimizationDayPlan(date, itemIds)
    }

    private fun parseChange(map: Map<String, Any?>): GeminiTripOptimizationChange = GeminiTripOptimizationChange(
        itemId = map["itemId"] as? String ?: "",
        type = GeminiChangeType.fromValue(map["changeType"] as? String),
        previousDay = parseDate(map["oldDay"] as? String),
        proposedDay = parseDate(map["newDay"] as? String),
        previousOrder = (map["oldOrder"] as? Number)?.toInt(),
        proposedOrder = (map["newOrder"] as? Number)?.toInt(),
        rationale = map["reason"] as? String ?: "",
    )

    private fun parseWarning(map: Map<String, Any?>): GeminiTripOptimizationWarning {
        @Suppress("UNCHECKED_CAST")
        val itemIds = (map["itemIds"] as? List<String>).orEmpty()
        return GeminiTripOptimizationWarning(
            type = GeminiWarningType.fromValue(map["type"] as? String),
            itemIds = itemIds,
            message = map["message"] as? String ?: "",
        )
    }

    private fun parseAlternative(map: Map<String, Any?>): GeminiTripOptimizationAlternative = GeminiTripOptimizationAlternative(
        forItemId = map["forItemId"] as? String,
        title = map["title"] as? String ?: "",
        description = map["description"] as? String ?: "",
    )

    private fun parseDate(value: String?): LocalDate? = value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}
