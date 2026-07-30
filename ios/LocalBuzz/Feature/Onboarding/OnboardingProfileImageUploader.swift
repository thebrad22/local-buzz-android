import FirebaseStorage
import Foundation
import UIKit

/// Uploads to `users/{uid}/profile/{uuid}.jpg`, matching `DATA_MODEL.md` §10
/// and Android's `ProfileImageRepository` (`domain/repository/ProfileImageRepository.kt`).
/// Kept chunk-local under `Feature/Onboarding/` for the same file-ownership
/// reason `OnboardingLocationService` documents — a later chunk (Chunk 14's
/// profile photo edit) should promote this to `Domain/Repository/`+`Data/Repository/`
/// if it needs the same capability outside onboarding.
protocol OnboardingProfileImageUploader {
    /// Compresses the image at `localImageURL` before upload, uploads under
    /// a UUID filename (never the original filename), and returns the
    /// Storage download URL on success.
    func uploadProfileImage(uid: String, localImageURL: URL) async -> DomainResult<String>
}

final class DefaultOnboardingProfileImageUploader: OnboardingProfileImageUploader {
    private let firebaseAvailability: FirebaseAvailability

    init(firebaseAvailability: FirebaseAvailability) {
        self.firebaseAvailability = firebaseAvailability
    }

    func uploadProfileImage(uid: String, localImageURL: URL) async -> DomainResult<String> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        guard
            let data = try? Data(contentsOf: localImageURL),
            let image = UIImage(data: data),
            let compressed = image.jpegData(compressionQuality: 0.8)
        else {
            return .failure(.validation(message: "That photo couldn't be read. Try a different one."))
        }

        let path = "users/\(uid)/profile/\(UUID().uuidString).jpg"
        let ref = Storage.storage().reference(withPath: path)
        let metadata = StorageMetadata()
        metadata.contentType = "image/jpeg"

        do {
            _ = try await ref.putDataAsync(compressed, metadata: metadata)
            let url = try await ref.downloadURL()
            return .success(url.absoluteString)
        } catch {
            return .failure(.network)
        }
    }
}
