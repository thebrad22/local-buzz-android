import FirebaseFirestore
import Foundation

/// Mirrors Android's `AppNotificationMapper` read side: lenient field-by-field
/// parsing so one malformed item never breaks the feed.
func appNotification(from snapshot: DocumentSnapshot, uid: String) -> AppNotification? {
    guard let map = snapshot.data() else { return nil }
    var data: [String: String] = [:]
    if let raw = map["data"] as? [String: Any] {
        for (key, value) in raw {
            if let string = value as? String { data[key] = string } else if let number = value as? NSNumber { data[key] = number.stringValue }
        }
    }
    return AppNotification(
        id: snapshot.documentID,
        uid: uid,
        schemaVersion: (map["schemaVersion"] as? NSNumber)?.intValue ?? 1,
        type: map["type"] as? String ?? "",
        title: map["title"] as? String ?? "",
        body: map["body"] as? String,
        imageUrl: map["imageUrl"] as? String,
        deepLink: map["deepLink"] as? String,
        data: data,
        readAt: (map["readAt"] as? Timestamp)?.dateValue(),
        createdAt: (map["createdAt"] as? Timestamp)?.dateValue(),
        expiresAt: (map["expiresAt"] as? Timestamp)?.dateValue()
    )
}

/// Mirrors Android's `NotificationRepositoryImpl`.
final class NotificationRepositoryImpl: NotificationRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func observeNotifications(uid: String, limit: Int) -> AsyncStream<DomainResult<[AppNotification]>> {
        firestoreObserve(firebaseAvailability) {
            let query = self.firestore()
                .collection("\(FirestorePaths.notifications)/\(uid)/\(FirestorePaths.notificationItemsSubcollection)")
                .order(by: "createdAt", descending: true)
                .limit(to: limit)
            let source = query.snapshotStream()
            return AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in source {
                            continuation.yield(snapshot.documents.compactMap { appNotification(from: $0, uid: uid) })
                        }
                        continuation.finish()
                    } catch {
                        continuation.finish(throwing: error)
                    }
                }
                continuation.onTermination = { _ in task.cancel() }
            }
        }
    }

    func markNotificationRead(uid: String, notificationId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.notificationDoc(uid, notificationId))
                .updateData(["readAt": FieldValue.serverTimestamp()])
            return ()
        }
    }
}

/// Mirrors Android's `FcmTokenRepositoryImpl`.
final class FcmTokenRepositoryImpl: FcmTokenRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func registerToken(uid: String, tokenId: String, token: String, platform: FcmPlatform, appVersion: String?, deviceLabel: String?) async -> DomainResult<Void> {
        guard !token.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            return .failure(.validation(message: "token must not be blank"))
        }
        return await firestoreCall(firebaseAvailability) {
            var map: [String: Any] = [
                "schemaVersion": 1,
                "token": token,
                "platform": platform.rawValue,
                "createdAt": FieldValue.serverTimestamp(),
                "updatedAt": FieldValue.serverTimestamp(),
                "lastSeenAt": FieldValue.serverTimestamp()
            ]
            map["appVersion"] = appVersion ?? NSNull()
            map["deviceLabel"] = deviceLabel ?? NSNull()
            try await self.firestore().document(FirestorePaths.fcmTokenDoc(uid, tokenId)).setData(map)
            return ()
        }
    }

    func getLastSeenAt(uid: String, tokenId: String) async -> DomainResult<Date?> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.fcmTokenDoc(uid, tokenId)).getDocument()
            guard snapshot.exists else { return nil }
            return (snapshot.data()?["lastSeenAt"] as? Timestamp)?.dateValue()
        }
    }

    func touchLastSeen(uid: String, tokenId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.fcmTokenDoc(uid, tokenId)).updateData([
                "lastSeenAt": FieldValue.serverTimestamp(),
                "updatedAt": FieldValue.serverTimestamp()
            ])
            return ()
        }
    }

    func deleteToken(uid: String, tokenId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.fcmTokenDoc(uid, tokenId)).delete()
            return ()
        }
    }
}

/// Parses `notificationPreferences`, defaulting each missing field.
func notificationPreferences(from snapshot: DocumentSnapshot) -> NotificationPreferences {
    let defaults = NotificationPreferences()
    guard let map = snapshot.data()?["notificationPreferences"] as? [String: Any] else { return defaults }
    func flag(_ key: String, _ fallback: Bool) -> Bool { map[key] as? Bool ?? fallback }
    return NotificationPreferences(
        savedEventReminders: flag("savedEventReminders", defaults.savedEventReminders),
        eventChanges: flag("eventChanges", defaults.eventChanges),
        expiringSpecials: flag("expiringSpecials", defaults.expiringSpecials),
        weekendRecommendations: flag("weekendRecommendations", defaults.weekendRecommendations),
        buzzReplies: flag("buzzReplies", defaults.buzzReplies),
        businessVerification: flag("businessVerification", defaults.businessVerification),
        businessPostExpiration: flag("businessPostExpiration", defaults.businessPostExpiration),
        tripReminders: flag("tripReminders", defaults.tripReminders),
        marketing: flag("marketing", defaults.marketing)
    )
}

/// Mirrors Android's `FirestoreNotificationPreferencesDataSource`.
final class NotificationPreferencesRepositoryImpl: NotificationPreferencesRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func observePreferences(uid: String) -> AsyncStream<DomainResult<NotificationPreferences>> {
        firestoreObserve(firebaseAvailability) {
            let source = self.firestore().document(FirestorePaths.privateProfileDoc(uid)).snapshotStream()
            return AsyncThrowingStream { continuation in
                let task = Task {
                    do {
                        for try await snapshot in source { continuation.yield(notificationPreferences(from: snapshot)) }
                        continuation.finish()
                    } catch {
                        continuation.finish(throwing: error)
                    }
                }
                continuation.onTermination = { _ in task.cancel() }
            }
        }
    }

    func updatePreferences(uid: String, preferences: NotificationPreferences) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.privateProfileDoc(uid)).setData([
                "notificationPreferences": preferences.toWriteMap(),
                "updatedAt": FieldValue.serverTimestamp()
            ], merge: true)
            return ()
        }
    }
}
