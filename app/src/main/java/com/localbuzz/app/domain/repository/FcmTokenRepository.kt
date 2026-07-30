package com.localbuzz.app.domain.repository

import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.FcmPlatform
import com.localbuzz.app.domain.model.FcmTokenInfo

/**
 * Firestore persistence for `fcmTokens/{uid}/tokens/{tokenId}` — distinct
 * from [com.localbuzz.app.core.firebase.FcmDeviceTokenProvider], which just
 * reads the local device token from the Messaging SDK. See PROJECT_STATE.md
 * for the chunk this was first scaffolded in.
 *
 * [getToken] was added by the Notifications & FCM chunk (additive-only, out
 * of that chunk's literal `data/repository/FcmTokenRepository*` ownership
 * list but following the same precedent other chunks have used for
 * unavoidable additive interface changes — see
 * `feature/notifications/FEATURE_STATUS.md`'s file-ownership note) so
 * [com.localbuzz.app.domain.usecase.notifications.TouchFcmTokenLastSeenUseCase]
 * can throttle `lastSeenAt` writes by reading the current value first,
 * instead of only being able to throttle from an out-of-ownership call site.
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

    suspend fun getToken(uid: String, tokenId: String): DomainResult<FcmTokenInfo?>
    suspend fun touchLastSeen(uid: String, tokenId: String): DomainResult<Unit>
    suspend fun deleteToken(uid: String, tokenId: String): DomainResult<Unit>
}
