package com.localbuzz.app.data.datasource.eventdiscovery

import com.localbuzz.app.domain.model.EventCategory
import com.localbuzz.app.domain.usecase.trips.discovery.DiscoveredEventCandidate
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryCostType
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryQuotaState
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryResultStatus
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchResult
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoveryVerificationStatus
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Maps between [EventDiscoverySearchRequest]/[EventDiscoverySearchResult]
 * and the raw `Map`/`List` shape a `FirebaseFunctions` callable actually
 * sends/returns — mirrors
 * `functions/src/contracts/eventDiscovery/eventDiscoveryContracts.ts`
 * field-for-field. Kept in its own file (not inside the repository impl)
 * so the wire-shape parsing is unit-testable in isolation, matching this
 * codebase's existing mapper convention (`data/mapper` package).
 */

private val ISO_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

fun EventDiscoverySearchRequest.toCallablePayload(): Map<String, Any> = buildMap {
    put("tripId", tripId)
    put("destinationLabel", destinationLabel)
    put("destinationLatitude", destinationGeo.latitude)
    put("destinationLongitude", destinationGeo.longitude)
    put("destinationTimezone", destinationTimezone)
    put("startDate", startDate.format(ISO_DATE))
    put("endDate", endDate.format(ISO_DATE))
    put("categories", categories.map { it.value })
    put("freeOnly", freeOnly)
    put("familyFriendly", familyFriendly)
    put("radiusMiles", radiusMiles)
    cacheCursor?.let { put("cacheCursor", it) }
}

private fun Any?.asStringOrNull(): String? = this as? String

private fun Any?.asString(default: String = ""): String = this as? String ?: default

private fun Any?.asDoubleOrNull(): Double? = when (this) {
    is Double -> this
    is Long -> this.toDouble()
    is Int -> this.toDouble()
    is Number -> this.toDouble()
    else -> null
}

private fun Any?.asIntOrDefault(default: Int): Int = when (this) {
    is Long -> this.toInt()
    is Int -> this
    is Number -> this.toInt()
    else -> default
}

private fun Any?.asBooleanOrNull(): Boolean? = this as? Boolean

private fun Any?.asInstantOrNull(): Instant? = (this as? String)?.let { runCatching { Instant.parse(it) }.getOrNull() }

private fun Any?.asLocalDateOrDefault(default: LocalDate): LocalDate =
    (this as? String)?.let { runCatching { LocalDate.parse(it, ISO_DATE) }.getOrNull() } ?: default

private fun parseCategory(raw: Any?): EventCategory? = (raw as? String)?.let { value ->
    EventCategory.entries.firstOrNull { it.value == value }
}

private fun parseCostType(raw: Any?): EventDiscoveryCostType? = when (raw as? String) {
    "free" -> EventDiscoveryCostType.FREE
    "fixed" -> EventDiscoveryCostType.FIXED
    "range" -> EventDiscoveryCostType.RANGE
    "unknown" -> EventDiscoveryCostType.UNKNOWN
    else -> null
}

private fun parseVerificationStatus(raw: Any?): EventDiscoveryVerificationStatus = when (raw as? String) {
    "source_confirmed" -> EventDiscoveryVerificationStatus.SOURCE_CONFIRMED
    "partial_information" -> EventDiscoveryVerificationStatus.PARTIAL_INFORMATION
    "low_confidence" -> EventDiscoveryVerificationStatus.LOW_CONFIDENCE
    else -> EventDiscoveryVerificationStatus.UNKNOWN
}

private fun parseStatus(raw: Any?): EventDiscoveryResultStatus = when (raw as? String) {
    "ok" -> EventDiscoveryResultStatus.OK
    "partial" -> EventDiscoveryResultStatus.PARTIAL
    "empty" -> EventDiscoveryResultStatus.EMPTY
    "service_not_configured" -> EventDiscoveryResultStatus.SERVICE_NOT_CONFIGURED
    else -> EventDiscoveryResultStatus.UNKNOWN
}

private fun parseQuota(raw: Any?): EventDiscoveryQuotaState {
    val map = raw as? Map<*, *> ?: emptyMap<Any, Any>()
    return EventDiscoveryQuotaState(
        used = map["used"].asIntOrDefault(0),
        limit = map["limit"].asIntOrDefault(0),
        remaining = map["remaining"].asIntOrDefault(0),
        resetDate = map["resetDate"].asLocalDateOrDefault(LocalDate.now()),
    )
}

/** A candidate missing its two required source-attribution fields (or a start time) can't be trusted or scheduled — dropped defensively rather than surfaced half-formed, mirroring the backend's own "every result must have a source URL" rule. */
private fun parseCandidateOrNull(raw: Any?): DiscoveredEventCandidate? {
    val map = raw as? Map<*, *> ?: return null
    val candidateId = map["candidateId"].asStringOrNull() ?: return null
    val title = map["title"].asStringOrNull() ?: return null
    val sourceUrl = map["sourceUrl"].asStringOrNull()?.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: return null
    val sourceName = map["sourceName"].asStringOrNull() ?: return null
    val startAt = map["startAt"].asInstantOrNull() ?: return null
    val sourceRetrievedAt = map["sourceRetrievedAt"].asInstantOrNull() ?: Instant.now()

    return DiscoveredEventCandidate(
        candidateId = candidateId,
        title = title,
        description = map["description"].asStringOrNull(),
        category = parseCategory(map["category"]),
        organizerName = map["organizerName"].asStringOrNull(),
        venueName = map["venueName"].asStringOrNull(),
        address = map["address"].asStringOrNull(),
        latitude = map["latitude"].asDoubleOrNull(),
        longitude = map["longitude"].asDoubleOrNull(),
        startAt = startAt,
        endAt = map["endAt"].asInstantOrNull(),
        timezone = map["timezone"].asStringOrNull(),
        costType = parseCostType(map["costType"]),
        minimumCost = map["minimumCost"].asDoubleOrNull(),
        maximumCost = map["maximumCost"].asDoubleOrNull(),
        currency = map["currency"].asStringOrNull(),
        displayCost = map["displayCost"].asStringOrNull(),
        ticketUrl = map["ticketUrl"].asStringOrNull()?.takeIf { it.startsWith("http://") || it.startsWith("https://") },
        sourceUrl = sourceUrl,
        sourceName = sourceName,
        sourceRetrievedAt = sourceRetrievedAt,
        confidence = map["confidence"].asDoubleOrNull() ?: 0.0,
        verificationStatus = parseVerificationStatus(map["verificationStatus"]),
        familyFriendly = map["familyFriendly"].asBooleanOrNull(),
        ageRestriction = map["ageRestriction"].asStringOrNull(),
    )
}

fun parseDiscoverExternalEventsResponse(raw: Any?): EventDiscoverySearchResult {
    val map = raw as? Map<*, *> ?: emptyMap<Any, Any>()
    val candidates = (map["candidates"] as? List<*>).orEmpty().mapNotNull { parseCandidateOrNull(it) }
    return EventDiscoverySearchResult(
        status = parseStatus(map["status"]),
        candidates = candidates,
        message = map["message"].asStringOrNull(),
        quota = parseQuota(map["quota"]),
        fromCache = map["fromCache"].asBooleanOrNull() ?: false,
        nextCacheCursor = map["nextCacheCursor"].asStringOrNull(),
    )
}
