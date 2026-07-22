package com.localbuzz.app.data.mapper

import com.google.firebase.firestore.FieldValue
import com.localbuzz.app.data.dto.UserAccountDto
import com.localbuzz.app.domain.model.AccountStatus
import com.localbuzz.app.domain.model.UserAccount
import com.localbuzz.app.domain.model.UserRole

fun UserAccountDto.toDomain(): UserAccount = UserAccount(
    uid = uid,
    schemaVersion = schemaVersion,
    email = email,
    displayName = displayName,
    photoUrl = photoUrl,
    roles = roles.map { UserRole.fromValue(it) }.toSet(),
    onboardingComplete = onboardingComplete,
    accountStatus = AccountStatus.fromValue(accountStatus),
    isBusinessOwner = isBusinessOwner,
    createdAt = createdAt?.toInstant(),
    updatedAt = updatedAt?.toInstant(),
    lastActiveAt = lastActiveAt?.toInstant(),
)

/**
 * The only fields a client may set when creating its own `users/{uid}`
 * document — role/status/business-owner defaults are forced here (never
 * taken from caller input) and re-verified server-side by `firestore.rules`.
 */
fun userAccountCreateMap(email: String?, displayName: String?, photoUrl: String?): Map<String, Any?> = mapOf(
    "schemaVersion" to UserAccountDto.CURRENT_SCHEMA_VERSION,
    "email" to email,
    "displayName" to displayName,
    "photoUrl" to photoUrl,
    "roles" to listOf(UserRole.USER.value),
    "onboardingComplete" to false,
    "accountStatus" to AccountStatus.ACTIVE.value,
    "isBusinessOwner" to false,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp(),
    "lastActiveAt" to FieldValue.serverTimestamp(),
)

/** Self-service update — everything else (roles, accountStatus, isBusinessOwner) is server-only. */
fun userAccountSelfServiceUpdateMap(
    displayName: String? = null,
    photoUrl: String? = null,
    onboardingComplete: Boolean? = null,
    touchLastActive: Boolean = false,
): Map<String, Any?> = buildMap {
    displayName?.let { put("displayName", it) }
    photoUrl?.let { put("photoUrl", it) }
    onboardingComplete?.let { put("onboardingComplete", it) }
    if (touchLastActive) put("lastActiveAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
}
