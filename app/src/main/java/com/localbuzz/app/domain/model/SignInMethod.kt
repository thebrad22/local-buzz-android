package com.localbuzz.app.domain.model

/** How the current session was established — drives Reauthenticate UI (email
 * vs Google) and analytics, never used for authorization decisions. */
enum class SignInMethod {
    EMAIL,
    GOOGLE,
    UNKNOWN,
}
