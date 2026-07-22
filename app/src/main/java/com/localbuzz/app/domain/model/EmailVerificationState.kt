package com.localbuzz.app.domain.model

/**
 * The Verify Email screen's own local confirmation state — distinct from
 * [AuthState], which is the app-wide session state. This only ever changes
 * after an explicit [reloadCurrentUser]-style call actually confirms the
 * Firebase user's `isEmailVerified` flag; it is never inferred merely from
 * having sent a verification email.
 */
enum class EmailVerificationState {
    UNVERIFIED,
    VERIFIED,
}
