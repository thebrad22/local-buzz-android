import FirebaseFirestore
import Foundation

/// Mirrors Android's `UserAccountMapper.kt`.

extension UserAccountDto {
    func toDomain() -> UserAccount {
        UserAccount(
            uid: uid ?? "",
            schemaVersion: schemaVersion,
            email: email,
            displayName: displayName,
            photoUrl: photoUrl,
            roles: Set(roles.map { UserRole.fromValue($0) }),
            onboardingComplete: onboardingComplete,
            accountStatus: AccountStatus.fromValue(accountStatus),
            isBusinessOwner: isBusinessOwner,
            createdAt: createdAt?.dateValue(),
            updatedAt: updatedAt?.dateValue(),
            lastActiveAt: lastActiveAt?.dateValue()
        )
    }
}

/// The only fields a client may set when creating its own `users/{uid}`
/// document — role/status/business-owner defaults are forced here (never
/// taken from caller input) and re-verified server-side by `firestore.rules`.
func userAccountCreateMap(email: String?, displayName: String?, photoUrl: String?) -> [String: Any?] {
    [
        "schemaVersion": UserAccountDto.currentSchemaVersion,
        "email": email,
        "displayName": displayName,
        "photoUrl": photoUrl,
        "roles": [UserRole.user.rawValue],
        "onboardingComplete": false,
        "accountStatus": AccountStatus.active.rawValue,
        "isBusinessOwner": false,
        "createdAt": FieldValue.serverTimestamp(),
        "updatedAt": FieldValue.serverTimestamp(),
        "lastActiveAt": FieldValue.serverTimestamp(),
    ]
}

/// Self-service update — everything else (roles, accountStatus, isBusinessOwner) is server-only.
func userAccountSelfServiceUpdateMap(
    displayName: String? = nil,
    photoUrl: String? = nil,
    onboardingComplete: Bool? = nil,
    touchLastActive: Bool = false
) -> [String: Any] {
    var map: [String: Any] = ["updatedAt": FieldValue.serverTimestamp()]
    if let displayName { map["displayName"] = displayName }
    if let photoUrl { map["photoUrl"] = photoUrl }
    if let onboardingComplete { map["onboardingComplete"] = onboardingComplete }
    if touchLastActive { map["lastActiveAt"] = FieldValue.serverTimestamp() }
    return map
}
