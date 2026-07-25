package com.localbuzz.app.domain.usecase.notifications

import com.localbuzz.app.core.firebase.FcmDeviceTokenProvider
import com.localbuzz.app.data.datasource.notifications.DeviceIdentifierStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.FcmPlatform
import com.localbuzz.app.domain.repository.FcmTokenRepository

/**
 * Shared, non-private test fixtures for this package's 3 use-case test
 * files. Kotlin's top-level `private` only restricts *source-level* access,
 * not the underlying JVM class name — declaring the same-named `private
 * class` independently in multiple files in this package collides as a real
 * `Redeclaration` compile error (the exact same pitfall documented in
 * `PROJECT_STATE.md`'s Chunk 2 bug #3, hit again here and fixed the same
 * way: one shared fixture file instead of duplicated file-local fakes).
 */
class FakeFcmDeviceTokenProvider(private val token: String?) : FcmDeviceTokenProvider {
    override suspend fun getCurrentToken(): String? = token
}

class FakeDeviceIdentifierStore(private val deviceId: String = "fixed-device-id") : DeviceIdentifierStore {
    override suspend fun getOrCreateDeviceId(): String = deviceId
}

class FakeFcmTokenRepository : FcmTokenRepository {
    var registerResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var touchResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var deleteResult: DomainResult<Unit> = DomainResult.Success(Unit)

    var lastRegisteredTokenId: String? = null
    var lastRegisteredToken: String? = null
    var lastPlatform: FcmPlatform? = null
    var lastTouchedUid: String? = null
    var lastTouchedTokenId: String? = null
    var lastDeletedUid: String? = null
    var lastDeletedTokenId: String? = null

    override suspend fun registerToken(
        uid: String, tokenId: String, token: String, platform: FcmPlatform,
        appVersion: String?, deviceLabel: String?,
    ): DomainResult<Unit> {
        lastRegisteredTokenId = tokenId
        lastRegisteredToken = token
        lastPlatform = platform
        return registerResult
    }

    override suspend fun touchLastSeen(uid: String, tokenId: String): DomainResult<Unit> {
        lastTouchedUid = uid
        lastTouchedTokenId = tokenId
        return touchResult
    }

    override suspend fun deleteToken(uid: String, tokenId: String): DomainResult<Unit> {
        lastDeletedUid = uid
        lastDeletedTokenId = tokenId
        return deleteResult
    }
}
