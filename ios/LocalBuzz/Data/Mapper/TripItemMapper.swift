import FirebaseFirestore
import Foundation

/// Mirrors Android's `TripItemMapper.kt`.

extension ExternalEventSnapshotDto {
    func toDomain() -> ExternalEventSnapshot {
        ExternalEventSnapshot(title: title, description: description, imageUrl: imageUrl, sourceUrl: sourceUrl, sourceName: sourceName)
    }
}

extension ExternalEventSnapshot {
    func toWriteMap() -> [String: Any?] {
        ["title": title, "description": description, "imageUrl": imageUrl, "sourceUrl": sourceUrl, "sourceName": sourceName]
    }
}

extension TripItemDto {
    func toDomain(tripId: String) -> TripItem {
        TripItem(
            id: id ?? "",
            tripId: tripId,
            schemaVersion: schemaVersion,
            type: TripItemType.fromValue(type),
            eventId: eventId,
            externalEventSnapshot: externalEventSnapshot?.toDomain(),
            title: title,
            date: date.map { CalendarDate(isoString: $0) },
            startTime: startTime,
            endTime: endTime,
            timezone: timezone,
            venueName: venueName,
            address: address?.toDomain(),
            geo: geo?.toGeoLocation(),
            costLabel: costLabel,
            sourceType: SourceType.fromValue(sourceType),
            sourceUrl: sourceUrl,
            sourceName: sourceName,
            verificationStatus: EventVerificationStatus.fromValue(verificationStatus),
            notes: notes,
            sortOrder: sortOrder,
            isFixed: isFixed,
            createdAt: createdAt?.dateValue(),
            updatedAt: updatedAt?.dateValue()
        )
    }
}

/// `verificationStatus` is always forced to unverified — a client can never
/// mark an external event verified (`SECURITY.md`).
func tripItemCreateMap(
    type: TripItemType,
    eventId: String?,
    externalEventSnapshot: ExternalEventSnapshot?,
    title: String,
    date: CalendarDate?,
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
    isFixed: Bool
) -> [String: Any?] {
    precondition(
        !title.trimmingCharacters(in: .whitespaces).isEmpty && title.count <= TripItem.maxTitleLength,
        "title must be 1..\(TripItem.maxTitleLength) characters"
    )
    precondition((notes?.count ?? 0) <= TripItem.maxNotesLength, "notes must be at most \(TripItem.maxNotesLength) characters")
    precondition(
        (TripItem.minSortOrder...TripItem.maxSortOrder).contains(sortOrder),
        "sortOrder must be \(TripItem.minSortOrder)..\(TripItem.maxSortOrder)"
    )
    if let sourceUrl {
        let scheme = sourceUrl.components(separatedBy: "://").first ?? ""
        precondition(TripItem.approvedUrlSchemes.contains(scheme.lowercased()), "sourceUrl must use http or https: \(sourceUrl)")
    }

    return [
        "schemaVersion": TripItemDto.currentSchemaVersion,
        "type": type.rawValue,
        "eventId": eventId,
        "externalEventSnapshot": externalEventSnapshot?.toWriteMap(),
        "title": title,
        "date": date?.isoString,
        "startTime": startTime,
        "endTime": endTime,
        "timezone": timezone,
        "venueName": venueName,
        "address": address?.toWriteMap(),
        "geo": geo?.toGeoPoint(),
        "costLabel": costLabel,
        "sourceType": sourceType.rawValue,
        "sourceUrl": sourceUrl,
        "sourceName": sourceName,
        "verificationStatus": EventVerificationStatus.unverified.rawValue,
        "notes": notes,
        "sortOrder": sortOrder,
        "isFixed": isFixed,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
    ]
}

/// Update-map for an existing item — deliberately narrower than
/// `tripItemCreateMap`: never touches `type`/`eventId`/`externalEventSnapshot`/
/// `sourceType`/`sourceUrl`/`sourceName`/`verificationStatus`/`sortOrder`
/// (those are set once at creation, or — for `sortOrder` — only ever changed
/// via `TripRepository.batchUpdateSortOrders`).
func tripItemUpdateMap(
    title: String,
    date: CalendarDate?,
    startTime: String?,
    endTime: String?,
    timezone: String?,
    venueName: String?,
    address: Address?,
    geo: GeoLocation?,
    costLabel: String?,
    notes: String?,
    isFixed: Bool
) -> [String: Any?] {
    precondition(
        !title.trimmingCharacters(in: .whitespaces).isEmpty && title.count <= TripItem.maxTitleLength,
        "title must be 1..\(TripItem.maxTitleLength) characters"
    )
    precondition((notes?.count ?? 0) <= TripItem.maxNotesLength, "notes must be at most \(TripItem.maxNotesLength) characters")

    return [
        "title": title,
        "date": date?.isoString,
        "startTime": startTime,
        "endTime": endTime,
        "timezone": timezone,
        "venueName": venueName,
        "address": address?.toWriteMap(),
        "geo": geo?.toGeoPoint(),
        "costLabel": costLabel,
        "notes": notes,
        "isFixed": isFixed,
        "updatedAt": FieldValue.serverTimestamp(),
    ]
}
