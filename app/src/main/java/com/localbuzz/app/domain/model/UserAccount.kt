package com.localbuzz.app.domain.model

import java.time.Instant

enum class UserRole(val value: String) {
    USER("user"),
    BUSINESS_OWNER("business_owner"),
    BUSINESS_MANAGER("business_manager"),
    MODERATOR("moderator"),
    ADMIN("admin"),
    UNKNOWN("unknown"),
    ;

    companion object {
        /** Client display only — never trust this for authorization (see SECURITY.md); custom claims are authoritative. */
        fun fromValue(value: String?): UserRole = entries.firstOrNull { it.value == value } ?: UNKNOWN
    }
}

enum class AccountStatus(val value: String) {
    ACTIVE("active"),
    SUSPENDED("suspended"),
    DISABLED("disabled"),
    DELETION_PENDING("deletion_pending"),
    DELETED("deleted"),
    UNKNOWN("unknown"),
    ;

    companion object {
        fun fromValue(value: String?): AccountStatus = entries.firstOrNull { it.value == value } ?: UNKNOWN
    }
}

/**
 * `users/{uid}` — the public-within-the-backend account document. Never the
 * source of truth for privileged authorization (see [UserRole]'s doc);
 * custom claims are. Public discovery never depends on this document — see
 * [PublicProfile] instead.
 */
data class UserAccount(
    val uid: String,
    val schemaVersion: Int,
    val email: String?,
    val displayName: String?,
    val photoUrl: String?,
    val roles: Set<UserRole>,
    val onboardingComplete: Boolean,
    val accountStatus: AccountStatus,
    val isBusinessOwner: Boolean,
    val createdAt: Instant?,
    val updatedAt: Instant?,
    val lastActiveAt: Instant?,
)
