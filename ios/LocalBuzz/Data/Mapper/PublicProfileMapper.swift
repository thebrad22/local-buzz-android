import FirebaseFirestore
import Foundation

/// Mirrors Android's `PublicProfileMapper.kt`.

extension PublicProfileDto {
    func toDomain() -> PublicProfile {
        PublicProfile(
            uid: uid ?? "",
            schemaVersion: schemaVersion,
            displayName: displayName,
            photoUrl: photoUrl,
            bio: bio,
            approximateAreaLabel: approximateAreaLabel,
            supporterBadge: supporterBadge,
            createdAt: createdAt?.dateValue(),
            updatedAt: updatedAt?.dateValue()
        )
    }
}

func publicProfileCreateMap(displayName: String?, photoUrl: String?) -> [String: Any?] {
    [
        "schemaVersion": PublicProfileDto.currentSchemaVersion,
        "displayName": displayName,
        "photoUrl": photoUrl,
        "bio": NSNull(),
        "approximateAreaLabel": NSNull(),
        // Explicitly pinned to false — firestore.rules' create rule asserts
        // request.resource.data.supporterBadge == false so a client can
        // never grant itself supporter status; the field must actually be
        // present in the payload or the rule's access throws, which
        // Firestore treats as a denial.
        "supporterBadge": false,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
    ]
}

/// Owner-editable fields only — `PublicProfile.supporterBadge` is never included (SECURITY.md).
func publicProfileUpdateMap(displayName: String?, photoUrl: String?, bio: String?, approximateAreaLabel: String?) -> [String: Any?] {
    precondition((bio?.count ?? 0) <= PublicProfile.maxBioLength, "bio must be at most \(PublicProfile.maxBioLength) characters")
    precondition(
        (displayName?.count ?? 0) <= PublicProfile.maxDisplayNameLength,
        "displayName must be at most \(PublicProfile.maxDisplayNameLength) characters"
    )
    return [
        "displayName": displayName,
        "photoUrl": photoUrl,
        "bio": bio,
        "approximateAreaLabel": approximateAreaLabel,
        "updatedAt": FieldValue.serverTimestamp(),
    ]
}

/// Onboarding completion only ever touches displayName/photoUrl/
/// approximateAreaLabel — deliberately omits `bio` entirely (rather than
/// passing `bio = nil` through `publicProfileUpdateMap`, which would write a
/// literal null and clobber a bio set through a future "edit profile" screen
/// this chunk doesn't build yet).
func publicProfileOnboardingCompletionMap(displayName: String, photoUrl: String?, approximateAreaLabel: String?) -> [String: Any?] {
    precondition(
        displayName.count <= PublicProfile.maxDisplayNameLength,
        "displayName must be at most \(PublicProfile.maxDisplayNameLength) characters"
    )
    return [
        "displayName": displayName,
        "photoUrl": photoUrl,
        "approximateAreaLabel": approximateAreaLabel,
        "updatedAt": FieldValue.serverTimestamp(),
    ]
}
