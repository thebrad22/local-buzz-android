import FirebaseStorage
import Foundation

/// Upload delegates to the onboarding uploader (same `users/{uid}/profile/{uuid}.jpg`
/// path and compression); delete resolves the Storage reference from the
/// download URL.
final class ProfileImageRepositoryImpl: ProfileImageRepository {
    private let firebaseAvailability: FirebaseAvailability
    private let uploader: OnboardingProfileImageUploader

    init(firebaseAvailability: FirebaseAvailability, uploader: OnboardingProfileImageUploader? = nil) {
        self.firebaseAvailability = firebaseAvailability
        self.uploader = uploader ?? DefaultOnboardingProfileImageUploader(firebaseAvailability: firebaseAvailability)
    }

    func uploadProfileImage(uid: String, localImageURL: URL) async -> DomainResult<String> {
        await uploader.uploadProfileImage(uid: uid, localImageURL: localImageURL)
    }

    func deleteProfileImage(url: String) async -> DomainResult<Void> {
        guard firebaseAvailability.isConfigured else { return .failure(.backendUnavailable) }
        do {
            try await Storage.storage().reference(forURL: url).delete()
            return .success(())
        } catch {
            return .failure(.network)
        }
    }
}
