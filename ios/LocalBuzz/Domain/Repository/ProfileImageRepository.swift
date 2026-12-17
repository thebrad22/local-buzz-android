import Foundation

/// Profile photo upload/delete, promoted out of onboarding (the
/// `OnboardingProfileImageUploader` doc comment flagged Chunk 14 as the
/// chunk that would do so). Mirrors Android's `ProfileImageRepository`.
protocol ProfileImageRepository {
    /// Compresses, uploads under a UUID filename, returns the download URL.
    func uploadProfileImage(uid: String, localImageURL: URL) async -> DomainResult<String>
    /// Deletes a previously uploaded image by its download URL.
    func deleteProfileImage(url: String) async -> DomainResult<Void>
}
