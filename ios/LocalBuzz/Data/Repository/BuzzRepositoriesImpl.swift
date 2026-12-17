import FirebaseFirestore
import FirebaseFunctions
import FirebaseStorage
import Foundation
import UIKit

/// Mirrors Android's `BlockRepositoryImpl`.
final class BlockRepositoryImpl: BlockRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore

    init(firebaseAvailability: FirebaseAvailability, firestore: @escaping () -> Firestore = { Firestore.firestore() }) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
    }

    func blockUser(uid: String, blockedUid: String) async -> DomainResult<Void> {
        guard uid != blockedUid else { return .failure(.validation(message: "You can't block yourself.")) }
        return await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.blockedUserDoc(uid, blockedUid))
                .setData(blockCreateMap(uid: uid, blockedUid: blockedUid))
            return ()
        }
    }

    func unblockUser(uid: String, blockedUid: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.blockedUserDoc(uid, blockedUid)).delete()
            return ()
        }
    }

    func observeBlockedUsers(uid: String) -> AsyncStream<DomainResult<[Block]>> {
        firestoreObserve(firebaseAvailability) {
            let source = self.firestore()
                .collection("\(FirestorePaths.blocks)/\(uid)/\(FirestorePaths.blockedUsersSubcollection)")
                .snapshotStream()
            return mapStream(source) { snapshot in
                snapshot.documents.compactMap { try? $0.data(as: BlockDto.self).toDomain(uid: uid) }
            }
        }
    }
}

/// Maps a snapshot stream to a domain stream.
private func mapStream<S, T: Sendable>(
    _ source: AsyncThrowingStream<S, Error>, _ transform: @escaping @Sendable (S) -> T
) -> AsyncThrowingStream<T, Error> where S: Sendable {
    AsyncThrowingStream { continuation in
        let task = Task {
            do {
                for try await value in source { continuation.yield(transform(value)) }
                continuation.finish()
            } catch {
                continuation.finish(throwing: error)
            }
        }
        continuation.onTermination = { _ in task.cancel() }
    }
}

/// Mirrors Android's `BuzzRepositoryImpl`.
final class BuzzRepositoryImpl: BuzzRepository {
    static let maxImageDimension: CGFloat = 1600
    static let initialJpegQuality: CGFloat = 0.85
    static let minJpegQuality: CGFloat = 0.5
    static let jpegQualityStep: CGFloat = 0.1
    /// `storage.rules`' 8 MB cap for `buzz/` (DATA_MODEL.md §10).
    static let maxImageUploadBytes = 8 * 1024 * 1024

    private let firebaseAvailability: FirebaseAvailability
    private let firestore: () -> Firestore
    private let functions: () -> Functions
    private let storage: () -> Storage

    init(
        firebaseAvailability: FirebaseAvailability,
        firestore: @escaping () -> Firestore = { Firestore.firestore() },
        functions: @escaping () -> Functions = { Functions.functions() },
        storage: @escaping () -> Storage = { Storage.storage() }
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.firestore = firestore
        self.functions = functions
        self.storage = storage
    }

    func getChannel(channelId: String) async -> DomainResult<BuzzChannel> {
        let result: DomainResult<BuzzChannel?> = await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.buzzChannelDoc(channelId)).getDocument()
            guard snapshot.exists else { return nil }
            return try snapshot.data(as: BuzzChannelDto.self).toDomain()
        }
        return Self.requireFound(result)
    }

    func findNearestChannels(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double, limit: Int) async -> DomainResult<[BuzzChannel]> {
        await firestoreCall(firebaseAvailability) {
            let collection = self.firestore().collection(FirestorePaths.buzzChannels)
            // The GeoPoint field is `center`, not GeoQueryExecutor's `geo` default.
            let page = try await GeoQueryExecutor.queryWithinRadius(
                collection: collection,
                applyFilters: { $0.whereField("status", isEqualTo: "active") },
                centerLatitude: centerLatitude, centerLongitude: centerLongitude,
                radiusMiles: radiusMiles, limit: limit, geoFieldName: "center"
            )
            return page.matches
                .sorted { $0.distanceMiles < $1.distanceMiles }
                .compactMap { try? $0.document.data(as: BuzzChannelDto.self).toDomain() }
        }
    }

    func observeMessages(channelId: String, limit: Int) -> AsyncStream<DomainResult<BuzzMessagePage>> {
        firestoreObserve(firebaseAvailability) {
            let source = self.messagesCollection(channelId)
                .order(by: "createdAt", descending: true)
                .limit(to: limit)
                .snapshotStream()
            return mapStream(source) { snapshot in
                let messages = snapshot.documents
                    .compactMap { try? $0.data(as: BuzzMessageDto.self).toDomain(channelId: channelId) }
                    .reversed() // oldest-first for display (APP_SPEC.md §4.3)
                return BuzzMessagePage(messages: Array(messages), isFromCache: snapshot.metadata.isFromCache)
            }
        }
    }

    func getOlderMessages(channelId: String, beforeCreatedAt: Date, limit: Int) async -> DomainResult<[BuzzMessage]> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.messagesCollection(channelId)
                .order(by: "createdAt", descending: true)
                .start(after: [Timestamp(date: beforeCreatedAt)])
                .limit(to: limit)
                .getDocuments()
            return snapshot.documents
                .compactMap { try? $0.data(as: BuzzMessageDto.self).toDomain(channelId: channelId) }
                .reversed()
        }
    }

    func getReplies(channelId: String, rootMessageId: String) async -> DomainResult<[BuzzMessage]> {
        await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.messagesCollection(channelId)
                .whereField("replyToMessageId", isEqualTo: rootMessageId)
                .getDocuments()
            return snapshot.documents
                .compactMap { try? $0.data(as: BuzzMessageDto.self).toDomain(channelId: channelId) }
                .sorted { ($0.createdAt ?? .distantPast) < ($1.createdAt ?? .distantPast) }
        }
    }

    func getMessage(channelId: String, messageId: String) async -> DomainResult<BuzzMessage> {
        let result: DomainResult<BuzzMessage?> = await firestoreCall(firebaseAvailability) {
            let snapshot = try await self.firestore().document(FirestorePaths.buzzMessageDoc(channelId, messageId)).getDocument()
            guard snapshot.exists else { return nil }
            return try snapshot.data(as: BuzzMessageDto.self).toDomain(channelId: channelId)
        }
        return Self.requireFound(result)
    }

    /// A missing document is `.notFound` (Android's `!!` on a null `toObject`).
    private static func requireFound<T>(_ result: DomainResult<T?>) -> DomainResult<T> {
        switch result {
        case .success(let value): return value.map { .success($0) } ?? .failure(.notFound)
        case .failure(let error): return .failure(error)
        }
    }

    func sendMessage(channelId: String, authorUid: String, text: String?, imageUrl: String?, replyToMessageId: String?) async -> DomainResult<String> {
        let map: [String: Any]
        do {
            map = try buzzMessageCreateMap(authorUid: authorUid, text: text, imageUrl: imageUrl, replyToMessageId: replyToMessageId)
        } catch let BuzzValidationError.message(message) {
            return .failure(.validation(message: message))
        } catch {
            return .failure(.unknown(message: error.localizedDescription))
        }
        return await firestoreCall(firebaseAvailability) {
            let reference = self.messagesCollection(channelId).document()
            try await reference.setData(map)
            return reference.documentID
        }
    }

    func sendMessageWithOptionalImage(
        channelId: String, authorUid: String, text: String?, localImageURL: URL?, replyToMessageId: String?,
        onUploadProgress: @escaping @Sendable (Double) -> Void
    ) async -> DomainResult<String> {
        guard let localImageURL else {
            return await sendMessage(channelId: channelId, authorUid: authorUid, text: text, imageUrl: nil, replyToMessageId: replyToMessageId)
        }
        // Validate before spending an upload on a message that can't be created.
        guard (text?.count ?? 0) <= BuzzMessage.maxTextLength else {
            return .failure(.validation(message: "text must be at most \(BuzzMessage.maxTextLength) characters"))
        }
        let compressed: Data
        do { compressed = try Self.compressImage(at: localImageURL) } catch {
            return .failure(.validation(message: "That photo couldn't be read. Try a different one."))
        }
        let reference = messagesCollection(channelId).document()
        let imageResult: DomainResult<String> = await firestoreCall(firebaseAvailability) {
            let storageRef = self.storage().reference(withPath: "buzz/\(channelId)/\(authorUid)/\(reference.documentID)/\(reference.documentID).jpg")
            let metadata = StorageMetadata()
            metadata.contentType = "image/jpeg"
            _ = try await storageRef.putDataAsync(compressed, metadata: metadata) { progress in
                if let progress, progress.totalUnitCount > 0 {
                    onUploadProgress(Double(progress.completedUnitCount) / Double(progress.totalUnitCount))
                }
            }
            return try await storageRef.downloadURL().absoluteString
        }
        // If the upload fails, no message doc is created.
        guard case .success(let imageUrl) = imageResult else {
            if case .failure(let error) = imageResult { return .failure(error) }
            return .failure(.network)
        }
        let map: [String: Any]
        do {
            map = try buzzMessageCreateMap(authorUid: authorUid, text: text, imageUrl: imageUrl, replyToMessageId: replyToMessageId)
        } catch {
            return .failure(.unknown(message: error.localizedDescription))
        }
        return await firestoreCall(firebaseAvailability) {
            try await reference.setData(map)
            return reference.documentID
        }
    }

    /// Downscale to `maxImageDimension` on the longest side, then step JPEG
    /// quality down until under the 8 MB cap.
    static func compressImage(at url: URL) throws -> Data {
        guard let data = try? Data(contentsOf: url), let original = UIImage(data: data),
              original.size.width > 0, original.size.height > 0 else {
            throw BuzzImageError.invalid
        }
        let longest = max(original.size.width, original.size.height)
        let image: UIImage
        if longest > maxImageDimension {
            let scale = maxImageDimension / longest
            let target = CGSize(width: original.size.width * scale, height: original.size.height * scale)
            let format = UIGraphicsImageRendererFormat.default()
            format.scale = 1
            image = UIGraphicsImageRenderer(size: target, format: format).image { _ in original.draw(in: CGRect(origin: .zero, size: target)) }
        } else {
            image = original
        }
        var quality = initialJpegQuality
        guard var bytes = image.jpegData(compressionQuality: quality) else {
            throw BuzzImageError.invalid
        }
        while bytes.count > maxImageUploadBytes && quality > minJpegQuality {
            quality -= jpegQualityStep
            guard let next = image.jpegData(compressionQuality: quality) else { break }
            bytes = next
        }
        return bytes
    }

    func editMessage(channelId: String, messageId: String, text: String) async -> DomainResult<Void> {
        let map: [String: Any]
        do { map = try buzzMessageEditMap(text: text) } catch let BuzzValidationError.message(message) {
            return .failure(.validation(message: message))
        } catch { return .failure(.unknown(message: error.localizedDescription)) }
        return await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.buzzMessageDoc(channelId, messageId)).updateData(map)
            return ()
        }
    }

    func softDeleteMessage(channelId: String, messageId: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.buzzMessageDoc(channelId, messageId)).updateData(buzzMessageSoftDeleteMap())
            return ()
        }
    }

    func observeReactions(channelId: String, messageId: String) -> AsyncStream<DomainResult<[BuzzReaction]>> {
        firestoreObserve(firebaseAvailability) {
            mapStream(self.reactionsCollection(channelId, messageId).snapshotStream()) { snapshot in
                snapshot.documents.compactMap { buzzReaction(from: $0) }
            }
        }
    }

    // Not yet permitted by firestore.rules for this subcollection — expected to fail with
    // permissionDenied until INTEGRATION_REQUIREMENTS.md's rule change ships (BUZZ.md §2).
    func setReaction(channelId: String, messageId: String, uid: String, emoji: BuzzReactionEmoji) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.reactionsCollection(channelId, messageId).document(uid).setData(buzzReactionCreateMap(emoji: emoji))
            return ()
        }
    }

    func removeReaction(channelId: String, messageId: String, uid: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.reactionsCollection(channelId, messageId).document(uid).delete()
            return ()
        }
    }

    // Expected to fail with backendUnavailable until the function is exported and the project is on Blaze.
    func requestModerationCheck(channelId: String, messageId: String) async -> DomainResult<BuzzModerationCheckResult> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        return await runCatchingFunctions {
            let result = try await self.functions().httpsCallable("moderateBuzzMessage").call(["channelId": channelId, "messageId": messageId])
            let data = result.data as? [String: Any] ?? [:]
            return BuzzModerationCheckResult(
                status: ModerationStatus.fromValue(data["status"] as? String),
                labels: (data["labels"] as? [Any])?.compactMap { $0 as? String } ?? [],
                rejectionReason: data["rejectionReason"] as? String
            )
        }
    }

    func setModerationStatus(channelId: String, messageId: String, status: ModerationStatus) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.buzzMessageDoc(channelId, messageId))
                .updateData(["moderationStatus": status.rawValue])
            return ()
        }
    }

    func addModerationLabel(channelId: String, messageId: String, label: String) async -> DomainResult<Void> {
        await firestoreCall(firebaseAvailability) {
            try await self.firestore().document(FirestorePaths.buzzMessageDoc(channelId, messageId))
                .updateData(["moderationLabels": FieldValue.arrayUnion([label])])
            return ()
        }
    }

    private func messagesCollection(_ channelId: String) -> CollectionReference {
        firestore().collection("\(FirestorePaths.buzzChannels)/\(channelId)/\(FirestorePaths.buzzMessagesSubcollection)")
    }

    private func reactionsCollection(_ channelId: String, _ messageId: String) -> CollectionReference {
        firestore().collection("\(FirestorePaths.buzzChannels)/\(channelId)/\(FirestorePaths.buzzMessagesSubcollection)/\(messageId)/reactions")
    }
}

enum BuzzImageError: Error { case invalid }
