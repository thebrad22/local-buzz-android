package com.localbuzz.app.domain.model

/**
 * Firebase-agnostic view of the signed-in Firebase user — `FirebaseUser`
 * itself never leaves `data/repository` (see AUTH_SETUP.md /
 * FirebaseAuthRepositoryImpl). Feature code depends only on this type.
 */
data class AuthUser(
    val uid: String,
    val email: String?,
    val isEmailVerified: Boolean,
    val displayName: String?,
    val photoUrl: String?,
    val signInMethods: Set<SignInMethod>,
)
