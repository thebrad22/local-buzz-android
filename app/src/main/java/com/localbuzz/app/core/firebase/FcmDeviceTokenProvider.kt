package com.localbuzz.app.core.firebase

/**
 * Future contract for reading *this device's* raw FCM registration token
 * from the Messaging SDK. Renamed from `FcmTokenRepository` (Chunk 2) now
 * that Chunk 3 introduces a real `FcmTokenRepository` — the Firestore-backed
 * repository for `fcmTokens/{uid}/tokens/{tokenId}` (see
 * `domain.repository.FcmTokenRepository`). This interface is a different,
 * narrower concern: just retrieving the local token value, never persisting
 * or uploading it.
 *
 * [PlaceholderFcmDeviceTokenProvider] never actually retrieves a token yet —
 * that lands with the notifications chunk, once there's a reason to ask for
 * the notification permission (APP_SPEC.md §6.2, §15).
 */
interface FcmDeviceTokenProvider {
    suspend fun getCurrentToken(): String?
}

class PlaceholderFcmDeviceTokenProvider @javax.inject.Inject constructor() : FcmDeviceTokenProvider {
    override suspend fun getCurrentToken(): String? = null
}
