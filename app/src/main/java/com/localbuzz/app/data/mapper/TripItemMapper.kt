package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.ExternalEventSnapshotDto
import com.localbuzz.app.data.dto.TripItemDto
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.EventVerificationStatus
import com.localbuzz.app.domain.model.ExternalEventSnapshot
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.SourceType
import com.localbuzz.app.domain.model.TripItem
import com.localbuzz.app.domain.model.TripItemType
import java.time.LocalDate

private fun ExternalEventSnapshotDto.toDomain() = ExternalEventSnapshot(title, description, imageUrl, sourceUrl, sourceName)
private fun ExternalEventSnapshot.toWriteMap(): Map<String, Any?> = mapOf(
    "title" to title, "description" to description, "imageUrl" to imageUrl,
    "sourceUrl" to sourceUrl, "sourceName" to sourceName,
)

fun TripItemDto.toDomain(tripId: String): TripItem = TripItem(
    id = id,
    tripId = tripId,
    schemaVersion = schemaVersion,
    type = TripItemType.fromValue(type),
    eventId = eventId,
    externalEventSnapshot = externalEventSnapshot?.toDomain(),
    title = title,
    date = date?.let { LocalDate.parse(it) },
    startTime = startTime,
    endTime = endTime,
    timezone = timezone,
    venueName = venueName,
    address = address?.toDomain(),
    geo = geo?.toGeoLocation(),
    costLabel = costLabel,
    sourceType = SourceType.fromValue(sourceType),
    sourceUrl = sourceUrl,
    sourceName = sourceName,
    verificationStatus = EventVerificationStatus.fromValue(verificationStatus),
    notes = notes,
    sortOrder = sortOrder.toInt(),
    isFixed = isFixed,
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
)

/** `verificationStatus` is always forced to unverified — a client can never mark an external event verified (SECURITY.md). */
fun tripItemCreateMap(
    type: TripItemType,
    eventId: String?,
    externalEventSnapshot: ExternalEventSnapshot?,
    title: String,
    date: LocalDate?,
    startTime: String?,
    endTime: String?,
    timezone: String?,
    venueName: String?,
    address: Address?,
    geo: GeoLocation?,
    costLabel: String?,
    sourceType: SourceType,
    sourceUrl: String?,
    sourceName: String?,
    notes: String?,
    sortOrder: Int,
    isFixed: Boolean,
): Map<String, Any?> {
    require(title.isNotBlank() && title.length <= TripItem.MAX_TITLE_LENGTH) {
        "title must be 1..${TripItem.MAX_TITLE_LENGTH} characters"
    }
    require((notes?.length ?: 0) <= TripItem.MAX_NOTES_LENGTH) { "notes must be at most ${TripItem.MAX_NOTES_LENGTH} characters" }
    require(sortOrder in TripItem.MIN_SORT_ORDER..TripItem.MAX_SORT_ORDER) {
        "sortOrder must be ${TripItem.MIN_SORT_ORDER}..${TripItem.MAX_SORT_ORDER}"
    }
    sourceUrl?.let {
        val scheme = it.substringBefore("://", missingDelimiterValue = "")
        require(scheme.lowercase() in TripItem.APPROVED_URL_SCHEMES) { "sourceUrl must use http or https: $it" }
    }

    return mapOf(
        "schemaVersion" to TripItemDto.CURRENT_SCHEMA_VERSION,
        "type" to type.value,
        "eventId" to eventId,
        "externalEventSnapshot" to externalEventSnapshot?.toWriteMap(),
        "title" to title,
        "date" to date?.toString(),
        "startTime" to startTime,
        "endTime" to endTime,
        "timezone" to timezone,
        "venueName" to venueName,
        "address" to address?.toWriteMap(),
        "geo" to geo?.toGeoPoint(),
        "costLabel" to costLabel,
        "sourceType" to sourceType.value,
        "sourceUrl" to sourceUrl,
        "sourceName" to sourceName,
        "verificationStatus" to EventVerificationStatus.UNVERIFIED.value,
        "notes" to notes,
        "sortOrder" to sortOrder,
        "isFixed" to isFixed,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

/**
 * Update-map for an existing item — deliberately narrower than
 * [tripItemCreateMap]: never touches `type`/`eventId`/`externalEventSnapshot`/
 * `sourceType`/`sourceUrl`/`sourceName`/`verificationStatus`/`sortOrder`
 * (those are set once at creation, or — for `sortOrder` — only ever changed
 * via [com.localbuzz.app.domain.repository.TripRepository.batchUpdateSortOrders]).
 */
fun tripItemUpdateMap(
    title: String,
    date: LocalDate?,
    startTime: String?,
    endTime: String?,
    timezone: String?,
    venueName: String?,
    address: Address?,
    geo: GeoLocation?,
    costLabel: String?,
    notes: String?,
    isFixed: Boolean,
): Map<String, Any?> {
    require(title.isNotBlank() && title.length <= TripItem.MAX_TITLE_LENGTH) {
        "title must be 1..${TripItem.MAX_TITLE_LENGTH} characters"
    }
    require((notes?.length ?: 0) <= TripItem.MAX_NOTES_LENGTH) { "notes must be at most ${TripItem.MAX_NOTES_LENGTH} characters" }

    return mapOf(
        "title" to title,
        "date" to date?.toString(),
        "startTime" to startTime,
        "endTime" to endTime,
        "timezone" to timezone,
        "venueName" to venueName,
        "address" to address?.toWriteMap(),
        "geo" to geo?.toGeoPoint(),
        "costLabel" to costLabel,
        "notes" to notes,
        "isFixed" to isFixed,
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}
