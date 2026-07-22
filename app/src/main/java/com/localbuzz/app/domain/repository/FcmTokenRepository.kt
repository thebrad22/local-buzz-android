package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.FcmPlatform

/**
 * Firestore persistence for `fcmTokens/{uid}/tokens/{tokenId}` — distinct
 * from [com.localbuzz.app.core.firebase.FcmDeviceTokenProvider], which just
 * reads the local device token from the Messaging SDK. Nothing calls these
 * methods yet (no notification permission flow exists this chunk) — see
 * PROJECT_STATE.md.
 */
interface FcmTokenRepository {
    suspend fun registerToken(
        uid: String,
        tokenId: String,
        token: String,
        platform: FcmPlatform,
        appVersion: String?,
        deviceLabel: String?,
    ): DomainResult<Unit>

    suspend fun touchLastSeen(uid: String, tokenId: String): DomainResult<Unit>
    suspend fun deleteToken(uid: String, tokenId: String): DomainResult<Unit>
}
