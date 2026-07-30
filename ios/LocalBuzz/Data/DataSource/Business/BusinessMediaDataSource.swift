import FirebaseStorage
import Foundation
import ImageIO
import UIKit

/// Business-asset uploads (logo, cover, event/special images, verification
/// documents). Paths exactly match `storage.rules`:
/// ```
/// businesses/{businessId}/logo/{fileName}
/// businesses/{businessId}/cover/{fileName}
/// businesses/{businessId}/events/{eventId}/{fileName}
/// businesses/{businessId}/specials/{specialId}/{fileName}
/// businesses/{businessId}/verification/{requestId}/{fileName}
/// ```
/// Filenames are always a generated UUID, never the caller's original name.
/// Mirrors Android's `BusinessMediaDataSource`.
///
/// **Known limitation** (see `BUSINESS_MANAGEMENT.md` §5): every one of these
/// paths is currently an **admin-only write** in `storage.rules` (the
/// documented, tested cross-service ownership check failed at runtime, so
/// business-asset writes fall back to admin-only until a trusted upload path
/// exists). Every upload here will fail with `.permissionDenied` for a real
/// owner/manager until that rule changes — this code is correct and ready
/// for the moment it does, not a placeholder.
///
/// Image downsampling uses `CGImageSourceCreateThumbnailAtIndex`, the iOS
/// equivalent of Android's two-pass sampled `BitmapFactory` decode — both
/// avoid ever fully decoding a large source image into memory before
/// shrinking it. Progress reporting bridges `StorageUploadTask`'s
/// closure-based `.observe(.progress)` API into `async`/`await` via
/// `withCheckedThrowingContinuation`, the same bridging pattern Chunk 3a's
/// `UserRepositoryImpl.runTransaction` established for a completion-handler
/// API with no async-native overload.
protocol BusinessMediaDataSource {
    func uploadLogo(businessId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>
    func uploadCover(businessId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>
    func uploadEventImage(businessId: String, eventId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>
    func uploadSpecialImage(businessId: String, specialId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>

    /// `mimeType` must be `application/pdf` or `image/jpeg`/`image/png` — matches `storage.rules`'
    /// `isPermittedDocumentType()` for the verification path exactly; anything else fails fast
    /// client-side rather than uploading and being rejected by rules.
    func uploadVerificationDocument(businessId: String, requestId: String, localURL: URL, mimeType: String, onProgress: @escaping (Float) -> Void) async -> DomainResult<String>

    /// Delete a previously-uploaded asset — callers must only invoke this after a replacement upload has already succeeded.
    func deleteUploadedAsset(downloadURL: String) async -> DomainResult<Void>
}

extension BusinessMediaDataSource {
    func uploadLogo(businessId: String, localImageURL: URL) async -> DomainResult<String> {
        await uploadLogo(businessId: businessId, localImageURL: localImageURL, onProgress: { _ in })
    }
    func uploadCover(businessId: String, localImageURL: URL) async -> DomainResult<String> {
        await uploadCover(businessId: businessId, localImageURL: localImageURL, onProgress: { _ in })
    }
    func uploadEventImage(businessId: String, eventId: String, localImageURL: URL) async -> DomainResult<String> {
        await uploadEventImage(businessId: businessId, eventId: eventId, localImageURL: localImageURL, onProgress: { _ in })
    }
    func uploadSpecialImage(businessId: String, specialId: String, localImageURL: URL) async -> DomainResult<String> {
        await uploadSpecialImage(businessId: businessId, specialId: specialId, localImageURL: localImageURL, onProgress: { _ in })
    }
    func uploadVerificationDocument(businessId: String, requestId: String, localURL: URL, mimeType: String) async -> DomainResult<String> {
        await uploadVerificationDocument(businessId: businessId, requestId: requestId, localURL: localURL, mimeType: mimeType, onProgress: { _ in })
    }
}

final class DefaultBusinessMediaDataSource: BusinessMediaDataSource {
    private let firebaseAvailability: FirebaseAvailability
    private let storage: () -> Storage

    init(firebaseAvailability: FirebaseAvailability, storage: @escaping () -> Storage = { Storage.storage() }) {
        self.firebaseAvailability = firebaseAvailability
        self.storage = storage
    }

    func uploadLogo(businessId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String> {
        await uploadImage(prefix: "businesses/\(businessId)/logo", localImageURL: localImageURL, maxUploadBytes: Self.maxImageUploadBytes, onProgress: onProgress)
    }

    func uploadCover(businessId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String> {
        await uploadImage(prefix: "businesses/\(businessId)/cover", localImageURL: localImageURL, maxUploadBytes: Self.maxImageUploadBytes, onProgress: onProgress)
    }

    func uploadEventImage(businessId: String, eventId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String> {
        await uploadImage(prefix: "businesses/\(businessId)/events/\(eventId)", localImageURL: localImageURL, maxUploadBytes: Self.maxImageUploadBytes, onProgress: onProgress)
    }

    func uploadSpecialImage(businessId: String, specialId: String, localImageURL: URL, onProgress: @escaping (Float) -> Void) async -> DomainResult<String> {
        await uploadImage(prefix: "businesses/\(businessId)/specials/\(specialId)", localImageURL: localImageURL, maxUploadBytes: Self.maxImageUploadBytes, onProgress: onProgress)
    }

    func uploadVerificationDocument(
        businessId: String, requestId: String, localURL: URL, mimeType: String, onProgress: @escaping (Float) -> Void
    ) async -> DomainResult<String> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard Self.permittedDocumentTypes.contains(mimeType) else {
            return .failure(.validation(message: "Upload a PDF or JPEG/PNG image."))
        }

        let bytes: Data
        let fileExtension: String
        do {
            if mimeType == "application/pdf" {
                bytes = try Data(contentsOf: localURL)
                fileExtension = "pdf"
            } else {
                bytes = try Self.compressImage(at: localURL, maxUploadBytes: Self.maxImageUploadBytes)
                fileExtension = "jpg"
            }
        } catch {
            return .failure(.validation(message: "Could not read that file."))
        }
        guard bytes.count <= Self.maxVerificationUploadBytes else {
            return .failure(.validation(message: "File is too large (max 15 MB)."))
        }

        return await runCatchingFirestore {
            let fileName = "\(UUID().uuidString).\(fileExtension)"
            let ref = self.storage().reference().child("businesses/\(businessId)/verification/\(requestId)/\(fileName)")
            _ = try await Self.putData(ref, data: bytes, onProgress: onProgress)
            return ref.fullPath
        }
    }

    func deleteUploadedAsset(downloadURL: String) async -> DomainResult<Void> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        return await runCatchingFirestore {
            _ = try await self.storage().reference(forURL: downloadURL).delete()
        }
    }

    private func uploadImage(
        prefix: String, localImageURL: URL, maxUploadBytes: Int, onProgress: @escaping (Float) -> Void
    ) async -> DomainResult<String> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }

        let compressed: Data
        do {
            compressed = try Self.compressImage(at: localImageURL, maxUploadBytes: maxUploadBytes)
        } catch {
            return .failure(.validation(message: "That photo couldn't be read. Try a different one."))
        }

        return await runCatchingFirestore {
            let fileName = "\(UUID().uuidString).jpg"
            let ref = self.storage().reference().child("\(prefix)/\(fileName)")
            let metadata = StorageMetadata()
            metadata.contentType = "image/jpeg"
            _ = try await Self.putData(ref, data: compressed, metadata: metadata, onProgress: onProgress)
            let url = try await ref.downloadURL()
            return url.absoluteString
        }
    }

    /// Bridges `StorageUploadTask`'s completion-handler + `.observe(.progress)`
    /// callback API into `async`/`await`, since the Storage SDK has no
    /// async-native upload overload that also reports incremental progress.
    private static func putData(
        _ ref: StorageReference, data: Data, metadata: StorageMetadata? = nil, onProgress: @escaping (Float) -> Void
    ) async throws -> StorageMetadata {
        try await withCheckedThrowingContinuation { continuation in
            let task = ref.putData(data, metadata: metadata) { resultMetadata, error in
                if let error {
                    continuation.resume(throwing: error)
                } else {
                    continuation.resume(returning: resultMetadata ?? StorageMetadata())
                }
            }
            task.observe(.progress) { snapshot in
                guard let progress = snapshot.progress, progress.totalUnitCount > 0 else { return }
                onProgress(Float(progress.completedUnitCount) / Float(progress.totalUnitCount))
            }
        }
    }

    private enum MediaValidationError: Error { case invalidImage }

    private static func compressImage(at url: URL, maxUploadBytes: Int) throws -> Data {
        guard let source = CGImageSourceCreateWithURL(url as CFURL, nil) else {
            throw MediaValidationError.invalidImage
        }
        let thumbnailOptions: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceThumbnailMaxPixelSize: maxDimensionPixels,
            kCGImageSourceCreateThumbnailWithTransform: true,
        ]
        guard
            let cgImage = CGImageSourceCreateThumbnailAtIndex(source, 0, thumbnailOptions as CFDictionary)
        else {
            throw MediaValidationError.invalidImage
        }

        let image = UIImage(cgImage: cgImage)
        var quality = initialJPEGQuality
        guard var data = image.jpegData(compressionQuality: quality) else {
            throw MediaValidationError.invalidImage
        }
        while data.count > maxUploadBytes && quality > minJPEGQuality {
            quality -= jpegQualityStep
            guard let next = image.jpegData(compressionQuality: quality) else { break }
            data = next
        }
        return data
    }

    private static let maxDimensionPixels: CGFloat = 2000
    private static let initialJPEGQuality: CGFloat = 0.85
    private static let minJPEGQuality: CGFloat = 0.50
    private static let jpegQualityStep: CGFloat = 0.10
    private static let maxImageUploadBytes = 10 * 1024 * 1024
    private static let maxVerificationUploadBytes = 15 * 1024 * 1024
    private static let permittedDocumentTypes: Set<String> = ["application/pdf", "image/jpeg", "image/png"]
}
